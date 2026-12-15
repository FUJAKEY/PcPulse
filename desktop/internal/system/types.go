// Package system wraps the OS-specific actions the agent performs (process control, power, media keys, screenshots).
package system

import "errors"

// RawProc is one process as seen by the OS, with cumulative CPU time.
type RawProc struct {
	PID      int32
	PPID     int32
	Name     string
	Path     string
	CPUTime  float64 // cumulative user+kernel seconds
	RSS      uint64  // working set, bytes
	Private  uint64  // private/commit bytes
	Threads  int32
	Priority string // idle|belownormal|normal|abovenormal|high|realtime
	Created  int64  // unix seconds
	User     string
}

var (
	ErrProtected   = errors.New("protected")
	ErrNotFound    = errors.New("not_found")
	ErrDenied      = errors.New("access_denied")
	ErrUnsupported = errors.New("unsupported")
)

// Priority levels accepted by SetPriority.
var PriorityLevels = []string{"idle", "belownormal", "normal", "abovenormal", "high", "realtime"}

var protectedNames = map[string]bool{
	"system": true, "system idle process": true, "registry": true, "smss.exe": true, "csrss.exe": true,
	"wininit.exe": true, "winlogon.exe": true, "services.exe": true, "lsass.exe": true, "memory compression": true,
	"secure system": true, "fontdrvhost.exe": false,
}

// IsProtected reports whether killing the process would destabilise Windows.
func IsProtected(pid int32, name string) bool {
	if pid <= 4 {
		return true
	}
	return protectedNames[lower(name)]
}

func lower(s string) string {
	b := []byte(s)
	for i, c := range b {
		if c >= 'A' && c <= 'Z' {
			b[i] = c + 32
		}
	}
	return string(b)
}
