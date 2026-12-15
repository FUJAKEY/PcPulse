using System;
using System.Collections.Generic;
using System.Linq;
using System.Management;
using System.Runtime.InteropServices;
using Microsoft.Win32;

namespace PcPulse.Sensors
{
    /// <summary>One-shot static hardware inventory (--info).</summary>
    internal static class Info
    {
        public static string Collect()
        {
            var j = new Json().Obj();
            Safe(() => Os(j));
            Safe(() => Board(j));
            Safe(() => Cpu(j));
            Safe(() => Gpus(j));
            Safe(() => Ram(j));
            Safe(() => Disks(j));
            Safe(() => Monitors(j));
            Safe(() => Nics(j));
            j.End();
            return j.ToString();
        }

        private static void Safe(Action a)
        {
            try { a(); } catch (Exception ex) { Console.Error.WriteLine("info: " + ex.Message); }
        }

        private static void Os(Json j)
        {
            j.Name("os").Obj();
            foreach (var o in Wmi.Query("SELECT Caption, Version, BuildNumber, OSArchitecture, InstallDate, LastBootUpTime, RegisteredUser, CSName FROM Win32_OperatingSystem"))
            {
                j.P("caption", Wmi.S(o, "Caption"));
                j.P("version", Wmi.S(o, "Version"));
                j.P("build", Wmi.S(o, "BuildNumber"));
                j.P("arch", Wmi.S(o, "OSArchitecture"));
                j.P("host", Wmi.S(o, "CSName"));
                try { j.P("installDate", ManagementDateTimeConverter.ToDateTime(Wmi.S(o, "InstallDate")).ToString("yyyy-MM-dd")); } catch { }
                try { j.P("bootTime", new DateTimeOffset(ManagementDateTimeConverter.ToDateTime(Wmi.S(o, "LastBootUpTime"))).ToUnixTimeSeconds()); } catch { }
                break;
            }
            j.End();
        }

        private static void Board(Json j)
        {
            j.Name("board").Obj();
            foreach (var o in Wmi.Query("SELECT Manufacturer, Product, Version FROM Win32_BaseBoard"))
            {
                j.P("manufacturer", Wmi.S(o, "Manufacturer"));
                j.P("product", Wmi.S(o, "Product"));
                break;
            }
            foreach (var o in Wmi.Query("SELECT Manufacturer, SMBIOSBIOSVersion, ReleaseDate FROM Win32_BIOS"))
            {
                j.P("biosVendor", Wmi.S(o, "Manufacturer"));
                j.P("biosVersion", Wmi.S(o, "SMBIOSBIOSVersion"));
                try { j.P("biosDate", ManagementDateTimeConverter.ToDateTime(Wmi.S(o, "ReleaseDate")).ToString("yyyy-MM-dd")); } catch { }
                break;
            }
            foreach (var o in Wmi.Query("SELECT Manufacturer, Model, PCSystemType FROM Win32_ComputerSystem"))
            {
                j.P("systemManufacturer", Wmi.S(o, "Manufacturer"));
                j.P("systemModel", Wmi.S(o, "Model"));
                j.P("isLaptop", Wmi.L(o, "PCSystemType") == 2);
                break;
            }
            j.End();
        }

        private static void Cpu(Json j)
        {
            j.Name("cpu").Obj();
            foreach (var o in Wmi.Query("SELECT Name, Manufacturer, NumberOfCores, NumberOfLogicalProcessors, MaxClockSpeed, L2CacheSize, L3CacheSize, SocketDesignation, VirtualizationFirmwareEnabled, Architecture FROM Win32_Processor"))
            {
                j.P("name", Wmi.S(o, "Name"));
                j.P("manufacturer", Wmi.S(o, "Manufacturer"));
                j.P("cores", Wmi.L(o, "NumberOfCores"));
                j.P("threads", Wmi.L(o, "NumberOfLogicalProcessors"));
                j.P("maxMhz", Wmi.L(o, "MaxClockSpeed"));
                j.P("l2KB", Wmi.L(o, "L2CacheSize"));
                j.P("l3KB", Wmi.L(o, "L3CacheSize"));
                j.P("socket", Wmi.S(o, "SocketDesignation"));
                try { j.P("virtualization", Convert.ToBoolean(o["VirtualizationFirmwareEnabled"])); } catch { }
                break;
            }
            j.End();
        }

        private static long VramFromRegistry(string name)
        {
            try
            {
                using (var cls = Registry.LocalMachine.OpenSubKey(@"SYSTEM\CurrentControlSet\Control\Class\{4d36e968-e325-11ce-bfc1-08002be10318}"))
                {
                    if (cls == null) return 0;
                    foreach (var sub in cls.GetSubKeyNames())
                    {
                        using (var k = cls.OpenSubKey(sub))
                        {
                            if (k == null) continue;
                            var desc = k.GetValue("DriverDesc") as string;
                            if (desc == null || !string.Equals(desc, name, StringComparison.OrdinalIgnoreCase)) continue;
                            var v = k.GetValue("HardwareInformation.qwMemorySize");
                            if (v is long) return (long)v;
                            if (v is byte[] && ((byte[])v).Length >= 8) return BitConverter.ToInt64((byte[])v, 0);
                            if (v is int) return (int)v;
                        }
                    }
                }
            }
            catch { }
            return 0;
        }

        private static void Gpus(Json j)
        {
            j.Name("gpus").Arr();
            foreach (var o in Wmi.Query("SELECT Name, DriverVersion, DriverDate, AdapterRAM, VideoProcessor, CurrentHorizontalResolution, CurrentVerticalResolution, CurrentRefreshRate FROM Win32_VideoController"))
            {
                var name = Wmi.S(o, "Name");
                if (name == null || name.IndexOf("Microsoft Basic", StringComparison.OrdinalIgnoreCase) >= 0 || name.IndexOf("Remote", StringComparison.OrdinalIgnoreCase) >= 0 || name.IndexOf("Virtual", StringComparison.OrdinalIgnoreCase) >= 0 && name.IndexOf("Display", StringComparison.OrdinalIgnoreCase) >= 0) continue;
                j.Obj().P("name", name);
                j.P("driver", Wmi.S(o, "DriverVersion"));
                try { j.P("driverDate", ManagementDateTimeConverter.ToDateTime(Wmi.S(o, "DriverDate")).ToString("yyyy-MM-dd")); } catch { }
                long vram = VramFromRegistry(name);
                if (vram <= 0) vram = Wmi.L(o, "AdapterRAM");
                j.P("vramMB", vram / 1048576);
                j.P("processor", Wmi.S(o, "VideoProcessor"));
                j.End();
            }
            j.EndArr();
        }

        private static string MemType(long smbios, long type)
        {
            switch (smbios)
            {
                case 20: return "DDR";
                case 21: return "DDR2";
                case 24: return "DDR3";
                case 26: return "DDR4";
                case 27: return "LPDDR";
                case 28: return "LPDDR2";
                case 29: return "LPDDR3";
                case 30: return "LPDDR4";
                case 34: return "DDR5";
                case 35: return "LPDDR5";
            }
            return null;
        }

        private static void Ram(Json j)
        {
            j.Name("ram").Obj();
            long total = 0; int count = 0;
            var mods = new List<Dictionary<string, object>>();
            foreach (var o in Wmi.Query("SELECT BankLabel, DeviceLocator, Manufacturer, PartNumber, Capacity, Speed, ConfiguredClockSpeed, SMBIOSMemoryType, MemoryType, FormFactor FROM Win32_PhysicalMemory"))
            {
                var cap = Wmi.L(o, "Capacity");
                total += cap; count++;
                mods.Add(new Dictionary<string, object>
                {
                    {"slot", Wmi.S(o, "DeviceLocator") ?? Wmi.S(o, "BankLabel")},
                    {"manufacturer", Wmi.S(o, "Manufacturer")},
                    {"part", Wmi.S(o, "PartNumber")},
                    {"capGB", cap / 1073741824.0},
                    {"mhz", Wmi.L(o, "ConfiguredClockSpeed") > 0 ? Wmi.L(o, "ConfiguredClockSpeed") : Wmi.L(o, "Speed")},
                    {"type", MemType(Wmi.L(o, "SMBIOSMemoryType"), Wmi.L(o, "MemoryType"))},
                    {"form", Wmi.L(o, "FormFactor") == 12 ? "SODIMM" : Wmi.L(o, "FormFactor") == 8 ? "DIMM" : null}
                });
            }
            long slots = 0;
            foreach (var o in Wmi.Query("SELECT MemoryDevices FROM Win32_PhysicalMemoryArray")) slots += Wmi.L(o, "MemoryDevices");
            j.P("totalGB", total / 1073741824.0, 1);
            j.P("slots", slots);
            j.P("used", (long)count);
            j.Name("modules").Arr();
            foreach (var m in mods)
            {
                j.Obj();
                j.P("slot", m["slot"] as string);
                j.P("manufacturer", m["manufacturer"] as string);
                j.P("part", m["part"] as string);
                j.P("capGB", (double)m["capGB"], 1);
                j.P("mhz", (long)m["mhz"]);
                j.P("type", m["type"] as string);
                j.P("form", m["form"] as string);
                j.End();
            }
            j.EndArr();
            j.End();
        }

        private static string DiskMedia(long m) { return m == 3 ? "HDD" : m == 4 ? "SSD" : m == 5 ? "SCM" : null; }

        private static string DiskBus(long b)
        {
            switch (b)
            {
                case 17: return "NVMe";
                case 11: return "SATA";
                case 7: return "USB";
                case 8: return "RAID";
                case 3: return "ATA";
                case 10: return "SAS";
                case 16: return "SD";
                case 15: return "MMC";
            }
            return null;
        }

        private static void Disks(Json j)
        {
            j.Name("disks").Arr();
            var any = false;
            foreach (var o in Wmi.Query(@"root\Microsoft\Windows\Storage", "SELECT FriendlyName, MediaType, BusType, HealthStatus, Size, SpindleSpeed, SerialNumber, FirmwareVersion FROM MSFT_PhysicalDisk"))
            {
                any = true;
                j.Obj().P("model", Wmi.S(o, "FriendlyName"));
                var media = DiskMedia(Wmi.L(o, "MediaType"));
                var bus = DiskBus(Wmi.L(o, "BusType"));
                if (media == null && bus == "NVMe") media = "SSD";
                j.P("media", media);
                j.P("bus", bus);
                j.P("sizeGB", Wmi.L(o, "Size") / 1000000000.0, 0);
                var hs = Wmi.L(o, "HealthStatus", -1);
                j.P("health", hs == 0 ? "healthy" : hs == 1 ? "warning" : hs == 2 ? "unhealthy" : null);
                j.P("firmware", Wmi.S(o, "FirmwareVersion"));
                var rpm = Wmi.L(o, "SpindleSpeed");
                if (rpm > 0 && rpm < 100000) j.P("rpm", rpm);
                j.End();
            }
            if (!any)
            {
                foreach (var o in Wmi.Query("SELECT Model, Size, InterfaceType, MediaType FROM Win32_DiskDrive"))
                {
                    j.Obj().P("model", Wmi.S(o, "Model")).P("bus", Wmi.S(o, "InterfaceType")).P("sizeGB", Wmi.L(o, "Size") / 1000000000.0, 0).End();
                }
            }
            j.EndArr();
        }

        // ------------------------------------------------------------ monitors
        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Ansi)]
        private struct DEVMODE
        {
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string dmDeviceName;
            public short dmSpecVersion, dmDriverVersion, dmSize, dmDriverExtra;
            public int dmFields;
            public int dmPositionX, dmPositionY;
            public int dmDisplayOrientation, dmDisplayFixedOutput;
            public short dmColor, dmDuplex, dmYResolution, dmTTOption, dmCollate;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string dmFormName;
            public short dmLogPixels;
            public int dmBitsPerPel, dmPelsWidth, dmPelsHeight, dmDisplayFlags, dmDisplayFrequency;
            public int dmICMMethod, dmICMIntent, dmMediaType, dmDitherType, dmReserved1, dmReserved2, dmPanningWidth, dmPanningHeight;
        }

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Ansi)]
        private struct DISPLAY_DEVICE
        {
            public int cb;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string DeviceName;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string DeviceString;
            public int StateFlags;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string DeviceID;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string DeviceKey;
        }

        [DllImport("user32.dll", CharSet = CharSet.Ansi)] private static extern bool EnumDisplayDevices(string device, int devNum, ref DISPLAY_DEVICE dd, int flags);
        [DllImport("user32.dll", CharSet = CharSet.Ansi)] private static extern bool EnumDisplaySettings(string device, int mode, ref DEVMODE dm);

        private sealed class Gdi { public string Model; public int W, H, Hz, X, Y, Bits; public bool Primary; }

        private static List<Gdi> GdiMonitors()
        {
            var list = new List<Gdi>();
            for (int i = 0; i < 16; i++)
            {
                var adapter = new DISPLAY_DEVICE(); adapter.cb = Marshal.SizeOf(typeof(DISPLAY_DEVICE));
                if (!EnumDisplayDevices(null, i, ref adapter, 0)) break;
                if ((adapter.StateFlags & 0x1) == 0) continue; // attached to desktop
                var dm = new DEVMODE(); dm.dmSize = (short)Marshal.SizeOf(typeof(DEVMODE));
                if (!EnumDisplaySettings(adapter.DeviceName, -1, ref dm)) continue;
                var mon = new DISPLAY_DEVICE(); mon.cb = Marshal.SizeOf(typeof(DISPLAY_DEVICE));
                string model = null;
                if (EnumDisplayDevices(adapter.DeviceName, 0, ref mon, 0))
                {
                    var parts = (mon.DeviceID ?? "").Split('\\');
                    if (parts.Length > 1) model = parts[1];
                }
                list.Add(new Gdi { Model = model, W = dm.dmPelsWidth, H = dm.dmPelsHeight, Hz = dm.dmDisplayFrequency, X = dm.dmPositionX, Y = dm.dmPositionY, Bits = dm.dmBitsPerPel, Primary = (adapter.StateFlags & 0x4) != 0 });
            }
            return list;
        }

        private static byte[] ReadEdid(string wmiInstance)
        {
            try
            {
                // "DISPLAY\DELA0B1\5&2d9b&0&UID1234_0" -> registry Enum\DISPLAY\DELA0B1\5&2d9b&0&UID1234
                var inst = wmiInstance;
                int us = inst.LastIndexOf('_');
                if (us > 0) inst = inst.Substring(0, us);
                using (var k = Registry.LocalMachine.OpenSubKey(@"SYSTEM\CurrentControlSet\Enum\" + inst + @"\Device Parameters"))
                {
                    if (k == null) return null;
                    return k.GetValue("EDID") as byte[];
                }
            }
            catch { return null; }
        }

        private static void Monitors(Json j)
        {
            var gdi = GdiMonitors();
            var used = new HashSet<int>();
            j.Name("monitors").Arr();
            foreach (var o in Wmi.Query(@"root\wmi", "SELECT InstanceName, ManufacturerName, UserFriendlyName, SerialNumberID, ProductCodeID, YearOfManufacture, WeekOfManufacture FROM WmiMonitorID"))
            {
                var inst = Wmi.S(o, "InstanceName") ?? "";
                var parts = inst.Split('\\');
                var model = parts.Length > 1 ? parts[1] : null;
                j.Obj();
                j.P("instance", inst);
                j.P("manufacturerCode", Wmi.UShortArrayToString(o["ManufacturerName"]));
                j.P("name", Wmi.UShortArrayToString(o["UserFriendlyName"]));
                j.P("serial", Wmi.UShortArrayToString(o["SerialNumberID"]));
                j.P("product", Wmi.UShortArrayToString(o["ProductCodeID"]));
                j.P("year", Wmi.L(o, "YearOfManufacture"));
                j.P("week", Wmi.L(o, "WeekOfManufacture"));
                var edid = ReadEdid(inst);
                if (edid != null) j.P("edid", BitConverter.ToString(edid).Replace("-", ""));
                int gi = -1;
                for (int i = 0; i < gdi.Count; i++)
                    if (!used.Contains(i) && string.Equals(gdi[i].Model, model, StringComparison.OrdinalIgnoreCase)) { gi = i; break; }
                if (gi >= 0)
                {
                    used.Add(gi);
                    var g = gdi[gi];
                    j.Name("current").Obj().P("w", (long)g.W).P("h", (long)g.H).P("hz", (long)g.Hz).P("x", (long)g.X).P("y", (long)g.Y).P("bits", (long)g.Bits).P("primary", g.Primary).End();
                }
                j.End();
            }
            j.EndArr();
        }

        private static void Nics(Json j)
        {
            j.Name("nics").Arr();
            foreach (var o in Wmi.Query("SELECT Name, MACAddress, Speed, NetConnectionID, PhysicalAdapter FROM Win32_NetworkAdapter WHERE NetConnectionStatus = 2"))
            {
                j.Obj().P("name", Wmi.S(o, "Name")).P("conn", Wmi.S(o, "NetConnectionID")).P("mac", Wmi.S(o, "MACAddress"));
                var sp = Wmi.D(o, "Speed");
                if (sp.HasValue) j.P("mbps", sp.Value / 1000000.0, 0);
                j.End();
            }
            j.EndArr();
        }
    }
}
