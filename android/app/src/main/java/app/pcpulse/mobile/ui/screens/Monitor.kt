package app.pcpulse.mobile.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.*
import app.pcpulse.mobile.ui.theme.LocalPalette

@Composable
fun MonitorScreen(session: PcSession, store: Store, contentPadding: PaddingValues) {
    val p = LocalPalette.current
    val m by session.metrics.collectAsState()
    val hist by session.history.collectAsState()
    val name by session.pcName.collectAsState()
    val f = store.fahrenheit
    val list = rememberLazyListState()
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 4.dp, bottom = contentPadding.calculateBottomPadding() + 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (m == null) {
            item { SkeletonCards() }
            return@LazyColumn
        }
        val mm = m!!
        item { CpuCard(mm, hist, f) }
        items(mm.gpus.size) { GpuCard(mm.gpus[it], hist, f, single = mm.gpus.size == 1) }
        item { RamCard(mm.ram, hist) }
        if (mm.disks.isNotEmpty()) item { DisksCard(mm, f) }
        item { NetCard(mm.net, hist) }
        mm.board?.let { b -> if (b.fans.isNotEmpty() || b.temps.isNotEmpty()) item { BoardCard(b, f) } }
        mm.battery?.let { b -> if (b.pct != null) item { BatteryCard(b) } }
        item {
            Muted(t("mon.uptime") + ": " + fmtUptime(mm.uptime, "д", "ч", "м").let { if (store.resolvedLang() == "en") fmtUptime(mm.uptime) else it }, Modifier.fillMaxWidth().padding(top = 4.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun SkeletonCards() {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(3) { GlassCard(Modifier.fillMaxWidth().height(170.dp)) { Box(Modifier.fillMaxSize()) { androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = p.a1, strokeWidth = 3.dp) } } }
    }
}

@Composable
private fun CardHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String?, tint: Color, trailing: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AppText(title, size = 13.sp, weight = FontWeight.SemiBold, color = LocalPalette.current.muted, letterSpacing = 0.8.sp)
            if (subtitle != null) AppText(subtitle, size = 14.sp, weight = FontWeight.Medium, maxLines = 1)
        }
        trailing?.invoke()
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier, color: Color = LocalPalette.current.text) {
    Column(modifier) {
        Muted(label, size = 11.sp, maxLines = 1)
        AppText(value, size = 17.sp, weight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
private fun CpuCard(m: Metrics, h: History, f: Boolean) {
    val p = LocalPalette.current
    var cores by remember { mutableStateOf(false) }
    val c = m.cpu
    GlassCard(Modifier.fillMaxWidth(), accent = heat(p, c.load)) {
        CardHeader(Icons.Outlined.Memory, t("mon.cpu"), c.name?.replace(Regex("\\s+"), " "), p.a1) {
            Pill("${c.logical}T", p.muted)
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gauge(c.load, size = 124.dp, bigText = fmtPct(c.load), subText = t("mon.load"), brush = listOf(p.a1, p.a2))
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric(t("mon.freq"), fmtMhz(c.mhz))
                Row {
                    Metric(t("mon.temp"), (if (c.tempApprox) "≈ " else "") + fmtTemp(c.tempC, f), Modifier.weight(1f), color = c.tempC?.let { tempHeat(p, it) } ?: p.faint)
                    Metric(t("mon.power"), c.powerW?.let { "${it.toInt()} W" } ?: "—", Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Sparkline(h.cpu, color = p.a1)
        Muted(t("mon.history"), Modifier.align(Alignment.End), size = 10.sp)
        val hint = when {
            c.tempApprox -> t("mon.approx") + if (m.sensors.driver) "" else " " + t("mon.nodriver")
            c.tempC != null -> null
            !m.sensors.admin -> t("mon.nocputemp")
            !m.sensors.driver -> t("mon.nodriver")
            else -> t("mon.nosensor")
        }
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(p.warn.copy(alpha = .12f)).padding(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.Info, null, tint = p.warn, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
                AppText(hint, size = 12.sp, color = p.warn)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Metric(t("mon.procs"), "${c.processes}", Modifier.weight(1f)); Metric(t("mon.threads"), "${c.threads}", Modifier.weight(1f))
            Metric(t("hw.cores"), "${c.physical}/${c.logical}", Modifier.weight(1f))
        }
        if (c.cores.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { cores = !cores }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppText(if (cores) t("mon.collapse") else t("mon.expand"), Modifier.weight(1f), size = 13.sp, color = p.a2, weight = FontWeight.SemiBold)
                Icon(if (cores) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = p.a2)
            }
            AnimatedVisibility(cores) { CoreGrid(c.cores, f) }
        }
    }
}

@Composable
private fun CoreGrid(cores: List<Core>, f: Boolean) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cores.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { i, c ->
                    val idx = row * 2 + i
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(p.track).padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Row {
                            Muted("#$idx", Modifier.weight(1f), size = 11.sp)
                            AppText(fmtPct(c.load), size = 11.sp, weight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(4.dp))
                        LoadBar(c.load, height = 5.dp)
                        if (c.mhz != null) Muted(fmtMhz(c.mhz) + (c.tempC?.let { " · " + fmtTemp(it, f) } ?: ""), size = 10.sp, maxLines = 1)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GpuCard(g: Gpu, h: History, f: Boolean, single: Boolean) {
    val p = LocalPalette.current
    val col = if (g.vendor?.contains("nvidia", true) == true) Color(0xFF76B900) else if (g.vendor?.contains("amd", true) == true || g.name.contains("radeon", true)) Color(0xFFED1C24) else p.a2
    GlassCard(Modifier.fillMaxWidth(), accent = g.load?.let { heat(p, it) }) {
        val noSensors = g.integrated && g.tempC == null && g.coreMhz == null
        CardHeader(Icons.Outlined.Videocam, t("mon.gpu") + if (g.integrated) " · iGPU" else "", g.name, p.a2)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gauge(g.load, size = 124.dp, bigText = fmtPct(g.load), subText = t("mon.load"), brush = listOf(p.a2, p.a1))
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (noSensors) {
                    g.powerW?.let { Metric(t("mon.power"), "${it.toInt()} W") }
                    g.sharedUsedMB?.let { Metric(t("mon.shared"), fmtMB(it)) }
                    Muted(t("mon.igpu"), size = 11.sp)
                } else {
                    Metric(t("mon.freq"), fmtMhz(g.coreMhz))
                    Row {
                        Metric(t("mon.temp"), fmtTemp(g.tempC, f), Modifier.weight(1f), color = g.tempC?.let { tempHeat(p, it) } ?: p.faint)
                        Metric(t("mon.power"), g.powerW?.let { "${it.toInt()} W" } ?: "—", Modifier.weight(1f))
                    }
                }
            }
        }
        if (single) { Spacer(Modifier.height(10.dp)); Sparkline(h.gpu, color = p.a2) }
        if (g.vramTotalMB != null && g.vramTotalMB > 0 && g.vramUsedMB != null) {
            Spacer(Modifier.height(12.dp))
            Row { Muted(t("mon.vram"), Modifier.weight(1f), size = 12.sp); AppText("${fmtMB(g.vramUsedMB)} / ${fmtMB(g.vramTotalMB)}", size = 12.sp, weight = FontWeight.Medium) }
            Spacer(Modifier.height(6.dp))
            LoadBar(g.vramUsedMB / g.vramTotalMB * 100, color = p.a2)
        }
        val extra = buildList {
            g.memMhz?.let { add(t("mon.memclock") to fmtMhz(it)) }
            g.hotspotC?.let { add(t("mon.hotspot") to fmtTemp(it, f)) }
            g.memTempC?.let { add("VRAM " + t("mon.temp").lowercase() to fmtTemp(it, f)) }
            (g.fanRpm?.let { "${it.toInt()} RPM" } ?: g.fanPct?.let { "${it.toInt()}%" })?.let { add(t("mon.fan") to it) }
            g.voltage?.let { add("V" to String.format("%.3f V", it)) }
        }
        if (extra.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            extra.chunked(2).forEach { r ->
                Row { r.forEach { (k, v) -> Metric(k, v, Modifier.weight(1f).padding(vertical = 3.dp)) }; if (r.size == 1) Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RamCard(r: Ram, h: History) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth(), accent = heat(p, r.pct)) {
        CardHeader(Icons.Outlined.SdStorage, t("mon.ram"), "${fmtMB(r.usedMB)} / ${fmtMB(r.totalMB)}", p.ok)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Gauge(r.pct, size = 110.dp, stroke = 11.dp, bigText = fmtPct(r.pct), subText = t("mon.used"), brush = listOf(p.ok, p.a2))
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(t("mon.free"), fmtMB(r.availMB))
                if (r.swapTotalMB > 0) Metric(t("mon.swap"), "${fmtMB(r.swapUsedMB)} / ${fmtMB(r.swapTotalMB)}")
                if ((r.cachedMB ?: 0.0) > 0) Metric("Cache", fmtMB(r.cachedMB))
            }
        }
        Spacer(Modifier.height(10.dp))
        Sparkline(h.ram, color = p.ok)
    }
}

@Composable
private fun DisksCard(m: Metrics, f: Boolean) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(Icons.Outlined.Storage, t("mon.disks"), null, p.warn)
        m.disks.forEachIndexed { i, d ->
            if (i > 0) Divider(Modifier.padding(vertical = 10.dp)) else Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(d.name + (d.fs?.let { " ($it)" } ?: ""), Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
                d.tempC?.let { Pill(fmtTemp(it, f), tempHeat(p, it)) }
            }
            Spacer(Modifier.height(6.dp))
            LoadBar(d.pct, color = if (d.pct > 90) p.bad else p.a1)
            Spacer(Modifier.height(5.dp))
            Row {
                Muted("${fmtGB(d.usedGB)} / ${fmtGB(d.totalGB)}", Modifier.weight(1f), size = 12.sp)
                Muted("↓ ${String.format("%.1f", d.readMBs)}  ↑ ${String.format("%.1f", d.writeMBs)} MB/s", size = 12.sp)
            }
        }
        if (m.storage.isNotEmpty()) {
            Divider(Modifier.padding(vertical = 10.dp))
            m.storage.forEach { s ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.DeviceThermostat, null, tint = p.muted, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
                    AppText(s.name, Modifier.weight(1f), size = 13.sp, maxLines = 1)
                    s.lifeLeftPct?.let { Pill("${it.toInt()}% life", if (it < 20) p.bad else p.ok); Spacer(Modifier.width(6.dp)) }
                    s.tempC?.let { Pill(fmtTemp(it, f), tempHeat(p, it)) }
                }
            }
        }
    }
}

@Composable
private fun NetCard(n: Net, h: History) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(Icons.Outlined.SwapVert, t("mon.net"), n.iface?.let { it + (n.ip?.let { ip -> " · $ip" } ?: "") }, p.a1)
        Spacer(Modifier.height(12.dp))
        Row {
            Column(Modifier.weight(1f)) { Muted("↓ " + t("mon.down"), size = 11.sp); AppText(fmtRate(n.downKBs), size = 18.sp, weight = FontWeight.Bold, color = p.ok); Sparkline(h.down, color = p.ok, max = null, height = 34.dp) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Muted("↑ " + t("mon.up"), size = 11.sp); AppText(fmtRate(n.upKBs), size = 18.sp, weight = FontWeight.Bold, color = p.a1); Sparkline(h.up, color = p.a1, max = null, height = 34.dp) }
        }
    }
}

@Composable
private fun BoardCard(b: Board, f: Boolean) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(Icons.Outlined.Air, t("mon.sensors"), b.name, p.a2)
        Spacer(Modifier.height(8.dp))
        b.fans.filter { it.rpm > 0 }.forEach { StatRow(it.n, "${it.rpm.toInt()} RPM") }
        b.temps.forEach { StatRow(it.n, fmtTemp(it.c, f), valueColor = tempHeat(p, it.c)) }
    }
}

@Composable
private fun BatteryCard(b: Battery) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(if (b.charging == true) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryFull, t("mon.battery"), fmtPct(b.pct) + if (b.charging == true) " · " + t("mon.charging") else "", p.ok)
        Spacer(Modifier.height(10.dp))
        val pct = b.pct ?: 0.0
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(p.track)) {
            Box(Modifier.fillMaxWidth((pct / 100).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(if (pct < 20) p.bad else p.ok))
        }
        b.rateW?.let { StatRow(t("mon.power"), "${it.toInt()} W") }
        b.remainingMin?.let { StatRow("⏱", "${(it / 60).toInt()}h ${(it % 60).toInt()}m") }
    }
}
