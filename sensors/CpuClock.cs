using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Linq;
using Microsoft.Win32;

namespace PcPulse.Sensors
{
    /// <summary>
    /// CPU frequency the way Task Manager computes it (base clock x "% Processor Performance"),
    /// per logical processor. Needs neither administrator rights nor a driver.
    /// </summary>
    internal sealed class CpuClock
    {
        private const string Category = "Processor Information";
        private const string Counter = "% Processor Performance";
        private Dictionary<string, PerformanceCounter> _counters;
        private bool _failed;

        public readonly double? BaseMhz = ReadBaseMhz();

        private static double? ReadBaseMhz()
        {
            try
            {
                using (var k = Registry.LocalMachine.OpenSubKey(@"HARDWARE\DESCRIPTION\System\CentralProcessor\0"))
                {
                    var v = k == null ? null : k.GetValue("~MHz");
                    if (v == null) return null;
                    double mhz = Convert.ToDouble(v);
                    return mhz > 0 ? (double?)mhz : null;
                }
            }
            catch { return null; }
        }

        // instances are named "group,number"; "_Total" entries are skipped
        private void Open()
        {
            _counters = new Dictionary<string, PerformanceCounter>();
            var names = new PerformanceCounterCategory(Category).GetInstanceNames()
                .Where(n => n.IndexOf("_Total", StringComparison.OrdinalIgnoreCase) < 0)
                .OrderBy(n => Part(n, 0)).ThenBy(n => Part(n, 1));
            foreach (var n in names)
            {
                var c = new PerformanceCounter(Category, Counter, n, true);
                c.NextValue(); // the first sample is always 0
                _counters[n] = c;
            }
        }

        private static int Part(string name, int i)
        {
            var p = name.Split(',');
            int v;
            return i < p.Length && int.TryParse(p[i], out v) ? v : 0;
        }

        /// <summary>MHz per logical processor, or an empty list when the counters are unavailable.</summary>
        public List<double> Read()
        {
            var res = new List<double>();
            if (_failed || BaseMhz == null) return res;
            try
            {
                if (_counters == null) { Open(); return res; }
                foreach (var c in _counters.Values)
                {
                    double mhz = BaseMhz.Value * c.NextValue() / 100.0;
                    if (mhz < 100 || mhz > 10000) return new List<double>();
                    res.Add(mhz);
                }
            }
            catch { _failed = true; res.Clear(); }
            return res;
        }
    }
}
