//go:build !windows

package system

import (
	"os"
	"syscall"

	"github.com/shirou/gopsutil/v4/process"
)

// ListProcesses is the portable fallback used for development on non-Windows hosts.
func ListProcesses() ([]RawProc, error) {
	ps, err := process.Processes()
	if err != nil {
		return nil, err
	}
	out := make([]RawProc, 0, len(ps))
	for _, p := range ps {
		r := RawProc{PID: p.Pid}
		r.Name, _ = p.Name()
		if pp, err := p.Ppid(); err == nil {
			r.PPID = pp
		}
		if t, err := p.Times(); err == nil {
			r.CPUTime = t.User + t.System
		}
		if m, err := p.MemoryInfo(); err == nil && m != nil {
			r.RSS = m.RSS
			r.Private = m.RSS
		}
		if n, err := p.NumThreads(); err == nil {
			r.Threads = n
		}
		if c, err := p.CreateTime(); err == nil {
			r.Created = c / 1000
		}
		r.Path, _ = p.Exe()
		r.User, _ = p.Username()
		if nice, err := p.Nice(); err == nil {
			switch {
			case nice > 10:
				r.Priority = "idle"
			case nice > 0:
				r.Priority = "belownormal"
			case nice < -10:
				r.Priority = "high"
			case nice < 0:
				r.Priority = "abovenormal"
			default:
				r.Priority = "normal"
			}
		}
		out = append(out, r)
	}
	return out, nil
}

func Kill(pid int32, tree bool) error {
	if IsProtected(pid, "") || pid == int32(os.Getpid()) {
		return ErrProtected
	}
	sig := syscall.SIGKILL
	if tree {
		if err := syscall.Kill(-int(pid), sig); err == nil {
			return nil
		}
	}
	if err := syscall.Kill(int(pid), sig); err != nil {
		if err == syscall.ESRCH {
			return ErrNotFound
		}
		return ErrDenied
	}
	return nil
}

func SetPriority(pid int32, level string) error {
	nice := map[string]int{"idle": 19, "belownormal": 10, "normal": 0, "abovenormal": -5, "high": -10}
	n, ok := nice[level]
	if !ok {
		return ErrUnsupported
	}
	if err := syscall.Setpriority(syscall.PRIO_PROCESS, int(pid), n); err != nil {
		return ErrDenied
	}
	return nil
}

func Suspend(pid int32) error {
	if IsProtected(pid, "") {
		return ErrProtected
	}
	return syscall.Kill(int(pid), syscall.SIGSTOP)
}

func Resume(pid int32) error { return syscall.Kill(int(pid), syscall.SIGCONT) }
