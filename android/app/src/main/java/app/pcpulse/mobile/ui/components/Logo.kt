package app.pcpulse.mobile.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pcpulse.mobile.ui.theme.LocalPalette

@Composable
fun LogoMark(size: Dp = 64.dp, animate: Boolean = true) {
    val p = LocalPalette.current
    val prog by if (animate) rememberInfiniteTransition(label = "logo").animateFloat(0f, 1f, infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "lp") else androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(1f) }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .3f)).background(Brush.linearGradient(listOf(p.a1, p.a2)))) {
        Canvas(Modifier.size(size)) {
            val w = this.size.width; val h = this.size.height
            val path = Path().apply {
                moveTo(w * .16f, h * .55f); lineTo(w * .34f, h * .55f); lineTo(w * .42f, h * .30f); lineTo(w * .56f, h * .74f)
                lineTo(w * .64f, h * .47f); lineTo(w * .72f, h * .55f); lineTo(w * .84f, h * .55f)
            }
            drawPath(path, Color.White.copy(alpha = .30f), style = Stroke(w * .065f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val m = PathMeasure(); m.setPath(path, false)
            val seg = Path(); val len = m.length
            val end = (prog * len * 1.25f).coerceAtMost(len)
            val start = (end - len * .55f).coerceAtLeast(0f)
            m.getSegment(start, end, seg, true)
            drawPath(seg, Color.White, style = Stroke(w * .065f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
