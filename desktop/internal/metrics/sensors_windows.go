//go:build windows

package metrics

import (
	"archive/zip"
	"bufio"
	"bytes"
	"context"
	"crypto/sha256"
	_ "embed"
	"encoding/hex"
	"fmt"
	"io"
	"log"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"syscall"
	"time"

	"golang.org/x/sys/windows"
)

// sensors.zip is produced by build/build-windows.sh (PcPulse.Sensors.exe + LibreHardwareMonitor).
//
//go:embed sensors.zip
var sensorsZip []byte

type helperSource struct {
	box     liveBox
	baseDir string

	mu       sync.Mutex
	cancel   context.CancelFunc
	cmd      *exec.Cmd
	running  bool
	interval int
}

func NewSensorSource(baseDir string) SensorSource {
	return &helperSource{baseDir: baseDir}
}

func (h *helperSource) extract() (string, error) {
	sum := sha256.Sum256(sensorsZip)
	dir := filepath.Join(h.baseDir, "sensors-"+hex.EncodeToString(sum[:4]))
	exe := filepath.Join(dir, "PcPulse.Sensors.exe")
	if _, err := os.Stat(exe); err == nil {
		return dir, nil
	}
	zr, err := zip.NewReader(bytes.NewReader(sensorsZip), int64(len(sensorsZip)))
	if err != nil {
		return "", err
	}
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return "", err
	}
	for _, f := range zr.File {
		if f.FileInfo().IsDir() {
			continue
		}
		name := filepath.Base(f.Name) // flat layout
		rc, err := f.Open()
		if err != nil {
			return "", err
		}
		out, err := os.Create(filepath.Join(dir, name))
		if err != nil {
			rc.Close()
			return "", err
		}
		_, err = io.Copy(out, rc)
		out.Close()
		rc.Close()
		if err != nil {
			return "", err
		}
	}
	// remove stale extractions of older versions
	if entries, err := os.ReadDir(h.baseDir); err == nil {
		for _, e := range entries {
			if e.IsDir() && strings.HasPrefix(e.Name(), "sensors-") && filepath.Join(h.baseDir, e.Name()) != dir {
				_ = os.RemoveAll(filepath.Join(h.baseDir, e.Name()))
			}
		}
	}
	return dir, nil
}

func hide(c *exec.Cmd) {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: windows.CREATE_NO_WINDOW}
}

func (h *helperSource) Start(intervalMs int, enabled bool) {
	h.mu.Lock()
	defer h.mu.Unlock()
	if !enabled {
		h.stopLocked()
		return
	}
	if h.running && h.interval == intervalMs {
		return
	}
	h.stopLocked()
	h.interval = intervalMs
	ctx, cancel := context.WithCancel(context.Background())
	h.cancel = cancel
	h.running = true
	go h.supervise(ctx, intervalMs)
}

func (h *helperSource) Stop() {
	h.mu.Lock()
	defer h.mu.Unlock()
	h.stopLocked()
}

func (h *helperSource) stopLocked() {
	if h.cancel != nil {
		h.cancel()
		h.cancel = nil
	}
	if h.cmd != nil && h.cmd.Process != nil {
		_ = h.cmd.Process.Kill()
	}
	h.running = false
}

func (h *helperSource) Running() bool {
	h.mu.Lock()
	defer h.mu.Unlock()
	if !h.running {
		return false
	}
	_, at := h.box.get()
	return !at.IsZero() && time.Since(at) < 10*time.Second
}

func (h *helperSource) Latest() (*Live, time.Time) { return h.box.get() }

func (h *helperSource) supervise(ctx context.Context, interval int) {
	dir, err := h.extract()
	if err != nil {
		log.Printf("sensors: extract failed: %v", err)
		return
	}
	exe := filepath.Join(dir, "PcPulse.Sensors.exe")
	failures := 0
	for ctx.Err() == nil && failures < 8 {
		started := time.Now()
		cmd := exec.Command(exe, "--interval", fmt.Sprint(interval))
		cmd.Dir = dir
		hide(cmd)
		stdin, _ := cmd.StdinPipe()
		stdout, err := cmd.StdoutPipe()
		if err != nil {
			return
		}
		if err := cmd.Start(); err != nil {
			log.Printf("sensors: start failed: %v", err)
			failures++
			time.Sleep(time.Duration(failures) * 2 * time.Second)
			continue
		}
		h.mu.Lock()
		h.cmd = cmd
		h.mu.Unlock()
		sc := bufio.NewScanner(stdout)
		sc.Buffer(make([]byte, 1<<20), 8<<20)
		for sc.Scan() {
			if l, err := parseLive(sc.Bytes()); err == nil && l.Error == "" {
				h.box.set(l)
			}
		}
		_ = stdin.Close()
		_ = cmd.Wait()
		if ctx.Err() != nil {
			return
		}
		if time.Since(started) < 15*time.Second {
			failures++
		} else {
			failures = 0
		}
		log.Printf("sensors: helper exited, restarting (failures=%d)", failures)
		time.Sleep(time.Duration(failures+1) * 2 * time.Second)
	}
}

func (h *helperSource) HardwareInfo() ([]byte, error) {
	dir, err := h.extract()
	if err != nil {
		return nil, err
	}
	ctx, cancel := context.WithTimeout(context.Background(), 90*time.Second)
	defer cancel()
	cmd := exec.CommandContext(ctx, filepath.Join(dir, "PcPulse.Sensors.exe"), "--info")
	cmd.Dir = dir
	hide(cmd)
	out, err := cmd.Output()
	if err != nil {
		return nil, err
	}
	return bytes.TrimSpace(out), nil
}
