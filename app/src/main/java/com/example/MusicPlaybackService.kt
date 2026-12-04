package com.example

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.annotation.ColorInt
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommands
import com.example.data.AppDatabase
import com.example.data.PlaybackResumptionEntity
import com.example.data.PlaybackSettingsBridge
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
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
import java.util.Arrays
import java.util.concurrent.Executors
import kotlin.math.abs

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
    private var artworkBitmapLoader: OfflineArtworkBitmapLoader? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var crossfadeMonitorJob: Job? = null
    private var fadeInJob: Job? = null
    private var screenStateReceiver: BroadcastReceiver? = null
    private var lastScreenOnLaunchElapsedMs: Long = 0L
    private var lastScreenOffLaunchElapsedMs: Long = 0L

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            persistCurrentStateSnapshot()
            triggerIncomingCrossfadeIfNeeded()
            prewarmCurrentLockScreenArtwork()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startOrStopCrossfadeMonitor()
                prewarmCurrentLockScreenArtwork()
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
                                val artUriStr = saved.currentArtworkUri ?: uriStr
                                metadataBuilder.setArtworkUri(Uri.parse(artUriStr))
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

        val bitmapLoader = OfflineArtworkBitmapLoader(applicationContext)
        artworkBitmapLoader = bitmapLoader
        setMediaNotificationProvider(ArtworkColoredMediaNotificationProvider(this, bitmapLoader))

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(callback)
            .setBitmapLoader(bitmapLoader)
            .build()

        observeOfflinePlaybackSettings()
        registerScreenStateReceiver()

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
        unregisterScreenStateReceiver()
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
        artworkBitmapLoader?.release()
        artworkBitmapLoader = null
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

    private fun prewarmCurrentLockScreenArtwork() {
        if (!PlaybackSettingsBridge.settings.value.ttPodLockScreenEnabled) return
        val item = exoPlayerInstance?.currentMediaItem ?: return
        val artworkUri = item.mediaMetadata.artworkUri
        val fallbackUri = item.localConfiguration?.uri
            ?: item.mediaId.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        serviceScope.launch {
            runCatching {
                LockScreenPlayerActivity.prewarmBlurredArtwork(
                    context = applicationContext,
                    artworkUri = artworkUri,
                    fallbackAudioUri = fallbackUri
                )
            }
        }
    }

    private fun launchLockScreenPlayerIfPlaying() {
        if (!PlaybackSettingsBridge.settings.value.ttPodLockScreenEnabled) return
        val player = exoPlayerInstance ?: return
        val isActivelyPlaying = player.isPlaying ||
            (player.playWhenReady &&
                player.playbackState != Player.STATE_ENDED &&
                player.playbackState != Player.STATE_IDLE)
        if (!isActivelyPlaying) return

        val item = player.currentMediaItem
        val meta = item?.mediaMetadata
        val fallbackUri = item?.localConfiguration?.uri
            ?: item?.mediaId?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }

        LockScreenPlayerActivity.launchOverLockScreen(
            context = this@MusicPlaybackService,
            title = meta?.title?.toString(),
            artist = meta?.artist?.toString(),
            artworkUri = meta?.artworkUri,
            fallbackAudioUri = fallbackUri,
            isPlaying = player.isPlaying || player.playWhenReady
        )
    }

    private fun registerScreenStateReceiver() {
        if (screenStateReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val now = SystemClock.elapsedRealtime()
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        // Reset screen-on debounce so the next wake is never skipped, and pre-launch
                        // LockScreenPlayerActivity immediately while the screen turns off so it is
                        // already drawn above Keyguard before the display wakes up.
                        lastScreenOnLaunchElapsedMs = 0L
                        if (now - lastScreenOffLaunchElapsedMs < SCREEN_LAUNCH_DEBOUNCE_MS) return
                        lastScreenOffLaunchElapsedMs = now
                        launchLockScreenPlayerIfPlaying()
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        lastScreenOffLaunchElapsedMs = 0L
                        if (now - lastScreenOnLaunchElapsedMs < SCREEN_LAUNCH_DEBOUNCE_MS) return
                        lastScreenOnLaunchElapsedMs = now
                        launchLockScreenPlayerIfPlaying()
                    }

                    Intent.ACTION_USER_PRESENT -> {
                        // Clear any lingering non-preview lock screen instance & reset debounces
                        // so subsequent locks always start fresh and never get stuck.
                        lastScreenOffLaunchElapsedMs = 0L
                        lastScreenOnLaunchElapsedMs = 0L
                        LockScreenPlayerActivity.dismissIfActiveOverLockScreen()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenStateReceiver = receiver
        }
    }

    private fun unregisterScreenStateReceiver() {
        val receiver = screenStateReceiver ?: return
        screenStateReceiver = null
        runCatching { unregisterReceiver(receiver) }
    }

    companion object {
        private const val SCREEN_LAUNCH_DEBOUNCE_MS = 250L
        private val _diagnostics = MutableStateFlow(ServiceDiagnostics())
        val diagnostics: StateFlow<ServiceDiagnostics> = _diagnostics.asStateFlow()
    }
}

/**
 * Strictly offline Media3 BitmapLoader that reliably resolves embedded audio artwork
 * (MediaStore audio URIs via loadThumbnail, MediaMetadataRetriever, or legacy albumart),
 * custom local cover files, demo drawables, and raw ID3 bytes.
 * Simultaneously extracts and caches a vibrant dominant color per track so the Android Media
 * Control Card and notification shade dynamically adapt to the playing song's cover art.
 */
@UnstableApi
private class OfflineArtworkBitmapLoader(context: Context) : BitmapLoader {

    private val appContext = context.applicationContext
    private val executor = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))

    private val bitmapCache = object : LruCache<String, Bitmap>(12) {}
    private val colorCache = LruCache<String, Int>(64)

    @Volatile
    private var lastExtractedColor: Int = DEFAULT_NOTIFICATION_ACCENT_COLOR

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/", ignoreCase = true)
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val key = "bytes:${data.size}:${Arrays.hashCode(data.copyOf(minOf(data.size, 256)))}"
        bitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { cached ->
            return com.google.common.util.concurrent.Futures.immediateFuture(cached)
        }
        return executor.submit<Bitmap> {
            val decoded = decodeByteArraySampled(data, TARGET_ARTWORK_PX)
                ?: decodeDefaultArtwork()
            cacheBitmapAndColor(key, decoded)
            decoded
        }
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val key = uri.toString()
        bitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { cached ->
            colorCache.get(key)?.let { lastExtractedColor = it }
            return com.google.common.util.concurrent.Futures.immediateFuture(cached)
        }
        return executor.submit<Bitmap> {
            val decoded = resolveLocalUriBitmap(uri) ?: decodeDefaultArtwork()
            cacheBitmapAndColor(key, decoded)
            decoded
        }
    }

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        val artworkUri = metadata.artworkUri
        // Custom user-picked cover files (file://) override embedded audio bytes.
        if (artworkUri != null && artworkUri.scheme == ContentResolver.SCHEME_FILE) {
            return loadBitmap(artworkUri)
        }
        val artworkData = metadata.artworkData
        if (artworkData != null && artworkData.isNotEmpty()) {
            return decodeBitmap(artworkData)
        }
        if (artworkUri != null) {
            return loadBitmap(artworkUri)
        }
        return null
    }

    @ColorInt
    fun resolveColorForMetadata(metadata: MediaMetadata, fallbackAudioUri: Uri?): Int {
        val artworkUri = metadata.artworkUri
        if (artworkUri != null) {
            colorCache.get(artworkUri.toString())?.let { return it }
        }
        val artworkData = metadata.artworkData
        if (artworkData != null && artworkData.isNotEmpty()) {
            val bytesKey = "bytes:${artworkData.size}:${Arrays.hashCode(artworkData.copyOf(minOf(artworkData.size, 256)))}"
            colorCache.get(bytesKey)?.let { return it }
        }
        if (fallbackAudioUri != null) {
            colorCache.get(fallbackAudioUri.toString())?.let { return it }
        }
        return lastExtractedColor
    }

    fun release() {
        executor.shutdown()
    }

    private fun cacheBitmapAndColor(key: String, bitmap: Bitmap) {
        bitmapCache.put(key, bitmap)
        val extracted = extractVibrantNotificationColor(bitmap)
        colorCache.put(key, extracted)
        lastExtractedColor = extracted
    }

    private fun resolveLocalUriBitmap(uri: Uri): Bitmap? {
        return runCatching {
            val uriStr = uri.toString()
            when {
                uri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE &&
                    uri.authority == appContext.packageName -> {
                    val resId = uri.lastPathSegment?.toIntOrNull() ?: return@runCatching null
                    decodeDrawableResource(resId)
                }

                uri.scheme == ContentResolver.SCHEME_FILE -> {
                    decodeFileSampled(uri.path)
                }

                uri.scheme == ContentResolver.SCHEME_CONTENT && uriStr.contains("/audio/media/") -> {
                    decodeEmbeddedAudioArt(uri)
                }

                uri.scheme == ContentResolver.SCHEME_CONTENT -> {
                    decodeContentStreamSampled(uri)
                }

                else -> null
            }
        }.getOrNull()
    }

    private fun decodeEmbeddedAudioArt(audioUri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumb = runCatching {
                appContext.contentResolver.loadThumbnail(
                    audioUri,
                    Size(TARGET_ARTWORK_PX, TARGET_ARTWORK_PX),
                    null
                )
            }.getOrNull()
            if (thumb != null) return normalizeBitmap(thumb)
        }

        val retriever = MediaMetadataRetriever()
        val embedded = try {
            retriever.setDataSource(appContext, audioUri)
            retriever.embeddedPicture?.let { decodeByteArraySampled(it, TARGET_ARTWORK_PX) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
        if (embedded != null) return embedded

        // Final fallback: MediaStore legacy albumart/<albumId>
        val albumId = runCatching {
            appContext.contentResolver.query(
                audioUri,
                arrayOf(MediaStore.Audio.Media.ALBUM_ID),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (albumId > 0L) {
            val legacyUri = ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId
            )
            return decodeContentStreamSampled(legacyUri)
        }
        return null
    }

    private fun decodeContentStreamSampled(uri: Uri): Bitmap? {
        val resolver = appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, TARGET_ARTWORK_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        return normalizeBitmap(decoded)
    }

    private fun decodeFileSampled(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, TARGET_ARTWORK_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, opts) ?: return null
        return normalizeBitmap(decoded)
    }

    private fun decodeByteArraySampled(data: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return null
        return normalizeBitmap(decoded)
    }

    private fun decodeDrawableResource(resId: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(appContext.resources, resId, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, TARGET_ARTWORK_PX)
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeResource(appContext.resources, resId, opts)
            if (decoded != null) return normalizeBitmap(decoded)
        }
        val drawable = ContextCompat.getDrawable(appContext, resId) ?: return null
        val bmp = Bitmap.createBitmap(TARGET_ARTWORK_PX, TARGET_ARTWORK_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, TARGET_ARTWORK_PX, TARGET_ARTWORK_PX)
        drawable.draw(canvas)
        return bmp
    }

    private fun decodeDefaultArtwork(): Bitmap {
        return decodeDrawableResource(R.drawable.img_default_artwork_1796244191836)
            ?: Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                eraseColor(DEFAULT_NOTIFICATION_ACCENT_COLOR)
            }
    }

    private fun computeSampleSize(rawW: Int, rawH: Int, targetPx: Int): Int {
        var sample = 1
        while ((rawW / (sample * 2)) >= targetPx && (rawH / (sample * 2)) >= targetPx) {
            sample *= 2
        }
        return sample
    }

    private fun normalizeBitmap(source: Bitmap): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        val scaled = if (maxSide > TARGET_ARTWORK_PX) {
            val factor = TARGET_ARTWORK_PX.toFloat() / maxSide.toFloat()
            val w = (source.width * factor).toInt().coerceAtLeast(1)
            val h = (source.height * factor).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, w, h, true).also {
                if (it !== source) source.recycle()
            }
        } else {
            source
        }
        return if (scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            val copy = scaled.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null && copy !== scaled) {
                scaled.recycle()
                copy
            } else {
                scaled
            }
        }
    }

    /**
     * Extracts a vibrant, hue-bucketed dominant color from the artwork bitmap so the media
     * notification card reflects the cover's signature palette without averaging opposing hues to gray.
     */
    @ColorInt
    private fun extractVibrantNotificationColor(bitmap: Bitmap): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return DEFAULT_NOTIFICATION_ACCENT_COLOR

        val stepX = (w / 16).coerceAtLeast(1)
        val stepY = (h / 16).coerceAtLeast(1)
        val bucketWeight = FloatArray(12)
        val bucketR = FloatArray(12)
        val bucketG = FloatArray(12)
        val bucketB = FloatArray(12)
        val hsv = FloatArray(3)

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val pixel = bitmap.getPixel(x, y)
                Color.colorToHSV(pixel, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]

                if (value in 0.14f..0.95f && sat >= 0.14f) {
                    val bucket = ((hue / 30f).toInt()).coerceIn(0, 11)
                    val vibrancyWeight = (0.25f + sat * sat * 3.8f) * (1.05f - abs(value - 0.56f))
                    bucketWeight[bucket] += vibrancyWeight
                    bucketR[bucket] += Color.red(pixel) * vibrancyWeight
                    bucketG[bucket] += Color.green(pixel) * vibrancyWeight
                    bucketB[bucket] += Color.blue(pixel) * vibrancyWeight
                }
                x += stepX
            }
            y += stepY
        }

        var bestBucket = -1
        var bestScore = 0f
        for (i in 0 until 12) {
            if (bucketWeight[i] > bestScore) {
                bestScore = bucketWeight[i]
                bestBucket = i
            }
        }

        if (bestBucket < 0 || bestScore <= 0.01f) {
            return DEFAULT_NOTIFICATION_ACCENT_COLOR
        }

        val r = (bucketR[bestBucket] / bestScore).toInt().coerceIn(0, 255)
        val g = (bucketG[bestBucket] / bestScore).toInt().coerceIn(0, 255)
        val b = (bucketB[bestBucket] / bestScore).toInt().coerceIn(0, 255)
        Color.RGBToHSV(r, g, b, hsv)
        // Keep saturation vivid and brightness comfortably readable behind white media notification text
        hsv[1] = hsv[1].coerceIn(0.36f, 0.86f)
        hsv[2] = hsv[2].coerceIn(0.30f, 0.62f)
        return Color.HSVToColor(hsv)
    }

    companion object {
        private const val TARGET_ARTWORK_PX = 512

        @ColorInt
        private const val DEFAULT_NOTIFICATION_ACCENT_COLOR = 0xFF8C5B12.toInt()
    }
}

/**
 * Custom Media3 MediaNotification.Provider wrapping DefaultMediaNotificationProvider so both the
 * initial notification and the async artwork-updated notification are colorized with the active
 * track's extracted vibrant artwork color.
 */
@UnstableApi
private class ArtworkColoredMediaNotificationProvider(
    context: Context,
    private val artworkLoader: OfflineArtworkBitmapLoader
) : MediaNotification.Provider {

    private val delegate = DefaultMediaNotificationProvider(context)

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback
    ): MediaNotification {
        val wrappedCallback = MediaNotification.Provider.Callback { updatedNotification ->
            applyVibrantColor(updatedNotification.notification, resolveSessionColor(mediaSession))
            onNotificationChangedCallback.onNotificationChanged(updatedNotification)
        }
        val initial = delegate.createNotification(
            mediaSession,
            customLayout,
            actionFactory,
            wrappedCallback
        )
        applyVibrantColor(initial.notification, resolveSessionColor(mediaSession))
        return initial
    }

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle
    ): Boolean {
        return delegate.handleCustomCommand(session, action, extras)
    }

    @ColorInt
    private fun resolveSessionColor(mediaSession: MediaSession): Int {
        val player = mediaSession.player
        val item = player.currentMediaItem
        val fallbackUri = item?.localConfiguration?.uri
            ?: item?.mediaId?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        return artworkLoader.resolveColorForMetadata(player.mediaMetadata, fallbackUri)
    }

    private fun applyVibrantColor(notification: Notification, @ColorInt color: Int) {
        notification.color = color
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.extras?.putBoolean(Notification.EXTRA_COLORIZED, true)
        }
    }
}
