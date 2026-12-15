using System;
using System.Collections.Generic;
using System.Management;

namespace PcPulse.Sensors
{
    internal static class Wmi
    {
        public static List<ManagementObject> Query(string scope, string query)
        {
            var list = new List<ManagementObject>();
            try
            {
                var opts = new EnumerationOptions { ReturnImmediately = true, Rewindable = false, Timeout = TimeSpan.FromSeconds(8) };
                using (var s = new ManagementObjectSearcher(scope, query, opts))
                {
                    foreach (ManagementObject o in s.Get()) list.Add(o);
                }
            }
            catch (Exception) { }
            return list;
        }

        public static List<ManagementObject> Query(string query) { return Query(@"root\cimv2", query); }

        public static string S(ManagementBaseObject o, string p)
        {
            try { var v = o[p]; return v == null ? null : Convert.ToString(v); } catch { return null; }
        }

        public static double? D(ManagementBaseObject o, string p)
        {
            try { var v = o[p]; if (v == null) return null; return Convert.ToDouble(v); } catch { return null; }
        }

        public static long L(ManagementBaseObject o, string p, long def = 0)
        {
            try { var v = o[p]; if (v == null) return def; return Convert.ToInt64(v); } catch { return def; }
        }

        public static string UShortArrayToString(object v)
        {
            try
            {
                var a = v as ushort[];
                if (a == null) return null;
                var sb = new System.Text.StringBuilder();
                foreach (var c in a) { if (c == 0) break; sb.Append((char)c); }
                return sb.ToString();
            }
            catch { return null; }
        }
    }
}
