//go:build windows

package system

import (
	"os"
	"strings"
	"syscall"
	"time"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	modKernel32 = windows.NewLazySystemDLL("kernel32.dll")
	modNtdll    = windows.NewLazySystemDLL("ntdll.dll")

	procGetProcessMemoryInfo = modKernel32.NewProc("K32GetProcessMemoryInfo")
	procNtSuspendProcess     = modNtdll.NewProc("NtSuspendProcess")
	procNtResumeProcess      = modNtdll.NewProc("NtResumeProcess")
)

type processMemoryCountersEx struct {
	cb                         uint32
	PageFaultCount             uint32
	PeakWorkingSetSize         uintptr
	WorkingSetSize             uintptr
	QuotaPeakPagedPoolUsage    uintptr
	QuotaPagedPoolUsage        uintptr
	QuotaPeakNonPagedPoolUsage uintptr
	QuotaNonPagedPoolUsage     uintptr
	PagefileUsage              uintptr
	PeakPagefileUsage          uintptr
	PrivateUsage               uintptr
}

func filetimeSeconds(ft windows.Filetime) float64 {
	return float64(uint64(ft.HighDateTime)<<32|uint64(ft.LowDateTime)) / 1e7
}

func priorityName(class uint32) string {
	switch class {
	case windows.IDLE_PRIORITY_CLASS:
		return "idle"
	case windows.BELOW_NORMAL_PRIORITY_CLASS:
		return "belownormal"
	case windows.NORMAL_PRIORITY_CLASS:
		return "normal"
	case windows.ABOVE_NORMAL_PRIORITY_CLASS:
		return "abovenormal"
	case windows.HIGH_PRIORITY_CLASS:
		return "high"
	case windows.REALTIME_PRIORITY_CLASS:
		return "realtime"
	}
	return ""
}

func priorityClass(level string) (uint32, bool) {
	switch level {
	case "idle":
		return windows.IDLE_PRIORITY_CLASS, true
	case "belownormal":
		return windows.BELOW_NORMAL_PRIORITY_CLASS, true
	case "normal":
		return windows.NORMAL_PRIORITY_CLASS, true
	case "abovenormal":
		return windows.ABOVE_NORMAL_PRIORITY_CLASS, true
	case "high":
		return windows.HIGH_PRIORITY_CLASS, true
	}
	return 0, false // realtime deliberately not offered remotely
}

// ListProcesses enumerates all processes using a Toolhelp snapshot plus per-process queries.
func ListProcesses() ([]RawProc, error) {
	snap, err := windows.CreateToolhelp32Snapshot(windows.TH32CS_SNAPPROCESS, 0)
	if err != nil {
		return nil, err
	}
	defer windows.CloseHandle(snap)

	var pe windows.ProcessEntry32
	pe.Size = uint32(unsafe.Sizeof(pe))
	if err := windows.Process32First(snap, &pe); err != nil {
		return nil, err
	}
	out := make([]RawProc, 0, 320)
	for {
		p := RawProc{
			PID:     int32(pe.ProcessID),
			PPID:    int32(pe.ParentProcessID),
			Name:    windows.UTF16ToString(pe.ExeFile[:]),
			Threads: int32(pe.Threads),
		}
		if p.PID == 0 {
			p.Name = "System Idle Process"
		} else {
			fillDetails(&p)
		}
		out = append(out, p)
		if err := windows.Process32Next(snap, &pe); err != nil {
			break
		}
	}
	return out, nil
}

func fillDetails(p *RawProc) {
	h, err := windows.OpenProcess(windows.PROCESS_QUERY_LIMITED_INFORMATION, false, uint32(p.PID))
	if err != nil {
		return
	}
	defer windows.CloseHandle(h)

	var creation, exit, kernel, user windows.Filetime
	if err := windows.GetProcessTimes(h, &creation, &exit, &kernel, &user); err == nil {
		p.CPUTime = filetimeSeconds(kernel) + filetimeSeconds(user)
		p.Created = creation.Nanoseconds() / int64(time.Second)
	}
	var mc processMemoryCountersEx
	mc.cb = uint32(unsafe.Sizeof(mc))
	if r, _, _ := procGetProcessMemoryInfo.Call(uintptr(h), uintptr(unsafe.Pointer(&mc)), uintptr(mc.cb)); r != 0 {
		p.RSS = uint64(mc.WorkingSetSize)
		p.Private = uint64(mc.PrivateUsage)
	}
	if c, err := windows.GetPriorityClass(h); err == nil {
		p.Priority = priorityName(c)
	}
	buf := make([]uint16, 1024)
	size := uint32(len(buf))
	if err := windows.QueryFullProcessImageName(h, 0, &buf[0], &size); err == nil {
		p.Path = windows.UTF16ToString(buf[:size])
	}
}

func openFor(pid int32, access uint32) (windows.Handle, error) {
	h, err := windows.OpenProcess(access, false, uint32(pid))
	if err != nil {
		if err == windows.ERROR_ACCESS_DENIED {
			return 0, ErrDenied
		}
		if err == windows.ERROR_INVALID_PARAMETER {
			return 0, ErrNotFound
		}
		return 0, err
	}
	return h, nil
}

func nameOf(pid int32) string {
	procs, _ := ListProcesses()
	for _, p := range procs {
		if p.PID == pid {
			return p.Name
		}
	}
	return ""
}

func terminate(pid int32) error {
	h, err := openFor(pid, windows.PROCESS_TERMINATE)
	if err != nil {
		return err
	}
	defer windows.CloseHandle(h)
	return windows.TerminateProcess(h, 1)
}

// Kill terminates a process, optionally with all its descendants.
func Kill(pid int32, tree bool) error {
	procs, err := ListProcesses()
	if err != nil {
		return err
	}
	var target *RawProc
	for i := range procs {
		if procs[i].PID == pid {
			target = &procs[i]
		}
	}
	if target == nil {
		return ErrNotFound
	}
	if IsProtected(pid, target.Name) || pid == int32(os.Getpid()) {
		return ErrProtected
	}
	if !tree {
		return terminate(pid)
	}
	// depth-first: children before parents
	children := map[int32][]int32{}
	for _, p := range procs {
		children[p.PPID] = append(children[p.PPID], p.PID)
	}
	var order []int32
	seen := map[int32]bool{}
	var walk func(id int32)
	walk = func(id int32) {
		if seen[id] {
			return
		}
		seen[id] = true
		for _, c := range children[id] {
			walk(c)
		}
		order = append(order, id)
	}
	walk(pid)
	var firstErr error
	for _, id := range order {
		if id == int32(os.Getpid()) {
			continue
		}
		if err := terminate(id); err != nil && id == pid {
			firstErr = err
		}
	}
	return firstErr
}

func SetPriority(pid int32, level string) error {
	class, ok := priorityClass(strings.ToLower(level))
	if !ok {
		return ErrUnsupported
	}
	if pid <= 4 {
		return ErrProtected
	}
	h, err := openFor(pid, windows.PROCESS_SET_INFORMATION)
	if err != nil {
		return err
	}
	defer windows.CloseHandle(h)
	return windows.SetPriorityClass(h, class)
}

func suspendResume(pid int32, proc *windows.LazyProc) error {
	if IsProtected(pid, nameOf(pid)) {
		return ErrProtected
	}
	h, err := openFor(pid, windows.PROCESS_SUSPEND_RESUME)
	if err != nil {
		return err
	}
	defer windows.CloseHandle(h)
	r, _, _ := proc.Call(uintptr(h))
	if r != 0 {
		return syscall.Errno(r)
	}
	return nil
}

func Suspend(pid int32) error { return suspendResume(pid, procNtSuspendProcess) }
func Resume(pid int32) error  { return suspendResume(pid, procNtResumeProcess) }
