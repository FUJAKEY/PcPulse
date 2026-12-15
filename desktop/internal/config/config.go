// Package config persists user settings and paired devices.
package config

import (
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"os"
	"path/filepath"
	"sync"
	"time"
)

const DefaultPort = 47821

// Settings are user-editable options (exposed 1:1 to the desktop UI).
type Settings struct {
	Language         string `json:"language"` // ru | en
	Theme            string `json:"theme"`
	Accent           string `json:"accent"`
	PCName           string `json:"pcName"`
	Port             int    `json:"port"`
	QRLifetimeSec    int    `json:"qrLifetimeSec"`
	RequireApproval  bool   `json:"requireApproval"`
	AllowControl     bool   `json:"allowControl"` // kill / priority / suspend
	AllowPower       bool   `json:"allowPower"`
	AllowScreenshot  bool   `json:"allowScreenshot"`
	AllowMedia       bool   `json:"allowMedia"`
	AllowClipboard   bool   `json:"allowClipboard"`
	AllowRun         bool   `json:"allowRun"`
	MinimizeToTray   bool   `json:"minimizeToTray"`
	StartWithWindows bool   `json:"startWithWindows"`
	UpdateIntervalMs int    `json:"updateIntervalMs"`
	AdvancedSensors  bool   `json:"advancedSensors"`
	Discovery        bool   `json:"discovery"`
	KeepAwake        bool   `json:"keepAwake"`
	Animations       bool   `json:"animations"`
	TempUnit         string `json:"tempUnit"`    // C | F
	AdapterPref      string `json:"adapterPref"` // "" = auto, otherwise interface name
	Compact          bool   `json:"compact"`
}

func DefaultSettings() Settings {
	return Settings{
		Language: "ru", Theme: "aurora", Accent: "", PCName: "",
		Port: DefaultPort, QRLifetimeSec: 180, RequireApproval: true,
		AllowControl: true, AllowPower: true, AllowScreenshot: true, AllowMedia: true,
		AllowClipboard: true, AllowRun: false, MinimizeToTray: true,
		StartWithWindows: false, UpdateIntervalMs: 1000,
		AdvancedSensors: true, Discovery: true, KeepAwake: false, Animations: true,
		TempUnit: "C",
	}
}

// Device is a paired phone.
type Device struct {
	ID        string `json:"id"`
	Name      string `json:"name"`
	Model     string `json:"model"`
	TokenHash string `json:"tokenHash"`
	Created   int64  `json:"created"`
	LastSeen  int64  `json:"lastSeen"`
	LastIP    string `json:"lastIp"`
}

type file struct {
	Settings Settings `json:"settings"`
	Devices  []Device `json:"devices"`
	PCID     string   `json:"pcId"`
}

// Store is a thread-safe persisted config.
type Store struct {
	mu   sync.RWMutex
	Dir  string
	data file
}

func Dir() string {
	base, err := os.UserConfigDir()
	if err != nil || base == "" {
		base = os.TempDir()
	}
	d := filepath.Join(base, "PcPulse")
	_ = os.MkdirAll(d, 0o700)
	return d
}

func Open(dir string) *Store {
	s := &Store{Dir: dir}
	s.data.Settings = DefaultSettings()
	if b, err := os.ReadFile(filepath.Join(dir, "config.json")); err == nil {
		var f file
		f.Settings = DefaultSettings() // missing keys keep defaults
		if json.Unmarshal(b, &f) == nil {
			s.data = f
		}
	}
	if s.data.PCID == "" {
		s.data.PCID = RandomID(8)
		s.saveLocked()
	}
	s.sanitize()
	return s
}

func (s *Store) sanitize() {
	st := &s.data.Settings
	if st.Port < 1024 || st.Port > 65535 {
		st.Port = DefaultPort
	}
	if st.QRLifetimeSec < 30 {
		st.QRLifetimeSec = 30
	}
	if st.QRLifetimeSec > 3600 {
		st.QRLifetimeSec = 3600
	}
	if st.UpdateIntervalMs < 500 {
		st.UpdateIntervalMs = 500
	}
	if st.UpdateIntervalMs > 5000 {
		st.UpdateIntervalMs = 5000
	}
	if st.Language != "en" {
		st.Language = "ru"
	}
	if st.TempUnit != "F" {
		st.TempUnit = "C"
	}
}

func (s *Store) saveLocked() {
	b, err := json.MarshalIndent(s.data, "", "  ")
	if err != nil {
		return
	}
	tmp := filepath.Join(s.Dir, "config.json.tmp")
	if os.WriteFile(tmp, b, 0o600) == nil {
		_ = os.Rename(tmp, filepath.Join(s.Dir, "config.json"))
	}
}

func (s *Store) PCID() string { s.mu.RLock(); defer s.mu.RUnlock(); return s.data.PCID }

func (s *Store) Settings() Settings { s.mu.RLock(); defer s.mu.RUnlock(); return s.data.Settings }

func (s *Store) Update(fn func(*Settings)) Settings {
	s.mu.Lock()
	defer s.mu.Unlock()
	fn(&s.data.Settings)
	s.sanitize()
	s.saveLocked()
	return s.data.Settings
}

func (s *Store) Devices() []Device {
	s.mu.RLock()
	defer s.mu.RUnlock()
	out := make([]Device, len(s.data.Devices))
	copy(out, s.data.Devices)
	return out
}

func HashToken(t string) string {
	h := sha256.Sum256([]byte(t))
	return hex.EncodeToString(h[:])
}

// AddDevice registers a device (replacing one with the same ID) and returns a fresh token.
func (s *Store) AddDevice(id, name, model, ip string) (Device, string) {
	token := RandomToken()
	s.mu.Lock()
	defer s.mu.Unlock()
	d := Device{ID: id, Name: name, Model: model, TokenHash: HashToken(token), Created: time.Now().Unix(), LastSeen: time.Now().Unix(), LastIP: ip}
	replaced := false
	for i := range s.data.Devices {
		if s.data.Devices[i].ID == id {
			s.data.Devices[i] = d
			replaced = true
		}
	}
	if !replaced {
		s.data.Devices = append(s.data.Devices, d)
	}
	s.saveLocked()
	return d, token
}

// Authenticate returns the device that owns the bearer token.
func (s *Store) Authenticate(token string) (Device, bool) {
	if token == "" {
		return Device{}, false
	}
	h := HashToken(token)
	s.mu.RLock()
	defer s.mu.RUnlock()
	for _, d := range s.data.Devices {
		if subtle.ConstantTimeCompare([]byte(d.TokenHash), []byte(h)) == 1 {
			return d, true
		}
	}
	return Device{}, false
}

func (s *Store) Touch(id, ip string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for i := range s.data.Devices {
		if s.data.Devices[i].ID == id {
			s.data.Devices[i].LastSeen = time.Now().Unix()
			s.data.Devices[i].LastIP = ip
		}
	}
	s.saveLocked()
}

func (s *Store) RemoveDevice(id string) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	for i := range s.data.Devices {
		if s.data.Devices[i].ID == id {
			s.data.Devices = append(s.data.Devices[:i], s.data.Devices[i+1:]...)
			s.saveLocked()
			return true
		}
	}
	return false
}

func (s *Store) RenameDevice(id, name string) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for i := range s.data.Devices {
		if s.data.Devices[i].ID == id {
			s.data.Devices[i].Name = name
		}
	}
	s.saveLocked()
}

func RandomToken() string {
	b := make([]byte, 32)
	_, _ = rand.Read(b)
	return base64.RawURLEncoding.EncodeToString(b)
}

func RandomID(n int) string {
	b := make([]byte, n)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}
