package com.phantom.tube.data.repository

import com.phantom.tube.core.database.DownloadDao
import com.phantom.tube.core.database.DownloadEntity
import com.phantom.tube.core.database.FavoriteDao
import com.phantom.tube.core.database.FavoriteEntity
import com.phantom.tube.core.database.RecoDao
import com.phantom.tube.core.database.SearchHistoryDao
import com.phantom.tube.core.database.SearchHistoryEntity
import com.phantom.tube.core.database.SubscriptionDao
import com.phantom.tube.core.database.SubscriptionEntity
import com.phantom.tube.core.database.WatchHistoryDao
import com.phantom.tube.core.database.WatchHistoryEntity
import com.phantom.tube.data.innertube.InnerTubeClient
import com.phantom.tube.data.model.ChannelProfile
import com.phantom.tube.data.model.CommentsResult
import com.phantom.tube.data.model.FeedResult
import com.phantom.tube.data.model.NextQueue
import com.phantom.tube.data.model.SponsorSegment
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.reco.RecoConfig
import com.phantom.tube.data.reco.RecoEngine
import com.phantom.tube.data.reco.RecoPolicy
import com.phantom.tube.data.reco.RecoSignal
import com.phantom.tube.data.settings.PhantomPreferences
import com.phantom.tube.data.sponsorblock.SponsorBlockClient
import kotlinx.coroutines.flow.Flow

import com.phantom.tube.core.util.LocaleHelper
import com.phantom.tube.core.util.RegionHelper
import com.phantom.tube.data.innertube.cache.ChannelAvatarCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PhantomRepository(
    private val innerTubeClient: InnerTubeClient = InnerTubeClient(),
    private val sponsorBlockClient: SponsorBlockClient = SponsorBlockClient(),
    private val watchHistoryDao: WatchHistoryDao,
    private val favoriteDao: FavoriteDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val subscriptionDao: SubscriptionDao,
    private val downloadDao: DownloadDao? = null,
    recoDao: RecoDao? = null,
    val preferences: PhantomPreferences? = null
) {
    private val recoEngine: RecoEngine? = recoDao?.let { RecoEngine(it) }
    private val learnedFullWatchIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    init {
        innerTubeClient.regionCodeProvider = {
            preferences?.contentCountry?.value ?: RegionHelper.resolveDefaultCountry()
        }
        innerTubeClient.languageCodeProvider = {
            preferences?.appLanguage?.value ?: LocaleHelper.resolveDefaultLanguage()
        }
    }
    private fun reorderForRefresh(
        videos: List<VideoItem>,
        refreshNonce: Int,
        excludeLeadIds: Set<String>
    ): List<VideoItem> {
        if (videos.size <= 1 || (refreshNonce <= 0 && excludeLeadIds.isEmpty())) {
            return videos
        }
        val fresh = if (excludeLeadIds.isNotEmpty()) {
            videos.filterNot { it.id in excludeLeadIds }
        } else {
            videos
        }
        val repeated = if (excludeLeadIds.isNotEmpty()) {
            videos.filter { it.id in excludeLeadIds }
        } else {
            emptyList()
        }
        if (refreshNonce <= 0) {
            return fresh + repeated
        }
        val rng = kotlin.random.Random(refreshNonce.toLong() * 7919L + videos.size)
        return if (fresh.isNotEmpty()) {
            val orderedFresh = if (fresh.size > 1) fresh.shuffled(rng) else fresh
            orderedFresh + repeated
        } else {
            val shift = (refreshNonce % videos.size).let { if (it == 0) 1 else it }
            videos.drop(shift) + videos.take(shift)
        }
    }

    /** Broad, rotating queries that add variety to the Home "Semua" feed. */
    private val discoveryQueries = listOf(
        "trending",
        "gaming videos",
        "funny videos",
        "technology",
        "movie trailers",
        "sports highlights",
        "documentary",
        "science explained"
    )

    private fun discoveryQuery(seed: Int): String {
        val index = ((seed % discoveryQueries.size) + discoveryQueries.size) % discoveryQueries.size
        return discoveryQueries[index]
    }

    suspend fun getHomeRecommendations(
        historyIndex: Int = 0,
        continuation: String? = null,
        refreshNonce: Int = 0,
        excludeLeadIds: Set<String> = emptySet()
    ): FeedResult {
        // If we have a direct continuation token from YouTube, load next page
        if (!continuation.isNullOrBlank() && !continuation.startsWith("history_") && !continuation.startsWith("smart_")) {
            val pageResult = innerTubeClient.fetchFeedPage(continuation = continuation)
            if (pageResult.videos.isNotEmpty()) {
                return pageResult.copy(videos = rankVideos(pageResult.videos))
            }
        }

        val country = preferences?.contentCountry?.value ?: RegionHelper.resolveDefaultCountry()
        val defaultQuery = when (country) {
            "GLOBAL" -> "trending global"
            "US" -> "trending us"
            "JP" -> "trending japan"
            "KR" -> "trending korea"
            "GB" -> "trending uk"
            else -> "trending indonesia"
        }

        // 1. Check local watch history for smart weighted recommendation
        val recentWatched = watchHistoryDao.getRecentWatched(limit = 30)
        if (recentWatched.isEmpty()) {
            return getFeedPage(
                query = defaultQuery,
                continuation = continuation,
                refreshNonce = refreshNonce,
                excludeLeadIds = excludeLeadIds
            )
        }

        // 2. Compute affinity clusters based on channel frequency, recency decay, and watch duration
        data class AffinityCluster(
            val key: String,
            val channelTitle: String,
            val channelId: String,
            var score: Double,
            var watchCount: Int,
            var bestVideo: WatchHistoryEntity,
            var latestWatchedAt: Long
        )

        val clusters = mutableMapOf<String, AffinityCluster>()
        val totalHistorySize = recentWatched.size.toDouble().coerceAtLeast(1.0)

        recentWatched.forEachIndexed { index, item ->
            val key = if (item.channelId.isNotBlank()) item.channelId else item.channelTitle.trim().lowercase()
            // Recency factor: newer items have higher weight (1.0 down to 0.4)
            val recencyWeight = 1.0 - (index.toDouble() / totalHistorySize) * 0.6

            // Completion weight: if watched >= 50% duration, factor 1.25; if < 10% (quick click), factor 0.35
            val progressWeight = when {
                item.durationMs > 0 && item.progressFraction >= 0.5f -> 1.25
                item.durationMs > 0 && item.progressFraction < 0.10f -> 0.35
                else -> 1.0
            }

            val itemScore = recencyWeight * progressWeight

            val existing = clusters[key]
            if (existing != null) {
                existing.score += itemScore
                existing.watchCount += 1
                if (item.watchedAt > existing.latestWatchedAt) {
                    existing.latestWatchedAt = item.watchedAt
                    existing.bestVideo = item
                }
            } else {
                clusters[key] = AffinityCluster(
                    key = key,
                    channelTitle = item.channelTitle,
                    channelId = item.channelId,
                    score = itemScore,
                    watchCount = 1,
                    bestVideo = item,
                    latestWatchedAt = item.watchedAt
                )
            }
        }

        val sortedClusters = clusters.values.sortedByDescending { it.score }
        if (sortedClusters.isEmpty()) {
            return getFeedPage(
                query = defaultQuery,
                continuation = continuation,
                refreshNonce = refreshNonce,
                excludeLeadIds = excludeLeadIds
            )
        }

        val seedPool = buildList {
            val seenSeedIds = mutableSetOf<String>()
            sortedClusters.forEach { cluster ->
                if (seenSeedIds.add(cluster.bestVideo.videoId)) {
                    add(cluster.bestVideo)
                }
            }
            recentWatched.forEach { item ->
                if (seenSeedIds.add(item.videoId)) {
                    add(item)
                }
            }
        }
        val maxHistoryPages = seedPool.size.coerceAtMost(10)

        // If the user scrolled past all available history seeds, fallback to trending
        if (historyIndex >= maxHistoryPages) {
            return getFeedPage(
                query = defaultQuery,
                continuation = continuation,
                refreshNonce = refreshNonce,
                excludeLeadIds = excludeLeadIds
            )
        }

        // 3. Determine Seed Targets for this page, rotating on pull-to-refresh
        val effectiveIndex = if (refreshNonce > 0) {
            (historyIndex + refreshNonce) % seedPool.size
        } else {
            historyIndex
        }
        val targetA = seedPool[effectiveIndex]

        // Target B: Exploration or Secondary cluster
        val latestVideo = recentWatched.first()
        val targetB: WatchHistoryEntity? = if (historyIndex == 0 && refreshNonce == 0) {
            if (!latestVideo.channelTitle.equals(targetA.channelTitle, ignoreCase = true) &&
                latestVideo.videoId != targetA.videoId
            ) {
                latestVideo
            } else {
                seedPool.getOrNull(1)
            }
        } else {
            val otherSeeds = (1 until seedPool.size).map { offset ->
                seedPool[(effectiveIndex + offset) % seedPool.size]
            }.filter { it.videoId != targetA.videoId }
            otherSeeds.firstOrNull { !it.channelTitle.equals(targetA.channelTitle, ignoreCase = true) }
                ?: otherSeeds.firstOrNull()
        }

        // 4. Fetch recommendations in parallel, plus a fresh discovery page for variety.
        // Discovery runs on every page (not only the first) so a music-heavy history cannot
        // turn the whole feed into songs.
        val discoveryKey = discoveryQuery(historyIndex * 3 + refreshNonce)
        val recs: Triple<NextQueue?, NextQueue?, List<VideoItem>> = coroutineScope {
            val jobA = async { innerTubeClient.fetchWatchNext(targetA.videoId) }
            val jobB = if (targetB != null && targetB.videoId != targetA.videoId) {
                async { innerTubeClient.fetchWatchNext(targetB.videoId) }
            } else null
            val jobDiscovery = async {
                try {
                    innerTubeClient.fetchFeedPage(query = discoveryKey).videos
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList<VideoItem>()
                }
            }

            Triple(jobA.await(), jobB?.await(), jobDiscovery.await())
        }
        val nextQueueA = recs.first
        val nextQueueB = recs.second
        val discoveryRaw = recs.third

        val rawListA = nextQueueA?.recommendations ?: emptyList()
        val rawListB = nextQueueB?.recommendations ?: emptyList()

        if (rawListA.isEmpty() && rawListB.isEmpty()) {
            return getFeedPage(
                query = defaultQuery,
                continuation = continuation,
                refreshNonce = refreshNonce,
                excludeLeadIds = excludeLeadIds
            )
        }

        // Cache extracted avatars
        rawListA.forEach { v ->
            if (v.channelAvatarUrl.isNotBlank()) ChannelAvatarCache.put(v.channelId, v.channelTitle, v.channelAvatarUrl)
        }
        rawListB.forEach { v ->
            if (v.channelAvatarUrl.isNotBlank()) ChannelAvatarCache.put(v.channelId, v.channelTitle, v.channelAvatarUrl)
        }

        val listA = if (refreshNonce > 0 && rawListA.size > 1) {
            rawListA.shuffled(kotlin.random.Random(refreshNonce.toLong() * 131L + historyIndex))
        } else {
            rawListA
        }
        val listB = if (refreshNonce > 0 && rawListB.size > 1) {
            rawListB.shuffled(kotlin.random.Random(refreshNonce.toLong() * 257L + historyIndex))
        } else {
            rawListB
        }

        val regularVideos = mutableListOf<VideoItem>()
        val seenIds = mutableSetOf<String>()

        // 5. Prepare optional Mix Card (pinned at #1 only on initial load, placed below top items on refresh)
        var mixCardToInsert: VideoItem? = null
        if (historyIndex == 0 && nextQueueA != null && nextQueueA.mixPlaylist.isNotEmpty()) {
            val mixPlaylistId = nextQueueA.playlistId ?: "RD${targetA.videoId}"
            val allowMixOnRefresh = refreshNonce == 0 ||
                (targetA.videoId !in excludeLeadIds && mixPlaylistId !in excludeLeadIds)
            if (allowMixOnRefresh) {
                val mixTitle = nextQueueA.playlistTitle.ifBlank { "Mix - ${targetA.title}" }
                val otherArtists = nextQueueA.mixPlaylist
                    .map { it.channelTitle }
                    .filter { it.isNotBlank() && !it.equals(targetA.channelTitle, ignoreCase = true) }
                    .distinct()
                    .take(2)
                val lang = preferences?.appLanguage?.value ?: LocaleHelper.resolveDefaultLanguage()
                val andMoreText = when (lang) {
                    "en" -> "and more"
                    "es" -> "y más"
                    "ja" -> "ほか"
                    "ru" -> "и др."
                    else -> "dan lainnya"
                }
                val playlistBadgeText = when (lang) {
                    "es" -> "Lista"
                    "ja" -> "再生リスト"
                    "ru" -> "Плейлист"
                    else -> "Playlist"
                }
                val videosCountText = when (lang) {
                    "en" -> "${nextQueueA.mixPlaylist.size} videos"
                    "es" -> "${nextQueueA.mixPlaylist.size} videos"
                    "ja" -> "${nextQueueA.mixPlaylist.size} 本の動画"
                    "ru" -> "${nextQueueA.mixPlaylist.size} видео"
                    else -> "${nextQueueA.mixPlaylist.size} video"
                }
                val mixSubtitle = if (otherArtists.isNotEmpty()) {
                    "${targetA.channelTitle}, ${otherArtists.joinToString(", ")}, $andMoreText"
                } else {
                    targetA.channelTitle
                }
                val resolvedAvatar = nextQueueA.currentVideo.channelAvatarUrl.ifBlank {
                    ChannelAvatarCache.get(targetA.channelId, targetA.channelTitle) ?: ""
                }
                mixCardToInsert = VideoItem(
                    id = targetA.videoId,
                    title = mixTitle,
                    channelTitle = mixSubtitle,
                    channelId = targetA.channelId,
                    thumbnailUrl = targetA.thumbnailUrl,
                    channelAvatarUrl = resolvedAvatar,
                    durationText = playlistBadgeText,
                    viewCountText = videosCountText,
                    publishedTimeText = "YouTube Mix",
                    playlistId = mixPlaylistId,
                    isPlaylist = true
                )
                seenIds.add("playlist_$mixPlaylistId")
            }
        }

        // 6. Smart Interleaving (Weighted Blending: 65% Core Interest, 35% Exploration)
        var idxA = 0
        var idxB = 0
        while (idxA < listA.size || idxB < listB.size) {
            repeat(2) {
                if (idxA < listA.size) {
                    val item = listA[idxA++]
                    if (seenIds.add(item.id)) {
                        regularVideos.add(item)
                    }
                }
            }
            if (idxB < listB.size) {
                val item = listB[idxB++]
                if (seenIds.add(item.id)) {
                    regularVideos.add(item)
                }
            }
        }

        val prioritizedVideos = if (excludeLeadIds.isNotEmpty()) {
            regularVideos.filterNot { it.id in excludeLeadIds } +
                regularVideos.filter { it.id in excludeLeadIds }
        } else {
            regularVideos
        }

        val blendedVideos = prioritizedVideos.toMutableList()
        if (mixCardToInsert != null) {
            val insertIndex = if (refreshNonce == 0) 0 else minOf(2, blendedVideos.size)
            blendedVideos.add(insertIndex, mixCardToInsert)
        }

        val nextToken = if (historyIndex + 1 < maxHistoryPages) {
            "history_${historyIndex + 1}"
        } else {
            "feed_start"
        }

        // 7. Variety: mix in different channels from the discovery page so Home never shows
        // the same kind of video again and again. Discovery videos from another category than
        // the dominant one (e.g. music after a listening session) go first; then one follows
        // every 2 core ones so the feed alternates topics.
        val categoryCounts = blendedVideos.groupingBy { RecoEngine.categorize(it) }.eachCount()
        val dominantCategory = categoryCounts.maxByOrNull { it.value }
            ?.takeIf { it.value * 2 >= blendedVideos.size.coerceAtLeast(1) }
            ?.key
        val usedChannels = blendedVideos
            .map { it.channelTitle.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toMutableSet()
        val freshPicks = mutableListOf<VideoItem>()
        val sameTopicPicks = mutableListOf<VideoItem>()
        for (candidate in discoveryRaw) {
            if (freshPicks.size >= 14) break
            if (candidate.id.isBlank() || candidate.isPlaylist) continue
            if (candidate.id in seenIds) continue
            val isDominant = dominantCategory != null && RecoEngine.categorize(candidate) == dominantCategory
            if (isDominant && sameTopicPicks.size >= 4) continue
            val channelKey = candidate.channelTitle.trim().lowercase()
            if (channelKey.isBlank() || !usedChannels.add(channelKey)) continue
            if (isDominant) sameTopicPicks.add(candidate) else freshPicks.add(candidate)
        }
        val varietyPicks = (freshPicks + sameTopicPicks).take(14)
        val finalVideos = if (varietyPicks.isEmpty()) {
            blendedVideos.toList()
        } else {
            val mixed = mutableListOf<VideoItem>()
            var pickIndex = 0
            blendedVideos.forEachIndexed { index, video ->
                mixed.add(video)
                if ((index + 1) % 2 == 0 && pickIndex < varietyPicks.size) {
                    mixed.add(varietyPicks[pickIndex++])
                }
            }
            while (pickIndex < varietyPicks.size) mixed.add(varietyPicks[pickIndex++])
            mixed
        }

        return FeedResult(videos = rankVideos(finalVideos), continuationToken = nextToken)
    }

    suspend fun getFeedPage(
        query: String? = null,
        continuation: String? = null,
        refreshNonce: Int = 0,
        excludeLeadIds: Set<String> = emptySet()
    ): FeedResult {
        val result = innerTubeClient.fetchFeedPage(query = query, continuation = continuation)
        if (refreshNonce > 0 && continuation.isNullOrBlank() && result.videos.size > 1) {
            return result.copy(
                videos = rankVideos(
                    reorderForRefresh(
                        videos = result.videos,
                        refreshNonce = refreshNonce,
                        excludeLeadIds = excludeLeadIds
                    )
                )
            )
        }
        return result.copy(videos = rankVideos(result.videos))
    }

    suspend fun getFeed(query: String = "trending"): List<VideoItem> {
        return innerTubeClient.fetchFeed(query)
    }

    /**
     * Original YouTube Home feed (logged-out view of FEwhat_to_watch): recommended videos and
     * the YouTube Shorts shelf, as YouTube serves them. This is the default Home feed.
     */
    suspend fun getHomeFeed(continuation: String? = null): FeedResult {
        if (!continuation.isNullOrBlank()) {
            return innerTubeClient.fetchHomeFeed(continuation = continuation)
        }
        val home = try {
            innerTubeClient.fetchHomeFeed()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            FeedResult()
        }
        if (home.videos.isNotEmpty()) return home
        // Fallback: YouTube search feed (original YouTube results) when browse home fails.
        val country = preferences?.contentCountry?.value ?: RegionHelper.resolveDefaultCountry()
        val query = when (country) {
            "GLOBAL" -> "trending global"
            "US" -> "trending us"
            "JP" -> "trending japan"
            "KR" -> "trending korea"
            "GB" -> "trending uk"
            "ID" -> "trending indonesia"
            else -> "trending"
        }
        val fallback = innerTubeClient.fetchFeedPage(query = query)
        return FeedResult(
            videos = fallback.videos,
            channels = fallback.channels,
            continuationToken = fallback.continuationToken,
            errorMessage = fallback.errorMessage ?: home.errorMessage
        )
    }

    /** Shorts for the Home shelf, directly from YouTube's Shorts feed. */
    suspend fun getHomeShorts(limit: Int = 12): List<VideoItem> {
        val result = try {
            innerTubeClient.fetchShortsFeedPage(query = "#shorts")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            FeedResult()
        }
        return result.videos.filter { it.id.isNotBlank() }.take(limit)
    }

    suspend fun search(query: String): List<VideoItem> {
        return innerTubeClient.search(query)
    }

    suspend fun searchPage(
        query: String? = null,
        params: String? = null,
        continuation: String? = null
    ): FeedResult {
        return innerTubeClient.searchPage(query, params, continuation)
    }

    /** Shorts feed page. Only the Shorts shelf of the response is used, never long videos. */
    suspend fun shortsPage(continuation: String? = null): FeedResult {
        return innerTubeClient.fetchShortsFeedPage(
            query = "#shorts",
            continuation = continuation
        )
    }

    /** Queries mixed for the reels-style Shorts feed. No long-video watch history is used. */
    private val reelsQueries = listOf(
        "trending shorts",
        "viral shorts",
        "funny shorts",
        "dance shorts",
        "#shorts",
        "new shorts",
        "youtube shorts",
        "comedy shorts",
        "music shorts",
        "gaming shorts",
        "sports shorts",
        "food shorts"
    )

    /** Shorts already served in this app session, so they never come back. */
    private val servedShortIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** Shorts the user already watched (persisted watch history). */
    private suspend fun watchedShortIds(): Set<String> = try {
        watchHistoryDao.getRecentWatched(limit = 500).map { it.videoId }.toSet()
    } catch (_: Exception) {
        emptySet()
    }

    /**
     * Reels-style Shorts feed: mixes several Shorts queries so the feed stays fresh and never
     * fills up with the long videos the user watched. Only the Shorts shelf is used.
     * Watched shorts and shorts already served in this session are always removed.
     */
    suspend fun getReelsPage(continuation: String? = null): FeedResult {
        val excluded = watchedShortIds() + servedShortIds
        if (!continuation.isNullOrBlank()) {
            val page = shortsPage(continuation)
            val fresh = page.videos.filter { it.id.isNotBlank() && it.id !in excluded }
            fresh.forEach { servedShortIds.add(it.id) }
            return page.copy(videos = fresh)
        }
        val excludedNow = excluded.toMutableSet()
        var lastError: String? = null
        repeat(3) {
            val queries = reelsQueries.shuffled().take(3)
            val batches = coroutineScope {
                queries.map { query ->
                    async {
                        try {
                            innerTubeClient.fetchShortsFeedPage(query = query)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            FeedResult()
                        }
                    }
                }.awaitAll()
            }
            if (batches.none { it.videos.isNotEmpty() }) {
                lastError = batches.firstOrNull { !it.errorMessage.isNullOrBlank() }?.errorMessage
            }
            val lists = batches.map { it.videos }.filter { it.isNotEmpty() }
            val merged = LinkedHashMap<String, VideoItem>()
            val longest = lists.maxOfOrNull { it.size } ?: 0
            for (index in 0 until longest) {
                for (list in lists) {
                    val video = list.getOrNull(index) ?: continue
                    if (video.id.isBlank() || video.id in excludedNow) continue
                    if (merged.putIfAbsent(video.id, video) == null) {
                        excludedNow.add(video.id)
                    }
                }
            }
            if (merged.isNotEmpty()) {
                servedShortIds.addAll(merged.keys)
                return FeedResult(
                    videos = merged.values.toList(),
                    continuationToken = batches.firstOrNull { !it.continuationToken.isNullOrBlank() }?.continuationToken
                )
            }
            // Nothing fresh in this batch: follow one continuation page if YouTube gave one.
            val token = batches.firstOrNull { !it.continuationToken.isNullOrBlank() }?.continuationToken
            if (!token.isNullOrBlank()) {
                val next = shortsPage(token)
                val freshNext = next.videos.filter { it.id.isNotBlank() && it.id !in excludedNow }
                if (freshNext.isNotEmpty()) {
                    servedShortIds.addAll(freshNext.map { it.id })
                    return next.copy(videos = freshNext)
                }
            }
        }
        return FeedResult(videos = emptyList(), errorMessage = lastError ?: "No fresh shorts")
    }

    /**
     * Shorts feed with a personal boost: shorts from the channels the user watches most go first.
     */
    suspend fun getPersonalizedShortsPage(continuation: String? = null): FeedResult {
        val base = shortsPage(continuation)
        if (!continuation.isNullOrBlank()) return base
        val recent = try {
            watchHistoryDao.getRecentWatched(limit = 15)
        } catch (_: Exception) {
            emptyList()
        }
        if (recent.isEmpty()) return base
        val topChannels = recent
            .map { it.channelTitle.trim() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(2)
        if (topChannels.isEmpty()) return base
        val personal = coroutineScope {
            topChannels.map { channel ->
                async {
                    try {
                        innerTubeClient.fetchShortsFeedPage(query = "#shorts $channel").videos
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll()
        }.flatten()
        if (personal.isEmpty()) return base
        val watchedIds = recent.map { it.videoId }.toSet()
        val merged = LinkedHashMap<String, VideoItem>()
        personal.forEach { video -> merged[video.id] = video }
        base.videos.forEach { video ->
            if (video.id !in watchedIds) merged.putIfAbsent(video.id, video)
        }
        if (merged.size <= base.videos.size) return base
        return base.copy(videos = merged.values.toList())
    }

    /**
     * Music feed. A null [query] means "For you": songs from the channels the user watches most.
     * Results from watched channels move to the front for named genres too.
     */
    suspend fun getMusicFeed(query: String? = null): List<VideoItem> {
        val recent = try {
            watchHistoryDao.getRecentWatched(limit = 15)
        } catch (_: Exception) {
            emptyList()
        }
        val topChannels = recent
            .map { it.channelTitle.trim() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(2)

        val results = if (query.isNullOrBlank()) {
            val personal = if (topChannels.isEmpty()) emptyList() else coroutineScope {
                topChannels.map { channel ->
                    async {
                        try {
                            innerTubeClient.search("$channel songs")
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                }.awaitAll()
            }.flatten()
            if (personal.isEmpty()) innerTubeClient.search("trending songs") else personal
        } else {
            innerTubeClient.search(query)
        }
        if (results.isEmpty()) return emptyList()
        val preferredChannels = topChannels.map { it.lowercase() }.toSet()
        val (boosted, rest) = results
            .filter { isSongItem(it) }
            .partition { video ->
                video.channelTitle.trim().lowercase() in preferredChannels
            }
        return (boosted + rest)
            .distinctBy { it.id }
            .filter { it.id.isNotBlank() && !it.isPlaylist }
    }

    private val nonSongTitleKeywords = listOf(
        "full movie", "full film", "full video song", "movie", "film", "trailer", "teaser",
        "episode", "podcast", "interview", "reaction", "review", "behind the scenes",
        "making of", "tutorial", "how to", "lesson", "exclusive scene", "web series",
        "vlog", "shorts", "jukebox", "nonstop", "non stop", "compilation", "playlist",
        "mashup", "live stream", "highlights", "match", "gameplay", "news"
    )

    private val nonSongChannelKeywords = listOf(
        "movies", "movie", "films", "film", "cinema", "comedy", "news", "gaming",
        "games", "sports", "podcast", "serial", "drama", "trailer", "clips", "highlights"
    )

    /** Parses "m:ss", "mm:ss" or "h:mm:ss" into seconds. */
    private fun parseDurationSeconds(text: String): Long {
        val parts = text.trim().split(":").mapNotNull { it.trim().toLongOrNull() }
        if (parts.isEmpty() || parts.size > 3) return 0L
        return when (parts.size) {
            1 -> parts[0]
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0L
        }
    }

    /**
     * Music tab must show songs only: no movies, episodes, podcasts, live streams or long
     * compilations. Song-like videos are 30 seconds to 15 minutes long and do not use
     * non-song keywords in the title or channel name.
     */
    private fun isSongItem(video: VideoItem): Boolean {
        if (video.isPlaylist || video.isShort) return false
        val title = video.title.trim().lowercase()
        if (title.isBlank()) return false
        if (nonSongTitleKeywords.any { title.contains(it) }) return false
        val channel = video.channelTitle.trim().lowercase()
        if (channel.isNotBlank() && nonSongChannelKeywords.any { channel.contains(it) }) return false
        val seconds = if (video.durationSeconds > 0L) {
            video.durationSeconds
        } else {
            parseDurationSeconds(video.durationText)
        }
        if (seconds <= 0L) return false
        return seconds in 30L..900L
    }

    suspend fun getSuggestions(query: String): List<String> {
        return innerTubeClient.fetchSuggestions(query)
    }

    suspend fun getDetailedSuggestions(query: String): List<com.phantom.tube.data.model.SuggestionItem> {
        return innerTubeClient.fetchDetailedSuggestions(query)
    }

    suspend fun getWatchNext(videoId: String, playlistId: String? = null): NextQueue? {
        return innerTubeClient.fetchWatchNext(videoId, playlistId)
    }

    private val commentsCache = java.util.concurrent.ConcurrentHashMap<String, CommentsResult>()

    fun clearCommentsCache() {
        commentsCache.clear()
    }

    suspend fun getComments(continuationToken: String): CommentsResult {
        commentsCache[continuationToken]?.let { return it }
        val result = innerTubeClient.fetchComments(continuationToken)
        if (result.comments.isNotEmpty()) {
            if (commentsCache.size >= 4) {
                commentsCache.clear()
            }
            commentsCache[continuationToken] = result
        }
        return result
    }

    suspend fun getMoreRecommendations(
        video: VideoItem,
        continuation: String? = null
    ): FeedResult {
        // 1. Try YouTube official watch next continuation if available
        if (!continuation.isNullOrBlank() && !continuation.startsWith("search_fallback_")) {
            val result = innerTubeClient.fetchWatchNextContinuation(continuation, currentVideoId = video.id)
            if (result.videos.isNotEmpty()) {
                return result
            }
        }

        // 2. Intelligent related content fallback
        val searchQuery = "${video.title} ${video.channelTitle}".trim().ifBlank { video.title }
        val searchContinuation = if (continuation?.startsWith("search_fallback_") == true) {
            continuation.removePrefix("search_fallback_")
        } else null

        val feedResult = innerTubeClient.fetchFeedPage(query = searchQuery, continuation = searchContinuation)
        val filtered = feedResult.videos.filter { it.id != video.id }
        val nextToken = feedResult.continuationToken?.let { "search_fallback_$it" }
        return FeedResult(videos = filtered, continuationToken = nextToken)
    }

    suspend fun getSponsorSegments(videoId: String): List<SponsorSegment> {
        if (preferences?.sponsorBlockEnabled?.value == false) {
            return emptyList()
        }
        return sponsorBlockClient.getSkipSegments(videoId)
    }

    // Search History
    fun getSearchHistory(limit: Int = 25): Flow<List<SearchHistoryEntity>> {
        return searchHistoryDao.getRecentHistory(limit)
    }

    suspend fun saveSearchQuery(query: String) {
        if (query.isNotBlank()) {
            searchHistoryDao.insertOrUpdate(SearchHistoryEntity(query = query.trim()))
            learnSearch(query.trim())
        }
    }

    suspend fun deleteSearchQuery(query: String) {
        searchHistoryDao.delete(query)
    }

    suspend fun clearSearchHistory() {
        searchHistoryDao.clearAll()
    }

    // Watch History
    fun getWatchHistory(): Flow<List<WatchHistoryEntity>> {
        return watchHistoryDao.getAllHistory()
    }

    suspend fun recordWatch(
        video: VideoItem,
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        if (preferences?.pauseWatchHistory?.value == true) {
            return
        }
        val existing = watchHistoryDao.getEntry(video.id)
        val resolvedTitle = video.title.ifBlank { existing?.title.orEmpty() }
        val resolvedChannelTitle = video.channelTitle.ifBlank { existing?.channelTitle.orEmpty() }
        val resolvedChannelId = video.channelId.ifBlank { existing?.channelId.orEmpty() }
        val resolvedThumb = video.thumbnailUrl.ifBlank { existing?.thumbnailUrl.orEmpty() }
        val resolvedDurationText = video.durationText.ifBlank { existing?.durationText.orEmpty() }
        val resolvedDurationMs = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L)
        if (resolvedTitle.isBlank() && positionMs <= 0L) {
            return
        }
        watchHistoryDao.insertOrUpdate(
            WatchHistoryEntity(
                videoId = video.id,
                title = resolvedTitle,
                channelTitle = resolvedChannelTitle,
                channelId = resolvedChannelId,
                thumbnailUrl = resolvedThumb,
                durationText = resolvedDurationText,
                lastPositionMs = positionMs,
                durationMs = resolvedDurationMs,
                watchedAt = System.currentTimeMillis()
            )
        )
        // Full watch (80%+) feeds the taste profile once per video per session.
        val fraction = if (resolvedDurationMs > 0L) positionMs.toFloat() / resolvedDurationMs.toFloat() else 0f
        if (fraction >= 0.8f && learnedFullWatchIds.add(video.id)) {
            val resolved = video.copy(
                title = resolvedTitle,
                channelTitle = resolvedChannelTitle,
                channelId = resolvedChannelId
            )
            learnVideo(resolved, RecoSignal.WATCH_FULL)
        }
    }

    suspend fun getLastPosition(videoId: String): Long {
        val entry = watchHistoryDao.getEntry(videoId) ?: return 0L
        val duration = entry.durationMs
        val lastPos = entry.lastPositionMs
        // If video was finished, or within 10s of end, or >= 90% watched, or < 5s: start fresh at 0
        if (duration > 0L) {
            if (lastPos >= duration - 10000L || (lastPos.toFloat() / duration.toFloat()) >= 0.90f) {
                return 0L
            }
        }
        if (lastPos < 5000L) {
            return 0L
        }
        return lastPos
    }

    suspend fun resetWatchPosition(videoId: String) {
        watchHistoryDao.getEntry(videoId)?.let { entry ->
            watchHistoryDao.insertOrUpdate(entry.copy(lastPositionMs = 0L))
        }
    }

    suspend fun deleteHistoryItem(videoId: String) {
        watchHistoryDao.delete(videoId)
    }

    suspend fun clearWatchHistory() {
        watchHistoryDao.clearAll()
    }

    // Favorites
    fun getFavorites(): Flow<List<FavoriteEntity>> {
        return favoriteDao.getAllFavorites()
    }

    fun isFavorite(videoId: String): Flow<Boolean> {
        return favoriteDao.isFavorite(videoId)
    }

    suspend fun toggleFavorite(video: VideoItem, isFav: Boolean) {
        if (isFav) {
            favoriteDao.delete(video.id)
        } else {
            favoriteDao.insert(
                FavoriteEntity(
                    videoId = video.id,
                    title = video.title,
                    channelTitle = video.channelTitle,
                    channelId = video.channelId,
                    thumbnailUrl = video.thumbnailUrl,
                    durationText = video.durationText
                )
            )
            learnVideo(video, RecoSignal.LIKE)
        }
    }

    // ==========================================
    // ON-DEVICE RECOMMENDATIONS
    // ==========================================

    val recoTaste: Flow<List<com.phantom.tube.core.database.TopicWeight>> =
        recoEngine?.taste ?: kotlinx.coroutines.flow.flowOf(emptyList())

    private suspend fun rankVideos(videos: List<VideoItem>): List<VideoItem> {
        val engine = recoEngine ?: return videos
        if (videos.isEmpty()) return videos
        val prefs = preferences
        val blockedChannels = prefs?.recoBlockedChannels?.value.orEmpty().flatMap { entry ->
            val parts = entry.split("|", limit = 2)
            listOf(parts[0], parts.getOrNull(1).orEmpty()).filter { it.isNotBlank() }
        }.map { it.lowercase() }.toSet()
        val watchedIds = try {
            watchHistoryDao.getRecentWatched(limit = 200).map { it.videoId }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
        val config = RecoConfig(
            personalized = prefs?.recoPersonalized?.value ?: false,
            diversity = prefs?.recoDiversity?.value ?: 0.5f,
            halfLifeDays = prefs?.recoHalfLifeDays?.value ?: 14,
            contextAware = prefs?.recoContextAware?.value ?: false,
            blockedChannels = blockedChannels,
            blockedTopics = prefs?.recoBlockedTopics?.value.orEmpty(),
            watchedIds = watchedIds
        )
        return try {
            engine.rank(videos, config)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            videos
        }
    }

    private fun canLearn(signal: RecoSignal): Boolean {
        val prefs = preferences
        return RecoPolicy.shouldLearn(
            personalized = prefs?.recoPersonalized?.value ?: false,
            pauseLearning = prefs?.recoPauseLearning?.value ?: false,
            pauseWatchHistory = prefs?.pauseWatchHistory?.value ?: false,
            signal = signal,
            learnFromWatch = prefs?.recoLearnWatch?.value ?: true,
            learnFromSearch = prefs?.recoLearnSearch?.value ?: true,
            learnFromLikes = prefs?.recoLearnLikes?.value ?: true
        )
    }

    suspend fun learnVideo(video: VideoItem, signal: RecoSignal) {
        val engine = recoEngine ?: return
        if (!canLearn(signal)) return
        engine.learn(video, signal, contextAware = preferences?.recoContextAware?.value ?: false)
    }

    suspend fun learnSearch(query: String) {
        val engine = recoEngine ?: return
        if (query.isBlank() || !canLearn(RecoSignal.SEARCH)) return
        engine.learnQuery(query, RecoSignal.SEARCH, contextAware = preferences?.recoContextAware?.value ?: false)
    }

    /** Player switched away from a video after only a few seconds. */
    suspend fun learnEarlySkip(video: VideoItem) {
        learnVideo(video, RecoSignal.SKIP)
    }

    suspend fun notInterested(video: VideoItem) {
        recoEngine?.hideVideo(video.id)
        learnVideo(video, RecoSignal.NOT_INTERESTED)
    }

    suspend fun dontRecommendChannel(video: VideoItem) {
        val channelKey = RecoEngine.channelKeyOf(video)
        preferences?.addRecoBlockedChannel(channelKey, video.channelTitle)
        recoEngine?.hideVideo(video.id)
        learnVideo(video, RecoSignal.NOT_INTERESTED)
    }

    suspend fun showLessLikeThis(video: VideoItem) {
        recoEngine?.hideVideo(video.id)
        learnVideo(video, RecoSignal.SHOW_LESS)
    }

    suspend fun adjustRecoTopic(key: String, delta: Float) {
        recoEngine?.adjustKey(key, delta)
    }

    suspend fun deleteRecoTopic(key: String) {
        recoEngine?.deleteKey(key)
    }

    suspend fun resetRecoProfile() {
        recoEngine?.clearAll()
    }

    suspend fun exportRecoProfile(): String = recoEngine?.exportJson() ?: ""

    suspend fun importRecoProfile(json: String) {
        recoEngine?.importJson(json)
    }

    private val directStreamCache = java.util.concurrent.ConcurrentHashMap<
        String,
        Pair<com.phantom.tube.data.innertube.DirectStream, Long>
    >()

    private fun getFreshCachedDirectStream(videoId: String): com.phantom.tube.data.innertube.DirectStream? {
        val cached = directStreamCache[videoId] ?: return null
        if (System.currentTimeMillis() - cached.second > 3L * 60 * 60 * 1000) {
            directStreamCache.remove(videoId)
            return null
        }
        return cached.first
    }

    fun getCachedDirectStream(videoId: String): com.phantom.tube.data.innertube.DirectStream? =
        getFreshCachedDirectStream(videoId)

    /** Direct progressive stream for videos whose embed player is restricted (101/150). */
    suspend fun resolveDirectStream(videoId: String): com.phantom.tube.data.innertube.DirectStream? {
        getFreshCachedDirectStream(videoId)?.let { return it }
        return try {
            val stream = innerTubeClient.fetchDirectStream(videoId)
            if (stream != null) {
                directStreamCache[videoId] = stream to System.currentTimeMillis()
            }
            stream
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Resolve direct streams ahead of time so the next Short plays at once. */
    suspend fun prefetchDirectStreams(videoIds: List<String>) {
        val targets = videoIds.filter { it.isNotBlank() && getFreshCachedDirectStream(it) == null }
        if (targets.isEmpty()) return
        // Resolve all next reels in parallel, so a swipe starts at once.
        coroutineScope {
            targets.forEach { id ->
                launch {
                    try {
                        val stream = innerTubeClient.fetchDirectStream(id)
                        if (stream != null) {
                            directStreamCache[id] = stream to System.currentTimeMillis()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    // Subscriptions
    @Volatile
    private var subscriptionFeedCacheKey: String = ""
    @Volatile
    private var subscriptionFeedCacheTimestampMs: Long = 0L
    @Volatile
    private var subscriptionFeedCacheVideos: List<VideoItem> = emptyList()

    private fun invalidateSubscriptionFeedCache() {
        subscriptionFeedCacheKey = ""
        subscriptionFeedCacheTimestampMs = 0L
        subscriptionFeedCacheVideos = emptyList()
    }

    fun getSubscriptions(): Flow<List<SubscriptionEntity>> {
        return subscriptionDao.getAllSubscriptions()
    }

    fun isSubscribed(channelId: String): Flow<Boolean> {
        return subscriptionDao.isSubscribed(channelId)
    }

    suspend fun subscribe(subscription: SubscriptionEntity) {
        subscriptionDao.insert(subscription)
        invalidateSubscriptionFeedCache()
    }

    suspend fun unsubscribe(channelId: String) {
        subscriptionDao.delete(channelId)
        invalidateSubscriptionFeedCache()
    }

    suspend fun getSubscriptionFeed(
        subscriptions: List<SubscriptionEntity>,
        forceRefresh: Boolean = false
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        if (subscriptions.isEmpty()) {
            invalidateSubscriptionFeedCache()
            return@withContext emptyList()
        }

        val targetChannels = subscriptions.take(15)
        val country = preferences?.contentCountry?.value ?: RegionHelper.resolveDefaultCountry()
        val lang = preferences?.appLanguage?.value ?: LocaleHelper.resolveDefaultLanguage()
        val cacheKey = buildString {
            append(targetChannels.map { it.channelId.ifBlank { it.channelTitle } }.sorted().joinToString("|"))
            append("::$country::$lang")
        }

        val now = System.currentTimeMillis()
        if (!forceRefresh &&
            subscriptionFeedCacheKey == cacheKey &&
            subscriptionFeedCacheVideos.isNotEmpty() &&
            now - subscriptionFeedCacheTimestampMs < SUBSCRIPTION_FEED_TTL_MS
        ) {
            return@withContext subscriptionFeedCacheVideos
        }

        val results = coroutineScope {
            targetChannels.map { sub ->
                async {
                    val channelVideos = mutableListOf<VideoItem>()
                    try {
                        val targetId = sub.channelId.ifBlank { sub.channelTitle }
                        val chanProfile = getChannel(targetId)
                        if (chanProfile != null) {
                            if (chanProfile.videos.isNotEmpty()) {
                                channelVideos.addAll(chanProfile.videos)
                            }
                            if (chanProfile.homeVideos.isNotEmpty()) {
                                channelVideos.addAll(chanProfile.homeVideos)
                            }
                            if (chanProfile.featuredVideo != null) {
                                channelVideos.add(chanProfile.featuredVideo)
                            }
                            if (channelVideos.isEmpty() && !chanProfile.videoTabParams.isNullOrBlank()) {
                                val vTabRes = getChannel(targetId, params = chanProfile.videoTabParams)
                                if (vTabRes != null && vTabRes.videos.isNotEmpty()) {
                                    channelVideos.addAll(vTabRes.videos)
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                    channelVideos.map { v ->
                        v.copy(
                            channelTitle = v.channelTitle.ifBlank { sub.channelTitle },
                            channelAvatarUrl = v.channelAvatarUrl.ifBlank { sub.channelAvatarUrl },
                            channelId = v.channelId.ifBlank { sub.channelId }
                        )
                    }.take(6)
                }
            }.awaitAll()
        }

        val maxPerChan = results.maxOfOrNull { it.size } ?: 0
        val interleaved = ArrayList<VideoItem>()
        for (i in 0 until maxPerChan) {
            for (chanList in results) {
                if (i < chanList.size) {
                    interleaved.add(chanList[i])
                }
            }
        }
        val deduplicated = interleaved.distinctBy { it.id }
        if (deduplicated.isNotEmpty()) {
            subscriptionFeedCacheKey = cacheKey
            subscriptionFeedCacheTimestampMs = System.currentTimeMillis()
            subscriptionFeedCacheVideos = deduplicated
        }
        deduplicated
    }

    companion object {
        private const val SUBSCRIPTION_FEED_TTL_MS = 5 * 60 * 1000L
    }

    // Channel profile & videos
    suspend fun getChannel(
        channelId: String,
        params: String? = null,
        continuation: String? = null
    ): ChannelProfile? {
        return innerTubeClient.fetchChannel(channelId = channelId, params = params, continuation = continuation)
    }

    suspend fun getChannelVideosContinuation(continuation: String): FeedResult {
        return innerTubeClient.fetchChannelVideosContinuation(continuation)
    }

    // Downloads
    fun getDownloads(): Flow<List<DownloadEntity>> {
        return downloadDao?.getAllDownloads() ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }

    fun isDownloaded(videoId: String): Flow<Boolean> {
        return downloadDao?.isDownloaded(videoId) ?: kotlinx.coroutines.flow.flowOf(false)
    }

    suspend fun saveDownload(entity: DownloadEntity) {
        downloadDao?.insert(entity)
    }

    suspend fun deleteDownload(id: String) {
        downloadDao?.delete(id)
    }
}
