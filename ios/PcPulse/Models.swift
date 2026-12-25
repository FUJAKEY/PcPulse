import Foundation

// MARK: - Lenient JSON decoding (missing / mistyped keys fall back to the defaults declared on each property)

struct AnyKey: CodingKey {
    var stringValue: String
    var intValue: Int? { nil }
    init(_ s: String) { stringValue = s }
    init?(stringValue: String) { self.stringValue = stringValue }
    init?(intValue: Int) { return nil }
}

struct Reader {
    let c: KeyedDecodingContainer<AnyKey>
    init(_ d: Decoder) throws { c = try d.container(keyedBy: AnyKey.self) }
    func set<T: Decodable>(_ p: inout T, _ k: String) {
        if let v = try? c.decode(T.self, forKey: AnyKey(k)) { p = v }
    }
}

struct Core: Decodable {
    var load = 0.0, mhz: Double? = nil, tempC: Double? = nil
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&load, "load"); r.set(&mhz, "mhz"); r.set(&tempC, "tempC") }
}

struct Cpu: Decodable {
    var name: String? = nil, load = 0.0, mhz: Double? = nil, baseMhz: Double? = nil
    var tempC: Double? = nil, powerW: Double? = nil, voltage: Double? = nil
    var cores: [Core] = [], logical = 0, physical = 0, processes = 0, threads = 0
    var tempApprox = false
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&name, "name"); r.set(&load, "load"); r.set(&mhz, "mhz"); r.set(&baseMhz, "baseMhz")
        r.set(&tempC, "tempC"); r.set(&tempApprox, "tempApprox"); r.set(&powerW, "powerW"); r.set(&voltage, "voltage")
        r.set(&cores, "cores"); r.set(&logical, "logical"); r.set(&physical, "physical"); r.set(&processes, "processes"); r.set(&threads, "threads")
    }
}

struct Gpu: Decodable, Identifiable {
    var name = "GPU", vendor: String? = nil, integrated = false
    var load: Double? = nil, coreMhz: Double? = nil, memMhz: Double? = nil
    var tempC: Double? = nil, hotspotC: Double? = nil, memTempC: Double? = nil
    var vramUsedMB: Double? = nil, vramTotalMB: Double? = nil, sharedUsedMB: Double? = nil
    var powerW: Double? = nil, fanRpm: Double? = nil, fanPct: Double? = nil, voltage: Double? = nil
    var id: String { name }
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&name, "name"); r.set(&vendor, "vendor"); r.set(&integrated, "integrated")
        r.set(&load, "load"); r.set(&coreMhz, "coreMhz"); r.set(&memMhz, "memMhz")
        r.set(&tempC, "tempC"); r.set(&hotspotC, "hotspotC"); r.set(&memTempC, "memTempC")
        r.set(&vramUsedMB, "vramUsedMB"); r.set(&vramTotalMB, "vramTotalMB"); r.set(&sharedUsedMB, "sharedUsedMB")
        r.set(&powerW, "powerW"); r.set(&fanRpm, "fanRpm"); r.set(&fanPct, "fanPct"); r.set(&voltage, "voltage")
    }
}

struct Ram: Decodable {
    var totalMB = 0.0, usedMB = 0.0, availMB = 0.0, pct = 0.0, swapUsedMB = 0.0, swapTotalMB = 0.0, cachedMB: Double? = nil
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&totalMB, "totalMB"); r.set(&usedMB, "usedMB"); r.set(&availMB, "availMB"); r.set(&pct, "pct")
        r.set(&swapUsedMB, "swapUsedMB"); r.set(&swapTotalMB, "swapTotalMB"); r.set(&cachedMB, "cachedMB")
    }
}

struct Disk: Decodable, Identifiable {
    var name = "", fs: String? = nil, totalGB = 0.0, usedGB = 0.0, pct = 0.0, readMBs = 0.0, writeMBs = 0.0, tempC: Double? = nil
    var id: String { name }
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&name, "name"); r.set(&fs, "fs"); r.set(&totalGB, "totalGB"); r.set(&usedGB, "usedGB"); r.set(&pct, "pct")
        r.set(&readMBs, "readMBs"); r.set(&writeMBs, "writeMBs"); r.set(&tempC, "tempC")
    }
}

struct NetStat: Decodable {
    var downKBs = 0.0, upKBs = 0.0, totalDownMB = 0.0, totalUpMB = 0.0, iface: String? = nil, ip: String? = nil
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&downKBs, "downKBs"); r.set(&upKBs, "upKBs"); r.set(&totalDownMB, "totalDownMB"); r.set(&totalUpMB, "totalUpMB")
        r.set(&iface, "iface"); r.set(&ip, "ip")
    }
}

struct Battery: Decodable {
    var pct: Double? = nil, charging: Bool? = nil, rateW: Double? = nil, remainingMin: Double? = nil, degradedPct: Double? = nil
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&pct, "pct"); r.set(&charging, "charging"); r.set(&rateW, "rateW"); r.set(&remainingMin, "remainingMin"); r.set(&degradedPct, "degradedPct")
    }
}

struct NamedFan: Decodable, Identifiable {
    var n = "", rpm = 0.0
    var id: String { n }
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&n, "n"); r.set(&rpm, "rpm") }
}

struct NamedTemp: Decodable, Identifiable {
    var n = "", c = 0.0
    var id: String { n }
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&n, "n"); r.set(&c, "c") }
}

struct Board: Decodable {
    var name: String? = nil, fans: [NamedFan] = [], temps: [NamedTemp] = []
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&name, "name"); r.set(&fans, "fans"); r.set(&temps, "temps") }
}

struct StorageSensor: Decodable, Identifiable {
    var name = "", tempC: Double? = nil, lifeLeftPct: Double? = nil
    var id: String { name }
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&name, "name"); r.set(&tempC, "tempC"); r.set(&lifeLeftPct, "lifeLeftPct") }
}

struct SensorStatus: Decodable {
    var helper = false, admin = false, lhm = false, hasCpuTemp = false, hasGpu = false, driver = false
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&helper, "helper"); r.set(&admin, "admin"); r.set(&lhm, "lhm"); r.set(&hasCpuTemp, "hasCpuTemp"); r.set(&hasGpu, "hasGpu"); r.set(&driver, "driver")
    }
}

struct Metrics: Decodable {
    var ts: Int64 = 0, uptime: Int64 = 0, cpu = Cpu(), gpus: [Gpu] = [], ram = Ram(), disks: [Disk] = [], net = NetStat()
    var battery: Battery? = nil, board: Board? = nil, storage: [StorageSensor] = [], sensors = SensorStatus()
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&ts, "ts"); r.set(&uptime, "uptime"); r.set(&cpu, "cpu"); r.set(&gpus, "gpus"); r.set(&ram, "ram"); r.set(&disks, "disks")
        r.set(&net, "net"); r.set(&battery, "battery"); r.set(&board, "board"); r.set(&storage, "storage"); r.set(&sensors, "sensors")
    }
}

struct Proc: Decodable, Identifiable {
    var pid = 0, ppid = 0, name = "", cpu = 0.0, gpu: Double? = nil, mem = 0.0, vram: Double? = nil, thr = 0, prio: String? = nil, started: Int64 = 0
    var id: Int { pid }
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&pid, "pid"); r.set(&ppid, "ppid"); r.set(&name, "name"); r.set(&cpu, "cpu"); r.set(&gpu, "gpu"); r.set(&mem, "mem")
        r.set(&vram, "vram"); r.set(&thr, "thr"); r.set(&prio, "prio"); r.set(&started, "started")
    }
}

struct ProcSnapshot: Decodable {
    var ts: Int64 = 0, procs: [Proc] = [], threads = 0
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&ts, "ts"); r.set(&procs, "procs"); r.set(&threads, "threads") }
}

struct ProcDetail: Decodable {
    var pid = 0, ppid = 0, name = "", cpu = 0.0, gpu: Double? = nil, mem = 0.0, vram: Double? = nil, thr = 0
    var prio: String? = nil, started: Int64 = 0, path: String? = nil, user: String? = nil, children = 0
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&pid, "pid"); r.set(&ppid, "ppid"); r.set(&name, "name"); r.set(&cpu, "cpu"); r.set(&gpu, "gpu"); r.set(&mem, "mem")
        r.set(&vram, "vram"); r.set(&thr, "thr"); r.set(&prio, "prio"); r.set(&started, "started"); r.set(&path, "path")
        r.set(&user, "user"); r.set(&children, "children")
    }
}

struct History: Decodable {
    var stepMs = 1000, cpu: [Double] = [], gpu: [Double] = [], ram: [Double] = [], cpuTemp: [Double] = [], gpuTemp: [Double] = [], down: [Double] = [], up: [Double] = []
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&stepMs, "stepMs"); r.set(&cpu, "cpu"); r.set(&gpu, "gpu"); r.set(&ram, "ram"); r.set(&cpuTemp, "cpuTemp")
        r.set(&gpuTemp, "gpuTemp"); r.set(&down, "down"); r.set(&up, "up")
    }
}

struct Perms: Decodable {
    var control = true, power = true, screenshot = true, media = true, clipboard = true, run = false
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&control, "control"); r.set(&power, "power"); r.set(&screenshot, "screenshot"); r.set(&media, "media"); r.set(&clipboard, "clipboard"); r.set(&run, "run")
    }
}

struct PcHello: Decodable {
    var app = "", api = 0, id = "", name = "", version = "", fp = "", port = 0, os = ""
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&app, "app"); r.set(&api, "api"); r.set(&id, "id"); r.set(&name, "name"); r.set(&version, "version"); r.set(&fp, "fp"); r.set(&port, "port"); r.set(&os, "os")
    }
}

// MARK: - Hardware inventory

struct HwCpu: Decodable {
    var name: String? = nil, manufacturer: String? = nil, cores: Int? = nil, threads: Int? = nil, maxMhz: Double? = nil
    var l2KB: Double? = nil, l3KB: Double? = nil, socket: String? = nil, virtualization: Bool? = nil
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&name, "name"); r.set(&manufacturer, "manufacturer"); r.set(&cores, "cores"); r.set(&threads, "threads"); r.set(&maxMhz, "maxMhz")
        r.set(&l2KB, "l2KB"); r.set(&l3KB, "l3KB"); r.set(&socket, "socket"); r.set(&virtualization, "virtualization")
    }
}

struct HwGpu: Decodable, Identifiable {
    var name = "", driver: String? = nil, driverDate: String? = nil, vramMB: Double? = nil, processor: String? = nil
    var id: String { name + (driver ?? "") }
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&name, "name"); r.set(&driver, "driver"); r.set(&driverDate, "driverDate"); r.set(&vramMB, "vramMB"); r.set(&processor, "processor")
    }
}

struct HwRamModule: Decodable, Identifiable {
    var slot: String? = nil, manufacturer: String? = nil, part: String? = nil, capGB: Double? = nil, mhz: Double? = nil, type: String? = nil, form: String? = nil
    var id: String { (slot ?? "") + (part ?? "") }
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&slot, "slot"); r.set(&manufacturer, "manufacturer"); r.set(&part, "part"); r.set(&capGB, "capGB"); r.set(&mhz, "mhz"); r.set(&type, "type"); r.set(&form, "form")
    }
}

struct HwRam: Decodable {
    var totalGB: Double? = nil, slots: Int? = nil, used: Int? = nil, modules: [HwRamModule] = []
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&totalGB, "totalGB"); r.set(&slots, "slots"); r.set(&used, "used"); r.set(&modules, "modules") }
}

struct HwDisk: Decodable, Identifiable {
    var model: String? = nil, media: String? = nil, bus: String? = nil, sizeGB: Double? = nil, health: String? = nil, firmware: String? = nil, rpm: Int? = nil
    var id: String { (model ?? "") + (firmware ?? "") }
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&model, "model"); r.set(&media, "media"); r.set(&bus, "bus"); r.set(&sizeGB, "sizeGB"); r.set(&health, "health"); r.set(&firmware, "firmware"); r.set(&rpm, "rpm")
    }
}

struct HwRes: Decodable {
    var w = 0, h = 0, hz = 0.0, primary = false
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&w, "w"); r.set(&h, "h"); r.set(&hz, "hz"); r.set(&primary, "primary") }
}

struct HwMonitor: Decodable, Identifiable {
    var name = "", manufacturer: String? = nil, serial: String? = nil, year: Int? = nil, week: Int? = nil
    var diagonalIn: Double? = nil, widthCm: Int? = nil, heightCm: Int? = nil, native: HwRes? = nil, current: HwRes? = nil
    var bitDepth: Int? = nil, hdr: Bool? = nil, minHz: Int? = nil, maxHz: Int? = nil, aspect: String? = nil
    var id: String { name + (serial ?? "") }
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&name, "name"); r.set(&manufacturer, "manufacturer"); r.set(&serial, "serial"); r.set(&year, "year"); r.set(&week, "week")
        r.set(&diagonalIn, "diagonalIn"); r.set(&widthCm, "widthCm"); r.set(&heightCm, "heightCm"); r.set(&native, "native"); r.set(&current, "current")
        r.set(&bitDepth, "bitDepth"); r.set(&hdr, "hdr"); r.set(&minHz, "minHz"); r.set(&maxHz, "maxHz"); r.set(&aspect, "aspect")
    }
}

struct HwOs: Decodable {
    var caption: String? = nil, version: String? = nil, build: String? = nil, arch: String? = nil, host: String? = nil, installDate: String? = nil
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&caption, "caption"); r.set(&version, "version"); r.set(&build, "build"); r.set(&arch, "arch"); r.set(&host, "host"); r.set(&installDate, "installDate")
    }
}

struct HwBoard: Decodable {
    var manufacturer: String? = nil, product: String? = nil, biosVendor: String? = nil, biosVersion: String? = nil, biosDate: String? = nil
    var systemManufacturer: String? = nil, systemModel: String? = nil, isLaptop: Bool? = nil
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&manufacturer, "manufacturer"); r.set(&product, "product"); r.set(&biosVendor, "biosVendor"); r.set(&biosVersion, "biosVersion")
        r.set(&biosDate, "biosDate"); r.set(&systemManufacturer, "systemManufacturer"); r.set(&systemModel, "systemModel"); r.set(&isLaptop, "isLaptop")
    }
}

struct Hardware: Decodable {
    var cpu = HwCpu(), gpus: [HwGpu] = [], ram = HwRam(), disks: [HwDisk] = [], monitors: [HwMonitor] = [], os = HwOs(), board = HwBoard()
    init() {}
    init(from d: Decoder) throws {
        let r = try Reader(d)
        r.set(&cpu, "cpu"); r.set(&gpus, "gpus"); r.set(&ram, "ram"); r.set(&disks, "disks"); r.set(&monitors, "monitors"); r.set(&os, "os"); r.set(&board, "board")
    }
}

struct InfoResponse: Decodable {
    var hw = Hardware(), perms = Perms(), pc = PcHello()
    init() {}
    init(from d: Decoder) throws { let r = try Reader(d); r.set(&hw, "hw"); r.set(&perms, "perms"); r.set(&pc, "pc") }
}

// MARK: - Persisted

struct SavedPc: Codable, Identifiable, Equatable {
    var id: String, name: String, hosts: [String], port: Int, fp: String, token: String
    var lastConnected: Double = 0
    var lastHost: String? = nil
}
