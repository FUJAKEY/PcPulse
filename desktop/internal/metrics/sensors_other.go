//go:build !windows

package metrics

import (
	"encoding/hex"
	"encoding/json"
	"math"
	"sync"
	"time"
)

// simSource simulates the Windows sensor helper so the agent can be developed and tested on Linux/macOS.
type simSource struct {
	box     liveBox
	mu      sync.Mutex
	stop    chan struct{}
	running bool
}

func NewSensorSource(baseDir string) SensorSource { return &simSource{} }

func (s *simSource) Start(intervalMs int, enabled bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if !enabled {
		s.stopLocked()
		return
	}
	if s.running {
		return
	}
	s.stop = make(chan struct{})
	s.running = true
	go s.loop(s.stop)
}

func (s *simSource) stopLocked() {
	if s.running {
		close(s.stop)
		s.running = false
	}
}
func (s *simSource) Stop()                      { s.mu.Lock(); s.stopLocked(); s.mu.Unlock() }
func (s *simSource) Running() bool              { s.mu.Lock(); defer s.mu.Unlock(); return s.running }
func (s *simSource) Latest() (*Live, time.Time) { return s.box.get() }

func (s *simSource) loop(stop chan struct{}) {
	t := time.NewTicker(time.Second)
	defer t.Stop()
	for {
		now := time.Now()
		x := float64(now.UnixNano()) / 1e9
		l := &Live{TS: now.UnixMilli(), Admin: true, LHM: true, PawnIO: true}
		l.CPU.Name = "Simulated CPU @ 4.2GHz"
		l.CPU.TempC = F(52 + 12*math.Sin(x/9))
		l.CPU.PowerW = F(48 + 20*math.Sin(x/5))
		l.CPU.Mhz = F(3600 + 900*math.Sin(x/7))
		l.CPU.BaseMhz = F(3600)
		l.GPUs = append(l.GPUs, struct {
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
		}{
			Name: "Simulated GeForce RTX 4070", Vendor: "NVIDIA",
			Load: F(40 + 35*math.Sin(x/6)), CoreMhz: F(1800 + 600*math.Sin(x/4)), MemMhz: F(10501),
			TempC: F(58 + 10*math.Sin(x/8)), HotspotC: F(68 + 10*math.Sin(x/8)),
			VRAMUsedMB: F(4200 + 800*math.Sin(x/11)), VRAMTotalMB: F(12282), PowerW: F(120 + 60*math.Sin(x/6)),
			FanRPM: F(1400 + 300*math.Sin(x/6)), FanPct: F(45),
		})
		l.Board.Fans = []NamedFan{{"CPU Fan", 1180 + 100*math.Sin(x/3)}, {"System Fan #1", 860}}
		l.Board.Temps = []NamedTemp{{"Motherboard", 38}, {"VRM", 47}}
		l.Storage = append(l.Storage, struct {
			Name     string   `json:"name"`
			TempC    *float64 `json:"tempC"`
			LifeLeft *float64 `json:"lifeLeftPct"`
			ReadMBs  *float64 `json:"readMBs"`
			WriteMBs *float64 `json:"writeMBs"`
		}{Name: "Simulated NVMe SSD 1TB", TempC: F(41 + 3*math.Sin(x/12)), LifeLeft: F(96)})
		l.GpuProc = map[string]struct {
			L float64 `json:"l"`
			M float64 `json:"m"`
		}{}
		s.box.set(l)
		select {
		case <-stop:
			return
		case <-t.C:
		}
	}
}

func (s *simSource) HardwareInfo() ([]byte, error) {
	edid := hex.EncodeToString(SampleEDID("DEL", "DELL U2723QE", 2023, 14, 60, 34, 3840, 2160, 60))
	edid2 := hex.EncodeToString(SampleEDID("GSM", "LG ULTRAGEAR", 2021, 31, 60, 34, 2560, 1440, 165))
	info := map[string]any{
		"os":    map[string]any{"caption": "Microsoft Windows 11 Pro (simulated)", "version": "10.0.22631", "build": "22631", "arch": "64-bit", "host": "DEV-PC", "installDate": "2024-02-10"},
		"board": map[string]any{"manufacturer": "ASUSTeK COMPUTER INC.", "product": "ROG STRIX B650-A GAMING WIFI", "biosVendor": "American Megatrends Inc.", "biosVersion": "2611", "biosDate": "2024-03-01", "isLaptop": false},
		"cpu":   map[string]any{"name": "Simulated CPU @ 4.2GHz", "manufacturer": "AuthenticAMD", "cores": 8, "threads": 16, "maxMhz": 4200, "l2KB": 8192, "l3KB": 32768, "socket": "AM5", "virtualization": true},
		"gpus":  []any{map[string]any{"name": "Simulated GeForce RTX 4070", "driver": "552.44", "driverDate": "2024-04-16", "vramMB": 12282}},
		"ram": map[string]any{"totalGB": 32, "slots": 4, "used": 2, "modules": []any{
			map[string]any{"slot": "DIMM_A2", "manufacturer": "Kingston", "part": "KF560C36-16", "capGB": 16, "mhz": 6000, "type": "DDR5", "form": "DIMM"},
			map[string]any{"slot": "DIMM_B2", "manufacturer": "Kingston", "part": "KF560C36-16", "capGB": 16, "mhz": 6000, "type": "DDR5", "form": "DIMM"}}},
		"disks": []any{
			map[string]any{"model": "Samsung SSD 980 PRO 1TB", "media": "SSD", "bus": "NVMe", "sizeGB": 1000, "health": "healthy", "firmware": "5B2QGXA7"},
			map[string]any{"model": "WDC WD20EZAZ-00GGJB0", "media": "HDD", "bus": "SATA", "sizeGB": 2000, "health": "healthy", "rpm": 5400}},
		"monitors": []any{
			map[string]any{"instance": "DISPLAY\\DELA0B1\\5&1&0&UID1_0", "edid": edid, "current": map[string]any{"w": 3840, "h": 2160, "hz": 60, "x": 0, "y": 0, "bits": 32, "primary": true}},
			map[string]any{"instance": "DISPLAY\\GSM5BBF\\5&1&0&UID2_0", "edid": edid2, "current": map[string]any{"w": 2560, "h": 1440, "hz": 165, "x": 3840, "y": 0, "bits": 32}}},
		"nics": []any{map[string]any{"name": "Intel(R) Ethernet Controller I225-V", "conn": "Ethernet", "mac": "AA:BB:CC:DD:EE:FF", "mbps": 2500}},
	}
	return json.Marshal(info)
}
