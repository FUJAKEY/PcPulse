package app.pcpulse.mobile.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.*
import app.pcpulse.mobile.ui.theme.LocalPalette
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private data class Group(val name: String, val procs: List<Proc>) {
    val cpu get() = procs.sumOf { it.cpu }
    val gpu get() = if (procs.all { it.gpu == null }) null else procs.sumOf { it.gpu ?: 0.0 }
    val mem get() = procs.sumOf { it.mem }
}

fun apiMessage(e: Throwable): String = when {
    e is ApiError && e.code == "protected" -> tr(LocalLangHolder.lang, "tasks.protected")
    e is ApiError && e.code == "access_denied" -> tr(LocalLangHolder.lang, "tasks.denied")
    e is ApiError && e.code == "forbidden" -> tr(LocalLangHolder.lang, "tasks.noPerm")
    e is ApiError && e.status == 404 -> tr(LocalLangHolder.lang, "tasks.gone")
    else -> e.message ?: "error"
}

/** Language used for messages produced outside of composition. */
object LocalLangHolder { @Volatile var lang: String = "ru" }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(session: PcSession, contentPadding: PaddingValues) {
    val p = LocalPalette.current
    val procs by session.procs.collectAsState()
    val perms by session.perms.collectAsState()
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    DisposableEffect(session) { session.setWantProcs(true); onDispose { session.setWantProcs(false) } }

    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("cpu") }
    var asc by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf(true) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var selected by remember { mutableStateOf<Proc?>(null) }
    var confirm by remember { mutableStateOf<Pair<Proc, Boolean>?>(null) }

    val filtered = remember(procs, query) { if (query.isBlank()) procs else procs.filter { it.name.contains(query, true) || it.pid.toString() == query.trim() } }
    val groups = remember(filtered, sort, asc, group) {
        val gs = if (group) filtered.groupBy { it.name.lowercase() }.map { (_, v) -> Group(v.first().name, v) } else filtered.map { Group(it.name, listOf(it)) }
        val cmp: Comparator<Group> = when (sort) {
            "gpu" -> compareBy { it.gpu ?: -1.0 }
            "mem" -> compareBy { it.mem }
            "name" -> compareBy { it.name.lowercase() }
            "pid" -> compareBy { it.procs.minOf { p -> p.pid } }
            else -> compareBy { it.cpu }
        }
        gs.sortedWith(if (asc) cmp else cmp.reversed())
    }

    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(t("tasks.title"), Modifier.weight(1f), size = 24.sp, weight = FontWeight.Bold)
                Muted(t("tasks.count", procs.size), size = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            SearchField(query, { query = it })
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("cpu" to "tasks.sort.cpu", "gpu" to "tasks.sort.gpu", "mem" to "tasks.sort.mem", "name" to "tasks.sort.name", "pid" to "tasks.sort.pid").forEach { (id, key) ->
                        SortChip(t(key), sort == id, if (sort == id) asc else null) { if (sort == id) asc = !asc else { sort = id; asc = id == "name" || id == "pid" } }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(38.dp).clip(CircleShape).background(if (group) p.a1.copy(alpha = .25f) else p.card).border(1.dp, if (group) p.a1 else p.stroke, CircleShape).clickable { group = !group }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.AccountTree, t("tasks.group"), tint = if (group) p.a1 else p.muted, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                Muted("", Modifier.weight(1f))
                ColHead(t("tasks.sort.cpu")); ColHead(t("tasks.sort.gpu")); ColHead(t("tasks.sort.mem"), 70)
            }
        }
        if (procs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.a1) }
        } else if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.TopCenter) { Muted(t("tasks.empty"), size = 15.sp) }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 110.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                groups.forEach { g ->
                    val multi = g.procs.size > 1
                    val open = g.name.lowercase() in expanded
                    item(key = "g:" + g.name.lowercase() + g.procs.first().pid) {
                        ProcRow(g.name, if (multi) t("tasks.instances", g.procs.size) else "PID ${g.procs.first().pid}", g.cpu, g.gpu, g.mem, multi, open) {
                            if (multi) expanded = if (open) expanded - g.name.lowercase() else expanded + g.name.lowercase() else selected = g.procs.first()
                        }
                    }
                    if (multi && open) items(g.procs.sortedByDescending { it.cpu }, key = { "p:" + it.pid }) { pr ->
                        Box(Modifier.padding(start = 22.dp)) { ProcRow(g.name, "PID ${pr.pid}", pr.cpu, pr.gpu, pr.mem, false, false, small = true) { selected = pr } }
                    }
                }
            }
        }
    }

    selected?.let { pr ->
        ModalBottomSheet(onDismissRequest = { selected = null }, containerColor = p.bg2, contentColor = p.text, dragHandle = { BottomSheetDefaults.DragHandle(color = p.faint) }) {
            ProcSheet(session, pr, perms, onClose = { selected = null }, onKill = { tree -> confirm = pr to tree })
        }
    }
    confirm?.let { (pr, tree) ->
        AlertDialog(
            onDismissRequest = { confirm = null }, containerColor = p.bg2,
            title = { AppText(t("tasks.confirm", pr.name), size = 18.sp, weight = FontWeight.Bold) },
            text = { Muted(t("tasks.confirm.d") + if (tree) "\n" + t("tasks.endTree") else "", size = 14.sp) },
            confirmButton = {
                TextButton({
                    confirm = null; selected = null
                    scope.launch { try { session.client.procAction(pr.pid, "kill", tree); toast.show(tr(LocalLangHolder.lang, "tasks.done"), false) } catch (e: Exception) { toast.show(apiMessage(e), true) } }
                }) { AppText(t("tasks.end"), color = p.bad, weight = FontWeight.Bold) }
            },
            dismissButton = { TextButton({ confirm = null }) { AppText(t("cancel"), color = p.muted) } },
        )
    }
}

@Composable
private fun ColHead(text: String, w: Int = 52) {
    Box(Modifier.width(w.dp), contentAlignment = Alignment.CenterEnd) { Muted(text, size = 11.sp) }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    TextField(
        value, onChange, Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)), singleLine = true,
        placeholder = { Muted(t("tasks.search"), size = 14.sp) },
        leadingIcon = { Icon(Icons.Filled.Search, null, tint = p.muted) },
        trailingIcon = { if (value.isNotEmpty()) Icon(Icons.Filled.Close, null, tint = p.muted, modifier = Modifier.clickable { onChange("") }) },
        colors = TextFieldDefaults.colors(focusedContainerColor = p.card, unfocusedContainerColor = p.card, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.a1),
    )
}

@Composable
private fun SortChip(label: String, active: Boolean, asc: Boolean?, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.clip(CircleShape).background(if (active) p.a1.copy(alpha = .22f) else p.card).border(1.dp, if (active) p.a1 else p.stroke, CircleShape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(label, size = 13.sp, weight = FontWeight.SemiBold, color = if (active) p.text else p.muted)
        if (asc != null) Icon(if (asc) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, tint = p.a1, modifier = Modifier.size(14.dp).padding(start = 3.dp))
    }
}

private fun colorFor(name: String, p: app.pcpulse.mobile.ui.theme.Palette): Color {
    val cols = listOf(p.a1, p.a2, p.ok, p.warn, p.bad, Color(0xFF60A5FA), Color(0xFFF472B6), Color(0xFFA78BFA))
    return cols[(name.lowercase().hashCode() and 0x7fffffff) % cols.size]
}

@Composable
private fun ProcRow(name: String, sub: String, cpu: Double, gpu: Double?, mem: Double, group: Boolean, open: Boolean, small: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    val c = colorFor(name, p)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (small) p.track else p.card).border(1.dp, p.stroke, shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = if (small) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (small) 28.dp else 36.dp).clip(RoundedCornerShape(11.dp)).background(c.copy(alpha = .2f)), contentAlignment = Alignment.Center) {
            AppText(name.trim().firstOrNull()?.uppercase() ?: "?", size = if (small) 13.sp else 16.sp, weight = FontWeight.Bold, color = c)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(name.removeSuffix(".exe"), size = if (small) 13.sp else 14.sp, weight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f, false))
                if (group) Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = p.muted, modifier = Modifier.size(18.dp))
            }
            Muted(sub, size = 11.sp, maxLines = 1)
        }
        Box(Modifier.width(52.dp), contentAlignment = Alignment.CenterEnd) { AppText(fmtPct1(cpu), size = 13.sp, weight = FontWeight.SemiBold, color = if (cpu >= 25) heat(p, cpu * 3) else p.text) }
        Box(Modifier.width(52.dp), contentAlignment = Alignment.CenterEnd) { AppText(gpu?.let { fmtPct1(it) } ?: "—", size = 13.sp, weight = FontWeight.SemiBold, color = if (gpu != null && gpu >= 25) heat(p, gpu * 3) else if (gpu == null) p.faint else p.text) }
        Box(Modifier.width(70.dp), contentAlignment = Alignment.CenterEnd) { AppText(fmtMB(mem), size = 13.sp, weight = FontWeight.Medium, maxLines = 1) }
    }
}

private fun fmtPct1(v: Double) = if (v < 10) String.format("%.1f%%", v) else "${v.toInt()}%"

@Composable
private fun ProcSheet(session: PcSession, pr: Proc, perms: Perms, onClose: () -> Unit, onKill: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var detail by remember { mutableStateOf<ProcDetail?>(null) }
    var prio by remember { mutableStateOf(pr.prio?.lowercase()) }
    LaunchedEffect(pr.pid) { try { detail = session.client.procDetail(pr.pid); if (prio == null) prio = detail?.prio?.lowercase() } catch (_: Exception) {} }
    val live = session.procs.collectAsState().value.firstOrNull { it.pid == pr.pid } ?: pr
    fun act(action: String, level: String? = null) = scope.launch {
        try { session.client.procAction(pr.pid, action, level = level); toast.show(tr(LocalLangHolder.lang, "tasks.done"), false); if (level != null) prio = level } catch (e: Exception) { toast.show(apiMessage(e), true) }
    }
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val c = colorFor(pr.name, p)
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = .2f)), contentAlignment = Alignment.Center) { AppText(pr.name.firstOrNull()?.uppercase() ?: "?", size = 22.sp, weight = FontWeight.Bold, color = c) }
            Spacer(Modifier.width(14.dp))
            Column { AppText(pr.name, size = 19.sp, weight = FontWeight.Bold, maxLines = 1); Muted("PID ${pr.pid}", size = 13.sp) }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(t("tasks.sort.cpu"), fmtPct1(live.cpu), live.cpu, Modifier.weight(1f))
            StatTile(t("tasks.sort.gpu"), live.gpu?.let { fmtPct1(it) } ?: "—", live.gpu, Modifier.weight(1f))
            StatTile(t("tasks.sort.mem"), fmtMB(live.mem), null, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            live.vram?.let { StatRow(t("mon.vram"), fmtMB(it)) }
            StatRow(t("tasks.threads"), "${live.thr}")
            detail?.let { d ->
                if (d.ppid > 0) StatRow(t("tasks.parent"), "${d.ppid}")
                d.user?.takeIf { it.isNotBlank() }?.let { StatRow(t("tasks.user"), it) }
                if (d.started > 0) StatRow(t("tasks.started"), DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(d.started)))
                d.path?.takeIf { it.isNotBlank() }?.let { StatRow(t("tasks.path"), it) }
            }
        }
        if (perms.control) {
            Spacer(Modifier.height(14.dp))
            Muted(t("tasks.priority"), size = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("idle", "belownormal", "normal", "abovenormal", "high").forEach { lv ->
                    val on = prio == lv
                    Box(Modifier.clip(CircleShape).background(if (on) p.a1.copy(alpha = .25f) else p.card).border(1.dp, if (on) p.a1 else p.stroke, CircleShape).clickable { act("priority", lv) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        AppText(t("prio.$lv"), size = 13.sp, color = if (on) p.text else p.muted, weight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(t("tasks.suspend"), { act("suspend") }, Modifier.weight(1f), Icons.Filled.Pause)
                GhostButton(t("tasks.resume"), { act("resume") }, Modifier.weight(1f), Icons.Filled.PlayArrow)
            }
            Spacer(Modifier.height(10.dp))
            GradientButton(t("tasks.end"), { onKill(false) }, Modifier.fillMaxWidth(), Icons.Filled.Close, danger = true)
            Spacer(Modifier.height(8.dp))
            GhostButton(t("tasks.endTree"), { onKill(true) }, Modifier.fillMaxWidth(), Icons.Outlined.AccountTree, color = p.bad)
        } else {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.clip(RoundedCornerShape(14.dp)).background(p.warn.copy(alpha = .12f)).padding(12.dp)) { AppText(t("tasks.noPerm"), size = 13.sp, color = p.warn) }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, pct: Double?, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(p.card).border(1.dp, p.stroke, RoundedCornerShape(18.dp)).padding(12.dp)) {
        Muted(label, size = 11.sp)
        AppText(value, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
        if (pct != null) { Spacer(Modifier.height(6.dp)); LoadBar(pct * 2, height = 5.dp) }
    }
}
