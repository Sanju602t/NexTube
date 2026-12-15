package com.phantom.tube.data.reco

import com.phantom.tube.core.database.RecoDao
import com.phantom.tube.core.database.TopicWeight
import com.phantom.tube.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import java.util.Calendar

/** Signals that move the taste profile. */
enum class RecoSignal(val delta: Float) {
    WATCH_FULL(3f),
    LIKE(4f),
    SEARCH(2f),
    SKIP(-2f),
    NOT_INTERESTED(-5f),
    SHOW_LESS(-5f),
    BOOST_TOPIC(5f)
}

/** User settings snapshot used by the engine. Pure data so it is easy to unit test. */
data class RecoConfig(
    val personalized: Boolean = true,
    val diversity: Float = 0.5f,
    val halfLifeDays: Int = 14,
    val contextAware: Boolean = false,
    val maxCategoryShare: Float = shareForDiversity(diversity),
    val exploreEvery: Int = exploreForDiversity(diversity),
    val blockedChannels: Set<String> = emptySet(),
    val blockedTopics: Set<String> = emptySet(),
    val watchedIds: Set<String> = emptySet(),
    val nowMs: Long = System.currentTimeMillis(),
    val calendar: Calendar? = null
) {
    companion object {
        /** Focused (0) -> 0.8, Explorative (1) -> 0.3. */
        fun shareForDiversity(diversity: Float): Float {
            val d = diversity.coerceIn(0f, 1f)
            return 0.8f - 0.5f * d
        }

        /** Focused (0) -> 20, Explorative (1) -> 5. */
        fun exploreForDiversity(diversity: Float): Int {
            val d = diversity.coerceIn(0f, 1f)
            return (20f - 15f * d).roundToInt().coerceIn(5, 20)
        }
    }
}

/** Gate that decides whether a signal may be learned. Mirrors the privacy rules. */
object RecoPolicy {
    fun shouldLearn(
        personalized: Boolean,
        pauseLearning: Boolean,
        pauseWatchHistory: Boolean,
        signal: RecoSignal,
        learnFromWatch: Boolean,
        learnFromSearch: Boolean,
        learnFromLikes: Boolean
    ): Boolean {
        if (!personalized || pauseLearning || pauseWatchHistory) return false
        return when (signal) {
            RecoSignal.WATCH_FULL, RecoSignal.SKIP -> learnFromWatch
            RecoSignal.SEARCH -> learnFromSearch
            RecoSignal.LIKE -> learnFromLikes
            RecoSignal.NOT_INTERESTED, RecoSignal.SHOW_LESS, RecoSignal.BOOST_TOPIC -> true
        }
    }
}

/**
 * On-device recommendation engine. Pure Kotlin: no network, no analytics, no account.
 * Weights are stored as [TopicWeight] rows and decay with a configurable half-life.
 */
class RecoEngine(
    private val dao: RecoDao,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val weights = LinkedHashMap<String, TopicWeight>()
    private val mutex = Mutex()
    private var loaded = false

    private val _taste = MutableStateFlow<List<TopicWeight>>(emptyList())
    val taste: StateFlow<List<TopicWeight>> = _taste.asStateFlow()

    /** Boredom detection: skipped items per category in this app session. */
    private val sessionSkips = HashMap<String, Int>()
    private val hiddenIds = HashSet<String>()

    // ---------------------------------------------------------------- learning

    private suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (!loaded) {
                try {
                    dao.all().forEach { w -> weights[w.key] = w }
                } catch (_: Exception) {
                }
                loaded = true
                publish()
            }
        }
    }

    private fun publish() {
        _taste.value = weights.values.sortedByDescending { it.score }
    }

    /**
     * Learn from a video. Updates category, channel and up to 3 title keywords.
     * Context weights are added under "<key>@<bucket>" so time-aware ranking can use them.
     */
    suspend fun learn(video: VideoItem, signal: RecoSignal, contextAware: Boolean = false) {
        if (video.id.isBlank()) return
        ensureLoaded()
        val now = nowProvider()
        val category = categorize(video)
        val channelKey = channelKeyOf(video)
        val keys = buildList {
            if (category.isNotBlank()) add("cat:$category")
            if (channelKey.isNotBlank() && signal != RecoSignal.SHOW_LESS) add("ch:$channelKey")
            keywordsOf(video.title).forEach { add("kw:$it") }
        }
        val buckets = if (contextAware) listOf(bucketFor(now)) else emptyList()
        mutex.withLock {
            keys.forEach { key ->
                bump(key, signal.delta, now)
                buckets.forEach { bucket -> bump("$key@$bucket", signal.delta, now) }
            }
            if (signal == RecoSignal.SKIP && category.isNotBlank()) {
                sessionSkips[category] = (sessionSkips[category] ?: 0) + 1
            }
            publish()
        }
        // Persist outside the in-memory state. Failures never break playback.
        runCatching {
            keys.forEach { key ->
                weights[key]?.let { dao.put(it) }
                buckets.forEach { bucket ->
                    weights["$key@$bucket"]?.let { dao.put(it) }
                }
            }
        }
    }

    suspend fun learnQuery(query: String, signal: RecoSignal = RecoSignal.SEARCH, contextAware: Boolean = false) {
        ensureLoaded()
        val now = nowProvider()
        val keys = keywordsOf(query).map { "kw:$it" }.ifEmpty { listOf("kw:${query.trim().lowercase()}") }
        val buckets = if (contextAware) listOf(bucketFor(now)) else emptyList()
        mutex.withLock {
            keys.forEach { key ->
                bump(key, signal.delta, now)
                buckets.forEach { bucket -> bump("$key@$bucket", signal.delta, now) }
            }
            publish()
        }
        runCatching {
            keys.forEach { key ->
                weights[key]?.let { dao.put(it) }
                buckets.forEach { bucket -> weights["$key@$bucket"]?.let { dao.put(it) } }
            }
        }
    }

    /** Direct boost/reduce for one taste key from the "Your Taste" screen. */
    suspend fun adjustKey(key: String, delta: Float) {
        ensureLoaded()
        val now = nowProvider()
        mutex.withLock {
            bump(key, delta, now)
            publish()
            weights[key]?.let { runCatching { dao.put(it) } }
        }
    }

    suspend fun deleteKey(key: String) {
        ensureLoaded()
        mutex.withLock {
            weights.remove(key)
            publish()
        }
        runCatching { dao.delete(key) }
    }

    suspend fun clearAll() {
        ensureLoaded()
        mutex.withLock {
            weights.clear()
            sessionSkips.clear()
            hiddenIds.clear()
            publish()
        }
        runCatching { dao.clearAll() }
    }

    fun hideVideo(videoId: String) {
        if (videoId.isNotBlank()) hiddenIds.add(videoId)
    }

    suspend fun exportJson(): String {
        ensureLoaded()
        val arr = org.json.JSONArray()
        mutex.withLock {
            weights.values.forEach { w ->
                val obj = org.json.JSONObject()
                obj.put("key", w.key)
                obj.put("score", w.score.toDouble())
                obj.put("updatedAt", w.updatedAt)
                arr.put(obj)
            }
        }
        return org.json.JSONObject().put("version", 1).put("weights", arr).toString()
    }

    suspend fun importJson(json: String) {
        ensureLoaded()
        val root = org.json.JSONObject(json)
        val arr = root.optJSONArray("weights") ?: throw IllegalArgumentException("Missing weights")
        val imported = LinkedHashMap<String, TopicWeight>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val key = obj.optString("key")
            if (key.isBlank()) continue
            val score = obj.optDouble("score", 0.0).toFloat().coerceIn(MIN_SCORE, MAX_SCORE)
            val updatedAt = obj.optLong("updatedAt", nowProvider())
            imported[key] = TopicWeight(key, score, updatedAt)
        }
        mutex.withLock {
            weights.clear()
            weights.putAll(imported)
            publish()
        }
        runCatching {
            dao.clearAll()
            imported.values.forEach { dao.put(it) }
        }
    }

    private suspend fun bump(key: String, delta: Float, now: Long) {
        val old = weights[key]
        val oldScore = old?.let { decayed(it.score, it.updatedAt, now, 14f) } ?: 0f
        val newScore = (oldScore + delta).coerceIn(MIN_SCORE, MAX_SCORE)
        weights[key] = TopicWeight(key = key, score = newScore, updatedAt = now)
    }

    // ---------------------------------------------------------------- ranking

    /**
     * Rank candidate videos for the Home feed. Returns the list in feed order.
     * Cold start (no weights yet) keeps the original order, only dropping blocked/watched items.
     */
    suspend fun rank(candidates: List<VideoItem>, config: RecoConfig = RecoConfig()): List<VideoItem> =
        withContext(Dispatchers.Default) {
            if (candidates.isEmpty()) return@withContext emptyList()
            if (!config.personalized) return@withContext candidates
            ensureLoaded()
            val now = config.nowMs
            val halfLife = config.halfLifeDays.coerceAtLeast(1).toFloat()
            val decayed = HashMap<String, Float>(weights.size)
            for ((key, w) in weights) {
                decayed[key] = decayed(w.score, w.updatedAt, now, halfLife)
            }
            val blockedChannels = config.blockedChannels.map { it.lowercase() }.toSet()
            val blockedTopics = config.blockedTopics.map { it.lowercase() }.toSet()

            // Playlist cards stay pinned; everything else is ranked.
            val pinned = candidates.filter { it.isPlaylist || !it.playlistId.isNullOrBlank() }
            val regular = candidates.filterNot { it.isPlaylist || !it.playlistId.isNullOrBlank() }

            val filtered = regular.filter { v ->
                if (v.id in config.watchedIds || v.id in hiddenIds) return@filter false
                if (isBlockedChannel(v, blockedChannels)) return@filter false
                if (categorize(v).lowercase() in blockedTopics) return@filter false
                if (isLowQuality(v)) return@filter false
                true
            }
            if (filtered.isEmpty()) {
                // Never return an empty feed just because filters were aggressive.
                val fallback = regular.filterNot { isBlockedChannel(it, blockedChannels) }
                return@withContext pinned + fallback.ifEmpty { regular }
            }
            val hasTaste = decayed.keys.any { it.startsWith("cat:") || it.startsWith("ch:") || it.startsWith("kw:") }
            if (!hasTaste) return@withContext pinned + filtered

            data class Scored(
                val video: VideoItem,
                val category: String,
                val channel: String,
                val score: Float
            )

            val bucket = bucketFor(now, config.calendar)
            val scored = filtered.map { v ->
                val cat = categorize(v)
                val ch = channelKeyOf(v)
                var s = 0f
                s += decayed["cat:$cat"] ?: 0f
                s += (decayed["ch:$ch"] ?: 0f) * 1.5f
                keywordsOf(v.title).forEach { kw ->
                    s += (decayed["kw:$kw"] ?: 0f) * 0.5f
                }
                if (config.contextAware) {
                    s += (decayed["cat:$cat@$bucket"] ?: 0f) * 0.75f
                    s += (decayed["ch:$ch@$bucket"] ?: 0f) * 1.0f
                }
                s += freshnessBoost(v.publishedTimeText)
                Scored(v, cat, ch, s)
            }.sortedByDescending { it.score }

            val total = scored.size
            // Hard safety cap: one category (e.g. music after a listening session) never takes
            // more than half of any feed page, even when the user picked "Focused".
            val effectiveShare = minOf(config.maxCategoryShare.coerceIn(0.05f, 1f), 0.5f)
            val defaultCap = floor(effectiveShare * total).toInt().coerceAtLeast(1)
            val boredomCaps = HashMap<String, Int>()
            sessionSkips.forEach { (cat, skips) ->
                // 3+ skipped items of one category: temporarily lower its share.
                if (skips >= 3) boredomCaps[cat] = (defaultCap / 2).coerceAtLeast(1)
            }
            val averageScore = scored.sumOf { it.score.toDouble() } / total
            val strongCategories = scored
                .filter { it.score > averageScore + 0.01 }
                .map { it.category }
                .toSet()

            val result = ArrayList<VideoItem>(total)
            val remaining = scored.toMutableList()
            val categoryCounts = HashMap<String, Int>()
            val exploreEvery = config.exploreEvery.coerceIn(2, 50)
            var lastCategory = ""
            var categoryStreak = 0

            while (remaining.isNotEmpty()) {
                val slot = result.size
                val prevChannel = if (result.size >= 2) {
                    val a = channelKeyOf(result[result.size - 1])
                    val b = channelKeyOf(result[result.size - 2])
                    if (a == b) a else ""
                } else ""
                fun allowedCore(item: Scored): Boolean {
                    val cap = boredomCaps[item.category] ?: defaultCap
                    val count = categoryCounts[item.category] ?: 0
                    if (count >= cap) return false
                    if (prevChannel.isNotEmpty() && item.channel == prevChannel) return false
                    return true
                }
                fun allowed(item: Scored): Boolean {
                    if (!allowedCore(item)) return false
                    // Never three videos of the same category in a row while other topics exist.
                    if (categoryStreak >= 2 && item.category == lastCategory &&
                        remaining.any { it.category != lastCategory && allowedCore(it) }
                    ) return false
                    return true
                }
                val isExploreSlot = exploreEvery > 0 && (slot + 1) % exploreEvery == 0
                var pickedIndex: Int
                if (isExploreSlot) {
                    // Exploration pick: best item from a low-affinity category, where possible.
                    pickedIndex = remaining.indexOfFirst { item ->
                        item.category !in strongCategories && allowed(item)
                    }
                    if (pickedIndex == -1) pickedIndex = remaining.indexOfFirst { allowed(it) }
                } else {
                    pickedIndex = remaining.indexOfFirst { allowed(it) }
                }
                if (pickedIndex == -1) {
                    // Cap and channel rules are strict for a non-empty feed. Only when nothing
                    // has been picked yet (e.g. every item is blocked) relax to avoid an empty feed.
                    if (result.isNotEmpty()) break
                    pickedIndex = remaining.indexOfFirst { it.channel != prevChannel }
                    if (pickedIndex == -1) pickedIndex = 0
                }
                val picked = remaining.removeAt(pickedIndex)
                categoryCounts[picked.category] = (categoryCounts[picked.category] ?: 0) + 1
                if (picked.category == lastCategory) {
                    categoryStreak++
                } else {
                    lastCategory = picked.category
                    categoryStreak = 1
                }
                result.add(picked.video)
            }
            pinned + result
        }

    // ---------------------------------------------------------------- helpers

    private fun isBlockedChannel(video: VideoItem, blocked: Set<String>): Boolean {
        if (blocked.isEmpty()) return false
        val id = video.channelId.trim().lowercase()
        val title = video.channelTitle.trim().lowercase()
        return (id.isNotBlank() && id in blocked) || (title.isNotBlank() && title in blocked)
    }

    /** Quality filter: skip videos only when view data is clearly too low. */
    private fun isLowQuality(video: VideoItem): Boolean {
        val views = parseViewCount(video.viewCountText) ?: return false
        return views in 1 until MIN_VIEWS
    }

    private fun freshnessBoost(publishedTimeText: String): Float {
        val t = publishedTimeText.lowercase()
        return when {
            t.contains("second") || t.contains("minute") || t.contains("hour") -> 0.6f
            t.contains("day") && !t.contains("week") && !t.contains("month") && !t.contains("year") -> 0.35f
            t.contains("week") -> 0.15f
            else -> 0f
        }
    }

    companion object {
        const val MIN_SCORE = -10f
        const val MAX_SCORE = 20f
        private const val MIN_VIEWS = 100L

        const val KEY_CATEGORY_PREFIX = "cat:"
        const val KEY_CHANNEL_PREFIX = "ch:"
        const val KEY_KEYWORD_PREFIX = "kw:"

        /** Time decay: score * 0.5^(days / halfLifeDays). */
        fun decayed(
            score: Float,
            updatedAt: Long,
            nowMs: Long,
            halfLifeDays: Float = 14f
        ): Float {
            if (score == 0f) return 0f
            val days = ((nowMs - updatedAt).coerceAtLeast(0L)).toDouble() / DAY_MS
            val factor = 0.5.pow(days / halfLifeDays.coerceAtLeast(0.001f))
            return (score * factor).toFloat()
        }

        private const val DAY_MS = 86_400_000.0

        fun channelKeyOf(video: VideoItem): String {
            val id = video.channelId.trim()
            if (id.isNotBlank()) return id.lowercase()
            return video.channelTitle.trim().lowercase()
        }

        fun bucketFor(nowMs: Long, calendar: Calendar? = null): String {
            val cal = calendar ?: Calendar.getInstance().apply { timeInMillis = nowMs }
            val day = cal.get(Calendar.DAY_OF_WEEK)
            if (day == Calendar.SATURDAY || day == Calendar.SUNDAY) return "weekend"
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            return when {
                hour in 5..11 -> "morning"
                hour >= 19 || hour < 5 -> "night"
                else -> "day"
            }
        }

        private val STOPWORDS = setOf(
            "the", "and", "for", "with", "this", "that", "from", "your", "you", "are", "was",
            "how", "why", "what", "when", "who", "new", "full", "video", "official", "feat",
            "ft", "live", "best", "top", "part", "episode", "ep", "official", "song", "video"
        )

        private val CATEGORY_HINTS: List<Pair<String, List<String>>> = listOf(
            "music" to listOf("song", "music", "official audio", "lyrics", "lyric", "remix", "cover", "album", "mixtape", "sing", "music video"),
            "gaming" to listOf("gameplay", "gaming", "walkthrough", "let's play", "minecraft", "fortnite", "gta", "valorant", "pubg", "free fire", "game"),
            "news" to listOf("news", "breaking", "headlines", "politics", "election", "report"),
            "podcast" to listOf("podcast", "episode", "interview", "talk show", "radio"),
            "tech" to listOf("tech", "review", "unboxing", "iphone", "android", "coding", "programming", "ai", "gadget", "laptop", "software"),
            "comedy" to listOf("funny", "comedy", "prank", "meme", "stand up", "sketch", "roast"),
            "sports" to listOf("highlight", "highlights", "match", "football", "cricket", "soccer", "basketball", "goal", "sports", "fifa"),
            "education" to listOf("tutorial", "course", "learn", "education", "lesson", "explained", "science", "math", "history"),
            "animation" to listOf("anime", "animation", "cartoon", "animated", "manga")
        )

        /** Cheap keyword classifier. Never returns blank. */
        fun categorize(video: VideoItem): String {
            val text = "${video.title} ${video.channelTitle}".lowercase()
            val byHint = CATEGORY_HINTS.firstOrNull { (_, hints) -> hints.any { text.contains(it) } }?.first
            if (byHint != null) return byHint
            if (video.durationText.isNotBlank()) {
                // Long uploads with no hints are usually general long-form content.
                return "general"
            }
            return "other"
        }

        /** Up to 3 content keywords from a title or query. */
        fun keywordsOf(text: String): List<String> {
            val words = text.lowercase()
                .replace(Regex("[^a-z0-9\\p{L} ]"), " ")
                .split(' ')
                .map { it.trim() }
                .filter { it.length >= 4 && it !in STOPWORDS && !it.all { ch -> ch.isDigit() } }
                .distinct()
            return words.take(3)
        }

        fun parseViewCount(text: String): Long? {
            val t = text.trim().lowercase()
            if (t.isBlank()) return null
            val num = Regex("([0-9]+[.,]?[0-9]*)").find(t)?.value?.replace(',', '.') ?: return null
            val value = num.toDoubleOrNull() ?: return null
            return when {
                t.contains("b") -> (value * 1_000_000_000).toLong()
                t.contains("m") -> (value * 1_000_000).toLong()
                t.contains("k") || t.contains("rb") || t.contains("ribu") -> (value * 1_000).toLong()
                else -> value.toLong()
            }
        }
    }
}
