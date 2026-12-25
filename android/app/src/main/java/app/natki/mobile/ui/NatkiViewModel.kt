package app.natki.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.natki.mobile.core.HomeSection
import app.natki.mobile.core.LyricsData
import app.natki.mobile.core.NatkiCoreClient
import app.natki.mobile.core.Track
import app.natki.mobile.core.UserPlaylist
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

data class NatkiUiState(
    val version: String = "beta-0.1",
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
    val statusMessage: String? = null,
)

class NatkiViewModel(
    private val core: NatkiCoreClient,
) : ViewModel() {

    private val _state = MutableStateFlow(NatkiUiState())
    val state: StateFlow<NatkiUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var lyricsJob: Job? = null

    init {
        refreshAll()
    }

    fun selectTab(tab: AppTab) {
        _state.update { it.copy(selectedTab = tab) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val version = core.appVersion()
            _state.update { it.copy(version = version) }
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

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    class Factory(private val core: NatkiCoreClient) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            NatkiViewModel(core) as T
    }
}
