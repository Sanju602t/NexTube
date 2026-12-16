package com.phantom.tube.data.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.phantom.tube.PhantomApp
import com.phantom.tube.R
import com.phantom.tube.core.config.PhantomConfig
import com.phantom.tube.core.network.HttpCacheControl
import com.phantom.tube.core.network.HttpRequest
import com.phantom.tube.core.network.HttpResponse
import com.phantom.tube.core.network.HttpResponseBody
import com.phantom.tube.core.network.PhantomHttpClient
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.repository.PhantomRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object PhantomDownloader {

    private const val CHANNEL_ID = "phantom_downloads"

    /** Extra for the app intent: open the download manager when the app comes to front. */
    const val EXTRA_OPEN_DOWNLOADS = "com.phantom.tube.extra.OPEN_DOWNLOADS"

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, DownloadState>> = _downloadStates.asStateFlow()

    private val _activeDownloads = MutableStateFlow<List<ActiveDownload>>(emptyList())
    val activeDownloads: StateFlow<List<ActiveDownload>> = _activeDownloads.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val runtimes = ConcurrentHashMap<String, DownloadRuntime>()

    private class DownloadCancelledException : Exception("Download cancelled")

    private class DownloadRuntime(
        val video: VideoItem,
        val quality: AvailableQuality,
        val appContext: Context,
        val repository: PhantomRepository,
        val audioLanguage: String = "",
        val audioLanguageLabel: String = ""
    ) {
        val videoId: String = video.id
        @Volatile var formatLabel: String = if (quality.formatType == "audio") "M4A" else "MP4"

        @Volatile var cancelled = false
        @Volatile var paused = false
        @Volatile var resumeOffset = 0L
        @Volatile var totalBytes = 0L
        @Volatile var url = ""
        @Volatile var suggestedFileName = ""
        @Volatile var mimeType = "video/mp4"
        @Volatile var fileName = ""
        @Volatile var displayPath = ""
        @Volatile var contentUri: Uri? = null
        @Volatile var notificationId = 0
        @Volatile var directUserAgent = ""
        @Volatile var contentLength = 0L
    }

    fun getDownloadState(videoId: String): DownloadState {
        return _downloadStates.value[videoId] ?: DownloadState.Idle
    }

    fun resetDownloadState(videoId: String) {
        _downloadStates.update { it - videoId }
    }

    fun pauseDownload(videoId: String) {
        val runtime = runtimes[videoId] ?: return
        runtime.paused = true
        val current = _downloadStates.value[videoId]
        if (current is DownloadState.Downloading) {
            publishState(
                runtime,
                DownloadState.Paused(
                    qualityLabel = runtime.quality.label,
                    percent = current.percent,
                    bytesDownloaded = current.bytesDownloaded,
                    totalBytes = current.totalBytes
                )
            )
        }
    }

    fun resumeDownload(videoId: String) {
        val runtime = runtimes[videoId] ?: return
        runtime.paused = false
        val current = _downloadStates.value[videoId]
        if (current is DownloadState.Paused) {
            publishState(
                runtime,
                DownloadState.Downloading(
                    qualityLabel = runtime.quality.label,
                    percent = current.percent,
                    bytesDownloaded = current.bytesDownloaded,
                    totalBytes = current.totalBytes
                )
            )
        }
    }

    fun cancelDownload(videoId: String) {
        val runtime = runtimes[videoId] ?: return
        runtime.cancelled = true
        runtime.paused = false
        _downloadStates.update { it - videoId }
        _activeDownloads.update { list -> list.filterNot { it.videoId == videoId } }
        try {
            val manager = runtime.appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(runtime.notificationId)
        } catch (_: Exception) {
        }
    }

    fun resolveSafeContentUri(
        context: Context,
        rawUriString: String,
        fallbackFilePath: String = ""
    ): Uri? {
        if (rawUriString.isNotBlank()) {
            val parsed = Uri.parse(rawUriString)
            if (parsed.scheme.equals("content", ignoreCase = true)) {
                return parsed
            }
            if (parsed.scheme.equals("file", ignoreCase = true)) {
                val path = parsed.path
                if (!path.isNullOrBlank()) {
                    val file = File(path)
                    if (file.exists()) {
                        return runCatching {
                            FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                        }.getOrNull()
                    }
                }
            }
        }
        if (fallbackFilePath.isNotBlank()) {
            val file = File(fallbackFilePath)
            if (file.exists()) {
                return runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                }.getOrNull()
            }
        }
        return null
    }

    fun enqueueDownload(
        context: Context,
        video: VideoItem,
        quality: AvailableQuality,
        repository: PhantomRepository,
        audioLanguage: String = "",
        audioLanguageLabel: String = ""
    ) {
        val videoId = video.id
        val appContext = context.applicationContext
        if (jobs[videoId]?.isActive == true) return

        val runtime = DownloadRuntime(video, quality, appContext, repository, audioLanguage, audioLanguageLabel)
        runtime.notificationId = (System.currentTimeMillis() % 100000).toInt() + (videoId.hashCode() and 0xFF)
        runtimes[videoId] = runtime
        publishState(runtime, DownloadState.Converting(quality.label))

        val job = downloadScope.launch {
            try {
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        appContext,
                        appContext.getString(R.string.download_prep_toast, quality.label),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }

                val convertResult = PhantomDownloadEngine.convertMedia(videoId, quality, appContext, runtime.audioLanguage)
                if (runtime.cancelled) {
                    return@launch
                }
                convertResult.onSuccess { dlRes ->
                    runtime.url = dlRes.url
                    runtime.suggestedFileName = dlRes.filename
                    runtime.mimeType = dlRes.mimeType
                    runtime.directUserAgent = dlRes.userAgent
                    runtime.contentLength = dlRes.contentLength
                    runtime.formatLabel = when {
                        quality.formatType == "audio" -> if (dlRes.mimeType.contains("mpeg", ignoreCase = true)) "MP3" else "M4A"
                        else -> "MP4"
                    }
                    publishState(
                        runtime,
                        DownloadState.Downloading(
                            qualityLabel = if (audioLanguageLabel.isNotBlank()) "${quality.label} • $audioLanguageLabel" else quality.label,
                            percent = 0,
                            bytesDownloaded = 0L,
                            totalBytes = runtime.contentLength
                        )
                    )

                    val downloadRes = performDownload(runtime)
                    downloadRes.onSuccess { fileInfo ->
                        publishState(
                            runtime,
                            DownloadState.Success(
                                fileName = fileInfo.fileName,
                                filePath = fileInfo.filePath,
                                fileUri = fileInfo.fileUri
                            )
                        )

                        val entity = com.phantom.tube.core.database.DownloadEntity(
                            id = "${videoId}_${quality.formatType}_${quality.qualityValue}",
                            videoId = videoId,
                            title = video.title.ifBlank { fileInfo.fileName },
                            channelTitle = video.channelTitle,
                            thumbnailUrl = video.thumbnailUrl,
                            format = runtime.formatLabel,
                            qualityLabel = quality.label,
                            fileName = fileInfo.fileName,
                            fileUri = fileInfo.fileUri,
                            filePath = fileInfo.filePath,
                            fileSize = fileInfo.fileSize
                        )
                        repository.saveDownload(entity)

                        withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(
                                appContext,
                                appContext.getString(R.string.download_saved_toast, fileInfo.filePath),
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }.onFailure { dlErr ->
                        if (runtime.cancelled) return@onFailure
                        val msg = dlErr.message ?: appContext.getString(R.string.download_error_general)
                        publishState(runtime, DownloadState.Error(msg))
                        withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }.onFailure { convErr ->
                    if (runtime.cancelled) return@onFailure
                    val msg = convErr.message ?: appContext.getString(R.string.download_error_convert)
                    publishState(runtime, DownloadState.Error(msg))
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                jobs.remove(videoId)
                runtimes.remove(videoId)
                _activeDownloads.update { list -> list.filterNot { it.videoId == videoId } }
            }
        }
        jobs[videoId] = job
    }

    // Downloads use a plain HttpURLConnection client: the shared client rewrites
    // Accept-Encoding to gzip and caches responses, which breaks Range downloads
    // from googlevideo (wrong length / truncated stream).
    private val httpClient: PhantomHttpClient by lazy {
        PhantomHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.downloads_title),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.downloads_title)
                setShowBadge(false)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    private fun downloadsPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, com.phantom.tube.MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun publishState(runtime: DownloadRuntime, state: DownloadState) {
        _downloadStates.update { it + (runtime.videoId to state) }
        val inProgress = state is DownloadState.Converting ||
            state is DownloadState.Downloading ||
            state is DownloadState.Paused
        _activeDownloads.update { list ->
            val others = list.filterNot { it.videoId == runtime.videoId }
            if (!inProgress) {
                others
            } else {
                others + ActiveDownload(
                    videoId = runtime.videoId,
                    title = runtime.video.title.ifBlank { runtime.fileName.ifBlank { runtime.suggestedFileName } },
                    channelTitle = runtime.video.channelTitle,
                    thumbnailUrl = runtime.video.thumbnailUrl,
                    format = runtime.formatLabel,
                    qualityLabel = runtime.quality.label,
                    state = state
                )
            }
        }
    }

    private fun cleanupPartial(runtime: DownloadRuntime) {
        val uri = runtime.contentUri
        if (uri != null) {
            try {
                runtime.appContext.contentResolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
            runtime.contentUri = null
        }
        val name = runtime.fileName.ifBlank { runtime.suggestedFileName }
        val path = runtime.displayPath
        if (name.isNotBlank()) {
            try {
                if (path.isNotBlank() && !path.startsWith("Music/") && !path.startsWith("Download/")) {
                    val f = File(path)
                    if (f.exists()) f.delete()
                } else {
                    val isAudio = runtime.mimeType.contains("audio", ignoreCase = true)
                    val baseDir = Environment.getExternalStoragePublicDirectory(
                        if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_DOWNLOADS
                    )
                    val legacy = File(File(baseDir, "Phantom"), name)
                    if (legacy.exists()) legacy.delete()
                }
            } catch (_: Exception) {
            }
        }
        runtime.resumeOffset = 0L
    }

    private suspend fun performDownload(runtime: DownloadRuntime): Result<DownloadedFileInfo> =
        withContext(Dispatchers.IO) {
            val context = runtime.appContext
            createNotificationChannel(context)
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val isAudio = runtime.mimeType.contains("audio", ignoreCase = true)
            val ext = when {
                isAudio && runtime.mimeType.contains("mpeg", ignoreCase = true) -> ".mp3"
                isAudio -> ".m4a"
                else -> ".mp4"
            }

            var cleanName = runtime.suggestedFileName.trim()
                .replace("[\\\\/:*?\"<>|]".toRegex(), "_")
            if (cleanName.isBlank()) cleanName = "Phantom_${runtime.quality.qualityValue}"
            if (!cleanName.endsWith(ext, ignoreCase = true)) cleanName += ext
            runtime.fileName = cleanName

            fun updateNotification(percent: Int, downloaded: Long, total: Long, paused: Boolean) {
                if (notificationManager == null) return
                try {
                    val downloadedMb = String.format(Locale.US, "%.1f", downloaded / (1024f * 1024f))
                    val totalMb = if (total > 0) String.format(Locale.US, "%.1f MB", total / (1024f * 1024f)) else ""
                    val progressText = if (percent >= 0) "$percent% ($downloadedMb MB / $totalMb)" else "$downloadedMb MB"
                    val builder = Notification.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_sys_download)
                        .setContentTitle(context.getString(R.string.download_progress_title, runtime.video.title.ifBlank { cleanName }))
                        .setContentText(if (paused) context.getString(R.string.downloads_paused) else progressText)
                        .setProgress(100, percent.coerceIn(0, 100), percent < 0)
                        .setOngoing(!paused)
                        .setOnlyAlertOnce(true)
                        .setContentIntent(downloadsPendingIntent(context, runtime.notificationId))
                    notificationManager.notify(runtime.notificationId, builder.build())
                } catch (_: Exception) {
                }
            }

            fun showCompletedNotification() {
                if (notificationManager == null) return
                try {
                    val notif = Notification.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle(context.getString(R.string.download_success_title))
                        .setContentText(cleanName)
                        .setSubText(context.getString(R.string.downloads_title))
                        .setOngoing(false)
                        .setAutoCancel(true)
                        .setContentIntent(downloadsPendingIntent(context, runtime.notificationId))
                        .build()
                    notificationManager.notify(runtime.notificationId, notif)
                } catch (_: Exception) {
                }
            }

            var lastError: Exception? = null
            val referer = PhantomConfig.getDownloadReferer()
            val userAgent = PhantomConfig.getUserAgent()

            for (attempt in 1..3) {
                if (runtime.cancelled) break
                var response: HttpResponse? = null
                try {
                    val offset = runtime.resumeOffset
                    val isDirect = runtime.directUserAgent.isNotBlank()
                    // Native transfer: HttpURLConnection with useCaches=false so the
                    // global HttpResponseCache can never serve a stale/partial body,
                    // and identity encoding so googlevideo bytes stay untouched.
                    val dlConn = (URL(runtime.url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 30000
                        readTimeout = 60000
                        instanceFollowRedirects = true
                        useCaches = false
                        setRequestProperty("Cache-Control", "no-cache, no-store")
                        setRequestProperty("Pragma", "no-cache")
                        if (isDirect) {
                            setRequestProperty("User-Agent", runtime.directUserAgent)
                            setRequestProperty("Range", "bytes=$offset-")
                            setRequestProperty("Accept-Encoding", "identity")
                        } else {
                            setRequestProperty("Referer", referer)
                            setRequestProperty("User-Agent", userAgent)
                            setRequestProperty("Accept-Encoding", "identity")
                            if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
                        }
                    }
                    val respCode = dlConn.responseCode
                    if (respCode !in 200..299) {
                        try { dlConn.disconnect() } catch (_: Exception) {}
                        throw Exception(context.getString(R.string.download_error_general))
                    }
                    val contentTypeHeader = dlConn.contentType.orEmpty()
                    if (contentTypeHeader.contains("text/html", ignoreCase = true)) {
                        try { dlConn.disconnect() } catch (_: Exception) {}
                        throw Exception(context.getString(R.string.download_error_general))
                    }
                    val body = HttpResponseBody(
                        streamProvider = { dlConn.inputStream },
                        length = dlConn.contentLengthLong,
                        onClose = { try { dlConn.disconnect() } catch (_: Exception) {} }
                    )
                    // Keep `response` null: cleanup below uses body.close()/disconnect via onClose.
                    val supportsResume = respCode == 206
                    val baseOffset = if (offset > 0 && supportsResume) offset else 0L
                    if (offset > 0 && !supportsResume) {
                        // Server ignored the range: start this file again from zero.
                        if (runtime.contentUri != null) {
                            try {
                                context.contentResolver.delete(runtime.contentUri!!, null, null)
                            } catch (_: Exception) {
                            }
                            runtime.contentUri = null
                        }
                        runtime.resumeOffset = 0L
                    }
                    val bodyLength = body.contentLength()
                    val length = when {
                        bodyLength > 0L -> bodyLength
                        runtime.contentLength > 0L -> (runtime.contentLength - baseOffset).coerceAtLeast(0L)
                        else -> 0L
                    }
                    val totalBytes = if (baseOffset > 0L && length > 0L) length + baseOffset else length
                    runtime.totalBytes = if (totalBytes > 0L) totalBytes else 0L
                    updateNotification(
                        if (totalBytes > 0L) ((baseOffset * 100) / totalBytes).toInt() else -1,
                        baseOffset,
                        totalBytes,
                        paused = false
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val relativeSubfolder = if (isAudio) "Music/Phantom" else "Download/Phantom"
                        if (runtime.contentUri == null) {
                            val contentValues = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                                put(MediaStore.MediaColumns.MIME_TYPE, runtime.mimeType)
                                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeSubfolder)
                                put(MediaStore.MediaColumns.IS_PENDING, 1)
                            }
                            val collection = if (isAudio) {
                                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                            } else {
                                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                            }
                            runtime.contentUri = context.contentResolver.insert(collection, contentValues)
                                ?: throw Exception(context.getString(R.string.download_error_general))
                            runtime.displayPath = "$relativeSubfolder/$cleanName"
                        }
                        val uri = runtime.contentUri!!
                        val outputStream: OutputStream = context.contentResolver.openOutputStream(
                            uri,
                            if (baseOffset > 0) "wa" else "w"
                        ) ?: throw Exception(context.getString(R.string.download_error_general))

                        val totalRead = copyToOutput(
                            runtime = runtime,
                            body = body,
                            outputStream = outputStream,
                            startOffset = baseOffset,
                            totalBytes = totalBytes,
                            onProgress = { percent, downloaded, total, isPaused ->
                                updateNotification(percent, downloaded, total, isPaused)
                            }
                        )

                        if (totalRead <= 0L || (totalBytes > 0L && totalRead < totalBytes)) {
                            throw Exception(context.getString(R.string.download_error_general))
                        }

                        val finishValues = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        context.contentResolver.update(uri, finishValues, null, null)

                        showCompletedNotification()
                        return@withContext Result.success(
                            DownloadedFileInfo(
                                fileName = cleanName,
                                fileUri = uri.toString(),
                                filePath = runtime.displayPath,
                                fileSize = totalRead,
                                mimeType = runtime.mimeType
                            )
                        )
                    } else {
                        val hasStoragePerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasStoragePerm) {
                            throw SecurityException(context.getString(R.string.download_storage_permission_denied))
                        }

                        // Native fetch: identity encoding, no gzip rewriting, no cache.
                        val dlConn = (URL(runtime.url).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 30000
                            readTimeout = 60000
                            instanceFollowRedirects = true
                            useCaches = false
                            setRequestProperty("User-Agent", runtime.directUserAgent.ifBlank { userAgent })
                            setRequestProperty("Accept-Encoding", "identity")
                            if (baseOffset > 0) setRequestProperty("Range", "bytes=$baseOffset-")
                        }
                        val connCode = dlConn.responseCode
                        if (connCode !in 200..299) {
                            dlConn.disconnect()
                            throw Exception(context.getString(R.string.download_error_general))
                        }
                        val baseDir = Environment.getExternalStoragePublicDirectory(
                            if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_DOWNLOADS
                        )
                        val targetDir = File(baseDir, "Phantom")
                        if (!targetDir.exists() && !targetDir.mkdirs()) {
                            throw Exception(context.getString(R.string.download_error_general))
                        }
                        val targetFile = File(targetDir, cleanName)
                        runtime.displayPath = targetFile.absolutePath

                        val outputStream = FileOutputStream(targetFile, baseOffset > 0)
                        val legacyBody = HttpResponseBody(
                            streamProvider = { dlConn.inputStream },
                            length = dlConn.contentLengthLong,
                            onClose = { try { dlConn.disconnect() } catch (_: Exception) {} }
                        )
                        val totalRead = copyToOutput(
                            runtime = runtime,
                            body = legacyBody,
                            outputStream = outputStream,
                            startOffset = baseOffset,
                            totalBytes = totalBytes,
                            onProgress = { percent, downloaded, total, isPaused ->
                                updateNotification(percent, downloaded, total, isPaused)
                            }
                        )

                        try { dlConn.disconnect() } catch (_: Exception) {}
                        if (totalRead <= 0L || (totalBytes > 0L && totalRead < totalBytes) ||
                            !targetFile.exists() || targetFile.length() <= 0L
                        ) {
                            throw Exception(context.getString(R.string.download_error_general))
                        }

                        val fileUri = runCatching {
                            FileProvider.getUriForFile(context, "${context.packageName}.provider", targetFile)
                        }.getOrElse { Uri.fromFile(targetFile) }

                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(targetFile.absolutePath),
                            arrayOf(runtime.mimeType),
                            null
                        )

                        showCompletedNotification()
                        return@withContext Result.success(
                            DownloadedFileInfo(
                                fileName = cleanName,
                                fileUri = fileUri.toString(),
                                filePath = targetFile.absolutePath,
                                fileSize = totalRead,
                                mimeType = runtime.mimeType
                            )
                        )
                    }
                } catch (cancel: DownloadCancelledException) {
                    lastError = cancel
                    break
                } catch (e: Exception) {
                    if (runtime.cancelled) {
                        lastError = DownloadCancelledException()
                        break
                    }
                    lastError = e
                    if (attempt < 3) {
                        // googlevideo URLs expire quickly: get a fresh signed URL
                        // for the next attempt instead of reusing the dead one.
                        val fresh = PhantomDownloadEngine.convertMedia(
                            runtime.video.id, runtime.quality, runtime.appContext, runtime.audioLanguage
                        ).getOrNull()
                        if (fresh != null) {
                            runtime.url = fresh.url
                            runtime.directUserAgent = fresh.userAgent
                            if (fresh.contentLength > 0) runtime.contentLength = fresh.contentLength
                            if (runtime.mimeType.isBlank()) runtime.mimeType = fresh.mimeType
                        }
                        delay(1000)
                        continue
                    }
                } finally {
                    try {
                        response?.close()
                    } catch (_: Exception) {
                    }
                }
            }

            if (runtime.cancelled) {
                cleanupPartial(runtime)
                _downloadStates.update { it - runtime.videoId }
                try {
                    notificationManager?.cancel(runtime.notificationId)
                } catch (_: Exception) {
                }
                return@withContext Result.failure(DownloadCancelledException())
            }

            cleanupPartial(runtime)
            try {
                notificationManager?.cancel(runtime.notificationId)
            } catch (_: Exception) {
            }
            Result.failure(lastError ?: Exception(context.getString(R.string.download_error_general)))
        }

    private suspend fun copyToOutput(
        runtime: DownloadRuntime,
        body: HttpResponseBody,
        outputStream: OutputStream,
        startOffset: Long,
        totalBytes: Long,
        onProgress: (percent: Int, downloaded: Long, total: Long, paused: Boolean) -> Unit
    ): Long {
        var totalRead = startOffset
        var lastReport = 0L
        val buffer = ByteArray(32 * 1024)
        var pausedStateShown = false

        body.byteStream().use { input ->
            outputStream.use { output ->
                while (true) {
                    if (runtime.cancelled) throw DownloadCancelledException()
                    if (runtime.paused) {
                        if (!pausedStateShown) {
                            pausedStateShown = true
                            output.flush()
                            val percent = if (totalBytes > 0) ((totalRead * 100) / totalBytes).toInt() else -1
                            publishState(
                                runtime,
                                DownloadState.Paused(runtime.quality.label, percent, totalRead, totalBytes)
                            )
                            onProgress(percent, totalRead, totalBytes, true)
                        }
                        while (runtime.paused && !runtime.cancelled) {
                            delay(250)
                        }
                        if (runtime.cancelled) throw DownloadCancelledException()
                        pausedStateShown = false
                        publishState(
                            runtime,
                            DownloadState.Downloading(
                                runtime.quality.label,
                                if (totalBytes > 0) ((totalRead * 100) / totalBytes).toInt() else -1,
                                totalRead,
                                totalBytes
                            )
                        )
                    }

                    val bytesRead = input.read(buffer)
                    if (bytesRead == -1) break
                    output.write(buffer, 0, bytesRead)
                    totalRead += bytesRead
                    runtime.resumeOffset = totalRead

                    val now = System.currentTimeMillis()
                    if (now - lastReport > 250) {
                        lastReport = now
                        val percent = if (totalBytes > 0) ((totalRead * 100) / totalBytes).toInt() else -1
                        publishState(
                            runtime,
                            DownloadState.Downloading(runtime.quality.label, percent, totalRead, totalBytes)
                        )
                        onProgress(percent, totalRead, totalBytes, false)
                    }
                }
                output.flush()
            }
        }
        return totalRead
    }

    fun openDownloadedFile(context: Context, fileUriString: String, mimeType: String) {
        try {
            val uri = resolveSafeContentUri(context, fileUriString) ?: Uri.parse(fileUriString)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.downloads_chooser_play)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                context,
                context.getString(R.string.downloads_toast_no_external),
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
}
