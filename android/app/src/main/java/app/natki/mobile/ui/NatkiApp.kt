package app.natki.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.natki.mobile.core.Track
import app.natki.mobile.playback.PlaybackController
import app.natki.mobile.playback.PlaybackUiState
import app.natki.mobile.ui.theme.NatkiColors
import app.natki.mobile.update.ApkInstaller
import app.natki.mobile.update.InstallLaunchResult
import app.natki.mobile.update.formatBytesMb

@Composable
fun NatkiApp(
    viewModel: NatkiViewModel,
    playbackController: PlaybackController,
) {
    val ui by viewModel.state.collectAsState()
    val playback by playbackController.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showNowPlaying by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var playlistPickerTrack by remember { mutableStateOf<Track?>(null) }

    LaunchedEffect(ui.highQualityAudio) {
        playbackController.setHighQuality(ui.highQualityAudio)
    }

    LaunchedEffect(ui.statusMessage) {
        ui.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(playback.error) {
        playback.error?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            playbackController.clearError()
        }
    }

    LaunchedEffect(playback.currentTrack?.id) {
        if (playback.currentTrack != null) {
            viewModel.refreshLibrary()
        }
    }

    Scaffold(
        containerColor = NatkiColors.Canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NatkiColors.Canvas)
                    .navigationBarsPadding(),
            ) {
                playback.currentTrack?.let { current ->
                    MiniPlayer(
                        track = current,
                        playback = playback,
                        onOpen = { showNowPlaying = true },
                        onTogglePlayPause = playbackController::togglePlayPause,
                        onNext = playbackController::skipNext,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                NavigationBar(
                    containerColor = NatkiColors.Surface,
                    tonalElevation = 0.dp,
                ) {
                    AppTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            AppTab.HOME -> Icons.Outlined.Home
                            AppTab.SEARCH -> Icons.Outlined.Search
                            AppTab.LIBRARY -> Icons.Outlined.LibraryMusic
                            AppTab.SETTINGS -> Icons.Outlined.Settings
                        }
                        NavigationBarItem(
                            selected = ui.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = NatkiColors.Primary,
                                selectedTextColor = NatkiColors.Primary,
                                unselectedIconColor = NatkiColors.TextMuted,
                                unselectedTextColor = NatkiColors.TextMuted,
                                indicatorColor = NatkiColors.Glass,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = padding.calculateTopPadding()),
        ) {
            val currentTrackId = playback.currentTrack?.id
            when (ui.selectedTab) {
                AppTab.HOME -> HomeScreen(
                    state = ui,
                    currentTrackId = currentTrackId,
                    onPlayQueue = playbackController::playFromQueue,
                    onToggleLike = viewModel::toggleLike,
                    onAddToPlaylist = { playlistPickerTrack = it },
                    onRefresh = viewModel::refreshAll,
                )
                AppTab.SEARCH -> SearchScreen(
                    state = ui,
                    currentTrackId = currentTrackId,
                    onQueryChange = viewModel::onSearchQueryChange,
                    onSubmitSearch = { viewModel.submitSearch() },
                    onPlayQueue = playbackController::playFromQueue,
                    onToggleLike = viewModel::toggleLike,
                    onAddToPlaylist = { playlistPickerTrack = it },
                )
                AppTab.LIBRARY -> LibraryScreen(
                    state = ui,
                    currentTrackId = currentTrackId,
                    onPlayQueue = playbackController::playFromQueue,
                    onToggleLike = viewModel::toggleLike,
                    onAddToPlaylist = { playlistPickerTrack = it },
                    onCreatePlaylist = viewModel::createPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                )
                AppTab.SETTINGS -> SettingsScreen(
                    version = ui.version,
                    highQualityAudio = ui.highQualityAudio,
                    update = ui.update,
                    onHighQualityChange = viewModel::setHighQualityAudio,
                    onIncludeBetaChange = viewModel::setIncludeBetaUpdates,
                    onCheckForUpdates = { viewModel.checkForUpdates(userInitiated = true) },
                    onOpenUpdateDialog = viewModel::reopenUpdateDialog,
                    onOpenDiagnostics = { showDiagnostics = true },
                )
            }
        }
    }

    if (showDiagnostics) {
        DiagnosticsSheet(
            onDismiss = { showDiagnostics = false },
            onFeedback = viewModel::postStatusMessage,
        )
    }

    if (showNowPlaying && playback.currentTrack != null) {
        NowPlayingSheet(
            playback = playback,
            isLiked = playback.currentTrack?.id in ui.likedIds,
            isLoadingLyrics = ui.isLoadingLyrics,
            lyrics = if (ui.lyricsTrackId == playback.currentTrack?.id) ui.lyrics else null,
            onDismiss = { showNowPlaying = false },
            onTogglePlayPause = playbackController::togglePlayPause,
            onSeek = playbackController::seekTo,
            onPrevious = playbackController::skipPrevious,
            onNext = playbackController::skipNext,
            onCycleRepeat = playbackController::cycleRepeatMode,
            onToggleLike = viewModel::toggleLike,
            onLoadLyrics = viewModel::loadLyricsFor,
        )
    }

    playlistPickerTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { playlistPickerTrack = null },
            containerColor = NatkiColors.Surface,
            title = { Text("Add to playlist", color = NatkiColors.Primary) },
            text = {
                if (ui.playlists.isEmpty()) {
                    Text(
                        text = "No playlists yet. Create one in Library first.",
                        color = NatkiColors.TextSecondary,
                        fontSize = 13.sp,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ui.playlists.forEach { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NatkiColors.Glass)
                                    .clickable {
                                        viewModel.addTrackToPlaylist(playlist.id, track)
                                        playlistPickerTrack = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(playlist.name, color = NatkiColors.TextPrimary)
                                Text("${playlist.songCount}", color = NatkiColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { playlistPickerTrack = null }) {
                    Text("Close", color = NatkiColors.Primary)
                }
            },
        )
    }

    val availableUpdate = ui.update.availableUpdate
    if (availableUpdate != null && ui.update.dismissedTag != availableUpdate.tagName) {
        val readyApk = ui.update.downloadedApk
        AlertDialog(
            onDismissRequest = {
                if (!ui.update.isDownloading) viewModel.dismissUpdateDialog()
            },
            containerColor = NatkiColors.Surface,
            title = {
                Text(
                    text = "Update available: ${availableUpdate.tagName}",
                    color = NatkiColors.Primary,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val sizeLabel = formatBytesMb(availableUpdate.apkSizeBytes)
                    Text(
                        text = buildString {
                            append(availableUpdate.apkName)
                            if (sizeLabel.isNotBlank()) append(" · $sizeLabel")
                        },
                        color = NatkiColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                    if (availableUpdate.notes.isNotBlank()) {
                        Text(
                            text = availableUpdate.notes,
                            color = NatkiColors.TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    if (ui.update.isDownloading) {
                        LinearProgressIndicator(
                            progress = { ui.update.downloadProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = NatkiColors.Primary,
                            trackColor = NatkiColors.Border,
                        )
                        Text(
                            text = "Downloading ${(ui.update.downloadProgress * 100).toInt()}%...",
                            color = NatkiColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    ui.update.error?.let { err ->
                        Text(
                            text = err,
                            color = NatkiColors.ErrorText,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !ui.update.isDownloading,
                    onClick = {
                        if (readyApk != null) {
                            when (ApkInstaller.install(context, readyApk)) {
                                InstallLaunchResult.Launched -> Unit
                                InstallLaunchResult.NeedsUnknownSourcesPermission -> {
                                    viewModel.postStatusMessage(
                                        "Allow installing unknown apps for Natki, then tap Install again.",
                                    )
                                }
                            }
                        } else {
                            viewModel.downloadUpdate()
                        }
                    },
                ) {
                    Text(
                        text = when {
                            ui.update.isDownloading -> "Downloading..."
                            readyApk != null -> "Install"
                            else -> "Update now"
                        },
                        color = NatkiColors.Primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !ui.update.isDownloading,
                    onClick = viewModel::dismissUpdateDialog,
                ) {
                    Text("Later", color = NatkiColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun MiniPlayer(
    track: Track,
    playback: PlaybackUiState,
    onOpen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NatkiColors.GlassElevated)
            .border(1.dp, NatkiColors.BorderStrong, shape)
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkBox(url = track.thumbnail, size = 42.dp, cornerRadius = 8.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = NatkiColors.Primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist.ifBlank { "Unknown artist" },
                    color = NatkiColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onTogglePlayPause) {
                if (playback.isResolving || playback.isBuffering) {
                    CircularProgressIndicator(
                        color = NatkiColors.Primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        tint = NatkiColors.Primary,
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = "Next",
                    tint = NatkiColors.Primary,
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = NatkiColors.Primary,
            trackColor = NatkiColors.Border,
        )
    }
}
