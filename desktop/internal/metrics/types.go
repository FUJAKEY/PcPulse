// Package metrics gathers live system statistics and static hardware information.
package metrics

// F returns a pointer to v (optional JSON number).
func F(v float64) *float64 { return &v }

type Core struct {
	Load  float64  `json:"load"`
	Mhz   *float64 `json:"mhz,omitempty"`
	TempC *float64 `json:"tempC,omitempty"`
}

type CPU struct {
	Name       string   `json:"name,omitempty"`
	Load       float64  `json:"load"`
	Mhz        *float64 `json:"mhz,omitempty"`
	BaseMhz    *float64 `json:"baseMhz,omitempty"`
	TempC      *float64 `json:"tempC,omitempty"`
	TempApprox bool     `json:"tempApprox,omitempty"`
	PowerW     *float64 `json:"powerW,omitempty"`
	Voltage    *float64 `json:"voltage,omitempty"`
	Cores      []Core   `json:"cores"`
	Logical    int      `json:"logical"`
	Physical   int      `json:"physical"`
	Processes  int      `json:"processes"`
	Threads    int      `json:"threads"`
}

type GPU struct {
	Name        string   `json:"name"`
	Vendor      string   `json:"vendor,omitempty"`
	Integrated  bool     `json:"integrated,omitempty"`
	Load        *float64 `json:"load,omitempty"`
	CoreMhz     *float64 `json:"coreMhz,omitempty"`
	MemMhz      *float64 `json:"memMhz,omitempty"`
	TempC       *float64 `json:"tempC,omitempty"`
	HotspotC    *float64 `json:"hotspotC,omitempty"`
	MemTempC    *float64 `json:"memTempC,omitempty"`
	VRAMUsedMB  *float64 `json:"vramUsedMB,omitempty"`
	VRAMTotalMB *float64 `json:"vramTotalMB,omitempty"`
	SharedMB    *float64 `json:"sharedUsedMB,omitempty"`
	PowerW      *float64 `json:"powerW,omitempty"`
	FanRPM      *float64 `json:"fanRpm,omitempty"`
	FanPct      *float64 `json:"fanPct,omitempty"`
	Voltage     *float64 `json:"voltage,omitempty"`
}

type RAM struct {
	TotalMB     float64 `json:"totalMB"`
	UsedMB      float64 `json:"usedMB"`
	AvailMB     float64 `json:"availMB"`
	Pct         float64 `json:"pct"`
	CommitUsed  float64 `json:"commitUsedMB,omitempty"`
	CommitLimit float64 `json:"commitLimitMB,omitempty"`
	SwapUsedMB  float64 `json:"swapUsedMB"`
	SwapTotalMB float64 `json:"swapTotalMB"`
	CachedMB    float64 `json:"cachedMB,omitempty"`
}

type Disk struct {
	Name     string   `json:"name"`
	Label    string   `json:"label,omitempty"`
	FS       string   `json:"fs,omitempty"`
	TotalGB  float64  `json:"totalGB"`
	UsedGB   float64  `json:"usedGB"`
	Pct      float64  `json:"pct"`
	ReadMBs  float64  `json:"readMBs"`
	WriteMBs float64  `json:"writeMBs"`
	TempC    *float64 `json:"tempC,omitempty"`
}

type NetStat struct {
	DownKBs   float64 `json:"downKBs"`
	UpKBs     float64 `json:"upKBs"`
	TotalDown float64 `json:"totalDownMB"`
	TotalUp   float64 `json:"totalUpMB"`
	Interface string  `json:"iface,omitempty"`
	IP        string  `json:"ip,omitempty"`
}

type Battery struct {
	Pct       *float64 `json:"pct,omitempty"`
	Charging  *bool    `json:"charging,omitempty"`
	RateW     *float64 `json:"rateW,omitempty"`
	Remaining *float64 `json:"remainingMin,omitempty"`
	Degraded  *float64 `json:"degradedPct,omitempty"`
}

type NamedFan struct {
	Name string  `json:"n"`
	RPM  float64 `json:"rpm"`
}
type NamedTemp struct {
	Name string  `json:"n"`
	C    float64 `json:"c"`
}

type Board struct {
	Name  string      `json:"name,omitempty"`
	Fans  []NamedFan  `json:"fans,omitempty"`
	Temps []NamedTemp `json:"temps,omitempty"`
}

type StorageSensor struct {
	Name     string   `json:"name"`
	TempC    *float64 `json:"tempC,omitempty"`
	LifeLeft *float64 `json:"lifeLeftPct,omitempty"`
	ReadMBs  *float64 `json:"readMBs,omitempty"`
	WriteMBs *float64 `json:"writeMBs,omitempty"`
}

// SensorStatus tells clients how rich the sensor data is.
type SensorStatus struct {
	Helper     bool `json:"helper"` // sensor helper process running
	Admin      bool `json:"admin"`  // agent runs elevated (needed for CPU temp on most boards)
	LHM        bool `json:"lhm"`
	HasCPUTemp bool `json:"hasCpuTemp"`
	HasGPU     bool `json:"hasGpu"`
	Driver     bool `json:"driver"` // PawnIO sensor driver installed
}

type Snapshot struct {
	T       string          `json:"t"`
	TS      int64           `json:"ts"`
	Uptime  int64           `json:"uptime"`
	CPU     CPU             `json:"cpu"`
	GPUs    []GPU           `json:"gpus"`
	RAM     RAM             `json:"ram"`
	Disks   []Disk          `json:"disks"`
	Net     NetStat         `json:"net"`
	Battery *Battery        `json:"battery,omitempty"`
	Board   *Board          `json:"board,omitempty"`
	Storage []StorageSensor `json:"storage,omitempty"`
	Sensors SensorStatus    `json:"sensors"`
}

type Proc struct {
	PID      int32    `json:"pid"`
	PPID     int32    `json:"ppid"`
	Name     string   `json:"name"`
	CPU      float64  `json:"cpu"`
	GPU      *float64 `json:"gpu,omitempty"`
	MemMB    float64  `json:"mem"`
	VRAMMB   *float64 `json:"vram,omitempty"`
	Threads  int32    `json:"thr"`
	Priority string   `json:"prio,omitempty"`
	Started  int64    `json:"started,omitempty"`
}

type ProcSnapshot struct {
	T       string `json:"t"`
	TS      int64  `json:"ts"`
	Procs   []Proc `json:"procs"`
	Threads int    `json:"threads"`
}

type ProcDetail struct {
	Proc
	Path     string `json:"path"`
	User     string `json:"user,omitempty"`
	Children int    `json:"children"`
}

type History struct {
	Step    int       `json:"stepMs"`
	CPU     []float64 `json:"cpu"`
	GPU     []float64 `json:"gpu"`
	RAM     []float64 `json:"ram"`
	CPUTemp []float64 `json:"cpuTemp"`
	GPUTemp []float64 `json:"gpuTemp"`
	Down    []float64 `json:"down"`
	Up      []float64 `json:"up"`
}
