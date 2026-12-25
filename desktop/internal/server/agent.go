// Package server implements the PC-side agent: the TLS API used by phones and the local API used by the desktop UI.
package server

import (
	"context"
	"crypto/tls"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"net/url"
	"os"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"pcpulse/internal/certs"
	"pcpulse/internal/config"
	"pcpulse/internal/metrics"
	"pcpulse/internal/netinfo"
)

const APIVersion = 1

// Shell abstracts OS integration that lives outside this package (window, tray, firewall, autostart).
type Shell interface {
	ShowWindow()
	Quit()
	FirewallStatus() (ok bool, detail string)
	FixFirewall() error
	// InstallSensorDriver starts the installation of the PawnIO sensor driver (the user sees and confirms it).
	// manual is true when it could only open the download page.
	InstallSensorDriver() (manual bool, err error)
	SensorDriverInstalled() bool
	SetAutostart(on bool) error
	AutostartEnabled() bool
	RestartAsAdmin() error
	SetChrome(bg string, dark bool)
	OpenURL(u string)
	OpenFolder(p string)
	IsAdmin() bool
}

// Agent ties together settings, TLS identity, metrics and the network listeners.
type Agent struct {
	Version string
	Cfg     *config.Store
	Cert    *certs.Identity
	Col     *metrics.Collector
	HW      *metrics.HWInfo
	Src     metrics.SensorSource
	Pair    *Pairing
	Appr    *Approvals
	UIHub   *Hub
	Shell   Shell
	Logs    *LogBuffer
	Started time.Time

	mu        sync.Mutex
	port      int
	tlsSrv    *http.Server
	udp       net.PacketConn
	sessions  map[*session]struct{}
	listenErr string
	ui        *uiServer

	driverWatch atomic.Bool
}

func New(version string, cfg *config.Store, cert *certs.Identity, col *metrics.Collector, hw *metrics.HWInfo, src metrics.SensorSource, logs *LogBuffer) *Agent {
	a := &Agent{Version: version, Cfg: cfg, Cert: cert, Col: col, HW: hw, Src: src, Logs: logs, Started: time.Now(),
		Appr: NewApprovals(), UIHub: NewHub(), sessions: map[*session]struct{}{}}
	a.Pair = NewPairing(func() time.Duration { return time.Duration(a.Cfg.Settings().QRLifetimeSec) * time.Second }, func() { a.UIHub.Publish("pairing", a.pairingInfo()) })
	col.Subscribe(a.onSnapshot)
	col.SubscribeProcs(a.onProcs)
	return a
}

func (a *Agent) PCName() string {
	if n := strings.TrimSpace(a.Cfg.Settings().PCName); n != "" {
		return n
	}
	h, err := os.Hostname()
	if err != nil || h == "" {
		return "PC"
	}
	return h
}

func (a *Agent) Port() int { a.mu.Lock(); defer a.mu.Unlock(); return a.port }

func (a *Agent) ListenError() string { a.mu.Lock(); defer a.mu.Unlock(); return a.listenErr }

// ---------------------------------------------------------------- lifecycle

// StartNetwork (re)starts the TLS API and the UDP discovery responder using the configured port.
func (a *Agent) StartNetwork() {
	a.StopNetwork()
	s := a.Cfg.Settings()
	var ln net.Listener
	var err error
	port := s.Port
	for i := 0; i < 20; i++ { // fall back to the next free ports if busy
		ln, err = net.Listen("tcp4", fmt.Sprintf("0.0.0.0:%d", port+i))
		if err == nil {
			port += i
			break
		}
	}
	a.mu.Lock()
	if err != nil {
		a.listenErr = err.Error()
		a.mu.Unlock()
		log.Printf("listen failed: %v", err)
		return
	}
	a.listenErr = ""
	a.port = port
	tlsCfg := &tls.Config{Certificates: []tls.Certificate{a.Cert.Cert}, MinVersion: tls.VersionTLS12, NextProtos: []string{"http/1.1"}}
	srv := &http.Server{Handler: a.apiMux(), TLSConfig: tlsCfg, ReadHeaderTimeout: 10 * time.Second, IdleTimeout: 120 * time.Second,
		ErrorLog: log.New(io.Discard, "", 0)}
	a.tlsSrv = srv
	a.mu.Unlock()
	go func() {
		if err := srv.ServeTLS(ln, "", ""); err != nil && !errors.Is(err, http.ErrServerClosed) {
			log.Printf("api server stopped: %v", err)
		}
	}()
	log.Printf("API listening on :%d (fingerprint %s…)", port, a.Cert.Fingerprint[:8])
	if s.Discovery {
		a.startDiscovery(port)
	}
	a.UIHub.Publish("pairing", a.pairingInfo())
}

func (a *Agent) StopNetwork() {
	a.mu.Lock()
	srv, udp := a.tlsSrv, a.udp
	a.tlsSrv, a.udp = nil, nil
	sess := make([]*session, 0, len(a.sessions))
	for s := range a.sessions {
		sess = append(sess, s)
	}
	a.mu.Unlock()
	for _, s := range sess {
		s.close()
	}
	if srv != nil {
		ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
		_ = srv.Shutdown(ctx)
		cancel()
		_ = srv.Close()
	}
	if udp != nil {
		_ = udp.Close()
	}
}

func (a *Agent) startDiscovery(port int) {
	pc, err := net.ListenPacket("udp4", fmt.Sprintf("0.0.0.0:%d", port))
	if err != nil {
		log.Printf("discovery disabled: %v", err)
		return
	}
	a.mu.Lock()
	a.udp = pc
	a.mu.Unlock()
	go func() {
		buf := make([]byte, 512)
		for {
			n, addr, err := pc.ReadFrom(buf)
			if err != nil {
				return
			}
			if strings.TrimSpace(string(buf[:n])) != "PCPULSE?1" {
				continue
			}
			reply, _ := json.Marshal(a.helloInfo())
			_, _ = pc.WriteTo(reply, addr)
		}
	}()
}

// ---------------------------------------------------------------- shared info

func (a *Agent) helloInfo() map[string]any {
	return map[string]any{
		"app": "PcPulse", "api": APIVersion, "id": a.Cfg.PCID(), "name": a.PCName(), "version": a.Version,
		"fp": a.Cert.Fingerprint, "port": a.Port(), "os": "windows", "time": time.Now().UnixMilli(),
	}
}

func (a *Agent) perms() map[string]bool {
	s := a.Cfg.Settings()
	return map[string]bool{"control": s.AllowControl, "power": s.AllowPower, "screenshot": s.AllowScreenshot,
		"media": s.AllowMedia, "clipboard": s.AllowClipboard, "run": s.AllowRun}
}

// QRPayload builds the pcpulse:// URL encoded in the QR code.
func (a *Agent) QRPayload() (payload string, addrs []netinfo.Addr) {
	s := a.Cfg.Settings()
	all := netinfo.List()
	addrs = netinfo.ForQR(all, s.AdapterPref, 4)
	code, _, _ := a.Pair.Current()
	var ips []string
	for _, ad := range addrs {
		ips = append(ips, ad.IP)
	}
	q := url.Values{}
	q.Set("v", "1")
	q.Set("id", a.Cfg.PCID())
	q.Set("n", a.PCName())
	q.Set("p", fmt.Sprint(a.Port()))
	q.Set("h", strings.Join(ips, ","))
	q.Set("f", a.Cert.Fingerprint)
	q.Set("c", code)
	return "pcpulse://pair?" + q.Encode(), addrs
}

// ---------------------------------------------------------------- sessions (phones connected over WebSocket)

type DeviceView struct {
	ID       string `json:"id"`
	Name     string `json:"name"`
	Model    string `json:"model"`
	Created  int64  `json:"created"`
	LastSeen int64  `json:"lastSeen"`
	LastIP   string `json:"lastIp"`
	Online   bool   `json:"online"`
	Since    int64  `json:"since,omitempty"`
	Sessions int    `json:"sessions"`
}

func (a *Agent) deviceViews() []DeviceView {
	devs := a.Cfg.Devices()
	a.mu.Lock()
	defer a.mu.Unlock()
	out := make([]DeviceView, 0, len(devs))
	for _, d := range devs {
		v := DeviceView{ID: d.ID, Name: d.Name, Model: d.Model, Created: d.Created, LastSeen: d.LastSeen, LastIP: d.LastIP}
		for s := range a.sessions {
			if s.dev.ID == d.ID {
				v.Online = true
				v.Sessions++
				if v.Since == 0 || s.since.Unix() < v.Since {
					v.Since = s.since.Unix()
				}
				v.LastIP = s.ip
			}
		}
		out = append(out, v)
	}
	return out
}

func (a *Agent) OnlineCount() int {
	a.mu.Lock()
	defer a.mu.Unlock()
	seen := map[string]bool{}
	for s := range a.sessions {
		seen[s.dev.ID] = true
	}
	return len(seen)
}

func (a *Agent) addSession(s *session) {
	a.mu.Lock()
	a.sessions[s] = struct{}{}
	a.mu.Unlock()
	a.afterSessionChange(s, true)
}

func (a *Agent) removeSession(s *session) {
	a.mu.Lock()
	delete(a.sessions, s)
	a.mu.Unlock()
	a.afterSessionChange(s, false)
}

func (a *Agent) afterSessionChange(s *session, joined bool) {
	a.applyKeepAwake()
	a.UIHub.Publish("devices", a.deviceViews())
	a.UIHub.Publish("toast", map[string]any{"kind": map[bool]string{true: "connected", false: "disconnected"}[joined], "name": s.dev.Name})
	a.updateProcDemand()
}

// updateProcDemand tells the collector whether anyone needs the process list.
func (a *Agent) updateProcDemand() {}

func (a *Agent) KickDevice(id string) {
	a.mu.Lock()
	var kick []*session
	for s := range a.sessions {
		if s.dev.ID == id {
			kick = append(kick, s)
		}
	}
	a.mu.Unlock()
	for _, s := range kick {
		s.close()
	}
}

func (a *Agent) onSnapshot(snap metrics.Snapshot) {
	b, err := json.Marshal(snap)
	if err != nil {
		return
	}
	a.mu.Lock()
	for s := range a.sessions {
		if s.wantMetrics.Load() {
			s.send(b)
		}
	}
	a.mu.Unlock()
	if a.UIHub.Count() > 0 {
		a.UIHub.Publish("metrics", snap)
	}
}

func (a *Agent) onProcs(ps metrics.ProcSnapshot) {
	b, err := json.Marshal(ps)
	if err != nil {
		return
	}
	a.mu.Lock()
	for s := range a.sessions {
		if s.wantProcs.Load() {
			s.send(b)
		}
	}
	a.mu.Unlock()
}
