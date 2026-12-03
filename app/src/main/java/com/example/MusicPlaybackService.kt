package com.example

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommands
import com.example.data.AppDatabase
import com.example.data.PlaybackResumptionEntity
import com.example.data.PlaybackSettingsBridge
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ServiceDiagnostics(
    val isServiceRunning: Boolean = false,
    val isSessionActive: Boolean = false,
    val wakeModeLocalEnabled: Boolean = true,
    val audioFocusManaged: Boolean = true,
    val handleAudioBecomingNoisy: Boolean = true,
    val lastPlaybackError: String? = null,
    val lastResumptionSavedAt: Long = 0L
)

/**
 * Hardened Media3 MediaSessionService for strictly offline background and lock-screen playback.
 * Configured for Android 12+ stability: audio focus, noisy headset auto-pause, CPU wake lock,
 * notification session activity, local Room playback resumption, and offline playback settings
 * (skip silence, crossfade transitions, playback speed, and lock-screen control gating).
 */
class MusicPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayerInstance: ExoPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var crossfadeMonitorJob: Job? = null
    private var fadeInJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            persistCurrentStateSnapshot()
            triggerIncomingCrossfadeIfNeeded()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startOrStopCrossfadeMonitor()
            } else {
                stopCrossfadeMonitor(resetVolume = true)
                persistCurrentStateSnapshot()
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            AudioEqualizerManager.attachToAudioSession(applicationContext, audioSessionId)
        }

        override fun onPlayerError(error: PlaybackException) {
            _diagnostics.value = _diagnostics.value.copy(
                lastPlaybackError = error.errorCodeName
            )
            // Safely recover by advancing if a single corrupted local file fails
            val player = mediaSession?.player ?: return
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        PlaybackSettingsBridge.initialize(applicationContext)
        val initialSettings = PlaybackSettingsBridge.settings.value

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exoPlayer.skipSilenceEnabled = initialSettings.skipSilenceEnabled
        exoPlayer.setPlaybackSpeed(initialSettings.playbackSpeed)
        exoPlayerInstance = exoPlayer

        AudioEqualizerManager.initialize(applicationContext)
        exoPlayer.addListener(playerListener)
        if (exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET && exoPlayer.audioSessionId > 0) {
            AudioEqualizerManager.attachToAudioSession(applicationContext, exoPlayer.audioSessionId)
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val isOwnApp = controller.packageName == packageName
                val allowLockScreen = PlaybackSettingsBridge.settings.value.lockScreenControlsEnabled
                return if (isOwnApp || allowLockScreen) {
                    super.onConnect(session, controller)
                } else {
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(SessionCommands.EMPTY)
                        .setAvailablePlayerCommands(Player.Commands.EMPTY)
                        .build()
                }
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                serviceScope.launch {
                    try {
                        val saved = AppDatabase.getInstance(applicationContext)
                            .musicDao()
                            .getPlaybackResumption()
                        if (saved == null || saved.currentTrackUri.isBlank()) {
                            future.setException(IllegalStateException("No local resumption state stored"))
                            return@launch
                        }
                        val uris = saved.queueUrisCsv
                            .split("\n")
                            .filter { it.isNotBlank() }
                            .ifEmpty { listOf(saved.currentTrackUri) }
                        val items = uris.mapIndexed { idx, uriStr ->
                            val metadataBuilder = MediaMetadata.Builder()
                            if (idx == saved.currentIndex || uriStr == saved.currentTrackUri) {
                                metadataBuilder
                                    .setTitle(saved.currentTrackTitle)
                                    .setArtist(saved.currentTrackArtist)
                                    .setAlbumTitle(saved.currentTrackAlbum)
                                saved.currentArtworkUri?.let { art ->
                                    metadataBuilder.setArtworkUri(Uri.parse(art))
                                }
                            }
                            MediaItem.Builder()
                                .setMediaId(uriStr)
                                .setUri(Uri.parse(uriStr))
                                .setMediaMetadata(metadataBuilder.build())
                                .build()
                        }
                        val safeIndex = saved.currentIndex.coerceIn(0, items.lastIndex)
                        future.set(
                            MediaSession.MediaItemsWithStartPosition(
                                items,
                                safeIndex,
                                saved.positionMs.coerceAtLeast(0L)
                            )
                        )
                    } catch (e: Exception) {
                        future.setException(e)
                    }
                }
                return future
            }
        }

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(callback)
            .build()

        observeOfflinePlaybackSettings()

        _diagnostics.value = ServiceDiagnostics(
            isServiceRunning = true,
            isSessionActive = true,
            wakeModeLocalEnabled = true,
            audioFocusManaged = true,
            handleAudioBecomingNoisy = true,
            lastPlaybackError = null,
            lastResumptionSavedAt = _diagnostics.value.lastResumptionSavedAt
        )
    }

    @OptIn(UnstableApi::class)
    private fun observeOfflinePlaybackSettings() {
        mainScope.launch {
            PlaybackSettingsBridge.settings.collect { settings ->
                val player = exoPlayerInstance ?: return@collect
                if (player.skipSilenceEnabled != settings.skipSilenceEnabled) {
                    player.skipSilenceEnabled = settings.skipSilenceEnabled
                }
                if (kotlin.math.abs(player.playbackParameters.speed - settings.playbackSpeed) > 0.01f) {
                    player.setPlaybackSpeed(settings.playbackSpeed)
                }
                updateExternalControllerCommands(settings.lockScreenControlsEnabled)
                startOrStopCrossfadeMonitor()
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun updateExternalControllerCommands(allowExternalControls: Boolean) {
        val session = mediaSession ?: return
        val fullSessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
        val fullPlayerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
        session.connectedControllers.forEach { controller ->
            if (controller.packageName != packageName) {
                runCatching {
                    if (allowExternalControls) {
                        session.setAvailableCommands(controller, fullSessionCommands, fullPlayerCommands)
                    } else {
                        session.setAvailableCommands(controller, SessionCommands.EMPTY, Player.Commands.EMPTY)
                    }
                }
            }
        }
    }

    private fun startOrStopCrossfadeMonitor() {
        val player = exoPlayerInstance ?: return
        val crossfadeSec = PlaybackSettingsBridge.settings.value.effectiveCrossfadeSec
        if (crossfadeSec <= 0 || !player.isPlaying) {
            stopCrossfadeMonitor(resetVolume = true)
            return
        }
        if (crossfadeMonitorJob?.isActive == true) return
        crossfadeMonitorJob = mainScope.launch {
            while (isActive) {
                val activePlayer = exoPlayerInstance ?: break
                val sec = PlaybackSettingsBridge.settings.value.effectiveCrossfadeSec
                if (sec <= 0 || !activePlayer.isPlaying) {
                    activePlayer.volume = 1f
                    break
                }
                val duration = activePlayer.duration
                val position = activePlayer.currentPosition
                if (duration > 3000L && activePlayer.hasNextMediaItem()) {
                    val windowMs = minOf(sec * 1000L, duration / 3L)
                    val remaining = duration - position
                    if (remaining in 1L..windowMs) {
                        val fraction = (remaining.toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
                        activePlayer.volume = (0.15f + 0.85f * fraction).coerceIn(0.15f, 1f)
                    } else if (fadeInJob?.isActive != true && activePlayer.volume < 0.99f) {
                        activePlayer.volume = 1f
                    }
                } else if (fadeInJob?.isActive != true && activePlayer.volume < 0.99f) {
                    activePlayer.volume = 1f
                }
                delay(100L)
            }
        }
    }

    private fun triggerIncomingCrossfadeIfNeeded() {
        val player = exoPlayerInstance ?: return
        val sec = PlaybackSettingsBridge.settings.value.effectiveCrossfadeSec
        fadeInJob?.cancel()
        if (sec <= 0 || !player.isPlaying) {
            player.volume = 1f
            return
        }
        val fadeInMs = minOf(sec * 500L, 2000L).coerceAtLeast(350L)
        fadeInJob = mainScope.launch {
            val steps = (fadeInMs / 50L).toInt().coerceAtLeast(4)
            for (step in 1..steps) {
                if (!isActive) break
                val fraction = step.toFloat() / steps.toFloat()
                exoPlayerInstance?.volume = (0.18f + 0.82f * fraction).coerceIn(0.18f, 1f)
                delay(50L)
            }
            exoPlayerInstance?.volume = 1f
        }
    }

    private fun stopCrossfadeMonitor(resetVolume: Boolean) {
        crossfadeMonitorJob?.cancel()
        crossfadeMonitorJob = null
        fadeInJob?.cancel()
        fadeInJob = null
        if (resetVolume) {
            exoPlayerInstance?.volume = 1f
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        // Preserve active background playback when user swipes app from recents while playing;
        // stop cleanly when paused or queue is empty to conserve battery.
        val isActivelyPlaying = player != null &&
            player.playWhenReady &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_ENDED
        if (!isActivelyPlaying) {
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        stopCrossfadeMonitor(resetVolume = true)
        persistCurrentStateSnapshot()
        AudioEqualizerManager.detach()
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
        }
        exoPlayerInstance = null
        mediaSession = null
        _diagnostics.value = _diagnostics.value.copy(
            isServiceRunning = false,
            isSessionActive = false
        )
        mainScope.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun persistCurrentStateSnapshot() {
        val player = mediaSession?.player ?: return
        val currentItem = player.currentMediaItem ?: return
        val mediaId = currentItem.mediaId.ifBlank {
            currentItem.localConfiguration?.uri?.toString().orEmpty()
        }
        if (mediaId.isBlank()) return

        val queueUris = buildList {
            for (i in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(i)
                val uriStr = item.mediaId.ifBlank {
                    item.localConfiguration?.uri?.toString().orEmpty()
                }
                if (uriStr.isNotBlank()) add(uriStr)
            }
        }
        val metadata = currentItem.mediaMetadata
        val snapshot = PlaybackResumptionEntity(
            currentTrackUri = mediaId,
            currentTrackTitle = metadata.title?.toString().orEmpty().ifBlank { "Unknown Track" },
            currentTrackArtist = metadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
            currentTrackAlbum = metadata.albumTitle?.toString().orEmpty().ifBlank { "Single" },
            currentArtworkUri = metadata.artworkUri?.toString(),
            positionMs = player.currentPosition.coerceAtLeast(0L),
            queueUrisCsv = queueUris.joinToString("\n"),
            currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            updatedAt = System.currentTimeMillis()
        )
        serviceScope.launch {
            runCatching {
                AppDatabase.getInstance(applicationContext)
                    .musicDao()
                    .savePlaybackResumption(snapshot)
                _diagnostics.value = _diagnostics.value.copy(
                    lastResumptionSavedAt = snapshot.updatedAt
                )
            }
        }
    }

    companion object {
        private val _diagnostics = MutableStateFlow(ServiceDiagnostics())
        val diagnostics: StateFlow<ServiceDiagnostics> = _diagnostics.asStateFlow()
    }
}
