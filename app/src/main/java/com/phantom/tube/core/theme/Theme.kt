package com.phantom.tube.core.theme

import android.app.Activity
import com.phantom.tube.core.util.findActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private fun PhantomPalette.colorScheme() = if (isLight) {
    lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = surfaceAlt,
        onSecondary = textPrimary,
        tertiary = surfaceAlt,
        background = canvas,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = textSecondary,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = surfaceAlt
    )
} else {
    darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = surfaceAlt,
        onSecondary = textPrimary,
        tertiary = surfaceAlt,
        background = canvas,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = textSecondary,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = surfaceAlt
    )
}

@Composable
fun PhantomTheme(
    mode: ThemeMode = PhantomThemeState.mode,
    content: @Composable () -> Unit
) {
    // Keep the global palette in sync with the requested mode.
    SideEffect { PhantomThemeState.set(mode) }

    val activePalette = PhantomThemeState.paletteFor(mode)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context.findActivity())?.window
            if (window != null) {
                window.statusBarColor = Color.Transparent.toArgb()
                window.navigationBarColor = Color.Transparent.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = activePalette.isLight
                controller.isAppearanceLightNavigationBars = activePalette.isLight
            }
        }
    }

    MaterialTheme(
        colorScheme = activePalette.colorScheme(),
        typography = phantomTypography(activePalette),
        content = content
    )
}
