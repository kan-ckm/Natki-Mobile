package app.natki.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.natki.mobile.core.Track
import app.natki.mobile.ui.theme.NatkiColors

private enum class LibraryFilter(val label: String) {
    LIKED("Liked songs"),
    PLAYLISTS("Playlists"),
    RECENT("History"),
}

@Composable
fun LibraryScreen(
    state: NatkiUiState,
    currentTrackId: String?,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
) {
    var filter by remember { mutableStateOf(LibraryFilter.LIKED) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Library",
                color = NatkiColors.Primary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            IconButton(onClick = { showCreateDialog = true }) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "New playlist",
                    tint = NatkiColors.Primary,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp),
        ) {
            LibraryFilter.entries.forEach { entry ->
                FilterChip(
                    selected = filter == entry,
                    onClick = { filter = entry },
                    label = { Text(entry.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NatkiColors.Primary,
                        selectedLabelColor = NatkiColors.OnPrimary,
                        containerColor = NatkiColors.Surface,
                        labelColor = NatkiColors.TextSecondary,
                    ),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (filter) {
                LibraryFilter.LIKED -> {
                    if (state.likedSongs.isEmpty()) {
                        item {
                            GlassCard {
                                Text(
                                    text = "Songs you like will appear here immediately.",
                                    color = NatkiColors.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(state.likedSongs, key = { _, t -> t.id }) { index, track ->
                            TrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                isLiked = true,
                                onPlay = { onPlayQueue(state.likedSongs, index) },
                                onToggleLike = { onToggleLike(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                            )
                        }
                    }
                }
                LibraryFilter.RECENT -> {
                    if (state.recentSongs.isEmpty()) {
                        item {
                            GlassCard {
                                Text(
                                    text = "Play any track to build your listening history.",
                                    color = NatkiColors.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(state.recentSongs, key = { idx, t -> "${t.id}-$idx" }) { index, track ->
                            TrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                isLiked = track.id in state.likedIds,
                                onPlay = { onPlayQueue(state.recentSongs, index) },
                                onToggleLike = { onToggleLike(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                            )
                        }
                    }
                }
                LibraryFilter.PLAYLISTS -> {
                    if (state.playlists.isEmpty()) {
                        item {
                            GlassCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "No playlists yet",
                                        color = NatkiColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Create a playlist to group tracks locally on this phone.",
                                        color = NatkiColors.TextSecondary,
                                        fontSize = 13.sp,
                                    )
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = NatkiColors.Primary,
                                            contentColor = NatkiColors.OnPrimary,
                                        ),
                                    ) {
                                        Text("Create playlist")
                                    }
                                }
                            }
                        }
                    } else {
                        items(state.playlists, key = { it.id }) { playlist ->
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playlist.name,
                                            color = NatkiColors.TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${playlist.songCount} songs",
                                            color = NatkiColors.TextSecondary,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            onClick = {
                                                if (playlist.songs.isNotEmpty()) {
                                                    onPlayQueue(playlist.songs, 0)
                                                }
                                            },
                                            enabled = playlist.songs.isNotEmpty(),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayArrow,
                                                contentDescription = "Play playlist",
                                                tint = if (playlist.songs.isNotEmpty()) NatkiColors.Primary else NatkiColors.TextMuted,
                                            )
                                        }
                                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete playlist",
                                                tint = NatkiColors.TextSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = NatkiColors.Surface,
            title = { Text("New playlist", color = NatkiColors.Primary) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreatePlaylist(newPlaylistName)
                        newPlaylistName = ""
                        showCreateDialog = false
                    },
                ) {
                    Text("Create", color = NatkiColors.Primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = NatkiColors.TextSecondary)
                }
            },
        )
    }
}
