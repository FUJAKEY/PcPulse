package app.pcpulse.mobile

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pcpulse.mobile.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed class PairUi {
    object Idle : PairUi()
    data class Running(val step: Int, val host: String? = null) : PairUi() // 0 net, 1 find, 2 approve
    data class Success(val pc: SavedPc) : PairUi()
    data class Failed(val error: PairException, val net: NetSnapshot, val pcHosts: List<String>, val canRetry: Boolean) : PairUi()
}

class PcPulseApp : Application() {
    lateinit var store: Store
    lateinit var net: NetWatcher
    lateinit var controller: Controller

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        net = NetWatcher(this)
        controller = Controller(this, store, net)
        net.start()
    }
}

class Controller(private val app: Application, val store: Store, val net: NetWatcher) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var session by mutableStateOf<PcSession?>(null)
        private set
    var netChanged by mutableStateOf(false)
    private val _pair = MutableStateFlow<PairUi>(PairUi.Idle)
    val pair: StateFlow<PairUi> = _pair
    private var pairJob: Job? = null
    private var lastQr: QrPayload? = null
    private var lastManual: Triple<String, Int, String>? = null

    init {
        net.onChanged = { old, new ->
            scope.launch {
                if (session != null && old != null && (old.ip != new.ip || old.kind != new.kind)) {
                    netChanged = true
                    session?.reconnectNow()
                }
            }
        }
    }

    fun applySettingsToSession() {
        session?.let { it.cpuLimit = store.cpuLimit; it.gpuLimit = store.gpuLimit; it.alertsEnabled = store.alertsOn }
    }

    fun connect(pc: SavedPc) {
        if (session?.pc?.id == pc.id && session?.conn?.value != ConnState.REMOVED) return
        session?.destroy()
        store.activePc = pc.id; store.save()
        netChanged = false
        session = PcSession(pc, net.state) { host -> scope.launch { store.touch(pc.id, host) } }.also {
            it.cpuLimit = store.cpuLimit; it.gpuLimit = store.gpuLimit; it.alertsEnabled = store.alertsOn
            it.start()
        }
        MonitorService.sync(app, store)
    }

    fun disconnect() {
        session?.destroy(); session = null
        MonitorService.sync(app, store)
    }

    fun forget(id: String) {
        val cur = session
        if (cur?.pc?.id == id) {
            val c = cur.client
            scope.launch(Dispatchers.IO) { try { c.unpair() } catch (_: Exception) {} }
            disconnect()
        }
        store.forget(id)
    }

    fun resetPair() { pairJob?.cancel(); _pair.value = PairUi.Idle }

    private val deviceName get() = (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL).trim()

    fun startPair(qr: QrPayload) {
        lastQr = qr; lastManual = null
        pairJob?.cancel()
        pairJob = scope.launch {
            _pair.value = PairUi.Running(0)
            val snap = net.refresh()
            try {
                val pc = Pairing.pair(qr, snap, deviceName, store.deviceId, Build.MODEL) { p ->
                    when (p) {
                        is PairProgress.CheckingNet -> _pair.value = PairUi.Running(0)
                        is PairProgress.Finding -> _pair.value = PairUi.Running(1, p.host)
                        is PairProgress.WaitingApproval -> _pair.value = PairUi.Running(2)
                        is PairProgress.Success -> {}
                    }
                }
                store.upsert(pc)
                connect(pc)
                _pair.value = PairUi.Success(pc)
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) {
                _pair.value = PairUi.Failed(e as? PairException ?: Pairing.classify(e, snap, qr.hosts), net.refresh(), qr.hosts, canRetry = false)
            }
        }
    }

    /** Manual: host + port + code; certificate fingerprint is learned (trust on first use) from the PC itself. */
    fun startManual(host: String, port: Int, code: String) {
        lastManual = Triple(host, port, code); lastQr = null
        pairJob?.cancel()
        pairJob = scope.launch {
            _pair.value = PairUi.Running(0)
            val snap = net.refresh()
            try {
                Pairing.preflight(snap, QrPayload("", "", port, listOf(host), "", code))?.let { throw PairException(it) }
                _pair.value = PairUi.Running(1, host)
                val sf = snap.network?.socketFactory
                val fp = Pairing.fetchFingerprint(host, port, sf)
                val id = PcClient(host, port, fp, null, sf).hello().id
                val qr = QrPayload(id, "PC", port, listOf(host), fp, code)
                lastQr = qr
                startPair(qr)
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) {
                _pair.value = PairUi.Failed(Pairing.classify(e, snap, listOf(host)), net.refresh(), listOf(host), canRetry = true)
            }
        }
    }

    fun retryPair() {
        lastQr?.let { startPair(it) } ?: lastManual?.let { startManual(it.first, it.second, it.third) }
    }
}
