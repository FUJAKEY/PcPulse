package app.pcpulse.mobile.data

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

enum class ConnState { CONNECTING, ONLINE, RECONNECTING, OFFLINE, REMOVED }

data class Problem(val kind: PairFailure, val detail: String? = null)

/** A live, auto-reconnecting connection to one paired PC. */
class PcSession(
    val pc: SavedPc,
    private val net: StateFlow<NetSnapshot>,
    private val onHostUsed: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private val _conn = MutableStateFlow(ConnState.CONNECTING)
    val conn: StateFlow<ConnState> = _conn
    private val _metrics = MutableStateFlow<Metrics?>(null)
    val metrics: StateFlow<Metrics?> = _metrics
    private val _procs = MutableStateFlow<List<Proc>>(emptyList())
    val procs: StateFlow<List<Proc>> = _procs
    private val _perms = MutableStateFlow(Perms())
    val perms: StateFlow<Perms> = _perms
    private val _problem = MutableStateFlow<Problem?>(null)
    val problem: StateFlow<Problem?> = _problem
    private val _hw = MutableStateFlow<Hardware?>(null)
    val hw: StateFlow<Hardware?> = _hw
    private val _history = MutableStateFlow(History())
    val history: StateFlow<History> = _history
    private val _pcName = MutableStateFlow(pc.name)
    val pcName: StateFlow<String> = _pcName
    private val _host = MutableStateFlow<String?>(pc.lastHost)
    val host: StateFlow<String?> = _host
    private val _latency = MutableStateFlow<Long?>(null)
    val latency: StateFlow<Long?> = _latency
    private val _agentAdmin = MutableStateFlow(false)
    val agentAdmin: StateFlow<Boolean> = _agentAdmin

    private val _alerts = MutableSharedFlow<Alert>(extraBufferCapacity = 8)
    val alerts: SharedFlow<Alert> = _alerts
    var cpuLimit = 90; var gpuLimit = 85
    var alertsEnabled = true
    private val lastAlert = HashMap<String, Long>()

    @Volatile private var wantProcs = false
    @Volatile private var ws: WebSocket? = null
    @Volatile private var kick = CompletableDeferred<Unit>()
    @Volatile var client: PcClient = PcClient(pc.lastHost ?: pc.hosts.first(), pc.port, pc.fp, pc.token)
        private set

    private fun sf() = net.value.network?.socketFactory

    /** Pre-fills the state flows (used by UI previews and tests; does not touch the network). */
    fun seed(metrics: Metrics? = null, procs: List<Proc> = emptyList(), hw: Hardware? = null, perms: Perms = Perms(), history: History? = null, conn: ConnState = ConnState.ONLINE, problem: Problem? = null) {
        _metrics.value = metrics; _procs.value = procs; _hw.value = hw; _perms.value = perms; _conn.value = conn; _problem.value = problem
        history?.let { _history.value = it }
        _latency.value = 7
    }

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { loop() }
    }

    fun stop() {
        job?.cancel(); job = null
        try { ws?.close(1000, "bye") } catch (_: Exception) {}
        ws = null
    }

    fun destroy() { stop(); scope.cancel() }

    /** Called when the phone's network changed: drop the socket and reconnect right now. */
    fun reconnectNow() {
        try { ws?.cancel() } catch (_: Exception) {}
        if (!kick.isCompleted) kick.complete(Unit)
    }

    suspend fun reloadHardware() {
        val info = client.info(refresh = true)
        _hw.value = info.hw; _perms.value = info.perms
    }

    fun setWantProcs(v: Boolean) {
        wantProcs = v
        ws?.send("""{"op":"sub","procs":$v}""")
    }

    private fun candidates(): List<String> {
        val n = net.value
        val list = LinkedHashSet<String>()
        _host.value?.let { list.add(it) }
        list.addAll(pc.hosts)
        return list.sortedBy { if (NetWatcher.sameSubnet(n.ip, n.prefix, it)) 0 else 1 }
    }

    private suspend fun loop() {
        var failures = 0
        while (currentCoroutineContext().isActive) {
            kick = CompletableDeferred()
            _conn.value = if (_metrics.value == null && failures == 0) ConnState.CONNECTING else ConnState.RECONNECTING
            var connected = false
            var lastErr: Throwable? = null
            val hosts = candidates()
            for (h in hosts) {
                val c = PcClient(h, pc.port, pc.fp, pc.token, sf())
                try {
                    val t0 = System.nanoTime()
                    val hello = withTimeout(5000) { c.hello() }
                    _latency.value = (System.nanoTime() - t0) / 1_000_000
                    if (hello.id.isNotEmpty() && hello.id != pc.id) throw FingerprintMismatch("different pc")
                    client = c
                    _host.value = h
                    connected = runConnected(c, h)
                    if (!connected) throw java.io.IOException("connect failed")
                } catch (e: CancellationException) { throw e }
                catch (e: ApiError) { if (e.status == 401) { _conn.value = ConnState.REMOVED; return } ; lastErr = e }
                catch (e: Throwable) { lastErr = e }
                if (_conn.value == ConnState.REMOVED) return
                if (connected) break
            }
            if (connected) { failures = 1 } else {
                failures++
                // Try to find the PC again on the LAN (its IP may have changed).
                val found = discover()
                if (found != null && found !in hosts) { _host.value = found; continue }
                if (failures >= 2) _problem.value = lastErr?.let { Pairing.classify(it, net.value, pc.hosts).let { p -> Problem(p.kind, p.detail) } }
                _conn.value = ConnState.OFFLINE
            }
            _conn.value = if (_conn.value == ConnState.OFFLINE) ConnState.OFFLINE else ConnState.RECONNECTING
            val delayMs = minOf(1000L * (1 shl minOf(failures, 4)), 15000L)
            withTimeoutOrNull(delayMs) { kick.await() }
        }
    }

    private suspend fun runConnected(c: PcClient, host: String): Boolean {
        var opened = false
        val done = CompletableDeferred<Throwable?>()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened = true
                _conn.value = ConnState.ONLINE
                _problem.value = null
                webSocket.send("""{"op":"sub","metrics":true,"procs":$wantProcs}""")
                onHostUsed(host)
                scope.launch { loadExtras(c) }
            }
            override fun onMessage(webSocket: WebSocket, text: String) { handle(text) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { done.complete(null) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (response?.code == 401) _conn.value = ConnState.REMOVED
                done.complete(t)
            }
        }
        val wsClient = Http.client(pc.fp, sf(), readTimeoutSec = 0, ping = true)
        val sock = wsClient.newWebSocket(c.wsRequest(), listener)
        ws = sock
        try {
            select2(done, kick)
        } finally {
            try { sock.cancel() } catch (_: Exception) {}
            ws = null
        }
        val err = if (done.isCompleted) done.getCompleted() else null
        if (!opened && err != null) throw err
        return opened
    }

    private suspend fun select2(a: CompletableDeferred<Throwable?>, b: CompletableDeferred<Unit>) {
        kotlinx.coroutines.selects.select<Unit> { a.onAwait { }; b.onAwait { } }
    }

    private suspend fun loadExtras(c: PcClient) {
        try { val h = c.history(); if (_history.value.cpu.isEmpty()) _history.value = h } catch (_: Exception) {}
        try {
            val info = c.info()
            _hw.value = info.hw; _perms.value = info.perms
            if (info.pc.name.isNotEmpty()) _pcName.value = info.pc.name
        } catch (_: Exception) {}
    }

    private fun handle(text: String) {
        try {
            val o = AppJson.parseToJsonElement(text).jsonObject
            when (o["t"]?.jsonPrimitive?.contentOrNull) {
                "hello" -> {
                    o["perms"]?.let { _perms.value = AppJson.decodeFromJsonElement(it) }
                    o["pc"]?.let { val h = AppJson.decodeFromJsonElement<PcHello>(it); if (h.name.isNotEmpty()) _pcName.value = h.name }
                    (o["agent"] as? JsonObject)?.get("admin")?.jsonPrimitive?.booleanOrNull?.let { _agentAdmin.value = it }
                }
                "m" -> { val m = AppJson.decodeFromJsonElement<Metrics>(o); _metrics.value = m; appendHistory(m); checkAlerts(m) }
                "p" -> { val p = AppJson.decodeFromJsonElement<ProcSnapshot>(o); _procs.value = p.procs }
            }
        } catch (_: Exception) {}
    }

    private fun appendHistory(m: Metrics) {
        val h = _history.value
        fun add(l: List<Double>, v: Double?) = if (v == null) l else (l + v).takeLast(300)
        val gpu = m.gpus.maxByOrNull { it.load ?: -1.0 }
        _history.value = h.copy(
            cpu = add(h.cpu, m.cpu.load), gpu = add(h.gpu, gpu?.load), ram = add(h.ram, m.ram.pct),
            cpuTemp = add(h.cpuTemp, m.cpu.tempC), gpuTemp = add(h.gpuTemp, gpu?.tempC),
            down = add(h.down, m.net.downKBs), up = add(h.up, m.net.upKBs),
        )
    }

    private fun checkAlerts(m: Metrics) {
        if (!alertsEnabled) return
        val now = System.currentTimeMillis()
        fun fire(key: String, a: Alert) {
            if (now - (lastAlert[key] ?: 0) > 120_000) { lastAlert[key] = now; _alerts.tryEmit(a) }
        }
        m.cpu.tempC?.let { if (it >= cpuLimit) fire("cpu", Alert("cpu", it)) }
        m.gpus.mapNotNull { it.tempC }.maxOrNull()?.let { if (it >= gpuLimit) fire("gpu", Alert("gpu", it)) }
        if (m.ram.pct >= 95) fire("ram", Alert("ram", m.ram.pct))
    }

    /** Looks for the PC with a UDP broadcast on the LAN. Returns its current IP if it answers. */
    private suspend fun discover(): String? = withContext(Dispatchers.IO) {
        val n = net.value
        if (!n.isLan) return@withContext null
        try {
            DatagramSocket().use { s ->
                n.network?.bindSocket(s)
                s.broadcast = true
                s.soTimeout = 1200
                val msg = "PCPULSE?1".toByteArray()
                val targets = mutableListOf("255.255.255.255")
                n.ip?.let { ip ->
                    val ipi = NetWatcher.ipToInt(ip)
                    if (ipi != null) {
                        val mask = if (n.prefix >= 32) -1 else (-1 shl (32 - n.prefix))
                        val b = ipi or mask.inv()
                        targets.add("${(b ushr 24) and 255}.${(b ushr 16) and 255}.${(b ushr 8) and 255}.${b and 255}")
                    }
                }
                for (t in targets) try { s.send(DatagramPacket(msg, msg.size, InetAddress.getByName(t), pc.port)) } catch (_: Exception) {}
                val buf = ByteArray(2048)
                val end = System.currentTimeMillis() + 1500
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(buf, buf.size)
                    try { s.receive(p) } catch (_: Exception) { break }
                    try {
                        val h = AppJson.decodeFromString<PcHello>(String(p.data, 0, p.length))
                        if (h.id == pc.id) return@withContext p.address.hostAddress
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
        null
    }
}

data class Alert(val kind: String, val value: Double)
