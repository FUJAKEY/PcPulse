import Foundation

/// Sample data used by `-demo` launches (UI previews and store screenshots). Never used in normal operation.
enum Demo {
    @MainActor
    static func session() -> PcSession {
        let pc = SavedPc(id: "demo", name: "DESKTOP-PULSE", hosts: ["192.168.1.20"], port: 47821, fp: "demo", token: "demo", lastConnected: 0, lastHost: "192.168.1.20")
        let s = PcSession(pc: pc)
        s.hw = hardware()
        s.agentAdmin = true
        s.seed(metrics: metrics(), procs: procs(), hw: hardware(), history: history())
        return s
    }

    static func wave(_ n: Int, _ base: Double, _ amp: Double, _ seed: Double) -> [Double] {
        (0..<n).map { i in
            let x = Double(i)
            return min(max(base + amp * sin(x / 7 + seed) + amp * 0.5 * sin(x / 2.3 + seed * 2), 0), 100)
        }
    }

    static func history() -> History {
        var h = History()
        h.cpu = wave(120, 38, 22, 0.3); h.gpu = wave(120, 55, 30, 1.2); h.ram = wave(120, 62, 4, 2.1)
        h.cpuTemp = wave(120, 58, 8, 0.7); h.gpuTemp = wave(120, 64, 6, 1.9)
        h.down = wave(120, 900, 700, 0.4).map { $0 * 9 }; h.up = wave(120, 120, 90, 1.1).map { $0 * 4 }
        return h
    }

    static func metrics() -> Metrics {
        var m = Metrics()
        let nowMs: Double = Date().timeIntervalSince1970 * 1000
        m.ts = Int64(nowMs)
        let up: Int64 = 278_520
        m.uptime = up
        var cpu = Cpu()
        cpu.name = "AMD Ryzen 7 7800X3D 8-Core Processor"; cpu.load = 41; cpu.mhz = 4680; cpu.baseMhz = 4200
        cpu.tempC = 62; cpu.powerW = 54; cpu.voltage = 1.18; cpu.logical = 16; cpu.physical = 8; cpu.processes = 214; cpu.threads = 3120
        cpu.cores = (0..<16).map { i -> Core in var c = Core(); c.load = Double((i * 17 + 9) % 83); c.mhz = 4300 + Double((i * 53) % 420); c.tempC = nil; return c }
        m.cpu = cpu
        var g = Gpu()
        g.name = "NVIDIA GeForce RTX 4070 Ti"; g.vendor = "NVIDIA"; g.load = 67; g.coreMhz = 2610; g.memMhz = 10500; g.tempC = 66; g.hotspotC = 76
        g.vramUsedMB = 6240; g.vramTotalMB = 12288; g.powerW = 168; g.fanRpm = 1480; g.fanPct = 44; g.voltage = 1.02
        m.gpus = [g]
        var r = Ram(); r.totalMB = 32768; r.usedMB = 20480; r.availMB = 12288; r.pct = 62.5; r.swapUsedMB = 1800; r.swapTotalMB = 6144; r.cachedMB = 7400
        m.ram = r
        var d1 = Disk(); d1.name = "C:"; d1.fs = "NTFS"; d1.totalGB = 931; d1.usedGB = 612; d1.pct = 65.7; d1.readMBs = 12.4; d1.writeMBs = 3.1; d1.tempC = 41
        var d2 = Disk(); d2.name = "D:"; d2.fs = "NTFS"; d2.totalGB = 1863; d2.usedGB = 1240; d2.pct = 66.5; d2.readMBs = 0; d2.writeMBs = 0; d2.tempC = 36
        m.disks = [d1, d2]
        var n = NetStat(); n.downKBs = 5420; n.upKBs = 380; n.totalDownMB = 18400; n.totalUpMB = 2100; n.iface = "Ethernet"; n.ip = "192.168.1.20"
        m.net = n
        var b = Board(); b.name = "ASUS ROG STRIX B650-E"
        var f1 = NamedFan(); f1.n = "CPU Fan"; f1.rpm = 1120
        var f2 = NamedFan(); f2.n = "Chassis Fan 1"; f2.rpm = 860
        var t1 = NamedTemp(); t1.n = "Motherboard"; t1.c = 38
        var t2 = NamedTemp(); t2.n = "VRM"; t2.c = 47
        b.fans = [f1, f2]; b.temps = [t1, t2]
        m.board = b
        var st = StorageSensor(); st.name = "Samsung 990 PRO 1TB"; st.tempC = 41; st.lifeLeftPct = 97
        m.storage = [st]
        m.sensors.helper = true; m.sensors.admin = true; m.sensors.lhm = true; m.sensors.hasCpuTemp = true; m.sensors.hasGpu = true
        m.sensors.driver = true
        if CommandLine.arguments.contains("-nodriver") { laptopWithoutDriver(&m) }
        return m
    }

    /// A thin laptop before the sensor driver is installed: integrated graphics, no CPU temperature or power.
    static func laptopWithoutDriver(_ m: inout Metrics) {
        m.cpu.name = "Intel Core i3-10110U"; m.cpu.load = 14; m.cpu.mhz = 2680; m.cpu.tempC = nil; m.cpu.powerW = nil
        m.cpu.logical = 4; m.cpu.physical = 2
        m.cpu.cores = (0..<4).map { i -> Core in var c = Core(); c.load = Double(8 + i * 5); c.mhz = 2400 + Double(i * 130); return c }
        var g = Gpu(); g.name = "Intel(R) UHD Graphics"; g.vendor = "Intel"; g.integrated = true; g.load = 3; g.sharedUsedMB = 640
        m.gpus = [g]
        m.board = nil; m.storage = []
        m.sensors.driver = false; m.sensors.hasCpuTemp = false
    }

    static func procs() -> [Proc] {
        let rows: [(String, Double, Double?, Double)] = [
            ("chrome.exe", 12.4, 3.1, 1480), ("Cyberpunk2077.exe", 31.0, 64.2, 6820), ("discord.exe", 2.2, 0.4, 540), ("Code.exe", 4.8, nil, 910),
            ("obs64.exe", 7.9, 11.0, 720), ("spotify.exe", 0.9, nil, 310), ("steam.exe", 0.6, 0.1, 260), ("explorer.exe", 0.4, 0.2, 190),
            ("svchost.exe", 0.2, nil, 64), ("dwm.exe", 1.1, 2.4, 210), ("System", 0.3, nil, 12),
        ]
        return rows.enumerated().map { (i, r) -> Proc in
            var p = Proc()
            p.pid = 1200 + i * 37; p.ppid = 4; p.name = r.0; p.cpu = r.1; p.gpu = r.2; p.mem = r.3; p.thr = 8 + i * 3; p.prio = "normal"
            p.started = Int64((Date().timeIntervalSince1970 - Double(i) * 3600) * 1000)
            return p
        }
    }

    static func hardware() -> Hardware {
        var h = Hardware()
        h.cpu.name = "AMD Ryzen 7 7800X3D"; h.cpu.manufacturer = "AuthenticAMD"; h.cpu.cores = 8; h.cpu.threads = 16; h.cpu.maxMhz = 4200
        h.cpu.l2KB = 8192; h.cpu.l3KB = 98304; h.cpu.socket = "AM5"; h.cpu.virtualization = true
        var g = HwGpu(); g.name = "NVIDIA GeForce RTX 4070 Ti"; g.driver = "560.94"; g.driverDate = "2024-09-12"; g.vramMB = 12288
        h.gpus = [g]
        h.ram.totalGB = 32; h.ram.slots = 4; h.ram.used = 2
        var m1 = HwRamModule(); m1.slot = "DIMM_A2"; m1.manufacturer = "G.Skill"; m1.part = "F5-6000J3038F16G"; m1.capGB = 16; m1.mhz = 6000; m1.type = "DDR5"
        var m2 = m1; m2.slot = "DIMM_B2"
        h.ram.modules = [m1, m2]
        var d = HwDisk(); d.model = "Samsung SSD 990 PRO 1TB"; d.media = "SSD"; d.bus = "NVMe"; d.sizeGB = 931; d.health = "Healthy"; d.firmware = "4B2QJXD7"
        h.disks = [d]
        var res = HwRes(); res.w = 2560; res.h = 1440; res.hz = 165; res.primary = true
        var mon = HwMonitor(); mon.name = "LG ULTRAGEAR 27GP850"; mon.manufacturer = "LG"; mon.year = 2022; mon.week = 31; mon.diagonalIn = 27
        mon.native = res; mon.current = res; mon.bitDepth = 10; mon.hdr = true; mon.minHz = 48; mon.maxHz = 180; mon.aspect = "16:9"
        h.monitors = [mon]
        h.os.caption = "Microsoft Windows 11 Pro"; h.os.version = "10.0.26100"; h.os.build = "26100"; h.os.arch = "64-bit"; h.os.host = "DESKTOP-PULSE"
        h.board.manufacturer = "ASUSTeK COMPUTER INC."; h.board.product = "ROG STRIX B650-E GAMING WIFI"; h.board.biosVendor = "American Megatrends"; h.board.biosVersion = "2611"
        return h
    }
}
