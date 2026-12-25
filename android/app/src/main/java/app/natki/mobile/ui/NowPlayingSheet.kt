package app.natki.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.natki.mobile.core.LyricsData
import app.natki.mobile.core.Track
import app.natki.mobile.playback.PlaybackUiState
import app.natki.mobile.playback.RepeatUiMode
import app.natki.mobile.ui.theme.NatkiColors
import app.natki.mobile.ui.theme.formatDurationMs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    playback: PlaybackUiState,
    isLiked: Boolean,
    isLoadingLyrics: Boolean,
    lyrics: LyricsData?,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onLoadLyrics: (Track) -> Unit,
) {
    val track = playback.currentTrack ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showLyrics by remember { mutableStateOf(false) }

    LaunchedEffect(track.id, showLyrics) {
        if (showLyrics) onLoadLyrics(track)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NatkiColors.Canvas,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(NatkiColors.BorderStrong),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showLyrics) {
                LyricsPanel(
                    positionMs = playback.positionMs,
                    isLoading = isLoadingLyrics,
                    lyrics = lyrics,
                    onSeek = onSeek,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                )
            } else {
                Spacer(Modifier.height(12.dp))
                ArtworkBox(
                    url = track.thumbnail,
                    size = 292.dp,
                    cornerRadius = 18.dp,
                )
                Spacer(Modifier.height(24.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = track.title,
                        color = NatkiColors.Primary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist.ifBlank { "Unknown artist" },
                        color = NatkiColors.TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row {
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Icon(
                            imageVector = Icons.Outlined.Lyrics,
                            contentDescription = "Lyrics",
                            tint = if (showLyrics) NatkiColors.Primary else NatkiColors.TextSecondary,
                        )
                    }
                    IconButton(onClick = { onToggleLike(track) }) {
                        Icon(
                            imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) NatkiColors.Primary else NatkiColors.TextSecondary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            val duration = playback.durationMs.coerceAtLeast(1L)
            var scrubbingValue by remember(track.id) { mutableStateOf<Float?>(null) }
            val sliderValue = scrubbingValue ?: (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

            Slider(
                value = sliderValue,
                onValueChange = { scrubbingValue = it },
                onValueChangeFinished = {
                    scrubbingValue?.let { frac -> onSeek((frac * duration).toLong()) }
                    scrubbingValue = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = NatkiColors.Primary,
                    activeTrackColor = NatkiColors.Primary,
                    inactiveTrackColor = NatkiColors.BorderStrong,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDurationMs(((scrubbingValue ?: sliderValue) * duration).toLong()),
                    color = NatkiColors.TextSecondary,
                    fontSize = 11.sp,
                )
                if (playback.formatLabel.isNotBlank()) {
                    Text(
                        text = playback.formatLabel,
                        color = NatkiColors.TextMuted,
                        fontSize = 10.sp,
                    )
                }
                Text(
                    text = formatDurationMs(playback.durationMs),
                    color = NatkiColors.TextSecondary,
                    fontSize = 11.sp,
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (playback.repeatMode == RepeatUiMode.ONE) {
                            Icons.Outlined.RepeatOne
                        } else {
                            Icons.Outlined.Repeat
                        },
                        contentDescription = "Repeat",
                        tint = if (playback.repeatMode == RepeatUiMode.OFF) {
                            NatkiColors.TextSecondary
                        } else {
                            NatkiColors.Primary
                        },
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.SkipPrevious,
                        contentDescription = "Previous",
                        tint = NatkiColors.Primary,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(NatkiColors.Primary)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (playback.isResolving || playback.isBuffering) {
                        CircularProgressIndicator(
                            color = NatkiColors.OnPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                            tint = NatkiColors.OnPrimary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = "Next",
                        tint = NatkiColors.Primary,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.size(48.dp))
            }

            if (playback.error != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = playback.error,
                    color = NatkiColors.ErrorText,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun LyricsPanel(
    positionMs: Long,
    isLoading: Boolean,
    lyrics: LyricsData?,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (isLoading) {
            CircularProgressIndicator(color = NatkiColors.Primary, strokeWidth = 2.dp)
        } else if (lyrics == null || lyrics.lines.isEmpty()) {
            Text(
                text = "No lyrics available for this track.",
                color = NatkiColors.TextMuted,
                fontSize = 14.sp,
            )
        } else {
            val activeIndex = if (lyrics.isSynced) {
                lyrics.lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
            } else {
                -1
            }
            val listState = rememberLazyListState()
            LaunchedEffect(activeIndex) {
                if (activeIndex >= 0) {
                    listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(lyrics.lines) { index, line ->
                    val isActive = index == activeIndex
                    Text(
                        text = line.text.ifBlank { "♪" },
                        color = if (isActive) NatkiColors.Primary else NatkiColors.TextMuted,
                        fontSize = if (isActive) 20.sp else 16.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = lyrics.isSynced) { onSeek(line.timeMs) }
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}
