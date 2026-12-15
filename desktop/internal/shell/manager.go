// Package shell contains the OS integration of the desktop app: window, tray, firewall, autostart, elevation.
package shell

import (
	"os"
	"sync/atomic"
)

// Manager implements server.Shell.
type Manager struct {
	exe      string
	cfgDir   string
	quitting atomic.Bool
	onQuit   func()
	// MinimizeToTray reports the current setting.
	MinimizeToTray func() bool
	// Language returns "ru" or "en" for tray labels.
	Language func() string
	// OnlineCount returns number of connected phones for tray text.
	OnlineCount func() int

	// platform state (set by Run)
	showFallback func()
	trayReady    func()
}

func New(cfgDir string, onQuit func()) *Manager {
	exe, _ := os.Executable()
	return &Manager{exe: exe, cfgDir: cfgDir, onQuit: onQuit}
}

func (m *Manager) Exe() string { return m.exe }

// OnQuit registers the cleanup callback run when the app is quitting.
func (m *Manager) OnQuit(f func()) { m.onQuit = f }

func (m *Manager) Quit() {
	if m.quitting.Swap(true) {
		return
	}
	m.quit()
	if m.onQuit != nil {
		m.onQuit()
	}
}

func tr(lang, ru, en string) string {
	if lang == "en" {
		return en
	}
	return ru
}
