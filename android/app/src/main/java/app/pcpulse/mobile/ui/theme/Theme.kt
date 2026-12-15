package app.pcpulse.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

data class Palette(
    val id: String, val dark: Boolean,
    val bg: Color, val bg2: Color, val a1: Color, val a2: Color,
    val text: Color = Color(0xFFEEF1FF), val muted: Color = Color(0xFF9AA3C7), val faint: Color = Color(0xFF6B7499),
    val card: Color = Color(0x0EFFFFFF), val cardHi: Color = Color(0x16FFFFFF), val stroke: Color = Color(0x1AFFFFFF),
    val track: Color = Color(0x14FFFFFF),
    val ok: Color = Color(0xFF34D399), val warn: Color = Color(0xFFFBBF24), val bad: Color = Color(0xFFFB7185),
)

object Palettes {
    val aurora = Palette("aurora", true, Color(0xFF0A0E1F), Color(0xFF11173A), Color(0xFF7C5CFF), Color(0xFF22D3EE))
    val midnight = Palette("midnight", true, Color(0xFF070B16), Color(0xFF0D1630), Color(0xFF4F8CFF), Color(0xFF8AB4FF))
    val cyber = Palette("cyber", true, Color(0xFF0B0614), Color(0xFF1A0A2E), Color(0xFFFF2E97), Color(0xFF00F0FF))
    val emerald = Palette("emerald", true, Color(0xFF06110F), Color(0xFF0A2620), Color(0xFF10E0A0), Color(0xFFB6FF6B))
    val sunset = Palette("sunset", true, Color(0xFF150B12), Color(0xFF2A1020), Color(0xFFFF7A45), Color(0xFFFF3D81))
    val ocean = Palette("ocean", true, Color(0xFF041420), Color(0xFF06304A), Color(0xFF00B4FF), Color(0xFF00FFD0))
    val amoled = Palette("amoled", true, Color(0xFF000000), Color(0xFF06060C), Color(0xFF8B9CFF), Color(0xFF5EEAD4), card = Color(0x0BFFFFFF))
    val light = Palette(
        "light", false, Color(0xFFEEF1FB), Color(0xFFE0E6FB), Color(0xFF5B5BF5), Color(0xFF06B6D4),
        text = Color(0xFF161B3A), muted = Color(0xFF566090), faint = Color(0xFF8A93BB),
        card = Color(0xB8FFFFFF), cardHi = Color(0xF2FFFFFF), stroke = Color(0x1A1E285A), track = Color(0x171E285A),
        ok = Color(0xFF059669), warn = Color(0xFFD97706), bad = Color(0xFFE11D48),
    )
    val all = listOf(aurora, midnight, cyber, emerald, sunset, ocean, amoled, light)
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: aurora
}

val LocalPalette = compositionLocalOf { Palettes.aurora }

@Composable
fun PcPulseTheme(p: Palette, content: @Composable () -> Unit) {
    val scheme = if (p.dark) darkColorScheme(
        primary = p.a1, secondary = p.a2, background = p.bg, surface = p.bg2, onPrimary = Color.White,
        onBackground = p.text, onSurface = p.text, surfaceVariant = p.bg2, onSurfaceVariant = p.muted,
    ) else lightColorScheme(
        primary = p.a1, secondary = p.a2, background = p.bg, surface = p.bg2, onPrimary = Color.White,
        onBackground = p.text, onSurface = p.text, surfaceVariant = p.bg2, onSurfaceVariant = p.muted,
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
