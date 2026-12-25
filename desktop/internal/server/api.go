package server

import (
	"context"
	"encoding/json"
	"image"
	"log"
	"net"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"github.com/coder/websocket"

	"pcpulse/internal/config"
	"pcpulse/internal/system"
)

type ctxKey int

const devKey ctxKey = 1

func writeJSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}

func apiErr(w http.ResponseWriter, status int, code, msg string) {
	writeJSON(w, status, map[string]any{"error": code, "message": msg})
}

func clientIP(r *http.Request) string {
	h, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		return r.RemoteAddr
	}
	return h
}

func (a *Agent) apiMux() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /api/hello", func(w http.ResponseWriter, r *http.Request) { writeJSON(w, 200, a.helloInfo()) })
	mux.HandleFunc("POST /api/pair", a.handlePair)

	auth := func(h http.HandlerFunc) http.HandlerFunc { return a.requireAuth(h) }
	mux.HandleFunc("GET /api/ws", auth(a.handleWS))
	mux.HandleFunc("GET /api/info", auth(func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, map[string]any{"hw": a.HW.Get(r.URL.Query().Get("refresh") == "1"), "perms": a.perms(), "pc": a.helloInfo(), "agent": a.agentInfo()})
	}))
	mux.HandleFunc("GET /api/state", auth(func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, map[string]any{"metrics": a.Col.Last(), "perms": a.perms()})
	}))
	mux.HandleFunc("GET /api/history", auth(func(w http.ResponseWriter, r *http.Request) { writeJSON(w, 200, a.Col.History()) }))
	mux.HandleFunc("GET /api/processes", auth(func(w http.ResponseWriter, r *http.Request) { writeJSON(w, 200, a.Col.LastProcs()) }))
	mux.HandleFunc("GET /api/process/{pid}", auth(func(w http.ResponseWriter, r *http.Request) {
		pid, ok := pidParam(w, r)
		if !ok {
			return
		}
		d, found := a.Col.ProcDetail(pid)
		if !found {
			apiErr(w, 404, "not_found", "process not found")
			return
		}
		writeJSON(w, 200, d)
	}))
	mux.HandleFunc("POST /api/process/{pid}/{action}", auth(a.handleProcAction))
	mux.HandleFunc("POST /api/power", auth(a.handlePower))
	mux.HandleFunc("POST /api/media", auth(a.handleMedia))
	mux.HandleFunc("GET /api/screenshot", auth(a.handleScreenshot))
	mux.HandleFunc("GET /api/clipboard", auth(a.handleClipboardGet))
	mux.HandleFunc("POST /api/clipboard", auth(a.handleClipboardSet))
	mux.HandleFunc("POST /api/run", auth(a.handleRun))
	mux.HandleFunc("POST /api/message", auth(a.handleMessage))
	mux.HandleFunc("POST /api/unpair", auth(func(w http.ResponseWriter, r *http.Request) {
		dev := r.Context().Value(devKey).(config.Device)
		a.Cfg.RemoveDevice(dev.ID)
		a.KickDevice(dev.ID)
		a.UIHub.Publish("devices", a.deviceViews())
		writeJSON(w, 200, map[string]any{"ok": true})
	}))
	return mux
}

func (a *Agent) agentInfo() map[string]any {
	st := a.Col.Last().Sensors
	return map[string]any{"version": a.Version, "api": APIVersion, "admin": st.Admin, "sensors": st, "uptimeSec": int(time.Since(a.Started).Seconds())}
}

func bearer(r *http.Request) string {
	h := r.Header.Get("Authorization")
	if strings.HasPrefix(h, "Bearer ") {
		return strings.TrimSpace(h[7:])
	}
	return ""
}

func (a *Agent) requireAuth(next http.HandlerFunc) http.HandlerFunc {
	var touchMu sync.Mutex
	lastTouch := map[string]time.Time{}
	return func(w http.ResponseWriter, r *http.Request) {
		dev, ok := a.Cfg.Authenticate(bearer(r))
		if !ok {
			apiErr(w, 401, "invalid_token", "device is not paired or was removed on the PC")
			return
		}
		touchMu.Lock()
		if time.Since(lastTouch[dev.ID]) > time.Minute {
			lastTouch[dev.ID] = time.Now()
			go a.Cfg.Touch(dev.ID, clientIP(r))
		}
		touchMu.Unlock()
		next(w, r.WithContext(context.WithValue(r.Context(), devKey, dev)))
	}
}

func decode(w http.ResponseWriter, r *http.Request, v any) bool {
	r.Body = http.MaxBytesReader(w, r.Body, 1<<20)
	if err := json.NewDecoder(r.Body).Decode(v); err != nil {
		apiErr(w, 400, "bad_request", "invalid JSON body")
		return false
	}
	return true
}

func pidParam(w http.ResponseWriter, r *http.Request) (int32, bool) {
	v, err := strconv.Atoi(r.PathValue("pid"))
	if err != nil || v < 0 {
		apiErr(w, 400, "bad_request", "invalid pid")
		return 0, false
	}
	return int32(v), true
}

// ---------------------------------------------------------------- pairing

func (a *Agent) handlePair(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Code       string `json:"code"`
		DeviceID   string `json:"deviceId"`
		DeviceName string `json:"deviceName"`
		Model      string `json:"model"`
	}
	if !decode(w, r, &req) {
		return
	}
	if len(req.DeviceID) < 8 || len(req.DeviceID) > 64 {
		apiErr(w, 400, "bad_request", "deviceId required")
		return
	}
	name := strings.TrimSpace(req.DeviceName)
	if name == "" {
		name = "Android"
	}
	if len(name) > 60 {
		name = name[:60]
	}
	switch a.Pair.Begin(req.Code) {
	case PairInvalid:
		apiErr(w, 401, "code_invalid", "pairing code is invalid")
		return
	case PairExpired:
		apiErr(w, 401, "code_expired", "pairing code expired — refresh the QR code on the PC")
		return
	case PairBusy:
		apiErr(w, 409, "busy", "another device is being paired right now")
		return
	}
	defer a.Pair.Finish()
	ip := clientIP(r)
	if a.Cfg.Settings().RequireApproval {
		id := config.RandomID(6)
		ch := a.Appr.Add(id, map[string]any{"name": name, "model": req.Model, "ip": ip})
		defer a.Appr.Remove(id)
		a.UIHub.Publish("approval", map[string]any{"id": id, "name": name, "model": req.Model, "ip": ip})
		if a.Shell != nil {
			a.Shell.ShowWindow()
		}
		select {
		case ok := <-ch:
			if !ok {
				apiErr(w, 403, "denied", "the PC owner denied this device")
				return
			}
		case <-time.After(75 * time.Second):
			a.UIHub.Publish("approval-timeout", map[string]any{"id": id})
			apiErr(w, 408, "approval_timeout", "nobody approved the device on the PC in time")
			return
		case <-r.Context().Done():
			a.UIHub.Publish("approval-timeout", map[string]any{"id": id})
			return
		}
	}
	dev, token := a.Cfg.AddDevice(req.DeviceID, name, req.Model, ip)
	log.Printf("paired device %q (%s) from %s", dev.Name, dev.ID[:8], ip)
	a.UIHub.Publish("devices", a.deviceViews())
	a.UIHub.Publish("toast", map[string]any{"kind": "paired", "name": dev.Name})
	writeJSON(w, 200, map[string]any{"token": token, "pc": a.helloInfo(), "perms": a.perms()})
}

// ---------------------------------------------------------------- actions

func (a *Agent) handleProcAction(w http.ResponseWriter, r *http.Request) {
	if !a.Cfg.Settings().AllowControl {
		apiErr(w, 403, "forbidden", "process control is disabled on the PC")
		return
	}
	pid, ok := pidParam(w, r)
	if !ok {
		return
	}
	var err error
	switch r.PathValue("action") {
	case "kill":
		var b struct {
			Tree bool `json:"tree"`
		}
		_ = json.NewDecoder(r.Body).Decode(&b)
		err = system.Kill(pid, b.Tree)
	case "priority":
		var b struct {
			Level string `json:"level"`
		}
		if !decode(w, r, &b) {
			return
		}
		err = system.SetPriority(pid, strings.ToLower(b.Level))
	case "suspend":
		err = system.Suspend(pid)
	case "resume":
		err = system.Resume(pid)
	default:
		apiErr(w, 404, "not_found", "unknown action")
		return
	}
	dev := r.Context().Value(devKey).(config.Device)
	log.Printf("process %s pid=%d by %q: %v", r.PathValue("action"), pid, dev.Name, err)
	respondResult(w, err)
}

func respondResult(w http.ResponseWriter, err error) {
	switch err {
	case nil:
		writeJSON(w, 200, map[string]any{"ok": true})
	case system.ErrProtected:
		apiErr(w, 403, "protected", "this process is protected by Windows")
	case system.ErrDenied:
		apiErr(w, 403, "access_denied", "access denied — run PcPulse as administrator to control this process")
	case system.ErrNotFound:
		apiErr(w, 404, "not_found", "process no longer exists")
	case system.ErrUnsupported:
		apiErr(w, 400, "unsupported", "not supported")
	default:
		apiErr(w, 500, "failed", err.Error())
	}
}

func (a *Agent) handlePower(w http.ResponseWriter, r *http.Request) {
	if !a.Cfg.Settings().AllowPower {
		apiErr(w, 403, "forbidden", "power control is disabled on the PC")
		return
	}
	var b struct {
		Action string `json:"action"`
		Delay  int    `json:"delay"`
	}
	if !decode(w, r, &b) {
		return
	}
	dev := r.Context().Value(devKey).(config.Device)
	log.Printf("power %s (delay %d) requested by %q", b.Action, b.Delay, dev.Name)
	switch b.Action {
	case "sleep", "hibernate", "logoff", "screen_off":
		// Answer first: these calls block until the PC wakes up or take the network down.
		respondResult(w, nil)
		if f, ok := w.(http.Flusher); ok {
			f.Flush()
		}
		go func() {
			time.Sleep(700 * time.Millisecond)
			if err := system.Power(b.Action, b.Delay); err != nil {
				log.Printf("power %s failed: %v", b.Action, err)
			}
		}()
	default:
		respondResult(w, system.Power(b.Action, b.Delay))
	}
}

func (a *Agent) handleMedia(w http.ResponseWriter, r *http.Request) {
	if !a.Cfg.Settings().AllowMedia {
		apiErr(w, 403, "forbidden", "media control is disabled on the PC")
		return
	}
	var b struct {
		Key    string `json:"key"`
		Repeat int    `json:"repeat"`
	}
	if !decode(w, r, &b) {
		return
	}
	respondResult(w, system.MediaKey(b.Key, b.Repeat))
}

func (a *Agent) handleScreenshot(w http.ResponseWriter, r *http.Request) {
	if !a.Cfg.Settings().AllowScreenshot {
		apiErr(w, 403, "forbidden", "screenshots are disabled on the PC")
		return
	}
	q := r.URL.Query()
	width, _ := strconv.Atoi(q.Get("w"))
	quality, _ := strconv.Atoi(q.Get("q"))
	if width <= 0 || width > 3840 {
		width = 1280
	}
	var rect *image.Rectangle
	if mi, err := strconv.Atoi(q.Get("monitor")); err == nil && mi >= 0 {
		rect = a.monitorRect(mi)
	}
	data, iw, ih, err := system.Screenshot(rect, width, quality)
	if err != nil {
		apiErr(w, 500, "failed", err.Error())
		return
	}
	w.Header().Set("Content-Type", "image/jpeg")
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("X-Image-Width", strconv.Itoa(iw))
	w.Header().Set("X-Image-Height", strconv.Itoa(ih))
	_, _ = w.Write(data)
}

func (a *Agent) monitorRect(idx int) *image.Rectangle {
	info := a.HW.Get(false)
	mons, _ := info["monitors"].([]map[string]any)
	if idx >= len(mons) {
		return nil
	}
	cur, _ := mons[idx]["current"].(map[string]any)
	if cur == nil {
		return nil
	}
	f := func(k string) int { v, _ := cur[k].(float64); return int(v) }
	if f("w") == 0 {
		return nil
	}
	r := image.Rect(f("x"), f("y"), f("x")+f("w"), f("y")+f("h"))
	return &r
}

func (a *Agent) handleClipboardGet(w http.ResponseWriter, r *http.Request) {
	if !a.Cfg.Settings().AllowClipboard {
		apiErr(w, 403, "forbidden", "clipboard sharing is disabled on the PC")
		return
	}
	t, err := system.GetClipboard()
	if err != nil {
		apiErr(w, 500, "failed", err.Error())
		return
	}
	if len(t) > 100000 {
		t = t[:100000]
	}
	writeJSON(w, 200, map[string]any{"text": t})
}

func (a *Agent) handleClipboardSet(w http.ResponseWriter, r *http.Request) {
	if !a.Cfg.Settings().AllowClipboard {
		apiErr(w, 403, "forbidden", "clipboard sharing is disabled on the PC")
		return
	}
	var b struct {
		Text string `json:"text"`
	}
	if !decode(w, r, &b) {
		return
	}
	respondResult(w, system.SetClipboard(b.Text))
}

func (a *Agent) handleRun(w http.ResponseWriter, r *http.Request) {
	if !a.Cfg.Settings().AllowRun {
		apiErr(w, 403, "forbidden", "remote launch is disabled on the PC (enable it in PcPulse settings)")
		return
	}
	var b struct {
		Command string `json:"command"`
	}
	if !decode(w, r, &b) {
		return
	}
	dev := r.Context().Value(devKey).(config.Device)
	log.Printf("run %q requested by %q", b.Command, dev.Name)
	respondResult(w, system.Run(b.Command))
}

func (a *Agent) handleMessage(w http.ResponseWriter, r *http.Request) {
	var b struct {
		Title string `json:"title"`
		Text  string `json:"text"`
	}
	if !decode(w, r, &b) {
		return
	}
	dev := r.Context().Value(devKey).(config.Device)
	if len(b.Text) > 2000 {
		b.Text = b.Text[:2000]
	}
	a.UIHub.Publish("message", map[string]any{"from": dev.Name, "title": b.Title, "text": b.Text})
	if a.Shell != nil {
		a.Shell.ShowWindow()
	}
	writeJSON(w, 200, map[string]any{"ok": true})
}

func (a *Agent) applyKeepAwake() {
	system.KeepAwake(a.Cfg.Settings().KeepAwake && a.OnlineCount() > 0)
}

// ---------------------------------------------------------------- websocket session

type session struct {
	a           *Agent
	dev         config.Device
	ip          string
	since       time.Time
	conn        *websocket.Conn
	out         chan []byte
	cancel      context.CancelFunc
	wantMetrics atomic.Bool
	wantProcs   atomic.Bool
	closeOnce   sync.Once
}

func (s *session) send(b []byte) {
	select {
	case s.out <- b:
	default: // client too slow: drop frame rather than block the collector
	}
}

func (s *session) close() {
	s.closeOnce.Do(func() {
		s.cancel()
		_ = s.conn.Close(websocket.StatusGoingAway, "bye")
	})
}

func (s *session) setProcs(on bool) {
	if s.wantProcs.Swap(on) != on {
		if on {
			s.a.Col.WantProcs(1)
		} else {
			s.a.Col.WantProcs(-1)
		}
	}
}

func (a *Agent) handleWS(w http.ResponseWriter, r *http.Request) {
	dev := r.Context().Value(devKey).(config.Device)
	conn, err := websocket.Accept(w, r, &websocket.AcceptOptions{InsecureSkipVerify: true})
	if err != nil {
		return
	}
	conn.SetReadLimit(64 << 10)
	ctx, cancel := context.WithCancel(context.Background())
	s := &session{a: a, dev: dev, ip: clientIP(r), since: time.Now(), conn: conn, out: make(chan []byte, 32), cancel: cancel}
	s.wantMetrics.Store(true)
	a.addSession(s)
	defer func() {
		s.setProcs(false)
		a.removeSession(s)
		s.close()
	}()

	hello, _ := json.Marshal(map[string]any{"t": "hello", "pc": a.helloInfo(), "perms": a.perms(), "agent": a.agentInfo(), "device": dev.Name})
	s.send(hello)
	if last := a.Col.Last(); last.TS != 0 {
		if b, err := json.Marshal(last); err == nil {
			s.send(b)
		}
	}

	// writer
	go func() {
		ping := time.NewTicker(15 * time.Second)
		defer ping.Stop()
		for {
			select {
			case <-ctx.Done():
				return
			case b := <-s.out:
				wctx, c := context.WithTimeout(ctx, 8*time.Second)
				err := conn.Write(wctx, websocket.MessageText, b)
				c()
				if err != nil {
					s.close()
					return
				}
			case <-ping.C:
				pctx, c := context.WithTimeout(ctx, 8*time.Second)
				err := conn.Ping(pctx)
				c()
				if err != nil {
					s.close()
					return
				}
			}
		}
	}()

	// reader
	for {
		_, data, err := conn.Read(ctx)
		if err != nil {
			return
		}
		var m struct {
			Op      string `json:"op"`
			Metrics *bool  `json:"metrics"`
			Procs   *bool  `json:"procs"`
		}
		if json.Unmarshal(data, &m) != nil {
			continue
		}
		switch m.Op {
		case "sub":
			if m.Metrics != nil {
				s.wantMetrics.Store(*m.Metrics)
			}
			if m.Procs != nil {
				s.setProcs(*m.Procs)
				if *m.Procs {
					if last := a.Col.LastProcs(); last.TS != 0 {
						if b, err := json.Marshal(last); err == nil {
							s.send(b)
						}
					}
				}
			}
		case "ping":
			s.send([]byte(`{"t":"pong"}`))
		}
	}
}
