package com.phantom.tube.ui.screens.player.components

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.phantom.tube.core.util.findActivity
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Which gesture the current fullscreen swipe is driving. */
enum class PlayerSwipeMode { NONE, SEEK, BRIGHTNESS, VOLUME }

/**
 * Holds brightness / volume / seek swipe state for the fullscreen player.
 *
 * YouTube-style mapping:
 *  - horizontal swipe  -> scrub through the video (seek on release)
 *  - vertical swipe on the left half  -> screen brightness
 *  - vertical swipe on the right half -> media volume
 */
@Stable
class PlayerSwipeState(
    context: Context,
    private val haptic: HapticFeedback,
    onSeekToFraction: (Float) -> Unit
) {
    private val appContext = context.applicationContext
    private val activity = context.findActivity()
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    var onSeekToFraction: (Float) -> Unit = onSeekToFraction
    var currentTimeSec: () -> Float = { 0f }
    var durationSec: () -> Float = { 0f }

    var mode by mutableStateOf(PlayerSwipeMode.NONE)
        private set
    var isDragging by mutableStateOf(false)
        private set
    var level by mutableFloatStateOf(0f)
        private set
    var seekDeltaSeconds by mutableFloatStateOf(0f)
        private set
    var seekTargetSeconds by mutableFloatStateOf(0f)
        private set

    private var decided = false
    private var accumulatedX = 0f
    private var accumulatedY = 0f
    private var startTimeSec = 0f
    private var startLevel = 0f
    private var startX = 0f

    fun modifier(): Modifier = Modifier.pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { offset -> beginGesture(offset, size) },
            onDrag = { change, dragAmount ->
                change.consume()
                updateGesture(dragAmount, size)
            },
            onDragEnd = { finishGesture(commit = true) },
            onDragCancel = { finishGesture(commit = false) }
        )
    }

    fun hideOverlay() {
        mode = PlayerSwipeMode.NONE
    }

    private fun beginGesture(offset: Offset, size: IntSize) {
        decided = false
        accumulatedX = 0f
        accumulatedY = 0f
        seekDeltaSeconds = 0f
        startX = offset.x
        startTimeSec = currentTimeSec()
        startLevel = if (startX < size.width / 2f) currentBrightness() else currentVolumeFraction()
        isDragging = true
    }

    private fun updateGesture(dragAmount: Offset, size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        accumulatedX += dragAmount.x
        accumulatedY += dragAmount.y

        if (!decided) {
            decided = true
            mode = when {
                abs(accumulatedX) > abs(accumulatedY) -> PlayerSwipeMode.SEEK
                startX < size.width / 2f -> PlayerSwipeMode.BRIGHTNESS
                else -> PlayerSwipeMode.VOLUME
            }
            if (mode == PlayerSwipeMode.SEEK) startTimeSec = currentTimeSec()
            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {
            }
        }

        when (mode) {
            PlayerSwipeMode.SEEK -> {
                val duration = durationSec()
                if (duration <= 0f) return
                val delta = (accumulatedX / size.width) * SEEK_WINDOW_SECONDS
                seekDeltaSeconds = delta
                seekTargetSeconds = (startTimeSec + delta).coerceIn(0f, duration)
                level = seekTargetSeconds / duration
            }

            PlayerSwipeMode.BRIGHTNESS -> {
                val target = (startLevel - accumulatedY / size.height).coerceIn(0.02f, 1f)
                level = target
                applyBrightness(target)
            }

            PlayerSwipeMode.VOLUME -> {
                val target = (startLevel - accumulatedY / size.height).coerceIn(0f, 1f)
                level = target
                applyVolume(target)
            }

            PlayerSwipeMode.NONE -> Unit
        }
    }

    private fun finishGesture(commit: Boolean) {
        isDragging = false
        if (mode == PlayerSwipeMode.SEEK && commit) {
            val duration = durationSec()
            if (duration > 0f && seekDeltaSeconds.roundToInt() != 0) {
                onSeekToFraction((seekTargetSeconds / duration).coerceIn(0f, 1f))
            }
        }
        if (commit) {
            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {
            }
        }
    }

    private fun currentBrightness(): Float {
        val windowBrightness = try {
            activity?.window?.attributes?.screenBrightness ?: -1f
        } catch (_: Exception) {
            -1f
        }
        if (windowBrightness >= 0f) return windowBrightness.coerceIn(0.02f, 1f)
        val systemLevel = try {
            Settings.System.getInt(
                appContext.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                128
            )
        } catch (_: Exception) {
            128
        }
        return (systemLevel / 255f).coerceIn(0.02f, 1f)
    }

    private fun applyBrightness(value: Float) {
        val host = activity ?: return
        try {
            val attributes = host.window.attributes
            attributes.screenBrightness = value.coerceIn(0.02f, 1f)
            host.window.attributes = attributes
        } catch (_: Exception) {
        }
    }

    private fun currentVolumeFraction(): Float {
        val manager = audioManager ?: return 0.5f
        return try {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max <= 0) 0f
            else manager.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
        } catch (_: Exception) {
            0.5f
        }
    }

    private fun applyVolume(value: Float) {
        val manager = audioManager ?: return
        try {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max <= 0) return
            manager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                (value * max).roundToInt().coerceIn(0, max),
                0
            )
        } catch (_: Exception) {
        }
    }

    private companion object {
        /** Seconds covered by a swipe across the full viewport width. */
        const val SEEK_WINDOW_SECONDS = 90f
    }
}

@Composable
fun rememberPlayerSwipeState(
    currentTimeSecProvider: () -> Float,
    durationSecProvider: () -> Float,
    onSeekToFraction: (Float) -> Unit
): PlayerSwipeState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val state = remember(context) {
        PlayerSwipeState(context, haptic, onSeekToFraction)
    }
    SideEffect {
        state.currentTimeSec = currentTimeSecProvider
        state.durationSec = durationSecProvider
        state.onSeekToFraction = onSeekToFraction
    }
    return state
}

@Composable
fun BoxScope.PlayerSwipeOverlay(state: PlayerSwipeState) {
    LaunchedEffect(state.isDragging, state.mode) {
        if (!state.isDragging && state.mode != PlayerSwipeMode.NONE) {
            delay(650)
            if (!state.isDragging) state.hideOverlay()
        }
    }

    AnimatedVisibility(
        visible = state.mode != PlayerSwipeMode.NONE,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(180)),
        modifier = Modifier
            .align(Alignment.Center)
            .zIndex(40f)
    ) {
        when (state.mode) {
            PlayerSwipeMode.SEEK -> {
                val delta = state.seekDeltaSeconds.roundToInt()
                SwipeFeedbackPill(
                    icon = if (delta >= 0) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                    primaryText = (if (delta >= 0) "+" else "-") +
                        formatPlayerSeconds(abs(delta).toLong()),
                    secondaryText = "${formatPlayerSeconds(state.seekTargetSeconds.toLong())} / " +
                        formatPlayerSeconds(state.durationSec().toLong())
                )
            }

            PlayerSwipeMode.BRIGHTNESS -> SwipeFeedbackPill(
                icon = Icons.Filled.BrightnessHigh,
                primaryText = "${(state.level * 100f).roundToInt()}%",
                level = state.level
            )

            PlayerSwipeMode.VOLUME -> SwipeFeedbackPill(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                primaryText = "${(state.level * 100f).roundToInt()}%",
                level = state.level
            )

            PlayerSwipeMode.NONE -> Spacer(modifier = Modifier.size(1.dp))
        }
    }
}

@Composable
private fun SwipeFeedbackPill(
    icon: ImageVector,
    primaryText: String,
    secondaryText: String? = null,
    level: Float? = null
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xE6101013))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (level != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = primaryText,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            if (level != null) {
                Text(
                    text = primaryText,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                SwipeLevelBar(level = level)
            }

            if (secondaryText != null) {
                Text(
                    text = secondaryText,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun SwipeLevelBar(level: Float) {
    Box(
        modifier = Modifier
            .width(132.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color.White.copy(alpha = 0.22f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(level.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White)
        )
    }
}
