package com.phantom.tube.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.filled.Info
import com.phantom.tube.ui.components.PhantomIcons
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phantom.tube.BuildConfig
import com.phantom.tube.R
import com.phantom.tube.core.theme.YouTubeDark
import com.phantom.tube.core.util.LocaleHelper
import com.phantom.tube.core.util.RegionHelper
import com.phantom.tube.core.util.findActivity
import com.phantom.tube.core.util.openExternalUrl
import com.phantom.tube.core.util.sendFeedbackEmail
import com.phantom.tube.data.repository.PhantomRepository
import com.phantom.tube.data.settings.PhantomPreferences
import com.phantom.tube.ui.screens.settings.components.SettingsConfirmDialog
import com.phantom.tube.ui.screens.settings.components.SettingsDivider
import com.phantom.tube.ui.screens.settings.components.SettingsFeedbackDialog
import com.phantom.tube.ui.screens.settings.components.SettingsGroupCard
import com.phantom.tube.ui.screens.settings.components.SettingsSectionHeader
import com.phantom.tube.ui.screens.settings.components.SettingsSingleChoiceDialog
import com.phantom.tube.ui.screens.settings.components.SettingsSubScreenHeader
import com.phantom.tube.ui.screens.settings.components.SettingsToggleRow
import com.phantom.tube.ui.screens.settings.components.SettingsValueRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SettingsScreen(
    preferences: PhantomPreferences,
    repository: PhantomRepository,
    onBackClick: () -> Unit,
    onCheckUpdateClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appLanguage by preferences.appLanguage.collectAsState()
    val contentCountry by preferences.contentCountry.collectAsState()
    val defaultQuality by preferences.defaultQuality.collectAsState()
    val preferredAudioLanguage by preferences.preferredAudioLanguage.collectAsState()
    val defaultSpeed by preferences.defaultSpeed.collectAsState()
    val doubleTapSeekSeconds by preferences.doubleTapSeekSeconds.collectAsState()
    val bgPlayback by preferences.backgroundPlaybackEnabled.collectAsState()
    val autoPip by preferences.autoPipEnabled.collectAsState()
    val miniPlayerStyle by preferences.miniPlayerStyle.collectAsState()
    val themeMode by preferences.themeMode.collectAsState()

    val sbEnabled by preferences.sponsorBlockEnabled.collectAsState()
    val sbAutoSkip by preferences.sponsorBlockAutoSkip.collectAsState()
    val skipSponsor by preferences.skipSponsor.collectAsState()
    val skipSelfPromo by preferences.skipSelfPromo.collectAsState()
    val skipInteraction by preferences.skipInteraction.collectAsState()
    val skipIntro by preferences.skipIntro.collectAsState()
    val skipOutro by preferences.skipOutro.collectAsState()

    val pauseWatchHistory by preferences.pauseWatchHistory.collectAsState()

    val shortsPlaybackSpeed by preferences.shortsPlaybackSpeed.collectAsState()
    val shortsQuality by preferences.shortsQuality.collectAsState()
    val shortsPreloadCount by preferences.shortsPreloadCount.collectAsState()

    val recoPersonalized by preferences.recoPersonalized.collectAsState()
    val recoDiversity by preferences.recoDiversity.collectAsState()
    val recoHalfLife by preferences.recoHalfLifeDays.collectAsState()
    val recoContext by preferences.recoContextAware.collectAsState()
    val recoLearnWatch by preferences.recoLearnWatch.collectAsState()
    val recoLearnSearch by preferences.recoLearnSearch.collectAsState()
    val recoLearnLikes by preferences.recoLearnLikes.collectAsState()
    val recoPaused by preferences.recoPauseLearning.collectAsState()
    val recoBlockedChannels by preferences.recoBlockedChannels.collectAsState()
    val recoBlockedTopics by preferences.recoBlockedTopics.collectAsState()

    var cacheSizeBytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        cacheSizeBytes = withContext(Dispatchers.IO) {
            preferences.getCacheSizeBytes(context)
        }
    }

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showRegionDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showPreferredAudioLanguageDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSeekDialog by remember { mutableStateOf(false) }
    var showMiniPlayerStyleDialog by remember { mutableStateOf(false) }
    var showClearWatchHistoryConfirm by remember { mutableStateOf(false) }
    var showClearSearchHistoryConfirm by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showTasteMemoryDialog by remember { mutableStateOf(false) }
    var showTasteScreen by remember { mutableStateOf(false) }
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showShortsSpeedDialog by remember { mutableStateOf(false) }
    var showShortsQualityDialog by remember { mutableStateOf(false) }
    var showShortsPreloadDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (showTasteScreen) showTasteScreen = false else onBackClick()
    }

    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val qualityOptions = listOf(
        "auto" to stringResource(R.string.settings_quality_auto),
        "highres" to stringResource(R.string.settings_quality_highest),
        "hd1080" to "1080p Full HD",
        "hd720" to "720p HD",
        "large" to "480p",
        "medium" to "360p",
        "tiny" to stringResource(R.string.settings_quality_saver)
    )
    val currentQualityLabel = qualityOptions.firstOrNull { it.first == defaultQuality }?.second
        ?: defaultQuality.uppercase()

    val audioLanguageOptions = listOf(
        "hi" to "Hindi",
        "en" to "English",
        "id" to "Bahasa Indonesia",
        "bn" to "Bengali",
        "ta" to "Tamil",
        "te" to "Telugu",
        "mr" to "Marathi",
        "pa" to "Punjabi",
        "gu" to "Gujarati",
        "kn" to "Kannada",
        "ml" to "Malayalam",
        "ur" to "Urdu",
        "es" to "Spanish",
        "pt" to "Portuguese",
        "ja" to "Japanese",
        "ko" to "Korean",
        "orig" to "Original"
    )
    val currentPreferredAudioLanguageLabel = audioLanguageOptions.firstOrNull { it.first == preferredAudioLanguage }?.second ?: preferredAudioLanguage
    val currentLanguageLabel = LocaleHelper.SUPPORTED_LANGUAGES
        .firstOrNull { it.code == appLanguage }?.displayName ?: "English"

    val currentRegionLabel = RegionHelper.SUPPORTED_REGIONS
        .firstOrNull { it.code == contentCountry }?.name ?: contentCountry

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YouTubeDark)
    ) {
        com.phantom.tube.ui.components.PhantomStatusBarStrip()

        SettingsSubScreenHeader(
            title = stringResource(R.string.settings_title),
            onBack = onBackClick
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = navBarPadding + 32.dp)
        ) {
            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_recommendations))
                SettingsGroupCard {
                    SettingsToggleRow(
                        icon = PhantomIcons.AutoAwesome,
                        title = stringResource(R.string.settings_reco_personalized),
                        subtitle = stringResource(R.string.settings_reco_personalized_desc),
                        checked = recoPersonalized,
                        onCheckedChange = { preferences.setRecoPersonalized(it) }
                    )
                    SettingsDivider()
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = PhantomIcons.Explore,
                                contentDescription = null,
                                tint = if (recoPersonalized) com.phantom.tube.core.theme.TextPrimary else com.phantom.tube.core.theme.TextMuted,
                                modifier = Modifier.padding(end = 14.dp).width(21.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_reco_diversity),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                                    color = com.phantom.tube.core.theme.TextPrimary
                                )
                                Text(
                                    text = when {
                                        recoDiversity < 0.34f -> stringResource(R.string.settings_reco_diversity_focused)
                                        recoDiversity > 0.66f -> stringResource(R.string.settings_reco_diversity_explorative)
                                        else -> stringResource(R.string.settings_reco_diversity_balanced)
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = com.phantom.tube.core.theme.TextSecondary
                                )
                            }
                        }
                        Slider(
                            value = recoDiversity,
                            onValueChange = { preferences.setRecoDiversity(it) },
                            enabled = recoPersonalized,
                            valueRange = 0f..1f,
                            steps = 3,
                            colors = SliderDefaults.colors(
                                thumbColor = com.phantom.tube.core.theme.TextPrimary,
                                activeTrackColor = com.phantom.tube.core.theme.YouTubeRed,
                                inactiveTrackColor = com.phantom.tube.core.theme.GlassSurface
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_reco_diversity_focused),
                                style = MaterialTheme.typography.labelSmall,
                                color = com.phantom.tube.core.theme.TextMuted
                            )
                            Text(
                                text = stringResource(R.string.settings_reco_diversity_explorative),
                                style = MaterialTheme.typography.labelSmall,
                                color = com.phantom.tube.core.theme.TextMuted
                            )
                        }
                    }
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.History,
                        title = stringResource(R.string.settings_reco_taste_memory),
                        valueText = stringResource(R.string.settings_reco_days, recoHalfLife),
                        onClick = { showTasteMemoryDialog = true }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.Bedtime,
                        title = stringResource(R.string.settings_reco_context),
                        subtitle = stringResource(R.string.settings_reco_context_desc),
                        checked = recoContext,
                        enabled = recoPersonalized,
                        onCheckedChange = { preferences.setRecoContextAware(it) }
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_reco_section_learning))
                SettingsGroupCard {
                    SettingsToggleRow(
                        icon = PhantomIcons.History,
                        title = stringResource(R.string.settings_reco_learn_watch),
                        checked = recoLearnWatch,
                        enabled = recoPersonalized && !recoPaused,
                        onCheckedChange = { preferences.setRecoLearnWatch(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.SearchOff,
                        title = stringResource(R.string.settings_reco_learn_search),
                        checked = recoLearnSearch,
                        enabled = recoPersonalized && !recoPaused,
                        onCheckedChange = { preferences.setRecoLearnSearch(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.AutoAwesome,
                        title = stringResource(R.string.settings_reco_learn_likes),
                        checked = recoLearnLikes,
                        enabled = recoPersonalized && !recoPaused,
                        onCheckedChange = { preferences.setRecoLearnLikes(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.VisibilityOff,
                        title = stringResource(R.string.settings_reco_pause_learning),
                        subtitle = stringResource(R.string.settings_reco_pause_learning_desc),
                        checked = recoPaused,
                        enabled = recoPersonalized,
                        onCheckedChange = { preferences.setRecoPauseLearning(it) }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.Shield,
                        title = stringResource(R.string.settings_reco_blocked),
                        subtitle = stringResource(R.string.settings_reco_blocked_desc),
                        valueText = if (recoBlockedChannels.isEmpty() && recoBlockedTopics.isEmpty()) "" else "${recoBlockedChannels.size + recoBlockedTopics.size}",
                        onClick = { showBlockedDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.GraphicEq,
                        title = stringResource(R.string.settings_reco_your_taste),
                        subtitle = stringResource(R.string.settings_reco_your_taste_desc),
                        valueText = "",
                        onClick = { showTasteScreen = true }
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_shorts))
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = PhantomIcons.Speed,
                        title = stringResource(R.string.settings_shorts_speed),
                        valueText = if (shortsPlaybackSpeed == 1.0f) {
                            stringResource(R.string.settings_speed_normal)
                        } else {
                            "${shortsPlaybackSpeed}x"
                        },
                        onClick = { showShortsSpeedDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.Hd,
                        title = stringResource(R.string.settings_shorts_quality),
                        valueText = qualityOptions.firstOrNull { it.first == shortsQuality }?.second
                            ?: shortsQuality.uppercase(),
                        onClick = { showShortsQualityDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.AutoAwesome,
                        title = stringResource(R.string.settings_shorts_preload),
                        subtitle = stringResource(R.string.settings_shorts_preload_desc),
                        valueText = stringResource(R.string.settings_shorts_preload_count, shortsPreloadCount),
                        onClick = { showShortsPreloadDialog = true }
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_playback))
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = PhantomIcons.Hd,
                        title = stringResource(R.string.settings_default_quality),
                        valueText = currentQualityLabel,
                        onClick = { showQualityDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.VolumeUp,
                        title = stringResource(R.string.settings_preferred_audio_language),
                        subtitle = stringResource(R.string.settings_preferred_audio_language_desc),
                        valueText = currentPreferredAudioLanguageLabel,
                        onClick = { showPreferredAudioLanguageDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.Speed,
                        title = stringResource(R.string.settings_default_speed),
                        valueText = if (defaultSpeed == 1.0f) {
                            stringResource(R.string.settings_speed_normal)
                        } else {
                            "${defaultSpeed}x"
                        },
                        onClick = { showSpeedDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.FastForward,
                        title = stringResource(R.string.settings_double_tap_seek),
                        valueText = stringResource(R.string.settings_seek_seconds, doubleTapSeekSeconds.toString()),
                        onClick = { showSeekDialog = true }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.Headphones,
                        title = stringResource(R.string.settings_bg_playback),
                        subtitle = stringResource(R.string.settings_bg_playback_desc),
                        checked = bgPlayback,
                        onCheckedChange = { preferences.setBackgroundPlaybackEnabled(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.PictureInPictureAlt,
                        title = stringResource(R.string.settings_auto_pip),
                        subtitle = stringResource(R.string.settings_auto_pip_desc),
                        checked = autoPip,
                        onCheckedChange = { preferences.setAutoPipEnabled(it) }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.PictureInPicture,
                        title = stringResource(R.string.settings_miniplayer_style),
                        valueText = if (miniPlayerStyle == com.phantom.tube.data.settings.PhantomPreferences.MINIPLAYER_STYLE_FLOATING) {
                            stringResource(R.string.settings_miniplayer_floating)
                        } else {
                            stringResource(R.string.settings_miniplayer_bar)
                        },
                        onClick = { showMiniPlayerStyleDialog = true }
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_sponsorblock))
                SettingsGroupCard {
                    SettingsToggleRow(
                        icon = PhantomIcons.Shield,
                        title = stringResource(R.string.settings_sponsorblock_enable),
                        subtitle = stringResource(R.string.settings_sponsorblock_desc),
                        checked = sbEnabled,
                        onCheckedChange = { preferences.setSponsorBlockEnabled(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.AutoAwesome,
                        title = stringResource(R.string.settings_sponsorblock_auto_skip),
                        subtitle = if (sbAutoSkip) {
                            stringResource(R.string.settings_sponsorblock_auto_skip_desc)
                        } else {
                            stringResource(R.string.settings_sponsorblock_manual_skip_desc)
                        },
                        checked = sbAutoSkip,
                        enabled = sbEnabled,
                        onCheckedChange = { preferences.setSponsorBlockAutoSkip(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.Shield,
                        title = stringResource(R.string.settings_skip_sponsor),
                        checked = skipSponsor,
                        enabled = sbEnabled,
                        onCheckedChange = { preferences.setSkipSponsor(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.Shield,
                        title = stringResource(R.string.settings_skip_selfpromo),
                        checked = skipSelfPromo,
                        enabled = sbEnabled,
                        onCheckedChange = { preferences.setSkipSelfPromo(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.Shield,
                        title = stringResource(R.string.settings_skip_interaction),
                        checked = skipInteraction,
                        enabled = sbEnabled,
                        onCheckedChange = { preferences.setSkipInteraction(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.Shield,
                        title = stringResource(R.string.settings_skip_intro),
                        checked = skipIntro,
                        enabled = sbEnabled,
                        onCheckedChange = { preferences.setSkipIntro(it) }
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = PhantomIcons.Shield,
                        title = stringResource(R.string.settings_skip_outro),
                        checked = skipOutro,
                        enabled = sbEnabled,
                        onCheckedChange = { preferences.setSkipOutro(it) }
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_privacy))
                SettingsGroupCard {
                    SettingsToggleRow(
                        icon = PhantomIcons.VisibilityOff,
                        title = stringResource(R.string.settings_pause_history),
                        subtitle = stringResource(R.string.settings_pause_history_desc),
                        checked = pauseWatchHistory,
                        onCheckedChange = { preferences.setPauseWatchHistory(it) }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.DeleteSweep,
                        title = stringResource(R.string.settings_clear_watch_history),
                        valueText = "",
                        onClick = { showClearWatchHistoryConfirm = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.History,
                        title = stringResource(R.string.settings_clear_search_history),
                        valueText = "",
                        onClick = { showClearSearchHistoryConfirm = true }
                    )
                    SettingsDivider()
                    val formattedCache = remember(cacheSizeBytes) {
                        val mb = cacheSizeBytes.toDouble() / (1024.0 * 1024.0)
                        String.format(Locale.getDefault(), "%.1f MB", mb)
                    }
                    SettingsValueRow(
                        icon = PhantomIcons.CleaningServices,
                        title = stringResource(R.string.settings_clear_cache),
                        valueText = formattedCache,
                        onClick = { showClearCacheConfirm = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.Security,
                        title = stringResource(R.string.settings_privacy_policy_title),
                        valueText = "",
                        onClick = {
                            context.openExternalUrl("https://github.com/Fiki-io/PhantomTube/blob/main/PRIVACY_POLICY.md")
                        }
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_general))
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = PhantomIcons.Bedtime,
                        title = stringResource(R.string.settings_theme),
                        valueText = when (themeMode) {
                            com.phantom.tube.data.settings.PhantomPreferences.THEME_MODE_DARK ->
                                stringResource(R.string.settings_theme_dark)
                            com.phantom.tube.data.settings.PhantomPreferences.THEME_MODE_DAY ->
                                stringResource(R.string.settings_theme_day)
                            else -> stringResource(R.string.settings_theme_youtube)
                        },
                        onClick = { showThemeDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.Language,
                        title = stringResource(R.string.settings_app_language),
                        valueText = currentLanguageLabel,
                        onClick = { showLanguageDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.Public,
                        title = stringResource(R.string.settings_content_region),
                        valueText = currentRegionLabel,
                        onClick = { showRegionDialog = true }
                    )
                }
            }

            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_about))
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.settings_app_version),
                        valueText = "v${BuildConfig.VERSION_NAME}"
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.SystemUpdate,
                        title = stringResource(R.string.settings_check_update),
                        valueText = "",
                        onClick = onCheckUpdateClick
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.BugReport,
                        title = stringResource(R.string.settings_feedback),
                        valueText = "",
                        onClick = { showFeedbackDialog = true }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = PhantomIcons.Code,
                        title = stringResource(R.string.settings_github),
                        valueText = "GitHub",
                        onClick = {
                            context.openExternalUrl("https://github.com/Fiki-io/PhantomTube")
                        }
                    )
                }
            }

        }
    }

    if (showTasteScreen) {
        TasteScreen(
            repository = repository,
            preferences = preferences,
            onBack = { showTasteScreen = false }
        )
    }
    }

    if (showTasteMemoryDialog) {
        val options = com.phantom.tube.data.settings.PhantomPreferences.RECO_TASTE_OPTIONS.map { days ->
            days to stringResource(R.string.settings_reco_days, days)
        }
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_reco_taste_memory),
            options = options,
            selectedValue = recoHalfLife,
            onSelect = { days -> preferences.setRecoHalfLifeDays(days) },
            onDismiss = { showTasteMemoryDialog = false }
        )
    }

    if (showBlockedDialog) {
        BlockedListsDialog(
            channels = recoBlockedChannels,
            topics = recoBlockedTopics,
            onRemoveChannel = { preferences.removeRecoBlockedChannel(it) },
            onRemoveTopic = { preferences.removeRecoBlockedTopic(it) },
            onDismiss = { showBlockedDialog = false }
        )
    }

    if (showThemeDialog) {
        val themeOptions = listOf(
            com.phantom.tube.data.settings.PhantomPreferences.THEME_MODE_DARK to stringResource(R.string.settings_theme_dark),
            com.phantom.tube.data.settings.PhantomPreferences.THEME_MODE_DAY to stringResource(R.string.settings_theme_day),
            com.phantom.tube.data.settings.PhantomPreferences.THEME_MODE_YOUTUBE to stringResource(R.string.settings_theme_youtube)
        )
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = themeOptions,
            selectedValue = themeMode,
            onSelect = { mode ->
                preferences.setThemeMode(mode)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showLanguageDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_app_language),
            options = LocaleHelper.SUPPORTED_LANGUAGES.map { it.code to it.displayName },
            selectedValue = appLanguage,
            onSelect = { newLang ->
                if (newLang != appLanguage) {
                    preferences.setAppLanguage(newLang)
                }
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showRegionDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_content_region),
            options = RegionHelper.SUPPORTED_REGIONS.map { it.code to it.name },
            selectedValue = contentCountry,
            onSelect = { preferences.setContentCountry(it) },
            onDismiss = { showRegionDialog = false }
        )
    }

    if (showQualityDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_default_quality),
            options = qualityOptions,
            selectedValue = defaultQuality,
            onSelect = { preferences.setDefaultQuality(it) },
            onDismiss = { showQualityDialog = false }
        )
    }

    if (showPreferredAudioLanguageDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_preferred_audio_language),
            options = audioLanguageOptions,
            selectedValue = preferredAudioLanguage,
            onSelect = { preferences.setPreferredAudioLanguage(it) },
            onDismiss = { showPreferredAudioLanguageDialog = false }
        )
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_default_speed),
            options = speeds.map { speed ->
                speed to if (speed == 1.0f) {
                    context.getString(R.string.settings_speed_normal)
                } else {
                    "${speed}x"
                }
            },
            selectedValue = defaultSpeed,
            onSelect = { preferences.setDefaultSpeed(it) },
            onDismiss = { showSpeedDialog = false }
        )
    }

    if (showSeekDialog) {
        val seekOptions = listOf(5, 10, 15, 20, 30, 60)
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_double_tap_seek),
            options = seekOptions.map { sec ->
                sec to if (sec == 10) {
                    context.getString(R.string.settings_seek_seconds_default, sec.toString())
                } else {
                    context.getString(R.string.settings_seek_seconds, sec.toString())
                }
            },
            selectedValue = doubleTapSeekSeconds,
            onSelect = { preferences.setDoubleTapSeekSeconds(it) },
            onDismiss = { showSeekDialog = false }
        )
    }

    if (showMiniPlayerStyleDialog) {
        val styleOptions = listOf(
            com.phantom.tube.data.settings.PhantomPreferences.MINIPLAYER_STYLE_FLOATING to stringResource(R.string.settings_miniplayer_floating),
            com.phantom.tube.data.settings.PhantomPreferences.MINIPLAYER_STYLE_BAR to stringResource(R.string.settings_miniplayer_bar)
        )
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_miniplayer_style),
            options = styleOptions,
            selectedValue = miniPlayerStyle,
            onSelect = { preferences.setMiniPlayerStyle(it) },
            onDismiss = { showMiniPlayerStyleDialog = false }
        )
    }

    if (showShortsSpeedDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_shorts_speed),
            options = PhantomPreferences.SHORTS_SPEEDS.map { speed ->
                speed to if (speed == 1f) context.getString(R.string.settings_speed_normal) else "${speed}x"
            },
            selectedValue = shortsPlaybackSpeed,
            onSelect = { preferences.setShortsPlaybackSpeed(it) },
            onDismiss = { showShortsSpeedDialog = false }
        )
    }

    if (showShortsQualityDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_shorts_quality),
            options = qualityOptions,
            selectedValue = shortsQuality,
            onSelect = { preferences.setShortsQuality(it) },
            onDismiss = { showShortsQualityDialog = false }
        )
    }

    if (showShortsPreloadDialog) {
        SettingsSingleChoiceDialog(
            title = stringResource(R.string.settings_shorts_preload),
            options = PhantomPreferences.SHORTS_PRELOAD_OPTIONS.map { count ->
                count to context.getString(R.string.settings_shorts_preload_count, count)
            },
            selectedValue = shortsPreloadCount,
            onSelect = { preferences.setShortsPreloadCount(it) },
            onDismiss = { showShortsPreloadDialog = false }
        )
    }

    if (showClearWatchHistoryConfirm) {
        SettingsConfirmDialog(
            title = stringResource(R.string.settings_clear_watch_history),
            message = stringResource(R.string.dialog_confirm_clear_history),
            confirmLabel = stringResource(R.string.dialog_delete),
            isDestructive = true,
            onConfirm = {
                scope.launch {
                    repository.clearWatchHistory()
                    Toast.makeText(
                        context,
                        context.getString(R.string.toast_history_cleared),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { showClearWatchHistoryConfirm = false }
        )
    }

    if (showClearSearchHistoryConfirm) {
        SettingsConfirmDialog(
            title = stringResource(R.string.settings_clear_search_history),
            message = stringResource(R.string.dialog_confirm_clear_search),
            confirmLabel = stringResource(R.string.dialog_delete),
            isDestructive = true,
            onConfirm = {
                scope.launch {
                    repository.clearSearchHistory()
                    Toast.makeText(
                        context,
                        context.getString(R.string.toast_history_cleared),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { showClearSearchHistoryConfirm = false }
        )
    }

    if (showClearCacheConfirm) {
        SettingsConfirmDialog(
            title = stringResource(R.string.settings_clear_cache),
            message = stringResource(R.string.dialog_confirm_clear_cache),
            confirmLabel = stringResource(R.string.dialog_clean),
            isDestructive = false,
            onConfirm = {
                scope.launch {
                    val remainingBytes = withContext(Dispatchers.IO) {
                        preferences.clearAppCache(context)
                        preferences.getCacheSizeBytes(context)
                    }
                    cacheSizeBytes = remainingBytes
                    Toast.makeText(
                        context,
                        context.getString(R.string.toast_cache_cleared),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { showClearCacheConfirm = false }
        )
    }

    if (showFeedbackDialog) {
        SettingsFeedbackDialog(
            onSendFeedback = { typeIdx, message ->
                val subjectTag = when (typeIdx) {
                    0 -> context.getString(R.string.settings_feedback_subject_bug)
                    1 -> context.getString(R.string.settings_feedback_subject_feature)
                    else -> context.getString(R.string.settings_feedback_subject_general)
                }
                val subject = "[PhantomTube v${BuildConfig.VERSION_NAME}] $subjectTag"
                val body = buildString {
                    appendLine(message)
                    appendLine()
                    appendLine("--- Device Info ---")
                    appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                    appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                }
                context.sendFeedbackEmail(
                    recipient = context.getString(R.string.developer_email),
                    subject = subject,
                    body = body
                )
            },
            onDismiss = { showFeedbackDialog = false }
        )
    }
}

@Composable
private fun BlockedListsDialog(
    channels: Set<String>,
    topics: Set<String>,
    onRemoveChannel: (String) -> Unit,
    onRemoveTopic: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val emptyText = stringResource(R.string.settings_reco_blocked_none)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.phantom.tube.core.theme.GlassSheetBgTop,
        title = {
            Text(
                text = stringResource(R.string.settings_reco_blocked),
                color = com.phantom.tube.core.theme.TextPrimary
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (channels.isEmpty() && topics.isEmpty()) {
                    Text(text = emptyText, color = com.phantom.tube.core.theme.TextSecondary)
                }
                if (channels.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_reco_blocked_channels),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = com.phantom.tube.core.theme.TextSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    channels.forEach { entry ->
                        val parts = entry.split("|", limit = 2)
                        val label = parts.getOrNull(1)?.ifBlank { parts[0] } ?: parts[0]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRemoveChannel(entry) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = com.phantom.tube.core.theme.TextPrimary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_reco_remove),
                                color = com.phantom.tube.core.theme.YouTubeRed,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
                if (topics.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_reco_blocked_topics),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = com.phantom.tube.core.theme.TextSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    topics.forEach { topic ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRemoveTopic(topic) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Text(
                                text = topic.replaceFirstChar { it.uppercase() },
                                color = com.phantom.tube.core.theme.TextPrimary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_reco_remove),
                                color = com.phantom.tube.core.theme.YouTubeRed,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.reco_close),
                    color = com.phantom.tube.core.theme.TextPrimary
                )
            }
        }
    )
}
