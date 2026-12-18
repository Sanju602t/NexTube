package com.phantom.tube.data.innertube

import com.phantom.tube.core.config.PhantomConfig
import com.phantom.tube.core.network.HttpMediaType.Companion.toMediaType
import com.phantom.tube.core.network.HttpRequest
import com.phantom.tube.core.network.HttpRequestBody.Companion.toRequestBody
import com.phantom.tube.core.network.PhantomHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** A direct playable stream used as a fallback when the embed player is restricted. */
data class DirectStream(
    val url: String,
    val mimeType: String,
    val qualityLabel: String
)

/** One selectable audio language of a video (for download). */
data class DownloadAudioOption(
    val languageCode: String,
    val label: String,
    val isDefault: Boolean
)

/** A direct googlevideo URL for offline download (no third-party converter). */
data class DirectDownload(
    val url: String,
    val mimeType: String,
    val fileExtension: String,
    val qualityLabel: String,
    val contentLength: Long,
    val userAgent: String
)

/**
 * Resolves a progressive MP4 stream through the InnerTube player endpoint using
 * native clients (ANDROID_VR first, then IOS/ANDROID). Some videos block iframe
 * embedding (errors 101/150), but their progressive stream is still available to
 * these clients. Everything stays on device.
 */
object PlayerStreamResolver {
    private const val PLAYER_ENDPOINT = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"

    private class ClientSpec(
        val name: String,
        val version: String,
        val userAgent: String,
        val extra: JSONObject
    )

    private const val VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    private const val IOS_UA = "com.google.ios.youtube/21.03.2 (iPhone16,2; U; CPU iOS 18_2_1 like Mac OS X;)"
    private const val ANDROID_UA = "com.google.android.youtube/21.03.36 (Linux; U; Android 14; en_US; Pixel 8) gzip"

    const val CLIENT_USER_AGENT = VR_UA

    private val CLIENTS = listOf(
        ClientSpec(
            name = "ANDROID_VR",
            version = "1.62.27",
            userAgent = VR_UA,
            extra = JSONObject().apply {
                put("deviceMake", "Oculus")
                put("deviceModel", "Quest 3")
                put("androidSdkVersion", 32)
                put("osName", "Android")
                put("osVersion", "12L")
            }
        ),
        ClientSpec(
            name = "IOS",
            version = "21.03.2",
            userAgent = IOS_UA,
            extra = JSONObject().apply {
                put("deviceMake", "Apple")
                put("deviceModel", "iPhone16,2")
                put("osName", "iPhone")
                put("osVersion", "18.2.1.22C161")
            }
        ),
        ClientSpec(
            name = "ANDROID",
            version = "21.03.36",
            userAgent = ANDROID_UA,
            extra = JSONObject().apply {
                put("androidSdkVersion", 34)
                put("osName", "Android")
                put("osVersion", "14")
            }
        )
    )

    private fun fetchPlayerJson(
        videoId: String,
        hl: String,
        gl: String,
        clientSpec: ClientSpec,
        httpClient: PhantomHttpClient
    ): JSONObject? {
        val client = JSONObject().apply {
            put("clientName", clientSpec.name)
            put("clientVersion", clientSpec.version)
            for (key in clientSpec.extra.keys()) {
                put(key, clientSpec.extra.opt(key))
            }
            put("hl", hl.ifBlank { "en" })
            put("gl", gl.ifBlank { "US" })
        }
        val body = JSONObject().apply {
            put("context", JSONObject().put("client", client))
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val request = HttpRequest.Builder()
            .url(PLAYER_ENDPOINT)
            .header("Content-Type", "application/json")
            .header("User-Agent", clientSpec.userAgent)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val responseBody = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string() ?: return null
        }
        return JSONObject(responseBody)
    }

    suspend fun resolve(
        videoId: String,
        hl: String,
        gl: String,
        httpClient: PhantomHttpClient
    ): DirectStream? {
        if (PhantomConfig.isLocked()) return null
        // Ask all InnerTube clients at the same time and use the first playable stream.
        // This cuts the wait from up to 3 round trips to the fastest one.
        return kotlinx.coroutines.coroutineScope {
            val result = kotlinx.coroutines.CompletableDeferred<DirectStream?>()
            val jobs = CLIENTS.map { spec ->
                launch(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val root = fetchPlayerJson(videoId, hl, gl, spec, httpClient) ?: return@launch
                        val stream = parseStream(root.toString())
                        if (stream != null) result.complete(stream)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
            launch {
                jobs.forEach { it.join() }
                result.complete(null)
            }
            val stream = result.await()
            jobs.forEach { it.cancel() }
            stream
        }
    }

    /**
     * Resolves a direct googlevideo URL for offline download. Audio picks the best
     * AAC/M4A track (plays in Android MediaPlayer); video picks the progressive MP4
     * that already carries audio (360p, itag 18).
     */
    suspend fun resolveDownload(
        videoId: String,
        formatType: String,
        qualityValue: String,
        hl: String = "en",
        gl: String = "US",
        httpClient: PhantomHttpClient,
        audioLanguage: String = ""
    ): DirectDownload? {
        if (PhantomConfig.isLocked()) return null
        for (spec in CLIENTS) {
            try {
                val root = fetchPlayerJson(videoId, hl, gl, spec, httpClient) ?: continue
                val download = parseDownload(root, formatType, qualityValue, spec.userAgent, audioLanguage)
                if (download != null) return download
                // If a specific language was requested but this client has no such track,
                // caller falls back to default (best track) on next client / default pass.
            } catch (_: Exception) {
            }
        }
        if (audioLanguage.isNotBlank() && audioLanguage != "orig") {
            // Last chance: best track ignoring language.
            for (spec in CLIENTS) {
                try {
                    val root = fetchPlayerJson(videoId, hl, gl, spec, httpClient) ?: continue
                    val download = parseDownload(root, formatType, qualityValue, spec.userAgent, "")
                    if (download != null) return download
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    /** Languages actually offered by this video for audio download. */
    suspend fun listDownloadAudioLanguages(
        videoId: String,
        hl: String = "en",
        gl: String = "US",
        httpClient: PhantomHttpClient
    ): List<DownloadAudioOption> {
        if (PhantomConfig.isLocked()) return emptyList()
        for (spec in CLIENTS) {
            try {
                val root = fetchPlayerJson(videoId, hl, gl, spec, httpClient) ?: continue
                val opts = parseAudioLanguages(root)
                if (opts.isNotEmpty()) return opts
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    internal fun parseAudioLanguages(root: JSONObject): List<DownloadAudioOption> {
        val status = root.optJSONObject("playabilityStatus")?.optString("status")
        if (status != "OK") return emptyList()
        val streaming = root.optJSONObject("streamingData") ?: return emptyList()
        val seen = LinkedHashMap<String, DownloadAudioOption>()
        fun consider(fmt: JSONObject) {
            val mime = fmt.optString("mimeType")
            if (!mime.startsWith("audio/")) return
            if (fmt.optString("url").isBlank() && fmt.optString("signatureCipher").isBlank()) return
            val at = fmt.optJSONObject("audioTrack")
            val xtLang = com.phantom.tube.player.audioTrackLanguageCode(fmt.optString("xtags"))
            val lang = when {
                fmt.optString("language").isNotBlank() -> fmt.optString("language")
                xtLang.isNotBlank() -> xtLang
                at != null && at.optString("id").isNotBlank() -> at.optString("id").substringBefore('.')
                else -> "orig"
            }
            val key = lang.lowercase()
            if (seen.containsKey(key)) return
            val rawName = at?.optString("displayName").orEmpty()
            val label = com.phantom.tube.player.audioTrackDisplayName(rawName, lang)
            val isOrig = key == "orig" || at?.optBoolean("audioIsDefault", false) == true
            seen[key] = DownloadAudioOption(languageCode = lang, label = label, isDefault = isOrig)
        }
        for (key in listOf("adaptiveFormats", "formats")) {
            val arr = streaming.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val fmt = arr.optJSONObject(i) ?: continue
                consider(fmt)
            }
        }
        val list = seen.values.toMutableList()
        // Put a default/original first if present, keep order otherwise.
        val defIdx = list.indexOfFirst { it.isDefault }
        if (defIdx > 0) {
            val d = list.removeAt(defIdx)
            list.add(0, d.copy(isDefault = true))
        }
        return list
    }

    internal fun parseDownload(
        root: JSONObject,
        formatType: String,
        qualityValue: String,
        userAgent: String = CLIENT_USER_AGENT,
        audioLanguage: String = ""
    ): DirectDownload? {
        val status = root.optJSONObject("playabilityStatus")?.optString("status")
        if (status != "OK") return null
        val streaming = root.optJSONObject("streamingData") ?: return null
        if (formatType == "audio") {
            fun langOf(fmt: JSONObject): String {
                val at = fmt.optJSONObject("audioTrack")
                val xtLang = com.phantom.tube.player.audioTrackLanguageCode(fmt.optString("xtags"))
                return when {
                    fmt.optString("language").isNotBlank() -> fmt.optString("language")
                    xtLang.isNotBlank() -> xtLang
                    at != null && at.optString("id").isNotBlank() -> at.optString("id").substringBefore('.')
                    else -> "orig"
                }
            }
            fun matchesLang(fmt: JSONObject): Boolean {
                if (audioLanguage.isBlank()) return true
                val l = langOf(fmt).lowercase()
                val want = audioLanguage.lowercase()
                return l == want || l.startsWith("$want-") || l.startsWith("${want}_") ||
                    want == "orig" && l == "orig"
            }
            var best: DirectDownload? = null
            var bestBitrate = -1L
            for (key in listOf("adaptiveFormats", "formats")) {
                val arr = streaming.optJSONArray(key) ?: continue
                for (i in 0 until arr.length()) {
                    val fmt = arr.optJSONObject(i) ?: continue
                    val url = fmt.optString("url")
                    if (url.isBlank()) continue
                    val mime = fmt.optString("mimeType")
                    if (!mime.startsWith("audio/mp4")) continue
                    if (!matchesLang(fmt)) continue
                    val bitrate = fmt.optLong("bitrate", 0L)
                    if (bitrate > bestBitrate) {
                        bestBitrate = bitrate
                        val kbps = (bitrate / 1000).toInt()
                        best = DirectDownload(
                            url = url,
                            mimeType = "audio/mp4",
                            fileExtension = ".m4a",
                            qualityLabel = if (kbps > 0) "$kbps kbps" else qualityValue + " kbps",
                            contentLength = fmt.optLong("contentLength", 0L),
                            userAgent = userAgent
                        )
                    }
                }
                if (best != null) break
            }
            return best
        }
        val formats = streaming.optJSONArray("formats") ?: return null
        var best: DirectDownload? = null
        for (i in 0 until formats.length()) {
            val fmt = formats.optJSONObject(i) ?: continue
            val url = fmt.optString("url")
            if (url.isBlank()) continue
            val mime = fmt.optString("mimeType")
            if (!mime.startsWith("video/mp4")) continue
            val stream = DirectDownload(
                url = url,
                mimeType = "video/mp4",
                fileExtension = ".mp4",
                qualityLabel = fmt.optString("qualityLabel").ifBlank { "360p" },
                contentLength = fmt.optLong("contentLength", 0L),
                userAgent = userAgent
            )
            if (fmt.optInt("itag") == 18) return stream
            if (best == null) best = stream
        }
        return best
    }

    internal fun parseStream(json: String): DirectStream? {
        return try {
            val root = JSONObject(json)
            val status = root.optJSONObject("playabilityStatus")?.optString("status")
            if (status != "OK") return null
            val streaming = root.optJSONObject("streamingData") ?: return null
            // Prefer progressive formats (video + audio in one file). Fall back to any video
            // format (including webm) when no progressive MP4 is offered.
            var best: DirectStream? = null
            for (arrayKey in listOf("formats", "adaptiveFormats")) {
                val formats = streaming.optJSONArray(arrayKey) ?: continue
                for (i in 0 until formats.length()) {
                    val fmt = formats.optJSONObject(i) ?: continue
                    val url = fmt.optString("url")
                    if (url.isBlank()) continue
                    val mime = fmt.optString("mimeType")
                    if (!mime.startsWith("video/")) continue
                    val stream = DirectStream(
                        url = url,
                        mimeType = mime.substringBefore(';'),
                        qualityLabel = fmt.optString("qualityLabel").ifBlank { "360p" }
                    )
                    // Prefer the progressive 360p MP4 stream that already carries audio.
                    if (mime.startsWith("video/mp4") && fmt.optInt("itag") == 18) return stream
                    if (best == null && mime.startsWith("video/mp4")) best = stream
                    else if (best == null) best = stream
                }
                if (arrayKey == "formats" && best != null) return best
            }
            best
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Streams and audio language names captured from the live player response of the
 * embedded player on this device. The player already has a valid signed URL and
 * the real audio track names, so downloads and language lists work even when a
 * fresh InnerTube player call is blocked.
 */
object CapturedMedia {
    data class NamedTrack(
        val id: String,
        val label: String,
        val languageCode: String,
        val isDefault: Boolean = false
    )

    private data class Stream(
        val url: String,
        val mimeType: String,
        val contentLength: Long,
        val bitrate: Long,
        val qualityLabel: String,
        val itag: Int,
        val trackId: String,
        val language: String,
        val label: String
    )

    private data class Entry(
        val ts: Long,
        val userAgent: String,
        val tracks: List<NamedTrack>,
        val audio: List<Stream>,
        val video: List<Stream>
    )

    private const val TTL_MS = 4 * 60 * 60 * 1000L
    private val entries = ConcurrentHashMap<String, Entry>()

    private fun cleanLang(trackId: String, language: String): String {
        if (language.isNotBlank()) return language.trim().lowercase()
        val decoded = com.phantom.tube.player.audioTrackLanguageCode(trackId)
        if (decoded.isNotBlank()) return decoded.trim().lowercase()
        return trackId.substringBefore(';').substringBefore('.').trim().lowercase()
    }

    fun put(json: String) {
        try {
            val root = JSONObject(json)
            val videoId = root.optString("videoId")
            if (videoId.isBlank()) return
            val userAgent = root.optString("userAgent")

            fun parseStreams(key: String): List<Stream> {
                val arr = root.optJSONArray(key) ?: return emptyList()
                val out = ArrayList<Stream>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url")
                    if (url.isBlank()) continue
                    out.add(
                        Stream(
                            url = url,
                            mimeType = o.optString("mimeType"),
                            contentLength = o.optLong("contentLength", 0L),
                            bitrate = o.optLong("bitrate", 0L),
                            qualityLabel = o.optString("qualityLabel"),
                            itag = o.optInt("itag", 0),
                            trackId = o.optString("id"),
                            language = o.optString("languageCode"),
                            label = o.optString("label")
                        )
                    )
                }
                return out
            }

            val tracks = ArrayList<NamedTrack>()
            val tArr = root.optJSONArray("tracks")
            if (tArr != null) {
                for (i in 0 until tArr.length()) {
                    val o = tArr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    tracks.add(
                        NamedTrack(
                            id = id,
                            label = o.optString("label"),
                            languageCode = o.optString("languageCode"),
                            isDefault = o.optBoolean("isDefault", false)
                        )
                    )
                }
            }
            val audio = parseStreams("audio")
            val video = parseStreams("video")
            if (audio.isEmpty() && video.isEmpty() && tracks.isEmpty()) return
            entries[videoId] = Entry(System.currentTimeMillis(), userAgent, tracks, audio, video)
        } catch (_: Exception) {
        }
    }

    private fun live(videoId: String): Entry? {
        val e = entries[videoId] ?: return null
        if (System.currentTimeMillis() - e.ts > TTL_MS) {
            entries.remove(videoId)
            return null
        }
        return e
    }

    fun audioTracks(videoId: String): List<NamedTrack> {
        val e = live(videoId) ?: return emptyList()
        if (e.tracks.isNotEmpty()) return e.tracks
        val seen = LinkedHashMap<String, NamedTrack>()
        for (s in e.audio) {
            val key = cleanLang(s.trackId, s.language)
            if (key.isBlank() || seen.containsKey(key)) continue
            val label = s.label.ifBlank {
                com.phantom.tube.player.audioTrackDisplayName("", key)
            }
            seen[key] = NamedTrack(s.trackId, label, key, false)
        }
        return seen.values.toList()
    }

    fun labelForKey(videoId: String, trackId: String, languageCode: String): String? {
        val e = live(videoId) ?: return null
        val want = cleanLang(trackId, languageCode)
        if (want.isBlank()) return null
        e.tracks.firstOrNull { cleanLang(it.id, it.languageCode) == want && it.label.isNotBlank() }?.let { return it.label }
        e.audio.firstOrNull { cleanLang(it.trackId, it.language) == want && it.label.isNotBlank() }?.let { return it.label }
        return null
    }

    fun resolveDownload(
        videoId: String,
        formatType: String,
        qualityValue: String,
        audioLanguage: String
    ): DirectDownload? {
        val e = live(videoId) ?: return null
        val ua = e.userAgent.ifBlank { PhantomConfig.getUserAgent() }
        if (formatType == "audio") {
            val want = audioLanguage.trim().lowercase()
            fun matches(s: Stream): Boolean {
                if (want.isBlank() || want == "orig") return true
                val l = cleanLang(s.trackId, s.language)
                return l == want || l.startsWith("$want-") || l.startsWith("${want}_")
            }
            val pool = e.audio.filter { it.mimeType.startsWith("audio/") && matches(it) }
            val best = pool.filter { it.mimeType.startsWith("audio/mp4") }.maxByOrNull { it.bitrate }
                ?: pool.maxByOrNull { it.bitrate }
                ?: return null
            val isMp4 = best.mimeType.startsWith("audio/mp4")
            val kbps = (best.bitrate / 1000).toInt()
            return DirectDownload(
                url = best.url,
                mimeType = if (isMp4) "audio/mp4" else best.mimeType.substringBefore(';'),
                fileExtension = if (isMp4) ".m4a" else ".webm",
                qualityLabel = if (kbps > 0) "$kbps kbps" else "$qualityValue kbps",
                contentLength = best.contentLength,
                userAgent = ua
            )
        }
        val progressive = e.video.filter { it.mimeType.startsWith("video/mp4") }
        val pick = progressive.firstOrNull { it.itag == 18 } ?: progressive.firstOrNull() ?: return null
        return DirectDownload(
            url = pick.url,
            mimeType = "video/mp4",
            fileExtension = ".mp4",
            qualityLabel = pick.qualityLabel.ifBlank { "360p" },
            contentLength = pick.contentLength,
            userAgent = ua
        )
    }
}
