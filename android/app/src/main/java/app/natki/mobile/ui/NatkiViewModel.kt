package app.natki.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.natki.mobile.core.HomeSection
import app.natki.mobile.core.LyricsData
import app.natki.mobile.core.NatkiCoreClient
import app.natki.mobile.core.Track
import app.natki.mobile.core.UserPlaylist
import app.natki.mobile.update.AppUpdater
import app.natki.mobile.update.AvailableUpdate
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    HOME("Home"),
    SEARCH("Search"),
    LIBRARY("Library"),
    SETTINGS("Settings"),
}

data class UpdateUiState(
    val includeBeta: Boolean = true,
    val isChecking: Boolean = false,
    val availableUpdate: AvailableUpdate? = null,
    val dismissedTag: String? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedApk: File? = null,
    val statusText: String? = null,
    val error: String? = null,
)

data class NatkiUiState(
    val version: String = "beta-0.2",
    val selectedTab: AppTab = AppTab.HOME,
    val isLoadingHome: Boolean = false,
    val homeSections: List<HomeSection> = emptyList(),
    val homeError: String? = null,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<Track> = emptyList(),
    val searchError: String? = null,
    val likedSongs: List<Track> = emptyList(),
    val likedIds: Set<String> = emptySet(),
    val recentSongs: List<Track> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val lyricsTrackId: String? = null,
    val isLoadingLyrics: Boolean = false,
    val lyrics: LyricsData? = null,
    val highQualityAudio: Boolean = true,
    val update: UpdateUiState = UpdateUiState(),
    val statusMessage: String? = null,
)

class NatkiViewModel(
    private val core: NatkiCoreClient,
    private val updater: AppUpdater? = null,
    private val installedVersion: String = "beta-0.2",
) : ViewModel() {

    private val _state = MutableStateFlow(NatkiUiState(version = installedVersion))
    val state: StateFlow<NatkiUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var lyricsJob: Job? = null
    private var updateJob: Job? = null

    init {
        refreshAll()
        if (updater != null) {
            checkForUpdates(userInitiated = false)
        }
    }

    fun selectTab(tab: AppTab) {
        _state.update { it.copy(selectedTab = tab) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _state.update { it.copy(version = installedVersion) }
            refreshLibrary()
            loadHome()
        }
    }

    fun loadHome() {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingHome = true, homeError = null) }
            core.homeFeed()
                .onSuccess { sections ->
                    _state.update { it.copy(isLoadingHome = false, homeSections = sections) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isLoadingHome = false,
                            homeError = err.message ?: "Unable to load home feed.",
                        )
                    }
                }
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            val liked = core.likedSongs()
            val recent = core.recentSongs(30)
            val playlists = core.playlists()
            _state.update {
                it.copy(
                    likedSongs = liked,
                    likedIds = liked.map { s -> s.id }.toSet(),
                    recentSongs = recent,
                    playlists = playlists,
                )
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun submitSearch(explicitQuery: String? = null) {
        val query = (explicitQuery ?: _state.value.searchQuery).trim()
        _state.update { it.copy(searchQuery = query, searchError = null) }
        if (query.isEmpty()) {
            _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(isSearching = true, searchError = null) }
            core.searchSongs(query)
                .onSuccess { tracks ->
                    _state.update { it.copy(isSearching = false, searchResults = tracks) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isSearching = false,
                            searchError = err.message ?: "Search failed. Please try again.",
                        )
                    }
                }
        }
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            val likedNow = core.toggleLike(track)
            refreshLibrary()
            _state.update {
                it.copy(
                    statusMessage = if (likedNow) "Added to Liked songs" else "Removed from Liked songs",
                )
            }
        }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            core.createPlaylist(trimmed)
            refreshLibrary()
            _state.update { it.copy(statusMessage = "Created playlist \"$trimmed\"") }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            core.addSongToPlaylist(playlistId, track)
            refreshLibrary()
            _state.update { it.copy(statusMessage = "Added to playlist") }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            core.deletePlaylist(playlistId)
            refreshLibrary()
            _state.update { it.copy(statusMessage = "Playlist deleted") }
        }
    }

    fun loadLyricsFor(track: Track) {
        if (_state.value.lyricsTrackId == track.id && _state.value.lyrics != null) return
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    lyricsTrackId = track.id,
                    isLoadingLyrics = true,
                    lyrics = null,
                )
            }
            core.getLyrics(track)
                .onSuccess { data ->
                    _state.update {
                        it.copy(
                            isLoadingLyrics = false,
                            lyrics = data,
                        )
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(
                            isLoadingLyrics = false,
                            lyrics = null,
                        )
                    }
                }
        }
    }

    fun setHighQualityAudio(enabled: Boolean) {
        _state.update { it.copy(highQualityAudio = enabled) }
    }

    fun setIncludeBetaUpdates(enabled: Boolean) {
        _state.update {
            it.copy(
                update = it.update.copy(
                    includeBeta = enabled,
                    dismissedTag = null,
                    error = null,
                ),
            )
        }
        checkForUpdates(userInitiated = true)
    }

    fun checkForUpdates(userInitiated: Boolean) {
        val currentUpdater = updater ?: return
        if (_state.value.update.isChecking || _state.value.update.isDownloading) return
        val includeBeta = _state.value.update.includeBeta

        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    update = it.update.copy(
                        isChecking = true,
                        error = null,
                        statusText = if (userInitiated) "Checking GitHub Releases..." else it.update.statusText,
                    ),
                )
            }
            currentUpdater.checkForUpdate(installedVersion, includeBeta)
                .onSuccess { found ->
                    _state.update { prev ->
                        val nextStatus = when {
                            found != null -> "Update available: ${found.tagName}"
                            userInitiated -> "You're up to date ($installedVersion)."
                            else -> prev.update.statusText
                        }
                        prev.copy(
                            update = prev.update.copy(
                                isChecking = false,
                                availableUpdate = found,
                                dismissedTag = if (userInitiated) null else prev.update.dismissedTag,
                                downloadedApk = if (found?.tagName == prev.update.availableUpdate?.tagName) {
                                    prev.update.downloadedApk
                                } else {
                                    null
                                },
                                statusText = nextStatus,
                                error = null,
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    val message = err.message ?: "Could not check for updates."
                    _state.update {
                        it.copy(
                            update = it.update.copy(
                                isChecking = false,
                                statusText = if (userInitiated) null else it.update.statusText,
                                error = if (userInitiated) message else null,
                            ),
                        )
                    }
                }
        }
    }

    fun downloadUpdate() {
        val currentUpdater = updater ?: return
        val available = _state.value.update.availableUpdate ?: return
        if (_state.value.update.isDownloading) return

        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    update = it.update.copy(
                        isDownloading = true,
                        downloadProgress = 0f,
                        downloadedApk = null,
                        error = null,
                        statusText = "Downloading ${available.tagName}...",
                    ),
                )
            }
            currentUpdater.downloadAndVerify(available) { progress ->
                _state.update {
                    it.copy(update = it.update.copy(downloadProgress = progress))
                }
            }.onSuccess { apkFile ->
                _state.update {
                    it.copy(
                        update = it.update.copy(
                            isDownloading = false,
                            downloadProgress = 1f,
                            downloadedApk = apkFile,
                            statusText = "Ready to install ${available.tagName}",
                        ),
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        update = it.update.copy(
                            isDownloading = false,
                            downloadProgress = 0f,
                            error = err.message ?: "Update download failed.",
                        ),
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        val tag = _state.value.update.availableUpdate?.tagName ?: return
        _state.update { it.copy(update = it.update.copy(dismissedTag = tag)) }
    }

    fun reopenUpdateDialog() {
        _state.update { it.copy(update = it.update.copy(dismissedTag = null)) }
    }

    fun postStatusMessage(message: String) {
        _state.update { it.copy(statusMessage = message) }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    class Factory(
        private val core: NatkiCoreClient,
        private val updater: AppUpdater? = null,
        private val installedVersion: String = "beta-0.2",
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            NatkiViewModel(core, updater, installedVersion) as T
    }
}
