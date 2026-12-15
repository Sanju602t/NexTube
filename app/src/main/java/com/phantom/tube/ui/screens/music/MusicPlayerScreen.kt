package com.phantom.tube.ui.screens.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.phantom.tube.R
import com.phantom.tube.core.audio.PhantomEqualizer
import com.phantom.tube.core.image.PhantomAsyncImage
import com.phantom.tube.core.image.PhantomImageRequest
import com.phantom.tube.core.theme.YouTubeRed
import com.phantom.tube.core.util.LocalNotificationPermissionRequester
import com.phantom.tube.data.download.AvailableQuality
import com.phantom.tube.data.download.PhantomDownloadEngine
import com.phantom.tube.data.download.PhantomDownloader
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.repository.PhantomRepository
import com.phantom.tube.player.PhantomGhostSurface
import com.phantom.tube.player.PhantomPlayerBridge
import com.phantom.tube.player.PhantomPlayerController
import com.phantom.tube.ui.components.PhantomChip
import com.phantom.tube.ui.components.PhantomIcons
import com.phantom.tube.ui.components.PhantomScrubber
import com.phantom.tube.ui.components.iosBounceClick
import java.util.Locale

/**
 * Music-only player: cover art, title, seek bar and transport controls.
 * The video surface stays 1dp so only the audio of the song plays.
 *
 * The screen stays composed while [isOpen] is false, so the song keeps playing after the user
 * goes back. In that state it shows a small bar that reopens the full player.
 */
@Composable
fun MusicPlayerScreen(
    queue: List<VideoItem>,
    startIndex: Int,
    repository: PhantomRepository,
    isOpen: Boolean,
    onClose: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    playRequestKey: Long = 0L
) {
    // No early return here: an early return inside a composable corrupts the Compose group
    // stack in release builds and crashes the next frame.
    if (queue.isEmpty()) {
        Box(modifier = modifier)
    } else {
        MusicPlayerContent(queue, startIndex, repository, isOpen, onClose, onOpen, modifier, playRequestKey)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicPlayerContent(
    queue: List<VideoItem>,
    startIndex: Int,
    repository: PhantomRepository,
    isOpen: Boolean,
    onClose: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    playRequestKey: Long = 0L
) {
    val context = LocalContext.current
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, queue.lastIndex)) }
    LaunchedEffect(queue.size) {
        index = index.coerceIn(0, queue.lastIndex)
    }
    // A new tap on a song in the Music tab swaps the current track. The local index must follow
    // the new startIndex even when the player was already open (same queue, same start index).
    LaunchedEffect(playRequestKey) {
        if (queue.isNotEmpty()) {
            index = startIndex.coerceIn(0, queue.lastIndex)
        }
    }
    val song = queue[index.coerceIn(0, queue.lastIndex)]
    var isPlaying by remember { mutableStateOf(true) }
    var positionSec by remember { mutableFloatStateOf(0f) }
    var durationSec by remember { mutableFloatStateOf(0f) }
    var bufferedFraction by remember { mutableFloatStateOf(0f) }
    var showQueue by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val controller = remember { PhantomPlayerController(context) }
    val bridge = remember {
        PhantomPlayerBridge(onReadyCallback = { controller.onReady() }).apply {
            onStateChangeCallback = { state ->
                mainHandler.post { isPlaying = state == 1 }
            }
            onTimeUpdateCallback = { _, current, duration, buffered ->
                mainHandler.post {
                    positionSec = current
                    if (duration > 0f) durationSec = duration
                    bufferedFraction = buffered
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }

    LaunchedEffect(song.id) {
        positionSec = 0f
        durationSec = 0f
        bufferedFraction = 0f
        isPlaying = true
        controller.loadVideo(song.id)
    }

    val audioQuality = remember(context) {
        PhantomDownloadEngine.getAudioQualities(context).firstOrNull()
    }
    val requestNotificationPermission = LocalNotificationPermissionRequester.current
    var pendingDownloadSong by remember { mutableStateOf<VideoItem?>(null) }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingDownloadSong
        val quality = audioQuality
        pendingDownloadSong = null
        if (granted && target != null && quality != null) {
            requestNotificationPermission()
            PhantomDownloader.enqueueDownload(
                context = context,
                video = target,
                quality = quality,
                repository = repository
            )
            Toast.makeText(
                context,
                context.getString(R.string.music_download_started),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun downloadSong(target: VideoItem) {
        val quality: AvailableQuality = audioQuality ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingDownloadSong = target
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return
            }
        }
        requestNotificationPermission()
        PhantomDownloader.enqueueDownload(
            context = context,
            video = target,
            quality = quality,
            repository = repository
        )
        Toast.makeText(
            context,
            context.getString(R.string.music_download_started),
            Toast.LENGTH_SHORT
        ).show()
    }

    fun togglePlayPause() {
        if (isPlaying) {
            isPlaying = false
            controller.pause()
        } else {
            isPlaying = true
            controller.play()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Hidden playing surface: 1dp, audio keeps running after the player is closed.
        Box(modifier = Modifier.size(1.dp)) {
            PhantomGhostSurface(
                videoId = song.id,
                startSeconds = 0f,
                modifier = Modifier.fillMaxSize(),
                controller = controller,
                bridge = bridge
            )
        }

        if (!isOpen) {
            MusicMiniBar(
                song = song,
                isPlaying = isPlaying,
                onOpen = onOpen,
                onTogglePlayPause = { togglePlayPause() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 84.dp)
            )
        } else {

        val progress = if (durationSec > 0f) (positionSec / durationSec).coerceIn(0f, 1f) else 0f
        val coverRequest = remember(song.thumbnailUrl, context) {
            PhantomImageRequest.Builder(context)
                .data(song.thumbnailUrl)
                .size(640, 640)
                .allowRgb565(true)
                .build()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF17181D), Color(0xFF08090B))
                    )
                )
                .pointerInput(song.id) {
                    var totalDrag = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onDragEnd = {
                            if (totalDrag < -90f) showQueue = true
                            totalDrag = 0f
                        },
                        onDragCancel = { totalDrag = 0f },
                        onVerticalDrag = { _, delta -> totalDrag += delta }
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.music_now_playing),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .testTag("music_player_close")
                            .iosBounceClick(scaleDown = 0.9f, onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    PhantomAsyncImage(
                        model = coverRequest,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (durationSec <= 0f) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(36.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = song.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = song.channelTitle,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.weight(1f))

                PhantomScrubber(
                    progress = progress,
                    bufferedFraction = bufferedFraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                    onSeek = { fraction ->
                        val target = fraction * durationSec
                        positionSec = target
                        controller.seekTo(target)
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = formatTime(positionSec), color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                    Text(text = formatTime(durationSec), color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MusicTransportButton(
                        icon = PhantomIcons.SkipPrevious,
                        label = stringResource(R.string.music_previous),
                        testTag = "music_previous",
                        onClick = {
                            index = if (index > 0) index - 1 else queue.lastIndex
                        }
                    )

                    Spacer(modifier = Modifier.width(26.dp))

                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .testTag("music_player_play_pause")
                            .iosBounceClick(scaleDown = 0.92f) { togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) PhantomIcons.Pause else PhantomIcons.PlayCircle,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.player_pause else R.string.player_play
                            ),
                            tint = Color.Black,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(26.dp))

                    MusicTransportButton(
                        icon = PhantomIcons.SkipNext,
                        label = stringResource(R.string.music_next),
                        testTag = "music_next",
                        onClick = {
                            index = if (index < queue.lastIndex) index + 1 else 0
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MusicActionButton(
                        icon = PhantomIcons.Download,
                        label = stringResource(R.string.music_download),
                        testTag = "music_player_download",
                        onClick = { downloadSong(song) }
                    )
                    MusicActionButton(
                        icon = PhantomIcons.GraphicEq,
                        label = stringResource(R.string.music_equalizer),
                        testTag = "music_player_equalizer",
                        onClick = { showEqualizer = true }
                    )
                    MusicActionButton(
                        icon = PhantomIcons.QueueMusic,
                        label = stringResource(R.string.music_up_next),
                        testTag = "music_player_queue",
                        onClick = { showQueue = true }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
        }
    }

    if (showQueue) {
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF16171C),
            contentColor = Color.White,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = PhantomIcons.QueueMusic,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.music_up_next),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.height(360.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(queue, key = { _, item -> item.id }) { itemIndex, item ->
                        QueueSongRow(
                            video = item,
                            isCurrent = itemIndex == index,
                            onClick = {
                                index = itemIndex
                                showQueue = false
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEqualizer) {
        MusicEqualizerSheet(onDismiss = { showEqualizer = false })
    }
}

@Composable
private fun MusicMiniBar(
    song: VideoItem,
    isPlaying: Boolean,
    onOpen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coverRequest = remember(song.thumbnailUrl, context) {
        PhantomImageRequest.Builder(context)
            .data(song.thumbnailUrl)
            .size(160, 160)
            .allowRgb565(true)
            .build()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1A1B22))
            .iosBounceClick(scaleDown = 0.99f, onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("music_mini_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            PhantomAsyncImage(
                model = coverRequest,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.channelTitle,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .testTag("music_mini_play_pause")
                .iosBounceClick(scaleDown = 0.9f, onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) PhantomIcons.Pause else PhantomIcons.PlayCircle,
                contentDescription = stringResource(
                    if (isPlaying) R.string.player_pause else R.string.player_play
                ),
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun QueueSongRow(
    video: VideoItem,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val coverRequest = remember(video.thumbnailUrl, context) {
        PhantomImageRequest.Builder(context)
            .data(video.thumbnailUrl)
            .size(160, 160)
            .allowRgb565(true)
            .build()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrent) YouTubeRed.copy(alpha = 0.14f) else Color.Transparent)
            .iosBounceClick(scaleDown = 0.98f, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            PhantomAsyncImage(
                model = coverRequest,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = if (isCurrent) YouTubeRed else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = video.channelTitle,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isCurrent) {
            Icon(
                imageVector = PhantomIcons.MusicNote,
                contentDescription = null,
                tint = YouTubeRed,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicEqualizerSheet(onDismiss: () -> Unit) {
    val available = remember { PhantomEqualizer.isAvailable }
    var enabled by remember { mutableStateOf(PhantomEqualizer.isEnabled) }
    var labels by remember { mutableStateOf(PhantomEqualizer.bandLabels()) }
    var levels by remember {
        mutableStateOf(labels.indices.map { PhantomEqualizer.bandLevel(it).toFloat() })
    }
    val minLevel = remember { PhantomEqualizer.minLevel.toFloat() }
    val maxLevel = remember { PhantomEqualizer.maxLevel.toFloat() }
    val presets = listOf(
        PhantomEqualizer.Preset.FLAT to R.string.music_preset_flat,
        PhantomEqualizer.Preset.BASS to R.string.music_preset_bass,
        PhantomEqualizer.Preset.VOCAL to R.string.music_preset_vocal,
        PhantomEqualizer.Preset.TREBLE to R.string.music_preset_treble
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF16171C),
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = PhantomIcons.GraphicEq,
                    contentDescription = null,
                    tint = YouTubeRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.music_equalizer),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (enabled && available) YouTubeRed else Color.White.copy(alpha = 0.12f)
                        )
                        .iosBounceClick(scaleDown = 0.94f) {
                            if (available) {
                                enabled = !enabled
                                PhantomEqualizer.setEnabled(enabled)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (enabled && available) R.string.music_eq_on else R.string.music_eq_off
                        ),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.music_eq_note),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (preset, labelRes) ->
                    Box(modifier = Modifier.weight(1f)) {
                        PhantomChip(
                            text = stringResource(labelRes),
                            isSelected = false,
                            onClick = {
                                PhantomEqualizer.applyPreset(preset)
                                enabled = PhantomEqualizer.isEnabled
                                labels = PhantomEqualizer.bandLabels()
                                levels = labels.indices.map {
                                    PhantomEqualizer.bandLevel(it).toFloat()
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (labels.isEmpty()) {
                Text(
                    text = stringResource(R.string.music_eq_note),
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp
                )
            } else {
                labels.forEachIndexed { band, label ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            modifier = Modifier.width(58.dp)
                        )
                        Slider(
                            value = levels.getOrElse(band) { 0f },
                            onValueChange = { newValue ->
                                levels = levels.toMutableList().also { it[band] = newValue }
                                PhantomEqualizer.setBandLevel(band, newValue.toInt().toShort())
                            },
                            valueRange = minLevel..maxLevel,
                            colors = SliderDefaults.colors(
                                thumbColor = YouTubeRed,
                                activeTrackColor = YouTubeRed,
                                inactiveTrackColor = Color.White.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicTransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .testTag(testTag)
            .iosBounceClick(scaleDown = 0.9f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(32.dp)
        )
    }
}

@Composable
private fun MusicActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .testTag(testTag)
            .iosBounceClick(scaleDown = 0.94f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(text = label, color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp)
    }
}

private fun formatTime(seconds: Float): String {
    if (seconds.isNaN() || seconds <= 0f) return "0:00"
    val total = seconds.toInt()
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}
