//go:build windows

package shell

import (
	_ "embed"
	"fmt"
	"log"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"time"
	"unsafe"

	"fyne.io/systray"
	"github.com/jchv/go-webview2"
	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

//go:embed assets/tray.ico
var trayIcon []byte

var (
	user32   = windows.NewLazySystemDLL("user32.dll")
	shell32  = windows.NewLazySystemDLL("shell32.dll")
	dwmapi   = windows.NewLazySystemDLL("dwmapi.dll")
	kernel32 = windows.NewLazySystemDLL("kernel32.dll")

	pShowWindow            = user32.NewProc("ShowWindow")
	pSetForegroundWindow   = user32.NewProc("SetForegroundWindow")
	pIsWindowVisible       = user32.NewProc("IsWindowVisible")
	pSetWindowLongPtrW     = user32.NewProc("SetWindowLongPtrW")
	pGetWindowLongPtrW     = user32.NewProc("GetWindowLongPtrW")
	pCallWindowProcW       = user32.NewProc("CallWindowProcW")
	pSendMessageW          = user32.NewProc("SendMessageW")
	pLoadImageW            = user32.NewProc("LoadImageW")
	pSetWindowPos          = user32.NewProc("SetWindowPos")
	pShellExecuteW         = shell32.NewProc("ShellExecuteW")
	pDwmSetWindowAttribute = dwmapi.NewProc("DwmSetWindowAttribute")
	pGetModuleHandleW      = kernel32.NewProc("GetModuleHandleW")
)

const (
	swHide      = 0
	swShow      = 5
	swRestore   = 9
	wmClose     = 0x0010
	wmSetIcon   = 0x0080
	gwlpWndProc = ^uintptr(3) // -4
)

// window state
var (
	winMu     sync.Mutex
	winRef    webview2.WebView
	hwnd      uintptr
	oldProc   uintptr
	wndProcCb uintptr
)

func (m *Manager) quit() {
	winMu.Lock()
	w := winRef
	winMu.Unlock()
	if w != nil {
		w.Dispatch(func() { w.Terminate() })
	}
	systray.Quit()
}

// ---------------------------------------------------------------- window

func webview2Installed() bool {
	keys := []struct {
		root registry.Key
		path string
	}{
		{registry.LOCAL_MACHINE, `SOFTWARE\WOW6432Node\Microsoft\EdgeUpdate\Clients\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}`},
		{registry.LOCAL_MACHINE, `SOFTWARE\Microsoft\EdgeUpdate\Clients\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}`},
		{registry.CURRENT_USER, `Software\Microsoft\EdgeUpdate\Clients\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}`},
	}
	for _, k := range keys {
		if key, err := registry.OpenKey(k.root, k.path, registry.QUERY_VALUE); err == nil {
			v, _, err := key.GetStringValue("pv")
			key.Close()
			if err == nil && v != "" && v != "0.0.0.0" {
				return true
			}
		}
	}
	return false
}

func findBrowser() string {
	cands := []string{}
	for _, env := range []string{"ProgramFiles(x86)", "ProgramFiles", "LocalAppData"} {
		base := os.Getenv(env)
		if base == "" {
			continue
		}
		cands = append(cands,
			filepath.Join(base, `Microsoft\Edge\Application\msedge.exe`),
			filepath.Join(base, `Google\Chrome\Application\chrome.exe`),
			filepath.Join(base, `BraveSoftware\Brave-Browser\Application\brave.exe`))
	}
	for _, c := range cands {
		if _, err := os.Stat(c); err == nil {
			return c
		}
	}
	return ""
}

func (m *Manager) openAppWindow(url string) {
	b := findBrowser()
	if b == "" {
		m.OpenURL(url)
		return
	}
	prof := filepath.Join(m.cfgDir, "browser-profile")
	cmd := exec.Command(b, "--app="+url, "--user-data-dir="+prof, "--window-size=1180,780", "--no-first-run", "--disable-features=Translate")
	if err := cmd.Start(); err != nil {
		m.OpenURL(url)
	}
}

// Run blocks until the application quits. It shows the native WebView2 window when available,
// otherwise an Edge/Chrome app window, and keeps a tray icon.
func (m *Manager) Run(url string, startHidden bool) {
	runtime.LockOSThread()
	m.setupTray(url)

	if !webview2Installed() {
		log.Printf("WebView2 runtime not found, using browser app window")
		if !startHidden {
			m.openAppWindow(url)
		}
		m.showFallback = func() { m.openAppWindow(url) }
		systray.Run(m.trayReady, nil) // blocks until Quit
		return
	}

	w := webview2.NewWithOptions(webview2.WebViewOptions{
		Debug:         false,
		AutoFocus:     true,
		DataPath:      filepath.Join(os.Getenv("LOCALAPPDATA"), "PcPulse", "webview"),
		WindowOptions: webview2.WindowOptions{Title: "PcPulse", Width: 1180, Height: 780, Center: true},
	})
	if w == nil {
		log.Printf("WebView2 window failed, using browser app window")
		if !startHidden {
			m.openAppWindow(url)
		}
		m.showFallback = func() { m.openAppWindow(url) }
		systray.Run(m.trayReady, nil)
		return
	}
	winMu.Lock()
	winRef = w
	hwnd = uintptr(w.Window())
	winMu.Unlock()
	w.SetSize(1180, 780, webview2.HintNone)
	w.SetSize(1000, 680, webview2.HintMin)
	m.subclass()
	m.setIcon()
	w.Navigate(url)
	if startHidden {
		pShowWindow.Call(hwnd, swHide)
	}
	m.nativeTrayStart()
	w.Run()
	w.Destroy()
}

func (m *Manager) subclass() {
	wndProcCb = syscall.NewCallback(func(h, msg, wp, lp uintptr) uintptr {
		if msg == wmClose && !m.quitting.Load() && m.MinimizeToTray != nil && m.MinimizeToTray() {
			pShowWindow.Call(h, swHide)
			return 0
		}
		r, _, _ := pCallWindowProcW.Call(oldProc, h, msg, wp, lp)
		return r
	})
	idx := gwlpWndProc
	oldProc, _, _ = pGetWindowLongPtrW.Call(hwnd, idx)
	pSetWindowLongPtrW.Call(hwnd, idx, wndProcCb)
}

func (m *Manager) setIcon() {
	hinst, _, _ := pGetModuleHandleW.Call(0)
	// resource id 1 = main icon embedded via go-winres (IMAGE_ICON=1, LR_DEFAULTSIZE|LR_SHARED)
	for i, size := range []uintptr{32, 16} {
		icon, _, _ := pLoadImageW.Call(hinst, 1, 1, size, size, 0x8000)
		if icon != 0 {
			pSendMessageW.Call(hwnd, wmSetIcon, uintptr(1-i), icon) // ICON_BIG=1, ICON_SMALL=0
		}
	}
}

func (m *Manager) ShowWindow() {
	if m.showFallback != nil {
		m.showFallback()
		return
	}
	winMu.Lock()
	w := winRef
	winMu.Unlock()
	if w == nil {
		return
	}
	w.Dispatch(func() {
		pShowWindow.Call(hwnd, swRestore)
		pShowWindow.Call(hwnd, swShow)
		pSetForegroundWindow.Call(hwnd)
	})
}

func (m *Manager) toggleWindow() {
	winMu.Lock()
	w := winRef
	winMu.Unlock()
	if w == nil {
		m.ShowWindow()
		return
	}
	w.Dispatch(func() {
		vis, _, _ := pIsWindowVisible.Call(hwnd)
		if vis != 0 {
			pShowWindow.Call(hwnd, swHide)
		} else {
			pShowWindow.Call(hwnd, swRestore)
			pShowWindow.Call(hwnd, swShow)
			pSetForegroundWindow.Call(hwnd)
		}
	})
}

// SetChrome recolours the native title bar (Windows 11) and switches dark mode.
func (m *Manager) SetChrome(bg string, dark bool) {
	winMu.Lock()
	w := winRef
	winMu.Unlock()
	if w == nil {
		return
	}
	bg = strings.TrimPrefix(bg, "#")
	var r, g, b uint32
	if _, err := fmt.Sscanf(bg, "%02x%02x%02x", &r, &g, &b); err != nil {
		return
	}
	w.Dispatch(func() {
		d := uint32(0)
		if dark {
			d = 1
		}
		pDwmSetWindowAttribute.Call(hwnd, 20, uintptr(unsafe.Pointer(&d)), 4)   // DWMWA_USE_IMMERSIVE_DARK_MODE
		pDwmSetWindowAttribute.Call(hwnd, 19, uintptr(unsafe.Pointer(&d)), 4)   // pre-20H1 value
		col := b<<16 | g<<8 | r                                                 // COLORREF 0x00BBGGRR
		pDwmSetWindowAttribute.Call(hwnd, 35, uintptr(unsafe.Pointer(&col)), 4) // DWMWA_CAPTION_COLOR
		pDwmSetWindowAttribute.Call(hwnd, 34, uintptr(unsafe.Pointer(&col)), 4) // DWMWA_BORDER_COLOR
		txt := uint32(0x00F5F0EE)
		if !dark {
			txt = 0x00201A18
		}
		pDwmSetWindowAttribute.Call(hwnd, 36, uintptr(unsafe.Pointer(&txt)), 4) // DWMWA_TEXT_COLOR
	})
}

// ---------------------------------------------------------------- tray

func (m *Manager) lang() string {
	if m.Language != nil {
		return m.Language()
	}
	return "en"
}

func (m *Manager) setupTray(url string) {
	m.trayReady = func() {
		systray.SetIcon(trayIcon)
		systray.SetTitle("PcPulse")
		systray.SetTooltip("PcPulse")
		systray.SetOnTapped(m.toggleWindow)
		l := m.lang()
		open := systray.AddMenuItem(tr(l, "Открыть PcPulse", "Open PcPulse"), "")
		systray.AddSeparator()
		status := systray.AddMenuItem(tr(l, "Телефонов подключено: 0", "Phones connected: 0"), "")
		status.Disable()
		systray.AddSeparator()
		quit := systray.AddMenuItem(tr(l, "Выход", "Quit"), "")
		go func() {
			t := time.NewTicker(2 * time.Second)
			defer t.Stop()
			for {
				select {
				case <-open.ClickedCh:
					m.ShowWindow()
				case <-quit.ClickedCh:
					m.Quit()
					return
				case <-t.C:
					n := 0
					if m.OnlineCount != nil {
						n = m.OnlineCount()
					}
					status.SetTitle(fmt.Sprintf(tr(m.lang(), "Телефонов подключено: %d", "Phones connected: %d"), n))
					systray.SetTooltip(fmt.Sprintf("PcPulse — %d", n))
				}
			}
		}()
	}
}

// nativeTrayStart attaches the tray to the current (UI) thread's message loop.
func (m *Manager) nativeTrayStart() {
	start, _ := systray.RunWithExternalLoop(m.trayReady, nil)
	start()
}

// ---------------------------------------------------------------- misc OS integration

func (m *Manager) OpenURL(u string) {
	p, _ := windows.UTF16PtrFromString(u)
	verb, _ := windows.UTF16PtrFromString("open")
	pShellExecuteW.Call(0, uintptr(unsafe.Pointer(verb)), uintptr(unsafe.Pointer(p)), 0, 0, swShow)
}

func (m *Manager) OpenFolder(p string) {
	pp, _ := windows.UTF16PtrFromString(p)
	verb, _ := windows.UTF16PtrFromString("open")
	pShellExecuteW.Call(0, uintptr(unsafe.Pointer(verb)), uintptr(unsafe.Pointer(pp)), 0, 0, swShow)
}

func (m *Manager) IsAdmin() bool {
	var sid *windows.SID
	if err := windows.AllocateAndInitializeSid(&windows.SECURITY_NT_AUTHORITY, 2, windows.SECURITY_BUILTIN_DOMAIN_RID, windows.DOMAIN_ALIAS_RID_ADMINS, 0, 0, 0, 0, 0, 0, &sid); err != nil {
		return false
	}
	defer windows.FreeSid(sid)
	ok, err := windows.Token(0).IsMember(sid)
	return err == nil && ok
}

func shellRunAs(file, params string) error { return shellRunAsShow(file, params, swHide) }

func shellRunAsShow(file, params string, show uintptr) error {
	verb, _ := windows.UTF16PtrFromString("runas")
	f, _ := windows.UTF16PtrFromString(file)
	var p *uint16
	if params != "" {
		p, _ = windows.UTF16PtrFromString(params)
	}
	r, _, err := pShellExecuteW.Call(0, uintptr(unsafe.Pointer(verb)), uintptr(unsafe.Pointer(f)), uintptr(unsafe.Pointer(p)), 0, show)
	if r <= 32 {
		if err == nil || err == syscall.Errno(0) {
			err = fmt.Errorf("ShellExecute failed (%d)", r)
		}
		return err
	}
	return nil
}

// RestartAsAdmin relaunches the app elevated (UAC prompt) and quits this instance.
func (m *Manager) RestartAsAdmin() error {
	if err := shellRunAs(m.exe, "--takeover"); err != nil {
		return err
	}
	go func() {
		time.Sleep(400 * time.Millisecond)
		m.Quit()
	}()
	return nil
}

const fwRule = "PcPulse"

func runHidden(name string, args ...string) ([]byte, error) {
	c := exec.Command(name, args...)
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: windows.CREATE_NO_WINDOW}
	return c.CombinedOutput()
}

func (m *Manager) FirewallStatus() (bool, string) {
	out, err := runHidden("netsh", "advfirewall", "firewall", "show", "rule", "name="+fwRule, "verbose")
	if err != nil {
		return false, "no-rule"
	}
	if !strings.Contains(strings.ToLower(string(out)), strings.ToLower(m.exe)) {
		return false, "wrong-path"
	}
	return true, "ok"
}

// FixFirewall adds an inbound allow rule for this executable (UAC prompt).
func (m *Manager) FixFirewall() error {
	bat := filepath.Join(os.TempDir(), "pcpulse-firewall.bat")
	script := "@echo off\r\n" +
		fmt.Sprintf("netsh advfirewall firewall delete rule name=\"%s\" >nul 2>&1\r\n", fwRule) +
		fmt.Sprintf("netsh advfirewall firewall add rule name=\"%s\" dir=in action=allow program=\"%s\" enable=yes profile=any protocol=any\r\n", fwRule, m.exe)
	if err := os.WriteFile(bat, []byte(script), 0o600); err != nil {
		return err
	}
	return shellRunAs(bat, "")
}

const driverPage = "https://pawnio.eu/"

// SensorDriverInstalled reports whether the PawnIO driver (used by the sensor helper) is present.
func (m *Manager) SensorDriverInstalled() bool {
	for _, view := range []uint32{registry.WOW64_64KEY, registry.WOW64_32KEY} {
		k, err := registry.OpenKey(registry.LOCAL_MACHINE, `SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\PawnIO`, registry.QUERY_VALUE|view)
		if err == nil {
			k.Close()
			return true
		}
	}
	return false
}

// InstallSensorDriver installs the official PawnIO package through winget in a visible, elevated console.
// Without winget it opens the download page instead.
func (m *Manager) InstallSensorDriver() (bool, error) {
	if _, err := exec.LookPath("winget"); err != nil {
		m.OpenURL(driverPage)
		return true, nil
	}
	cmd := filepath.Join(os.Getenv("SystemRoot"), "System32", "cmd.exe")
	return false, shellRunAsShow(cmd, `/c "winget install --exact --id namazso.PawnIO & pause"`, swShow)
}

const runKey = `Software\Microsoft\Windows\CurrentVersion\Run`

func (m *Manager) SetAutostart(on bool) error {
	k, err := registry.OpenKey(registry.CURRENT_USER, runKey, registry.SET_VALUE)
	if err != nil {
		return err
	}
	defer k.Close()
	if !on {
		err := k.DeleteValue("PcPulse")
		if err == registry.ErrNotExist {
			return nil
		}
		return err
	}
	return k.SetStringValue("PcPulse", fmt.Sprintf(`"%s" --minimized`, m.exe))
}

func (m *Manager) AutostartEnabled() bool {
	k, err := registry.OpenKey(registry.CURRENT_USER, runKey, registry.QUERY_VALUE)
	if err != nil {
		return false
	}
	defer k.Close()
	v, _, err := k.GetStringValue("PcPulse")
	return err == nil && v != ""
}
