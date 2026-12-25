package app.pcpulse.mobile.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val AppJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }

@Serializable data class Core(val load: Double = 0.0, val mhz: Double? = null, val tempC: Double? = null)

@Serializable
data class Cpu(
    val name: String? = null, val load: Double = 0.0, val mhz: Double? = null, val baseMhz: Double? = null,
    val tempC: Double? = null, val powerW: Double? = null, val voltage: Double? = null, val tempApprox: Boolean = false,
    val cores: List<Core> = emptyList(), val logical: Int = 0, val physical: Int = 0, val processes: Int = 0, val threads: Int = 0,
)

@Serializable
data class Gpu(
    val name: String = "GPU", val vendor: String? = null, val integrated: Boolean = false,
    val load: Double? = null, val coreMhz: Double? = null, val memMhz: Double? = null,
    val tempC: Double? = null, val hotspotC: Double? = null, val memTempC: Double? = null,
    val vramUsedMB: Double? = null, val vramTotalMB: Double? = null, val sharedUsedMB: Double? = null,
    val powerW: Double? = null, val fanRpm: Double? = null, val fanPct: Double? = null, val voltage: Double? = null,
)

@Serializable
data class Ram(
    val totalMB: Double = 0.0, val usedMB: Double = 0.0, val availMB: Double = 0.0, val pct: Double = 0.0,
    val swapUsedMB: Double = 0.0, val swapTotalMB: Double = 0.0, val cachedMB: Double? = null,
)

@Serializable
data class Disk(
    val name: String = "", val fs: String? = null, val totalGB: Double = 0.0, val usedGB: Double = 0.0, val pct: Double = 0.0,
    val readMBs: Double = 0.0, val writeMBs: Double = 0.0, val tempC: Double? = null,
)

@Serializable
data class Net(val downKBs: Double = 0.0, val upKBs: Double = 0.0, val totalDownMB: Double = 0.0, val totalUpMB: Double = 0.0, val iface: String? = null, val ip: String? = null)

@Serializable data class Battery(val pct: Double? = null, val charging: Boolean? = null, val rateW: Double? = null, val remainingMin: Double? = null, val degradedPct: Double? = null)
@Serializable data class NamedFan(val n: String = "", val rpm: Double = 0.0)
@Serializable data class NamedTemp(val n: String = "", val c: Double = 0.0)
@Serializable data class Board(val name: String? = null, val fans: List<NamedFan> = emptyList(), val temps: List<NamedTemp> = emptyList())
@Serializable data class StorageSensor(val name: String = "", val tempC: Double? = null, val lifeLeftPct: Double? = null)
@Serializable data class SensorStatus(val helper: Boolean = false, val admin: Boolean = false, val lhm: Boolean = false, val hasCpuTemp: Boolean = false, val hasGpu: Boolean = false, val driver: Boolean = false)

@Serializable
data class Metrics(
    val ts: Long = 0, val uptime: Long = 0, val cpu: Cpu = Cpu(), val gpus: List<Gpu> = emptyList(), val ram: Ram = Ram(),
    val disks: List<Disk> = emptyList(), val net: Net = Net(), val battery: Battery? = null, val board: Board? = null,
    val storage: List<StorageSensor> = emptyList(), val sensors: SensorStatus = SensorStatus(),
)

@Serializable
data class Proc(
    val pid: Int = 0, val ppid: Int = 0, val name: String = "", val cpu: Double = 0.0, val gpu: Double? = null,
    val mem: Double = 0.0, val vram: Double? = null, val thr: Int = 0, val prio: String? = null, val started: Long = 0,
)

@Serializable data class ProcSnapshot(val ts: Long = 0, val procs: List<Proc> = emptyList(), val threads: Int = 0)

@Serializable
data class ProcDetail(
    val pid: Int = 0, val ppid: Int = 0, val name: String = "", val cpu: Double = 0.0, val gpu: Double? = null, val mem: Double = 0.0,
    val vram: Double? = null, val thr: Int = 0, val prio: String? = null, val started: Long = 0, val path: String? = null, val user: String? = null, val children: Int = 0,
)

@Serializable
data class History(
    val stepMs: Int = 1000, val cpu: List<Double> = emptyList(), val gpu: List<Double> = emptyList(), val ram: List<Double> = emptyList(),
    val cpuTemp: List<Double> = emptyList(), val gpuTemp: List<Double> = emptyList(), val down: List<Double> = emptyList(), val up: List<Double> = emptyList(),
)

@Serializable
data class Perms(val control: Boolean = true, val power: Boolean = true, val screenshot: Boolean = true, val media: Boolean = true, val clipboard: Boolean = true, val run: Boolean = false)

@Serializable data class PcHello(val app: String = "", val api: Int = 0, val id: String = "", val name: String = "", val version: String = "", val fp: String = "", val port: Int = 0, val os: String = "")

// ---- hardware inventory
@Serializable data class HwCpu(val name: String? = null, val manufacturer: String? = null, val cores: Int? = null, val threads: Int? = null, val maxMhz: Double? = null, val l2KB: Double? = null, val l3KB: Double? = null, val socket: String? = null, val virtualization: Boolean? = null)
@Serializable data class HwGpu(val name: String = "", val driver: String? = null, val driverDate: String? = null, val vramMB: Double? = null, val processor: String? = null)
@Serializable data class HwRamModule(val slot: String? = null, val manufacturer: String? = null, val part: String? = null, val capGB: Double? = null, val mhz: Double? = null, val type: String? = null, val form: String? = null)
@Serializable data class HwRam(val totalGB: Double? = null, val slots: Int? = null, val used: Int? = null, val modules: List<HwRamModule> = emptyList())
@Serializable data class HwDisk(val model: String? = null, val media: String? = null, val bus: String? = null, val sizeGB: Double? = null, val health: String? = null, val firmware: String? = null, val rpm: Int? = null)
@Serializable data class HwRes(val w: Int = 0, val h: Int = 0, val hz: Double = 0.0, val primary: Boolean = false)
@Serializable
data class HwMonitor(
    val name: String = "", val manufacturer: String? = null, val serial: String? = null, val year: Int? = null, val week: Int? = null,
    val diagonalIn: Double? = null, val widthCm: Int? = null, val heightCm: Int? = null, val native: HwRes? = null, val current: HwRes? = null,
    val bitDepth: Int? = null, val hdr: Boolean? = null, val minHz: Int? = null, val maxHz: Int? = null, val aspect: String? = null,
)
@Serializable data class HwOs(val caption: String? = null, val version: String? = null, val build: String? = null, val arch: String? = null, val host: String? = null, val installDate: String? = null)
@Serializable data class HwBoard(val manufacturer: String? = null, val product: String? = null, val biosVendor: String? = null, val biosVersion: String? = null, val biosDate: String? = null, val systemManufacturer: String? = null, val systemModel: String? = null, val isLaptop: Boolean? = null)

@Serializable
data class Hardware(
    val cpu: HwCpu = HwCpu(), val gpus: List<HwGpu> = emptyList(), val ram: HwRam = HwRam(), val disks: List<HwDisk> = emptyList(),
    val monitors: List<HwMonitor> = emptyList(), val os: HwOs = HwOs(), val board: HwBoard = HwBoard(),
)

@Serializable data class InfoResponse(val hw: Hardware = Hardware(), val perms: Perms = Perms(), val pc: PcHello = PcHello())

// ---- persisted
@Serializable
data class SavedPc(
    val id: String, val name: String, val hosts: List<String>, val port: Int, val fp: String, val token: String,
    val lastConnected: Long = 0, val lastHost: String? = null,
)
