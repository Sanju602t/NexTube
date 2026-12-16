package com.phantom.tube.ui.screens.player.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import java.util.Locale
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import com.phantom.tube.ui.components.PhantomIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.phantom.tube.R
import com.phantom.tube.core.theme.AudioOnlyBackdrop
import com.phantom.tube.core.theme.MenuBorderSubtle
import com.phantom.tube.core.theme.MenuSurfaceDark
import com.phantom.tube.core.theme.PlayerChromeIcon
import com.phantom.tube.core.theme.PlayerChromeIconDisabled
import com.phantom.tube.core.theme.PlayerChromeSolidSurface
import com.phantom.tube.core.theme.PlayerChromeText
import com.phantom.tube.core.theme.PlayerOverlayControlActiveBg
import com.phantom.tube.core.theme.PlayerOverlayControlBg
import com.phantom.tube.core.theme.PlayerOverlayControlBorder
import com.phantom.tube.core.theme.PlayerOverlayZoomActiveBg
import com.phantom.tube.core.theme.PlayerSeekRippleScrim
import com.phantom.tube.core.theme.TextMuted
import com.phantom.tube.core.theme.TextPrimary
import com.phantom.tube.core.theme.YouTubeRed
import com.phantom.tube.core.theme.phantomPlayerChromeSurface
import com.phantom.tube.core.theme.phantomSurface
import com.phantom.tube.player.PlayerState
import com.phantom.tube.ui.components.ALL_STANDARD_QUALITIES
import com.phantom.tube.ui.components.IosSpringSpecs
import com.phantom.tube.ui.components.PhantomIconButton
import com.phantom.tube.ui.components.PhantomMotion
import com.phantom.tube.ui.components.VideoQualityOption
import com.phantom.tube.ui.components.getLocalizedQualityLabel
import com.phantom.tube.ui.components.iosBounceClick
import com.phantom.tube.ui.screens.player.SeekFeedbackDirection

@Composable
fun BoxScope.AudioOnlyViewportOverlay(
    isAudioOnly: Boolean,
    isControlsVisible: Boolean,
    onDisableAudioOnly: () -> Unit
) {
    if (!isAudioOnly) return
    val haptic = LocalHapticFeedback.current

    val pillBottomPadding by animateDpAsState(
        targetValue = if (isControlsVisible) 48.dp else 18.dp,
        animationSpec = IosSpringSpecs.TopBarDp,
        label = "audio_only_pill_bottom"
    )
    val pillShape = remember { RoundedCornerShape(20.dp) }

    Box(
        modifier = Modifier
            .matchParentSize()
            .background(AudioOnlyBackdrop),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = !isControlsVisible,
            enter = PhantomMotion.PlayerControlsEnter,
            exit = PhantomMotion.PlayerControlsExit
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .phantomPlayerChromeSurface(shape = CircleShape, shadowElevation = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhantomIcons.Headphones,
                        contentDescription = null,
                        tint = YouTubeRed,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.settings_audio_only_player_title),
                    color = PlayerChromeText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_audio_only_player_desc),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = pillBottomPadding.coerceAtLeast(0.dp))
            .zIndex(28f)
            .phantomPlayerChromeSurface(shape = pillShape, shadowElevation = 10.dp)
            .iosBounceClick(scaleDown = 0.92f) {
                onDisableAudioOnly()
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = PhantomIcons.Headphones,
                contentDescription = null,
                tint = YouTubeRed,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.player_audio_only_show_video),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun BoxScope.PlayerLockedOverlay(
    visible: Boolean,
    onUnlock: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val unlockPillShape = remember { RoundedCornerShape(24.dp) }
    AnimatedVisibility(
        visible = visible,
        enter = PhantomMotion.OverlayPillEnter,
        exit = PhantomMotion.OverlayPillExit,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 24.dp)
            .zIndex(65f)
    ) {
        Box(
            modifier = Modifier
                .phantomPlayerChromeSurface(shape = unlockPillShape, shadowElevation = 14.dp)
                .iosBounceClick(scaleDown = 0.92f) {
                    onUnlock()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = PhantomIcons.LockOpen,
                    contentDescription = stringResource(R.string.player_unlock_screen),
                    tint = YouTubeRed,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.player_screen_locked_tap_to_unlock),
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}


@Composable
fun BoxScope.DoubleTapSeekFeedbackOverlay(
    seekAnimationSide: SeekFeedbackDirection?,
    seekAccumulatedSeconds: Int
) {
    val rewindShape = remember { RoundedCornerShape(topEndPercent = 100, bottomEndPercent = 100) }
    val forwardShape = remember { RoundedCornerShape(topStartPercent = 100, bottomStartPercent = 100) }

    AnimatedVisibility(
        visible = seekAnimationSide == SeekFeedbackDirection.REWIND,
        enter = PhantomMotion.SeekFeedbackEnter,
        exit = PhantomMotion.SeekFeedbackExit,
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.42f)
            .align(Alignment.CenterStart)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(rewindShape)
                .background(PlayerSeekRippleScrim)
                .border(1.dp, PlayerOverlayControlBorder, rewindShape),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = PhantomIcons.FastRewind,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                AnimatedContent(
                    targetState = seekAccumulatedSeconds,
                    transitionSpec = { PhantomMotion.IconSwapTransition },
                    label = "seek_rewind_seconds"
                ) { seconds ->
                    Text(
                        text = "-${stringResource(R.string.settings_seek_seconds, seconds.toString())}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    AnimatedVisibility(
        visible = seekAnimationSide == SeekFeedbackDirection.FORWARD,
        enter = PhantomMotion.SeekFeedbackEnter,
        exit = PhantomMotion.SeekFeedbackExit,
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.42f)
            .align(Alignment.CenterEnd)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(forwardShape)
                .background(PlayerSeekRippleScrim)
                .border(1.dp, PlayerOverlayControlBorder, forwardShape),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = PhantomIcons.FastForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                AnimatedContent(
                    targetState = seekAccumulatedSeconds,
                    transitionSpec = { PhantomMotion.IconSwapTransition },
                    label = "seek_forward_seconds"
                ) { seconds ->
                    Text(
                        text = "+${stringResource(R.string.settings_seek_seconds, seconds.toString())}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun BoxScope.PlayerBufferingErrorOverlay(
    isBuffering: Boolean,
    errorCode: String?
) {
    AnimatedVisibility(
        visible = isBuffering,
        enter = PhantomMotion.PopScaleEnter,
        exit = PhantomMotion.PopScaleExit,
        modifier = Modifier.align(Alignment.Center)
    ) {
        CircularProgressIndicator(
            color = YouTubeRed,
            strokeWidth = 3.dp,
            modifier = Modifier.size(48.dp)
        )
    }

    AnimatedVisibility(
        visible = !isBuffering && errorCode != null,
        enter = PhantomMotion.OverlayPillEnter,
        exit = PhantomMotion.OverlayPillExit,
        modifier = Modifier.align(Alignment.Center)
    ) {
        Box(
            modifier = Modifier
                .phantomSurface(
                    shape = RoundedCornerShape(16.dp),
                    borderWidth = 1.dp,
                    tintColor = PlayerChromeSolidSurface,
                    surfaceAlpha = 0.94f
                )
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = errorCode.orEmpty(),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun BoxScope.PlayerToastNoticeOverlay(
    noticeText: String?,
    isFullscreen: Boolean
) {
    val toastTopPadding by animateDpAsState(
        targetValue = if (isFullscreen) 60.dp else 44.dp,
        animationSpec = IosSpringSpecs.TopBarDp,
        label = "player_toast_top"
    )
    val toastShape = remember { RoundedCornerShape(20.dp) }
    AnimatedVisibility(
        visible = noticeText != null,
        enter = PhantomMotion.OverlayPillEnter,
        exit = PhantomMotion.OverlayPillExit,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = toastTopPadding.coerceAtLeast(0.dp))
            .zIndex(50f)
    ) {
        Box(
            modifier = Modifier
                .phantomPlayerChromeSurface(shape = toastShape, shadowElevation = 12.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = noticeText.orEmpty(),
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun BoxScope.PlayerControlsOverlay(
    isControlsVisible: Boolean,
    isFullscreen: Boolean,
    playerState: PlayerState,
    isCaptionsEnabled: Boolean,
    hasCaptions: Boolean,
    isQualityMenuExpanded: Boolean,
    isZoomToFill: Boolean,
    doubleTapSeekSeconds: Int = 10,
    canSkipPrevious: Boolean = true,
    currentTimeSecProvider: () -> Float,
    durationSecProvider: () -> Float,
    bufferedFractionProvider: () -> Float,
    onMinimizeOrExitFullscreen: () -> Unit,
    onToggleCaptions: () -> Unit,
    onToggleQualityMenu: (Boolean) -> Unit,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onToggleZoom: () -> Unit,
    onLockControls: () -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAudioLanguage: () -> Unit = {},
    onSkipPrevious: () -> Unit,
    onRewind10s: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward10s: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSeek: (Float) -> Unit,
    onScrubbing: (Boolean, Float, Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val centerControlsScale by animateFloatAsState(
        targetValue = if (isControlsVisible) 1.0f else 0.94f,
        animationSpec = IosSpringSpecs.Gentle,
        label = "centerControlsScale"
    )

    AnimatedVisibility(
        visible = isControlsVisible,
        enter = PhantomMotion.PlayerControlsEnter,
        exit = PhantomMotion.PlayerControlsExit,
        modifier = Modifier.matchParentSize()
    ) {
        var showExtraControls by remember { mutableStateOf(false) }
        Box(modifier = Modifier.matchParentSize()) {
            // No dark scrim over the video: even the old top/bottom gradients made
            // the picture look dim in portrait mode. Controls keep their own pill
            // backgrounds, so the video stays fully clear and true in colour.

            // ─── Top bar: minimize left, smart compact dock top-right ───
            val ctrlSize = if (isFullscreen) 34.dp else 32.dp
            val ctrlIcon = if (isFullscreen) 17.dp else 16.dp
            val pillShape = remember { RoundedCornerShape(50) }
            val btnShape = remember { RoundedCornerShape(50) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(
                        start = if (isFullscreen) 16.dp else 10.dp,
                        end = if (isFullscreen) 16.dp else 10.dp,
                        top = if (isFullscreen) 12.dp else 8.dp
                    ),
                verticalAlignment = Alignment.Top
            ) {
                // Minimize stays top-left like YouTube.
                PhantomIconButton(
                    icon = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.player_minimize),
                    size = if (isFullscreen) 36.dp else 32.dp,
                    iconSize = if (isFullscreen) 22.dp else 20.dp,
                    tint = PlayerChromeIcon,
                    onClick = onMinimizeOrExitFullscreen
                )

                Spacer(Modifier.weight(1f))

                // Smart top-right dock: quick controls stay visible, extras fold
                // into a second compact row so the video never gets covered.
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(pillShape)
                            .background(Color.Black.copy(alpha = 0.40f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), pillShape)
                            .padding(horizontal = 3.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // CC toggle
                        val ccActive = isCaptionsEnabled && hasCaptions
                        val ccTint by animateColorAsState(
                            targetValue = when {
                                ccActive -> YouTubeRed
                                !hasCaptions -> Color.White.copy(alpha = 0.35f)
                                else -> Color.White.copy(alpha = 0.85f)
                            },
                            animationSpec = IosSpringSpecs.ColorFade,
                            label = "cc_tint"
                        )
                        Box(
                            modifier = Modifier
                                .size(ctrlSize)
                                .clip(btnShape)
                                .background(if (ccActive) YouTubeRed.copy(alpha = 0.22f) else Color.Transparent)
                                .iosBounceClick(scaleDown = 0.90f, onClick = onToggleCaptions),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhantomIcons.ClosedCaption,
                                contentDescription = stringResource(
                                    if (isCaptionsEnabled) R.string.player_captions_turn_off
                                    else R.string.player_captions_turn_on
                                ),
                                tint = ccTint,
                                modifier = Modifier.size(ctrlIcon)
                            )
                        }

                        // Audio language (only when the video really has 2+ audio tracks)
                        if (playerState.availableAudioTracks.size > 1) {
                            Box(
                                modifier = Modifier
                                    .height(ctrlSize)
                                    .clip(btnShape)
                                    .background(YouTubeRed.copy(alpha = 0.18f))
                                    .iosBounceClick(scaleDown = 0.90f, onClick = onOpenAudioLanguage)
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = PhantomIcons.Language,
                                        contentDescription = stringResource(R.string.player_audio_language),
                                        tint = Color.White,
                                        modifier = Modifier.size(ctrlIcon)
                                    )
                                    Text(
                                        text = stringResource(R.string.player_audio_language),
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Quality pill (dropdown stays anchored to this button)
                        Box {
                            val currentQualityBadge = remember(playerState.currentQuality) {
                                getShortQualityBadge(playerState.currentQuality)
                            }
                            val isHighQuality = playerState.currentQuality in
                                listOf("highres", "hd2160", "hd1440", "hd1080", "hd720")
                            Box(
                                modifier = Modifier
                                    .height(ctrlSize)
                                    .clip(btnShape)
                                    .background(
                                        if (isQualityMenuExpanded) YouTubeRed.copy(alpha = 0.24f)
                                        else if (isHighQuality) PlayerOverlayZoomActiveBg
                                        else Color.Transparent
                                    )
                                    .iosBounceClick(scaleDown = 0.90f) {
                                        showExtraControls = false
                                        onToggleQualityMenu(!isQualityMenuExpanded)
                                    }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = currentQualityBadge.ifBlank { "HD" },
                                    color = if (isQualityMenuExpanded) YouTubeRed else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            DropdownMenu(
                                expanded = isQualityMenuExpanded,
                                onDismissRequest = { onToggleQualityMenu(false) },
                                modifier = Modifier
                                    .background(MenuSurfaceDark, RoundedCornerShape(14.dp))
                                    .border(0.75.dp, MenuBorderSubtle, RoundedCornerShape(14.dp))
                            ) {
                                ALL_STANDARD_QUALITIES.forEach { option ->
                                    val selected = option.code.equals(playerState.currentQuality, ignoreCase = true)
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = getLocalizedQualityLabel(option.code),
                                                    color = if (selected) YouTubeRed else TextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                                )
                                                if (option.badge != null) {
                                                    Text(
                                                        text = option.badge,
                                                        color = TextMuted,
                                                        fontSize = 10.sp
                                                    )
                                                }
                                            }
                                        },
                                        trailingIcon = if (selected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, tint = YouTubeRed, modifier = Modifier.size(18.dp)) }
                                        } else null,
                                        onClick = { onSelectQuality(option) }
                                    )
                                }
                            }
                        }

                        // Smart expand / fold button for extra controls
                        Box(
                            modifier = Modifier
                                .size(ctrlSize)
                                .clip(btnShape)
                                .background(if (showExtraControls) YouTubeRed.copy(alpha = 0.22f) else Color.Transparent)
                                .iosBounceClick(scaleDown = 0.90f) {
                                    showExtraControls = !showExtraControls
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (showExtraControls) Icons.Default.KeyboardArrowUp else Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.settings_player_title),
                                tint = if (showExtraControls) YouTubeRed else Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(ctrlIcon)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showExtraControls,
                        enter = PhantomMotion.OverlayPillEnter,
                        exit = PhantomMotion.OverlayPillExit
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(pillShape)
                                .background(Color.Black.copy(alpha = 0.40f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.14f), pillShape)
                                .padding(horizontal = 3.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Zoom toggle
                            Box(
                                modifier = Modifier
                                    .size(ctrlSize)
                                    .clip(btnShape)
                                    .background(if (isZoomToFill) PlayerOverlayZoomActiveBg else Color.Transparent)
                                    .iosBounceClick(scaleDown = 0.90f, onClick = onToggleZoom),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhantomIcons.Fullscreen,
                                    contentDescription = stringResource(R.string.player_zoom_fill),
                                    tint = if (isZoomToFill) YouTubeRed else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(ctrlIcon)
                                )
                            }

                            // Lock controls
                            Box(
                                modifier = Modifier
                                    .size(ctrlSize)
                                    .clip(btnShape)
                                    .iosBounceClick(scaleDown = 0.90f, onClick = onLockControls),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = stringResource(R.string.player_lock_screen),
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(ctrlIcon)
                                )
                            }

                            // Speed pill
                            val formattedSpeed = remember(playerState.playbackSpeed) {
                                String.format(Locale.getDefault(), "%.2f", playerState.playbackSpeed)
                                    .trimEnd('0')
                                    .trimEnd('.', ',') + "x"
                            }
                            val speedActive = kotlin.math.abs(playerState.playbackSpeed - 1.0f) >= 0.01f
                            Box(
                                modifier = Modifier
                                    .height(ctrlSize)
                                    .clip(btnShape)
                                    .background(if (speedActive) YouTubeRed.copy(alpha = 0.22f) else Color.Transparent)
                                    .iosBounceClick(scaleDown = 0.90f, onClick = onCycleSpeed)
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = formattedSpeed,
                                    transitionSpec = { PhantomMotion.IconSwapTransition },
                                    label = "speed_badge"
                                ) { speedLabel ->
                                    Text(
                                        text = speedLabel,
                                        color = if (speedActive) YouTubeRed else Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Settings gear
                            Box(
                                modifier = Modifier
                                    .size(ctrlSize)
                                    .clip(btnShape)
                                    .iosBounceClick(scaleDown = 0.90f, onClick = onOpenSettings),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = stringResource(R.string.nav_settings),
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(ctrlIcon)
                                )
                            }
                        }
                    }
                }
            }

            // ─── Center transport: glass play/pause + prev/next + ±10s ───
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        scaleX = centerControlsScale
                        scaleY = centerControlsScale
                    },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PhantomIconButton(
                    shape = CircleShape,
                    icon = PhantomIcons.SkipPrevious,
                    contentDescription = stringResource(R.string.player_prev_video),
                    size = 40.dp,
                    iconSize = 21.dp,
                    tint = if (canSkipPrevious) PlayerChromeIcon else PlayerChromeIconDisabled,
                    onClick = onSkipPrevious
                )

                val rewindIcon = when (doubleTapSeekSeconds) {
                    5 -> PhantomIcons.Replay5
                    10 -> PhantomIcons.Replay10
                    30 -> PhantomIcons.Replay30
                    else -> PhantomIcons.FastRewind
                }
                val forwardIcon = when (doubleTapSeekSeconds) {
                    5 -> PhantomIcons.Forward5
                    10 -> PhantomIcons.Forward10
                    30 -> PhantomIcons.Forward30
                    else -> PhantomIcons.FastForward
                }

                PhantomIconButton(
                    shape = CircleShape,
                    tint = Color.White,
                    icon = rewindIcon,
                    contentDescription = "-${stringResource(R.string.settings_seek_seconds, doubleTapSeekSeconds.toString())}",
                    size = 40.dp,
                    iconSize = 21.dp,
                    onClick = onRewind10s
                )

                Box(
                    modifier = Modifier
                        .size(if (isFullscreen) 64.dp else 56.dp)
                        .background(Color.Transparent, CircleShape)
                        .iosBounceClick(scaleDown = 0.88f) {
                            try {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } catch (_: Exception) {}
                            onTogglePlayPause()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = playerState.isPlaying,
                        transitionSpec = { PhantomMotion.IconSwapTransition },
                        label = "player_main_play_pause"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) PhantomIcons.Pause else PhantomIcons.Play,
                            contentDescription = stringResource(if (playing) R.string.player_pause else R.string.player_play),
                            tint = Color.White,
                            modifier = Modifier
                                .size(if (isFullscreen) 44.dp else 38.dp)
                                .graphicsLayer {
                                    shadowElevation = 8.dp.toPx()
                                    renderEffect = null
                                }
                        )
                    }
                }

                PhantomIconButton(
                    shape = CircleShape,
                    tint = Color.White,
                    icon = forwardIcon,
                    contentDescription = "+${stringResource(R.string.settings_seek_seconds, doubleTapSeekSeconds.toString())}",
                    size = 40.dp,
                    iconSize = 21.dp,
                    onClick = onForward10s
                )

                PhantomIconButton(
                    shape = CircleShape,
                    icon = PhantomIcons.SkipNext,
                    contentDescription = stringResource(R.string.player_next_video),
                    size = 40.dp,
                    iconSize = 21.dp,
                    tint = PlayerChromeIcon,
                    onClick = onSkipNext
                )
            }

            // ─── Bottom scrubber & fullscreen ───
            PlayerScrubberControls(
                currentTimeSecProvider = currentTimeSecProvider,
                durationSecProvider = durationSecProvider,
                bufferedFractionProvider = bufferedFractionProvider,
                isFullscreen = isFullscreen,
                onToggleFullscreen = onToggleFullscreen,
                onSeek = onSeek,
                onScrubbing = onScrubbing,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            )
        }
    }
}
