package com.phantom.tube

import com.phantom.tube.core.database.RecoDao
import com.phantom.tube.core.database.TopicWeight
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.reco.RecoConfig
import com.phantom.tube.data.reco.RecoEngine
import com.phantom.tube.data.reco.RecoPolicy
import com.phantom.tube.data.reco.RecoSignal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoEngineTest {

    private class FakeRecoDao : RecoDao {
        val map = LinkedHashMap<String, TopicWeight>()
        override suspend fun get(key: String): TopicWeight? = map[key]
        override suspend fun put(weight: TopicWeight) { map[weight.key] = weight }
        override suspend fun all(): List<TopicWeight> = map.values.toList()
        override suspend fun delete(key: String) { map.remove(key) }
        override suspend fun clearAll() { map.clear() }
    }

    private val day = 86_400_000L

    private fun video(
        id: String,
        title: String,
        channelId: String = "UC$id",
        channelTitle: String = "Channel $id",
        viewCountText: String = "",
        publishedTimeText: String = ""
    ) = VideoItem(
        id = id,
        title = title,
        channelTitle = channelTitle,
        channelId = channelId,
        thumbnailUrl = "https://example.com/$id.jpg",
        viewCountText = viewCountText,
        publishedTimeText = publishedTimeText
    )

    @Test
    fun decayMath_halvesAfterOneHalfLife() {
        val t0 = 1_000_000_000_000L
        val half = RecoEngine.decayed(8f, t0, t0 + 14 * day, 14f)
        assertEquals(4f, half, 0.001f)

        val quarter = RecoEngine.decayed(8f, t0, t0 + 28 * day, 14f)
        assertEquals(2f, quarter, 0.001f)

        val sevenDay = RecoEngine.decayed(8f, t0, t0 + 7 * day, 7f)
        assertEquals(4f, sevenDay, 0.001f)

        // No time passed -> unchanged. Future timestamps are clamped to zero age.
        assertEquals(8f, RecoEngine.decayed(8f, t0, t0, 14f), 0.001f)
        assertEquals(8f, RecoEngine.decayed(8f, t0 + day, t0, 14f), 0.001f)
    }

    @Test
    fun learnClampsAndDecaysTowardsZero() = runBlocking {
        val dao = FakeRecoDao()
        var now = 2_000_000_000_000L
        val engine = RecoEngine(dao, nowProvider = { now })
        val song = video("a", "Official music song remix", channelId = "UCmusic")

        repeat(10) { engine.learn(song, RecoSignal.LIKE) }
        val catKey = "cat:music"
        val weight = dao.get(catKey)
        assertNotNull(weight)
        assertEquals(RecoEngine.MAX_SCORE, weight!!.score, 0.001f)

        repeat(20) { engine.learn(song, RecoSignal.NOT_INTERESTED) }
        assertEquals(RecoEngine.MIN_SCORE, dao.get(catKey)!!.score, 0.001f)

        // After 14 days the clamped -10 halves to -5, then a full watch adds +3 -> -2.
        now += 14 * day
        engine.learn(song, RecoSignal.WATCH_FULL)
        val decayedPlusWatch = dao.get(catKey)!!.score
        assertEquals(-2f, decayedPlusWatch, 0.01f)
    }

    @Test
    fun categoryCap_musicHeavyUserGetsDiverseFeed() = runBlocking {
        val dao = FakeRecoDao()
        val now = 3_000_000_000_000L
        val engine = RecoEngine(dao, nowProvider = { now })

        // User with 100 songs and no other signals.
        repeat(100) { i ->
            engine.learn(video("s$i", "My song number $i"), RecoSignal.WATCH_FULL)
        }
        val candidates = (0 until 100).map { i -> video("s$i", "My song number $i") } +
            (0 until 40).map { i -> video("t$i", "Technology review $i", channelId = "UCt$i") }

        val config = RecoConfig(nowMs = now)
        val ranked = engine.rank(candidates, config)
        val musicCount = ranked.count { RecoEngine.categorize(it) == "music" }
        val cap = (config.maxCategoryShare * candidates.size).toInt() + 1
        assertTrue("music $musicCount exceeded cap $cap", musicCount <= cap)
        assertTrue("feed should stay non-empty", ranked.isNotEmpty())
    }

    @Test
    fun channelRepeatRule_neverMoreThanTwoInARow() = runBlocking {
        val dao = FakeRecoDao()
        val now = 4_000_000_000_000L
        val engine = RecoEngine(dao, nowProvider = { now })
        engine.learn(video("x", "Technology review", channelId = "UC1"), RecoSignal.LIKE)

        val candidates = (0 until 20).map { i ->
            val channel = if (i < 12) "UC1" else "UC${i % 3 + 2}"
            video("v$i", "Technology review $i", channelId = channel, channelTitle = "Ch $channel")
        }
        val ranked = engine.rank(candidates, RecoConfig(nowMs = now, maxCategoryShare = 1f))
        var streak = 1
        var maxStreak = 1
        for (i in 1 until ranked.size) {
            if (ranked[i].channelId == ranked[i - 1].channelId) {
                streak++
                if (streak > maxStreak) maxStreak = streak
            } else {
                streak = 1
            }
        }
        assertTrue("max channel streak was $maxStreak", maxStreak <= 2)
    }

    @Test
    fun blockedChannel_isFilteredOut() = runBlocking {
        val dao = FakeRecoDao()
        val now = 5_000_000_000_000L
        val engine = RecoEngine(dao, nowProvider = { now })
        engine.learn(video("x", "Technology review", channelId = "UC1"), RecoSignal.LIKE)

        val candidates = listOf(
            video("a", "Technology review a", channelId = "UCbad", channelTitle = "Bad Channel"),
            video("b", "Technology review b", channelId = "UCgood", channelTitle = "Good Channel")
        )
        val ranked = engine.rank(
            candidates,
            RecoConfig(nowMs = now, blockedChannels = setOf("ucbad", "bad channel"))
        )
        assertEquals(listOf("b"), ranked.map { it.id })
    }

    @Test
    fun privacyMode_blocksAllLearning() {
        assertFalse(
            RecoPolicy.shouldLearn(
                personalized = true,
                pauseLearning = false,
                pauseWatchHistory = true,
                signal = RecoSignal.WATCH_FULL,
                learnFromWatch = true,
                learnFromSearch = true,
                learnFromLikes = true
            )
        )
        assertFalse(
            RecoPolicy.shouldLearn(
                personalized = true,
                pauseLearning = false,
                pauseWatchHistory = true,
                signal = RecoSignal.LIKE,
                learnFromWatch = true,
                learnFromSearch = true,
                learnFromLikes = true
            )
        )
        assertFalse(
            RecoPolicy.shouldLearn(
                personalized = true,
                pauseLearning = false,
                pauseWatchHistory = true,
                signal = RecoSignal.SEARCH,
                learnFromWatch = true,
                learnFromSearch = true,
                learnFromLikes = true
            )
        )
        // Normal mode allows the enabled signal sources.
        assertTrue(
            RecoPolicy.shouldLearn(
                personalized = true,
                pauseLearning = false,
                pauseWatchHistory = false,
                signal = RecoSignal.WATCH_FULL,
                learnFromWatch = true,
                learnFromSearch = true,
                learnFromLikes = true
            )
        )
    }

    @Test
    fun emptyInputs_doNotCrash() = runBlocking {
        val dao = FakeRecoDao()
        val engine = RecoEngine(dao, nowProvider = { 0L })
        assertTrue(engine.rank(emptyList(), RecoConfig()).isEmpty())
        assertTrue(engine.rank(listOf(video("a", "song")), RecoConfig(personalized = false)).size == 1)
        // Cold start keeps the trending order.
        val list = listOf(video("1", "Trending one"), video("2", "Trending two"))
        assertEquals(list, engine.rank(list, RecoConfig(nowMs = 0L)))
        // Reset on an empty profile is safe.
        engine.clearAll()
        assertTrue(engine.taste.value.isEmpty())
    }

    @Test
    fun diversityMapping_matchesSettingsRange() {
        assertEquals(0.8f, RecoConfig.shareForDiversity(0f), 0.001f)
        assertEquals(0.3f, RecoConfig.shareForDiversity(1f), 0.001f)
        assertEquals(20, RecoConfig.exploreForDiversity(0f))
        assertEquals(5, RecoConfig.exploreForDiversity(1f))
    }
}
