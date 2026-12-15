package app.pcpulse.mobile.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.*
import app.pcpulse.mobile.ui.theme.LocalPalette
import kotlinx.coroutines.launch

@Composable
fun HardwareScreen(session: PcSession, contentPadding: PaddingValues) {
    val p = LocalPalette.current
    val hw by session.hw.collectAsState()
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(session) { if (session.hw.value == null) try { session.reloadHardware() } catch (_: Exception) {} }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, contentPadding.calculateTopPadding() + 4.dp, 16.dp, contentPadding.calculateBottomPadding() + 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(t("hw.title"), Modifier.weight(1f), size = 24.sp, weight = FontWeight.Bold)
                if (refreshing) CircularProgressIndicator(Modifier.size(22.dp), color = p.a1, strokeWidth = 2.dp)
                else GhostButton(t("hw.refreshBtn"), { refreshing = true; scope.launch { try { session.reloadHardware() } catch (_: Exception) {}; refreshing = false } }, icon = Icons.Outlined.Refresh)
            }
        }
        val h = hw
        if (h == null) { item { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.a1) } }; return@LazyColumn }
        item { CpuInfo(h.cpu) }
        items(h.gpus.size) { GpuInfo(h.gpus[it]) }
        item { RamInfo(h.ram) }
        if (h.disks.isNotEmpty()) item { DiskInfo(h.disks) }
        items(h.monitors.size) { MonitorInfo(h.monitors[it], it, h.monitors.size) }
        item { SystemInfo(h.os, h.board) }
    }
}

@Composable
private fun Head(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String?, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, size = 40.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AppText(title.uppercase(), size = 11.sp, weight = FontWeight.SemiBold, color = LocalPalette.current.muted, letterSpacing = 1.sp)
            if (sub != null) AppText(sub, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 2)
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Row2(k: String, v: String?) { if (!v.isNullOrBlank()) StatRow(k, v) }

@Composable
private fun CpuInfo(c: HwCpu) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        Head(Icons.Outlined.Memory, t("hw.cpu"), c.name?.replace(Regex("\\s+"), " "), p.a1)
        Row2(t("hw.mfg"), c.manufacturer)
        Row2(t("hw.cores"), c.cores?.toString())
        Row2(t("hw.threads"), c.threads?.toString())
        Row2(t("hw.maxfreq"), c.maxMhz?.let { fmtMhz(it) })
        if (c.l2KB != null || c.l3KB != null) Row2(t("hw.cache"), "${fmtKB(c.l2KB)} / ${fmtKB(c.l3KB)}")
        Row2(t("hw.socket"), c.socket)
        c.virtualization?.let { Row2(t("hw.virt"), if (it) t("on") else t("off")) }
    }
}

private fun fmtKB(kb: Double?): String = when { kb == null -> "—"; kb >= 1024 -> "${(kb / 1024).let { if (it % 1.0 == 0.0) it.toInt().toString() else String.format("%.1f", it) }} MB"; else -> "${kb.toInt()} KB" }

@Composable
private fun GpuInfo(g: HwGpu) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        Head(Icons.Outlined.Videocam, t("hw.gpu"), g.name, p.a2)
        Row2(t("hw.vram"), g.vramMB?.let { fmtMB(it) })
        Row2(t("hw.driver"), listOfNotNull(g.driver, g.driverDate).joinToString(" · "))
    }
}

@Composable
private fun RamInfo(r: HwRam) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        Head(Icons.Outlined.SdStorage, t("hw.ram"), r.totalGB?.let { "${it.toInt()} GB" }, p.ok)
        if (r.slots != null) Row2(t("hw.slots"), "${r.used ?: r.modules.size} / ${r.slots}")
        r.modules.forEachIndexed { i, m ->
            Divider(Modifier.padding(vertical = 8.dp))
            AppText("${m.slot ?: "#${i + 1}"} · ${m.capGB?.let { "${it.toInt()} GB" } ?: ""}", size = 14.sp, weight = FontWeight.SemiBold)
            Row2(t("hw.type"), listOfNotNull(m.type, m.form).joinToString(" "))
            Row2(t("hw.speed"), m.mhz?.let { "${it.toInt()} MHz" })
            Row2(t("hw.mfg"), m.manufacturer)
            Row2(t("hw.part"), m.part)
        }
    }
}

@Composable
private fun DiskInfo(d: List<HwDisk>) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        Head(Icons.Outlined.Storage, t("hw.disks"), null, p.warn)
        d.forEachIndexed { i, x ->
            if (i > 0) Divider(Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(x.model ?: "Disk", Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold, maxLines = 2)
                x.media?.let { Pill(it, p.a1) }
            }
            Row2(t("hw.size"), x.sizeGB?.let { fmtGB(it) })
            Row2(t("hw.type"), listOfNotNull(x.bus, x.rpm?.let { "$it RPM" }).joinToString(" · "))
            x.health?.let { h ->
                val (txt, col) = when (h.lowercase()) { "healthy", "ok" -> t("hw.healthy") to p.ok; "warning" -> t("hw.warning") to p.warn; else -> h to p.bad }
                StatRow(t("hw.health"), txt, valueColor = col)
            }
            Row2("Firmware", x.firmware)
        }
    }
}

@Composable
private fun MonitorInfo(m: HwMonitor, idx: Int, total: Int) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        Head(Icons.Outlined.DesktopWindows, t("hw.monitors") + if (total > 1) " ${idx + 1}" else "", m.name, p.a1)
        // little proportional preview of the screen
        val cur = m.current ?: m.native
        if (cur != null && cur.w > 0 && cur.h > 0) {
            val ratio = cur.w.toFloat() / cur.h
            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.height(86.dp).aspectRatio(ratio).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(p.a1.copy(alpha = .55f), p.a2.copy(alpha = .55f)))).border(2.dp, p.stroke, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    AppText("${cur.w}×${cur.h}", size = 12.sp, weight = FontWeight.Bold, color = Color.White)
                }
            }
        }
        Row2(t("hw.mfg"), m.manufacturer)
        m.current?.let { c -> Row2(t("hw.res"), "${c.w}×${c.h}" + if (c.primary) " · " + t("hw.primary") else ""); if (c.hz > 0) Row2(t("hw.refresh"), "${c.hz.toInt()} Hz") }
        m.native?.takeIf { it.w > 0 }?.let { Row2(t("hw.native"), "${it.w}×${it.h}" + if (it.hz > 0) " @ ${it.hz.toInt()} Hz" else "") }
        m.diagonalIn?.takeIf { it > 0 }?.let { Row2(t("hw.diag"), String.format("%.1f\"", it) + (m.widthCm?.let { w -> " (${w}×${m.heightCm} cm)" } ?: "")) }
        m.aspect?.let { Row2("Aspect", it) }
        if (m.minHz != null && m.maxHz != null && m.maxHz > 0) Row2(t("hw.range"), "${m.minHz}–${m.maxHz} Hz")
        m.bitDepth?.takeIf { it > 0 }?.let { Row2(t("hw.depth"), "$it ${t("hw.bits")}") }
        m.hdr?.let { Row2(t("hw.hdr"), if (it) t("yes") else t("no")) }
        if (m.year != null && m.year > 0) Row2(t("hw.made"), "${m.year}" + (m.week?.takeIf { it > 0 }?.let { " · $it ${t("hw.week")}" } ?: ""))
        Row2(t("hw.serial"), m.serial?.takeIf { it != "0" })
    }
}

@Composable
private fun SystemInfo(os: HwOs, b: HwBoard) {
    val p = LocalPalette.current
    GlassCard(Modifier.fillMaxWidth()) {
        Head(Icons.Outlined.Info, t("hw.system"), os.caption, p.a2)
        Row2("Version", listOfNotNull(os.version, os.arch).joinToString(" · "))
        Row2(t("hw.build"), os.build)
        Row2("Host", os.host)
        Row2(t("hw.installed"), os.installDate)
        if (!b.product.isNullOrBlank()) { Divider(Modifier.padding(vertical = 8.dp)); Row2(t("hw.board"), listOfNotNull(b.manufacturer, b.product).joinToString(" ")) }
        if (!b.biosVersion.isNullOrBlank()) Row2(t("hw.bios"), listOfNotNull(b.biosVendor, b.biosVersion, b.biosDate).joinToString(" · "))
        if (!b.systemModel.isNullOrBlank()) Row2("Model", listOfNotNull(b.systemManufacturer, b.systemModel).joinToString(" "))
    }
}
