package app.pcpulse.mobile.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.Inet4Address
import java.net.InetAddress

enum class NetKind { WIFI, ETHERNET, CELLULAR, NONE }

data class NetSnapshot(
    val kind: NetKind = NetKind.NONE,
    val vpn: Boolean = false,
    val ip: String? = null,
    val prefix: Int = 24,
    val network: Network? = null,
    val stamp: Long = 0,
) {
    val isLan get() = kind == NetKind.WIFI || kind == NetKind.ETHERNET
}

/** Watches connectivity and exposes the "LAN" network (Wi-Fi/Ethernet), ignoring VPN/cellular. */
class NetWatcher(ctx: Context) {
    private val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val _state = MutableStateFlow(NetSnapshot())
    val state: StateFlow<NetSnapshot> = _state
    private var last: NetSnapshot? = null
    var onChanged: ((old: NetSnapshot?, new: NetSnapshot) -> Unit)? = null

    private val cb = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { refresh() }
        override fun onLost(network: Network) { refresh() }
        override fun onLinkPropertiesChanged(network: Network, lp: android.net.LinkProperties) { refresh() }
        override fun onCapabilitiesChanged(network: Network, nc: NetworkCapabilities) { refresh() }
    }

    fun start() {
        refresh()
        try {
            cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb)
        } catch (_: Exception) {
            try { cm.registerNetworkCallback(NetworkRequest.Builder().build(), cb) } catch (_: Exception) {}
        }
    }

    fun stop() { try { cm.unregisterNetworkCallback(cb) } catch (_: Exception) {} }

    @Synchronized
    fun refresh(): NetSnapshot {
        val snap = compute()
        val old = last
        val changed = old == null || old.kind != snap.kind || old.ip != snap.ip || old.vpn != snap.vpn
        last = snap
        _state.value = snap
        if (changed && old != null) onChanged?.invoke(old, snap)
        return snap
    }

    private fun compute(): NetSnapshot {
        var best: NetSnapshot? = null
        var vpn = false
        var cell = false
        try {
            for (n in cm.allNetworks) {
                val nc = cm.getNetworkCapabilities(n) ?: continue
                if (nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) { vpn = true; continue }
                val kind = when {
                    nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetKind.WIFI
                    nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetKind.ETHERNET
                    nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> { cell = true; continue }
                    else -> continue
                }
                val lp = cm.getLinkProperties(n) ?: continue
                val la = lp.linkAddresses.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress } ?: continue
                best = NetSnapshot(kind, false, la.address.hostAddress, la.prefixLength, n, System.currentTimeMillis())
                break
            }
        } catch (_: SecurityException) {}
        return (best ?: NetSnapshot(if (cell) NetKind.CELLULAR else NetKind.NONE, false, null, 24, null, System.currentTimeMillis())).copy(vpn = vpn)
    }

    companion object {
        fun ipToInt(ip: String): Int? = try {
            val b = InetAddress.getByName(ip).address
            if (b.size != 4) null else ((b[0].toInt() and 255) shl 24) or ((b[1].toInt() and 255) shl 16) or ((b[2].toInt() and 255) shl 8) or (b[3].toInt() and 255)
        } catch (_: Exception) { null }

        fun sameSubnet(phoneIp: String?, prefix: Int, pcIp: String): Boolean {
            val a = ipToInt(phoneIp ?: return false) ?: return false
            val b = ipToInt(pcIp) ?: return false
            val p = prefix.coerceIn(8, 32)
            val mask = if (p == 32) -1 else (-1 shl (32 - p))
            return (a and mask) == (b and mask)
        }

        fun isIpv4(s: String) = Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(s)
    }
}
