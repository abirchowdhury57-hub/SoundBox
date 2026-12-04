package com.example

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat as AndroidDateFormat
import android.util.LruCache
import android.util.Size as AndroidSize
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.ui.theme.AcdcMusicTheme
import com.example.ui.theme.AppThemeMode
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

private val LockBgBlack = Color(0xFF000000)
private val LockRingGlassCenter = Color(0x1CFFFFFF)
private val LockRingGlassEdge = Color(0x0AFFFFFF)
private val LockGoldPrimary = Color(0xFFF5A623)
private val LockGoldBright = Color(0xFFFFB300)
private val LockTextPrimary = Color(0xFFF8F8FA)
private val LockTextSecondary = Color(0xFFD0D0D6)
private val LockCueInactive = Color(0xFFE6E6EC)

private const val HUB_AUTO_HIDE_DELAY_MS = 5000L

private val HubSnapSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = 560f
)

private enum class HubDirection {
    NONE, LEFT, RIGHT, UP, DOWN
}

@Immutable
private data class LockScreenUiState(
    val title: String = "Soundbox",
    val artist: String = "Offline Music",
    val artworkUri: Uri? = null,
    val fallbackAudioUri: Uri? = null,
    val isPlaying: Boolean = false,
    val timeText: String = "",
    val dateText: String = "",
    val wakeSequence: Int = 0
)

/**
 * Off-main-thread lightly blurred background artwork cache.
 * Computes a gentle 3-pass shadow-soft blur (~6-7dp equivalent) once per track at 960px on
 * Dispatchers.IO so artist faces and cover details stay softly recognizable at 60-120fps.
 */
private object BlurredLockArtworkCache {
    private const val SAMPLE_DIM_PX = 960
    private const val BLUR_RADIUS = 2
    private const val BLUR_PASSES = 3
    private const val DEFAULT_KEY = "__default_soundbox_artwork__"

    private val cache = LruCache<String, ImageBitmap>(3)

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun cacheKey(artworkUri: Uri?, fallbackAudioUri: Uri?): String {
        return artworkUri?.toString()
            ?: fallbackAudioUri?.toString()
            ?: DEFAULT_KEY
    }

    suspend fun loadBlurred(
        context: Context,
        artworkUri: Uri?,
        fallbackAudioUri: Uri?
    ): ImageBitmap? {
        val key = cacheKey(artworkUri, fallbackAudioUri)
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            cache.get(key)?.let { return@withContext it }
            val appCtx = context.applicationContext
            val rawBitmap = decodeDownsampled(appCtx, artworkUri)
                ?: if (fallbackAudioUri != null && fallbackAudioUri != artworkUri) {
                    decodeDownsampled(appCtx, fallbackAudioUri)
                } else {
                    null
                }
                ?: decodeDefaultDrawable(appCtx)
                ?: return@withContext null

            val blurred = runCatching { blurBitmap(rawBitmap, BLUR_RADIUS) }.getOrElse { rawBitmap }
            if (blurred !== rawBitmap && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
            val imageBitmap = blurred.asImageBitmap()
            cache.put(key, imageBitmap)
            imageBitmap
        }
    }

    private fun decodeDownsampled(context: Context, uri: Uri?): Bitmap? {
        if (uri == null) return null
        return runCatching {
            val uriStr = uri.toString()
            when {
                uri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE &&
                    uri.authority == context.packageName -> {
                    val resId = uri.lastPathSegment?.toIntOrNull() ?: return@runCatching null
                    decodeDrawableResource(context, resId)
                }

                uri.scheme == ContentResolver.SCHEME_FILE -> {
                    decodeFileSampled(uri.path)
                }

                uri.scheme == ContentResolver.SCHEME_CONTENT && uriStr.contains("/audio/media/") -> {
                    decodeEmbeddedAudioArt(context, uri)
                }

                uri.scheme == ContentResolver.SCHEME_CONTENT -> {
                    decodeContentStreamSampled(context, uri)
                }

                else -> null
            }
        }.getOrNull()
    }

    private fun decodeDefaultDrawable(context: Context): Bitmap? {
        return decodeDrawableResource(context, R.drawable.img_default_artwork_1796244191836)
    }

    private fun decodeDrawableResource(context: Context, resId: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, SAMPLE_DIM_PX)
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeResource(context.resources, resId, opts)
            if (decoded != null) return scaleToMaxDim(decoded, SAMPLE_DIM_PX)
        }
        val drawable = ContextCompat.getDrawable(context, resId) ?: return null
        val bmp = Bitmap.createBitmap(SAMPLE_DIM_PX, SAMPLE_DIM_PX, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        drawable.setBounds(0, 0, SAMPLE_DIM_PX, SAMPLE_DIM_PX)
        drawable.draw(canvas)
        return bmp
    }

    private fun decodeFileSampled(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, SAMPLE_DIM_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, opts) ?: return null
        return scaleToMaxDim(decoded, SAMPLE_DIM_PX)
    }

    private fun decodeContentStreamSampled(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, SAMPLE_DIM_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        return scaleToMaxDim(decoded, SAMPLE_DIM_PX)
    }

    private fun decodeEmbeddedAudioArt(context: Context, uri: Uri): Bitmap? {
        // Prefer full-resolution embedded ID3 artwork first so edge-to-edge background blur
        // never suffers from low-resolution MediaStore thumbnail pixelation.
        val retriever = MediaMetadataRetriever()
        val embedded = try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture
            if (bytes != null && bytes.isNotEmpty()) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, SAMPLE_DIM_PX)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        ?.let { scaleToMaxDim(it, SAMPLE_DIM_PX) }
                } else {
                    null
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
        if (embedded != null) return embedded

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumb = runCatching {
                context.contentResolver.loadThumbnail(
                    uri,
                    AndroidSize(SAMPLE_DIM_PX, SAMPLE_DIM_PX),
                    null
                )
            }.getOrNull()
            if (thumb != null) return scaleToMaxDim(thumb, SAMPLE_DIM_PX)
        }
        return null
    }

    private fun computeSampleSize(rawW: Int, rawH: Int, targetPx: Int): Int {
        var sample = 1
        while ((rawW / (sample * 2)) >= targetPx && (rawH / (sample * 2)) >= targetPx) {
            sample *= 2
        }
        return sample
    }

    private fun scaleToMaxDim(source: Bitmap, maxDimPx: Int): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        val scaled = if (maxSide > maxDimPx) {
            val factor = maxDimPx.toFloat() / maxSide.toFloat()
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
     * Fast 2-pass separable box blur for a subtle, recognizable background softening at 240px.
     */
    private fun blurBitmap(source: Bitmap, radius: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 2 || h <= 2 || radius <= 0) return source

        val src = IntArray(w * h)
        val tmp = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        val window = radius * 2 + 1
        repeat(BLUR_PASSES) {
            // Horizontal pass: src -> tmp
            for (y in 0 until h) {
                val row = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -radius..radius) {
                    val px = src[row + i.coerceIn(0, w - 1)]
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                }
                for (x in 0 until w) {
                    tmp[row + x] = (0xFF shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
                    val outPx = src[row + (x - radius).coerceIn(0, w - 1)]
                    val inPx = src[row + (x + radius + 1).coerceIn(0, w - 1)]
                    rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                    gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                    bSum += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
            // Vertical pass: tmp -> src
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -radius..radius) {
                    val px = tmp[i.coerceIn(0, h - 1) * w + x]
                    rSum += (px shr 16) and 0xFF
                    gSum += (px shr 8) and 0xFF
                    bSum += px and 0xFF
                }
                for (y in 0 until h) {
                    src[y * w + x] = (0xFF shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
                    val outPx = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                    val inPx = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                    gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                    bSum += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(src, 0, w, 0, 0, w, h)
        }
    }
}

/**
 * TTPod-inspired Lock Screen Player Activity with a full-screen cached blurred album art
 * background, warm gold-amber accents, and a clean 4-way circular drag/swipe control ring.
 */
class LockScreenPlayerActivity : ComponentActivity() {

    private val uiState = MutableStateFlow(LockScreenUiState())

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var isPreviewMode: Boolean = false
    private var lastSkipElapsedMs: Long = 0L
    private var lastPreviousElapsedMs: Long = 0L
    private var systemReceiver: BroadcastReceiver? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaController?.let { syncFromPlayer(it) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            mediaController?.let { syncFromPlayer(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeInstance = WeakReference(this)
        isPreviewMode = intent?.getBooleanExtra(EXTRA_PREVIEW_MODE, false) == true

        configureLockScreenWindow()
        disablePendingTransition(isOpen = true)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        applyIntentTrackExtras(intent)
        refreshClock()
        registerSystemReceiver()

        setContent {
            AcdcMusicTheme(themeMode = AppThemeMode.DARK) {
                val state by uiState.collectAsStateWithLifecycle()
                BackHandler { dismissAndUnlock() }
                TtPodLockScreenContent(
                    state = state,
                    onPrevious = ::skipPrevious,
                    onNext = ::skipNext,
                    onTogglePlayPause = ::togglePlayPause,
                    onUnlock = ::dismissAndUnlock
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isPreviewMode = intent.getBooleanExtra(EXTRA_PREVIEW_MODE, false)
        configureLockScreenWindow()
        disablePendingTransition(isOpen = true)
        applyIntentTrackExtras(intent)
        refreshClock()
        uiState.update { it.copy(wakeSequence = it.wakeSequence + 1) }
        val controller = mediaController
        if (controller != null) {
            syncFromPlayer(controller)
        } else {
            connectMediaController()
        }
    }

    override fun onStart() {
        super.onStart()
        connectMediaController()
    }

    override fun onResume() {
        super.onResume()
        refreshClock()
        uiState.update { it.copy(wakeSequence = it.wakeSequence + 1) }
        mediaController?.let { syncFromPlayer(it) }
    }

    override fun onStop() {
        releaseMediaController()
        super.onStop()
    }

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        unregisterSystemReceiver()
        releaseMediaController()
        super.onDestroy()
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        window.setWindowAnimations(0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
    }

    private fun disablePendingTransition(isOpen: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                if (isOpen) OVERRIDE_TRANSITION_OPEN else OVERRIDE_TRANSITION_CLOSE,
                0,
                0
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun applyIntentTrackExtras(intent: Intent?) {
        if (intent == null) return
        val extraTitle = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
        val extraArtist = intent.getStringExtra(EXTRA_ARTIST)?.takeIf { it.isNotBlank() }
        val extraArtworkUri = intent.getStringExtra(EXTRA_ARTWORK_URI)
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val extraFallbackUri = intent.getStringExtra(EXTRA_FALLBACK_AUDIO_URI)
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val hasPlayingExtra = intent.hasExtra(EXTRA_IS_PLAYING)
        val extraIsPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)

        if (extraTitle != null || extraArtist != null || extraArtworkUri != null ||
            extraFallbackUri != null || hasPlayingExtra
        ) {
            uiState.update { prev ->
                prev.copy(
                    title = extraTitle ?: prev.title,
                    artist = extraArtist ?: prev.artist,
                    artworkUri = extraArtworkUri ?: prev.artworkUri,
                    fallbackAudioUri = extraFallbackUri ?: prev.fallbackAudioUri,
                    isPlaying = if (hasPlayingExtra) extraIsPlaying else prev.isPlaying
                )
            }
        }
    }

    private fun registerSystemReceiver() {
        if (systemReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_TIME_TICK,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> refreshClock()

                    Intent.ACTION_USER_PRESENT -> {
                        if (!isPreviewMode && !isFinishing && !isDestroyed) {
                            finishCleanly()
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            systemReceiver = receiver
        }
    }

    private fun unregisterSystemReceiver() {
        val receiver = systemReceiver ?: return
        systemReceiver = null
        runCatching { unregisterReceiver(receiver) }
    }

    private fun connectMediaController() {
        if (controllerFuture != null) return
        val appCtx = applicationContext
        val token = SessionToken(appCtx, ComponentName(appCtx, MusicPlaybackService::class.java))
        val future = MediaController.Builder(appCtx, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (isFinishing || isDestroyed) {
                    MediaController.releaseFuture(future)
                    return@addListener
                }
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    syncFromPlayer(controller)
                }
            },
            ContextCompat.getMainExecutor(appCtx)
        )
    }

    private fun releaseMediaController() {
        mediaController?.removeListener(playerListener)
        mediaController = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    private fun syncFromPlayer(player: Player) {
        val item = player.currentMediaItem
        val meta = item?.mediaMetadata
        val title = meta?.title?.toString().orEmpty().ifBlank { "No track playing" }
        val artist = meta?.artist?.toString().orEmpty().ifBlank { "Soundbox Offline" }
        val fallbackUri = item?.localConfiguration?.uri
            ?: item?.mediaId?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        uiState.update { prev ->
            prev.copy(
                title = title,
                artist = artist,
                artworkUri = meta?.artworkUri,
                fallbackAudioUri = fallbackUri,
                isPlaying = player.isPlaying
            )
        }
    }

    private fun refreshClock() {
        val now = Date()
        val systemTimeText = AndroidDateFormat.getTimeFormat(this).format(now)
        val systemDateText = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(now)
        uiState.update {
            it.copy(
                timeText = systemTimeText,
                dateText = systemDateText
            )
        }
    }

    private fun togglePlayPause() {
        val player = mediaController ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }
        syncFromPlayer(player)
    }

    private fun skipNext() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSkipElapsedMs < 140L) return
        lastSkipElapsedMs = now

        val player = mediaController ?: return
        val count = player.mediaItemCount
        if (count == 0) return
        val wasPlaying = player.playWhenReady || player.isPlaying
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else {
            player.seekTo(0, 0L)
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (wasPlaying) player.play()
        syncFromPlayer(player)
    }

    private fun skipPrevious() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSkipElapsedMs < 140L) return
        val isQuickDouble = (now - lastPreviousElapsedMs) < 1500L
        lastSkipElapsedMs = now
        lastPreviousElapsedMs = now

        val player = mediaController ?: return
        val count = player.mediaItemCount
        if (count == 0) return
        val wasPlaying = player.playWhenReady || player.isPlaying
        if (!isQuickDouble && player.currentPosition > 3000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            player.seekTo((count - 1).coerceAtLeast(0), 0L)
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (wasPlaying) player.play()
        syncFromPlayer(player)
    }

    private fun dismissAndUnlock() {
        if (isFinishing || isDestroyed) return
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (!isPreviewMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && keyguardManager?.isKeyguardLocked == true) {
            keyguardManager.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        finishCleanly()
                    }

                    override fun onDismissCancelled() {
                        // Keep lock screen player open if the user cancels PIN/biometric prompt
                    }

                    override fun onDismissError() {
                        finishCleanly()
                    }
                }
            )
        } else {
            finishCleanly()
        }
    }

    private fun finishCleanly() {
        if (isFinishing || isDestroyed) return
        if (!isPreviewMode) {
            runCatching { finishAndRemoveTask() }.onFailure { finish() }
        } else {
            finish()
        }
        disablePendingTransition(isOpen = false)
    }

    companion object {
        private const val EXTRA_PREVIEW_MODE = "extra_preview_mode"
        private const val EXTRA_TITLE = "extra_track_title"
        private const val EXTRA_ARTIST = "extra_track_artist"
        private const val EXTRA_ARTWORK_URI = "extra_track_artwork_uri"
        private const val EXTRA_FALLBACK_AUDIO_URI = "extra_track_fallback_audio_uri"
        private const val EXTRA_IS_PLAYING = "extra_track_is_playing"

        @Volatile
        private var activeInstance: WeakReference<LockScreenPlayerActivity>? = null

        fun dismissIfActiveOverLockScreen() {
            val activity = activeInstance?.get() ?: return
            if (!activity.isPreviewMode && !activity.isFinishing && !activity.isDestroyed) {
                activity.runOnUiThread { activity.finishCleanly() }
            }
        }

        suspend fun prewarmBlurredArtwork(
            context: Context,
            artworkUri: Uri?,
            fallbackAudioUri: Uri?
        ) {
            BlurredLockArtworkCache.loadBlurred(
                context = context.applicationContext,
                artworkUri = artworkUri,
                fallbackAudioUri = fallbackAudioUri
            )
        }

        fun canLaunchOverLockScreenReliably(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context)
        }

        fun openOverlayPermissionSettings(context: Context) {
            val overlayIntent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching { context.startActivity(overlayIntent) }
            if (opened.isFailure) {
                openAppDetailsSettings(context)
            }
        }

        fun openLockScreenPermissionSettings(context: Context) {
            // Try OEM permission editor (Xiaomi MIUI/HyperOS "Show on lock screen" & background pop-ups) first
            val miuiIntent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                putExtra("extra_pkgname", context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openedOem = runCatching { context.startActivity(miuiIntent) }
            if (openedOem.isFailure) {
                openAppDetailsSettings(context)
            }
        }

        private fun openAppDetailsSettings(context: Context) {
            val detailsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(detailsIntent) }
        }

        fun launchOverLockScreen(
            context: Context,
            title: String? = null,
            artist: String? = null,
            artworkUri: Uri? = null,
            fallbackAudioUri: Uri? = null,
            isPlaying: Boolean? = null
        ) {
            val intent = Intent(context, LockScreenPlayerActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(EXTRA_PREVIEW_MODE, false)
                if (!title.isNullOrBlank()) putExtra(EXTRA_TITLE, title)
                if (!artist.isNullOrBlank()) putExtra(EXTRA_ARTIST, artist)
                artworkUri?.let { putExtra(EXTRA_ARTWORK_URI, it.toString()) }
                fallbackAudioUri?.let { putExtra(EXTRA_FALLBACK_AUDIO_URI, it.toString()) }
                if (isPlaying != null) putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            activeInstance?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }?.let { existing ->
                existing.runOnUiThread {
                    existing.applyIntentTrackExtras(intent)
                    existing.refreshClock()
                }
            }
            val noAnimOptions = runCatching {
                ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
            }.getOrNull()
            val started = runCatching {
                if (noAnimOptions != null) {
                    context.startActivity(intent, noAnimOptions)
                } else {
                    context.startActivity(intent)
                }
            }
            if (started.isFailure) {
                runCatching {
                    if (noAnimOptions != null) {
                        context.applicationContext.startActivity(intent, noAnimOptions)
                    } else {
                        context.applicationContext.startActivity(intent)
                    }
                }
            }
        }

        fun launchPreview(context: Context) {
            val intent = Intent(context, LockScreenPlayerActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_PREVIEW_MODE, true)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun rememberBlurredLockArtwork(
    artworkUri: Uri?,
    fallbackAudioUri: Uri?
): ImageBitmap? {
    val context = LocalContext.current
    val key = remember(artworkUri, fallbackAudioUri) {
        BlurredLockArtworkCache.cacheKey(artworkUri, fallbackAudioUri)
    }
    var blurredBitmap by remember { mutableStateOf(BlurredLockArtworkCache.get(key)) }

    LaunchedEffect(key) {
        val cached = BlurredLockArtworkCache.get(key)
        if (cached != null) {
            blurredBitmap = cached
        } else {
            val loaded = BlurredLockArtworkCache.loadBlurred(
                context = context,
                artworkUri = artworkUri,
                fallbackAudioUri = fallbackAudioUri
            )
            if (loaded != null) {
                blurredBitmap = loaded
            }
        }
    }
    return blurredBitmap
}

@Composable
private fun TtPodLockScreenContent(
    state: LockScreenUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onUnlock: () -> Unit
) {
    val blurredArtwork = rememberBlurredLockArtwork(
        artworkUri = state.artworkUri,
        fallbackAudioUri = state.fallbackAudioUri
    )

    // Hidden initially on screen-on; smoothly fades in on any touch and auto-hides after inactivity
    var isHubVisible by remember(state.wakeSequence) { mutableStateOf(false) }
    var isHubDragging by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val hubAlpha by animateFloatAsState(
        targetValue = if (isHubVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (isHubVisible) 240 else 360),
        label = "ttpod_hub_alpha"
    )

    LaunchedEffect(isHubVisible, interactionTick, isHubDragging) {
        if (isHubVisible && !isHubDragging) {
            delay(HUB_AUTO_HIDE_DELAY_MS)
            isHubVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LockBgBlack)
            .pointerInput(state.wakeSequence) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) {
                            isHubVisible = true
                            interactionTick++
                        }
                    }
                }
            }
            .testTag("ttpod_lockscreen_root")
    ) {
        // 1. Full-Screen Edge-to-Edge Softly Blurred Album Art Background (behind status & nav bars)
        if (blurredArtwork != null) {
            Image(
                bitmap = blurredArtwork,
                contentDescription = null,
                alignment = Alignment.Center,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ttpod_blurred_background")
            )
        }

        // 2. Mild Balanced Shadow Scrim (0.35-0.45 alpha) + Subtle Warm-Gold Hub Glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val darkScrim = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.40f),
                        0.38f to Color.Black.copy(alpha = 0.35f),
                        0.72f to Color.Black.copy(alpha = 0.40f),
                        1.0f to Color.Black.copy(alpha = 0.45f)
                    )
                    val goldHubGlow = Brush.radialGradient(
                        colors = listOf(LockGoldPrimary.copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.72f),
                        radius = size.minDimension * 0.56f
                    )
                    onDrawBehind {
                        drawRect(brush = darkScrim)
                        drawRect(brush = goldHubGlow)
                    }
                }
        )

        val lockTextShadow = remember {
            Shadow(
                color = Color(0xB8000000),
                offset = Offset(0f, 2f),
                blurRadius = 10f
            )
        }

        // 3. Foreground Lock Screen Content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Live Clock & Date Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 18.dp)
            ) {
                val formattedClock = state.timeText.ifEmpty { "--:--" }
                Text(
                    text = formattedClock,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        fontSize = if (formattedClock.length > 5) 50.sp else 56.sp,
                        fontWeight = FontWeight.Light,
                        color = LockTextPrimary,
                        letterSpacing = if (formattedClock.length > 5) 0.8.sp else 1.8.sp,
                        shadow = lockTextShadow
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(LockGoldPrimary)
                    )
                    Text(
                        text = state.dateText,
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = LockTextSecondary,
                            shadow = lockTextShadow
                        )
                    )
                }
            }

            // Track Title & Artist (no center cover card, no progress bar)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = state.title,
                    style = TextStyle(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = LockTextPrimary,
                        lineHeight = 30.sp,
                        shadow = lockTextShadow
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.artist,
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = LockTextSecondary,
                        shadow = lockTextShadow
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            // Elevated, Transparent Glass 4-Way Circular Control Hub (fades in on touch)
            TtPodFourWayHub(
                isPlaying = state.isPlaying,
                hubAlpha = hubAlpha,
                isInteractive = isHubVisible && hubAlpha > 0.40f,
                onDragActiveChange = { dragging ->
                    isHubDragging = dragging
                    interactionTick++
                },
                onUserInteraction = { interactionTick++ },
                onSwipeLeftPrevious = onPrevious,
                onSwipeRightNext = onNext,
                onSwipeUpUnlock = onUnlock,
                onSwipeDownPlayPause = onTogglePlayPause
            )
        }
    }
}

@Composable
private fun TtPodFourWayHub(
    isPlaying: Boolean,
    hubAlpha: Float,
    isInteractive: Boolean,
    onDragActiveChange: (Boolean) -> Unit,
    onUserInteraction: () -> Unit,
    onSwipeLeftPrevious: () -> Unit,
    onSwipeRightNext: () -> Unit,
    onSwipeUpUnlock: () -> Unit,
    onSwipeDownPlayPause: () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val maxDragRadiusPx = remember(density) { with(density) { 64.dp.toPx() } }
    val triggerThresholdPx = remember(density) { with(density) { 38.dp.toPx() } }

    val animX = remember { Animatable(0f) }
    val animY = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var armedDirection by remember { mutableStateOf(HubDirection.NONE) }

    fun currentOffsetX(): Float = if (isDragging) dragX else animX.value
    fun currentOffsetY(): Float = if (isDragging) dragY else animY.value

    val latestInteractive by rememberUpdatedState(isInteractive)
    val latestDragActive by rememberUpdatedState(onDragActiveChange)
    val latestInteraction by rememberUpdatedState(onUserInteraction)
    val latestPrev by rememberUpdatedState(onSwipeLeftPrevious)
    val latestNext by rememberUpdatedState(onSwipeRightNext)
    val latestUnlock by rememberUpdatedState(onSwipeUpUnlock)
    val latestPlayPause by rememberUpdatedState(onSwipeDownPlayPause)

    fun resolveDirection(x: Float, y: Float): HubDirection {
        val dist = hypot(x, y)
        if (dist < triggerThresholdPx) return HubDirection.NONE
        return if (abs(x) >= abs(y)) {
            if (x < 0f) HubDirection.LEFT else HubDirection.RIGHT
        } else {
            if (y < 0f) HubDirection.UP else HubDirection.DOWN
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(bottom = 52.dp)
            .graphicsLayer {
                alpha = hubAlpha
                val s = 0.93f + 0.07f * hubAlpha
                scaleX = s
                scaleY = s
            }
    ) {
        Box(
            modifier = Modifier
                .size(224.dp)
                .clip(CircleShape)
                .pointerInput(maxDragRadiusPx, triggerThresholdPx) {
                    detectDragGestures(
                        onDragStart = {
                            if (!latestInteractive) return@detectDragGestures
                            dragX = animX.value
                            dragY = animY.value
                            isDragging = true
                            latestDragActive(true)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                animX.stop()
                                animY.stop()
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (!isDragging) return@detectDragGestures
                            change.consume()
                            val nextX = dragX + dragAmount.x
                            val nextY = dragY + dragAmount.y
                            val dist = hypot(nextX, nextY)
                            if (dist > maxDragRadiusPx && dist > 0.001f) {
                                val scale = maxDragRadiusPx / dist
                                dragX = nextX * scale
                                dragY = nextY * scale
                            } else {
                                dragX = nextX
                                dragY = nextY
                            }
                            val newDir = resolveDirection(dragX, dragY)
                            if (newDir != armedDirection) {
                                armedDirection = newDir
                                if (newDir != HubDirection.NONE) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        onDragEnd = {
                            if (!isDragging) return@detectDragGestures
                            val triggered = resolveDirection(dragX, dragY)
                            val releaseX = dragX
                            val releaseY = dragY
                            armedDirection = HubDirection.NONE
                            latestDragActive(false)

                            when (triggered) {
                                HubDirection.LEFT -> latestPrev()
                                HubDirection.RIGHT -> latestNext()
                                HubDirection.UP -> latestUnlock()
                                HubDirection.DOWN -> latestPlayPause()
                                HubDirection.NONE -> Unit
                            }

                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                animX.snapTo(releaseX)
                                animY.snapTo(releaseY)
                                isDragging = false
                                launch { animX.animateTo(0f, HubSnapSpring) }
                                launch { animY.animateTo(0f, HubSnapSpring) }
                            }
                        },
                        onDragCancel = {
                            if (!isDragging) return@detectDragGestures
                            val releaseX = dragX
                            val releaseY = dragY
                            armedDirection = HubDirection.NONE
                            latestDragActive(false)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                animX.snapTo(releaseX)
                                animY.snapTo(releaseY)
                                isDragging = false
                                launch { animX.animateTo(0f, HubSnapSpring) }
                                launch { animY.animateTo(0f, HubSnapSpring) }
                            }
                        }
                    )
                }
                .testTag("ttpod_4way_hub"),
            contentAlignment = Alignment.Center
        ) {
            // Transparent glass-like ring with warm gold rim, clean empty center, and live directional arc
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 1.75.dp.toPx()
                val arcStrokePx = 3.5.dp.toPx()
                val radius = (size.minDimension / 2f) - strokePx
                val center = Offset(size.width / 2f, size.height / 2f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(LockRingGlassCenter, LockRingGlassEdge),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
                drawCircle(
                    color = LockGoldPrimary.copy(alpha = 0.65f),
                    radius = radius,
                    style = Stroke(width = strokePx)
                )
                drawCircle(
                    color = LockGoldPrimary.copy(alpha = 0.22f),
                    radius = radius * 0.46f,
                    style = Stroke(width = 1.dp.toPx())
                )

                val ox = currentOffsetX()
                val oy = currentOffsetY()
                val dragFraction = (hypot(ox, oy) / maxDragRadiusPx).coerceIn(0f, 1f)
                if (dragFraction > 0.10f) {
                    val startAngle = when {
                        abs(ox) >= abs(oy) && ox < 0f -> 145f // Left
                        abs(ox) >= abs(oy) && ox >= 0f -> -35f // Right
                        oy < 0f -> 235f // Up
                        else -> 55f // Down
                    }
                    val arcInset = arcStrokePx * 0.75f
                    drawArc(
                        color = LockGoldBright.copy(alpha = (0.35f + dragFraction * 0.65f).coerceIn(0f, 1f)),
                        startAngle = startAngle,
                        sweepAngle = 70f,
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = Size(size.width - arcInset * 2f, size.height - arcInset * 2f),
                        style = Stroke(width = arcStrokePx, cap = StrokeCap.Round)
                    )
                    // Subtle warm-gold radial indicator following drag vector inside the glass ring
                    val glowCenter = Offset(
                        x = (size.width / 2f) + ox * 0.65f,
                        y = (size.height / 2f) + oy * 0.65f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LockGoldBright.copy(alpha = 0.26f * dragFraction),
                                Color.Transparent
                            ),
                            center = glowCenter,
                            radius = radius * 0.55f
                        ),
                        radius = radius * 0.55f,
                        center = glowCenter
                    )
                }
            }

            // UP: Unlock cue
            IconButton(
                enabled = isInteractive,
                onClick = {
                    latestInteraction()
                    onSwipeUpUnlock()
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ttpod_cue_unlock")
            ) {
                Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = stringResource(R.string.cd_unlock_lockscreen),
                    tint = if (armedDirection == HubDirection.UP) LockGoldBright else LockCueInactive,
                    modifier = Modifier.size(if (armedDirection == HubDirection.UP) 26.dp else 22.dp)
                )
            }

            // DOWN: Play / Pause cue
            IconButton(
                enabled = isInteractive,
                onClick = {
                    latestInteraction()
                    onSwipeDownPlayPause()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ttpod_cue_play_pause")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                    tint = if (armedDirection == HubDirection.DOWN) LockGoldBright else LockCueInactive,
                    modifier = Modifier.size(if (armedDirection == HubDirection.DOWN) 28.dp else 24.dp)
                )
            }

            // LEFT: Previous cue
            IconButton(
                enabled = isInteractive,
                onClick = {
                    latestInteraction()
                    onSwipeLeftPrevious()
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ttpod_cue_previous")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = if (armedDirection == HubDirection.LEFT) LockGoldBright else LockCueInactive,
                    modifier = Modifier.size(if (armedDirection == HubDirection.LEFT) 28.dp else 24.dp)
                )
            }

            // RIGHT: Next cue
            IconButton(
                enabled = isInteractive,
                onClick = {
                    latestInteraction()
                    onSwipeRightNext()
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("ttpod_cue_next")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = if (armedDirection == HubDirection.RIGHT) LockGoldBright else LockCueInactive,
                    modifier = Modifier.size(if (armedDirection == HubDirection.RIGHT) 28.dp else 24.dp)
                )
            }
        }
    }
}
