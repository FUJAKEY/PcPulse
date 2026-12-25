package metrics

import (
	"encoding/json"
	"sync"
	"time"
)

// Live mirrors one JSON line produced by PcPulse.Sensors.exe.
type Live struct {
	TS    int64 `json:"ts"`
	Admin bool  `json:"admin"`
	LHM   bool  `json:"lhm"`
	// PawnIO driver present; without it CPU temperature, power and per-core sensors are unavailable.
	PawnIO bool `json:"pawnio"`
	CPU    struct {
		Name  string   `json:"name"`
		TempC *float64 `json:"tempC"`
		// TempApprox marks a board thermal-zone reading used when the CPU's own sensor is unavailable.
		TempApprox bool      `json:"tempApprox"`
		ThreadMhz  []float64 `json:"threadMhz"`
		PowerW     *float64  `json:"powerW"`
		Voltage    *float64  `json:"voltage"`
		Mhz        *float64  `json:"mhz"`
		LhmMhz     *float64  `json:"lhmMhz"`
		BaseMhz    *float64  `json:"baseMhz"`
		Cores      []struct {
			N     string   `json:"n"`
			Mhz   float64  `json:"mhz"`
			TempC *float64 `json:"tempC"`
		} `json:"cores"`
	} `json:"cpu"`
	GPUs []struct {
		Name        string   `json:"name"`
		Vendor      string   `json:"vendor"`
		Integrated  bool     `json:"integrated"`
		Load        *float64 `json:"load"`
		CoreMhz     *float64 `json:"coreMhz"`
		MemMhz      *float64 `json:"memMhz"`
		TempC       *float64 `json:"tempC"`
		HotspotC    *float64 `json:"hotspotC"`
		MemTempC    *float64 `json:"memTempC"`
		VRAMUsedMB  *float64 `json:"vramUsedMB"`
		VRAMTotalMB *float64 `json:"vramTotalMB"`
		SharedMB    *float64 `json:"sharedUsedMB"`
		PowerW      *float64 `json:"powerW"`
		FanRPM      *float64 `json:"fanRpm"`
		FanPct      *float64 `json:"fanPct"`
		Voltage     *float64 `json:"voltage"`
	} `json:"gpus"`
	Storage []struct {
		Name     string   `json:"name"`
		TempC    *float64 `json:"tempC"`
		LifeLeft *float64 `json:"lifeLeftPct"`
		ReadMBs  *float64 `json:"readMBs"`
		WriteMBs *float64 `json:"writeMBs"`
	} `json:"storage"`
	Board struct {
		Name  string      `json:"name"`
		Fans  []NamedFan  `json:"fans"`
		Temps []NamedTemp `json:"temps"`
	} `json:"board"`
	Battery struct {
		Pct       *float64 `json:"pct"`
		Degraded  *float64 `json:"degradedPct"`
		RateW     *float64 `json:"rateW"`
		Remaining *float64 `json:"remainingMin"`
	} `json:"battery"`
	GpuProc map[string]struct {
		L float64 `json:"l"`
		M float64 `json:"m"`
	} `json:"gpuProc"`
	Error string `json:"error"`
}

// SensorSource supplies live sensor data (a helper process on Windows, a simulator elsewhere).
type SensorSource interface {
	Start(intervalMs int, enabled bool)
	Stop()
	Latest() (*Live, time.Time)
	Running() bool
	// HardwareInfo returns the raw static inventory JSON (may block for a few seconds).
	HardwareInfo() ([]byte, error)
}

type liveBox struct {
	mu   sync.RWMutex
	live *Live
	at   time.Time
}

func (b *liveBox) set(l *Live) {
	b.mu.Lock()
	b.live, b.at = l, time.Now()
	b.mu.Unlock()
}

func (b *liveBox) get() (*Live, time.Time) {
	b.mu.RLock()
	defer b.mu.RUnlock()
	return b.live, b.at
}

func parseLive(line []byte) (*Live, error) {
	var l Live
	if err := json.Unmarshal(line, &l); err != nil {
		return nil, err
	}
	return &l, nil
}
