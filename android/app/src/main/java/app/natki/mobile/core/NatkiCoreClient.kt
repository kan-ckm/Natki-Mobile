package app.natki.mobile.core

import app.natki.mobile.diag.LogCategory
import app.natki.mobile.diag.NatkiLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.natki_ffi.MobileLyricLine
import uniffi.natki_ffi.MobileLyrics
import uniffi.natki_ffi.MobilePlaylist
import uniffi.natki_ffi.MobileSection
import uniffi.natki_ffi.MobileSong
import uniffi.natki_ffi.MobileStream
import uniffi.natki_ffi.NatkiMobileCore

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSecs: Long? = null,
    val thumbnail: String = "",
    val explicit: Boolean = false,
)

data class HomeSection(
    val id: String,
    val title: String,
    val songs: List<Track>,
)

data class ResolvedStream(
    val url: String,
    val codec: String,
    val formatLabel: String,
    val isHls: Boolean,
    val approxDurationSecs: Double?,
    val headers: Map<String, String>,
)

data class LyricLineUi(
    val timeMs: Long,
    val text: String,
)

data class LyricsData(
    val providerName: String,
    val isSynced: Boolean,
    val lines: List<LyricLineUi>,
)

data class UserPlaylist(
    val id: String,
    val name: String,
    val songCount: Int,
    val songs: List<Track>,
)

interface NatkiCoreClient {
    suspend fun appVersion(): String
    suspend fun homeFeed(): Result<List<HomeSection>>
    suspend fun searchSongs(query: String): Result<List<Track>>
    suspend fun resolveStream(videoId: String, highQuality: Boolean): Result<ResolvedStream>
    suspend fun getLyrics(track: Track): Result<LyricsData?>
    suspend fun toggleLike(track: Track): Boolean
    suspend fun isLiked(songId: String): Boolean
    suspend fun likedSongs(): List<Track>
    suspend fun recordPlay(track: Track)
    suspend fun recentSongs(limit: Int = 30): List<Track>
    suspend fun playlists(): List<UserPlaylist>
    suspend fun createPlaylist(name: String): UserPlaylist
    suspend fun addSongToPlaylist(playlistId: String, track: Track)
    suspend fun deletePlaylist(playlistId: String)
}

class FfiNatkiCoreClient(dataDir: String) : NatkiCoreClient {
    private val core = NatkiMobileCore(dataDir)

    override suspend fun appVersion(): String = withContext(Dispatchers.IO) {
        core.appVersion()
    }

    override suspend fun homeFeed(): Result<List<HomeSection>> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        runCatching { core.homeFeed().map { it.toDomain() } }
            .onSuccess { sections ->
                NatkiLog.info(
                    LogCategory.CORE,
                    "homeFeed loaded (${sections.size} sections)",
                    "${System.currentTimeMillis() - started}ms",
                )
            }
            .onFailure { err ->
                NatkiLog.error(LogCategory.CORE, "homeFeed failed", throwable = err)
            }
    }

    override suspend fun searchSongs(query: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        runCatching { core.searchSongs(query).map { it.toDomain() } }
            .onSuccess { tracks ->
                NatkiLog.info(
                    LogCategory.CORE,
                    "searchSongs \"$query\" -> ${tracks.size} items",
                    "${System.currentTimeMillis() - started}ms",
                )
            }
            .onFailure { err ->
                NatkiLog.error(LogCategory.CORE, "searchSongs \"$query\" failed", throwable = err)
            }
    }

    override suspend fun resolveStream(
        videoId: String,
        highQuality: Boolean,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        runCatching { core.resolveStream(videoId, highQuality).toDomain() }
            .onSuccess { stream ->
                NatkiLog.info(
                    LogCategory.CORE,
                    "resolveStream $videoId (${stream.formatLabel.ifBlank { stream.codec }})",
                    "hls=${stream.isHls}, hq=$highQuality, ${System.currentTimeMillis() - started}ms",
                )
            }
            .onFailure { err ->
                NatkiLog.error(
                    LogCategory.CORE,
                    "resolveStream $videoId failed",
                    "hq=$highQuality, ${System.currentTimeMillis() - started}ms",
                    err,
                )
            }
    }

    override suspend fun getLyrics(track: Track): Result<LyricsData?> = withContext(Dispatchers.IO) {
        runCatching { core.getLyrics(track.toFfi())?.toDomain() }
            .onFailure { err ->
                NatkiLog.warn(LogCategory.CORE, "getLyrics failed for ${track.id}", throwable = err)
            }
    }

    override suspend fun toggleLike(track: Track): Boolean = withContext(Dispatchers.IO) {
        core.toggleLike(track.toFfi())
    }

    override suspend fun isLiked(songId: String): Boolean = withContext(Dispatchers.IO) {
        core.isLiked(songId)
    }

    override suspend fun likedSongs(): List<Track> = withContext(Dispatchers.IO) {
        core.likedSongs().map { it.toDomain() }
    }

    override suspend fun recordPlay(track: Track) = withContext(Dispatchers.IO) {
        core.recordPlay(track.toFfi())
    }

    override suspend fun recentSongs(limit: Int): List<Track> = withContext(Dispatchers.IO) {
        core.recentSongs(limit.toUInt()).map { it.toDomain() }
    }

    override suspend fun playlists(): List<UserPlaylist> = withContext(Dispatchers.IO) {
        core.playlists().map { it.toDomain() }
    }

    override suspend fun createPlaylist(name: String): UserPlaylist = withContext(Dispatchers.IO) {
        core.createPlaylist(name).toDomain()
    }

    override suspend fun addSongToPlaylist(playlistId: String, track: Track) = withContext(Dispatchers.IO) {
        core.addSongToPlaylist(playlistId, track.toFfi())
    }

    override suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        core.deletePlaylist(playlistId)
    }
}

private fun MobileSong.toDomain() = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationSecs = durationSecs,
    thumbnail = thumbnail,
    explicit = explicit,
)

private fun Track.toFfi() = MobileSong(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationSecs = durationSecs,
    thumbnail = thumbnail,
    explicit = explicit,
)

private fun MobileSection.toDomain() = HomeSection(
    id = id,
    title = title,
    songs = songs.map { it.toDomain() },
)

private fun MobileStream.toDomain() = ResolvedStream(
    url = url,
    codec = codec,
    formatLabel = formatLabel,
    isHls = isHls,
    approxDurationSecs = approxDurationSecs,
    headers = headers.associate { it.name to it.value },
)

private fun MobileLyricLine.toDomain() = LyricLineUi(
    timeMs = timeMs,
    text = text,
)

private fun MobileLyrics.toDomain() = LyricsData(
    providerName = providerName,
    isSynced = isSynced,
    lines = lines.map { it.toDomain() },
)

private fun MobilePlaylist.toDomain() = UserPlaylist(
    id = id,
    name = name,
    songCount = songCount.toInt(),
    songs = songs.map { it.toDomain() },
)
