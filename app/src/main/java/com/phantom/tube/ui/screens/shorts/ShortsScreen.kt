package com.phantom.tube.ui.screens.shorts

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phantom.tube.R
import com.phantom.tube.core.image.PhantomAsyncImage
import com.phantom.tube.core.image.PhantomImageLoader
import com.phantom.tube.core.image.PhantomImageRequest
import com.phantom.tube.core.theme.YouTubeRed
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.repository.PhantomRepository
import com.phantom.tube.player.PhantomGhostSurface
import com.phantom.tube.player.PhantomPlayerBridge
import com.phantom.tube.player.PhantomPlayerController
import com.phantom.tube.ui.components.PhantomChip
import com.phantom.tube.ui.components.PhantomIcons
import com.phantom.tube.ui.components.iosBounceClick
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SHORTS_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/**
 * Shorts feed: a full-screen vertical pager of short videos.
 * The active page plays inside the pooled player; the other pages show a thumbnail.
 *
 * The feed mixes several Shorts searches, so long videos from the watch history never show up.
 * Two extra pages stay composed and the next feed page loads early, so a swipe plays at once.
 */
@Composable
fun ShortsScreen(
    repository: PhantomRepository,
    isPlayerOpen: Boolean = false,
    onChannelClick: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var videos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var continuation by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTick) {
        isLoading = true
        loadFailed = false
        val first = repository.getReelsPage()
        var merged = first.videos.distinctBy { it.id }
        var token = first.continuationToken
        // Show the first reel at once, then fill the buffer while it plays, so the
        // screen never waits for five pages before anything appears.
        videos = merged
        continuation = token
        loadFailed = merged.isEmpty()
        isLoading = false
        // Let the first reel start before using bandwidth for more pages.
        if (merged.isNotEmpty()) delay(100)
        var guard = 0
        while (merged.isNotEmpty() && merged.size < 12 && !token.isNullOrBlank() && guard < 4) {
            val next = repository.getReelsPage(token)
            val fresh = next.videos.filter { video -> merged.none { it.id == video.id } }
            if (fresh.isEmpty()) break
            merged = merged + fresh
            token = next.continuationToken
            videos = merged
            continuation = token
            guard++
        }
    }

    if (isLoading && videos.isEmpty()) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = YouTubeRed)
        }
    } else if (videos.isEmpty()) {
        ShortsEmptyState(
            loadFailed = loadFailed,
            onRetry = { refreshTick++ },
            modifier = modifier
        )
    } else {
        ShortsPager(
            videos = videos,
            continuation = continuation,
            repository = repository,
            isPlayerOpen = isPlayerOpen,
            onChannelClick = onChannelClick,
            onAppend = { more, nextToken ->
                val fresh = more.filter { video -> videos.none { it.id == video.id } }
                if (fresh.isNotEmpty()) videos = videos + fresh
                if (!nextToken.isNullOrBlank()) continuation = nextToken
            },
            modifier = modifier
        )
    }
}

@Composable
private fun ShortsEmptyState(
    loadFailed: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().background(Color.Black).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.shorts_empty),
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.shorts_empty_hint),
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (loadFailed) YouTubeRed else Color.White.copy(alpha = 0.16f))
                .iosBounceClick(scaleDown = 0.94f) { onRetry() }
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.shorts_retry),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ShortsPager(
    videos: List<VideoItem>,
    continuation: String?,
    repository: PhantomRepository,
    isPlayerOpen: Boolean,
    onChannelClick: (String, String) -> Unit,
    onAppend: (List<VideoItem>, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState { videos.size }

    // One pooled player for the whole Shorts screen.
    val controller = remember { PhantomPlayerController(context) }
    val prefs = repository.preferences
    val playbackSpeed by remember(prefs) {
        prefs?.shortsPlaybackSpeed ?: kotlinx.coroutines.flow.MutableStateFlow(1f)
    }.collectAsState()
    val shortsQuality by remember(prefs) {
        prefs?.shortsQuality ?: kotlinx.coroutines.flow.MutableStateFlow("auto")
    }.collectAsState()
    val preloadCount by remember(prefs) {
        prefs?.shortsPreloadCount ?: kotlinx.coroutines.flow.MutableStateFlow(4)
    }.collectAsState()
    var downloadTarget by remember { mutableStateOf<VideoItem?>(null) }
    var dislikedVideoId by remember { mutableStateOf<String?>(null) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var repeatedOnceVideoId by remember { mutableStateOf<String?>(null) }
    var fallbackAttemptedId by remember { mutableStateOf<String?>(null) }
    var iframeFallbackVideoId by remember { mutableStateOf<String?>(null) }
    var streamJob by remember { mutableStateOf<Job?>(null) }
    // Id of the reel that already sent its first frame. Until then the poster stays on top,
    // so a swipe never shows a black screen or the player loader.
    var firstFrameVideoId by remember { mutableStateOf<String?>(null) }
    var activeVideoId by remember { mutableStateOf("") }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val imageLoader = remember(context) { PhantomImageLoader.get(context) }
    val bridge = remember {
        PhantomPlayerBridge(onReadyCallback = { controller.onReady() }).apply {
            onTimeUpdateCallback = { videoId, currentTime, _, _ ->
                mainHandler.post {
                    if (currentTime > 0f && videoId == activeVideoId) {
                        firstFrameVideoId = videoId
                    }
                }
            }
            onStateChangeCallback = { state ->
                mainHandler.post {
                    if (state == 0) {
                        val vid = activeVideoId
                        // Shorts repeat one time automatically when the video ends.
                        if (vid.isNotBlank() && repeatedOnceVideoId != vid) {
                            repeatedOnceVideoId = vid
                            controller.seekTo(0f)
                            controller.play()
                        }
                    }
                }
            }
            onErrorCallback = { errorCode ->
                mainHandler.post {
                    // Any playback error: try the InnerTube direct stream first, then the embed player.
                    run {
                        val vid = activeVideoId
                        if (vid.isNotBlank() && fallbackAttemptedId != vid) {
                            fallbackAttemptedId = vid
                            scope.launch {
                                val stream = repository.resolveDirectStream(vid)
                                if (activeVideoId == vid) {
                                    if (stream != null) {
                                        controller.playDirectStream(stream.url, vid, 0f, shortForm = true)
                                        if (playbackSpeed != 1f) controller.setPlaybackRate(playbackSpeed)
                                    } else if (iframeFallbackVideoId != vid) {
                                        iframeFallbackVideoId = vid
                                        controller.loadVideo(vid)
                                    }
                                }
                            }
                        } else if (vid.isNotBlank() && iframeFallbackVideoId != vid) {
                            // Native stream failed: fall back to the embed player once.
                            iframeFallbackVideoId = vid
                            controller.loadVideo(vid)
                            if (playbackSpeed != 1f) controller.setPlaybackRate(playbackSpeed)
                            if (shortsQuality != "auto") controller.setPlaybackQuality(shortsQuality)
                        }
                    }
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }

    val currentPage = pagerState.currentPage.coerceIn(0, videos.lastIndex)
    val currentVideo = videos[currentPage]
    val isLiked by repository.isFavorite(currentVideo.id).collectAsState(initial = false)
    val isDisliked = dislikedVideoId == currentVideo.id

    LaunchedEffect(currentVideo.id, isPlayerOpen) {
        streamJob?.cancel()
        streamJob = null
        // Watched shorts never come back in a later feed.
        if (!isPlayerOpen && repository.preferences?.pauseWatchHistory?.value != true) {
            scope.launch {
                repository.recordWatch(currentVideo, positionMs = 1000L, durationMs = 0L)
            }
        }
        activeVideoId = currentVideo.id
        firstFrameVideoId = null
        repeatedOnceVideoId = null
        fallbackAttemptedId = null
        iframeFallbackVideoId = null
        if (isPlayerOpen) {
            controller.pause()
        } else {
            isPlaying = true
            val vid = currentVideo.id
            val cached = repository.getCachedDirectStream(vid)
            if (cached != null) {
                // Stream URL already resolved: native HTML5 video starts at once,
                // no iframe boot and no embed-page round trip.
                fallbackAttemptedId = vid
                controller.playDirectStream(cached.url, vid, 0f, shortForm = true)
                if (playbackSpeed != 1f) controller.setPlaybackRate(playbackSpeed)
            } else {
                streamJob = scope.launch {
                    val stream = repository.resolveDirectStream(vid)
                    if (activeVideoId != vid) return@launch
                    if (stream != null) {
                        fallbackAttemptedId = vid
                        controller.playDirectStream(stream.url, vid, 0f, shortForm = true)
                        if (playbackSpeed != 1f) controller.setPlaybackRate(playbackSpeed)
                    } else {
                        // Last resort: embed player.
                        iframeFallbackVideoId = vid
                        controller.loadVideo(vid)
                        if (playbackSpeed != 1f) controller.setPlaybackRate(playbackSpeed)
                        if (shortsQuality != "auto") controller.setPlaybackQuality(shortsQuality)
                    }
                }
            }
        }
    }

    LaunchedEffect(playbackSpeed) {
        controller.setPlaybackRate(playbackSpeed)
    }

    LaunchedEffect(shortsQuality, currentVideo.id) {
        if (shortsQuality != "auto") controller.setPlaybackQuality(shortsQuality)
    }

    // Resolve the next reel stream URLs in the background once the current reel has
    // started. Tiny InnerTube requests only, no hidden players, so the active reel keeps
    // all CPU and bandwidth.
    LaunchedEffect(currentPage, videos.size) {
        // Start resolving the next reels right away, in parallel, so a swipe plays at once.
        delay(120)
        val ids = buildList {
            for (offset in 1..3) {
                videos.getOrNull(currentPage + offset)?.id?.let { add(it) }
            }
        }
        if (ids.isNotEmpty()) repository.prefetchDirectStreams(ids)
    }

    // Load the next feed page while 8 reels are still ahead, so the buffer never runs dry.
    LaunchedEffect(pagerState.currentPage, videos.size, continuation) {
        val remaining = videos.size - 1 - pagerState.currentPage
        if (!isLoadingMore && remaining <= 8 && !continuation.isNullOrBlank()) {
            isLoadingMore = true
            val result = repository.getReelsPage(continuation)
            onAppend(result.videos, result.continuationToken)
            isLoadingMore = false
        }
    }

    // Warm the next and previous shorts: thumbnails are ready before the swipe.
    LaunchedEffect(currentPage, videos.size) {
        val end = minOf(videos.size, currentPage + 6)
        val nextIndices = (currentPage + 1) until end
        val prevIndices = (currentPage - 2).coerceAtLeast(0) until currentPage
        for (index in nextIndices + prevIndices) {
            val video = videos[index]
            val request = PhantomImageRequest.Builder(context)
                .data(video.thumbnailUrl)
                .allowRgb565(true)
                .build()
            launch { imageLoader.execute(request) }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { page -> videos[page].id },
            beyondBoundsPageCount = 2
        ) { page ->
            val video = videos[page]
            val isActive = page == currentPage

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("shorts_page_${video.id}")
                    .iosBounceClick(scaleDown = 1f) {
                        if (isActive) {
                            isPlaying = !isPlaying
                            if (isPlaying) controller.play() else controller.pause()
                        }
                    }
            ) {
                val thumbRequest = remember(video.thumbnailUrl, context) {
                    PhantomImageRequest.Builder(context)
                        .data(video.thumbnailUrl)
                        .allowRgb565(true)
                        .build()
                }
                PhantomAsyncImage(
                    model = thumbRequest,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isActive && !isPlayerOpen) {
                    PhantomGhostSurface(
                        videoId = video.id,
                        startSeconds = 0f,
                        modifier = Modifier.fillMaxSize(),
                        controller = controller,
                        bridge = bridge
                    )
                    // Poster until the reel really shows its first frame: the swipe looks
                    // instant and the player's own loading screen never appears.
                    if (firstFrameVideoId != video.id) {
                        PhantomAsyncImage(
                            model = thumbRequest,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                if (!isPlaying && isActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                // Bottom gradient + info
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .height(220.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 76.dp, bottom = 96.dp)
                ) {
                    if (video.channelTitle.isNotBlank()) {
                        val channelTarget = video.channelId.ifBlank { video.channelTitle }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .iosBounceClick(scaleDown = 0.97f) {
                                    onChannelClick(channelTarget, video.channelTitle)
                                }
                                .padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val avatarRequest = remember(video.channelAvatarUrl, context) {
                                PhantomImageRequest.Builder(context)
                                    .data(video.channelAvatarUrl)
                                    .allowRgb565(true)
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f))
                            ) {
                                if (video.channelAvatarUrl.isNotBlank()) {
                                    PhantomAsyncImage(
                                        model = avatarRequest,
                                        contentDescription = video.channelTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = video.channelTitle,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    } else if (video.viewCountText.isNotBlank()) {
                        Text(
                            text = video.viewCountText,
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Text(
                        text = video.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Top bar: title only. Shorts playback settings live in the main Settings screen.
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.shorts_title),
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Action rail: like / dislike / download / share.
        val shareLabel = stringResource(R.string.shorts_share)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ShortsRailButton(
                icon = Icons.Default.ThumbUp,
                label = stringResource(R.string.player_like),
                tint = if (isLiked) YouTubeRed else Color.White,
                testTag = "shorts_like_button"
            ) {
                scope.launch {
                    val wasLiked = isLiked
                    if (!wasLiked) dislikedVideoId = null
                    repository.toggleFavorite(currentVideo, wasLiked)
                    Toast.makeText(
                        context,
                        context.getString(if (wasLiked) R.string.player_removed else R.string.player_saved),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            ShortsRailButton(
                icon = PhantomIcons.ThumbDown,
                label = stringResource(R.string.player_dislike),
                tint = if (isDisliked) YouTubeRed else Color.White,
                testTag = "shorts_dislike_button"
            ) {
                val nextDislike = !isDisliked
                dislikedVideoId = if (nextDislike) currentVideo.id else null
                if (nextDislike && isLiked) {
                    scope.launch { repository.toggleFavorite(currentVideo, true) }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            ShortsRailButton(
                icon = PhantomIcons.Download,
                label = stringResource(R.string.player_download),
                tint = Color.White,
                testTag = "shorts_download_button"
            ) {
                downloadTarget = currentVideo
            }

            Spacer(modifier = Modifier.height(10.dp))

            ShortsRailButton(
                icon = Icons.Default.Share,
                label = shareLabel,
                tint = Color.White,
                testTag = "shorts_share_button"
            ) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "https://youtube.com/shorts/${currentVideo.id}"
                    )
                }
                context.startActivity(Intent.createChooser(shareIntent, shareLabel))
            }
        }
    }

    downloadTarget?.let { target ->
        com.phantom.tube.ui.screens.player.components.DownloadFormatSheet(
            video = target,
            repository = repository,
            onDismiss = { downloadTarget = null }
        )
    }
}

/** Compact, self-contained playback sheet for Shorts: speed and quality always open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortsSettingsSheet(
    currentSpeed: Float,
    currentQuality: String,
    availableQualities: List<String>,
    onSpeedSelected: (Float) -> Unit,
    onQualitySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF16171D),
        contentColor = Color.White,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp)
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

            Text(
                text = stringResource(R.string.settings_player_title),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.player_speed),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SHORTS_SPEEDS.forEach { speed ->
                    Box(modifier = Modifier.weight(1f)) {
                        PhantomChip(
                            text = if (speed == 1f) "1x" else "${speed}x",
                            isSelected = currentSpeed == speed,
                            onClick = { onSpeedSelected(speed) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.player_quality),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))

            QualityRow(
                label = stringResource(R.string.settings_quality_auto),
                selected = currentQuality.isBlank() || currentQuality == "auto",
                onClick = { onQualitySelected("auto") }
            )
            availableQualities.forEach { quality ->
                QualityRow(
                    label = quality,
                    selected = currentQuality == quality,
                    onClick = { onQualitySelected(quality) }
                )
            }
        }
    }
}

@Composable
private fun QualityRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .iosBounceClick(scaleDown = 0.98f, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = YouTubeRed,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ShortsRailButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .testTag(testTag)
            .iosBounceClick(scaleDown = 0.9f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}
