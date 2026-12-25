package metrics

import (
	"context"
	"math"
	"os"
	"sort"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"github.com/shirou/gopsutil/v4/cpu"
	"github.com/shirou/gopsutil/v4/disk"
	"github.com/shirou/gopsutil/v4/host"
	"github.com/shirou/gopsutil/v4/mem"
	psnet "github.com/shirou/gopsutil/v4/net"

	"pcpulse/internal/netinfo"
	"pcpulse/internal/system"
)

const histLen = 300

type procPrev struct {
	cpu float64
	at  time.Time
}

// Collector samples the machine at a configurable interval and fans results out to subscribers.
type Collector struct {
	src      SensorSource
	interval func() time.Duration

	mu        sync.RWMutex
	last      Snapshot
	lastProcs ProcSnapshot
	hist      History
	subs      []func(Snapshot)
	procSubs  []func(ProcSnapshot)

	procWanted atomic.Int32
	logical    int
	physical   int
	cpuName    string
	baseMhz    float64

	prevNet     psnet.IOCountersStat
	prevNetAt   time.Time
	totalDown   float64
	totalUp     float64
	prevDisk    map[string]disk.IOCountersStat
	prevDiskAt  time.Time
	disks       []Disk
	disksAt     time.Time
	prevProc    map[int32]procPrev
	procCPUOnly bool
}

func NewCollector(src SensorSource, interval func() time.Duration) *Collector {
	c := &Collector{src: src, interval: interval, prevProc: map[int32]procPrev{}, prevDisk: map[string]disk.IOCountersStat{}}
	c.logical, _ = cpu.Counts(true)
	c.physical, _ = cpu.Counts(false)
	if c.logical == 0 {
		c.logical = 1
	}
	if ci, err := cpu.Info(); err == nil && len(ci) > 0 {
		c.cpuName = strings.TrimSpace(ci[0].ModelName)
		c.baseMhz = ci[0].Mhz
	}
	c.hist.Step = 1000
	return c
}

func (c *Collector) Subscribe(f func(Snapshot)) {
	c.mu.Lock()
	c.subs = append(c.subs, f)
	c.mu.Unlock()
}
func (c *Collector) SubscribeProcs(f func(ProcSnapshot)) {
	c.mu.Lock()
	c.procSubs = append(c.procSubs, f)
	c.mu.Unlock()
}

// WantProcs increments/decrements the number of consumers that need the process list.
func (c *Collector) WantProcs(delta int32) { c.procWanted.Add(delta) }

func (c *Collector) Last() Snapshot {
	c.mu.RLock()
	defer c.mu.RUnlock()
	return c.last
}

func (c *Collector) LastProcs() ProcSnapshot {
	c.mu.RLock()
	defer c.mu.RUnlock()
	return c.lastProcs
}

func (c *Collector) History() History {
	c.mu.RLock()
	defer c.mu.RUnlock()
	h := c.hist
	cp := func(s []float64) []float64 { return append([]float64(nil), s...) }
	h.CPU, h.GPU, h.RAM, h.CPUTemp, h.GPUTemp, h.Down, h.Up = cp(h.CPU), cp(h.GPU), cp(h.RAM), cp(h.CPUTemp), cp(h.GPUTemp), cp(h.Down), cp(h.Up)
	return h
}

func push(s []float64, v float64) []float64 {
	if math.IsNaN(v) {
		v = 0
	}
	s = append(s, math.Round(v*10)/10)
	if len(s) > histLen {
		s = s[len(s)-histLen:]
	}
	return s
}

// Run blocks, sampling until ctx is cancelled.
func (c *Collector) Run(ctx context.Context) {
	_, _ = cpu.Percent(0, true) // prime counters
	go c.procLoop(ctx)
	for ctx.Err() == nil {
		start := time.Now()
		snap := c.sample()
		c.mu.Lock()
		c.last = snap
		c.hist.CPU = push(c.hist.CPU, snap.CPU.Load)
		g, gt := 0.0, 0.0
		if len(snap.GPUs) > 0 {
			if snap.GPUs[0].Load != nil {
				g = *snap.GPUs[0].Load
			}
			if snap.GPUs[0].TempC != nil {
				gt = *snap.GPUs[0].TempC
			}
		}
		ct := 0.0
		if snap.CPU.TempC != nil {
			ct = *snap.CPU.TempC
		}
		c.hist.GPU = push(c.hist.GPU, g)
		c.hist.RAM = push(c.hist.RAM, snap.RAM.Pct)
		c.hist.CPUTemp = push(c.hist.CPUTemp, ct)
		c.hist.GPUTemp = push(c.hist.GPUTemp, gt)
		c.hist.Down = push(c.hist.Down, snap.Net.DownKBs)
		c.hist.Up = push(c.hist.Up, snap.Net.UpKBs)
		subs := append([]func(Snapshot){}, c.subs...)
		c.mu.Unlock()
		for _, f := range subs {
			f(snap)
		}
		wait := c.interval() - time.Since(start)
		if wait < 50*time.Millisecond {
			wait = 50 * time.Millisecond
		}
		select {
		case <-ctx.Done():
			return
		case <-time.After(wait):
		}
	}
}

func fp(p *float64) *float64 {
	if p == nil {
		return nil
	}
	v := *p
	return &v
}

func (c *Collector) sample() Snapshot {
	now := time.Now()
	s := Snapshot{T: "m", TS: now.UnixMilli()}
	if up, err := host.Uptime(); err == nil {
		s.Uptime = int64(up)
	}
	live, at := c.src.Latest()
	if live != nil && time.Since(at) > 8*time.Second {
		live = nil // helper stalled
	}

	// ---- CPU
	s.CPU = CPU{Name: c.cpuName, Logical: c.logical, Physical: c.physical}
	if tot, err := cpu.Percent(0, false); err == nil && len(tot) > 0 {
		s.CPU.Load = round1(tot[0])
	}
	per, _ := cpu.Percent(0, true)
	s.CPU.Cores = make([]Core, len(per))
	for i, v := range per {
		s.CPU.Cores[i].Load = round1(v)
	}
	if c.baseMhz > 0 {
		s.CPU.BaseMhz = F(c.baseMhz)
		s.CPU.Mhz = F(c.baseMhz) // static fallback
	}
	if live != nil {
		if live.CPU.Name != "" {
			s.CPU.Name = live.CPU.Name
		}
		s.CPU.TempC, s.CPU.PowerW, s.CPU.Voltage = fp(live.CPU.TempC), fp(live.CPU.PowerW), fp(live.CPU.Voltage)
		s.CPU.TempApprox = live.CPU.TempApprox
		if live.CPU.Mhz != nil {
			s.CPU.Mhz = fp(live.CPU.Mhz)
		}
		if live.CPU.BaseMhz != nil && *live.CPU.BaseMhz > 0 {
			s.CPU.BaseMhz = fp(live.CPU.BaseMhz)
		}
		// per-core clocks/temps are reported per physical core by LHM; spread over logical threads
		if n := len(live.CPU.Cores); n > 0 && len(s.CPU.Cores) > 0 {
			ratio := len(s.CPU.Cores) / n
			if ratio < 1 {
				ratio = 1
			}
			for i := range s.CPU.Cores {
				k := i / ratio
				if k >= n {
					k = n - 1
				}
				s.CPU.Cores[i].Mhz = F(live.CPU.Cores[k].Mhz)
				s.CPU.Cores[i].TempC = fp(live.CPU.Cores[k].TempC)
			}
		} else if len(live.CPU.ThreadMhz) == len(s.CPU.Cores) {
			// no driver: per-thread clocks from the Windows performance counters
			for i := range s.CPU.Cores {
				s.CPU.Cores[i].Mhz = F(live.CPU.ThreadMhz[i])
			}
		}
	}
	c.mu.RLock()
	lp := c.lastProcs
	c.mu.RUnlock()
	s.CPU.Processes = len(lp.Procs)
	s.CPU.Threads = lp.Threads

	// ---- GPU
	if live != nil && len(live.GPUs) > 0 {
		for _, g := range live.GPUs {
			s.GPUs = append(s.GPUs, GPU{Name: g.Name, Vendor: g.Vendor, Integrated: g.Integrated, Load: fp(g.Load), CoreMhz: fp(g.CoreMhz), MemMhz: fp(g.MemMhz),
				TempC: fp(g.TempC), HotspotC: fp(g.HotspotC), MemTempC: fp(g.MemTempC), VRAMUsedMB: fp(g.VRAMUsedMB), VRAMTotalMB: fp(g.VRAMTotalMB),
				SharedMB: fp(g.SharedMB), PowerW: fp(g.PowerW), FanRPM: fp(g.FanRPM), FanPct: fp(g.FanPct), Voltage: fp(g.Voltage)})
		}
	} else {
		s.GPUs = nvidiaSMI()
	}
	if s.GPUs == nil {
		s.GPUs = []GPU{}
	}

	// ---- RAM
	if vm, err := mem.VirtualMemory(); err == nil {
		s.RAM.TotalMB = round1(float64(vm.Total) / 1048576)
		s.RAM.AvailMB = round1(float64(vm.Available) / 1048576)
		s.RAM.UsedMB = round1(float64(vm.Total-vm.Available) / 1048576)
		s.RAM.Pct = round1(vm.UsedPercent)
		if vm.Total > 0 {
			s.RAM.Pct = round1(float64(vm.Total-vm.Available) / float64(vm.Total) * 100)
		}
		s.RAM.CachedMB = round1(float64(vm.Cached) / 1048576)
	}
	if sw, err := mem.SwapMemory(); err == nil {
		s.RAM.SwapTotalMB = round1(float64(sw.Total) / 1048576)
		s.RAM.SwapUsedMB = round1(float64(sw.Used) / 1048576)
	}

	// ---- disks / network
	s.Disks = c.sampleDisks(now, live)
	s.Net = c.sampleNet(now)

	// ---- sensors-derived extras
	st := SensorStatus{Helper: live != nil}
	if live != nil {
		st.Admin, st.LHM, st.Driver = live.Admin, live.LHM, live.PawnIO
		for _, d := range live.Storage {
			s.Storage = append(s.Storage, StorageSensor{Name: d.Name, TempC: fp(d.TempC), LifeLeft: fp(d.LifeLeft), ReadMBs: fp(d.ReadMBs), WriteMBs: fp(d.WriteMBs)})
		}
		if len(live.Board.Fans) > 0 || len(live.Board.Temps) > 0 {
			s.Board = &Board{Name: live.Board.Name, Fans: live.Board.Fans, Temps: live.Board.Temps}
		}
		if live.Battery.Pct != nil {
			b := &Battery{Pct: fp(live.Battery.Pct), RateW: fp(live.Battery.RateW), Remaining: fp(live.Battery.Remaining), Degraded: fp(live.Battery.Degraded)}
			if live.Battery.RateW != nil {
				ch := *live.Battery.RateW > 0
				b.Charging = &ch
			}
			s.Battery = b
		}
	} else {
		st.Admin = isAdmin()
	}
	st.HasCPUTemp = s.CPU.TempC != nil
	st.HasGPU = len(s.GPUs) > 0
	s.Sensors = st
	return s
}

func round1(v float64) float64 { return math.Round(v*10) / 10 }

func (c *Collector) sampleDisks(now time.Time, live *Live) []Disk {
	// refresh capacity every 8 s, IO every sample
	if c.disks == nil || now.Sub(c.disksAt) > 8*time.Second {
		var list []Disk
		parts, _ := disk.Partitions(false)
		seen := map[string]bool{}
		for _, p := range parts {
			if p.Fstype == "" || strings.Contains(strings.Join(p.Opts, ","), "cdrom") || seen[p.Mountpoint] {
				continue
			}
			if skipMount(p.Mountpoint, p.Fstype) {
				continue
			}
			u, err := disk.Usage(p.Mountpoint)
			if err != nil || u.Total == 0 {
				continue
			}
			seen[p.Mountpoint] = true
			name := p.Mountpoint
			list = append(list, Disk{Name: name, FS: p.Fstype, TotalGB: round1(float64(u.Total) / 1073741824), UsedGB: round1(float64(u.Used) / 1073741824), Pct: round1(u.UsedPercent)})
		}
		sort.Slice(list, func(i, j int) bool { return list[i].Name < list[j].Name })
		c.disks, c.disksAt = list, now
	}
	out := make([]Disk, len(c.disks))
	copy(out, c.disks)
	io, err := disk.IOCounters()
	if err == nil {
		dt := now.Sub(c.prevDiskAt).Seconds()
		for i := range out {
			key := strings.TrimSuffix(out[i].Name, "\\")
			cur, ok := io[key]
			if !ok {
				cur, ok = io[strings.TrimPrefix(key, "/dev/")]
			}
			if prev, had := c.prevDisk[key]; ok && had && dt > 0.05 {
				out[i].ReadMBs = round1(float64(cur.ReadBytes-prev.ReadBytes) / 1048576 / dt)
				out[i].WriteMBs = round1(float64(cur.WriteBytes-prev.WriteBytes) / 1048576 / dt)
			}
		}
		c.prevDisk, c.prevDiskAt = io, now
	}
	return out
}

func skipMount(mp, fs string) bool {
	if os.PathSeparator == '/' { // dev machines: hide pseudo and container mounts
		for _, pre := range []string{"/proc", "/sys", "/dev", "/run", "/snap", "/boot/efi", "/etc/", "/var/lib/docker"} {
			if strings.HasPrefix(mp, pre) {
				return true
			}
		}
		switch fs {
		case "tmpfs", "devtmpfs", "overlay", "squashfs", "proc", "sysfs", "cgroup", "cgroup2":
			return true
		}
	}
	return false
}

func (c *Collector) sampleNet(now time.Time) NetStat {
	var ns NetStat
	addrs := netinfo.List()
	ifname := ""
	if len(addrs) > 0 {
		ns.Interface, ns.IP, ifname = addrs[0].Interface, addrs[0].IP, addrs[0].Interface
	}
	all, err := psnet.IOCounters(true)
	if err != nil {
		return ns
	}
	var cur psnet.IOCountersStat
	found := false
	for _, st := range all {
		if st.Name == ifname {
			cur, found = st, true
		}
	}
	if !found {
		for _, st := range all {
			if strings.EqualFold(st.Name, "lo") || strings.Contains(strings.ToLower(st.Name), "loopback") {
				continue
			}
			cur.BytesRecv += st.BytesRecv
			cur.BytesSent += st.BytesSent
		}
	}
	if !c.prevNetAt.IsZero() {
		dt := now.Sub(c.prevNetAt).Seconds()
		if dt > 0.05 && cur.BytesRecv >= c.prevNet.BytesRecv && cur.BytesSent >= c.prevNet.BytesSent {
			ns.DownKBs = round1(float64(cur.BytesRecv-c.prevNet.BytesRecv) / 1024 / dt)
			ns.UpKBs = round1(float64(cur.BytesSent-c.prevNet.BytesSent) / 1024 / dt)
		}
	}
	c.prevNet, c.prevNetAt = cur, now
	ns.TotalDown = round1(float64(cur.BytesRecv) / 1048576)
	ns.TotalUp = round1(float64(cur.BytesSent) / 1048576)
	return ns
}

// ---------------------------------------------------------------- processes

func (c *Collector) procLoop(ctx context.Context) {
	for ctx.Err() == nil {
		d := 2 * time.Second
		if iv := c.interval(); iv > d {
			d = iv
		}
		if c.procWanted.Load() > 0 || c.lastProcs.TS == 0 {
			c.sampleProcs()
		}
		select {
		case <-ctx.Done():
			return
		case <-time.After(d):
		}
	}
}

func (c *Collector) sampleProcs() {
	raw, err := system.ListProcesses()
	if err != nil {
		return
	}
	now := time.Now()
	live, at := c.src.Latest()
	if live != nil && time.Since(at) > 8*time.Second {
		live = nil
	}
	out := make([]Proc, 0, len(raw))
	next := make(map[int32]procPrev, len(raw))
	threads := 0
	for _, r := range raw {
		p := Proc{PID: r.PID, PPID: r.PPID, Name: r.Name, MemMB: round1(float64(r.RSS) / 1048576), Threads: r.Threads, Priority: r.Priority, Started: r.Created}
		threads += int(r.Threads)
		if prev, ok := c.prevProc[r.PID]; ok {
			dt := now.Sub(prev.at).Seconds()
			if dt > 0.2 && r.CPUTime >= prev.cpu {
				v := (r.CPUTime - prev.cpu) / dt / float64(c.logical) * 100
				if v > 100 {
					v = 100
				}
				p.CPU = round1(v)
			}
		}
		next[r.PID] = procPrev{cpu: r.CPUTime, at: now}
		if live != nil && live.GpuProc != nil {
			if g, ok := live.GpuProc[itoa(int(r.PID))]; ok {
				p.GPU = F(round1(g.L))
				if g.M > 0 {
					p.VRAMMB = F(round1(g.M))
				}
			}
		}
		out = append(out, p)
	}
	c.prevProc = next
	snap := ProcSnapshot{T: "p", TS: now.UnixMilli(), Procs: out, Threads: threads}
	c.mu.Lock()
	c.lastProcs = snap
	subs := append([]func(ProcSnapshot){}, c.procSubs...)
	c.mu.Unlock()
	for _, f := range subs {
		f(snap)
	}
}

// ProcDetail returns extended info about one process.
func (c *Collector) ProcDetail(pid int32) (*ProcDetail, bool) {
	raw, err := system.ListProcesses()
	if err != nil {
		return nil, false
	}
	var found *system.RawProc
	kids := 0
	for i := range raw {
		if raw[i].PID == pid {
			found = &raw[i]
		}
		if raw[i].PPID == pid {
			kids++
		}
	}
	if found == nil {
		return nil, false
	}
	d := &ProcDetail{Path: found.Path, User: found.User, Children: kids}
	d.PID, d.PPID, d.Name, d.Threads, d.Priority, d.Started = found.PID, found.PPID, found.Name, found.Threads, found.Priority, found.Created
	d.MemMB = round1(float64(found.RSS) / 1048576)
	for _, p := range c.LastProcs().Procs {
		if p.PID == pid {
			d.CPU, d.GPU, d.VRAMMB = p.CPU, p.GPU, p.VRAMMB
		}
	}
	return d, true
}
