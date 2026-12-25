using System;
using System.Collections.Generic;
using System.Linq;
using System.Management;
using System.Security.Principal;
using System.Threading;
using LibreHardwareMonitor.Hardware;

namespace PcPulse.Sensors
{
    /// <summary>Streams live sensor readings as one JSON object per line.</summary>
    internal sealed class Live
    {
        private Computer _pc;
        private readonly int _intervalMs;
        private readonly bool _admin;
        private bool _hwOk;
        private bool _driver;
        private readonly CpuClock _clock = new CpuClock();

        // background WMI snapshot
        private volatile WmiSnapshot _wmi = new WmiSnapshot();

        private sealed class WmiSnapshot
        {
            public double? CpuMhz;
            public double? CpuPerfPct;
            public double? BaseMhz;
            public double? AcpiTempC;
            public Dictionary<int, double> GpuProcLoad = new Dictionary<int, double>();
            public Dictionary<int, double> GpuProcVramMb = new Dictionary<int, double>();
            public double? GpuTotalLoad;
        }

        public Live(int intervalMs)
        {
            _intervalMs = Math.Max(500, intervalMs);
            try { _admin = new WindowsPrincipal(WindowsIdentity.GetCurrent()).IsInRole(WindowsBuiltInRole.Administrator); } catch { }
        }

        public void Run()
        {
            try
            {
                _pc = new Computer
                {
                    IsCpuEnabled = true,
                    IsGpuEnabled = true,
                    IsMemoryEnabled = false,
                    IsMotherboardEnabled = true,
                    IsStorageEnabled = true,
                    IsBatteryEnabled = true,
                    IsControllerEnabled = false,
                    IsNetworkEnabled = false
                };
                _pc.Open();
                _hwOk = true;
            }
            catch (Exception ex)
            {
                _hwOk = false;
                Console.Error.WriteLine("lhm-open-failed: " + ex.Message);
            }

            var wmiThread = new Thread(WmiLoop) { IsBackground = true, Name = "wmi" };
            wmiThread.Start();

            long tick = 0;
            while (true)
            {
                var started = DateTime.UtcNow;
                string line;
                try { line = Snapshot(tick); }
                catch (Exception ex) { line = new Json().Obj().P("error", ex.Message).End().ToString(); }
                Console.Out.WriteLine(line);
                Console.Out.Flush();
                tick++;
                var spent = (int)(DateTime.UtcNow - started).TotalMilliseconds;
                Thread.Sleep(Math.Max(50, _intervalMs - spent));
            }
        }

        // ---------------------------------------------------------------- WMI
        private void WmiLoop()
        {
            int n = 0;
            while (true)
            {
                var snap = new WmiSnapshot();
                var old = _wmi;
                try
                {
                    // CPU current frequency, same math Task Manager uses
                    foreach (var o in Wmi.Query("SELECT Name, ProcessorFrequency, PercentProcessorPerformance FROM Win32_PerfFormattedData_Counters_ProcessorInformation WHERE Name='_Total'"))
                    {
                        var f = Wmi.D(o, "ProcessorFrequency");
                        var p = Wmi.D(o, "PercentProcessorPerformance");
                        snap.BaseMhz = f;
                        snap.CpuPerfPct = p;
                        if (f.HasValue && p.HasValue && f > 0 && p > 0) snap.CpuMhz = f.Value * p.Value / 100.0;
                        else if (f.HasValue && f > 0) snap.CpuMhz = f;
                    }
                }
                catch { }

                if (n % 2 == 0)
                {
                    try
                    {
                        var load = new Dictionary<int, Dictionary<string, double>>();
                        double total = 0;
                        foreach (var o in Wmi.Query("SELECT Name, UtilizationPercentage FROM Win32_PerfFormattedData_GPUPerformanceCounters_GPUEngine WHERE UtilizationPercentage > 0"))
                        {
                            var name = Wmi.S(o, "Name") ?? "";
                            var v = Wmi.D(o, "UtilizationPercentage") ?? 0;
                            int pid = ParsePid(name);
                            if (pid < 0) continue;
                            int ix = name.IndexOf("engtype_", StringComparison.Ordinal);
                            string eng = ix >= 0 ? name.Substring(ix + 8) : "x";
                            Dictionary<string, double> per;
                            if (!load.TryGetValue(pid, out per)) { per = new Dictionary<string, double>(); load[pid] = per; }
                            double cur; per.TryGetValue(eng, out cur); per[eng] = cur + v;
                            if (eng.StartsWith("3D", StringComparison.OrdinalIgnoreCase)) total += v;
                        }
                        foreach (var kv in load) snap.GpuProcLoad[kv.Key] = Math.Min(100, kv.Value.Values.Max());
                        snap.GpuTotalLoad = Math.Min(100, total);
                    }
                    catch { }

                    try
                    {
                        foreach (var o in Wmi.Query("SELECT Name, DedicatedUsage FROM Win32_PerfFormattedData_GPUPerformanceCounters_GPUProcessMemory"))
                        {
                            int pid = ParsePid(Wmi.S(o, "Name") ?? "");
                            if (pid < 0) continue;
                            double mb = (Wmi.D(o, "DedicatedUsage") ?? 0) / 1048576.0;
                            double cur; snap.GpuProcVramMb.TryGetValue(pid, out cur); snap.GpuProcVramMb[pid] = cur + mb;
                        }
                    }
                    catch { }
                }
                else
                {
                    snap.GpuProcLoad = old.GpuProcLoad;
                    snap.GpuProcVramMb = old.GpuProcVramMb;
                    snap.GpuTotalLoad = old.GpuTotalLoad;
                }

                if (n % 5 == 0)
                {
                    try
                    {
                        double? best = null;
                        foreach (var o in Wmi.Query(@"root\wmi", "SELECT CurrentTemperature FROM MSAcpi_ThermalZoneTemperature"))
                        {
                            var t = Wmi.D(o, "CurrentTemperature");
                            if (t.HasValue) { var c = t.Value / 10.0 - 273.15; if (c > 0 && c < 130 && (!best.HasValue || c > best)) best = c; }
                        }
                        foreach (var o in Wmi.Query("SELECT Temperature, HighPrecisionTemperature FROM Win32_PerfFormattedData_Counters_ThermalZoneInformation"))
                        {
                            var hp = Wmi.D(o, "HighPrecisionTemperature"); // tenths of a kelvin
                            var k = hp.HasValue && hp > 0 ? hp / 10.0 : Wmi.D(o, "Temperature");
                            if (k.HasValue) { var c = k.Value - 273.15; if (c > 0 && c < 130 && (!best.HasValue || c > best)) best = c; }
                        }
                        snap.AcpiTempC = best;
                    }
                    catch { }
                }
                else snap.AcpiTempC = old.AcpiTempC;

                _wmi = snap;
                n++;
                Thread.Sleep(1000);
            }
        }

        private static int ParsePid(string name)
        {
            // "pid_1234_luid_0x..._phys_0_eng_0_engtype_3D"
            if (!name.StartsWith("pid_", StringComparison.Ordinal)) return -1;
            int end = name.IndexOf('_', 4);
            if (end < 0) return -1;
            int pid;
            return int.TryParse(name.Substring(4, end - 4), out pid) ? pid : -1;
        }

        // ---------------------------------------------------------------- LHM
        private static void UpdateHw(IHardware hw)
        {
            try { hw.Update(); } catch { }
            foreach (var sh in hw.SubHardware) UpdateHw(sh);
        }

        private static IEnumerable<ISensor> AllSensors(IHardware hw)
        {
            foreach (var s in hw.Sensors) yield return s;
            foreach (var sh in hw.SubHardware)
                foreach (var s in AllSensors(sh)) yield return s;
        }

        private static double? V(ISensor s) { return s != null && s.Value.HasValue ? (double?)s.Value.Value : null; }

        // Temperatures, clocks, power and voltages read as 0 when the sensor cannot be accessed: report "no value" instead.
        private static double? Pos(ISensor s) { var v = V(s); return v.HasValue && v.Value > 0 ? v : null; }

        // LHM is built for this: CPU temperature, power and clocks need the separately installed PawnIO driver.
        private static bool DriverInstalled()
        {
            try { return LibreHardwareMonitor.PawnIo.PawnIo.IsInstalled; } catch { return false; }
        }

        private static ISensor Find(IEnumerable<ISensor> list, SensorType t, params string[] names)
        {
            foreach (var n in names)
            {
                var hit = list.FirstOrDefault(s => s.SensorType == t && string.Equals(s.Name, n, StringComparison.OrdinalIgnoreCase));
                if (hit != null && hit.Value.HasValue) return hit;
            }
            foreach (var n in names)
            {
                var hit = list.FirstOrDefault(s => s.SensorType == t && s.Name.IndexOf(n, StringComparison.OrdinalIgnoreCase) >= 0 && s.Value.HasValue);
                if (hit != null) return hit;
            }
            return null;
        }

        private string Snapshot(long tick)
        {
            var w = _wmi;
            var j = new Json().Obj();
            j.P("ts", DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
            j.P("admin", _admin);
            j.P("lhm", _hwOk);
            if (tick % 10 == 0) _driver = DriverInstalled();
            j.P("pawnio", _driver);

            var cpus = new List<IHardware>();
            var gpus = new List<IHardware>();
            var storage = new List<IHardware>();
            var boards = new List<IHardware>();
            var batteries = new List<IHardware>();

            if (_hwOk)
            {
                foreach (var hw in _pc.Hardware)
                {
                    switch (hw.HardwareType)
                    {
                        case HardwareType.Cpu: cpus.Add(hw); break;
                        case HardwareType.GpuNvidia:
                        case HardwareType.GpuAmd:
                        case HardwareType.GpuIntel: gpus.Add(hw); break;
                        case HardwareType.Storage: storage.Add(hw); break;
                        case HardwareType.Motherboard: boards.Add(hw); break;
                        case HardwareType.Battery: batteries.Add(hw); break;
                    }
                }
                foreach (var h in cpus) UpdateHw(h);
                foreach (var h in gpus) UpdateHw(h);
                if (tick % 5 == 0)
                {
                    foreach (var h in storage) UpdateHw(h);
                    foreach (var h in boards) UpdateHw(h);
                    foreach (var h in batteries) UpdateHw(h);
                }
            }

            // ---- CPU
            j.Name("cpu").Obj();
            var cpu = cpus.FirstOrDefault();
            double? lhmClock = null;
            double? cpuTemp = null;
            if (cpu != null)
            {
                // "Distance to TjMax" sensors are headroom, not temperatures
                var s = AllSensors(cpu).Where(x => x.Name.IndexOf("TjMax", StringComparison.OrdinalIgnoreCase) < 0).ToList();
                j.P("name", cpu.Name);
                cpuTemp = Pos(Find(s, SensorType.Temperature, "CPU Package", "Core (Tctl/Tdie)", "Tctl/Tdie", "Core Max", "Package", "Core Average", "CPU"));
                if (!cpuTemp.HasValue)
                {
                    var temps = s.Where(x => x.SensorType == SensorType.Temperature && x.Value.HasValue && x.Value.Value > 0).Select(x => (double)x.Value.Value).ToList();
                    if (temps.Count > 0) cpuTemp = temps.Max();
                }
                j.P("powerW", Pos(Find(s, SensorType.Power, "CPU Package", "Package")));
                j.P("voltage", Pos(Find(s, SensorType.Voltage, "CPU Core", "Core #1", "VID")));

                var clocks = s.Where(x => x.SensorType == SensorType.Clock && x.Name.StartsWith("Core", StringComparison.OrdinalIgnoreCase) && x.Value.HasValue && x.Value.Value > 0)
                    .OrderBy(x => x.Name.Length).ThenBy(x => x.Name, StringComparer.OrdinalIgnoreCase).ToList();
                if (clocks.Count > 0) lhmClock = clocks.Average(x => (double)x.Value.Value);

                j.Name("cores").Arr();
                var coreTemps = s.Where(x => x.SensorType == SensorType.Temperature && x.Name.StartsWith("Core #", StringComparison.OrdinalIgnoreCase) && x.Value.HasValue && x.Value.Value > 0).ToList();
                foreach (var c in clocks.Where(x => x.Name.StartsWith("Core #", StringComparison.OrdinalIgnoreCase)))
                {
                    j.Obj().P("n", c.Name).P("mhz", (double)c.Value.Value, 0);
                    var ct = coreTemps.FirstOrDefault(x => string.Equals(x.Name, c.Name, StringComparison.OrdinalIgnoreCase));
                    if (ct != null) j.P("tempC", (double)ct.Value.Value);
                    j.End();
                }
                j.EndArr();
            }
            // Without the driver (or on unsupported chips) fall back to the board's thermal zone; clients mark it as approximate.
            if (!cpuTemp.HasValue && w.AcpiTempC.HasValue)
            {
                cpuTemp = w.AcpiTempC;
                j.P("tempApprox", true);
            }
            j.P("tempC", cpuTemp);

            var threads = _clock.Read();
            j.Name("threadMhz").Arr();
            foreach (var m in threads) j.Num(m, 0);
            j.EndArr();
            j.P("mhz", threads.Count > 0 ? threads.Average() : (lhmClock ?? w.CpuMhz), 0);
            j.P("lhmMhz", lhmClock, 0);
            j.P("baseMhz", _clock.BaseMhz ?? w.BaseMhz, 0);
            j.P("perfPct", w.CpuPerfPct, 0);
            j.End();

            // ---- GPUs
            j.Name("gpus").Arr();
            foreach (var g in gpus)
            {
                var s = AllSensors(g).ToList();
                j.Obj();
                j.P("name", g.Name);
                j.P("vendor", g.HardwareType == HardwareType.GpuNvidia ? "NVIDIA" : g.HardwareType == HardwareType.GpuAmd ? "AMD" : "Intel");
                // Intel Arc A/B-series cards are discrete
                j.P("integrated", g.HardwareType == HardwareType.GpuIntel && !System.Text.RegularExpressions.Regex.IsMatch(g.Name, @"Arc.*\b[AB]\d{3}"));
                var load = Find(s, SensorType.Load, "GPU Core", "D3D 3D", "GPU Total");
                j.P("load", V(load) ?? (g.HardwareType == HardwareType.GpuIntel ? w.GpuTotalLoad : null), 0);
                j.P("coreMhz", Pos(Find(s, SensorType.Clock, "GPU Core", "Core")), 0);
                j.P("memMhz", Pos(Find(s, SensorType.Clock, "GPU Memory", "Memory")), 0);
                j.P("tempC", Pos(Find(s, SensorType.Temperature, "GPU Core", "GPU Temperature", "GPU")));
                j.P("hotspotC", Pos(Find(s, SensorType.Temperature, "GPU Hot Spot", "Hot Spot")));
                j.P("memTempC", Pos(Find(s, SensorType.Temperature, "GPU Memory Junction", "GPU Memory")));
                var used = Find(s, SensorType.SmallData, "GPU Memory Used", "D3D Dedicated Memory Used");
                var tot = Find(s, SensorType.SmallData, "GPU Memory Total", "D3D Dedicated Memory Total");
                j.P("vramUsedMB", V(used), 0);
                j.P("vramTotalMB", V(tot), 0);
                var shared = Find(s, SensorType.SmallData, "D3D Shared Memory Used");
                j.P("sharedUsedMB", V(shared), 0);
                j.P("powerW", Pos(Find(s, SensorType.Power, "GPU Package", "GPU Power", "GPU Core", "Package")));
                j.P("fanRpm", V(Find(s, SensorType.Fan, "GPU Fan", "Fan")), 0);
                j.P("fanPct", V(Find(s, SensorType.Control, "GPU Fan", "Fan")), 0);
                j.P("voltage", Pos(Find(s, SensorType.Voltage, "GPU Core")), 3);
                j.P("videoEngine", V(Find(s, SensorType.Load, "GPU Video Engine", "D3D Video Decode")), 0);
                j.End();
            }
            j.EndArr();

            // ---- storage (slow cadence is handled by LHM caching of values)
            j.Name("storage").Arr();
            foreach (var d in storage)
            {
                var s = AllSensors(d).ToList();
                j.Obj().P("name", d.Name);
                j.P("tempC", Pos(Find(s, SensorType.Temperature, "Temperature", "Composite", "Drive Temperature")));
                j.P("usedPct", V(Find(s, SensorType.Load, "Used Space")));
                j.P("lifeLeftPct", V(Find(s, SensorType.Level, "Remaining Life", "Life", "Available Spare")));
                j.P("writtenGB", V(Find(s, SensorType.Data, "Data Written", "Total Bytes Written")), 0);
                j.P("readMBs", V(Find(s, SensorType.Throughput, "Read Rate")) / 1048576.0, 2);
                j.P("writeMBs", V(Find(s, SensorType.Throughput, "Write Rate")) / 1048576.0, 2);
                j.End();
            }
            j.EndArr();

            // ---- motherboard
            j.Name("board").Obj();
            if (boards.Count > 0)
            {
                j.P("name", boards[0].Name);
                j.Name("fans").Arr();
                foreach (var s in boards.SelectMany(AllSensors).Where(x => x.SensorType == SensorType.Fan && x.Value.HasValue && x.Value.Value > 0))
                    j.Obj().P("n", s.Name).P("rpm", (double)s.Value.Value, 0).End();
                j.EndArr();
                j.Name("temps").Arr();
                foreach (var s in boards.SelectMany(AllSensors).Where(x => x.SensorType == SensorType.Temperature && x.Value.HasValue && x.Value.Value > 0 && x.Value.Value < 120))
                    j.Obj().P("n", s.Name).P("c", (double)s.Value.Value).End();
                j.EndArr();
            }
            j.End();

            // ---- battery
            j.Name("battery").Obj();
            var bat = batteries.FirstOrDefault();
            if (bat != null)
            {
                var s = AllSensors(bat).ToList();
                j.P("pct", V(Find(s, SensorType.Level, "Charge Level")), 0);
                j.P("degradedPct", V(Find(s, SensorType.Level, "Degradation Level")), 0);
                j.P("voltage", V(Find(s, SensorType.Voltage, "Voltage")), 2);
                j.P("rateW", V(Find(s, SensorType.Power, "Charge/Discharge Rate", "Charge Rate", "Discharge Rate")), 1);
                j.P("remainingMin", V(Find(s, SensorType.TimeSpan, "Remaining Time")) / 60.0, 0);
            }
            j.End();

            // ---- per-process GPU
            j.Name("gpuProc").Obj();
            foreach (var kv in w.GpuProcLoad)
            {
                double vram; w.GpuProcVramMb.TryGetValue(kv.Key, out vram);
                j.Name(kv.Key.ToString()).Obj().P("l", kv.Value, 1).P("m", vram, 0).End();
            }
            foreach (var kv in w.GpuProcVramMb)
            {
                if (w.GpuProcLoad.ContainsKey(kv.Key) || kv.Value < 1) continue;
                j.Name(kv.Key.ToString()).Obj().P("l", 0.0, 1).P("m", kv.Value, 0).End();
            }
            j.End();

            j.End();
            return j.ToString();
        }
    }
}
