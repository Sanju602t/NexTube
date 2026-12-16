package com.phantom.tube.ui.screens.player.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.phantom.tube.ui.components.PhantomIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.phantom.tube.core.util.LocalNotificationPermissionRequester
import com.phantom.tube.core.util.findActivity
import com.phantom.tube.core.util.safeStartActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phantom.tube.R
import androidx.compose.ui.unit.sp
import com.phantom.tube.core.image.PhantomAsyncImage
import com.phantom.tube.core.image.PhantomImageRequest
import com.phantom.tube.core.theme.AvatarPlaceholderBg
import com.phantom.tube.core.theme.CardBackground
import com.phantom.tube.core.theme.ControlSurfaceMuted
import com.phantom.tube.core.theme.GlassBorderLight
import com.phantom.tube.core.theme.GlassHandleColor
import com.phantom.tube.core.theme.GlassSheetScrim
import com.phantom.tube.core.theme.ObsidianDark
import com.phantom.tube.core.theme.ProgressTrackDark
import com.phantom.tube.core.theme.TextMuted
import com.phantom.tube.core.theme.TextPrimary
import com.phantom.tube.core.theme.TextSecondary
import com.phantom.tube.core.theme.YouTubeRed
import com.phantom.tube.core.theme.phantomGlassSheet
import com.phantom.tube.data.download.AvailableQuality
import com.phantom.tube.data.download.DownloadState
import com.phantom.tube.data.download.PhantomDownloadEngine
import com.phantom.tube.data.download.PhantomDownloader
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.repository.PhantomRepository
import com.phantom.tube.ui.components.PhantomIconButton
import com.phantom.tube.ui.components.iosBounceClick
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadFormatSheet(
    video: VideoItem,
    repository: PhantomRepository,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    val context = LocalContext.current
    val requestNotificationPermission = LocalNotificationPermissionRequester.current
    var selectedFormatTab by remember { mutableIntStateOf(0) } // 0 = Audio (M4A), 1 = Video (MP4)
    var pendingDownloadQuality by remember { mutableStateOf<AvailableQuality?>(null) }
    var pendingAudioLanguage by remember { mutableStateOf("") }
    var pendingAudioLanguageLabel by remember { mutableStateOf("") }
    var audioLanguages by remember(video.id) { mutableStateOf<List<com.phantom.tube.data.innertube.DownloadAudioOption>>(emptyList()) }
    var audioLanguagesLoaded by remember(video.id) { mutableStateOf(false) }
    var selectedAudioLanguage by remember(video.id) { mutableStateOf("") }
    var showLanguagePanel by remember(video.id) { mutableStateOf(false) }
    LaunchedEffect(video.id) {
        audioLanguagesLoaded = false
        val langs = try { PhantomDownloadEngine.listAudioLanguages(video.id) } catch (_: Exception) { emptyList() }
        audioLanguages = langs
        audioLanguagesLoaded = true
        val pref = try { repository.preferences?.preferredAudioLanguage?.value } catch (_: Exception) { null }
        val pick = langs.firstOrNull { it.languageCode.equals(pref, ignoreCase = true) }
            ?: langs.firstOrNull { it.languageCode.equals("hi", ignoreCase = true) }
            ?: langs.firstOrNull { it.isDefault }
            ?: langs.firstOrNull()
        selectedAudioLanguage = pick?.languageCode ?: ""
    }
    var showStorageSettingsDialog by remember { mutableStateOf(false) }

    val activeDownloads by PhantomDownloader.downloadStates.collectAsState()
    val downloadState = activeDownloads[video.id] ?: DownloadState.Idle

    val audioQualities = remember(context) { PhantomDownloadEngine.getAudioQualities(context) }
    val videoQualities = remember(context) { PhantomDownloadEngine.getVideoQualities(context) }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val queued = pendingDownloadQuality
        pendingDownloadQuality = null
        if (granted && queued != null) {
            requestNotificationPermission()
            PhantomDownloader.enqueueDownload(
                context = context,
                video = video,
                quality = queued,
                repository = repository,
                audioLanguage = pendingAudioLanguage,
                audioLanguageLabel = pendingAudioLanguageLabel
            )
        } else if (!granted) {
            val activity = context.findActivity()
            val canShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            if (!canShowRationale && activity != null) {
                showStorageSettingsDialog = true
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.download_storage_permission_denied),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun startQueuedDownload(quality: AvailableQuality, audioLanguage: String, audioLanguageLabel: String) {
        requestNotificationPermission()
        PhantomDownloader.enqueueDownload(
            context = context,
            video = video,
            quality = quality,
            repository = repository,
            audioLanguage = audioLanguage,
            audioLanguageLabel = audioLanguageLabel
        )
    }

    // Android 13+: Photos/Music permission (shows in app permission list). Download
    // itself saves through MediaStore, so a deny still continues after the prompt.
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val queued = pendingDownloadQuality
        pendingDownloadQuality = null
        if (queued != null) {
            startQueuedDownload(queued, pendingAudioLanguage, pendingAudioLanguageLabel)
        }
    }

    fun triggerDownload(quality: AvailableQuality, audioLanguage: String = selectedAudioLanguage, audioLanguageLabel: String = "") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                pendingDownloadQuality = quality
                pendingAudioLanguage = audioLanguage
                pendingAudioLanguageLabel = audioLanguageLabel
                // Pehle runtime permission mango; settings sirf tab jab system khud mana kare.
                val act = context.findActivity()
                val neverAsk = act != null && !ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                if (neverAsk && act != null) {
                    showStorageSettingsDialog = true
                } else {
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
                return
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val wanted = listOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            val missing = wanted.any {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing) {
                pendingDownloadQuality = quality
                pendingAudioLanguage = audioLanguage
                pendingAudioLanguageLabel = audioLanguageLabel
                mediaPermissionLauncher.launch(wanted.toTypedArray())
                return
            }
        } else {
            // Android 10-12: legacy read permission (optional, ask once).
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                pendingDownloadQuality = quality
                pendingAudioLanguage = audioLanguage
                pendingAudioLanguageLabel = audioLanguageLabel
                mediaPermissionLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
                return
            }
        }
        startQueuedDownload(quality, audioLanguage, audioLanguageLabel)
    }

    val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = GlassSheetScrim,
        contentColor = TextPrimary,
        tonalElevation = 0.dp,
        windowInsets = WindowInsets(0, 0, 0, 0),
        shape = sheetShape,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .phantomGlassSheet(shape = sheetShape)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(GlassHandleColor)
                )
            }
            // HEADER BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(YouTubeRed.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhantomIcons.Download,
                            contentDescription = null,
                            tint = YouTubeRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Text(
                        text = stringResource(R.string.download_sheet_title),
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                PhantomIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    size = 48.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // VIDEO PREVIEW CARD
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardBackground)
                    .border(1.dp, ControlSurfaceMuted, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val previewThumbRequest = remember(video.thumbnailUrl, context) {
                    PhantomImageRequest.Builder(context)
                        .data(video.thumbnailUrl)
                        .size(160, 96)
                        .allowRgb565(true)
                        .build()
                }
                PhantomAsyncImage(
                    model = previewThumbRequest,
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 80.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = video.channelTitle,
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // DIRECTORY BADGE (Zero Permission Info)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A231C))
                    .border(1.dp, Color(0xFF2E4834), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF4CAF50))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.download_storage_note),
                    color = Color(0xFFA5D6A7),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ANIMATED STATE (Idle vs Converting vs Downloading vs Success vs Error)
            AnimatedContent(
                targetState = downloadState,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                },
                label = "download_state_content"
            ) { state ->
                when (state) {
                    is DownloadState.Idle -> {
                        Column {
                            // FORMAT SEGMENT TABS (Audio vs Video)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CardBackground)
                                    .padding(4.dp)
                            ) {
                                FormatTabItem(
                                    title = stringResource(R.string.download_audio_tab),
                                    icon = PhantomIcons.MusicNote,
                                    isSelected = selectedFormatTab == 0,
                                    onClick = { selectedFormatTab = 0 },
                                    modifier = Modifier.weight(1f)
                                )

                                Spacer(modifier = Modifier.width(6.dp))

                                FormatTabItem(
                                    title = stringResource(R.string.download_video_tab),
                                    icon = PhantomIcons.Movie,
                                    isSelected = selectedFormatTab == 1,
                                    onClick = { selectedFormatTab = 1 },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // AUDIO LANGUAGE: chhota option. Click par neeche panel khulta hai.
                            if (audioLanguages.size > 1) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CardBackground)
                                        .border(1.dp, ControlSurfaceMuted, RoundedCornerShape(10.dp))
                                        .iosBounceClick { showLanguagePanel = !showLanguagePanel }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(imageVector = PhantomIcons.VolumeUp, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(text = stringResource(R.string.download_audio_language_title), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                    val curLabel = audioLanguages.firstOrNull { it.languageCode == selectedAudioLanguage }?.label.orEmpty()
                                    Text(text = curLabel, color = TextMuted, fontSize = 12.sp, maxLines = 1)
                                }
                                if (showLanguagePanel) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        audioLanguages.forEach { opt ->
                                            val isSel = selectedAudioLanguage == opt.languageCode
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isSel) YouTubeRed.copy(alpha = 0.16f) else CardBackground)
                                                    .border(1.dp, if (isSel) YouTubeRed else ControlSurfaceMuted, RoundedCornerShape(10.dp))
                                                    .iosBounceClick {
                                                        selectedAudioLanguage = opt.languageCode
                                                        showLanguagePanel = false
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(text = opt.label, color = TextPrimary, fontSize = 13.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                                                if (isSel) Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = YouTubeRed, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            } else if (!audioLanguagesLoaded) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(text = stringResource(R.string.download_audio_language_loading), color = TextMuted, fontSize = 11.sp)
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // QUALITY OPTIONS LIST
                            val currentQualities = if (selectedFormatTab == 0) audioQualities else videoQualities

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                currentQualities.forEach { quality ->
                                    QualityCardItem(
                                        quality = quality,
                                        onSelect = {
                                            val hasMultiAudio = audioLanguages.size > 1
                                            val langCode = if (hasMultiAudio) selectedAudioLanguage else ""
                                            val lbl = if (hasMultiAudio) {
                                                audioLanguages.firstOrNull { it.languageCode == selectedAudioLanguage }?.label.orEmpty()
                                            } else ""
                                            triggerDownload(quality, langCode, lbl)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    is DownloadState.Converting -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardBackground)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(42.dp),
                                color = YouTubeRed,
                                strokeWidth = 3.dp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.download_prep_title, state.qualityLabel),
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.download_prep_connecting),
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    is DownloadState.Paused -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardBackground)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.downloads_paused),
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (state.percent >= 0) "${state.percent}%" else state.qualityLabel,
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    is DownloadState.Downloading -> {
                        val locale = Locale.getDefault()
                        val downloadedMb = String.format(locale, "%.1f", state.bytesDownloaded / (1024f * 1024f))
                        val totalMb = if (state.totalBytes > 0) String.format(locale, "%.1f MB", state.totalBytes / (1024f * 1024f)) else "..."

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardBackground)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.download_progress_title, state.qualityLabel),
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = if (state.percent >= 0) "${state.percent}%" else "",
                                    color = YouTubeRed,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (state.percent >= 0) {
                                LinearProgressIndicator(
                                    progress = { (state.percent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = YouTubeRed,
                                    trackColor = ProgressTrackDark
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = YouTubeRed,
                                    trackColor = ProgressTrackDark
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "$downloadedMb MB / $totalMb • " + stringResource(R.string.download_progress_bg_note),
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    is DownloadState.Success -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardBackground)
                                .border(1.dp, Color(0xFF2E4834), RoundedCornerShape(16.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF4CAF50).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF4CAF50),
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = stringResource(R.string.download_success_title),
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = state.fileName,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "${stringResource(R.string.download_saved_toast, state.filePath)}\n${stringResource(R.string.download_success_detected_note)}",
                                color = TextMuted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ControlSurfaceMuted)
                                        .iosBounceClick { onDismiss() }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_close),
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(YouTubeRed)
                                        .iosBounceClick {
                                            PhantomDownloader.openDownloadedFile(
                                                context = context,
                                                fileUriString = state.fileUri,
                                                mimeType = if (state.fileName.endsWith(".mp3", true) || state.fileName.endsWith(".m4a", true)) "audio/*" else "video/*"
                                            )
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = PhantomIcons.FolderOpen,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.download_open_file),
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is DownloadState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardBackground)
                                .border(1.dp, Color(0xFF4A2525), RoundedCornerShape(16.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(YouTubeRed.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = YouTubeRed,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = stringResource(R.string.download_failed_title),
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = state.message,
                                color = TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ControlSurfaceMuted)
                                    .iosBounceClick { PhantomDownloader.resetDownloadState(video.id) }
                                    .padding(horizontal = 20.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.common_retry),
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showStorageSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showStorageSettingsDialog = false },
            containerColor = com.phantom.tube.core.theme.YouTubeSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.download_storage_permission_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = stringResource(R.string.download_storage_permission_desc))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStorageSettingsDialog = false
                        val settingsIntent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.safeStartActivity(settingsIntent)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_open_settings),
                        color = YouTubeRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showStorageSettingsDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_close),
                        color = TextSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun FormatTabItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (isSelected) YouTubeRed else Color.Transparent)
            .iosBounceClick { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) Color.White else TextMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                color = if (isSelected) Color.White else TextMuted,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun QualityCardItem(
    quality: AvailableQuality,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardBackground)
            .border(1.dp, ControlSurfaceMuted, RoundedCornerShape(12.dp))
            .iosBounceClick { onSelect() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ControlSurfaceMuted)
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (quality.formatType == "audio") "M4A" else "MP4",
                    color = if (quality.formatType == "audio") Color(0xFF81C784) else Color(0xFF64B5F6),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Text(
                    text = quality.label,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = quality.sizeDescription,
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(AvatarPlaceholderBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = PhantomIcons.Download,
                contentDescription = stringResource(R.string.player_download),
                tint = TextPrimary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
