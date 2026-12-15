package app.pcpulse.mobile

import app.pcpulse.mobile.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.ConnectException

/**
 * Pure-JVM tests. The "live" tests run against a real PcPulse agent when PCPULSE_QR is set
 * (see tests/android_it.sh), otherwise they are skipped.
 */
class ProtocolTest {
    private val qrText: String? = System.getenv("PCPULSE_QR")
    private val lan = NetSnapshot(NetKind.WIFI, false, "127.0.0.1", 8, null, 1)

    @Test fun qrParserAcceptsPcPulseCodes() {
        val q = QrParser.parse("pcpulse://pair?v=1&id=abc123&n=My%20PC&p=47821&h=192.168.1.10%2C10.0.0.5&f=FPFP-_x&c=ABCD-1234")!!
        assertEquals("abc123", q.id); assertEquals("My PC", q.name); assertEquals(47821, q.port)
        assertEquals(listOf("192.168.1.10", "10.0.0.5"), q.hosts); assertEquals("FPFP-_x", q.fp); assertEquals("ABCD-1234", q.code)
    }

    @Test fun qrParserRejectsOtherCodes() {
        assertNull(QrParser.parse("https://example.com"))
        assertNull(QrParser.parse("pcpulse://pair?id=1"))
        assertNull(QrParser.parse("WIFI:T:WPA;S:x;P:y;;"))
    }

    @Test fun subnetMath() {
        assertTrue(NetWatcher.sameSubnet("192.168.1.23", 24, "192.168.1.200"))
        assertFalse(NetWatcher.sameSubnet("192.168.1.23", 24, "192.168.2.200"))
        assertTrue(NetWatcher.sameSubnet("10.1.2.3", 16, "10.1.200.4"))
        assertFalse(NetWatcher.sameSubnet(null, 24, "10.1.200.4"))
    }

    @Test fun preflightDiagnostics() {
        val qr = QrPayload("i", "n", 1, listOf("192.168.1.2"), "f", "c")
        assertEquals(PairFailure.NO_NET, Pairing.preflight(NetSnapshot(NetKind.NONE), qr))
        assertEquals(PairFailure.CELLULAR, Pairing.preflight(NetSnapshot(NetKind.CELLULAR), qr))
        assertNull(Pairing.preflight(NetSnapshot(NetKind.WIFI, false, "192.168.1.9", 24), qr))
    }

    @Test fun classification() {
        val same = NetSnapshot(NetKind.WIFI, false, "192.168.1.9", 24)
        val other = NetSnapshot(NetKind.WIFI, false, "10.0.0.9", 24)
        val hosts = listOf("192.168.1.2")
        assertEquals(PairFailure.UNREACHABLE, Pairing.classify(ConnectException("x"), same, hosts).kind)
        assertEquals(PairFailure.DIFFERENT_SUBNET, Pairing.classify(ConnectException("x"), other, hosts).kind)
        assertEquals(PairFailure.CERT, Pairing.classify(FingerprintMismatch("x"), same, hosts).kind)
        assertEquals(PairFailure.EXPIRED, Pairing.classify(ApiError(401, "code_expired", ""), same, hosts).kind)
        assertEquals(PairFailure.INVALID, Pairing.classify(ApiError(401, "code_invalid", ""), same, hosts).kind)
        assertEquals(PairFailure.DENIED, Pairing.classify(ApiError(403, "denied", ""), same, hosts).kind)
        assertEquals(PairFailure.TIMEOUT, Pairing.classify(ApiError(408, "approval_timeout", ""), same, hosts).kind)
        assertEquals(PairFailure.BUSY, Pairing.classify(ApiError(409, "busy", ""), same, hosts).kind)
    }

    // ---------------------------------------------------------------- live agent

    private fun live() = QrParser.parse(qrText ?: "")

    @Test fun live_pinning_rejects_wrong_fingerprint() = runBlocking {
        val q = live(); assumeTrue(q != null); q!!
        val bad = PcClient("127.0.0.1", q.port, "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", null)
        val e = runCatching { bad.hello() }.exceptionOrNull()
        assertNotNull(e)
        assertEquals(PairFailure.CERT, Pairing.classify(e!!, lan, listOf("127.0.0.1")).kind)
        val good = PcClient("127.0.0.1", q.port, q.fp, null)
        assertEquals("PcPulse", good.hello().app)
    }

    @Test fun live_full_flow() = runBlocking {
        val q = live(); assumeTrue(q != null); q!!
        val saved = Pairing.pair(q.copy(hosts = listOf("127.0.0.1")), lan, "JVM Test", "jvm-test-device-0001", "JUnit") { }
        assertTrue(saved.token.length > 20)
        val c = PcClient("127.0.0.1", q.port, q.fp, saved.token)

        val info = c.info()
        assertTrue("hw cpu", !info.hw.cpu.name.isNullOrBlank())
        assertTrue("monitors", info.hw.monitors.isNotEmpty())
        assertTrue("monitor decoded", info.hw.monitors[0].name.isNotBlank() && (info.hw.monitors[0].native?.w ?: 0) > 0)
        assertTrue(info.hw.ram.modules.isNotEmpty())

        val m = c.state()
        assertTrue(m.ram.totalMB > 0); assertTrue(m.cpu.cores.isNotEmpty())
        val procs = c.processes()
        assertTrue(procs.procs.isNotEmpty())
        val h = c.history(); assertTrue(h.stepMs > 0)
        val d = c.procDetail(procs.procs.first().pid); assertEquals(procs.procs.first().pid, d.pid)

        c.clipboardSet("héllo ✓"); assertEquals("héllo ✓", c.clipboardGet())
        c.media("playpause"); c.message("hi", "t")
        val jpg = c.screenshot(800, 60, -1)
        assertTrue(jpg.size > 100 && jpg[0] == 0xFF.toByte() && jpg[1] == 0xD8.toByte())

        // raw websocket gets metrics
        val got = CompletableDeferred<String>()
        val ws = c.http.newWebSocket(c.wsRequest(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) { if (text.contains("\"t\":\"m\"")) got.complete(text) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { got.completeExceptionally(t) }
        })
        val frame = withTimeout(8000) { got.await() }
        ws.close(1000, null)
        assertTrue(AppJson.decodeFromString<Metrics>(frame).ram.totalMB > 0)

        // session: connect, metrics, processes, forced reconnect
        val session = PcSession(saved, MutableStateFlow(lan)) { }
        session.start()
        withTimeout(10000) { session.conn.first { it == ConnState.ONLINE } }
        withTimeout(10000) { session.metrics.first { it != null } }
        session.setWantProcs(true)
        withTimeout(10000) { session.procs.first { it.isNotEmpty() } }
        withTimeout(10000) { session.hw.first { it != null } }
        session.reconnectNow()
        delay(300)
        withTimeout(15000) { session.conn.first { it == ConnState.ONLINE } }
        val before = session.metrics.value!!.ts
        withTimeout(10000) { session.metrics.first { it != null && it.ts != before } }
        assertTrue(session.history.value.cpu.size > 1)

        // unpair -> next connection must be REMOVED
        c.unpair()
        session.reconnectNow()
        withTimeout(20000) { session.conn.first { it == ConnState.REMOVED } }
        session.destroy()
    }

}
