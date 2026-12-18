package com.phantom.tube.data.settings

import android.content.Context
import android.content.SharedPreferences
import android.net.http.HttpResponseCache
import com.phantom.tube.core.image.phantomImageLoader
import com.phantom.tube.data.innertube.cache.ChannelAvatarCache
import com.phantom.tube.player.PhantomRenderEngine
import com.phantom.tube.player.StoryboardHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Pengelola preferensi aplikasi Phantom Tube (Single Source of Truth).
 * Menyimpan konfigurasi pengguna secara persisten menggunakan SharedPreferences
 * dan mengeksposnya sebagai StateFlow reaktif untuk Jetpack Compose.
 */
class PhantomPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ==========================================
    // 1. PEMUTARAN & KUALITAS (PLAYBACK)
    // ==========================================

    private val _defaultQuality = MutableStateFlow(
        prefs.getString(KEY_DEFAULT_QUALITY, "auto") ?: "auto"
    )
    val defaultQuality: StateFlow<String> = _defaultQuality.asStateFlow()

    fun setDefaultQuality(quality: String) {
        _defaultQuality.value = quality
        prefs.edit().putString(KEY_DEFAULT_QUALITY, quality).apply()
    }

    private val _preferredAudioLanguage = MutableStateFlow(
        prefs.getString(KEY_PREFERRED_AUDIO_LANGUAGE, "hi") ?: "hi"
    )
    val preferredAudioLanguage: StateFlow<String> = _preferredAudioLanguage.asStateFlow()

    fun setPreferredAudioLanguage(code: String) {
        _preferredAudioLanguage.value = code
        prefs.edit().putString(KEY_PREFERRED_AUDIO_LANGUAGE, code).apply()
    }

    private val _defaultSpeed = MutableStateFlow(
        prefs.getFloat(KEY_DEFAULT_SPEED, 1.0f)
    )
    val defaultSpeed: StateFlow<Float> = _defaultSpeed.asStateFlow()

    fun setDefaultSpeed(speed: Float) {
        _defaultSpeed.value = speed
        prefs.edit().putFloat(KEY_DEFAULT_SPEED, speed).apply()
    }

    private val _doubleTapSeekSeconds = MutableStateFlow(
        prefs.getInt(KEY_DOUBLE_TAP_SEEK_SECONDS, 10)
    )
    val doubleTapSeekSeconds: StateFlow<Int> = _doubleTapSeekSeconds.asStateFlow()

    fun setDoubleTapSeekSeconds(seconds: Int) {
        _doubleTapSeekSeconds.value = seconds
        prefs.edit().putInt(KEY_DOUBLE_TAP_SEEK_SECONDS, seconds).apply()
    }

    private val _backgroundPlaybackEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_BG_PLAYBACK, true)
    )
    val backgroundPlaybackEnabled: StateFlow<Boolean> = _backgroundPlaybackEnabled.asStateFlow()

    fun setBackgroundPlaybackEnabled(enabled: Boolean) {
        _backgroundPlaybackEnabled.value = enabled
        prefs.edit().putBoolean(KEY_BG_PLAYBACK, enabled).apply()
    }

    private val _autoPipEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_AUTO_PIP, true)
    )
    val autoPipEnabled: StateFlow<Boolean> = _autoPipEnabled.asStateFlow()

    fun setAutoPipEnabled(enabled: Boolean) {
        _autoPipEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_PIP, enabled).apply()
    }

    private val _themeMode = MutableStateFlow(
        prefs.getString(KEY_THEME_MODE, THEME_MODE_YOUTUBE) ?: THEME_MODE_YOUTUBE
    )
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME_MODE, mode).apply()
    }

    private val _miniPlayerStyle = MutableStateFlow(
        prefs.getString(KEY_MINIPLAYER_STYLE, MINIPLAYER_STYLE_FLOATING) ?: MINIPLAYER_STYLE_FLOATING
    )
    val miniPlayerStyle: StateFlow<String> = _miniPlayerStyle.asStateFlow()

    fun setMiniPlayerStyle(style: String) {
        _miniPlayerStyle.value = style
        prefs.edit().putString(KEY_MINIPLAYER_STYLE, style).apply()
    }

    // ---- Shorts ----

    private val _shortsPlaybackSpeed = MutableStateFlow(prefs.getFloat(KEY_SHORTS_SPEED, 1f))
    val shortsPlaybackSpeed: StateFlow<Float> = _shortsPlaybackSpeed.asStateFlow()

    fun setShortsPlaybackSpeed(speed: Float) {
        _shortsPlaybackSpeed.value = speed
        prefs.edit().putFloat(KEY_SHORTS_SPEED, speed).apply()
    }

    private val _shortsQuality = MutableStateFlow(prefs.getString(KEY_SHORTS_QUALITY, "auto") ?: "auto")
    val shortsQuality: StateFlow<String> = _shortsQuality.asStateFlow()

    fun setShortsQuality(quality: String) {
        _shortsQuality.value = quality
        prefs.edit().putString(KEY_SHORTS_QUALITY, quality).apply()
    }

    private val _shortsPreloadCount = MutableStateFlow(
        prefs.getInt(KEY_SHORTS_PRELOAD_COUNT, SHORTS_DEFAULT_PRELOAD).let {
            if (it in SHORTS_PRELOAD_OPTIONS) it else SHORTS_DEFAULT_PRELOAD
        }
    )
    val shortsPreloadCount: StateFlow<Int> = _shortsPreloadCount.asStateFlow()

    fun setShortsPreloadCount(count: Int) {
        val value = if (count in SHORTS_PRELOAD_OPTIONS) count else SHORTS_DEFAULT_PRELOAD
        _shortsPreloadCount.value = value
        prefs.edit().putInt(KEY_SHORTS_PRELOAD_COUNT, value).apply()
    }

    // ==========================================
    // 2. SPONSORBLOCK (ANTI-IKLAN & SEGMEN)
    // ==========================================

    private val _sponsorBlockEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_SPONSORBLOCK_ENABLED, true)
    )
    val sponsorBlockEnabled: StateFlow<Boolean> = _sponsorBlockEnabled.asStateFlow()

    fun setSponsorBlockEnabled(enabled: Boolean) {
        _sponsorBlockEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_ENABLED, enabled).apply()
    }

    private val _sponsorBlockAutoSkip = MutableStateFlow(
        prefs.getBoolean(KEY_SPONSORBLOCK_AUTO_SKIP, true)
    )
    val sponsorBlockAutoSkip: StateFlow<Boolean> = _sponsorBlockAutoSkip.asStateFlow()

    fun setSponsorBlockAutoSkip(autoSkip: Boolean) {
        _sponsorBlockAutoSkip.value = autoSkip
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_AUTO_SKIP, autoSkip).apply()
    }

    private val _skipSponsor = MutableStateFlow(prefs.getBoolean(KEY_SKIP_SPONSOR, true))
    val skipSponsor: StateFlow<Boolean> = _skipSponsor.asStateFlow()
    fun setSkipSponsor(enabled: Boolean) {
        _skipSponsor.value = enabled
        prefs.edit().putBoolean(KEY_SKIP_SPONSOR, enabled).apply()
    }

    private val _skipSelfPromo = MutableStateFlow(prefs.getBoolean(KEY_SKIP_SELFPROMO, true))
    val skipSelfPromo: StateFlow<Boolean> = _skipSelfPromo.asStateFlow()
    fun setSkipSelfPromo(enabled: Boolean) {
        _skipSelfPromo.value = enabled
        prefs.edit().putBoolean(KEY_SKIP_SELFPROMO, enabled).apply()
    }

    private val _skipInteraction = MutableStateFlow(prefs.getBoolean(KEY_SKIP_INTERACTION, true))
    val skipInteraction: StateFlow<Boolean> = _skipInteraction.asStateFlow()
    fun setSkipInteraction(enabled: Boolean) {
        _skipInteraction.value = enabled
        prefs.edit().putBoolean(KEY_SKIP_INTERACTION, enabled).apply()
    }

    private val _skipIntro = MutableStateFlow(prefs.getBoolean(KEY_SKIP_INTRO, true))
    val skipIntro: StateFlow<Boolean> = _skipIntro.asStateFlow()
    fun setSkipIntro(enabled: Boolean) {
        _skipIntro.value = enabled
        prefs.edit().putBoolean(KEY_SKIP_INTRO, enabled).apply()
    }

    private val _skipOutro = MutableStateFlow(prefs.getBoolean(KEY_SKIP_OUTRO, true))
    val skipOutro: StateFlow<Boolean> = _skipOutro.asStateFlow()
    fun setSkipOutro(enabled: Boolean) {
        _skipOutro.value = enabled
        prefs.edit().putBoolean(KEY_SKIP_OUTRO, enabled).apply()
    }

    // ==========================================
    // 3. BAHASA & WILAYAH (LANGUAGE & REGION)
    // ==========================================

    private val initialLanguage: String = if (prefs.contains(KEY_APP_LANGUAGE)) {
        prefs.getString(KEY_APP_LANGUAGE, "en") ?: "en"
    } else {
        val detected = com.phantom.tube.core.util.LocaleHelper.resolveDefaultLanguage()
        prefs.edit().putString(KEY_APP_LANGUAGE, detected).apply()
        detected
    }

    private val _appLanguage = MutableStateFlow(initialLanguage)
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    fun setAppLanguage(langCode: String) {
        _appLanguage.value = langCode
        prefs.edit().putString(KEY_APP_LANGUAGE, langCode).apply()
    }

    private val initialCountry: String = if (prefs.contains(KEY_CONTENT_COUNTRY)) {
        prefs.getString(KEY_CONTENT_COUNTRY, "GLOBAL") ?: "GLOBAL"
    } else {
        val detected = com.phantom.tube.core.util.RegionHelper.resolveDefaultCountry()
        prefs.edit().putString(KEY_CONTENT_COUNTRY, detected).apply()
        detected
    }

    private val _contentCountry = MutableStateFlow(initialCountry)
    val contentCountry: StateFlow<String> = _contentCountry.asStateFlow()

    fun setContentCountry(countryCode: String) {
        _contentCountry.value = countryCode
        prefs.edit().putString(KEY_CONTENT_COUNTRY, countryCode).apply()
    }

    // ==========================================
    // 4. PRIVASI & RIWAYAT (PRIVACY)
    // ==========================================

    private val _pauseWatchHistory = MutableStateFlow(
        prefs.getBoolean(KEY_PAUSE_WATCH_HISTORY, false)
    )
    val pauseWatchHistory: StateFlow<Boolean> = _pauseWatchHistory.asStateFlow()

    fun setPauseWatchHistory(paused: Boolean) {
        _pauseWatchHistory.value = paused
        prefs.edit().putBoolean(KEY_PAUSE_WATCH_HISTORY, paused).apply()
    }

    // ==========================================
    // 4.5 REKOMENDASI (ON-DEVICE RECOMMENDATIONS)
    // ==========================================

    // YouTube ka original feed default hai. Personal recommendation sirf tab jab user khud on kare.
    private val _recoPersonalized = MutableStateFlow(prefs.getBoolean(KEY_RECO_PERSONALIZED, false))
    val recoPersonalized: StateFlow<Boolean> = _recoPersonalized.asStateFlow()
    fun setRecoPersonalized(enabled: Boolean) {
        _recoPersonalized.value = enabled
        prefs.edit().putBoolean(KEY_RECO_PERSONALIZED, enabled).apply()
    }

    private val _recoDiversity = MutableStateFlow(prefs.getFloat(KEY_RECO_DIVERSITY, 0.5f))
    val recoDiversity: StateFlow<Float> = _recoDiversity.asStateFlow()
    fun setRecoDiversity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _recoDiversity.value = clamped
        prefs.edit().putFloat(KEY_RECO_DIVERSITY, clamped).apply()
    }

    private val _recoHalfLifeDays = MutableStateFlow(prefs.getInt(KEY_RECO_HALF_LIFE, 14).let { if (it in RECO_TASTE_OPTIONS) it else 14 })
    val recoHalfLifeDays: StateFlow<Int> = _recoHalfLifeDays.asStateFlow()
    fun setRecoHalfLifeDays(days: Int) {
        val value = if (days in RECO_TASTE_OPTIONS) days else 14
        _recoHalfLifeDays.value = value
        prefs.edit().putInt(KEY_RECO_HALF_LIFE, value).apply()
    }

    private val _recoContextAware = MutableStateFlow(prefs.getBoolean(KEY_RECO_CONTEXT, false))
    val recoContextAware: StateFlow<Boolean> = _recoContextAware.asStateFlow()
    fun setRecoContextAware(enabled: Boolean) {
        _recoContextAware.value = enabled
        prefs.edit().putBoolean(KEY_RECO_CONTEXT, enabled).apply()
    }

    private val _recoLearnWatch = MutableStateFlow(prefs.getBoolean(KEY_RECO_LEARN_WATCH, true))
    val recoLearnWatch: StateFlow<Boolean> = _recoLearnWatch.asStateFlow()
    fun setRecoLearnWatch(enabled: Boolean) {
        _recoLearnWatch.value = enabled
        prefs.edit().putBoolean(KEY_RECO_LEARN_WATCH, enabled).apply()
    }

    private val _recoLearnSearch = MutableStateFlow(prefs.getBoolean(KEY_RECO_LEARN_SEARCH, true))
    val recoLearnSearch: StateFlow<Boolean> = _recoLearnSearch.asStateFlow()
    fun setRecoLearnSearch(enabled: Boolean) {
        _recoLearnSearch.value = enabled
        prefs.edit().putBoolean(KEY_RECO_LEARN_SEARCH, enabled).apply()
    }

    private val _recoLearnLikes = MutableStateFlow(prefs.getBoolean(KEY_RECO_LEARN_LIKES, true))
    val recoLearnLikes: StateFlow<Boolean> = _recoLearnLikes.asStateFlow()
    fun setRecoLearnLikes(enabled: Boolean) {
        _recoLearnLikes.value = enabled
        prefs.edit().putBoolean(KEY_RECO_LEARN_LIKES, enabled).apply()
    }

    private val _recoPauseLearning = MutableStateFlow(prefs.getBoolean(KEY_RECO_PAUSED, false))
    val recoPauseLearning: StateFlow<Boolean> = _recoPauseLearning.asStateFlow()
    fun setRecoPauseLearning(paused: Boolean) {
        _recoPauseLearning.value = paused
        prefs.edit().putBoolean(KEY_RECO_PAUSED, paused).apply()
    }

    private val _recoBlockedChannels = MutableStateFlow(prefs.getStringSet(KEY_RECO_BLOCKED_CHANNELS, emptySet())?.toSet() ?: emptySet())
    val recoBlockedChannels: StateFlow<Set<String>> = _recoBlockedChannels.asStateFlow()
    fun addRecoBlockedChannel(channelKey: String, channelTitle: String) {
        if (channelKey.isBlank()) return
        val entry = "$channelKey|$channelTitle"
        val updated = _recoBlockedChannels.value + entry
        _recoBlockedChannels.value = updated
        prefs.edit().putStringSet(KEY_RECO_BLOCKED_CHANNELS, updated).apply()
    }
    fun isRecoChannelBlocked(channelKey: String, channelTitle: String): Boolean {
        val id = channelKey.trim().lowercase()
        val title = channelTitle.trim().lowercase()
        return _recoBlockedChannels.value.any { entry ->
            val parts = entry.split("|", limit = 2)
            parts[0].lowercase() == id && id.isNotBlank() || parts.getOrNull(1)?.lowercase() == title && title.isNotBlank()
        }
    }
    fun removeRecoBlockedChannel(entry: String) {
        val updated = _recoBlockedChannels.value - entry
        _recoBlockedChannels.value = updated
        prefs.edit().putStringSet(KEY_RECO_BLOCKED_CHANNELS, updated).apply()
    }

    private val _recoBlockedTopics = MutableStateFlow(prefs.getStringSet(KEY_RECO_BLOCKED_TOPICS, emptySet())?.toSet() ?: emptySet())
    val recoBlockedTopics: StateFlow<Set<String>> = _recoBlockedTopics.asStateFlow()
    fun blockRecoTopic(topic: String) {
        val key = topic.trim().lowercase()
        if (key.isBlank()) return
        val updated = _recoBlockedTopics.value + key
        _recoBlockedTopics.value = updated
        prefs.edit().putStringSet(KEY_RECO_BLOCKED_TOPICS, updated).apply()
    }
    fun removeRecoBlockedTopic(topic: String) {
        val updated = _recoBlockedTopics.value - topic
        _recoBlockedTopics.value = updated
        prefs.edit().putStringSet(KEY_RECO_BLOCKED_TOPICS, updated).apply()
    }

    // ==========================================
    // 5. CACHE MANAGEMENT
    // ==========================================

    fun getCacheSizeBytes(context: Context): Long {
        var size = 0L
        try {
            val appCacheDir = context.cacheDir
            if (appCacheDir != null && appCacheDir.isDirectory) {
                size += getClearableFolderSize(appCacheDir)
            }
            val externalCache = context.externalCacheDir
            if (externalCache != null && externalCache.isDirectory) {
                size += getClearableFolderSize(externalCache)
            }
        } catch (_: Exception) {}
        return size
    }

    fun clearAppCache(context: Context) {
        val appContext = context.applicationContext
        runCatching { appContext.phantomImageLoader.memoryCache?.clear() }
        runCatching { ChannelAvatarCache.clear() }
        runCatching { PhantomRenderEngine.clearCache() }
        runCatching { StoryboardHelper.clearCache() }
        runCatching {
            HttpResponseCache.getInstalled()?.let { installed ->
                installed.delete()
                val httpCacheDir = File(appContext.cacheDir, HTTP_CACHE_DIR_NAME)
                if (!httpCacheDir.exists()) httpCacheDir.mkdirs()
                HttpResponseCache.install(httpCacheDir, HTTP_CACHE_MAX_BYTES)
            }
        }
        try {
            clearDirectoryChildrenSafely(appContext.cacheDir)
            clearDirectoryChildrenSafely(appContext.externalCacheDir)
        } catch (_: Exception) {}
    }

    private fun isProtectedSystemCacheDir(dirName: String): Boolean {
        return dirName == "WebView" ||
            dirName == "app_webview" ||
            dirName.startsWith("org.chromium.")
    }

    private fun getClearableFolderSize(dir: File): Long {
        var size = 0L
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            if (child.isDirectory && isProtectedSystemCacheDir(child.name)) continue
            size += if (child.isDirectory) getClearableFolderSize(child) else child.length()
        }
        return size
    }

    private fun clearDirectoryChildrenSafely(dir: File?) {
        val children = dir?.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory && isProtectedSystemCacheDir(child.name)) continue
            if (child.name == HTTP_CACHE_DIR_NAME) {
                if (HttpResponseCache.getInstalled() == null) {
                    child.deleteRecursively()
                }
                continue
            }
            child.deleteRecursively()
        }
    }

    companion object {
        internal const val PREFS_NAME = "phantom_user_preferences"
        private const val HTTP_CACHE_DIR_NAME = "http_cache"
        private const val HTTP_CACHE_MAX_BYTES = 8L * 1024 * 1024

        private const val KEY_DEFAULT_QUALITY = "pref_default_quality"
        private const val KEY_DEFAULT_SPEED = "pref_default_speed"
        private const val KEY_PREFERRED_AUDIO_LANGUAGE = "pref_preferred_audio_language"
        private const val KEY_DOUBLE_TAP_SEEK_SECONDS = "pref_double_tap_seek_seconds"
        private const val KEY_BG_PLAYBACK = "pref_bg_playback"
        private const val KEY_AUTO_PIP = "pref_auto_pip"
        private const val KEY_MINIPLAYER_STYLE = "pref_miniplayer_style"
        private const val KEY_SHORTS_SPEED = "pref_shorts_speed"
        private const val KEY_SHORTS_QUALITY = "pref_shorts_quality"
        private const val KEY_SHORTS_PRELOAD_COUNT = "pref_shorts_preload_count"

        val SHORTS_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        val SHORTS_PRELOAD_OPTIONS = listOf(0, 2, 3, 4, 5)
        const val SHORTS_DEFAULT_PRELOAD = 4

        const val MINIPLAYER_STYLE_BAR = "bar"
        const val MINIPLAYER_STYLE_FLOATING = "floating"

        private const val KEY_THEME_MODE = "pref_theme_mode"
        const val THEME_MODE_DARK = "dark"
        const val THEME_MODE_DAY = "day"
        const val THEME_MODE_YOUTUBE = "youtube"

        private const val KEY_SPONSORBLOCK_ENABLED = "pref_sb_enabled"
        private const val KEY_SPONSORBLOCK_AUTO_SKIP = "pref_sb_auto_skip"
        private const val KEY_SKIP_SPONSOR = "pref_skip_sponsor"
        private const val KEY_SKIP_SELFPROMO = "pref_skip_selfpromo"
        private const val KEY_SKIP_INTERACTION = "pref_skip_interaction"
        private const val KEY_SKIP_INTRO = "pref_skip_intro"
        private const val KEY_SKIP_OUTRO = "pref_skip_outro"

        internal const val KEY_APP_LANGUAGE = "pref_app_language"
        private const val KEY_CONTENT_COUNTRY = "pref_content_country"
        private const val KEY_PAUSE_WATCH_HISTORY = "pref_pause_watch_history"

        private const val KEY_RECO_PERSONALIZED = "pref_reco_personalized"
        private const val KEY_RECO_DIVERSITY = "pref_reco_diversity"
        private const val KEY_RECO_HALF_LIFE = "pref_reco_half_life"
        private const val KEY_RECO_CONTEXT = "pref_reco_context"
        private const val KEY_RECO_LEARN_WATCH = "pref_reco_learn_watch"
        private const val KEY_RECO_LEARN_SEARCH = "pref_reco_learn_search"
        private const val KEY_RECO_LEARN_LIKES = "pref_reco_learn_likes"
        private const val KEY_RECO_PAUSED = "pref_reco_paused"
        private const val KEY_RECO_BLOCKED_CHANNELS = "pref_reco_blocked_channels"
        private const val KEY_RECO_BLOCKED_TOPICS = "pref_reco_blocked_topics"

        val RECO_TASTE_OPTIONS = listOf(7, 14, 30)
    }
}
