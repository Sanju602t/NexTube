package com.phantom.tube

import android.Manifest
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import com.phantom.tube.core.util.LocaleHelper
import com.phantom.tube.core.util.LocalNotificationPermissionRequester
import com.phantom.tube.core.theme.ObsidianDark
import com.phantom.tube.core.theme.PhantomTheme
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.ui.components.BubbleBottomNav
import com.phantom.tube.ui.components.IosSpringSpecs
import com.phantom.tube.ui.components.NavTab
import com.phantom.tube.ui.components.PhantomMotion
import com.phantom.tube.ui.screens.history.HistoryScreen
import com.phantom.tube.ui.screens.home.HomeScreen
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import android.widget.Toast
import com.phantom.tube.core.update.UpdateCheckResult
import com.phantom.tube.ui.components.UpdateDialog
import com.phantom.tube.ui.components.UpdateDialogState
import kotlinx.coroutines.launch
import com.phantom.tube.ui.screens.channel.ChannelScreen
import com.phantom.tube.ui.screens.player.PlayerScreen
import com.phantom.tube.ui.screens.search.SearchScreen
import com.phantom.tube.ui.screens.shorts.ShortsScreen
import com.phantom.tube.ui.screens.music.MusicPlayerScreen
import com.phantom.tube.ui.screens.music.MusicScreen
import com.phantom.tube.ui.screens.settings.SettingsScreen
import com.phantom.tube.ui.screens.subscription.SubscriptionScreen
import com.phantom.tube.ui.screens.downloads.DownloadsScreen
import com.phantom.tube.ui.screens.player.components.OfflineMiniPlayer
import com.phantom.tube.player.offline.OfflineAudioPlayerManager
import android.annotation.SuppressLint

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@SuppressLint("InvalidFragmentVersionForActivityResult")
class MainActivity : ComponentActivity() {

    private var isInPipMode by mutableStateOf(false)
    private var activeVideo by mutableStateOf<VideoItem?>(null)
    private var isPlayerMinimized by mutableStateOf(false)
    private var isPlayerActivelyPlaying by mutableStateOf(false)
    private var pendingDeepLinkChannelId by mutableStateOf<String?>(null)
    private var pendingOpenDownloads by mutableStateOf(false)
    private var launcherReopenTick by mutableStateOf(0)
    private var hasRequestedNotificationThisSession = false
    private val playbackBackStack = mutableListOf<VideoItem>()
    private val playbackForwardStack = mutableListOf<VideoItem>()

    private fun openVideo(
        nextVideo: VideoItem,
        pushCurrentToBackStack: Boolean = true,
        fromForwardStack: Boolean = false
    ) {
        OfflineAudioPlayerManager.stop(this)
        val current = activeVideo
        if (!fromForwardStack) {
            if (playbackForwardStack.lastOrNull()?.id == nextVideo.id) {
                playbackForwardStack.removeAt(playbackForwardStack.lastIndex)
            } else {
                playbackForwardStack.clear()
            }
        }
        if (pushCurrentToBackStack && current != null && current.id != nextVideo.id) {
            playbackBackStack.removeAll { it.id == current.id }
            playbackBackStack.add(current)
            if (playbackBackStack.size > 40) {
                playbackBackStack.removeAt(0)
            }
        }
        activeVideo = nextVideo
    }

    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Handled notification permission response
    }

    override fun onStart() {
        super.onStart()
        com.phantom.tube.player.PhantomPlayerPool.onActivityStart(this)
    }

    override fun onDestroy() {
        com.phantom.tube.player.PhantomPlayerPool.onActivityDestroyed(this)
        super.onDestroy()
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val app = application as PhantomApp
        val repository = app.repository

        setContent {
            val preferences = app.preferences
            val defaultLanguage = remember { LocaleHelper.resolveDefaultLanguage() }
            val appLanguage by (preferences?.appLanguage ?: kotlinx.coroutines.flow.MutableStateFlow(defaultLanguage)).collectAsState()
            val autoPipEnabled by (preferences?.autoPipEnabled ?: kotlinx.coroutines.flow.MutableStateFlow(true)).collectAsState()
            val themeModeKey by (preferences?.themeMode ?: kotlinx.coroutines.flow.MutableStateFlow(
                com.phantom.tube.data.settings.PhantomPreferences.THEME_MODE_YOUTUBE
            )).collectAsState()
            val activeThemeMode = com.phantom.tube.core.theme.ThemeMode.fromKey(themeModeKey)
            val baseContext = LocalContext.current
            val currentConfig = LocalConfiguration.current

            val shouldAutoPip = autoPipEnabled && activeVideo != null && !isPlayerMinimized && isPlayerActivelyPlaying
            LaunchedEffect(shouldAutoPip) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        setPictureInPictureParams(
                            PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(16, 9))
                                .setAutoEnterEnabled(shouldAutoPip)
                                .build()
                        )
                    } catch (_: Exception) {
                    }
                }
            }

            val hostActivity = this@MainActivity
            val localizedContext = remember(appLanguage, baseContext) {
                val configContext = LocaleHelper.applyLocale(baseContext, appLanguage)
                object : android.content.ContextWrapper(configContext) {
                    override fun getBaseContext(): android.content.Context = hostActivity

                    override fun startActivity(intent: android.content.Intent?) {
                        if (intent != null) {
                            hostActivity.startActivity(intent)
                        }
                    }

                    override fun startActivity(intent: android.content.Intent?, options: Bundle?) {
                        if (intent != null) {
                            hostActivity.startActivity(intent, options)
                        }
                    }
                }
            }
            val localizedConfig = remember(appLanguage, currentConfig) {
                android.content.res.Configuration(currentConfig).apply {
                    setLocale(LocaleHelper.getLocale(appLanguage))
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalNotificationPermissionRequester provides { requestNotificationPermission() }
            ) {
                PhantomTheme(mode = activeThemeMode) {
                val navTabs = remember { NavTab.values() }
                val pagerState = rememberPagerState(
                    initialPage = NavTab.HOME.ordinal,
                    pageCount = { navTabs.size }
                )
                val currentTab = navTabs[pagerState.currentPage]
                val scope = rememberCoroutineScope()
                val navigateToTab: (NavTab) -> Unit = { targetTab ->
                    if (pagerState.currentPage != targetTab.ordinal) {
                        scope.launch {
                            pagerState.animateScrollToPage(targetTab.ordinal)
                        }
                    }
                }

                val homeFeedState = remember { com.phantom.tube.ui.screens.home.HomeFeedState() }

                // App icon tapped while the app is already running: back to Home, top of feed.
                LaunchedEffect(launcherReopenTick) {
                    if (launcherReopenTick > 0) {
                        navigateToTab(NavTab.HOME)
                        homeFeedState.scrollTopTick++
                    }
                }

                var activeChannelId by rememberSaveable { mutableStateOf<String?>(null) }
                var rememberedChannelId by rememberSaveable { mutableStateOf("") }
                var activeChannelTitle by rememberSaveable { mutableStateOf("") }
                var isSettingsOpen by rememberSaveable { mutableStateOf(false) }
                var isDownloadsOpen by rememberSaveable { mutableStateOf(false) }
                var isSearchOpen by rememberSaveable { mutableStateOf(false) }
                var isMusicPlayerOpen by rememberSaveable { mutableStateOf(false) }
                var musicQueue by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
                var musicStartIndex by remember { mutableIntStateOf(0) }
                var musicPlayRequestKey by remember { mutableLongStateOf(0L) }

                // A download notification tap opens the download manager.
                LaunchedEffect(pendingOpenDownloads) {
                    if (pendingOpenDownloads) {
                        isDownloadsOpen = true
                        pendingOpenDownloads = false
                    }
                }

                LaunchedEffect(pendingDeepLinkChannelId) {
                    val targetCh = pendingDeepLinkChannelId
                    if (!targetCh.isNullOrBlank()) {
                        activeChannelId = targetCh
                        activeChannelTitle = targetCh
                        pendingDeepLinkChannelId = null
                    }
                }

                LaunchedEffect(activeChannelId) {
                    if (!activeChannelId.isNullOrBlank()) {
                        rememberedChannelId = activeChannelId!!
                    }
                }

                val updateManager = app.updateManager
                var updateDialogState by remember { mutableStateOf<UpdateDialogState?>(null) }

                // Check for updates automatically in the background on app start
                LaunchedEffect(Unit) {
                    val result = updateManager.checkForUpdate()
                    if (result is UpdateCheckResult.UpdateAvailable) {
                        updateDialogState = UpdateDialogState.Available(result.info)
                    }
                }

                fun triggerManualUpdateCheck() {
                    scope.launch {
                        Toast.makeText(
                            this@MainActivity,
                            localizedContext.getString(R.string.settings_checking_update_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                        when (val result = updateManager.checkForUpdate()) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                updateDialogState = UpdateDialogState.Available(result.info)
                            }
                            is UpdateCheckResult.UpToDate -> {
                                Toast.makeText(
                                    this@MainActivity,
                                    localizedContext.getString(R.string.settings_up_to_date_toast, updateManager.getCurrentVersionName()),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            is UpdateCheckResult.Error -> {
                                Toast.makeText(
                                    this@MainActivity,
                                    localizedContext.getString(R.string.settings_update_check_failed_toast, result.message),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }

                val isFullPlayerCovering = activeVideo != null && !isPlayerMinimized
                val isAnyOverlayOpen = activeChannelId != null || isSettingsOpen || isDownloadsOpen || isSearchOpen || isFullPlayerCovering || isMusicPlayerOpen
                var isDockCompact by remember { mutableStateOf(false) }

                LaunchedEffect(pagerState.currentPage, isAnyOverlayOpen) {
                    isDockCompact = false
                }

                val dockScrollConnection = remember {
                    object : NestedScrollConnection {
                        private var accumulatedDeltaY = 0f

                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource
                        ): Offset {
                            val threshold = PhantomMotion.DockScrollThresholdPx
                            when {
                                consumed.y < -0.5f -> {
                                    accumulatedDeltaY = if (accumulatedDeltaY > 0f) consumed.y else accumulatedDeltaY + consumed.y
                                    if (accumulatedDeltaY <= -threshold) {
                                        if (!isDockCompact) isDockCompact = true
                                        accumulatedDeltaY = 0f
                                    }
                                }
                                consumed.y > 0.5f -> {
                                    accumulatedDeltaY = if (accumulatedDeltaY < 0f) consumed.y else accumulatedDeltaY + consumed.y
                                    if (accumulatedDeltaY >= threshold) {
                                        if (isDockCompact) isDockCompact = false
                                        accumulatedDeltaY = 0f
                                    }
                                }
                                consumed.y == 0f && available.y > threshold && isDockCompact -> {
                                    isDockCompact = false
                                    accumulatedDeltaY = 0f
                                }
                            }
                            return Offset.Zero
                        }
                    }
                }

                val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
                val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

                LaunchedEffect(currentTab) {
                    // Shorts play in the same single WebView as the music player, so free it first.
                    if (currentTab == NavTab.SHORTS && musicQueue.isNotEmpty()) {
                        isMusicPlayerOpen = false
                        musicQueue = emptyList()
                    }
                }

                LaunchedEffect(activeVideo?.id) {
                    if (activeVideo != null) {
                        if (isMusicPlayerOpen) isMusicPlayerOpen = false
                        // The video player and the music player share one WebView, so stop the song.
                        if (musicQueue.isNotEmpty()) musicQueue = emptyList()
                    }
                }

                LaunchedEffect(isFullPlayerCovering, currentTab, activeChannelId, isSettingsOpen, isDownloadsOpen, isSearchOpen, activeVideo?.id) {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                }

                // Mutually exclusive system back press handlers (topmost active layer wins)
                BackHandler(enabled = isMusicPlayerOpen) {
                    isMusicPlayerOpen = false
                }

                BackHandler(
                    enabled = isSearchOpen && !isSettingsOpen && !isDownloadsOpen && activeChannelId == null && !isFullPlayerCovering
                ) {
                    isSearchOpen = false
                }

                BackHandler(
                    enabled = isSettingsOpen && !isFullPlayerCovering
                ) {
                    isSettingsOpen = false
                }

                BackHandler(
                    enabled = isDownloadsOpen && !isSettingsOpen && !isFullPlayerCovering
                ) {
                    isDownloadsOpen = false
                }

                BackHandler(
                    enabled = activeChannelId != null && !isDownloadsOpen && !isSettingsOpen && !isFullPlayerCovering
                ) {
                    activeChannelId = null
                }

                BackHandler(
                    enabled = currentTab != NavTab.HOME && !isAnyOverlayOpen
                ) {
                    navigateToTab(NavTab.HOME)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianDark)
                ) {
                    // 1. BASE SCREEN TABS (Always active in background, edge-to-edge, swipeable)
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(dockScrollConnection),
                        key = { page -> navTabs[page].name },
                        beyondBoundsPageCount = 0,
                        userScrollEnabled = !isAnyOverlayOpen
                    ) { page ->
                        when (navTabs[page]) {
                            NavTab.HOME -> HomeScreen(
                                repository = repository,
                                onVideoClick = { video: VideoItem ->
                                    openVideo(video, pushCurrentToBackStack = activeVideo != null)
                                    isPlayerMinimized = false
                                },
                                onChannelClick = { chId: String, chTitle: String ->
                                    activeChannelId = chId
                                    activeChannelTitle = chTitle
                                },
                                onSearchClick = { isSearchOpen = true },
                                onSettingsClick = { isSettingsOpen = true },
                                feedState = homeFeedState
                            )
                            NavTab.SHORTS -> ShortsScreen(
                                repository = repository,
                                isPlayerOpen = activeVideo != null || activeChannelId != null ||
                                    isSearchOpen || isSettingsOpen || isDownloadsOpen,
                                onChannelClick = { chId: String, chTitle: String ->
                                    activeChannelId = chId
                                    activeChannelTitle = chTitle
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            NavTab.MUSIC -> MusicScreen(
                                repository = repository,
                                onSongClick = { songs: List<VideoItem>, index: Int ->
                                    if (songs.isNotEmpty()) {
                                        musicQueue = songs
                                        musicStartIndex = index.coerceIn(0, songs.lastIndex)
                                        musicPlayRequestKey++
                                        isMusicPlayerOpen = true
                                        activeVideo = null
                                        isPlayerMinimized = false
                                        isPlayerActivelyPlaying = false
                                    }
                                },
                                onSearchClick = { isSearchOpen = true },
                                modifier = Modifier.fillMaxSize()
                            )
                            NavTab.HISTORY -> HistoryScreen(
                                repository = repository,
                                onVideoClick = { video: VideoItem ->
                                    openVideo(video, pushCurrentToBackStack = activeVideo != null)
                                    isPlayerMinimized = false
                                }
                            )
                            NavTab.SUBSCRIPTION -> SubscriptionScreen(
                                repository = repository,
                                onVideoClick = { video: VideoItem ->
                                    openVideo(video, pushCurrentToBackStack = activeVideo != null)
                                    isPlayerMinimized = false
                                },
                                onChannelClick = { chId: String, chTitle: String ->
                                    activeChannelId = chId
                                    activeChannelTitle = chTitle
                                },
                                onExploreClick = { navigateToTab(NavTab.HOME) },
                                onDownloadsClick = { isDownloadsOpen = true }
                            )
                        }
                    }

                    // 2. BUBBLE BOTTOM NAVIGATION DOCK (Smooth slide & fade)
                    val isBottomDockVisible = !isInPipMode &&
                        (activeVideo == null || isPlayerMinimized) &&
                        !isMusicPlayerOpen &&
                        activeChannelId == null &&
                        !isSettingsOpen &&
                        !isSearchOpen &&
                        !isDownloadsOpen

                    AnimatedVisibility(
                        visible = isBottomDockVisible,
                        enter = PhantomMotion.DockBarEnter,
                        exit = PhantomMotion.DockBarExit,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        BubbleBottomNav(
                            currentTab = navTabs[pagerState.targetPage],
                            isCompact = isDockCompact,
                            onExpandRequest = { isDockCompact = false },
                            pagePositionProvider = {
                                pagerState.currentPage + pagerState.currentPageOffsetFraction
                            },
                            onTabSelected = { selectedTab ->
                                navigateToTab(selectedTab)
                            },
                            onTabReselected = { reselected ->
                                if (reselected == NavTab.HOME) homeFeedState.reselectTick++
                            }
                        )
                    }

                    // 3. CHANNEL SCREEN OVERLAY (Preserves rememberedChannelId during exit transition)
                    // Sits above Search, so a channel tapped in search results really opens on top.
                    AnimatedVisibility(
                        visible = activeChannelId != null,
                        enter = PhantomMotion.OverlayScreenEnter,
                        exit = PhantomMotion.OverlayScreenExit,
                        modifier = Modifier.zIndex(3f)
                    ) {
                        val targetChannelId = activeChannelId ?: rememberedChannelId
                        if (targetChannelId.isNotBlank()) {
                            ChannelScreen(
                                channelId = targetChannelId,
                                initialChannelTitle = activeChannelTitle,
                                repository = repository,
                                onVideoClick = { video: VideoItem ->
                                    openVideo(video, pushCurrentToBackStack = activeVideo != null)
                                    isPlayerMinimized = false
                                },
                                onChannelClick = { chId: String, chTitle: String ->
                                    activeChannelId = chId
                                    activeChannelTitle = chTitle
                                },
                                onBackClick = { activeChannelId = null },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // 3.5 SETTINGS SCREEN OVERLAY
                    AnimatedVisibility(
                        visible = isSettingsOpen,
                        enter = PhantomMotion.OverlayScreenEnter,
                        exit = PhantomMotion.OverlayScreenExit
                    ) {
                        SettingsScreen(
                            preferences = app.preferences,
                            repository = repository,
                            onBackClick = { isSettingsOpen = false },
                            onCheckUpdateClick = { triggerManualUpdateCheck() },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // 3.6 DOWNLOADS SCREEN OVERLAY
                    AnimatedVisibility(
                        visible = isDownloadsOpen,
                        enter = PhantomMotion.OverlayScreenEnter,
                        exit = PhantomMotion.OverlayScreenExit
                    ) {
                        DownloadsScreen(
                            repository = repository,
                            onBackClick = { isDownloadsOpen = false },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // 3.65 SEARCH SCREEN OVERLAY
                    AnimatedVisibility(
                        visible = isSearchOpen,
                        enter = PhantomMotion.OverlayScreenEnter,
                        exit = PhantomMotion.OverlayScreenExit,
                        modifier = Modifier.zIndex(2f)
                    ) {
                        SearchScreen(
                            repository = repository,
                            onVideoClick = { video: VideoItem ->
                                openVideo(video, pushCurrentToBackStack = activeVideo != null)
                                isPlayerMinimized = false
                            },
                            onChannelClick = { chId: String, chTitle: String ->
                                // Some search results carry only a handle or a name: never open a
                                // blank channel, or the overlay would swallow taps and do nothing.
                                activeChannelId = chId.ifBlank { chTitle }
                                activeChannelTitle = chTitle.ifBlank { chId }
                            },
                            onBackClick = { isSearchOpen = false },
                            isBackInterceptEnabled = false
                        )
                    }

                    // 3.7 OFFLINE MINI PLAYER BAR
                    val offlineTrack by OfflineAudioPlayerManager.currentTrack.collectAsState()
                    LaunchedEffect(offlineTrack) {
                        if (offlineTrack != null && activeVideo != null) {
                            playbackBackStack.clear()
                            playbackForwardStack.clear()
                            activeVideo = null
                            isPlayerMinimized = false
                            isPlayerActivelyPlaying = false
                        }
                    }
                    val hasBottomNav = activeChannelId == null && !isSettingsOpen && !isSearchOpen && !isDownloadsOpen
                    val offlineMiniBottomPadding by animateDpAsState(
                        targetValue = when {
                            !hasBottomNav -> 12.dp
                            isDockCompact -> 62.dp
                            else -> 80.dp
                        },
                        animationSpec = IosSpringSpecs.DockMorphDp,
                        label = "offline_mini_bottom_padding"
                    )
                    AnimatedVisibility(
                        visible = offlineTrack != null && activeVideo == null && !isInPipMode,
                        enter = PhantomMotion.MiniPlayerEnter,
                        exit = PhantomMotion.MiniPlayerExit,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = offlineMiniBottomPadding.coerceAtLeast(0.dp))
                    ) {
                        OfflineMiniPlayer()
                    }

                    // 3.8 MUSIC-ONLY PLAYER (keeps playing after back, shows a mini bar)
                    if (musicQueue.isNotEmpty()) {
                        MusicPlayerScreen(
                            queue = musicQueue,
                            startIndex = musicStartIndex,
                            repository = repository,
                            isOpen = isMusicPlayerOpen,
                            onClose = { isMusicPlayerOpen = false },
                            onOpen = { isMusicPlayerOpen = true },
                            modifier = Modifier.fillMaxSize(),
                            playRequestKey = musicPlayRequestKey
                        )
                    }

                    // 4. PERSISTENT PLAYER (Full screen OR Miniplayer)
                    if (activeVideo != null) {
                        PlayerScreen(
                            video = activeVideo!!,
                            repository = repository,
                            isMinimized = isPlayerMinimized,
                            isInPipMode = isInPipMode,
                            isBottomNavVisible = (activeChannelId == null && !isSettingsOpen && !isSearchOpen && !isDownloadsOpen),
                            isBottomDockCompact = isDockCompact,
                            onMinimize = {
                                isPlayerMinimized = true
                            },
                            onExpand = {
                                isPlayerMinimized = false
                            },
                            onClose = {
                                playbackBackStack.clear()
                                playbackForwardStack.clear()
                                activeVideo = null
                                isPlayerMinimized = false
                                isPlayerActivelyPlaying = false
                            },
                            onPlayNextVideo = { nextVideo: VideoItem ->
                                openVideo(nextVideo, pushCurrentToBackStack = true)
                            },
                            onSelectQueueVideo = { queueVideo: VideoItem, isForward: Boolean ->
                                if (isForward) {
                                    openVideo(queueVideo, pushCurrentToBackStack = true)
                                } else {
                                    OfflineAudioPlayerManager.stop(this@MainActivity)
                                    activeVideo?.let { current ->
                                        playbackForwardStack.removeAll { it.id == current.id }
                                        playbackForwardStack.add(current)
                                    }
                                    if (playbackBackStack.lastOrNull()?.id == queueVideo.id) {
                                        playbackBackStack.removeAt(playbackBackStack.lastIndex)
                                    }
                                    activeVideo = queueVideo
                                }
                            },
                            onPlayPreviousVideo = {
                                if (playbackBackStack.isNotEmpty()) {
                                    activeVideo?.let { current ->
                                        playbackForwardStack.removeAll { it.id == current.id }
                                        playbackForwardStack.add(current)
                                    }
                                    val prevVid = playbackBackStack.removeAt(playbackBackStack.lastIndex)
                                    activeVideo = prevVid
                                    true
                                } else {
                                    false
                                }
                            },
                            onPlayForwardVideo = {
                                if (playbackForwardStack.isNotEmpty()) {
                                    val forwardVid = playbackForwardStack.removeAt(playbackForwardStack.lastIndex)
                                    openVideo(
                                        nextVideo = forwardVid,
                                        pushCurrentToBackStack = true,
                                        fromForwardStack = true
                                    )
                                    true
                                } else {
                                    false
                                }
                            },
                            isVideoInBackStack = { videoId ->
                                playbackBackStack.any { it.id == videoId }
                            },
                            onChannelClick = { chId: String, chTitle: String ->
                                activeChannelId = chId
                                activeChannelTitle = chTitle
                            },
                            onPlaybackActiveChanged = { isActive ->
                                isPlayerActivelyPlaying = isActive
                            },
                            // Full player must sit above the channel/search overlays. The channel
                            // overlay is zIndex(3f); without this a video opened from a channel
                            // played audio behind the still-visible channel screen.
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isPlayerMinimized) 7f else 6f)
                        )
                    }

                    // 5. IN-APP AUTO UPDATE DIALOG
                    if (updateDialogState != null) {
                        UpdateDialog(
                            state = updateDialogState!!,
                            onDismiss = {
                                val isForce = (updateDialogState as? UpdateDialogState.Available)?.info?.isForceUpdate == true ||
                                              (updateDialogState as? UpdateDialogState.Downloading)?.info?.isForceUpdate == true ||
                                              com.phantom.tube.core.config.PhantomConfig.isLocked()
                                if (!isForce) {
                                    updateDialogState = null
                                }
                            },
                            onStartDownload = { info ->
                                scope.launch {
                                    updateDialogState = UpdateDialogState.Downloading(info, 0f)
                                    val file = updateManager.downloadApk(
                                        downloadUrl = info.downloadUrl,
                                        expectedSha256 = info.sha256
                                    ) { progress ->
                                        updateDialogState = UpdateDialogState.Downloading(info, progress)
                                    }
                                    if (file != null && file.exists()) {
                                        if (!updateManager.canInstallApks()) {
                                            updateDialogState = UpdateDialogState.PermissionRequired(
                                                onOpenSettings = {
                                                    updateManager.openInstallPermissionSettings()
                                                }
                                            )
                                        } else {
                                            updateDialogState = null
                                            if (!updateManager.promptInstall(file)) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    localizedContext.getString(R.string.update_dialog_install_failed),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    } else {
                                        updateDialogState = UpdateDialogState.Error(
                                            message = localizedContext.getString(R.string.update_dialog_download_failed),
                                            onRetry = {
                                                updateDialogState = UpdateDialogState.Available(info)
                                            }
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == android.content.Intent.ACTION_MAIN &&
            intent.hasCategory(android.content.Intent.CATEGORY_LAUNCHER)
        ) {
            launcherReopenTick++
        }
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: android.content.Intent?) {
        if (incoming == null) return
        if (incoming.getBooleanExtra(com.phantom.tube.data.download.PhantomDownloader.EXTRA_OPEN_DOWNLOADS, false)) {
            pendingOpenDownloads = true
            incoming.removeExtra(com.phantom.tube.data.download.PhantomDownloader.EXTRA_OPEN_DOWNLOADS)
        }
        val parsed = when (incoming.action) {
            android.content.Intent.ACTION_VIEW -> {
                val dataString = incoming.dataString
                if (!dataString.isNullOrBlank()) {
                    com.phantom.tube.core.util.parseAppLink(dataString)
                } else null
            }
            android.content.Intent.ACTION_SEND -> {
                val sharedText = incoming.getStringExtra(android.content.Intent.EXTRA_TEXT)
                if (!sharedText.isNullOrBlank()) {
                    com.phantom.tube.core.util.extractYouTubeLinkFromText(sharedText)
                } else null
            }
            else -> null
        } ?: return

        when (parsed) {
            is com.phantom.tube.core.util.ParsedAppLink.YouTubeVideo -> {
                openVideo(
                    nextVideo = VideoItem(
                        id = parsed.videoId,
                        title = "",
                        channelTitle = "",
                        thumbnailUrl = "https://i.ytimg.com/vi/${parsed.videoId}/hqdefault.jpg",
                        playlistId = parsed.playlistId
                    ),
                    pushCurrentToBackStack = activeVideo != null
                )
                isPlayerMinimized = false
            }
            is com.phantom.tube.core.util.ParsedAppLink.YouTubeChannel -> {
                pendingDeepLinkChannelId = parsed.channelIdOrHandle
            }
            is com.phantom.tube.core.util.ParsedAppLink.ExternalWebUrl -> {
                // Ignore non-YouTube URLs on MainActivity launch
            }
        }
    }

    private fun requestNotificationPermission() {
        if (hasRequestedNotificationThisSession) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                hasRequestedNotificationThisSession = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Enter Picture-in-Picture only if enabled in preferences and video is actively playing in FULL player mode
        val isAutoPip = (application as? PhantomApp)?.preferences?.autoPipEnabled?.value ?: true
        val shouldEnterPip = isAutoPip && activeVideo != null && !isPlayerMinimized && isPlayerActivelyPlaying
        if (shouldEnterPip && Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            } catch (e: Exception) {
                // Ignore if not supported on specific hardware
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }
}
