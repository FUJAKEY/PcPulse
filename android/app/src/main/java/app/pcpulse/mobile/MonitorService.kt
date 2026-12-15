package app.pcpulse.mobile

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.pcpulse.mobile.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

/** Optional foreground service: keeps the connection alive and shows live PC stats + overheating alerts. */
class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var jobs = mutableListOf<Job>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as PcPulseApp
        val lang = app.store.resolvedLang()
        ensureChannels(lang)
        val first = buildNotification(lang, app.controller.session?.pcName?.value ?: "PcPulse", null)
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIF_ID, first)
        } catch (_: Exception) { stopSelf(); return START_NOT_STICKY }
        jobs.forEach { it.cancel() }; jobs.clear()
        val s = app.controller.session ?: run { stopSelf(); return START_NOT_STICKY }
        jobs += scope.launch {
            var last = 0L
            s.metrics.collectLatest { m ->
                val now = System.currentTimeMillis()
                if (m != null && now - last > 2000) {
                    last = now
                    nm().notify(NOTIF_ID, buildNotification(lang, s.pcName.value, m))
                }
            }
        }
        jobs += scope.launch {
            s.alerts.collect { a ->
                val text = when (a.kind) {
                    "cpu" -> tr(lang, "mon.alert.cpu", "${a.value.toInt()}°C")
                    "gpu" -> tr(lang, "mon.alert.gpu", "${a.value.toInt()}°C")
                    else -> tr(lang, "mon.alert.ram", "${a.value.toInt()}%")
                }
                val n = NotificationCompat.Builder(this@MonitorService, CH_ALERT)
                    .setSmallIcon(R.drawable.ic_stat).setContentTitle(tr(lang, "notif.alert") + " · " + s.pcName.value)
                    .setContentText(text).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(openApp()).build()
                nm().notify(ALERT_ID + a.kind.hashCode() % 100, n)
            }
        }
        return START_STICKY
    }

    private fun nm() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private fun openApp() = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun buildNotification(lang: String, name: String, m: Metrics?): Notification {
        val gpu = m?.gpus?.maxByOrNull { it.load ?: -1.0 }?.load
        val text = if (m == null) tr(lang, "conn.connecting") else tr(lang, "notif.text", "${m.cpu.load.toInt()}%", gpu?.let { "${it.toInt()}%" } ?: "—", "${m.ram.pct.toInt()}%")
        return NotificationCompat.Builder(this, CH_LIVE)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(tr(lang, "notif.title", name)).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(openApp()).setPriority(NotificationCompat.PRIORITY_LOW).build()
    }

    private fun ensureChannels(lang: String) {
        if (Build.VERSION.SDK_INT < 26) return
        nm().createNotificationChannel(NotificationChannel(CH_LIVE, tr(lang, "notif.channel"), NotificationManager.IMPORTANCE_LOW))
        nm().createNotificationChannel(NotificationChannel(CH_ALERT, tr(lang, "notif.alertChannel"), NotificationManager.IMPORTANCE_HIGH))
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        const val CH_LIVE = "live"; const val CH_ALERT = "alert"; const val NOTIF_ID = 41; const val ALERT_ID = 100

        fun sync(ctx: Context, store: Store) {
            val app = ctx.applicationContext as PcPulseApp
            val want = store.bgMonitor && app.controller.session != null
            val i = Intent(ctx, MonitorService::class.java)
            if (want) {
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
                try { ContextCompat.startForegroundService(ctx, i) } catch (_: Exception) {}
            } else ctx.stopService(i)
        }
    }
}
