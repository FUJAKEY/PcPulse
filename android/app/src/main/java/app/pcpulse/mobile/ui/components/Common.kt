package app.pcpulse.mobile.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import app.pcpulse.mobile.ui.theme.LocalPalette
import kotlin.math.max
import kotlin.math.min

@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.bg, p.bg2.copy(alpha = if (p.dark) 1f else 0.6f), p.bg)))
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(p.a1.copy(alpha = if (p.dark) .30f else .18f), Color.Transparent), center = Offset(size.width * .95f, -size.height * .02f), radius = size.width * 1.1f))
                drawRect(Brush.radialGradient(listOf(p.a2.copy(alpha = if (p.dark) .20f else .14f), Color.Transparent), center = Offset(-size.width * .05f, size.height * .75f), radius = size.width * 1.0f))
            },
        content = content,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, accent: Color? = null,
    padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    var m = modifier
        .clip(shape)
        .background(Brush.linearGradient(listOf(p.cardHi, p.card)))
        .border(1.dp, Brush.linearGradient(listOf((accent ?: p.stroke).copy(alpha = if (accent != null) .55f else 1f), p.stroke)), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun AppText(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 14.sp, weight: FontWeight = FontWeight.Normal,
    color: Color = LocalPalette.current.text, mono: Boolean = false, maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified, letterSpacing: TextUnit = TextUnit.Unspecified,
) = Text(
    text, modifier, color = color, fontSize = size, fontWeight = weight, maxLines = maxLines, textAlign = align,
    overflow = TextOverflow.Ellipsis, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default, lineHeight = lineHeight, letterSpacing = letterSpacing,
)

@Composable fun Muted(text: String, modifier: Modifier = Modifier, size: TextUnit = 12.sp, maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    AppText(text, modifier, size, color = LocalPalette.current.muted, maxLines = maxLines, align = align)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AppText(text.uppercase(), size = 12.sp, weight = FontWeight.SemiBold, color = LocalPalette.current.muted, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

fun heat(p: app.pcpulse.mobile.ui.theme.Palette, pct: Double): Color = when {
    pct >= 90 -> p.bad
    pct >= 70 -> p.warn
    else -> p.ok
}

fun tempHeat(p: app.pcpulse.mobile.ui.theme.Palette, c: Double): Color = when {
    c >= 85 -> p.bad
    c >= 70 -> p.warn
    else -> p.ok
}

@Composable
fun Gauge(
    value: Double?, modifier: Modifier = Modifier, size: Dp = 120.dp, stroke: Dp = 12.dp,
    bigText: String, subText: String? = null, brush: List<Color>? = null,
) {
    val p = LocalPalette.current
    val target = ((value ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat()
    val anim by animateFloatAsState(target, tween(700, easing = FastOutSlowInEasing), label = "gauge")
    val colors = brush ?: listOf(p.a1, p.a2)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val d = min(this.size.width, this.size.height) - sw
            val tl = Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
            drawArc(p.track, 135f, 270f, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            if (anim > 0.002f) {
                drawArc(
                    Brush.sweepGradient(listOf(colors.first(), colors.last(), colors.first()), center = center),
                    135f, 270f * anim, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AppText(bigText, size = (size.value / 4.2f).sp, weight = FontWeight.Bold)
            if (subText != null) Muted(subText, size = (size.value / 9.5f).coerceAtLeast(10f).sp)
        }
    }
}

@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier, color: Color = LocalPalette.current.a1, max: Double? = 100.0, height: Dp = 46.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (values.size < 2) {
            drawLine(color.copy(alpha = .25f), Offset(0f, size.height - 2), Offset(size.width, size.height - 2), 2f)
            return@Canvas
        }
        val data = values.takeLast(150)
        val top = max ?: max(data.maxOrNull() ?: 1.0, 1.0)
        val lo = if (max == null) 0.0 else 0.0
        val n = data.size
        fun pt(i: Int): Offset {
            val x = size.width * i / (n - 1)
            val y = size.height - ((data[i] - lo) / (top - lo)).coerceIn(0.0, 1.0).toFloat() * (size.height - 4f) - 2f
            return Offset(x, y)
        }
        val line = Path().apply {
            moveTo(pt(0).x, pt(0).y)
            for (i in 1 until n) {
                val a = pt(i - 1); val b = pt(i); val mx = (a.x + b.x) / 2
                cubicTo(mx, a.y, mx, b.y, b.x, b.y)
            }
        }
        val fill = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = .35f), Color.Transparent)))
        drawPath(line, color, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val last = pt(n - 1)
        drawCircle(color, 4.5f, last)
        drawCircle(color.copy(alpha = .25f), 9f, last)
    }
}

@Composable
fun LoadBar(pct: Double?, modifier: Modifier = Modifier, color: Color? = null, height: Dp = 8.dp) {
    val p = LocalPalette.current
    val v by animateFloatAsState(((pct ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat(), tween(500), label = "bar")
    val c = color ?: heat(p, pct ?: 0.0)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(p.track)) {
        Box(Modifier.fillMaxWidth(v).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(c.copy(alpha = .7f), c))))
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier.clip(CircleShape).background(if (filled) color else color.copy(alpha = .16f)).padding(horizontal = 10.dp, vertical = 4.dp),
    ) { AppText(text, size = 11.sp, weight = FontWeight.SemiBold, color = if (filled) Color.White else color, maxLines = 1) }
}

@Composable
fun StatRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = LocalPalette.current.text) {
    Row(modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Muted(label, Modifier.weight(1f), size = 13.sp)
        AppText(value, size = 13.sp, weight = FontWeight.Medium, color = valueColor, maxLines = 2, align = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.stroke))
}

@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, danger: Boolean = false) {
    val p = LocalPalette.current
    val colors = if (danger) listOf(p.bad, p.bad.copy(alpha = .75f)) else listOf(p.a1, p.a2)
    Row(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(if (enabled) colors else listOf(p.track, p.track)))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        AppText(text, size = 15.sp, weight = FontWeight.SemiBold, color = if (enabled) Color.White else p.faint, maxLines = 1)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = LocalPalette.current.text, compact: Boolean = false) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.clip(shape).background(p.card).border(1.dp, p.stroke, shape).clickable(onClick = onClick).padding(horizontal = if (compact) 8.dp else 18.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(if (compact) 18.dp else 19.dp)); if (text.isNotEmpty()) Spacer(Modifier.width(if (compact) 6.dp else 8.dp)) }
        if (text.isNotEmpty()) AppText(text, size = if (compact) 13.sp else 14.sp, weight = FontWeight.Medium, color = color, maxLines = 1)
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(size / 3)).background(tint.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * .55f))
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            AppText(title, size = 15.sp)
            if (subtitle != null) Muted(subtitle, size = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        val bg by animateColorAsState(if (checked) p.a1 else p.track, label = "sw")
        val off by animateDpAsState(if (checked) 22.dp else 2.dp, label = "swo")
        Box(Modifier.size(width = 48.dp, height = 28.dp).clip(CircleShape).background(bg)) {
            Box(Modifier.padding(top = 2.dp).offset(x = off).size(24.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
fun SegmentedRow(options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(p.track).padding(3.dp)) {
        options.forEach { (id, label) ->
            val on = id == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                    .background(if (on) Brush.linearGradient(listOf(p.a1, p.a2)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { onSelect(id) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { AppText(label, size = 13.sp, weight = FontWeight.SemiBold, color = if (on) Color.White else p.muted, maxLines = 1) }
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp, pulse: Boolean = false) {
    val a by if (pulse) rememberInfiniteTransition(label = "dot").animateFloat(1f, .35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "d") else remember { mutableStateOf(1f) }
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = a)))
}

fun fmtTemp(c: Double?, f: Boolean): String = when {
    c == null -> "—"
    f -> "${(c * 9 / 5 + 32).toInt()}°F"
    else -> "${c.toInt()}°C"
}
fun fmtPct(v: Double?): String = if (v == null) "—" else "${v.toInt()}%"
fun fmtMhz(v: Double?): String = when {
    v == null -> "—"
    v >= 1000 -> String.format("%.2f GHz", v / 1000)
    else -> "${v.toInt()} MHz"
}
fun fmtMhzShort(v: Double?): String = if (v == null) "— MHz" else "${v.toInt()} MHz"
fun fmtMB(mb: Double?): String = when {
    mb == null -> "—"
    mb >= 1024 -> String.format("%.1f GB", mb / 1024)
    else -> "${mb.toInt()} MB"
}
fun fmtGB(gb: Double?): String = when {
    gb == null -> "—"
    gb >= 1000 -> String.format("%.2f TB", gb / 1024)
    else -> String.format("%.0f GB", gb)
}
fun fmtRate(kbs: Double): String = if (kbs >= 1024) String.format("%.1f MB/s", kbs / 1024) else String.format("%.0f KB/s", kbs)
fun fmtUptime(sec: Long, d: String = "d", h: String = "h", m: String = "m"): String {
    val dd = sec / 86400; val hh = (sec % 86400) / 3600; val mm = (sec % 3600) / 60
    return if (dd > 0) "$dd$d $hh$h" else if (hh > 0) "$hh$h $mm$m" else "$mm$m"
}
