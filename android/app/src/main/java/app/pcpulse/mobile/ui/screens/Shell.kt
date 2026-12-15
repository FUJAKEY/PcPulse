package app.pcpulse.mobile.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pcpulse.mobile.Controller
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.*
import app.pcpulse.mobile.ui.theme.LocalPalette
import kotlinx.coroutines.delay

private data class Tab(val id: String, val key: String, val icon: ImageVector, val iconOn: ImageVector)

private val TABS = listOf(
    Tab("mon", "tab.monitor", Icons.Outlined.Speed, Icons.Filled.Speed),
    Tab("tasks", "tab.tasks", Icons.Outlined.ViewList, Icons.Filled.ViewList),
    Tab("hw", "tab.hardware", Icons.Outlined.Memory, Icons.Filled.Memory),
    Tab("ctl", "tab.control", Icons.Outlined.SettingsRemote, Icons.Filled.SettingsRemote),
    Tab("set", "tab.settings", Icons.Outlined.Tune, Icons.Filled.Tune),
)

@Composable
fun MainShell(ctrl: Controller, session: PcSession, onAddPc: () -> Unit, onDiag: () -> Unit, onAbout: () -> Unit, onPcs: () -> Unit, onRescan: () -> Unit) {
    val p = LocalPalette.current
    val store = ctrl.store
    val haptic = LocalHapticFeedback.current
    var tab by rememberSaveable { mutableStateOf("mon") }
    var toast by remember { mutableStateOf<Triple<String, Boolean, Long>?>(null) }
    val host = remember { ToastHost { msg, err -> toast = Triple(msg, err, System.nanoTime()) } }
    val lang = store.resolvedLang()

    LaunchedEffect(toast) { if (toast != null) { delay(2600); toast = null } }
    LaunchedEffect(session) {
        session.alerts.collect { a ->
            val text = when (a.kind) { "cpu" -> tr(lang, "mon.alert.cpu", fmtTemp(a.value, store.fahrenheit)); "gpu" -> tr(lang, "mon.alert.gpu", fmtTemp(a.value, store.fahrenheit)); else -> tr(lang, "mon.alert.ram", "${a.value.toInt()}%") }
            host.show(text, true)
            if (store.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val conn by session.conn.collectAsState()
    LaunchedEffect(conn) { if (conn == ConnState.ONLINE) { delay(6000); ctrl.netChanged = false } }

    CompositionLocalProvider(LocalToast provides host) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Header(session, ctrl)
                Banners(ctrl, session, onRescan, onDiag, onPcs)
                val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(Modifier.weight(1f)) {
                    AnimatedContent(tab, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "tab") { cur ->
                        val pad = PaddingValues(bottom = navInset)
                        when (cur) {
                            "mon" -> MonitorScreen(session, store, pad)
                            "tasks" -> TasksScreen(session, pad)
                            "hw" -> HardwareScreen(session, pad)
                            "ctl" -> ControlScreen(session, pad)
                            else -> SettingsScreen(ctrl, pad, onAddPc, onDiag, onAbout, onPcs)
                        }
                    }
                }
            }
            // floating pill navigation
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp, start = 16.dp, end = 16.dp)) {
                Row(
                    Modifier.shadow(18.dp, CircleShape, ambientColor = p.a1, spotColor = p.a1).clip(CircleShape).background(if (p.dark) Color(0xE60E1328) else Color(0xF2FFFFFF)).border(1.dp, p.stroke, CircleShape).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    TABS.forEach { tb ->
                        val on = tab == tb.id
                        Row(
                            Modifier.clip(CircleShape)
                                .then(if (on) Modifier.background(Brush.linearGradient(listOf(p.a1, p.a2))) else Modifier)
                                .clickable { if (!on) { tab = tb.id; if (store.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                                .padding(horizontal = if (on) 16.dp else 14.dp, vertical = 11.dp).animateContentSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Icon(if (on) tb.iconOn else tb.icon, t(tb.key), tint = if (on) Color.White else p.muted, modifier = Modifier.size(22.dp))
                            if (on) { Spacer(Modifier.width(6.dp)); AppText(t(tb.key), size = 13.sp, weight = FontWeight.SemiBold, color = Color.White, maxLines = 1) }
                        }
                    }
                }
            }
            // toast
            Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp)) {
                AnimatedVisibility(toast != null, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                    toast?.let { (msg, err, _) ->
                        Row(
                            Modifier.padding(horizontal = 20.dp).shadow(14.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(if (err) p.bad else p.a1).padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Icon(if (err) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                            AppText(msg, size = 14.sp, weight = FontWeight.Medium, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(session: PcSession, ctrl: Controller) {
    val p = LocalPalette.current
    val name by session.pcName.collectAsState()
    val conn by session.conn.collectAsState()
    val host by session.host.collectAsState()
    val latency by session.latency.collectAsState()
    val (label, color) = when (conn) {
        ConnState.ONLINE -> t("conn.online") to p.ok
        ConnState.CONNECTING -> t("conn.connecting") to p.warn
        ConnState.RECONNECTING -> t("conn.reconnecting") to p.warn
        ConnState.OFFLINE -> t("conn.offline") to p.bad
        ConnState.REMOVED -> t("conn.removed") to p.bad
    }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        LogoMark(38.dp, animate = conn == ConnState.ONLINE)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AppText(name, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(color, 7.dp, pulse = conn != ConnState.ONLINE && conn != ConnState.REMOVED)
                Spacer(Modifier.width(6.dp))
                Muted(label + (if (conn == ConnState.ONLINE) host?.let { " · $it" } ?: "" else ""), size = 12.sp, maxLines = 1)
            }
        }
        if (conn == ConnState.ONLINE && latency != null) Pill("${latency} ms", p.muted)
    }
}

@Composable
private fun Banners(ctrl: Controller, session: PcSession, onRescan: () -> Unit, onDiag: () -> Unit, onPcs: () -> Unit) {
    val p = LocalPalette.current
    val conn by session.conn.collectAsState()
    val problem by session.problem.collectAsState()
    val net by ctrl.net.state.collectAsState()
    val showNet = ctrl.netChanged && conn != ConnState.REMOVED
    val bad = conn == ConnState.OFFLINE || conn == ConnState.REMOVED || (conn == ConnState.RECONNECTING && problem != null)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AnimatedVisibility(showNet && !bad) {
            GlassCard(Modifier.fillMaxWidth(), accent = p.warn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Filled.SwapHoriz, null, tint = p.warn); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        AppText(t("conn.netchanged"), size = 14.sp, weight = FontWeight.Bold, color = p.warn)
                        Muted(when (net.kind) { NetKind.WIFI -> "Wi-Fi · ${net.ip}"; NetKind.ETHERNET -> "Ethernet · ${net.ip}"; NetKind.CELLULAR -> t("diag.cell"); NetKind.NONE -> t("diag.noneNet") }, size = 12.sp)
                    }
                    androidx.compose.material3.Icon(Icons.Filled.Close, null, tint = p.muted, modifier = Modifier.clickable { ctrl.netChanged = false })
                }
            }
        }
        AnimatedVisibility(bad) {
            val removed = conn == ConnState.REMOVED
            val kind = problem?.kind
            val title = when {
                removed -> t("conn.removed")
                kind == PairFailure.CERT -> t("err.cert")
                kind == PairFailure.NO_NET -> t("err.nonet")
                kind == PairFailure.CELLULAR -> t("err.cell")
                kind == PairFailure.DIFFERENT_SUBNET -> t("err.subnet")
                else -> t("conn.lost.title")
            }
            val desc = when {
                removed -> t("conn.removed.d")
                kind == PairFailure.CERT -> t("err.cert.d")
                kind == PairFailure.NO_NET -> t("err.nonet.d")
                kind == PairFailure.CELLULAR -> t("err.cell.d")
                kind == PairFailure.DIFFERENT_SUBNET -> t("err.subnet.d", net.ip ?: "—", session.pc.hosts.joinToString(", "))
                else -> t("conn.lost.d")
            }
            GlassCard(Modifier.fillMaxWidth(), accent = p.bad) {
                Row(verticalAlignment = Alignment.Top) {
                    androidx.compose.material3.Icon(Icons.Filled.WifiOff, null, tint = p.bad); Spacer(Modifier.width(10.dp))
                    Column {
                        AppText(title, size = 15.sp, weight = FontWeight.Bold, color = p.bad)
                        Spacer(Modifier.height(2.dp))
                        Muted(desc, size = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GradientButton(t("conn.rescan"), onRescan, icon = Icons.Filled.QrCodeScanner)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (!removed) TextLink(t("conn.retry")) { session.reconnectNow() }
                            TextLink(t("set.diag"), onDiag)
                            TextLink(t("conn.pcs"), onPcs)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    AppText(text, Modifier.clickable(onClick = onClick).padding(vertical = 4.dp), size = 13.sp, weight = FontWeight.SemiBold, color = LocalPalette.current.a2)
}
