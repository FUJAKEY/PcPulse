// PcPulse — PC agent: shows live hardware statistics on your phone over the local network.
package main

import (
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"runtime/debug"
	"time"

	"pcpulse/internal/certs"
	"pcpulse/internal/config"
	"pcpulse/internal/metrics"
	"pcpulse/internal/server"
	"pcpulse/internal/shell"
)

var version = "1.0.0"

func setupLogging(dir string, buf *server.LogBuffer) *os.File {
	logDir := filepath.Join(dir, "logs")
	_ = os.MkdirAll(logDir, 0o700)
	path := filepath.Join(logDir, "pcpulse.log")
	if st, err := os.Stat(path); err == nil && st.Size() > 2<<20 {
		_ = os.Rename(path, path+".old")
	}
	f, err := os.OpenFile(path, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
	var w io.Writer = buf
	if err == nil {
		w = io.MultiWriter(f, buf)
	}
	log.SetOutput(w)
	log.SetFlags(log.LstdFlags | log.Lmsgprefix)
	return f
}

// focusRunning asks an already running instance to show its window. Returns true if one answered.
func focusRunning(dir string) bool {
	b, err := os.ReadFile(filepath.Join(dir, "instance.json"))
	if err != nil {
		return false
	}
	var info struct {
		Port int    `json:"port"`
		Key  string `json:"key"`
	}
	if json.Unmarshal(b, &info) != nil || info.Port == 0 {
		return false
	}
	c := &http.Client{Timeout: 1500 * time.Millisecond}
	resp, err := c.Get(fmt.Sprintf("http://127.0.0.1:%d/ui/focus?k=%s", info.Port, info.Key))
	if err != nil {
		return false
	}
	resp.Body.Close()
	return resp.StatusCode == 204
}

func main() {
	minimized := flag.Bool("minimized", false, "start hidden in the tray")
	takeover := flag.Bool("takeover", false, "wait for a previous instance to exit (used after elevation)")
	flag.Parse()

	dir := config.Dir()
	logs := server.NewLogBuffer(400)
	lf := setupLogging(dir, logs)
	if lf != nil {
		defer lf.Close()
	}
	defer func() {
		if r := recover(); r != nil {
			log.Printf("PANIC: %v\n%s", r, debug.Stack())
			os.Exit(2)
		}
	}()

	if *takeover {
		for i := 0; i < 50 && focusRunningAlive(dir); i++ {
			time.Sleep(200 * time.Millisecond)
		}
	} else if focusRunning(dir) {
		return
	}

	log.Printf("PcPulse %s starting (pid %d)", version, os.Getpid())
	cfg := config.Open(dir)
	cert, err := certs.Load(dir)
	if err != nil {
		log.Fatalf("certificate: %v", err)
	}
	localData := filepath.Join(os.Getenv("LOCALAPPDATA"), "PcPulse")
	if os.Getenv("LOCALAPPDATA") == "" {
		localData = filepath.Join(dir, "cache")
	}
	_ = os.MkdirAll(localData, 0o700)

	src := metrics.NewSensorSource(localData)
	col := metrics.NewCollector(src, func() time.Duration { return time.Duration(cfg.Settings().UpdateIntervalMs) * time.Millisecond })
	hw := metrics.NewHWInfo(src)
	agent := server.New(version, cfg, cert, col, hw, src, logs)

	ctx, cancel := context.WithCancel(context.Background())
	mgr := shell.New(dir, nil)
	mgr.MinimizeToTray = func() bool { return cfg.Settings().MinimizeToTray }
	mgr.Language = func() string { return cfg.Settings().Language }
	mgr.OnlineCount = agent.OnlineCount
	agent.Shell = mgr
	cleanup := func() {
		cancel()
		agent.StopNetwork()
		agent.StopUI()
		src.Stop()
		log.Printf("bye")
	}
	mgr.OnQuit(func() { cleanup(); os.Exit(0) })

	s := cfg.Settings()
	src.Start(s.UpdateIntervalMs, s.AdvancedSensors)
	go col.Run(ctx)
	agent.StartNetwork()
	url, err := agent.StartUI()
	if err != nil {
		log.Fatalf("ui server: %v", err)
	}
	if mgr.AutostartEnabled() != s.StartWithWindows {
		_ = mgr.SetAutostart(s.StartWithWindows)
	}
	go func() { // warm the (slow) hardware inventory
		time.Sleep(2 * time.Second)
		agent.HW.Get(false)
		agent.UIHub.Publish("hw-ready", true)
	}()

	mgr.Run(url, *minimized)
	cleanup()
}

func focusRunningAlive(dir string) bool { return focusRunning(dir) }
