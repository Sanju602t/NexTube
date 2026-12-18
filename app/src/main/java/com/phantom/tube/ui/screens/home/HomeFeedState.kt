package com.phantom.tube.ui.screens.home

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.phantom.tube.data.model.VideoItem

/**
 * Home feed state that lives above the tab pager, so switching tabs (or the pager disposing the
 * Home page) keeps the feed and scroll position, like YouTube. Created once in MainActivity.
 */
@Stable
class HomeFeedState {
    var selectedCategory by mutableStateOf("Semua")
    var videos by mutableStateOf<List<VideoItem>>(emptyList())
    /** Shorts shelf shown on Home, like the YouTube app. */
    var homeShorts by mutableStateOf<List<VideoItem>>(emptyList())
    var continuationToken by mutableStateOf<String?>(null)
    var homeRefreshNonce by mutableIntStateOf(0)

    /** When the current feed was last fetched successfully, and for which category/country/lang. */
    var lastLoadedAtMs by mutableLongStateOf(0L)
    var loadedKey by mutableStateOf("")

    val gridState = LazyGridState()

    /** Home tab tapped while already on Home: 1st tap scrolls to top, 2nd tap (at top) refreshes. */
    var reselectTick by mutableIntStateOf(0)
    var handledReselectTick = 0

    /** App icon re-open: go back to the top of Home (no forced refresh). */
    var scrollTopTick by mutableIntStateOf(0)
    var handledScrollTopTick = 0

    fun isStale(now: Long = System.currentTimeMillis()): Boolean =
        lastLoadedAtMs == 0L || now - lastLoadedAtMs > HOME_FEED_STALE_MS

    companion object {
        /** Feed older than this gets refreshed when the user comes back to Home / the app. */
        const val HOME_FEED_STALE_MS = 15 * 60 * 1000L
    }
}
