package app.natki.mobile.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import app.natki.mobile.core.NatkiCoreClient
import app.natki.mobile.core.Track
import app.natki.mobile.diag.LogCategory
import app.natki.mobile.diag.NatkiLog
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RepeatUiMode {
    OFF,
    ALL,
    ONE,
}

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolving: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatUiMode = RepeatUiMode.OFF,
    val formatLabel: String = "",
    val error: String? = null,
)

class PlaybackController(
    context: Context,
    private val core: NatkiCoreClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var resolveJob: Job? = null
    private var highQuality = true

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startProgressPolling() else stopProgressPolling()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val stateName = when (playbackState) {
                Player.STATE_IDLE -> "IDLE"
                Player.STATE_BUFFERING -> "BUFFERING"
                Player.STATE_READY -> "READY"
                Player.STATE_ENDED -> "ENDED"
                else -> "UNKNOWN($playbackState)"
            }
            val trackId = _state.value.currentTrack?.id ?: "-"
            NatkiLog.info(LogCategory.PLAYBACK, "Player state -> $stateName", "track=$trackId")

            val buffering = playbackState == Player.STATE_BUFFERING
            val controller = mediaController
            val duration = controller?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
            _state.update { it.copy(isBuffering = buffering, durationMs = duration) }

            if (playbackState == Player.STATE_ENDED) {
                handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val trackId = _state.value.currentTrack?.id ?: "-"
            NatkiLog.error(
                LogCategory.PLAYBACK,
                "Player error (${error.errorCodeName})",
                "track=$trackId",
                error,
            )
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    error = error.localizedMessage ?: "Playback failed. Check your network or try another track.",
                )
            }
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, NatkiPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync().also { future ->
            future.addListener(
                {
                    runCatching { future.get() }.onSuccess { controller ->
                        mediaController = controller
                        controller.addListener(playerListener)
                        syncFromPlayer()
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }
    }

    fun setHighQuality(enabled: Boolean) {
        highQuality = enabled
    }

    fun playFromQueue(queue: List<Track>, startIndex: Int) {
        if (queue.isEmpty()) return
        val index = startIndex.coerceIn(queue.indices)
        val track = queue[index]
        _state.update {
            it.copy(
                queue = queue,
                currentIndex = index,
                currentTrack = track,
                positionMs = 0L,
                durationMs = (track.durationSecs ?: 0L) * 1000L,
                error = null,
            )
        }
        resolveAndPlay(track)
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
        } else if (controller.mediaItemCount > 0) {
            controller.play()
        } else {
            _state.value.currentTrack?.let { resolveAndPlay(it) }
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val target = positionMs.coerceAtLeast(0L)
        controller.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun skipNext() {
        val snapshot = _state.value
        if (snapshot.queue.isEmpty()) return
        val nextIndex = if (snapshot.currentIndex + 1 < snapshot.queue.size) {
            snapshot.currentIndex + 1
        } else if (snapshot.repeatMode == RepeatUiMode.ALL) {
            0
        } else {
            return
        }
        playFromQueue(snapshot.queue, nextIndex)
    }

    fun skipPrevious() {
        val controller = mediaController
        if (controller != null && controller.currentPosition > 3_000L) {
            seekTo(0L)
            return
        }
        val snapshot = _state.value
        if (snapshot.queue.isEmpty()) return
        val prevIndex = if (snapshot.currentIndex - 1 >= 0) {
            snapshot.currentIndex - 1
        } else if (snapshot.repeatMode == RepeatUiMode.ALL) {
            snapshot.queue.lastIndex
        } else {
            0
        }
        playFromQueue(snapshot.queue, prevIndex)
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatUiMode.OFF -> RepeatUiMode.ALL
            RepeatUiMode.ALL -> RepeatUiMode.ONE
            RepeatUiMode.ONE -> RepeatUiMode.OFF
        }
        _state.update { it.copy(repeatMode = next) }
        mediaController?.repeatMode = if (next == RepeatUiMode.ONE) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun handleTrackEnded() {
        val snapshot = _state.value
        when (snapshot.repeatMode) {
            RepeatUiMode.ONE -> {
                seekTo(0L)
                mediaController?.play()
            }
            RepeatUiMode.ALL -> {
                if (snapshot.queue.isNotEmpty()) {
                    val next = (snapshot.currentIndex + 1) % snapshot.queue.size
                    playFromQueue(snapshot.queue, next)
                }
            }
            RepeatUiMode.OFF -> {
                if (snapshot.currentIndex + 1 < snapshot.queue.size) {
                    playFromQueue(snapshot.queue, snapshot.currentIndex + 1)
                } else {
                    _state.update { it.copy(isPlaying = false) }
                }
            }
        }
    }

    private fun resolveAndPlay(track: Track) {
        resolveJob?.cancel()
        resolveJob = scope.launch {
            NatkiLog.info(LogCategory.PLAYBACK, "Starting track ${track.id}", track.title)
            _state.update { it.copy(isResolving = true, isBuffering = true, error = null) }
            val result = core.resolveStream(track.id, highQuality)
            result.onSuccess { stream ->
                val controller = mediaController
                if (controller == null) {
                    _state.update {
                        it.copy(
                            isResolving = false,
                            isBuffering = false,
                            error = "Audio service is still starting. Tap play again.",
                        )
                    }
                    return@onSuccess
                }

                // Forward per-stream headers (User-Agent, etc.) to Media3's HTTP factory
                val headersBundle = Bundle().apply {
                    stream.headers.forEach { (k, v) -> putString(k, v) }
                }
                val args = Bundle().apply {
                    putBundle(NatkiPlaybackService.EXTRA_HEADERS, headersBundle)
                }
                controller.sendCustomCommand(
                    SessionCommand(NatkiPlaybackService.ACTION_SET_HEADERS, Bundle.EMPTY),
                    args,
                )

                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album.ifBlank { null })
                    .setArtworkUri(track.thumbnail.takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .build()

                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(stream.url)
                    .setMediaMetadata(metadata)
                    .apply {
                        if (stream.isHls) setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                    .build()

                controller.setMediaItem(mediaItem)
                controller.repeatMode = if (_state.value.repeatMode == RepeatUiMode.ONE) {
                    Player.REPEAT_MODE_ONE
                } else {
                    Player.REPEAT_MODE_OFF
                }
                controller.prepare()
                controller.play()

                _state.update {
                    it.copy(
                        isResolving = false,
                        formatLabel = stream.formatLabel,
                        durationMs = stream.approxDurationSecs?.let { secs -> (secs * 1000.0).toLong() }
                            ?: it.durationMs,
                    )
                }
                core.recordPlay(track)
            }.onFailure { err ->
                val raw = err.message ?: "Unable to stream this track right now."
                val display = raw
                    .removePrefix("detail=")
                    .replace("Message: detail=", "")
                    .trim()
                    .ifBlank { "Unable to stream this track right now." }
                _state.update {
                    it.copy(
                        isResolving = false,
                        isBuffering = false,
                        isPlaying = false,
                        error = display,
                    )
                }
            }
        }
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                syncFromPlayer()
                delay(250L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun syncFromPlayer() {
        val controller = mediaController ?: return
        _state.update {
            it.copy(
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeIf { d -> d > 0L } ?: it.durationMs,
            )
        }
    }

    fun release() {
        stopProgressPolling()
        resolveJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        scope.cancel()
    }
}
