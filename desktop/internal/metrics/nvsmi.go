package metrics

import (
	"context"
	"os"
	"os/exec"
	"strconv"
	"strings"
	"time"
)

var nvsmiPath = func() string {
	if p, err := exec.LookPath("nvidia-smi"); err == nil {
		return p
	}
	for _, p := range []string{
		`C:\Windows\System32\nvidia-smi.exe`,
		`C:\Program Files\NVIDIA Corporation\NVSMI\nvidia-smi.exe`,
	} {
		if _, err := os.Stat(p); err == nil {
			return p
		}
	}
	return ""
}()

func parseNum(s string) *float64 {
	s = strings.TrimSpace(s)
	if s == "" || strings.Contains(s, "N/A") || strings.Contains(s, "[") {
		return nil
	}
	v, err := strconv.ParseFloat(s, 64)
	if err != nil {
		return nil
	}
	return &v
}

// nvidiaSMI is a fallback GPU source used when the sensor helper provides no GPU data.
func nvidiaSMI() []GPU {
	if nvsmiPath == "" {
		return nil
	}
	ctx, cancel := context.WithTimeout(context.Background(), 4*time.Second)
	defer cancel()
	cmd := exec.CommandContext(ctx, nvsmiPath,
		"--query-gpu=name,utilization.gpu,clocks.gr,clocks.mem,temperature.gpu,memory.used,memory.total,power.draw,fan.speed",
		"--format=csv,noheader,nounits")
	hideWindow(cmd)
	out, err := cmd.Output()
	if err != nil {
		return nil
	}
	var gpus []GPU
	for _, line := range strings.Split(strings.TrimSpace(string(out)), "\n") {
		f := strings.Split(line, ",")
		if len(f) < 9 {
			continue
		}
		gpus = append(gpus, GPU{
			Name: strings.TrimSpace(f[0]), Vendor: "NVIDIA",
			Load: parseNum(f[1]), CoreMhz: parseNum(f[2]), MemMhz: parseNum(f[3]), TempC: parseNum(f[4]),
			VRAMUsedMB: parseNum(f[5]), VRAMTotalMB: parseNum(f[6]), PowerW: parseNum(f[7]), FanPct: parseNum(f[8]),
		})
	}
	return gpus
}
