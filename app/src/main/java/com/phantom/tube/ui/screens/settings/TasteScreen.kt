package com.phantom.tube.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phantom.tube.R
import com.phantom.tube.core.database.TopicWeight
import com.phantom.tube.core.theme.GlassSurface
import com.phantom.tube.core.theme.TextPrimary
import com.phantom.tube.core.theme.TextSecondary
import com.phantom.tube.core.theme.YouTubeDark
import com.phantom.tube.core.theme.YouTubeRed
import com.phantom.tube.data.reco.RecoEngine
import com.phantom.tube.data.reco.RecoSignal
import com.phantom.tube.data.repository.PhantomRepository
import com.phantom.tube.data.settings.PhantomPreferences
import com.phantom.tube.ui.screens.settings.components.SettingsConfirmDialog
import com.phantom.tube.ui.screens.settings.components.SettingsDivider
import com.phantom.tube.ui.screens.settings.components.SettingsGroupCard
import com.phantom.tube.ui.screens.settings.components.SettingsSubScreenHeader
import com.phantom.tube.ui.screens.settings.components.SettingsValueRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TasteScreen(
    repository: PhantomRepository,
    preferences: PhantomPreferences,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val taste by repository.recoTaste.collectAsState(initial = emptyList())
    var refreshTick by remember { mutableIntStateOf(0) }
    var showResetConfirm by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = repository.exportRecoProfile()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray())
                        }
                    }
                    Toast.makeText(context, context.getString(R.string.reco_taste_exported), Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(context, context.getString(R.string.reco_taste_export_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }
                    repository.importRecoProfile(json)
                    refreshTick++
                    Toast.makeText(context, context.getString(R.string.reco_taste_imported), Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(context, context.getString(R.string.reco_taste_import_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxScore = 20f
    // Re-read on refreshTick so export/import/reset updates are visible immediately.
    val rows = remember(taste, refreshTick) {
        taste.filter { !it.key.contains("@") }
            .sortedByDescending { it.score }
    }
    val hotspots = remember(rows) {
        rows.filter { it.key.startsWith("cat:") || it.key.startsWith("kw:") }.take(12)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(YouTubeDark)
    ) {
        com.phantom.tube.ui.components.PhantomStatusBarStrip()
        SettingsSubScreenHeader(
            title = stringResource(R.string.reco_taste_title),
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = navBarPadding + 32.dp)
        ) {
            item {
                SettingsGroupCard {
                    SettingsValueRow(
                        icon = com.phantom.tube.ui.components.PhantomIcons.ContentCopy,
                        title = stringResource(R.string.reco_taste_export),
                        valueText = "",
                        onClick = { exportLauncher.launch("nextube-taste.json") }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = com.phantom.tube.ui.components.PhantomIcons.FolderOpen,
                        title = stringResource(R.string.reco_taste_import),
                        valueText = "",
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        icon = com.phantom.tube.ui.components.PhantomIcons.DeleteSweep,
                        title = stringResource(R.string.reco_taste_reset),
                        valueText = "",
                        onClick = { showResetConfirm = true }
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.reco_taste_hint),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
                )
            }

            if (hotspots.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.reco_taste_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                    )
                }
            } else {
                items(hotspots, key = { it.key }) { weight ->
                    TasteTopicRow(
                        weight = weight,
                        maxScore = maxScore,
                        onBoost = {
                            scope.launch {
                                repository.adjustRecoTopic(weight.key, RecoSignal.BOOST_TOPIC.delta)
                                refreshTick++
                            }
                        },
                        onReduce = {
                            scope.launch {
                                repository.adjustRecoTopic(weight.key, -RecoSignal.SHOW_LESS.delta)
                                refreshTick++
                            }
                        },
                        onDelete = {
                            scope.launch {
                                repository.deleteRecoTopic(weight.key)
                                refreshTick++
                            }
                        }
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        SettingsConfirmDialog(
            title = stringResource(R.string.reco_taste_reset),
            message = stringResource(R.string.reco_taste_reset_confirm),
            confirmLabel = stringResource(R.string.dialog_delete),
            isDestructive = true,
            onConfirm = {
                scope.launch {
                    repository.resetRecoProfile()
                    refreshTick++
                    Toast.makeText(context, context.getString(R.string.reco_taste_reset_done), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showResetConfirm = false }
        )
    }
}

@Composable
private fun TasteTopicRow(
    weight: TopicWeight,
    maxScore: Float,
    onBoost: () -> Unit,
    onReduce: () -> Unit,
    onDelete: () -> Unit
) {
    val fraction = (weight.score.coerceAtLeast(0f) / maxScore).coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = prettyKey(weight.key),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = String.format(java.util.Locale.US, "%.1f", weight.score),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(GlassSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(YouTubeRed)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TasteActionChip(text = stringResource(R.string.reco_taste_boost), onClick = onBoost)
            TasteActionChip(text = stringResource(R.string.reco_taste_reduce), onClick = onReduce)
            TasteActionChip(text = stringResource(R.string.reco_taste_delete), onClick = onDelete)
        }
    }
}

@Composable
private fun TasteActionChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(GlassSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary
        )
    }
}

private fun prettyKey(key: String): String {
    val prefix = key.substringBefore(":")
    val rest = key.substringAfter(":", key)
    return when (prefix) {
        "cat" -> rest.replaceFirstChar { it.uppercase() }
        "kw" -> rest.replaceFirstChar { it.uppercase() }
        "ch" -> "Channel: $rest"
        else -> rest
    }
}
