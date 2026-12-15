package metrics

import (
	"encoding/hex"
	"encoding/json"
	"math"
	"runtime"
	"sync"

	"github.com/shirou/gopsutil/v4/cpu"
	"github.com/shirou/gopsutil/v4/host"
)

// HWInfo builds and caches the static hardware inventory shown on the "Hardware" screens.
type HWInfo struct {
	src SensorSource
	mu  sync.Mutex
	val map[string]any
}

func NewHWInfo(src SensorSource) *HWInfo { return &HWInfo{src: src} }

func gcd(a, b int) int {
	for b != 0 {
		a, b = b, a%b
	}
	return a
}

func aspect(w, h int) string {
	if w <= 0 || h <= 0 {
		return ""
	}
	r := float64(w) / float64(h)
	switch {
	case math.Abs(r-16.0/9) < 0.02:
		return "16:9"
	case math.Abs(r-16.0/10) < 0.02:
		return "16:10"
	case math.Abs(r-21.0/9) < 0.06:
		return "21:9"
	case math.Abs(r-32.0/9) < 0.06:
		return "32:9"
	case math.Abs(r-4.0/3) < 0.02:
		return "4:3"
	case math.Abs(r-3.0/2) < 0.02:
		return "3:2"
	}
	g := gcd(w, h)
	return itoa(w/g) + ":" + itoa(h/g)
}

// Get returns the cached inventory, computing it on first use (can take several seconds on Windows).
func (h *HWInfo) Get(force bool) map[string]any {
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.val != nil && !force {
		return h.val
	}
	info := map[string]any{}
	if raw, err := h.src.HardwareInfo(); err == nil {
		_ = json.Unmarshal(raw, &info)
	}
	// ---- monitors: decode EDID
	var mons []map[string]any
	if arr, ok := info["monitors"].([]any); ok {
		for _, it := range arr {
			m, _ := it.(map[string]any)
			if m == nil {
				continue
			}
			out := map[string]any{}
			if cur, ok := m["current"]; ok {
				out["current"] = cur
				if c, ok := cur.(map[string]any); ok {
					w, _ := c["w"].(float64)
					hh, _ := c["h"].(float64)
					out["aspect"] = aspect(int(w), int(hh))
				}
			}
			name, _ := m["name"].(string)
			if hx, _ := m["edid"].(string); hx != "" {
				if b, err := hex.DecodeString(hx); err == nil {
					if e, err := ParseEDID(b); err == nil {
						out["manufacturer"] = e.Manufacturer
						out["manufacturerId"] = e.ManufacturerID
						if e.Name != "" {
							name = e.Name
						}
						out["serial"] = e.Serial
						out["year"], out["week"] = e.Year, e.Week
						out["diagonalIn"] = e.DiagonalIn
						out["widthCm"], out["heightCm"] = e.WidthCm, e.HeightCm
						out["native"] = map[string]any{"w": e.NativeW, "h": e.NativeH, "hz": e.NativeHz}
						out["bitDepth"] = e.BitDepth
						out["hdr"] = e.HDR
						out["digital"] = e.Digital
						out["minHz"], out["maxHz"] = e.MinHz, e.MaxHz
						out["gamma"] = e.Gamma
						out["edidVersion"] = e.Version
						out["productCode"] = e.ProductCode
					}
				}
			}
			if name == "" {
				name = "Generic PnP Monitor"
			}
			out["name"] = name
			if _, ok := out["manufacturer"]; !ok {
				if mc, _ := m["manufacturerCode"].(string); mc != "" {
					if v, ok := vendorNames[mc]; ok {
						out["manufacturer"] = v
					} else {
						out["manufacturer"] = mc
					}
				}
			}
			mons = append(mons, out)
		}
	}
	info["monitors"] = mons
	if mons == nil {
		info["monitors"] = []any{}
	}
	// ---- fallbacks from the portable host/cpu libraries
	if _, ok := info["os"]; !ok {
		if hi, err := host.Info(); err == nil {
			info["os"] = map[string]any{"caption": hi.Platform + " " + hi.PlatformVersion, "version": hi.KernelVersion, "arch": hi.KernelArch, "host": hi.Hostname}
		}
	}
	if _, ok := info["cpu"]; !ok {
		if ci, err := cpu.Info(); err == nil && len(ci) > 0 {
			phys, _ := cpu.Counts(false)
			logi, _ := cpu.Counts(true)
			info["cpu"] = map[string]any{"name": ci[0].ModelName, "cores": phys, "threads": logi, "maxMhz": ci[0].Mhz}
		}
	}
	info["platform"] = runtime.GOOS
	h.val = info
	return info
}
