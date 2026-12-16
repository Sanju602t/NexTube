package com.phantom.tube.data.download

import android.content.Context
import com.phantom.tube.R
import com.phantom.tube.core.config.PhantomConfig
import com.phantom.tube.core.network.HttpFormBody
import com.phantom.tube.core.network.HttpRequest
import com.phantom.tube.core.network.PhantomHttpClient
import com.phantom.tube.data.innertube.PlayerStreamResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

object PhantomDownloadEngine {

    // Plain client (no shared HTTP cache): player JSON must be fresh, and the
    // shared cache can serve stale/error responses from googlevideo endpoints.
    private val client: PhantomHttpClient by lazy {
        PhantomHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    fun getAudioQualities(context: Context? = null): List<AvailableQuality> = listOf(
        AvailableQuality(
            "mp3_320",
            "Best • M4A",
            context?.getString(R.string.download_desc_mp3_320) ?: "M4A • Best quality",
            "audio",
            "320"
        ),
        AvailableQuality(
            "mp3_256",
            "High • M4A",
            context?.getString(R.string.download_desc_mp3_256) ?: "M4A • High quality",
            "audio",
            "256"
        ),
        AvailableQuality(
            "mp3_128",
            "Compact • M4A",
            context?.getString(R.string.download_desc_mp3_128) ?: "M4A • Compact size",
            "audio",
            "128"
        )
    )

    fun getVideoQualities(context: Context? = null): List<AvailableQuality> = listOf(
        AvailableQuality(
            "mp4_1080",
            "1080p Full HD",
            context?.getString(R.string.download_desc_mp4_1080) ?: "MP4 • 1080p",
            "video",
            "1080"
        ),
        AvailableQuality(
            "mp4_720",
            "720p HD",
            context?.getString(R.string.download_desc_mp4_720) ?: "MP4 • 720p",
            "video",
            "720"
        ),
        AvailableQuality(
            "mp4_360",
            "360p",
            context?.getString(R.string.download_desc_mp4_360) ?: "MP4 • 360p",
            "video",
            "360"
        ),
        AvailableQuality(
            "mp4_240",
            "240p",
            context?.getString(R.string.download_desc_mp4_240) ?: "MP4 • 240p",
            "video",
            "240"
        ),
        AvailableQuality(
            "mp4_144",
            "144p",
            context?.getString(R.string.download_desc_mp4_144) ?: "MP4 • 144p",
            "video",
            "144"
        )
    )

    suspend fun listAudioLanguages(videoId: String): List<com.phantom.tube.data.innertube.DownloadAudioOption> =
        withContext(Dispatchers.IO) {
            val captured = com.phantom.tube.data.innertube.CapturedMedia.audioTracks(videoId)
            val remote = try {
                PlayerStreamResolver.listDownloadAudioLanguages(videoId, httpClient = client)
            } catch (_: Exception) {
                emptyList()
            }
            if (remote.isEmpty()) {
                return@withContext captured
                    .filter { it.languageCode.isNotBlank() }
                    .map {
                        com.phantom.tube.data.innertube.DownloadAudioOption(
                            languageCode = it.languageCode,
                            label = it.label.ifBlank { "Original" },
                            isDefault = it.isDefault
                        )
                    }
            }
            if (captured.isEmpty()) return@withContext remote
            return@withContext remote.map { r ->
                val base = r.languageCode.lowercase().substringBefore('-').substringBefore('_')
                val match = captured.firstOrNull {
                    val cBase = it.languageCode.lowercase().substringBefore('-').substringBefore('_')
                    cBase == base || it.id.substringBefore('.').lowercase() == base
                }
                val betterLabel = match?.label?.takeIf { it.isNotBlank() }
                if (betterLabel != null) r.copy(label = betterLabel) else r
            }
        }

    /**
     * Original Phantom converter flow (key -> converter). It returns a ready
     * MP3/MP4 link, independent of InnerTube client changes.
     */
    private suspend fun convertWithOriginalPhantom(
        videoId: String,
        quality: AvailableQuality,
        defaultConvertError: String
    ): Result<DownloadResult> {
        var lastError: Exception? = null
        val referer = PhantomConfig.getDownloadReferer()
        val origin = PhantomConfig.getDownloadOrigin()
        val userAgent = PhantomConfig.getUserAgent()

        for (attempt in 1..3) {
            try {
                val keyUrl = PhantomConfig.getDownloadKeyEndpoint(videoId)
                if (keyUrl.isBlank()) {
                    return Result.failure(Exception(defaultConvertError))
                }
                val keyReq = HttpRequest.Builder()
                    .url(keyUrl)
                    .header("Referer", referer)
                    .header("Origin", origin)
                    .header("User-Agent", userAgent)
                    .build()
                val tokenKey = client.newCall(keyReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use ""
                    val json = JSONObject(resp.body?.string() ?: "")
                    json.optString("key", "")
                }
                if (tokenKey.isBlank()) {
                    if (attempt < 3) {
                        delay(1000)
                        continue
                    }
                    return Result.failure(Exception(defaultConvertError))
                }

                val isAudio = quality.formatType == "audio"
                val formatParam = if (isAudio) "mp3" else "mp4"
                val audioBitrate = if (isAudio) quality.qualityValue else "128"
                val videoQuality = if (isAudio) "720" else quality.qualityValue
                val formBody = HttpFormBody.Builder()
                    .add("link", "https://youtu.be/$videoId")
                    .add("format", formatParam)
                    .add("audioBitrate", audioBitrate)
                    .add("videoQuality", videoQuality)
                    .add("filenameStyle", "pretty")
                    .add("vCodec", "h264")
                    .build()
                val convUrl = PhantomConfig.getDownloadConverterEndpoint()
                if (convUrl.isBlank()) {
                    return Result.failure(Exception(defaultConvertError))
                }
                val convReq = HttpRequest.Builder()
                    .url(convUrl)
                    .header("Referer", referer)
                    .header("Origin", origin)
                    .header("key", tokenKey)
                    .header("User-Agent", userAgent)
                    .post(formBody)
                    .build()
                val convJson = client.newCall(convReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    JSONObject(resp.body?.string() ?: "")
                }
                if (convJson != null) {
                    val downloadUrl = convJson.optString("url", "")
                    val filename = convJson.optString("filename", "Phantom_${quality.qualityValue}.$formatParam")
                    if (downloadUrl.isNotBlank()) {
                        val contentLength = probeContentLength(downloadUrl, referer, userAgent)
                        return Result.success(
                            DownloadResult(
                                url = downloadUrl,
                                filename = filename,
                                mimeType = if (isAudio) "audio/mpeg" else "video/mp4",
                                contentLength = contentLength
                            )
                        )
                    }
                    val errMsg = convJson.optString("errorMsg", "")
                    if (errMsg.contains("progress", ignoreCase = true) && attempt < 3) {
                        delay(1500)
                        continue
                    }
                    lastError = Exception(errMsg.ifBlank { defaultConvertError })
                } else {
                    lastError = Exception(defaultConvertError)
                }
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt < 3) delay(1000)
        }
        return Result.failure(lastError ?: Exception(defaultConvertError))
    }

    /**
     * Direct googlevideo streams often come back without a content length. Probe the link
     * with one tiny Range request so the download manager can show real percent progress
     * instead of staying at "Downloading..." with no percentage.
     */
    private fun ensureContentLength(result: DownloadResult): DownloadResult {
        if (result.contentLength > 0L) return result
        val referer = PhantomConfig.getDownloadReferer()
        val userAgent = result.userAgent.ifBlank { PhantomConfig.getUserAgent() }
        val probed = probeContentLength(result.url, referer, userAgent)
        return if (probed > 0L) result.copy(contentLength = probed) else result
    }

    /**
     * Read the total size of a download link so the download manager can show real
     * percent progress. Only reads headers (HEAD or a 1-byte Range request); never downloads the body.
     */
    private fun probeContentLength(downloadUrl: String, referer: String, userAgent: String): Long {
        try {
            val head = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Referer", referer)
                setRequestProperty("Accept-Encoding", "identity")
            }
            try {
                if (head.responseCode in 200..299) {
                    val len = head.contentLengthLong
                    if (len > 0L) return len
                }
            } finally {
                try { head.disconnect() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        }
        try {
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Referer", referer)
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Range", "bytes=0-0")
            }
            try {
                val code = conn.responseCode
                if (code == 206 || code == 200) {
                    val range = conn.getHeaderField("Content-Range").orEmpty()
                    val total = range.substringAfterLast('/', "").trim().toLongOrNull()
                    if (total != null && total > 0L) return total
                    val len = conn.contentLengthLong
                    if (len > 0L) return len
                }
            } finally {
                try { conn.disconnect() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        }
        return 0L
    }

    suspend fun convertMedia(
        videoId: String,
        quality: AvailableQuality,
        context: Context? = null,
        audioLanguage: String = ""
    ): Result<DownloadResult> = withContext(Dispatchers.IO) {
        val defaultConvertError = context?.getString(R.string.download_error_convert)
            ?: "Could not prepare this download. Please try again."

        // Standard downloads use Phantom's original converter first.
        if (audioLanguage.isBlank()) {
            convertWithOriginalPhantom(videoId, quality, defaultConvertError).getOrNull()?.let {
                return@withContext Result.success(it)
            }
        }

        // Multi-language or fallback: use the stream URLs captured from the player
        // that is already playing this video on the device. They are signed, valid
        // and carry the real audio language names.
        val captured = com.phantom.tube.data.innertube.CapturedMedia.resolveDownload(
            videoId = videoId,
            formatType = quality.formatType,
            qualityValue = quality.qualityValue,
            audioLanguage = audioLanguage
        )
        if (captured != null) {
            val langTag = if (audioLanguage.isNotBlank() && audioLanguage != "orig") {
                "_${audioLanguage.replace(' ', '_')}"
            } else ""
            val base = "NexTube_${videoId}_${captured.qualityLabel.replace(' ', '_')}$langTag" + captured.fileExtension
            return@withContext Result.success(
                ensureContentLength(
                    DownloadResult(
                        url = captured.url,
                        filename = base,
                        mimeType = captured.mimeType,
                        contentLength = captured.contentLength,
                        userAgent = captured.userAgent
                    )
                )
            )
        }

        // Resolve the stream on device through InnerTube.
        val direct = try {
            PlayerStreamResolver.resolveDownload(
                videoId = videoId,
                formatType = quality.formatType,
                qualityValue = quality.qualityValue,
                httpClient = client,
                audioLanguage = audioLanguage
            )
        } catch (_: Exception) {
            null
        }
        if (direct != null) {
            val langTag = if (audioLanguage.isNotBlank()) "_${audioLanguage.replace(' ', '_')}" else ""
            val base = "NexTube_${videoId}_${direct.qualityLabel.replace(' ', '_')}$langTag" + direct.fileExtension
            return@withContext Result.success(
                ensureContentLength(
                    DownloadResult(
                        url = direct.url,
                        filename = base,
                        mimeType = direct.mimeType,
                        contentLength = direct.contentLength,
                        userAgent = direct.userAgent
                    )
                )
            )
        }

        // Last chance for a selected multi-audio language: default converter link.
        if (audioLanguage.isNotBlank()) {
            convertWithOriginalPhantom(videoId, quality, defaultConvertError).getOrNull()?.let {
                return@withContext Result.success(it)
            }
        }

        Result.failure(Exception(defaultConvertError))
    }
}
