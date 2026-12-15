package app.pcpulse.mobile.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import app.pcpulse.mobile.BuildConfig
import app.pcpulse.mobile.Controller
import app.pcpulse.mobile.MonitorService
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.*
import app.pcpulse.mobile.ui.theme.LocalPalette
import app.pcpulse.mobile.ui.theme.Palettes

@Composable
fun SettingsScreen(ctrl: Controller, contentPadding: PaddingValues, onAddPc: () -> Unit, onDiag: () -> Unit, onAbout: () -> Unit, onPcs: () -> Unit) {
    val p = LocalPalette.current
    val store = ctrl.store
    val ctx = LocalContext.current
    var forget by remember { mutableStateOf<SavedPc?>(null) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        store.bgMonitor = ok || Build.VERSION.SDK_INT < 33; store.save(); MonitorService.sync(ctx, store)
    }
    fun commit() { store.save(); ctrl.applySettingsToSession() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, contentPadding.calculateTopPadding() + 4.dp, 16.dp, contentPadding.calculateBottomPadding() + 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { AppText(t("set.title"), size = 24.sp, weight = FontWeight.Bold) }

        // ---------- computers
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppText(t("set.pcs"), Modifier.weight(1f), size = 16.sp, weight = FontWeight.SemiBold)
                    GhostButton(t("set.pcs.add"), onAddPc, icon = Icons.Filled.Add)
                }
                store.pcs.forEach { pc ->
                    Divider(Modifier.padding(vertical = 10.dp))
                    val current = ctrl.session?.pc?.id == pc.id
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.DesktopWindows, if (current) p.ok else p.muted)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            AppText(pc.name, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
                            Muted((pc.lastHost ?: pc.hosts.first()) + if (current) " · " + t("set.pcs.current") else "", size = 12.sp, maxLines = 1)
                        }
                        if (!current) TextButton({ ctrl.connect(pc) }) { AppText(t("set.pcs.connect"), color = p.a2, weight = FontWeight.SemiBold, size = 13.sp) }
                        IconButton({ forget = pc }) { Icon(Icons.Outlined.Delete, null, tint = p.bad) }
                    }
                }
                if (ctrl.session != null) {
                    Spacer(Modifier.height(10.dp))
                    GhostButton(t("set.disconnect"), { ctrl.disconnect() }, Modifier.fillMaxWidth(), Icons.Outlined.LinkOff)
                }
            }
        }

        // ---------- appearance
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                AppText(t("set.appearance"), size = 16.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Muted(t("set.theme"), size = 12.sp)
                Spacer(Modifier.height(8.dp))
                ThemeGrid(store.theme) { store.theme = it; commit() }
                Spacer(Modifier.height(16.dp))
                Muted(t("set.lang"), size = 12.sp); Spacer(Modifier.height(6.dp))
                SegmentedRow(listOf("system" to t("set.lang.system"), "ru" to "Русский", "en" to "English"), store.lang) { store.lang = it; commit() }
                Spacer(Modifier.height(14.dp))
                Muted(t("set.temp"), size = 12.sp); Spacer(Modifier.height(6.dp))
                SegmentedRow(listOf("c" to "°C", "f" to "°F"), if (store.fahrenheit) "f" else "c") { store.fahrenheit = it == "f"; commit() }
                Spacer(Modifier.height(6.dp))
                SwitchRow(t("set.screenOn"), store.keepScreenOn, { store.keepScreenOn = it; commit() })
                SwitchRow(t("set.haptics"), store.haptics, { store.haptics = it; commit() })
            }
        }

        // ---------- alerts
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                AppText(t("set.alerts"), size = 16.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                SwitchRow(t("set.alerts.on"), store.alertsOn, { store.alertsOn = it; commit() })
                if (store.alertsOn) {
                    Spacer(Modifier.height(6.dp))
                    LimitSlider(t("set.cpuLimit"), store.cpuLimit) { store.cpuLimit = it; commit() }
                    LimitSlider(t("set.gpuLimit"), store.gpuLimit) { store.gpuLimit = it; commit() }
                }
                Divider(Modifier.padding(vertical = 8.dp))
                SwitchRow(t("set.bg"), store.bgMonitor, { on ->
                    if (on && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else { store.bgMonitor = on; commit(); MonitorService.sync(ctx, store) }
                }, subtitle = t("set.bg.d"))
            }
        }

        // ---------- misc
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                NavRow(Icons.Outlined.NetworkCheck, t("set.diag"), t("set.diag.d"), onDiag)
                Divider(Modifier.padding(vertical = 6.dp))
                NavRow(Icons.Outlined.Info, t("set.about"), "PcPulse ${BuildConfig.VERSION_NAME}", onAbout)
            }
        }
    }

    forget?.let { pc ->
        AlertDialog(
            onDismissRequest = { forget = null }, containerColor = p.bg2,
            title = { AppText(pc.name, size = 18.sp, weight = FontWeight.Bold) },
            text = { Muted(t("set.pcs.forgetConfirm"), size = 14.sp) },
            confirmButton = { TextButton({ ctrl.forget(pc.id); forget = null; if (ctrl.session == null) onPcs() }) { AppText(t("set.pcs.forget"), color = p.bad, weight = FontWeight.Bold) } },
            dismissButton = { TextButton({ forget = null }) { AppText(t("cancel"), color = p.muted) } },
        )
    }
}

@Composable
private fun NavRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, p.a1); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { AppText(title, size = 15.sp, weight = FontWeight.Medium); Muted(sub, size = 12.sp) }
        Icon(Icons.Filled.ChevronRight, null, tint = p.muted)
    }
}

@Composable
private fun LimitSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    Column {
        Row { Muted(label, Modifier.weight(1f), size = 13.sp); AppText("$value°C", size = 13.sp, weight = FontWeight.SemiBold) }
        Slider(
            value.toFloat(), { onChange(it.toInt()) }, valueRange = 60f..105f, steps = 44,
            colors = SliderDefaults.colors(thumbColor = p.a1, activeTrackColor = p.a1, inactiveTrackColor = p.track, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
}

@Composable
private fun ThemeGrid(selected: String, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    Palettes.all.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { th ->
                val on = th.id == selected
                Column(Modifier.weight(1f).clickable { onSelect(th.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(.82f).clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(th.bg, th.bg2)))
                            .border(if (on) 2.5.dp else 1.dp, if (on) p.a1 else p.stroke, RoundedCornerShape(16.dp)),
                    ) {
                        Box(Modifier.align(Alignment.BottomStart).padding(8.dp).size(width = 26.dp, height = 8.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(th.a1, th.a2))))
                        Box(Modifier.align(Alignment.TopStart).padding(8.dp).size(18.dp).clip(CircleShape).background(Brush.linearGradient(listOf(th.a1, th.a2))))
                        if (on) Icon(Icons.Filled.CheckCircle, null, tint = p.a1, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    AppText(t("theme." + th.id), size = 10.sp, color = if (on) p.text else p.muted, maxLines = 1, align = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TopBar(t("about.title"), onBack)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            LogoMark(96.dp)
            Spacer(Modifier.height(16.dp))
            AppText("PcPulse", size = 30.sp, weight = FontWeight.Bold)
            Muted(t("about.tag"), size = 14.sp)
            Spacer(Modifier.height(10.dp))
            Pill(t("about.version") + " " + BuildConfig.VERSION_NAME, p.a1)
        }
        Spacer(Modifier.height(24.dp))
        GlassCard(Modifier.fillMaxWidth()) { AppText(t("about.desc"), size = 14.sp, lineHeight = 21.sp) }
        SectionTitle(t("about.features"))
        GlassCard(Modifier.fillMaxWidth()) {
            listOf("about.f1" to Icons.Outlined.QrCode2, "about.f2" to Icons.Outlined.Speed, "about.f3" to Icons.Outlined.ViewList, "about.f4" to Icons.Outlined.Memory, "about.f5" to Icons.Outlined.SettingsRemote, "about.f6" to Icons.Outlined.Palette).forEach { (k, ic) ->
                Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(ic, p.a2, size = 34.dp); Spacer(Modifier.width(12.dp)); AppText(t(k), size = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(Modifier.fillMaxWidth(), accent = p.ok) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.Lock, null, tint = p.ok, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(12.dp))
                AppText(t("about.privacy"), size = 13.sp, lineHeight = 19.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Muted(t("about.pair"), Modifier.fillMaxWidth(), size = 12.sp, align = TextAlign.Center)
    }
}

@Composable
fun DiagScreen(ctrl: Controller, onBack: () -> Unit) {
    val p = LocalPalette.current
    val net by ctrl.net.state.collectAsState()
    val session = ctrl.session
    val pc = session?.pc ?: ctrl.store.active()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<DiagResult?>(null) }
    val scope = rememberCoroutineScope()
    fun run() {
        running = true
        scope.launch {
            val snap = ctrl.net.refresh()
            var host: String? = null; var ms: Long? = null
            if (pc != null) {
                val sf = snap.network?.socketFactory
                val order = listOfNotNull(session?.host?.value, pc.lastHost) + pc.hosts
                for (h in order.distinct()) {
                    try {
                        val t0 = System.nanoTime()
                        kotlinx.coroutines.withTimeout(4000) { PcClient(h, pc.port, pc.fp, null, sf).hello() }
                        host = h; ms = (System.nanoTime() - t0) / 1_000_000; break
                    } catch (_: Exception) {}
                }
            }
            val same = pc?.let { !Pairing.subnetMismatch(snap, it.hosts) }
            result = DiagResult(host, ms, same)
            running = false
        }
    }
    LaunchedEffect(Unit) { run() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TopBar(t("diag.title"), onBack)
        Spacer(Modifier.height(14.dp))
        val ok = net.isLan && !net.vpn && (result?.host != null || pc == null) && result?.sameSubnet != false
        GlassCard(Modifier.fillMaxWidth(), accent = if (running) null else if (ok) p.ok else p.bad) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (running) CircularProgressIndicator(Modifier.size(28.dp), color = p.a1, strokeWidth = 3.dp) else Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = if (ok) p.ok else p.bad, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(14.dp))
                AppText(if (running) t("diag.running") else if (ok) t("diag.ok") else t("diag.problem"), size = 18.sp, weight = FontWeight.Bold)
            }
        }
        SectionTitle(t("diag.phone"))
        GlassCard(Modifier.fillMaxWidth()) {
            StatRow(t("diag.type"), when (net.kind) { NetKind.WIFI -> t("diag.wifi"); NetKind.ETHERNET -> t("diag.eth"); NetKind.CELLULAR -> t("diag.cell"); NetKind.NONE -> t("diag.noneNet") }, valueColor = if (net.isLan) p.ok else p.bad)
            StatRow(t("diag.ip"), net.ip?.let { "$it/${net.prefix}" } ?: "—")
            StatRow(t("diag.vpn"), if (net.vpn) t("on") else t("off"), valueColor = if (net.vpn) p.warn else p.text)
        }
        SectionTitle(t("diag.pc"))
        GlassCard(Modifier.fillMaxWidth()) {
            if (pc == null) Muted(t("diag.pcnone"), size = 14.sp) else {
                StatRow("PC", pc.name)
                StatRow(t("pair.pcInfo"), pc.hosts.joinToString(", "))
                result?.let { r ->
                    StatRow(t("diag.same"), when (r.sameSubnet) { true -> t("yes"); false -> t("no"); null -> "—" }, valueColor = if (r.sameSubnet == false) p.bad else p.ok)
                    StatRow(t("diag.reach"), if (r.host != null) t("diag.reachable") else t("diag.unreachable"), valueColor = if (r.host != null) p.ok else p.bad)
                    r.host?.let { StatRow(t("diag.via"), it) }
                    r.ms?.let { StatRow(t("diag.latency"), "$it ms") }
                }
            }
        }
        if (!running && !ok) {
            Spacer(Modifier.height(14.dp))
            GlassCard(Modifier.fillMaxWidth(), accent = p.warn) {
                listOf("check.sameWifi", "check.noVpn", "check.newQr", "check.fw", "check.guest").forEach {
                    Row(Modifier.padding(vertical = 4.dp)) { Icon(Icons.Outlined.CheckCircle, null, tint = p.muted, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp)); AppText(t(it), size = 14.sp) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        GradientButton(t("diag.run"), { run() }, Modifier.fillMaxWidth(), Icons.Filled.Refresh, enabled = !running)
    }
}

data class DiagResult(val host: String?, val ms: Long?, val sameSubnet: Boolean?)
