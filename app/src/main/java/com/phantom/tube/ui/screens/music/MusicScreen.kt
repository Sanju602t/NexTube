package com.phantom.tube.ui.screens.music

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phantom.tube.R
import com.phantom.tube.core.image.PhantomAsyncImage
import com.phantom.tube.core.image.PhantomImageRequest
import com.phantom.tube.core.theme.ControlSurfaceMuted
import com.phantom.tube.core.theme.ObsidianDark
import com.phantom.tube.core.theme.TextPrimary
import com.phantom.tube.core.theme.TextSecondary
import com.phantom.tube.core.theme.YouTubeRed
import com.phantom.tube.data.model.VideoItem
import com.phantom.tube.data.repository.PhantomRepository
import com.phantom.tube.ui.components.PhantomChip
import com.phantom.tube.ui.components.PhantomEmptyStateView
import com.phantom.tube.ui.components.PhantomErrorStateView
import com.phantom.tube.ui.components.PhantomIcons
import com.phantom.tube.ui.components.PhantomStatusBarStrip
import com.phantom.tube.ui.components.iosBounceClick

private val MUSIC_GENRES = listOf(
    "Trending songs",
    "Bollywood songs",
    "Punjabi songs",
    "Lo-fi songs",
    "Romantic songs",
    "Party songs",
    "English songs",
    "Devotional songs"
)

/**
 * Music tab: a "For you" feed plus genre chips and a single-column song list.
 * Tapping a song opens the music-only player.
 */
@Composable
fun MusicScreen(
    repository: PhantomRepository,
    onSongClick: (songs: List<VideoItem>, index: Int) -> Unit,
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var songs by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedGenre, retryTick) {
        isLoading = true
        hasError = false
        val result = try {
            repository.getMusicFeed(query = selectedGenre)
        } catch (_: Exception) {
            emptyList()
        }
        songs = result
        hasError = songs.isEmpty()
        isLoading = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianDark)
    ) {
        PhantomStatusBarStrip()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = PhantomIcons.MusicNote,
                contentDescription = null,
                tint = YouTubeRed,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.music_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .testTag("music_search_button")
                    .iosBounceClick(scaleDown = 0.9f, onClick = onSearchClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.search_hint),
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "for_you") {
                PhantomChip(
                    text = stringResource(R.string.music_for_you),
                    isSelected = selectedGenre == null,
                    onClick = { selectedGenre = null }
                )
            }
            MUSIC_GENRES.forEach { genre ->
                item(key = genre) {
                    PhantomChip(
                        text = genre,
                        isSelected = genre == selectedGenre,
                        onClick = { selectedGenre = genre }
                    )
                }
            }
        }

        when {
            isLoading && songs.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = YouTubeRed)
                }
            }

            hasError -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PhantomErrorStateView(
                        title = stringResource(R.string.music_error),
                        retryLabel = stringResource(R.string.shorts_retry),
                        onRetry = { retryTick++ }
                    )
                }
            }

            songs.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PhantomEmptyStateView(
                        icon = PhantomIcons.MusicNote,
                        title = stringResource(R.string.music_empty)
                    )
                }
            }

            else -> {
                val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = bottomInset + 140.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(songs, key = { it.id }) { song ->
                        val index = songs.indexOf(song)
                        MusicSongRow(
                            video = song,
                            onClick = { onSongClick(songs, index) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicSongRow(
    video: VideoItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val coverRequest = remember(video.thumbnailUrl, context) {
        PhantomImageRequest.Builder(context)
            .data(video.thumbnailUrl)
            .size(240, 240)
            .allowRgb565(true)
            .build()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("music_track_${video.id}")
            .clip(RoundedCornerShape(12.dp))
            .iosBounceClick(scaleDown = 0.98f, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ControlSurfaceMuted)
        ) {
            PhantomAsyncImage(
                model = coverRequest,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp
                ),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = video.channelTitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Icon(
            imageVector = PhantomIcons.PlayCircle,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(26.dp)
        )
    }
}
