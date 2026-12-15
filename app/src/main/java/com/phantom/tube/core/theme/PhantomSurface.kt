package com.phantom.tube.core.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Brushes are getters so they pick up the active ThemeMode on every use.
private val DefaultBorderColor: Color get() = HairlineBorder

private val MiniGlassBgBrush: Brush get() = Brush.verticalGradient(
    colors = listOf(BubbleDockBg, BubbleDockBgBottom)
)
private val MiniGlassBorderBrush: Brush get() = Brush.verticalGradient(
    colors = listOf(BubbleDockTopHighlight, BubbleDockEdgeHighlight, BubbleDockBottomRim)
)
private val MiniGlassSheenBrush: Brush get() = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to BubbleDockInnerSheen,
        0.48f to Color.Transparent
    )
)

private val SheetGlassBgBrush: Brush get() = Brush.verticalGradient(
    colors = listOf(GlassSheetBgTop, GlassSheetBgBottom)
)
private val SheetGlassBorderBrush: Brush get() = Brush.verticalGradient(
    colors = listOf(GlassSheetTopRim, GlassSheetEdgeRim, GlassSheetBottomRim)
)
private val SheetGlassSheenBrush: Brush get() = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to GlassSheetInnerSheen,
        0.22f to Color.Transparent
    )
)

fun Modifier.phantomSurface(
    shape: Shape = RoundedCornerShape(12.dp),
    borderWidth: Dp = 1.dp,
    tintColor: Color = YouTubeSurface,
    surfaceAlpha: Float = 0.95f,
    accentGlow: Color? = null
): Modifier = this
    .clip(shape)
    .background(
        color = tintColor.copy(alpha = surfaceAlpha),
        shape = shape
    )
    .border(
        width = borderWidth,
        color = accentGlow?.copy(alpha = 0.45f) ?: DefaultBorderColor,
        shape = shape
    )

fun Modifier.phantomGlassSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    shadowElevation: Dp = 12.dp,
    borderWidth: Dp = 0.85.dp
): Modifier = this
    .shadow(
        elevation = shadowElevation,
        shape = shape,
        ambientColor = BubbleDockAmbientShadow,
        spotColor = BubbleDockAmbientShadow
    )
    .clip(shape)
    .background(brush = MiniGlassBgBrush, shape = shape)
    .drawBehind {
        drawRect(brush = MiniGlassSheenBrush)
    }
    .border(
        width = borderWidth,
        brush = MiniGlassBorderBrush,
        shape = shape
    )

private val PlayerChromeBgBrush: Brush get() = Brush.verticalGradient(
    colors = listOf(PlayerChromeGlassBgTop, PlayerChromeGlassBgBottom)
)

/**
 * Glass pill that always stays dark, for use on top of the video viewport.
 * Unlike [phantomGlassSurface], it ignores the active ThemeMode, so icons and
 * labels stay readable in Day and YouTube light modes.
 */
fun Modifier.phantomPlayerChromeSurface(
    shape: Shape = RoundedCornerShape(16.dp),
    shadowElevation: Dp = 12.dp,
    borderWidth: Dp = 0.85.dp
): Modifier = this
    .shadow(
        elevation = shadowElevation,
        shape = shape,
        ambientColor = Color(0x7A000000),
        spotColor = Color(0x7A000000)
    )
    .clip(shape)
    .background(brush = PlayerChromeBgBrush, shape = shape)
    .border(
        width = borderWidth,
        color = PlayerChromeGlassBorder,
        shape = shape
    )

fun Modifier.phantomGlassSheet(
    shape: Shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    borderWidth: Dp = 0.85.dp
): Modifier = this
    .clip(shape)
    .background(brush = SheetGlassBgBrush, shape = shape)
    .drawBehind {
        drawRect(brush = SheetGlassSheenBrush)
    }
    .border(
        width = borderWidth,
        brush = SheetGlassBorderBrush,
        shape = shape
    )
