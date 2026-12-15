package app.pcpulse.mobile.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.*

/** Thrown when the TLS certificate fingerprint of the PC does not match the pinned one. */
class FingerprintMismatch(msg: String) : CertificateException(msg)

class ApiError(val status: Int, val code: String, message: String) : IOException(message)

fun fingerprintOf(cert: X509Certificate): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(cert.encoded))

/** OkHttp client factory which trusts exactly one certificate (by SHA-256 fingerprint). */
object Http {
    fun client(fp: String, socketFactory: SocketFactory? = null, readTimeoutSec: Long = 12, ping: Boolean = false): OkHttpClient {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                val leaf = chain.firstOrNull() ?: throw FingerprintMismatch("no certificate")
                val got = fingerprintOf(leaf)
                if (got != fp) throw FingerprintMismatch("fingerprint mismatch")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf<TrustManager>(tm), SecureRandom())
        val b = OkHttpClient.Builder()
            .sslSocketFactory(ctx.socketFactory, tm)
            .hostnameVerifier { _, _ -> true } // identity is proven by the pinned fingerprint, not by host name
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
        if (socketFactory != null) b.socketFactory(socketFactory)
        if (ping) b.pingInterval(15, TimeUnit.SECONDS)
        return b.build()
    }
}

class PcClient(
    val host: String, val port: Int, val fp: String, var token: String? = null,
    private val socketFactory: SocketFactory? = null,
) {
    val base get() = "https://${if (host.contains(':')) "[$host]" else host}:$port"
    val http: OkHttpClient = Http.client(fp, socketFactory, 12)
    private val JSON = "application/json".toMediaType()

    private fun req(path: String): Request.Builder {
        val b = Request.Builder().url(base + path)
        token?.let { b.header("Authorization", "Bearer $it") }
        return b
    }

    private fun parseError(code: Int, body: String?): ApiError {
        return try {
            val o = AppJson.parseToJsonElement(body ?: "{}").jsonObject
            ApiError(code, o["error"]?.jsonPrimitive?.contentOrNull ?: "http_$code", o["message"]?.jsonPrimitive?.contentOrNull ?: "HTTP $code")
        } catch (_: Exception) { ApiError(code, "http_$code", "HTTP $code") }
    }

    suspend fun raw(r: Request, client: OkHttpClient = http): ByteArray = withContext(Dispatchers.IO) {
        client.newCall(r).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) throw parseError(resp.code, String(bytes))
            bytes
        }
    }

    private suspend fun getText(path: String): String = String(raw(req(path).get().build()))
    private suspend fun postText(path: String, body: String, timeout: Boolean = false): String {
        val c = if (timeout) http.newBuilder().readTimeout(100, TimeUnit.SECONDS).build() else http
        return String(raw(req(path).post(body.toRequestBody(JSON)).build(), c))
    }

    suspend fun hello(): PcHello = AppJson.decodeFromString(getText("/api/hello"))
    suspend fun info(refresh: Boolean = false): InfoResponse = AppJson.decodeFromString(getText("/api/info" + if (refresh) "?refresh=1" else ""))
    suspend fun history(): History = AppJson.decodeFromString(getText("/api/history"))
    suspend fun processes(): ProcSnapshot = AppJson.decodeFromString(getText("/api/processes"))
    suspend fun state(): Metrics = AppJson.decodeFromString<JsonObject>(getText("/api/state"))["metrics"]?.let { AppJson.decodeFromJsonElement(it) } ?: Metrics()
    suspend fun procDetail(pid: Int): ProcDetail = AppJson.decodeFromString(getText("/api/process/$pid"))

    suspend fun pair(code: String, deviceId: String, deviceName: String, model: String): Pair<String, PcHello> {
        val body = buildJsonObject { put("code", code); put("deviceId", deviceId); put("deviceName", deviceName); put("model", model) }.toString()
        // approval on the PC can take a while
        val txt = postText("/api/pair", body, timeout = true)
        val o = AppJson.parseToJsonElement(txt).jsonObject
        val token = o["token"]?.jsonPrimitive?.content ?: throw ApiError(500, "bad_response", "no token")
        val pc = o["pc"]?.let { AppJson.decodeFromJsonElement<PcHello>(it) } ?: PcHello()
        return token to pc
    }

    suspend fun procAction(pid: Int, action: String, tree: Boolean = false, level: String? = null) {
        val body = buildJsonObject { if (tree) put("tree", true); if (level != null) put("level", level) }.toString()
        postText("/api/process/$pid/$action", body)
    }
    suspend fun power(action: String, delaySec: Int = 0) =
        postText("/api/power", buildJsonObject { put("action", action); put("delay", delaySec) }.toString())
    suspend fun media(key: String, repeat: Int = 1) =
        postText("/api/media", buildJsonObject { put("key", key); put("repeat", repeat) }.toString())
    suspend fun screenshot(width: Int = 1600, quality: Int = 70, monitor: Int = -1): ByteArray =
        raw(req("/api/screenshot?w=$width&q=$quality&monitor=$monitor").get().build(), http.newBuilder().readTimeout(30, TimeUnit.SECONDS).build())
    suspend fun clipboardGet(): String = AppJson.parseToJsonElement(getText("/api/clipboard")).jsonObject["text"]?.jsonPrimitive?.contentOrNull ?: ""
    suspend fun clipboardSet(text: String) = postText("/api/clipboard", buildJsonObject { put("text", text) }.toString())
    suspend fun run(cmd: String) = postText("/api/run", buildJsonObject { put("command", cmd) }.toString())
    suspend fun message(text: String, title: String) = postText("/api/message", buildJsonObject { put("text", text); put("title", title) }.toString())
    suspend fun unpair() = postText("/api/unpair", "{}")

    fun wsRequest(): Request = req("/api/ws").build()
}
