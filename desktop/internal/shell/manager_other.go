//go:build !windows

package shell

import (
	"log"
	"os"
	"os/signal"
	"syscall"
)

// Development stubs: the agent runs headless on Linux/macOS; open the printed URL in a browser.

func (m *Manager) quit() {}

func (m *Manager) Run(url string, startHidden bool) {
	log.Printf("UI available at %s", url)
	ch := make(chan os.Signal, 1)
	signal.Notify(ch, os.Interrupt, syscall.SIGTERM)
	<-ch
	m.Quit()
}

func (m *Manager) ShowWindow()                        {}
func (m *Manager) SetChrome(bg string, d bool)        {}
func (m *Manager) OpenURL(u string)                   { log.Printf("open: %s", u) }
func (m *Manager) OpenFolder(p string)                { log.Printf("open folder: %s", p) }
func (m *Manager) IsAdmin() bool                      { return os.Geteuid() == 0 }
func (m *Manager) RestartAsAdmin() error              { return os.ErrInvalid }
func (m *Manager) FirewallStatus() (bool, string)     { return true, "ok" }
func (m *Manager) FixFirewall() error                 { return os.ErrInvalid }
func (m *Manager) InstallSensorDriver() (bool, error) { return false, os.ErrInvalid }
func (m *Manager) SensorDriverInstalled() bool        { return true }
func (m *Manager) SetAutostart(on bool) error         { return nil }
func (m *Manager) AutostartEnabled() bool             { return false }
