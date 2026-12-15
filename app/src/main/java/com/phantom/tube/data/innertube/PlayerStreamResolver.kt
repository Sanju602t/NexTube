package com.phantom.tube.data.innertube

import com.phantom.tube.core.config.PhantomConfig
import com.phantom.tube.core.network.HttpMediaType.Companion.toMediaType
import com.phantom.tube.core.network.HttpRequest
import com.phantom.tube.core.network.HttpRequestBody.Companion.toRequestBody
import com.phantom.tube.core.network.PhantomHttpClient
import org.json.JSONObject

/** A direct playable stream used as a fallback when the embed player is restricted. */
data class DirectStream(
    val url: String,
    val mimeType: String,
    val qualityLabel: String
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
 * Resolves a progressive MP4 stream through the InnerTube player endpoint using the
 * ANDROID_VR client. Some videos block iframe embedding (errors 101/150), but their
 * progressive stream is still available to this client. Everything stays on device.
 */
object PlayerStreamResolver {
    private const val PLAYER_ENDPOINT = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
    const val CLIENT_USER_AGENT =
        "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    private suspend fun fetchPlayerJson(
        videoId: String,
        hl: String,
        gl: String,
        httpClient: PhantomHttpClient
    ): JSONObject? {
        val client = JSONObject().apply {
            put("clientName", "ANDROID_VR")
            put("clientVersion", "1.62.27")
            put("deviceMake", "Oculus")
            put("deviceModel", "Quest 3")
            put("androidSdkVersion", 32)
            put("osName", "Android")
            put("osVersion", "12L")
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
            .header("User-Agent", CLIENT_USER_AGENT)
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
        return try {
            val root = fetchPlayerJson(videoId, hl, gl, httpClient) ?: return null
            parseStream(root.toString())
        } catch (_: Exception) {
            null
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
        httpClient: PhantomHttpClient
    ): DirectDownload? {
        if (PhantomConfig.isLocked()) return null
        return try {
            val root = fetchPlayerJson(videoId, hl, gl, httpClient) ?: return null
            parseDownload(root, formatType, qualityValue)
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseDownload(root: JSONObject, formatType: String, qualityValue: String): DirectDownload? {
        val status = root.optJSONObject("playabilityStatus")?.optString("status")
        if (status != "OK") return null
        val streaming = root.optJSONObject("streamingData") ?: return null
        if (formatType == "audio") {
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
                            userAgent = CLIENT_USER_AGENT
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
                userAgent = CLIENT_USER_AGENT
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
            val formats = root.optJSONObject("streamingData")?.optJSONArray("formats") ?: return null
            var best: DirectStream? = null
            for (i in 0 until formats.length()) {
                val fmt = formats.optJSONObject(i) ?: continue
                val url = fmt.optString("url")
                if (url.isBlank()) continue
                val mime = fmt.optString("mimeType")
                if (!mime.startsWith("video/mp4")) continue
                val stream = DirectStream(
                    url = url,
                    mimeType = mime.substringBefore(';'),
                    qualityLabel = fmt.optString("qualityLabel").ifBlank { "360p" }
                )
                // Prefer the progressive 360p stream that already carries audio.
                if (fmt.optInt("itag") == 18) return stream
                if (best == null) best = stream
            }
            best
        } catch (_: Exception) {
            null
        }
    }
}
