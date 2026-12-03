package com.example.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.example.ARTWORK_FULL_PLAYER_PX
import com.example.ARTWORK_THUMBNAIL_LIST_PX
import com.example.AlbumArtwork
import com.example.PlaybackUiState
import com.example.R
import com.example.data.MusicTrack
import com.example.data.formatDuration
import com.example.rememberArtworkAmbientColor
import com.example.viewmodel.SleepTimerState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

private val DefaultGoldTint = Color(0xFFF5A623)
private val QueueRowShape = RoundedCornerShape(12.dp)

/**
 * Non-ticking snapshot of playback state for the player chrome.
 * Excludes high-frequency 350ms positionMs updates so MiniPlayerBar,
 * FullPlayer gradients, artwork transitions, and transport buttons experience
 * zero recompositions during normal playback.
 */
@Immutable
data class PlayerChromeState(
    val currentTrack: MusicTrack? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1f,
    val queue: List<MusicTrack> = emptyList(),
    val currentIndex: Int = -1
)

fun PlaybackUiState.toPlayerChromeState(): PlayerChromeState = PlayerChromeState(
    currentTrack = currentTrack,
    isPlaying = isPlaying,
    durationMs = durationMs,
    shuffleEnabled = shuffleEnabled,
    repeatMode = repeatMode,
    playbackSpeed = playbackSpeed,
    queue = queue,
    currentIndex = currentIndex
)

/**
 * Snappy Samsung One UI spring (~220ms critically damped settle, zero overshoot).
 */
private val OneUiSheetSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 620f
)

private val OneUiSwipeReboundSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 640f
)

/**
 * Unified, physics-driven Samsung Music Player Sheet:
 * - Floating full-pill (CircleShape, 64.dp height) Mini Player dynamically tinted from album art
 *   (warm gold #F5A623 fallback) with circular cover, title/artist, and Previous/Play/Next/Queue icons.
 * - Live finger-following vertical drag UP on Mini Player or tap body -> Full Player (~220ms spring).
 * - Live finger-following vertical drag DOWN on Full Player or chevron tap -> collapses back to pill.
 * - Horizontal swipe LEFT/RIGHT on Mini Player track info or Full Player album art -> Next/Previous.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SamsungPlayerSheet(
    isExpanded: Boolean,
    chromeState: PlayerChromeState,
    playbackStateFlow: StateFlow<PlaybackUiState>,
    isFavourite: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    equalizerActive: Boolean = false,
    sleepTimerActive: Boolean = false,
    sleepTimerStateFlow: StateFlow<SleepTimerState>? = null,
    onOpenEqualizer: () -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    onOpenPlaybackSpeed: () -> Unit = {},
    onOpenTrackDetails: (MusicTrack) -> Unit = {},
    onOpenSetAs: (MusicTrack) -> Unit = {},
    onChangeCoverImage: (MusicTrack) -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val track = chromeState.currentTrack ?: return
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // 0f = collapsed (Floating Pill Mini Player), 1f = expanded (Full Player)
    // Live finger tracking writes synchronously to liveDragProgress (draw-phase only, zero coroutine churn).
    val expandProgress = remember { Animatable(if (isExpanded) 1f else 0f) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    var liveDragProgress by remember { mutableFloatStateOf(if (isExpanded) 1f else 0f) }
    var lastSwipeDirection by remember { mutableIntStateOf(1) }
    var showQueueSheet by remember { mutableStateOf(false) }

    fun currentSheetProgress(): Float = if (isDraggingSheet) liveDragProgress else expandProgress.value

    // Dynamic album-art dominant color passed as State<Color> and read in drawBehind so track-swipe
    // tint transitions animate at full frame rate with zero recompositions of Mini/Full Player.
    val rawAmbient = rememberArtworkAmbientColor(
        artworkUri = track.artworkUri,
        albumId = track.albumId,
        fallbackColor = DefaultGoldTint
    )
    val animatedTintState = animateColorAsState(
        targetValue = rawAmbient,
        animationSpec = tween(320),
        label = "player_dynamic_tint"
    )

    val latestOnExpandedChange by rememberUpdatedState(onExpandedChange)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)

    LaunchedEffect(isExpanded) {
        if (!isDraggingSheet) {
            val target = if (isExpanded) 1f else 0f
            if (abs(expandProgress.value - target) > 0.001f) {
                expandProgress.animateTo(target, animationSpec = OneUiSheetSpring)
            }
        }
    }

    val showFullPlayerLayer by remember {
        derivedStateOf { currentSheetProgress() > 0.005f || isExpanded }
    }
    val showMiniPlayerLayer by remember {
        derivedStateOf { currentSheetProgress() < 0.92f }
    }
    val showTransitionScrim by remember {
        derivedStateOf {
            val p = currentSheetProgress()
            p > 0.005f && p < 0.995f
        }
    }

    if (isExpanded) {
        BackHandler {
            latestOnExpandedChange(false)
        }
    }

    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    val flingThresholdPxPerSec = remember(density) { with(density) { 420.dp.toPx() } }
    val miniSwipeThresholdPx = remember(density) { with(density) { 54.dp.toPx() } }
    val fullSwipeThresholdPx = remember(density) { with(density) { 70.dp.toPx() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val h = size.height.toFloat()
                if (h > 0f && h != containerHeightPx) {
                    containerHeightPx = h
                }
            }
    ) {
        val fullHeightPx = if (containerHeightPx > 1f) containerHeightPx else 1920f

        fun beginSheetDrag() {
            liveDragProgress = expandProgress.value
            isDraggingSheet = true
            scope.launch(start = CoroutineStart.UNDISPATCHED) { expandProgress.stop() }
        }

        fun settleSheet(velocityY: Float, startedExpanded: Boolean) {
            val current = liveDragProgress
            val shouldExpand = when {
                velocityY < -flingThresholdPxPerSec -> true
                velocityY > flingThresholdPxPerSec -> false
                startedExpanded -> current > 0.80f
                else -> current > 0.15f
            }
            latestOnExpandedChange(shouldExpand)
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                val target = if (shouldExpand) 1f else 0f
                val normalizedVelocity = (-velocityY / fullHeightPx).coerceIn(-6f, 6f)
                expandProgress.snapTo(current)
                isDraggingSheet = false
                expandProgress.animateTo(
                    targetValue = target,
                    animationSpec = OneUiSheetSpring,
                    initialVelocity = normalizedVelocity
                )
            }
        }

        if (showTransitionScrim) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (currentSheetProgress() * 0.72f).coerceIn(0f, 0.72f)
                    }
                    .background(Color.Black)
            )
        }

        // 1. Floating Full-Pill Mini Player Bar (CircleShape, 64.dp height, 12.dp horizontal margin)
        if (showMiniPlayerLayer) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .graphicsLayer {
                        val p = currentSheetProgress()
                        translationY = -p * fullHeightPx * 0.12f
                        alpha = (1f - p * 3.2f).coerceIn(0f, 1f)
                        scaleX = 1f - p * 0.03f
                        scaleY = 1f - p * 0.03f
                    }
            ) {
                MiniPlayerBar(
                    track = track,
                    isPlaying = chromeState.isPlaying,
                    dynamicTintState = animatedTintState,
                    swipeDirection = lastSwipeDirection,
                    horizontalSwipeThresholdPx = miniSwipeThresholdPx,
                    onExpand = {
                        latestOnExpandedChange(true)
                        scope.launch { expandProgress.animateTo(1f, OneUiSheetSpring) }
                    },
                    onPrevious = {
                        lastSwipeDirection = -1
                        latestOnPrevious()
                    },
                    onPlayPause = onPlayPause,
                    onNext = {
                        lastSwipeDirection = 1
                        latestOnNext()
                    },
                    onOpenQueue = { showQueueSheet = true },
                    onVerticalDragStart = { beginSheetDrag() },
                    onVerticalDragDelta = { dragAmountY ->
                        val deltaProgress = -dragAmountY / (fullHeightPx * 0.72f)
                        liveDragProgress = (liveDragProgress + deltaProgress).coerceIn(0f, 1f)
                    },
                    onVerticalDragEnd = { velocityY ->
                        settleSheet(velocityY = velocityY, startedExpanded = false)
                    }
                )
            }
        }

        // 2. Full Player Screen (album-art vertical gradient, 24.dp square artwork, sleek controls)
        if (showFullPlayerLayer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = currentSheetProgress()
                        translationY = (1f - p) * fullHeightPx
                        alpha = (p * 2.4f).coerceIn(0f, 1f)
                    }
            ) {
                FullPlayerContent(
                    track = track,
                    chromeState = chromeState,
                    playbackStateFlow = playbackStateFlow,
                    dynamicTintState = animatedTintState,
                    isFavourite = isFavourite,
                    swipeDirection = lastSwipeDirection,
                    horizontalSwipeThresholdPx = fullSwipeThresholdPx,
                    equalizerActive = equalizerActive,
                    sleepTimerActive = sleepTimerActive,
                    sleepTimerStateFlow = sleepTimerStateFlow,
                    onCollapse = {
                        latestOnExpandedChange(false)
                        scope.launch { expandProgress.animateTo(0f, OneUiSheetSpring) }
                    },
                    onPrevious = {
                        lastSwipeDirection = -1
                        latestOnPrevious()
                    },
                    onPlayPause = onPlayPause,
                    onNext = {
                        lastSwipeDirection = 1
                        latestOnNext()
                    },
                    onSeekTo = onSeekTo,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onToggleFavourite = onToggleFavourite,
                    onAddToPlaylist = onAddToPlaylist,
                    onOpenQueue = { showQueueSheet = true },
                    onOpenEqualizer = onOpenEqualizer,
                    onOpenSleepTimer = onOpenSleepTimer,
                    onOpenPlaybackSpeed = onOpenPlaybackSpeed,
                    onOpenTrackDetails = onOpenTrackDetails,
                    onOpenSetAs = onOpenSetAs,
                    onChangeCoverImage = onChangeCoverImage,
                    onOpenSettings = onOpenSettings,
                    onVerticalDragStart = { beginSheetDrag() },
                    onVerticalDragDelta = { dragAmountY ->
                        val deltaProgress = -dragAmountY / fullHeightPx
                        liveDragProgress = (liveDragProgress + deltaProgress).coerceIn(0f, 1f)
                    },
                    onVerticalDragEnd = { velocityY ->
                        settleSheet(velocityY = velocityY, startedExpanded = true)
                    }
                )
            }
        }
    }

    if (showQueueSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = "${stringResource(R.string.up_next)} (${chromeState.queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.height(360.dp)
                ) {
                    itemsIndexed(
                        chromeState.queue,
                        key = { idx, item -> "${idx}_${item.id}" },
                        contentType = { _, _ -> "queue_row" }
                    ) { index, item ->
                        val isActive = index == chromeState.currentIndex
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(QueueRowShape)
                                    .background(
                                        if (isActive) MaterialTheme.colorScheme.surfaceContainerHigh
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        onSelectQueueIndex(index)
                                        showQueueSheet = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AlbumArtwork(
                                    artworkUri = item.artworkUri,
                                    isPlayingOverlay = isActive && chromeState.isPlaying,
                                    cornerRadius = 10.dp,
                                    thumbnailSizePx = ARTWORK_THUMBNAIL_LIST_PX,
                                    crossfadeEnabled = false,
                                    albumId = item.albumId,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (index < chromeState.queue.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 66.dp, end = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating Full-Pill Samsung Music Mini Player (CircleShape, 64.dp height, 12.dp horizontal margin).
 * - Dynamically tinted from the current track's artwork (warm gold #F5A623 fallback).
 * - Circular album art on left, track title + artist beside it, Previous/Play-Pause/Next/Queue on right.
 * - Drag UP or tap body -> expands to Full Player; Swipe LEFT/RIGHT -> Next/Previous track.
 */
@Composable
fun MiniPlayerBar(
    track: MusicTrack,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    dynamicTint: Color = DefaultGoldTint,
    dynamicTintState: State<Color>? = null,
    swipeDirection: Int = 1,
    horizontalSwipeThresholdPx: Float = 140f,
    onOpenQueue: () -> Unit = {},
    onVerticalDragStart: () -> Unit = {},
    onVerticalDragDelta: ((Float) -> Unit)? = null,
    onVerticalDragEnd: ((Float) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val horizontalOffset = remember { Animatable(0f) }
    var isDraggingHorizontal by remember { mutableStateOf(false) }
    var liveHorizontalOffset by remember { mutableFloatStateOf(0f) }

    fun currentHorizontalOffset(): Float =
        if (isDraggingHorizontal) liveHorizontalOffset else horizontalOffset.value

    val latestOnExpand by rememberUpdatedState(onExpand)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)
    val latestOnVerticalStart by rememberUpdatedState(onVerticalDragStart)
    val latestOnVerticalDelta by rememberUpdatedState(onVerticalDragDelta)
    val latestOnVerticalEnd by rememberUpdatedState(onVerticalDragEnd)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(64.dp)
            .clip(CircleShape)
            .drawWithCache {
                var cachedTint = Color.Unspecified
                var cachedBrush: Brush? = null
                onDrawBehind {
                    val tint = dynamicTintState?.value ?: dynamicTint
                    if (cachedBrush == null || tint != cachedTint) {
                        cachedTint = tint
                        val pillBase = if (tint.luminance() > 0.58f) {
                            lerp(tint, Color(0xFF1F170B), 0.28f)
                        } else if (tint.luminance() < 0.14f) {
                            lerp(tint, DefaultGoldTint, 0.35f)
                        } else {
                            tint
                        }
                        val pillEdge = lerp(pillBase, Color.Black, 0.14f)
                        cachedBrush = Brush.horizontalGradient(listOf(pillBase, pillEdge))
                    }
                    drawRect(brush = cachedBrush!!)
                }
            }
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .pointerInput(Unit) {
                val velocityTracker = VelocityTracker()
                var fallbackAccumulatedY = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        fallbackAccumulatedY = 0f
                        latestOnVerticalStart()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val deltaHandler = latestOnVerticalDelta
                        if (deltaHandler != null) {
                            deltaHandler(dragAmount)
                        } else {
                            fallbackAccumulatedY += dragAmount
                        }
                    },
                    onDragEnd = {
                        val endHandler = latestOnVerticalEnd
                        if (endHandler != null) {
                            endHandler(velocityTracker.calculateVelocity().y)
                        } else if (fallbackAccumulatedY < -48f) {
                            latestOnExpand()
                        }
                        fallbackAccumulatedY = 0f
                    },
                    onDragCancel = {
                        latestOnVerticalEnd?.invoke(0f)
                        fallbackAccumulatedY = 0f
                    }
                )
            }
            .padding(start = 10.dp, end = 6.dp)
            .testTag("mini_player_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Track info region: tap to expand, swipe LEFT = Next, swipe RIGHT = Previous
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable(onClick = onExpand)
                .pointerInput(horizontalSwipeThresholdPx) {
                    val hVelocity = VelocityTracker()
                    val maxDrag = horizontalSwipeThresholdPx * 1.6f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            hVelocity.resetTracking()
                            liveHorizontalOffset = horizontalOffset.value
                            isDraggingHorizontal = true
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { horizontalOffset.stop() }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            hVelocity.addPosition(change.uptimeMillis, change.position)
                            liveHorizontalOffset = (liveHorizontalOffset + dragAmount * 0.85f)
                                .coerceIn(-maxDrag, maxDrag)
                        },
                        onDragEnd = {
                            val vx = hVelocity.calculateVelocity().x
                            val offset = liveHorizontalOffset
                            val goNext = offset < -horizontalSwipeThresholdPx || (vx < -750f && offset < -24f)
                            val goPrev = offset > horizontalSwipeThresholdPx || (vx > 750f && offset > 24f)
                            if (goNext) {
                                latestOnNext()
                            } else if (goPrev) {
                                latestOnPrevious()
                            }
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                horizontalOffset.snapTo(offset)
                                isDraggingHorizontal = false
                                horizontalOffset.animateTo(0f, OneUiSwipeReboundSpring)
                            }
                        },
                        onDragCancel = {
                            val offset = liveHorizontalOffset
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                horizontalOffset.snapTo(offset)
                                isDraggingHorizontal = false
                                horizontalOffset.animateTo(0f, OneUiSwipeReboundSpring)
                            }
                        }
                    )
                }
                .testTag("mini_player_track_area")
        ) {
            AnimatedContent(
                targetState = track,
                contentKey = { it.id },
                transitionSpec = {
                    val dir = if (swipeDirection >= 0) 1 else -1
                    (slideInHorizontally(tween(200)) { fullWidth -> dir * (fullWidth / 3) } + fadeIn(tween(160)))
                        .togetherWith(
                            slideOutHorizontally(tween(170)) { fullWidth -> -dir * (fullWidth / 3) } + fadeOut(tween(120))
                        )
                },
                label = "mini_player_track_transition"
            ) { activeTrack ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val dx = currentHorizontalOffset()
                            translationX = dx
                            alpha = (1f - (abs(dx) / (horizontalSwipeThresholdPx * 3.2f)))
                                .coerceIn(0.45f, 1f)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Circular Album Art (matches reference screenshots)
                    AlbumArtwork(
                        artworkUri = activeTrack.artworkUri,
                        isPlayingOverlay = false,
                        cornerRadius = 24.dp,
                        thumbnailSizePx = ARTWORK_THUMBNAIL_LIST_PX,
                        crossfadeEnabled = false,
                        albumId = activeTrack.albumId,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeTrack.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeTrack.artist,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Clean white transport icons: Previous, Play/Pause, Next, Queue
        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .size(40.dp)
                .testTag("mini_player_previous")
        ) {
            Icon(
                imageVector = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(R.string.cd_previous),
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }

        IconButton(
            onClick = onPlayPause,
            modifier = Modifier
                .size(40.dp)
                .testTag("mini_player_play_pause")
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(
                    if (isPlaying) R.string.cd_pause else R.string.cd_play
                ),
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier
                .size(40.dp)
                .testTag("mini_player_next")
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = stringResource(R.string.cd_next),
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }

        IconButton(
            onClick = onOpenQueue,
            modifier = Modifier
                .size(40.dp)
                .testTag("mini_player_queue")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = stringResource(R.string.cd_queue),
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun FullPlayerContent(
    track: MusicTrack,
    chromeState: PlayerChromeState,
    playbackStateFlow: StateFlow<PlaybackUiState>,
    dynamicTintState: State<Color>,
    isFavourite: Boolean,
    swipeDirection: Int,
    horizontalSwipeThresholdPx: Float,
    equalizerActive: Boolean,
    sleepTimerActive: Boolean,
    sleepTimerStateFlow: StateFlow<SleepTimerState>?,
    onCollapse: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onOpenTrackDetails: (MusicTrack) -> Unit,
    onOpenSetAs: (MusicTrack) -> Unit,
    onChangeCoverImage: (MusicTrack) -> Unit,
    onOpenSettings: () -> Unit,
    onVerticalDragStart: () -> Unit,
    onVerticalDragDelta: (Float) -> Unit,
    onVerticalDragEnd: (Float) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val artworkSwipeOffset = remember { Animatable(0f) }
    var isDraggingArtwork by remember { mutableStateOf(false) }
    var liveArtworkOffset by remember { mutableFloatStateOf(0f) }

    fun currentArtworkOffset(): Float =
        if (isDraggingArtwork) liveArtworkOffset else artworkSwipeOffset.value

    var showMoreMenu by remember { mutableStateOf(false) }

    val speedLabel = remember(chromeState.playbackSpeed) {
        val s = chromeState.playbackSpeed
        if (s % 1f == 0f) "${s.toInt()}.0x" else "${s}x"
    }

    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val topBarIconColor = if (isLightTheme) Color(0xFF2B2B2F) else Color(0xFFF5F5F7)
    val titleColor = if (isLightTheme) Color(0xFF16161A) else Color(0xFFF5F5F7)
    val artistColor = if (isLightTheme) Color(0xFF5A5A60) else Color(0xFFB4B4BA)
    val bottomControlColor = Color.White
    val bottomControlMuted = Color.White.copy(alpha = 0.72f)

    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)
    val latestOnVerticalStart by rememberUpdatedState(onVerticalDragStart)
    val latestOnVerticalDelta by rememberUpdatedState(onVerticalDragDelta)
    val latestOnVerticalEnd by rememberUpdatedState(onVerticalDragEnd)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                var cachedTint = Color.Unspecified
                var cachedBrush: Brush? = null
                onDrawBehind {
                    val tint = dynamicTintState.value
                    if (cachedBrush == null || tint != cachedTint) {
                        cachedTint = tint
                        cachedBrush = if (isLightTheme) {
                            val vividBottom = if (tint.luminance() > 0.65f) {
                                lerp(tint, Color(0xFF3A2408), 0.25f)
                            } else {
                                tint
                            }
                            Brush.verticalGradient(
                                0.00f to Color.White,
                                0.46f to lerp(Color.White, vividBottom, 0.14f),
                                0.72f to lerp(Color.White, vividBottom, 0.54f),
                                1.00f to lerp(Color.White, vividBottom, 0.84f)
                            )
                        } else {
                            Brush.verticalGradient(
                                0.00f to lerp(Color(0xFF0A0A0C), tint, 0.14f),
                                0.52f to lerp(Color(0xFF101014), tint, 0.24f),
                                1.00f to lerp(Color(0xFF09090B), tint, 0.44f)
                            )
                        }
                    }
                    drawRect(brush = cachedBrush!!)
                }
            }
            .pointerInput(Unit) {
                val vTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = {
                        vTracker.resetTracking()
                        latestOnVerticalStart()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        vTracker.addPosition(change.uptimeMillis, change.position)
                        latestOnVerticalDelta(dragAmount)
                    },
                    onDragEnd = {
                        latestOnVerticalEnd(vTracker.calculateVelocity().y)
                    },
                    onDragCancel = {
                        latestOnVerticalEnd(0f)
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("full_player_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Bar: Down-chevron left; Sleep/Speed, Volume, Equalizer, Overflow right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("full_player_collapse")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_collapse_player),
                        tint = topBarIconColor,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onOpenSleepTimer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_sleep_timer")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bedtime,
                            contentDescription = stringResource(R.string.cd_sleep_timer),
                            tint = if (sleepTimerActive) MaterialTheme.colorScheme.primary else topBarIconColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                            audioManager?.adjustStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_SAME,
                                AudioManager.FLAG_SHOW_UI
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_volume")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Volume",
                            tint = topBarIconColor,
                            modifier = Modifier.size(23.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenEqualizer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_equalizer")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = stringResource(R.string.cd_equalizer),
                            tint = if (equalizerActive) MaterialTheme.colorScheme.primary else topBarIconColor,
                            modifier = Modifier.size(23.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("full_player_more")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = topBarIconColor,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        if (showMoreMenu) {
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { showMoreMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.track_details)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenTrackDetails(track)
                                    },
                                    modifier = Modifier.testTag("full_player_menu_track_details")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.change_cover_image)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onChangeCoverImage(track)
                                    },
                                    modifier = Modifier.testTag("full_player_menu_change_cover")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.set_as)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.NotificationsActive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenSetAs(track)
                                    },
                                    modifier = Modifier.testTag("full_player_menu_set_as")
                                )
                                DropdownMenuItem(
                                    text = { Text("${stringResource(R.string.playback_speed)} ($speedLabel)") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Speed,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenPlaybackSpeed()
                                    },
                                    modifier = Modifier.testTag("full_player_menu_speed")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings_title)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Settings,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("full_player_menu_settings")
                                )
                            }
                        }
                    }
                }
            }

            // 2. Large Centered Rounded-Square Album Artwork (24.dp radius) — Swipe LEFT/RIGHT for Next/Prev
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(horizontalSwipeThresholdPx) {
                        val hVelocity = VelocityTracker()
                        val maxDrag = horizontalSwipeThresholdPx * 2.2f
                        detectHorizontalDragGestures(
                            onDragStart = {
                                hVelocity.resetTracking()
                                liveArtworkOffset = artworkSwipeOffset.value
                                isDraggingArtwork = true
                                scope.launch(start = CoroutineStart.UNDISPATCHED) { artworkSwipeOffset.stop() }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                hVelocity.addPosition(change.uptimeMillis, change.position)
                                liveArtworkOffset = (liveArtworkOffset + dragAmount * 0.9f)
                                    .coerceIn(-maxDrag, maxDrag)
                            },
                            onDragEnd = {
                                val vx = hVelocity.calculateVelocity().x
                                val offset = liveArtworkOffset
                                val goNext = offset < -horizontalSwipeThresholdPx || (vx < -750f && offset < -28f)
                                val goPrev = offset > horizontalSwipeThresholdPx || (vx > 750f && offset > 28f)
                                if (goNext) {
                                    latestOnNext()
                                } else if (goPrev) {
                                    latestOnPrevious()
                                }
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    artworkSwipeOffset.snapTo(offset)
                                    isDraggingArtwork = false
                                    artworkSwipeOffset.animateTo(0f, OneUiSwipeReboundSpring)
                                }
                            },
                            onDragCancel = {
                                val offset = liveArtworkOffset
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    artworkSwipeOffset.snapTo(offset)
                                    isDraggingArtwork = false
                                    artworkSwipeOffset.animateTo(0f, OneUiSwipeReboundSpring)
                                }
                            }
                        )
                    }
                    .testTag("full_player_artwork_swipe"),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = track,
                    contentKey = { it.id },
                    transitionSpec = {
                        val dir = if (swipeDirection >= 0) 1 else -1
                        (slideInHorizontally(tween(220)) { w -> dir * (w / 2) } + fadeIn(tween(180)))
                            .togetherWith(
                                slideOutHorizontally(tween(190)) { w -> -dir * (w / 2) } + fadeOut(tween(140))
                            )
                    },
                    label = "full_player_art"
                ) { activeTrack ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                val dx = currentArtworkOffset()
                                translationX = dx
                                val progress = (abs(dx) / (horizontalSwipeThresholdPx * 2.5f)).coerceIn(0f, 1f)
                                val scale = 1f - progress * 0.05f
                                scaleX = scale
                                scaleY = scale
                                alpha = (1f - progress * 0.35f).coerceIn(0.6f, 1f)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AlbumArtwork(
                            artworkUri = activeTrack.artworkUri,
                            cornerRadius = 24.dp,
                            isPlayingOverlay = false,
                            showBorder = false,
                            thumbnailSizePx = ARTWORK_FULL_PLAYER_PX,
                            crossfadeEnabled = false,
                            albumId = activeTrack.albumId,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // 3. Centered Track Title (20.sp bold) & Artist (14.sp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = track.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = track.artist,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = artistColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 4. Lower Controls on Tinted Gradient: Action Row + Seekbar + 5-Button Transport
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Action Row: Queue (left), Heart/Favourite (center), Add-to-Playlist (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenQueue,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_queue")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.cd_queue),
                            tint = bottomControlColor,
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    IconButton(
                        onClick = { onToggleFavourite(track) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_favourite")
                    ) {
                        Icon(
                            imageVector = if (isFavourite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favourite),
                            tint = if (isFavourite) {
                                if (isLightTheme) Color.White else MaterialTheme.colorScheme.primary
                            } else {
                                bottomControlColor
                            },
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    IconButton(
                        onClick = { onAddToPlaylist(track) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_add_playlist")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.add_to_playlist),
                            tint = bottomControlColor,
                            modifier = Modifier.size(27.dp)
                        )
                    }
                }

                // Sleek Seekbar isolated in its own composable so 350ms positionMs and 1s sleepTimer ticks never recompose FullPlayerContent
                FullPlayerSeekbar(
                    trackId = track.id,
                    durationMs = chromeState.durationMs,
                    playbackStateFlow = playbackStateFlow,
                    sleepTimerActive = sleepTimerActive,
                    sleepTimerStateFlow = sleepTimerStateFlow,
                    controlColor = bottomControlColor,
                    onSeekTo = onSeekTo,
                    onOpenSleepTimer = onOpenSleepTimer
                )

                // 5-Button Transport Row: Shuffle, Previous, Play/Pause, Next, Repeat
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_shuffle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = stringResource(R.string.cd_shuffle),
                            tint = if (chromeState.shuffleEnabled) {
                                if (isLightTheme) bottomControlColor else MaterialTheme.colorScheme.primary
                            } else {
                                bottomControlMuted
                            },
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("full_player_previous")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous),
                            tint = bottomControlColor,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("full_player_play_pause")
                    ) {
                        Icon(
                            imageVector = if (chromeState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (chromeState.isPlaying) R.string.cd_pause else R.string.cd_play
                            ),
                            tint = bottomControlColor,
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("full_player_next")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.cd_next),
                            tint = bottomControlColor,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_repeat")
                    ) {
                        val repeatActive = chromeState.repeatMode != Player.REPEAT_MODE_OFF
                        Icon(
                            imageVector = if (chromeState.repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Filled.RepeatOne
                            } else {
                                Icons.Filled.Repeat
                            },
                            contentDescription = stringResource(R.string.cd_repeat),
                            tint = if (repeatActive) {
                                if (isLightTheme) bottomControlColor else MaterialTheme.colorScheme.primary
                            } else {
                                bottomControlMuted
                            },
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullPlayerSeekbar(
    trackId: String,
    durationMs: Long,
    playbackStateFlow: StateFlow<PlaybackUiState>,
    sleepTimerActive: Boolean,
    sleepTimerStateFlow: StateFlow<SleepTimerState>?,
    controlColor: Color,
    onSeekTo: (Long) -> Unit,
    onOpenSleepTimer: () -> Unit
) {
    val positionMsFlow = remember(playbackStateFlow) {
        playbackStateFlow.map { it.positionMs }.distinctUntilChanged()
    }
    val positionMs by positionMsFlow.collectAsStateWithLifecycle(
        initialValue = playbackStateFlow.value.positionMs
    )
    var isScrubbing by remember(trackId) { mutableStateOf(false) }
    var scrubFraction by remember(trackId) { mutableFloatStateOf(0f) }

    val safeDurationMs = durationMs.coerceAtLeast(1L)
    val liveFraction = (positionMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
    val displayedFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayedPositionMs = if (isScrubbing) {
        (scrubFraction * safeDurationMs).toLong()
    } else {
        positionMs
    }
    val formattedDuration = remember(durationMs) { formatDuration(durationMs) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = displayedFraction,
            onValueChange = { fraction ->
                isScrubbing = true
                scrubFraction = fraction
            },
            onValueChangeFinished = {
                val targetMs = (scrubFraction * safeDurationMs).toLong()
                isScrubbing = false
                onSeekTo(targetMs)
            },
            colors = SliderDefaults.colors(
                thumbColor = controlColor,
                activeTrackColor = controlColor,
                inactiveTrackColor = controlColor.copy(alpha = 0.32f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("full_player_seekbar")
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(displayedPositionMs),
                fontSize = 12.sp,
                color = controlColor.copy(alpha = 0.9f)
            )
            if (sleepTimerActive && sleepTimerStateFlow != null) {
                FullPlayerSleepTimerLabel(
                    sleepTimerStateFlow = sleepTimerStateFlow,
                    controlColor = controlColor,
                    onClick = onOpenSleepTimer
                )
            }
            Text(
                text = formattedDuration,
                fontSize = 12.sp,
                color = controlColor.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun FullPlayerSleepTimerLabel(
    sleepTimerStateFlow: StateFlow<SleepTimerState>,
    controlColor: Color,
    onClick: () -> Unit
) {
    val sleepTimerState by sleepTimerStateFlow.collectAsStateWithLifecycle()
    if (sleepTimerState.isActive) {
        Text(
            text = sleepTimerState.remainingMs?.let { "Sleep ${formatDuration(it)}" }
                ?: "Sleep after track",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = controlColor,
            modifier = Modifier.clickable(onClick = onClick)
        )
    }
}
