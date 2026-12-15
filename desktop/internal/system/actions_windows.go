//go:build windows

package system

import (
	"bytes"
	"errors"
	"fmt"
	"image"
	"image/jpeg"
	"os/exec"
	"syscall"
	"unicode/utf16"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	modUser32   = windows.NewLazySystemDLL("user32.dll")
	modGdi32    = windows.NewLazySystemDLL("gdi32.dll")
	modPowrprof = windows.NewLazySystemDLL("powrprof.dll")

	procLockWorkStation  = modUser32.NewProc("LockWorkStation")
	procSendMessageW     = modUser32.NewProc("SendMessageW")
	procKeybdEvent       = modUser32.NewProc("keybd_event")
	procGetDC            = modUser32.NewProc("GetDC")
	procReleaseDC        = modUser32.NewProc("ReleaseDC")
	procGetSystemMetrics = modUser32.NewProc("GetSystemMetrics")
	procOpenClipboard    = modUser32.NewProc("OpenClipboard")
	procCloseClipboard   = modUser32.NewProc("CloseClipboard")
	procEmptyClipboard   = modUser32.NewProc("EmptyClipboard")
	procSetClipboardData = modUser32.NewProc("SetClipboardData")
	procGetClipboardData = modUser32.NewProc("GetClipboardData")

	procCreateCompatibleDC     = modGdi32.NewProc("CreateCompatibleDC")
	procCreateCompatibleBitmap = modGdi32.NewProc("CreateCompatibleBitmap")
	procSelectObject           = modGdi32.NewProc("SelectObject")
	procBitBlt                 = modGdi32.NewProc("BitBlt")
	procGetDIBits              = modGdi32.NewProc("GetDIBits")
	procDeleteObject           = modGdi32.NewProc("DeleteObject")
	procDeleteDC               = modGdi32.NewProc("DeleteDC")

	procSetSuspendState = modPowrprof.NewProc("SetSuspendState")

	procGlobalAlloc  = modKernel32.NewProc("GlobalAlloc")
	procGlobalLock   = modKernel32.NewProc("GlobalLock")
	procGlobalUnlock = modKernel32.NewProc("GlobalUnlock")
)

func hidden(c *exec.Cmd) *exec.Cmd {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: windows.CREATE_NO_WINDOW}
	return c
}

// Power performs a power action. delaySec applies to shutdown/restart.
func Power(action string, delaySec int) error {
	if delaySec < 0 {
		delaySec = 0
	}
	if delaySec > 3600 {
		delaySec = 3600
	}
	switch action {
	case "lock":
		r, _, err := procLockWorkStation.Call()
		if r == 0 {
			return err
		}
		return nil
	case "sleep":
		r, _, _ := procSetSuspendState.Call(0, 0, 0)
		if r == 0 {
			return errors.New("sleep failed")
		}
		return nil
	case "hibernate":
		return hidden(exec.Command("shutdown", "/h")).Run()
	case "shutdown":
		return hidden(exec.Command("shutdown", "/s", "/f", "/t", fmt.Sprint(delaySec))).Run()
	case "restart":
		return hidden(exec.Command("shutdown", "/r", "/f", "/t", fmt.Sprint(delaySec))).Run()
	case "logoff":
		return hidden(exec.Command("shutdown", "/l")).Run()
	case "cancel":
		return hidden(exec.Command("shutdown", "/a")).Run()
	case "screen_off":
		// WM_SYSCOMMAND(SC_MONITORPOWER, 2) broadcast
		procSendMessageW.Call(0xFFFF, 0x0112, 0xF170, 2)
		return nil
	}
	return ErrUnsupported
}

var mediaKeys = map[string]uintptr{
	"playpause": 0xB3, "next": 0xB0, "prev": 0xB1, "stop": 0xB2,
	"mute": 0xAD, "voldown": 0xAE, "volup": 0xAF,
}

// MediaKey simulates a multimedia key press (repeat times).
func MediaKey(key string, repeat int) error {
	vk, ok := mediaKeys[key]
	if !ok {
		return ErrUnsupported
	}
	if repeat < 1 {
		repeat = 1
	}
	if repeat > 50 {
		repeat = 50
	}
	for i := 0; i < repeat; i++ {
		procKeybdEvent.Call(vk, 0, 0x1, 0) // KEYEVENTF_EXTENDEDKEY
		procKeybdEvent.Call(vk, 0, 0x1|0x2, 0)
	}
	return nil
}

// Run starts a program/URL/document the way the Run dialog would.
func Run(command string) error {
	c := exec.Command("cmd", "/C", "start", "", command)
	return hidden(c).Start()
}

// ---------------------------------------------------------------- clipboard

func SetClipboard(text string) error {
	u := utf16.Encode([]rune(text + "\x00"))
	if r, _, err := procOpenClipboard.Call(0); r == 0 {
		return err
	}
	defer procCloseClipboard.Call()
	procEmptyClipboard.Call()
	size := uintptr(len(u) * 2)
	h, _, err := procGlobalAlloc.Call(0x0002, size) // GMEM_MOVEABLE
	if h == 0 {
		return err
	}
	p, _, _ := procGlobalLock.Call(h)
	if p == 0 {
		return errors.New("GlobalLock failed")
	}
	copy(unsafe.Slice((*uint16)(ptr(p)), len(u)), u)
	procGlobalUnlock.Call(h)
	if r, _, err := procSetClipboardData.Call(13, h); r == 0 { // CF_UNICODETEXT
		return err
	}
	return nil
}

func GetClipboard() (string, error) {
	if r, _, err := procOpenClipboard.Call(0); r == 0 {
		return "", err
	}
	defer procCloseClipboard.Call()
	h, _, _ := procGetClipboardData.Call(13)
	if h == 0 {
		return "", nil
	}
	p, _, _ := procGlobalLock.Call(h)
	if p == 0 {
		return "", errors.New("GlobalLock failed")
	}
	defer procGlobalUnlock.Call(h)
	var u []uint16
	for i := 0; i < 1<<20; i++ {
		c := *(*uint16)(ptr(p + uintptr(i*2)))
		if c == 0 {
			break
		}
		u = append(u, c)
	}
	return string(utf16.Decode(u)), nil
}

// ---------------------------------------------------------------- screenshot

type bitmapInfoHeader struct {
	Size          uint32
	Width         int32
	Height        int32
	Planes        uint16
	BitCount      uint16
	Compression   uint32
	SizeImage     uint32
	XPelsPerMeter int32
	YPelsPerMeter int32
	ClrUsed       uint32
	ClrImportant  uint32
}

// Screenshot captures the virtual desktop (or a sub-rectangle given in desktop coordinates) as JPEG.
// maxWidth > 0 downsizes the result. rect may be nil.
func Screenshot(rect *image.Rectangle, maxWidth, quality int) ([]byte, int, int, error) {
	vx, _, _ := procGetSystemMetrics.Call(76)
	vy, _, _ := procGetSystemMetrics.Call(77)
	vw, _, _ := procGetSystemMetrics.Call(78)
	vh, _, _ := procGetSystemMetrics.Call(79)
	x, y, w, h := int32(vx), int32(vy), int32(vw), int32(vh)
	if w <= 0 || h <= 0 {
		return nil, 0, 0, errors.New("no screen")
	}
	if rect != nil && rect.Dx() > 0 && rect.Dy() > 0 {
		x, y, w, h = int32(rect.Min.X), int32(rect.Min.Y), int32(rect.Dx()), int32(rect.Dy())
	}
	hdc, _, _ := procGetDC.Call(0)
	if hdc == 0 {
		return nil, 0, 0, errors.New("GetDC failed")
	}
	defer procReleaseDC.Call(0, hdc)
	mem, _, _ := procCreateCompatibleDC.Call(hdc)
	if mem == 0 {
		return nil, 0, 0, errors.New("CreateCompatibleDC failed")
	}
	defer procDeleteDC.Call(mem)
	bmp, _, _ := procCreateCompatibleBitmap.Call(hdc, uintptr(w), uintptr(h))
	if bmp == 0 {
		return nil, 0, 0, errors.New("CreateCompatibleBitmap failed")
	}
	defer procDeleteObject.Call(bmp)
	old, _, _ := procSelectObject.Call(mem, bmp)
	defer procSelectObject.Call(mem, old)
	const srccopy, captureblt = 0x00CC0020, 0x40000000
	if r, _, _ := procBitBlt.Call(mem, 0, 0, uintptr(w), uintptr(h), hdc, uintptr(x), uintptr(y), srccopy|captureblt); r == 0 {
		return nil, 0, 0, errors.New("BitBlt failed")
	}
	bi := bitmapInfoHeader{Size: uint32(unsafe.Sizeof(bitmapInfoHeader{})), Width: w, Height: -h, Planes: 1, BitCount: 32}
	buf := make([]byte, int(w)*int(h)*4)
	if r, _, _ := procGetDIBits.Call(mem, bmp, 0, uintptr(h), uintptr(unsafe.Pointer(&buf[0])), uintptr(unsafe.Pointer(&bi)), 0); r == 0 {
		return nil, 0, 0, errors.New("GetDIBits failed")
	}
	// BGRA -> RGBA, forcing opaque alpha
	for i := 0; i < len(buf); i += 4 {
		buf[i], buf[i+2] = buf[i+2], buf[i]
		buf[i+3] = 0xFF
	}
	img := &image.RGBA{Pix: buf, Stride: int(w) * 4, Rect: image.Rect(0, 0, int(w), int(h))}
	out := ScaleDown(img, maxWidth)
	var jb bytes.Buffer
	if quality < 20 || quality > 95 {
		quality = 65
	}
	if err := jpeg.Encode(&jb, out, &jpeg.Options{Quality: quality}); err != nil {
		return nil, 0, 0, err
	}
	return jb.Bytes(), out.Bounds().Dx(), out.Bounds().Dy(), nil
}

// ---------------------------------------------------------------- keep awake

var keepAwakeStop chan struct{}

// KeepAwake prevents system sleep while enabled. Safe to call repeatedly.
func KeepAwake(on bool) {
	if on && keepAwakeStop == nil {
		stop := make(chan struct{})
		keepAwakeStop = stop
		go func() {
			lockThread()
			defer unlockThread()
			const esContinuous, esSystemRequired = 0x80000000, 0x00000001
			setState := modKernel32.NewProc("SetThreadExecutionState")
			setState.Call(esContinuous | esSystemRequired)
			<-stop
			setState.Call(esContinuous)
		}()
	} else if !on && keepAwakeStop != nil {
		close(keepAwakeStop)
		keepAwakeStop = nil
	}
}

// ptr converts a foreign (non-Go) address returned by the OS into an unsafe.Pointer.
func ptr(p uintptr) unsafe.Pointer { return *(*unsafe.Pointer)(unsafe.Pointer(&p)) }
