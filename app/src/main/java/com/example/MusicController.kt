package com.example

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.MusicTrack
import com.example.data.PlaybackSettingsBridge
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

data class PlaybackUiState(
    val currentTrack: MusicTrack? = null,
    val queue: List<MusicTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val isConnected: Boolean = false,
    val skipEventCount: Int = 0,
    val lastErrorMessage: String? = null
)

/**
 * Persistent Media3 MediaController facade decoupled from UI screens and Mini/Full Player gestures.
 * Includes rapid Previous/Next debouncing, safe bounds clamping, pending-command queueing during
 * initial service bind, and battery-aware progress polling.
 */
class MusicController(
    context: Context,
    private val onTrackStarted: (MusicTrack) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionPollingJob: Job? = null
    private var stressTestJob: Job? = null

    private var pendingAction: ((MediaController) -> Unit)? = null
    private var trackCatalogById: Map<String, MusicTrack> = emptyMap()
    private var activeQueue: List<MusicTrack> = emptyList()

    private var lastSkipElapsedMs: Long = 0L
    private var lastPreviousElapsedMs: Long = 0L
    private var lastReportedTrackId: String? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val player = mediaController
            if (player != null) {
                syncFromPlayer(player)
            } else {
                updatePositionPolling(isPlaying)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            mediaController?.let { syncFromPlayer(it) }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            mediaController?.let { syncFromPlayer(it) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = mediaController ?: return
            syncFromPlayer(player)
            notifyCurrentTrackPlayed()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(lastErrorMessage = "Playback error: ${error.errorCodeName}")
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(appContext, ComponentName(appContext, MusicPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    _state.update { it.copy(isConnected = true, lastErrorMessage = null) }
                    syncFromPlayer(controller)
                    updatePositionPolling(controller.isPlaying)
                    pendingAction?.let { action ->
                        pendingAction = null
                        action(controller)
                    }
                } catch (e: Exception) {
                    _state.update {
                        it.copy(
                            isConnected = false,
                            lastErrorMessage = "Service connect failed: ${e.localizedMessage ?: "Unknown"}"
                        )
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    fun updateTrackCatalog(tracks: List<MusicTrack>) {
        trackCatalogById = tracks.associateBy { it.contentUri.toString() }
        mediaController?.let { syncFromPlayer(it) }
    }

    /**
     * Immediately refreshes position, duration, and playback state from the live MediaController
     * and ensures progress polling is active (e.g., when expanding the Full Player).
     */
    fun refreshState() {
        val controller = mediaController
        if (controller != null) {
            syncFromPlayer(controller)
        } else {
            connect()
        }
    }

    fun playTracks(tracks: List<MusicTrack>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val noDuplicates = PlaybackSettingsBridge.settings.value.dontAllowDuplicateSongs
        val targetTrackUri = tracks.getOrNull(startIndex.coerceIn(0, tracks.lastIndex))?.contentUri?.toString()
        val effectiveTracks = if (noDuplicates) {
            tracks.distinctBy { it.contentUri.toString() }
        } else {
            tracks
        }
        val safeIndex = if (noDuplicates && targetTrackUri != null) {
            effectiveTracks.indexOfFirst { it.contentUri.toString() == targetTrackUri }.coerceAtLeast(0)
        } else {
            startIndex.coerceIn(0, effectiveTracks.lastIndex)
        }
        activeQueue = effectiveTracks
        withController { controller ->
            val mediaItems = effectiveTracks.map { it.toMediaItem() }
            controller.shuffleModeEnabled = shuffle
            controller.setMediaItems(mediaItems, safeIndex, 0L)
            val savedSpeed = PlaybackSettingsBridge.settings.value.playbackSpeed
            if (kotlin.math.abs(controller.playbackParameters.speed - savedSpeed) > 0.01f) {
                controller.setPlaybackSpeed(savedSpeed)
            }
            controller.prepare()
            controller.play()
            syncFromPlayer(controller)
            notifyCurrentTrackPlayed()
        }
    }

    fun togglePlayPause() {
        withController { controller ->
            if (controller.mediaItemCount == 0 && activeQueue.isNotEmpty()) {
                playTracks(activeQueue, 0)
                return@withController
            }
            if (controller.isPlaying) {
                controller.pause()
            } else {
                if (controller.playbackState == Player.STATE_ENDED) {
                    controller.seekTo(0L)
                }
                if (controller.playbackState == Player.STATE_IDLE) {
                    controller.prepare()
                }
                controller.play()
            }
            syncFromPlayer(controller)
        }
    }

    /**
     * Hardened Next action with rapid-press debounce guard & safe wrap-around.
     */
    fun skipNext() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSkipElapsedMs < SKIP_DEBOUNCE_MS) return
        lastSkipElapsedMs = now

        withController { controller ->
            val count = controller.mediaItemCount
            if (count == 0) return@withController
            val wasPlaying = controller.playWhenReady || controller.isPlaying
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
            } else {
                // Smoothly wrap to first track on manual Next press
                controller.seekTo(0, 0L)
            }
            if (controller.playbackState == Player.STATE_IDLE) {
                controller.prepare()
            }
            if (wasPlaying) {
                controller.play()
            }
            _state.update { it.copy(skipEventCount = it.skipEventCount + 1) }
            syncFromPlayer(controller)
            notifyCurrentTrackPlayed()
        }
    }

    /**
     * Hardened Previous action: restarts current track if > 3s played unless pressed twice quickly,
     * with debounce protection and wrap-around safety.
     */
    fun skipPrevious() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSkipElapsedMs < SKIP_DEBOUNCE_MS) return
        val isQuickDoubleTap = (now - lastPreviousElapsedMs) < DOUBLE_PREV_WINDOW_MS
        lastSkipElapsedMs = now
        lastPreviousElapsedMs = now

        withController { controller ->
            val count = controller.mediaItemCount
            if (count == 0) return@withController
            val wasPlaying = controller.playWhenReady || controller.isPlaying

            if (!isQuickDoubleTap && controller.currentPosition > RESTART_THRESHOLD_MS) {
                controller.seekTo(0L)
            } else if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
            } else {
                controller.seekTo((count - 1).coerceAtLeast(0), 0L)
            }
            if (controller.playbackState == Player.STATE_IDLE) {
                controller.prepare()
            }
            if (wasPlaying) {
                controller.play()
            }
            _state.update { it.copy(skipEventCount = it.skipEventCount + 1) }
            syncFromPlayer(controller)
            notifyCurrentTrackPlayed()
        }
    }

    fun seekTo(positionMs: Long) {
        withController { controller ->
            val maxDuration = controller.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val clamped = positionMs.coerceIn(0L, maxDuration)
            controller.seekTo(clamped)
            _state.update { it.copy(positionMs = clamped) }
        }
    }

    fun toggleShuffle() {
        withController { controller ->
            controller.shuffleModeEnabled = !controller.shuffleModeEnabled
            syncFromPlayer(controller)
        }
    }

    fun cycleRepeatMode() {
        withController { controller ->
            val nextMode = when (controller.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            controller.repeatMode = nextMode
            syncFromPlayer(controller)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        withController { controller ->
            controller.setPlaybackSpeed(clamped)
            syncFromPlayer(controller)
        }
    }

    fun pausePlayback() {
        withController { controller ->
            if (controller.isPlaying || controller.playWhenReady) {
                controller.pause()
                syncFromPlayer(controller)
            }
        }
    }

    fun addPlayNext(track: MusicTrack): Boolean {
        val noDuplicates = PlaybackSettingsBridge.settings.value.dontAllowDuplicateSongs
        var deduplicated = false
        withController { controller ->
            if (controller.mediaItemCount == 0) {
                playTracks(listOf(track), 0)
                return@withController
            }
            val trackKey = track.contentUri.toString()
            val insertIndex = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
            if (noDuplicates) {
                val existingIdx = (0 until controller.mediaItemCount).firstOrNull { idx ->
                    val item = controller.getMediaItemAt(idx)
                    val uriKey = item.mediaId.ifBlank { item.localConfiguration?.uri?.toString().orEmpty() }
                    uriKey == trackKey
                }
                if (existingIdx != null) {
                    deduplicated = true
                    if (existingIdx != controller.currentMediaItemIndex && existingIdx != insertIndex) {
                        val destIndex = if (existingIdx < insertIndex) {
                            (insertIndex - 1).coerceIn(0, controller.mediaItemCount - 1)
                        } else {
                            insertIndex.coerceIn(0, controller.mediaItemCount - 1)
                        }
                        controller.moveMediaItem(existingIdx, destIndex)
                    }
                    syncFromPlayer(controller)
                    return@withController
                }
            }
            controller.addMediaItem(insertIndex, track.toMediaItem())
            val updated = activeQueue.toMutableList()
            val safeListIdx = insertIndex.coerceIn(0, updated.size)
            updated.add(safeListIdx, track)
            activeQueue = updated
            syncFromPlayer(controller)
        }
        return !deduplicated
    }

    fun skipToQueueIndex(index: Int) {
        withController { controller ->
            if (index in 0 until controller.mediaItemCount) {
                controller.seekTo(index, 0L)
                if (controller.playbackState == Player.STATE_IDLE) {
                    controller.prepare()
                }
                controller.play()
                syncFromPlayer(controller)
                notifyCurrentTrackPlayed()
            }
        }
    }

    /**
     * Phase 1 QA utility: exercises rapid Next/Previous transitions safely to validate stability.
     */
    fun runRapidSkipStressTest(onComplete: (String) -> Unit) {
        stressTestJob?.cancel()
        val controller = mediaController
        if (controller == null || controller.mediaItemCount < 2) {
            onComplete("Load at least 2 tracks in the queue first to run the rapid-skip stress test.")
            return
        }
        stressTestJob = controllerScope.launch {
            val steps = listOf(true, true, false, true, true, false, true, false)
            var executed = 0
            for (goNext in steps) {
                if (!isActive) break
                if (goNext) skipNext() else skipPrevious()
                executed++
                delay(180L)
            }
            val currentTitle = _state.value.currentTrack?.title ?: "None"
            onComplete("Completed $executed rapid skips with zero crashes. Active track: $currentTitle")
        }
    }

    fun release() {
        stressTestJob?.cancel()
        positionPollingJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        controllerScope.cancel()
    }

    private fun withController(block: (MediaController) -> Unit) {
        val current = mediaController
        if (current != null) {
            block(current)
        } else {
            pendingAction = block
            connect()
        }
    }

    private fun syncFromPlayer(player: Player) {
        val count = player.mediaItemCount
        val resolvedQueue = buildList {
            for (i in 0 until count) {
                val item = player.getMediaItemAt(i)
                val uriKey = item.mediaId.ifBlank {
                    item.localConfiguration?.uri?.toString().orEmpty()
                }
                val catalogTrack = trackCatalogById[uriKey]
                if (catalogTrack != null) {
                    add(catalogTrack)
                } else if (i in activeQueue.indices && activeQueue[i].contentUri.toString() == uriKey) {
                    add(activeQueue[i])
                } else if (uriKey.isNotBlank()) {
                    val meta = item.mediaMetadata
                    add(
                        MusicTrack(
                            id = uriKey,
                            title = meta.title?.toString() ?: "Unknown Track",
                            artist = meta.artist?.toString() ?: "Unknown Artist",
                            album = meta.albumTitle?.toString() ?: "Single",
                            albumId = -1L,
                            genre = com.example.data.GenreNormalizer.UNKNOWN_GENRE,
                            folderName = "Music",
                            folderPath = "/Music",
                            durationMs = player.duration.takeIf { it > 0L && i == player.currentMediaItemIndex } ?: 0L,
                            dateAddedSec = 0L,
                            contentUri = android.net.Uri.parse(uriKey),
                            artworkUri = meta.artworkUri
                        )
                    )
                }
            }
        }
        if (resolvedQueue.isNotEmpty()) {
            activeQueue = resolvedQueue
        }

        val currentIdx = player.currentMediaItemIndex.takeIf { it in resolvedQueue.indices } ?: -1
        val currentTrack = if (currentIdx >= 0) resolvedQueue[currentIdx] else null
        val duration = player.duration.takeIf { it > 0L } ?: currentTrack?.durationMs?.takeIf { it > 0L } ?: 0L
        val rawPosition = player.currentPosition.coerceAtLeast(0L)
        val position = if (duration > 0L) rawPosition.coerceAtMost(duration) else rawPosition

        _state.update { prev ->
            prev.copy(
                currentTrack = currentTrack,
                queue = resolvedQueue,
                currentIndex = currentIdx,
                isPlaying = player.isPlaying,
                playbackState = player.playbackState,
                positionMs = position,
                durationMs = duration,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                playbackSpeed = player.playbackParameters.speed,
                isConnected = true
            )
        }
        updatePositionPolling(shouldPollPosition(player))
    }

    private fun shouldPollPosition(player: Player): Boolean {
        return player.isPlaying ||
            (player.playWhenReady &&
                player.playbackState != Player.STATE_ENDED &&
                player.playbackState != Player.STATE_IDLE)
    }

    private fun notifyCurrentTrackPlayed() {
        val track = _state.value.currentTrack ?: return
        if (track.id != lastReportedTrackId) {
            lastReportedTrackId = track.id
            onTrackStarted(track)
        }
    }

    private fun updatePositionPolling(shouldPoll: Boolean) {
        if (shouldPoll) {
            if (positionPollingJob?.isActive == true) return
            positionPollingJob = controllerScope.launch {
                while (isActive) {
                    val player = mediaController ?: break
                    if (!shouldPollPosition(player)) break
                    val trackFallbackDuration = _state.value.currentTrack?.durationMs?.takeIf { it > 0L } ?: 0L
                    val duration = player.duration.takeIf { it > 0L } ?: trackFallbackDuration
                    val rawPos = player.currentPosition.coerceAtLeast(0L)
                    val pos = if (duration > 0L) rawPos.coerceAtMost(duration) else rawPos
                    val playing = player.isPlaying
                    val pbState = player.playbackState
                    _state.update { prev ->
                        if (prev.positionMs == pos &&
                            prev.durationMs == duration &&
                            prev.isPlaying == playing &&
                            prev.playbackState == pbState
                        ) {
                            prev
                        } else {
                            prev.copy(
                                positionMs = pos,
                                durationMs = duration,
                                isPlaying = playing,
                                playbackState = pbState
                            )
                        }
                    }
                    delay(POSITION_POLL_INTERVAL_MS)
                }
            }
        } else {
            positionPollingJob?.cancel()
            positionPollingJob = null
        }
    }

    private fun MusicTrack.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .apply { artworkUri?.let { setArtworkUri(it) } }
            .build()

        return MediaItem.Builder()
            .setMediaId(contentUri.toString())
            .setUri(contentUri)
            .setMediaMetadata(metadata)
            .build()
    }

    companion object {
        private const val SKIP_DEBOUNCE_MS = 120L
        private const val DOUBLE_PREV_WINDOW_MS = 1500L
        private const val RESTART_THRESHOLD_MS = 3000L
        private const val POSITION_POLL_INTERVAL_MS = 250L
    }
}
