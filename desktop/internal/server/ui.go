package server

import (
	"context"
	"crypto/rand"
	"crypto/subtle"
	"crypto/tls"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"log"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"time"

	"pcpulse/internal/config"
	"pcpulse/internal/netinfo"
	"pcpulse/webui"
)

type uiServer struct {
	a      *Agent
	secret string
	port   int
	srv    *http.Server
}

// StartUI starts the loopback HTTP server that serves the desktop UI. It returns its URL (with the access key).
func (a *Agent) StartUI() (string, error) {
	ln, err := net.Listen("tcp4", "127.0.0.1:0")
	if err != nil {
		return "", err
	}
	kb := make([]byte, 16)
	_, _ = rand.Read(kb)
	u := &uiServer{a: a, secret: hex.EncodeToString(kb), port: ln.Addr().(*net.TCPAddr).Port}
	a.ui = u
	mux := http.NewServeMux()
	static, _ := fs.Sub(webui.FS, "dist")
	files := http.FileServer(http.FS(static))
	mux.Handle("GET /", u.guard(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		files.ServeHTTP(w, r)
	}))
	mux.HandleFunc("GET /ui/focus", u.guardKey(func(w http.ResponseWriter, r *http.Request) {
		if a.Shell != nil {
			a.Shell.ShowWindow()
		}
		w.WriteHeader(204)
	}))
	g := func(path string, h http.HandlerFunc) { mux.HandleFunc(path, u.guard(h)) }
	g("GET /ui/state", u.handleState)
	g("GET /ui/events", u.handleEvents)
	g("POST /ui/settings", u.handleSettings)
	g("POST /ui/pairing/refresh", func(w http.ResponseWriter, r *http.Request) { a.Pair.Refresh(); writeJSON(w, 200, a.pairingInfo()) })
	g("POST /ui/device/{id}/revoke", func(w http.ResponseWriter, r *http.Request) {
		id := r.PathValue("id")
		a.Cfg.RemoveDevice(id)
		a.KickDevice(id)
		a.UIHub.Publish("devices", a.deviceViews())
		writeJSON(w, 200, map[string]any{"ok": true})
	})
	g("POST /ui/device/{id}/rename", func(w http.ResponseWriter, r *http.Request) {
		var b struct {
			Name string `json:"name"`
		}
		if !decode(w, r, &b) {
			return
		}
		a.Cfg.RenameDevice(r.PathValue("id"), strings.TrimSpace(b.Name))
		a.UIHub.Publish("devices", a.deviceViews())
		writeJSON(w, 200, map[string]any{"ok": true})
	})
	g("POST /ui/approval/{id}", func(w http.ResponseWriter, r *http.Request) {
		var b struct {
			Allow bool `json:"allow"`
		}
		if !decode(w, r, &b) {
			return
		}
		writeJSON(w, 200, map[string]any{"ok": a.Appr.Resolve(r.PathValue("id"), b.Allow)})
	})
	g("POST /ui/firewall/fix", func(w http.ResponseWriter, r *http.Request) {
		if a.Shell == nil {
			apiErr(w, 400, "unsupported", "n/a")
			return
		}
		if err := a.Shell.FixFirewall(); err != nil {
			apiErr(w, 500, "failed", err.Error())
			return
		}
		writeJSON(w, 200, map[string]any{"ok": true})
	})
	g("POST /ui/driver/install", func(w http.ResponseWriter, r *http.Request) {
		if a.Shell == nil {
			apiErr(w, 400, "unsupported", "n/a")
			return
		}
		manual, err := a.Shell.InstallSensorDriver()
		if err != nil {
			apiErr(w, 500, "failed", err.Error())
			return
		}
		a.watchDriverInstall()
		writeJSON(w, 200, map[string]any{"ok": true, "manual": manual})
	})
	g("GET /ui/firewall", func(w http.ResponseWriter, r *http.Request) { writeJSON(w, 200, u.firewall()) })
	g("POST /ui/chrome", func(w http.ResponseWriter, r *http.Request) {
		var b struct {
			BG   string `json:"bg"`
			Dark bool   `json:"dark"`
		}
		if !decode(w, r, &b) {
			return
		}
		if a.Shell != nil {
			a.Shell.SetChrome(b.BG, b.Dark)
		}
		w.WriteHeader(204)
	})
	g("POST /ui/open", func(w http.ResponseWriter, r *http.Request) {
		var b struct {
			URL string `json:"url"`
		}
		if !decode(w, r, &b) {
			return
		}
		if (strings.HasPrefix(b.URL, "https://") || strings.HasPrefix(b.URL, "http://")) && a.Shell != nil {
			a.Shell.OpenURL(b.URL)
		}
		w.WriteHeader(204)
	})
	g("POST /ui/open-folder", func(w http.ResponseWriter, r *http.Request) {
		if a.Shell != nil {
			a.Shell.OpenFolder(a.Cfg.Dir)
		}
		w.WriteHeader(204)
	})
	g("POST /ui/admin-restart", func(w http.ResponseWriter, r *http.Request) {
		if a.Shell == nil {
			apiErr(w, 400, "unsupported", "n/a")
			return
		}
		if err := a.Shell.RestartAsAdmin(); err != nil {
			apiErr(w, 500, "failed", err.Error())
			return
		}
		writeJSON(w, 200, map[string]any{"ok": true})
	})
	g("POST /ui/quit", func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(204)
		go func() {
			time.Sleep(150 * time.Millisecond)
			if a.Shell != nil {
				a.Shell.Quit()
			}
		}()
	})
	g("GET /ui/info", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, map[string]any{"hw": a.HW.Get(r.URL.Query().Get("refresh") == "1"), "agent": a.agentInfo()})
	})
	g("GET /ui/history", func(w http.ResponseWriter, r *http.Request) { writeJSON(w, 200, a.Col.History()) })
	g("GET /ui/logs", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, map[string]any{"lines": a.Logs.Lines()})
	})
	g("POST /ui/selftest", u.handleSelfTest)
	g("POST /ui/disconnect-all", func(w http.ResponseWriter, r *http.Request) {
		for _, d := range a.deviceViews() {
			if d.Online {
				a.KickDevice(d.ID)
			}
		}
		writeJSON(w, 200, map[string]any{"ok": true})
	})

	u.srv = &http.Server{Handler: mux, ReadHeaderTimeout: 10 * time.Second}
	go func() { _ = u.srv.Serve(ln) }()
	// instance file lets a second launch find and focus this instance
	info, _ := json.Marshal(map[string]any{"port": u.port, "key": u.secret, "pid": os.Getpid()})
	_ = os.WriteFile(filepath.Join(a.Cfg.Dir, "instance.json"), info, 0o600)
	return fmt.Sprintf("http://127.0.0.1:%d/?k=%s", u.port, u.secret), nil
}

// watchDriverInstall waits for the sensor driver to appear and then restarts the sensor helper so it gets picked up.
func (a *Agent) watchDriverInstall() {
	if !a.driverWatch.CompareAndSwap(false, true) {
		return
	}
	go func() {
		defer a.driverWatch.Store(false)
		for i := 0; i < 200; i++ { // up to 10 minutes
			time.Sleep(3 * time.Second)
			if a.Shell.SensorDriverInstalled() {
				time.Sleep(3 * time.Second) // let the installer finish
				s := a.Cfg.Settings()
				a.Src.Stop()
				a.Src.Start(s.UpdateIntervalMs, s.AdvancedSensors)
				log.Printf("sensor driver installed, sensors restarted")
				return
			}
		}
	}()
}

func (a *Agent) StopUI() {
	if a.ui != nil {
		_ = os.Remove(filepath.Join(a.Cfg.Dir, "instance.json"))
		_ = a.ui.srv.Close()
	}
}

func (u *uiServer) hostOK(r *http.Request) bool {
	return r.Host == fmt.Sprintf("127.0.0.1:%d", u.port) || r.Host == fmt.Sprintf("localhost:%d", u.port)
}

func (u *uiServer) keyOK(k string) bool {
	return subtle.ConstantTimeCompare([]byte(k), []byte(u.secret)) == 1
}

// guard requires the per-run secret (cookie) and a loopback Host header (anti DNS-rebinding / CSRF).
func (u *uiServer) guard(h http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if !u.hostOK(r) {
			http.Error(w, "forbidden", 403)
			return
		}
		if k := r.URL.Query().Get("k"); k != "" && u.keyOK(k) {
			http.SetCookie(w, &http.Cookie{Name: "pcp", Value: u.secret, Path: "/", HttpOnly: true, SameSite: http.SameSiteStrictMode})
			http.Redirect(w, r, "/", http.StatusFound)
			return
		}
		c, err := r.Cookie("pcp")
		if err != nil || !u.keyOK(c.Value) {
			http.Error(w, "forbidden", 403)
			return
		}
		h(w, r)
	}
}

func (u *uiServer) guardKey(h http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if !u.hostOK(r) || !u.keyOK(r.URL.Query().Get("k")) {
			http.Error(w, "forbidden", 403)
			return
		}
		h(w, r)
	}
}

func (u *uiServer) firewall() map[string]any {
	ok, detail := true, ""
	if u.a.Shell != nil {
		ok, detail = u.a.Shell.FirewallStatus()
	}
	return map[string]any{"ok": ok, "detail": detail}
}

func (a *Agent) pairingInfo() map[string]any {
	payload, addrs := a.QRPayload()
	_, manual, exp := a.Pair.Current()
	svg, _ := QRSVG(payload)
	return map[string]any{
		"svg": svg, "payload": payload, "manual": manual, "expiresAt": exp.UnixMilli(), "lifetimeSec": a.Cfg.Settings().QRLifetimeSec,
		"port": a.Port(), "addrs": addrs, "fingerprint": a.Cert.Fingerprint, "listenError": a.ListenError(),
		"allAddrs": netinfo.List(),
	}
}

func (u *uiServer) handleState(w http.ResponseWriter, r *http.Request) {
	a := u.a
	autostart := false
	admin := false
	if a.Shell != nil {
		autostart, admin = a.Shell.AutostartEnabled(), a.Shell.IsAdmin()
	}
	writeJSON(w, 200, map[string]any{
		"version": a.Version, "pc": a.helloInfo(), "pairing": a.pairingInfo(), "devices": a.deviceViews(),
		"settings": a.Cfg.Settings(), "approvals": a.Appr.List(), "firewall": u.firewall(), "autostart": autostart, "admin": admin,
		"sensors": a.Col.Last().Sensors, "metrics": a.Col.Last(), "dir": a.Cfg.Dir, "uptimeSec": int(time.Since(a.Started).Seconds()),
		"goos": goos(),
	})
}

func (u *uiServer) handleEvents(w http.ResponseWriter, r *http.Request) {
	fl, ok := w.(http.Flusher)
	if !ok {
		http.Error(w, "stream unsupported", 500)
		return
	}
	w.Header().Set("Content-Type", "text/event-stream")
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("X-Accel-Buffering", "no")
	ch, unsub := u.a.UIHub.Subscribe()
	defer unsub()
	fmt.Fprint(w, ": hello\n\n")
	fl.Flush()
	tick := time.NewTicker(15 * time.Second)
	defer tick.Stop()
	for {
		select {
		case <-r.Context().Done():
			return
		case b := <-ch:
			fmt.Fprintf(w, "data: %s\n\n", b)
			fl.Flush()
		case <-tick.C:
			fmt.Fprint(w, ": keepalive\n\n")
			fl.Flush()
			// QR may have expired silently
			u.a.Pair.Current()
		}
	}
}

func (u *uiServer) handleSettings(w http.ResponseWriter, r *http.Request) {
	a := u.a
	var patch map[string]json.RawMessage
	if !decode(w, r, &patch) {
		return
	}
	before := a.Cfg.Settings()
	after := a.Cfg.Update(func(s *config.Settings) {
		cur, _ := json.Marshal(s)
		var m map[string]json.RawMessage
		_ = json.Unmarshal(cur, &m)
		for k, v := range patch {
			if _, known := m[k]; known {
				m[k] = v
			}
		}
		merged, _ := json.Marshal(m)
		var next config.Settings
		if json.Unmarshal(merged, &next) == nil {
			*s = next
		}
	})
	if after.Port != before.Port || after.Discovery != before.Discovery {
		a.StartNetwork()
	}
	if after.UpdateIntervalMs != before.UpdateIntervalMs || after.AdvancedSensors != before.AdvancedSensors {
		a.Src.Start(after.UpdateIntervalMs, after.AdvancedSensors)
	}
	if after.StartWithWindows != before.StartWithWindows && a.Shell != nil {
		if err := a.Shell.SetAutostart(after.StartWithWindows); err != nil {
			log.Printf("autostart: %v", err)
		}
	}
	if after.PCName != before.PCName || after.AdapterPref != before.AdapterPref || after.QRLifetimeSec != before.QRLifetimeSec {
		a.UIHub.Publish("pairing", a.pairingInfo())
	}
	a.applyKeepAwake()
	a.UIHub.Publish("settings", after)
	writeJSON(w, 200, after)
}

// handleSelfTest connects to every advertised address from this machine to prove the API answers over TLS with the pinned certificate.
func (u *uiServer) handleSelfTest(w http.ResponseWriter, r *http.Request) {
	a := u.a
	type res struct {
		IP    string `json:"ip"`
		OK    bool   `json:"ok"`
		Ms    int64  `json:"ms"`
		Error string `json:"error,omitempty"`
	}
	var out []res
	_, addrs := a.QRPayload()
	client := &http.Client{Timeout: 3 * time.Second, Transport: &http.Transport{TLSClientConfig: &tls.Config{InsecureSkipVerify: true}}}
	for _, ad := range addrs {
		t0 := time.Now()
		resp, err := client.Get(fmt.Sprintf("https://%s:%d/api/hello", ad.IP, a.Port()))
		rr := res{IP: ad.IP, Ms: time.Since(t0).Milliseconds()}
		if err != nil {
			rr.Error = err.Error()
		} else {
			_, _ = io.Copy(io.Discard, resp.Body)
			resp.Body.Close()
			rr.OK = resp.StatusCode == 200
		}
		out = append(out, rr)
	}
	writeJSON(w, 200, map[string]any{"results": out, "port": a.Port(), "listenError": a.ListenError(), "firewall": u.firewall()})
}

var _ = context.Background
