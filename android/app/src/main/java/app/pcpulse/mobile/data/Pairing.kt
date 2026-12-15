package app.pcpulse.mobile.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/** What the QR code contains. */
data class QrPayload(val id: String, val name: String, val port: Int, val hosts: List<String>, val fp: String, val code: String)

object QrParser {
    private fun query(q: String?): Map<String, String> =
        (q ?: "").split('&').filter { it.contains('=') }.associate {
            val i = it.indexOf('=')
            java.net.URLDecoder.decode(it.substring(0, i), "UTF-8") to java.net.URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }

    fun parse(text: String): QrPayload? {
        val t = text.trim()
        if (!t.startsWith("pcpulse://pair")) return null
        return try {
            val q = query(t.substringAfter('?', ""))
            val id = q["id"] ?: return null
            val fp = q["f"] ?: return null
            val code = q["c"] ?: return null
            val hosts = (q["h"] ?: "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (hosts.isEmpty()) return null
            QrPayload(id, q["n"] ?: "PC", q["p"]?.toIntOrNull() ?: 47821, hosts, fp, code)
        } catch (_: Exception) { null }
    }
}

enum class PairFailure { NO_NET, CELLULAR, DIFFERENT_SUBNET, UNREACHABLE, CERT, EXPIRED, INVALID, DENIED, TIMEOUT, BUSY, OTHER }

class PairException(val kind: PairFailure, val detail: String? = null) : Exception(detail)

sealed class PairProgress {
    object CheckingNet : PairProgress()
    data class Finding(val host: String) : PairProgress()
    object WaitingApproval : PairProgress()
    data class Success(val pc: SavedPc) : PairProgress()
}

object Pairing {
    /** Quick pre-flight diagnostics so that we can give a precise hint before even trying. */
    fun preflight(net: NetSnapshot, qr: QrPayload): PairFailure? {
        if (net.kind == NetKind.NONE) return PairFailure.NO_NET
        if (net.kind == NetKind.CELLULAR) return PairFailure.CELLULAR
        return null
    }

    fun subnetMismatch(net: NetSnapshot, hosts: List<String>): Boolean {
        val v4 = hosts.filter { NetWatcher.isIpv4(it) }
        if (v4.isEmpty() || net.ip == null) return false
        return v4.none { NetWatcher.sameSubnet(net.ip, net.prefix, it) }
    }

    fun classify(e: Throwable, net: NetSnapshot, hosts: List<String>): PairException = when (e) {
        is PairException -> e
        is ApiError -> when (e.code) {
            "code_expired" -> PairException(PairFailure.EXPIRED)
            "code_invalid" -> PairException(PairFailure.INVALID)
            "denied" -> PairException(PairFailure.DENIED)
            "approval_timeout" -> PairException(PairFailure.TIMEOUT)
            "busy" -> PairException(PairFailure.BUSY)
            else -> PairException(PairFailure.OTHER, e.message)
        }
        is FingerprintMismatch -> PairException(PairFailure.CERT)
        is SSLException -> if (e.cause is FingerprintMismatch || e.message?.contains("fingerprint") == true) PairException(PairFailure.CERT) else PairException(PairFailure.UNREACHABLE)
        is SocketTimeoutException, is ConnectException, is NoRouteToHostException, is UnknownHostException ->
            if (subnetMismatch(net, hosts)) PairException(PairFailure.DIFFERENT_SUBNET) else PairException(PairFailure.UNREACHABLE)
        is IOException -> if (subnetMismatch(net, hosts)) PairException(PairFailure.DIFFERENT_SUBNET) else PairException(PairFailure.UNREACHABLE, e.message)
        else -> PairException(PairFailure.OTHER, e.message)
    }

    /**
     * Tries every advertised address in parallel-ish order, pairs on the first one that answers and returns the saved PC.
     */
    suspend fun pair(
        qr: QrPayload, net: NetSnapshot, deviceName: String, deviceId: String, model: String,
        progress: (PairProgress) -> Unit,
    ): SavedPc = withContext(Dispatchers.IO) {
        progress(PairProgress.CheckingNet)
        preflight(net, qr)?.let { throw PairException(it) }
        val sf = net.network?.socketFactory
        var lastErr: Throwable? = null
        // Same-subnet addresses first.
        val ordered = qr.hosts.sortedBy { if (NetWatcher.sameSubnet(net.ip, net.prefix, it)) 0 else 1 }
        var chosen: PcClient? = null
        for (h in ordered) {
            progress(PairProgress.Finding(h))
            val c = PcClient(h, qr.port, qr.fp, null, sf)
            try {
                val hello = c.hello()
                if (hello.id.isNotEmpty() && hello.id != qr.id) throw PairException(PairFailure.CERT)
                chosen = c; break
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) { lastErr = e }
        }
        if (chosen == null) throw classify(lastErr ?: IOException("no host"), net, qr.hosts)
        progress(PairProgress.WaitingApproval)
        try {
            val (token, pc) = chosen.pair(qr.code.replace(" ", ""), deviceId, deviceName, model)
            val saved = SavedPc(qr.id, pc.name.ifEmpty { qr.name }, qr.hosts, qr.port, qr.fp, token, System.currentTimeMillis(), chosen.host)
            progress(PairProgress.Success(saved))
            saved
        } catch (e: CancellationException) { throw e }
        catch (e: Throwable) { throw classify(e, net, qr.hosts) }
    }

    /** Manual pairing: user typed IP + code; fingerprint is learned from the TLS handshake (trust on first use, confirmed by the one-time code). */
    suspend fun fetchFingerprint(host: String, port: Int, socketFactory: javax.net.SocketFactory?): String = withContext(Dispatchers.IO) {
        var seen: String? = null
        val tm = object : javax.net.ssl.X509TrustManager {
            override fun checkClientTrusted(c: Array<java.security.cert.X509Certificate>, a: String) {}
            override fun checkServerTrusted(c: Array<java.security.cert.X509Certificate>, a: String) { seen = fingerprintOf(c[0]) }
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
        }
        val ctx = javax.net.ssl.SSLContext.getInstance("TLS"); ctx.init(null, arrayOf<javax.net.ssl.TrustManager>(tm), java.security.SecureRandom())
        val b = okhttp3.OkHttpClient.Builder().sslSocketFactory(ctx.socketFactory, tm).hostnameVerifier { _, _ -> true }
            .connectTimeout(4, java.util.concurrent.TimeUnit.SECONDS).readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        if (socketFactory != null) b.socketFactory(socketFactory)
        b.build().newCall(okhttp3.Request.Builder().url("https://$host:$port/api/hello").build()).execute().use { it.body?.string() }
        seen ?: throw SSLHandshakeException("no certificate")
    }
}
