package com.phantom.tube.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.reflect.KProperty
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.phantom.tube.core.image.PhantomAsyncImage
import com.phantom.tube.ui.components.iosBounceClick
import com.phantom.tube.R
import com.phantom.tube.core.theme.ObsidianDark
import com.phantom.tube.core.theme.TextSecondary
import com.phantom.tube.core.theme.YouTubeRed
import com.phantom.tube.core.theme.YouTubeSurface
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.repository.PhantomRepository
import com.phantom.tube.ui.components.PhantomErrorStateView
import com.phantom.tube.ui.components.PhantomMotion
import com.phantom.tube.ui.components.PhantomTopBar
import com.phantom.tube.ui.components.PhantomVideoCard
import com.phantom.tube.ui.components.VideoFeedSkeleton
import com.phantom.tube.ui.screens.player.components.DownloadFormatSheet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class HomeFeedUiState { LOADING, ERROR, CONTENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: PhantomRepository,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (channelId: String, channelTitle: String) -> Unit = { _, _ -> },
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit = {},
    feedState: HomeFeedState = remember { HomeFeedState() },
    modifier: Modifier = Modifier
) {
    val categories = listOf("Semua", "Trending", "Musik", "Gaming", "Berita", "Podcast", "Teknologi", "Animasi")
    var selectedCategory: String by StateRef({ feedState.selectedCategory }, { feedState.selectedCategory = it })
    var videos: List<VideoItem> by StateRef({ feedState.videos }, { feedState.videos = it })
    var homeShorts: List<VideoItem> by StateRef({ feedState.homeShorts }, { feedState.homeShorts = it })
    var continuationToken: String? by StateRef({ feedState.continuationToken }, { feedState.continuationToken = it })
    var isLoading by remember { mutableStateOf(feedState.videos.isEmpty()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var errorDetail by remember { mutableStateOf<String?>(null) }
    var isTopBarVisible by remember { mutableStateOf(true) }
    var videoToDownload by remember { mutableStateOf<VideoItem?>(null) }
    var homeRefreshNonce: Int by StateRef({ feedState.homeRefreshNonce }, { feedState.homeRefreshNonce = it })

    val gridState = feedState.gridState
    val scope = rememberCoroutineScope()
    var feedJob by remember { mutableStateOf<Job?>(null) }
    var loadMoreJob by remember { mutableStateOf<Job?>(null) }
    val pullRefreshState = rememberPullToRefreshState()

    val homeScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isLoading && videos.isNotEmpty()) {
                    val deltaY = available.y
                    if (deltaY < -10f) {
                        if (isTopBarVisible) {
                            isTopBarVisible = false
                        }
                    } else if (deltaY > 10f) {
                        if (!isTopBarVisible) {
                            isTopBarVisible = true
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        }
            .distinctUntilChanged()
            .collect { isAtTop ->
                if (isAtTop) {
                    isTopBarVisible = true
                }
            }
    }
    val historyMap by remember(repository) {
        repository.getWatchHistory()
            .map { list ->
                list.associate { it.videoId to ((it.progressFraction * 50).toInt() / 50f) }
            }
            .distinctUntilChanged()
    }.collectAsState(initial = emptyMap())
    val defaultCountry = remember { com.phantom.tube.core.util.RegionHelper.resolveDefaultCountry() }
    val defaultLanguage = remember { com.phantom.tube.core.util.LocaleHelper.resolveDefaultLanguage() }
    val contentCountry by (repository.preferences?.contentCountry ?: kotlinx.coroutines.flow.MutableStateFlow(defaultCountry)).collectAsState()
    val appLanguage by (repository.preferences?.appLanguage ?: kotlinx.coroutines.flow.MutableStateFlow(defaultLanguage)).collectAsState()
    val recoPersonalized by (repository.preferences?.recoPersonalized ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()

    fun categoryToQuery(category: String, country: String): String {
        val suffix = when (country) {
            "GLOBAL" -> "global"
            "US" -> "usa"
            "JP" -> "japan"
            "KR" -> "korea"
            "GB" -> "uk"
            "ID" -> "indonesia"
            "ES" -> "spain"
            "RU" -> "russia"
            else -> country.lowercase()
        }
        val lang = appLanguage
        return when (category) {
            "Semua" -> if (country == "GLOBAL") "trending" else "trending $suffix"
            "Trending" -> when (lang) {
                "ja" -> "急上昇 $suffix"
                "es" -> "tendencias $suffix"
                "ru" -> "в тренде $suffix"
                "id" -> "trending viral $suffix"
                else -> "trending $suffix"
            }
            "Musik" -> when (lang) {
                "ja" -> "音楽 $suffix"
                "es" -> "música $suffix"
                "ru" -> "музыка $suffix"
                "id" -> "lagu hits $suffix"
                else -> "music $suffix"
            }
            "Gaming" -> when (lang) {
                "ja" -> "ゲーム $suffix"
                "es" -> "videojuegos $suffix"
                "ru" -> "игры $suffix"
                "id" -> "gaming $suffix"
                else -> "gaming $suffix"
            }
            "Berita" -> when (lang) {
                "ja" -> "ニュース $suffix"
                "es" -> "noticias $suffix"
                "ru" -> "новости $suffix"
                "id" -> "berita terkini $suffix"
                else -> "news $suffix"
            }
            "Podcast" -> "podcast $suffix"
            "Teknologi" -> when (lang) {
                "ja" -> "テクノロジー $suffix"
                "es" -> "tecnología $suffix"
                "ru" -> "технологии $suffix"
                "id" -> "teknologi gadget $suffix"
                else -> "technology $suffix"
            }
            "Animasi" -> when (lang) {
                "ja" -> "アニメ"
                "es" -> "animación"
                "ru" -> "аниме"
                "id" -> "animasi"
                else -> "animation"
            }
            else -> "$category $suffix"
        }
    }

    fun loadFeed(category: String, isRefresh: Boolean = false) {
        feedJob?.cancel()
        loadMoreJob?.cancel()
        isLoadingMore = false
        val prevLeadIds = if (isRefresh) {
            videos.take(4).map { it.id }.toSet()
        } else {
            emptySet()
        }
        val activeNonce = if (isRefresh) {
            homeRefreshNonce += 1
            homeRefreshNonce
        } else {
            homeRefreshNonce = 0
            0
        }
        feedJob = scope.launch {
            if (isRefresh) {
                isRefreshing = true
                isTopBarVisible = true
            } else {
                isLoading = true
            }
            hasError = false
            errorDetail = null
            // Shorts shelf on Home, directly from YouTube's Shorts feed.
            if (category == "Semua") {
                scope.launch {
                    val shorts = try {
                        repository.getHomeShorts()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                    if (shorts.isNotEmpty()) homeShorts = shorts
                }
            }
            try {
                // Default Home is YouTube's original feed. NexTube personal recommendations
                // run only when the user turns on the personalization setting.
                val result = if (category == "Semua") {
                    if (recoPersonalized) {
                        repository.getHomeRecommendations(
                            historyIndex = 0,
                            refreshNonce = activeNonce,
                            excludeLeadIds = prevLeadIds
                        )
                    } else {
                        repository.getHomeFeed()
                    }
                } else {
                    repository.getFeedPage(
                        query = categoryToQuery(category, contentCountry),
                        refreshNonce = activeNonce,
                        excludeLeadIds = prevLeadIds
                    )
                }
                videos = result.videos
                if (result.videos.isNotEmpty()) {
                    feedState.lastLoadedAtMs = System.currentTimeMillis()
                    feedState.loadedKey = "$category|$contentCountry|$appLanguage|$recoPersonalized"
                }
                continuationToken = if (category == "Semua") {
                    result.continuationToken ?: if (result.videos.isNotEmpty()) "feed_start" else null
                } else {
                    result.continuationToken
                }
                hasError = result.videos.isEmpty() || result.errorMessage != null
                errorDetail = result.errorMessage
                if (isRefresh) {
                    gridState.scrollToItem(0)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isRefresh) {
                    hasError = true
                    errorDetail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                }
            } finally {
                isLoading = false
                isRefreshing = false
            }
        }
    }

    fun loadMore() {
        val token = continuationToken ?: return
        if (isLoadingMore || isLoading || isRefreshing) return
        loadMoreJob?.cancel()
        val activeNonce = homeRefreshNonce
        loadMoreJob = scope.launch {
            isLoadingMore = true
            try {
                val result = if (selectedCategory == "Semua") {
                    if (token.startsWith("history_") || token.startsWith("smart_")) {
                        val nextIdx = token.substringAfter("_").toIntOrNull() ?: 1
                        repository.getHomeRecommendations(
                            historyIndex = nextIdx,
                            refreshNonce = activeNonce
                        )
                    } else if (!recoPersonalized) {
                        if (token == "feed_start") {
                            repository.getHomeFeed()
                        } else {
                            repository.getHomeFeed(continuation = token)
                        }
                    } else if (token == "feed_start") {
                        repository.getFeedPage(
                            query = categoryToQuery("Semua", contentCountry),
                            refreshNonce = activeNonce
                        )
                    } else {
                        repository.getFeedPage(continuation = token)
                    }
                } else {
                    repository.getFeedPage(continuation = token)
                }

                if (result.videos.isNotEmpty()) {
                    val existingIds = videos.map { v -> v.id }.toSet()
                    val newVideos = result.videos.filterNot { v -> v.id in existingIds }
                    videos = videos + newVideos
                }
                continuationToken = if (result.videos.isEmpty()) null else result.continuationToken
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isLoadingMore = false
            }
        }
    }

    // Keep the existing feed when coming back to Home (tab switch); only reload when it is
    // missing, for a different category/country/language, or stale (YouTube-like).
    LaunchedEffect(selectedCategory, contentCountry, appLanguage, recoPersonalized) {
        val key = "$selectedCategory|$contentCountry|$appLanguage|$recoPersonalized"
        val alreadyLoaded = feedState.loadedKey == key && videos.isNotEmpty()
        if (!alreadyLoaded) {
            loadFeed(selectedCategory)
        } else if (feedState.isStale()) {
            loadFeed(selectedCategory, isRefresh = true)
        }
    }

    // App returns from background (home button / app switcher / app icon): refresh only if the
    // feed has gone stale; otherwise leave the feed and scroll position untouched.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var skipReplay = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skipReplay) {
                    skipReplay = false
                } else if (!isLoading && !isRefreshing && !isLoadingMore &&
                    (videos.isEmpty() || feedState.isStale())
                ) {
                    loadFeed(selectedCategory, isRefresh = videos.isNotEmpty())
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Home tab tapped again: scroll to top first, refresh if already at top.
    LaunchedEffect(feedState.reselectTick) {
        if (feedState.reselectTick == feedState.handledReselectTick) return@LaunchedEffect
        feedState.handledReselectTick = feedState.reselectTick
        val atTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        if (!atTop) {
            gridState.animateScrollToItem(0)
        } else if (!isLoading && !isRefreshing) {
            loadFeed(selectedCategory, isRefresh = true)
        }
    }

    // App icon re-open: just return to top of the feed.
    LaunchedEffect(feedState.scrollTopTick) {
        if (feedState.scrollTopTick == feedState.handledScrollTopTick) return@LaunchedEffect
        feedState.handledScrollTopTick = feedState.scrollTopTick
        gridState.animateScrollToItem(0)
    }

    if (pullRefreshState.isRefreshing) {
        LaunchedEffect(true) {
            loadFeed(selectedCategory, isRefresh = true)
        }
    }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            pullRefreshState.startRefresh()
        } else {
            pullRefreshState.endRefresh()
        }
    }

    // Automatic infinite scroll engine: monitors scroll state and triggers seamlessly
    LaunchedEffect(gridState) {
        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val last = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total to last
        }
            .distinctUntilChanged()
            .collect { (total, last) ->
                if (total > 0 && last >= total - 4) {
                    if (continuationToken != null && !isLoadingMore && !isLoading && !isRefreshing) {
                        loadMore()
                    }
                }
            }
    }

    LaunchedEffect(continuationToken, isLoadingMore) {
        if (!isLoadingMore && !isLoading && !isRefreshing && continuationToken != null) {
            val layoutInfo = gridState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val last = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (total > 0 && last >= total - 4) {
                loadMore()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianDark)
            .nestedScroll(homeScrollConnection)
    ) {
        PhantomTopBar(
            selectedCategory = selectedCategory,
            categories = categories,
            onCategorySelected = {
                selectedCategory = it
                isTopBarVisible = true
            },
            onSearchClick = onSearchClick,
            onSettingsClick = onSettingsClick,
            onBrandClick = { feedState.reselectTick++ },
            isVisible = isTopBarVisible
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .nestedScroll(pullRefreshState.nestedScrollConnection)
        ) {
            val feedUiState = when {
                isLoading -> HomeFeedUiState.LOADING
                hasError && videos.isEmpty() -> HomeFeedUiState.ERROR
                else -> HomeFeedUiState.CONTENT
            }
            AnimatedContent(
                targetState = feedUiState,
                transitionSpec = { PhantomMotion.ContentStateTransition },
                label = "home_feed_state"
            ) { state ->
                when (state) {
                    HomeFeedUiState.LOADING -> {
                        VideoFeedSkeleton()
                    }
                    HomeFeedUiState.ERROR -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            PhantomErrorStateView(
                                title = stringResource(R.string.home_failed_load_video),
                                detail = errorDetail,
                                retryLabel = stringResource(R.string.common_retry),
                                onRetry = { loadFeed(selectedCategory) },
                                retryTestTag = "home_error_retry"
                            )
                        }
                    }
                    HomeFeedUiState.CONTENT -> {
                    val bottomNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = when {
                            maxWidth >= 840.dp -> 3
                            maxWidth >= 600.dp -> 2
                            else -> 1
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = bottomNavInset + 140.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (homeShorts.isNotEmpty()) {
                                item(
                                    key = "home_shorts_shelf",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "shorts_shelf"
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "Shorts",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                                        )
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            items(homeShorts, key = { short -> "home_short_${short.id}" }) { short ->
                                                Column(
                                                    modifier = Modifier
                                                        .width(112.dp)
                                                        .iosBounceClick(scaleDown = 0.96f) { onVideoClick(short) }
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(112.dp)
                                                            .height(196.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(YouTubeSurface)
                                                    ) {
                                                        PhantomAsyncImage(
                                                            model = short.thumbnailUrl,
                                                            contentDescription = short.title,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = short.title,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color.White,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            itemsIndexed(
                                items = videos,
                                key = { index, video -> "home_${video.id}_$index" },
                                contentType = { _, _ -> "video_card" }
                            ) { _, video ->
                                PhantomVideoCard(
                                    video = video,
                                    progressFraction = historyMap[video.id] ?: 0f,
                                    onChannelClick = { chId ->
                                        onChannelClick(chId.ifBlank { video.channelTitle }, video.channelTitle)
                                    },
                                    onDownloadClick = { videoToDownload = it },
                                    onClick = { onVideoClick(video) }
                                )
                            }

                            if (isLoadingMore) {
                                item(
                                    key = "loading_more_indicator",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "loader"
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(YouTubeSurface)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                color = YouTubeRed,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = stringResource(R.string.common_loading),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            if (continuationToken == null && videos.isNotEmpty()) {
                                item(
                                    key = "end_of_feed_spacer",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            }
                        }
                    }
                }
            }
            }

            if (pullRefreshState.verticalOffset > 0f || pullRefreshState.isRefreshing) {
                PullToRefreshContainer(
                    state = pullRefreshState,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = YouTubeSurface,
                    contentColor = YouTubeRed
                )
            }
        }
    }

    videoToDownload?.let { targetVideo ->
        DownloadFormatSheet(
            video = targetVideo,
            repository = repository,
            onDismiss = { videoToDownload = null }
        )
    }
}

private class StateRef<T>(private val getter: () -> T, private val setter: (T) -> Unit) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): T = getter()
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) = setter(value)
}

