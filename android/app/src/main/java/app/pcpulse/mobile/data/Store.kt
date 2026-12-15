package app.pcpulse.mobile.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.encodeToString
import java.util.UUID

/** Persistent settings (Compose-observable) and the list of paired PCs. */
class Store(ctx: Context) {
    private val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences("pcpulse", Context.MODE_PRIVATE)

    val deviceId: String = sp.getString("deviceId", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("deviceId", it).apply() }

    var theme by mutableStateOf(sp.getString("theme", "aurora") ?: "aurora")
    var lang by mutableStateOf(sp.getString("lang", "system") ?: "system")
    var fahrenheit by mutableStateOf(sp.getBoolean("fahrenheit", false))
    var keepScreenOn by mutableStateOf(sp.getBoolean("keepScreenOn", true))
    var haptics by mutableStateOf(sp.getBoolean("haptics", true))
    var alertsOn by mutableStateOf(sp.getBoolean("alertsOn", true))
    var cpuLimit by mutableStateOf(sp.getInt("cpuLimit", 90))
    var gpuLimit by mutableStateOf(sp.getInt("gpuLimit", 85))
    var bgMonitor by mutableStateOf(sp.getBoolean("bgMonitor", false))
    var activePc by mutableStateOf(sp.getString("activePc", null))
    var pcs by mutableStateOf(load())

    fun resolvedLang(): String = when (lang) {
        "ru", "en" -> lang
        else -> if (java.util.Locale.getDefault().language == "ru" || java.util.Locale.getDefault().language == "uk" || java.util.Locale.getDefault().language == "be") "ru" else "en"
    }

    fun save() {
        sp.edit()
            .putString("theme", theme).putString("lang", lang).putBoolean("fahrenheit", fahrenheit)
            .putBoolean("keepScreenOn", keepScreenOn).putBoolean("haptics", haptics).putBoolean("alertsOn", alertsOn)
            .putInt("cpuLimit", cpuLimit).putInt("gpuLimit", gpuLimit).putBoolean("bgMonitor", bgMonitor)
            .putString("activePc", activePc)
            .putString("pcs", AppJson.encodeToString(pcs))
            .apply()
    }

    private fun load(): List<SavedPc> = try {
        AppJson.decodeFromString<List<SavedPc>>(sp.getString("pcs", "[]") ?: "[]")
    } catch (_: Exception) { emptyList() }

    fun upsert(pc: SavedPc) {
        pcs = pcs.filter { it.id != pc.id } + pc
        activePc = pc.id
        save()
    }

    fun forget(id: String) {
        pcs = pcs.filter { it.id != id }
        if (activePc == id) activePc = pcs.firstOrNull()?.id
        save()
    }

    fun touch(id: String, host: String) {
        pcs = pcs.map { if (it.id == id) it.copy(lastConnected = System.currentTimeMillis(), lastHost = host) else it }
        save()
    }

    fun active(): SavedPc? = pcs.firstOrNull { it.id == activePc } ?: pcs.firstOrNull()
}
