package com.phantom.tube.core.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * App-wide appearance modes.
 *
 * DARK    -> the original NexTube mono-dark look.
 * DAY     -> clean light mode with crimson accent.
 * YOUTUBE -> full YouTube look (white canvas, #FF0000 red, neutral chips).
 */
enum class ThemeMode(val key: String) {
    DARK("dark"),
    DAY("day"),
    YOUTUBE("youtube");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: YOUTUBE
    }
}

/**
 * Semantic color set. Every visual token in Color.kt is derived from one instance,
 * so a mode switch only swaps the active palette.
 */
data class PhantomPalette(
    val isLight: Boolean,
    val canvas: Color,
    val statusBar: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val surfaceDeep: Color,
    val card: Color,
    val cardAlt: Color,
    val border: Color,
    val borderSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDeep: Color,
    val oneTapLink: Color,
    val amber: Color,
    val chipActiveBg: Color,
    val chipActiveText: Color,
    val chipText: Color,
    val placeholder: Color,
    val mutedControl: Color,
    val menuSurface: Color,
    val pillActive: Color,
    val pillBorder: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val dockBg: Color,
    val dockBgBottom: Color,
    val dockActive: Color,
    val dockShadow: Color,
    val sheetBgTop: Color,
    val sheetBgBottom: Color,
    val sheetScrim: Color,
    val progressTrack: Color,
    val dialogSurface: Color,
    val noticeBg: Color,
    val errorSurface: Color,
    val downloadRowBg: Color,
    val brandTextTop: Color,
    val brandTextMid: Color,
    val brandTextBottom: Color,
    val subscribeBg: Color,
    val subscribeText: Color,
    val subscribeActiveBg: Color,
    val subscribeActiveText: Color
)

/** Ink = the neutral overlay tone of the active mode (white on dark, black on light). */
fun PhantomPalette.ink(alpha: Float): Color =
    (if (isLight) Color.Black else Color.White).copy(alpha = alpha)

val DarkPalette = PhantomPalette(
    isLight = false,
    canvas = Color(0xFF0D0D0D),
    statusBar = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceAlt = Color(0xFF262629),
    surfaceDeep = Color(0xFF18181A),
    card = Color(0xFF1C1C1E),
    cardAlt = Color(0xFF262629),
    border = Color(0xFF2A2A2D),
    borderSoft = Color(0xFF2C2C2E),
    textPrimary = Color(0xFFF2F2F7),
    textSecondary = Color(0xFF8E8E93),
    textMuted = Color(0xFF636366),
    accent = Color(0xFFE53935),
    accentDeep = Color(0xFFB71C1C),
    oneTapLink = Color(0xFF4E9CFF),
    amber = Color(0xFFE5A93C),
    chipActiveBg = Color(0xFFF1F1F1),
    chipActiveText = Color(0xFF0F0F0F),
    chipText = Color(0xFFF1F1F1),
    placeholder = Color(0xFF181818),
    mutedControl = Color(0xFF272727),
    menuSurface = Color(0xFF212121),
    pillActive = Color(0xFF28282C),
    pillBorder = Color(0xFF3A3A3F),
    shimmerBase = Color(0xFF222226),
    shimmerHighlight = Color(0xFF38383E),
    dockBg = Color(0xCC131316),
    dockBgBottom = Color(0xE00E0E11),
    dockActive = Color(0xFFF2F2F7),
    dockShadow = Color(0x7A000000),
    sheetBgTop = Color(0xEB18181C),
    sheetBgBottom = Color(0xF6101013),
    sheetScrim = Color(0x9E000000),
    progressTrack = Color(0xFF26262B),
    dialogSurface = Color(0xFF141416),
    noticeBg = Color(0xEE1E1416),
    errorSurface = Color(0xFF261010),
    downloadRowBg = Color(0xFF261818),
    brandTextTop = Color(0xFFFFFFFF),
    brandTextMid = Color(0xFFE2E6F0),
    brandTextBottom = Color(0xFF9FA7BA),
    subscribeBg = Color(0xFFF2F2F7),
    subscribeText = Color(0xFF0D0D0D),
    subscribeActiveBg = Color(0xFF2C2C2E),
    subscribeActiveText = Color(0xFFF2F2F7)
)

val DayPalette = PhantomPalette(
    isLight = true,
    canvas = Color(0xFFFFFFFF),
    statusBar = Color(0xFFFFFFFF),
    surface = Color(0xFFF7F7F8),
    surfaceAlt = Color(0xFFEDEDEF),
    surfaceDeep = Color(0xFFF2F2F4),
    card = Color(0xFFFFFFFF),
    cardAlt = Color(0xFFF7F7F8),
    border = Color(0xFFE4E4E7),
    borderSoft = Color(0xFFEBEBEE),
    textPrimary = Color(0xFF141416),
    textSecondary = Color(0xFF5E5E66),
    textMuted = Color(0xFF8B8B93),
    accent = Color(0xFFD32F2F),
    accentDeep = Color(0xFFB71C1C),
    oneTapLink = Color(0xFF1F5FD0),
    amber = Color(0xFFB26A00),
    chipActiveBg = Color(0xFF1C1C1F),
    chipActiveText = Color(0xFFFFFFFF),
    chipText = Color(0xFF1C1C1F),
    placeholder = Color(0xFFECECEE),
    mutedControl = Color(0xFFF0F0F2),
    menuSurface = Color(0xFFFFFFFF),
    pillActive = Color(0xFFECECEE),
    pillBorder = Color(0xFFD8D8DC),
    shimmerBase = Color(0xFFEDEDEF),
    shimmerHighlight = Color(0xFFF8F8FA),
    dockBg = Color(0xF2FFFFFF),
    dockBgBottom = Color(0xFAF7F7F8),
    dockActive = Color(0xFF141416),
    dockShadow = Color(0x26000000),
    sheetBgTop = Color(0xFAFFFFFF),
    sheetBgBottom = Color(0xFFFFFFFF),
    sheetScrim = Color(0x66000000),
    progressTrack = Color(0xFFE1E1E5),
    dialogSurface = Color(0xFFFFFFFF),
    noticeBg = Color(0xFFFFF3F3),
    errorSurface = Color(0xFFFFEBEE),
    downloadRowBg = Color(0xFFFFF0F0),
    brandTextTop = Color(0xFF1C1C1F),
    brandTextMid = Color(0xFF3A3A42),
    brandTextBottom = Color(0xFF6B6B75),
    subscribeBg = Color(0xFFFF0000),
    subscribeText = Color(0xFFFFFFFF),
    subscribeActiveBg = Color(0xFF0F0F0F),
    subscribeActiveText = Color(0xFFFFFFFF)
)

val YouTubePalette = PhantomPalette(
    isLight = true,
    canvas = Color(0xFFFFFFFF),
    statusBar = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF2F2F2),
    surfaceDeep = Color(0xFFF9F9F9),
    card = Color(0xFFFFFFFF),
    cardAlt = Color(0xFFF2F2F2),
    border = Color(0xFFE5E5E5),
    borderSoft = Color(0xFFEFEFEF),
    textPrimary = Color(0xFF0F0F0F),
    textSecondary = Color(0xFF606060),
    textMuted = Color(0xFF909090),
    accent = Color(0xFFFF0000),
    accentDeep = Color(0xFFCC0000),
    oneTapLink = Color(0xFF065FD4),
    amber = Color(0xFFB26A00),
    chipActiveBg = Color(0xFF0F0F0F),
    chipActiveText = Color(0xFFFFFFFF),
    chipText = Color(0xFF0F0F0F),
    placeholder = Color(0xFFF2F2F2),
    mutedControl = Color(0xFFF2F2F2),
    menuSurface = Color(0xFFFFFFFF),
    pillActive = Color(0xFFF2F2F2),
    pillBorder = Color(0xFFD9D9D9),
    shimmerBase = Color(0xFFF0F0F0),
    shimmerHighlight = Color(0xFFFAFAFA),
    dockBg = Color(0xF2FFFFFF),
    dockBgBottom = Color(0xFAFFFFFF),
    dockActive = Color(0xFFFF0000),
    dockShadow = Color(0x26000000),
    sheetBgTop = Color(0xFAFFFFFF),
    sheetBgBottom = Color(0xFFFFFFFF),
    sheetScrim = Color(0x66000000),
    progressTrack = Color(0xFFE5E5E5),
    dialogSurface = Color(0xFFFFFFFF),
    noticeBg = Color(0xFFFFF3F3),
    errorSurface = Color(0xFFFFEBEE),
    downloadRowBg = Color(0xFFFFF0F0),
    brandTextTop = Color(0xFF0F0F0F),
    brandTextMid = Color(0xFF2A2A2A),
    brandTextBottom = Color(0xFF5A5A5A),
    subscribeBg = Color(0xFFFF0000),
    subscribeText = Color(0xFFFFFFFF),
    subscribeActiveBg = Color(0xFF0F0F0F),
    subscribeActiveText = Color(0xFFFFFFFF)
)

/** Global palette holder. Every token in Color.kt reads from this state. */
object PhantomThemeState {
    var mode: ThemeMode by mutableStateOf(ThemeMode.YOUTUBE)
        private set

    val palette: PhantomPalette
        get() = paletteFor(mode)

    fun set(newMode: ThemeMode) {
        if (mode != newMode) mode = newMode
    }

    fun paletteFor(target: ThemeMode): PhantomPalette = when (target) {
        ThemeMode.DARK -> DarkPalette
        ThemeMode.DAY -> DayPalette
        ThemeMode.YOUTUBE -> YouTubePalette
    }
}
