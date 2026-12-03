package com.example

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

const val ARTWORK_THUMBNAIL_LIST_PX = 128
const val ARTWORK_THUMBNAIL_GRID_PX = 256
const val ARTWORK_FULL_PLAYER_PX = 512

private val LEGACY_ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")

/**
 * Shared strictly-offline Coil ImageLoader with bounded LRU memory (12% heap) and disk (24 MB) caches,
 * RGB_565 bitmaps, disabled network observers, disabled crossfade for jank-free fast scrolling,
 * and bounded IO decode parallelism so flings never saturate UI frame pacing.
 */
private object SoundboxImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(2)

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: buildLoader(context.applicationContext).also { instance = it }
        }
    }

    private fun buildLoader(appContext: Context): ImageLoader {
        return ImageLoader.Builder(appContext)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "soundbox_artwork_disk_cache"))
                    .maxSizeBytes(24L * 1024L * 1024L)
                    .build()
            }
            .fetcherDispatcher(decodeDispatcher)
            .decoderDispatcher(decodeDispatcher)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .respectCacheHeaders(false)
            .networkObserverEnabled(false)
            .build()
    }
}

/**
 * Decodes the bundled default artwork JPEG once with inScaled = false and RGB_565 capped to 256px
 * so res/drawable/ density upscaling never allocates multi-megabyte textures per row.
 */
private object DefaultArtworkPainterCache {
    @Volatile
    private var cachedPainter: BitmapPainter? = null

    fun get(context: Context): BitmapPainter? {
        cachedPainter?.let { return it }
        return synchronized(this) {
            cachedPainter?.let { return@synchronized it }
            val appContext = context.applicationContext
            val decoded = runCatching {
                val bounds = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                    inScaled = false
                }
                BitmapFactory.decodeResource(
                    appContext.resources,
                    R.drawable.img_default_artwork_1796244191836,
                    bounds
                )
                val rawW = bounds.outWidth
                val rawH = bounds.outHeight
                var sampleSize = 1
                if (rawW > 0 && rawH > 0) {
                    while ((rawW / (sampleSize * 2)) >= ARTWORK_THUMBNAIL_GRID_PX &&
                        (rawH / (sampleSize * 2)) >= ARTWORK_THUMBNAIL_GRID_PX
                    ) {
                        sampleSize *= 2
                    }
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val raw = BitmapFactory.decodeResource(
                    appContext.resources,
                    R.drawable.img_default_artwork_1796244191836,
                    opts
                ) ?: return@runCatching null
                constrainBitmap(raw, ARTWORK_THUMBNAIL_GRID_PX)
            }.getOrNull()
            decoded?.let { BitmapPainter(it.asImageBitmap()).also { p -> cachedPainter = p } }
        }
    }
}

@Composable
private fun rememberDefaultArtworkPainter(): Painter {
    val context = LocalContext.current
    return remember(context) { DefaultArtworkPainterCache.get(context) }
        ?: painterResource(R.drawable.img_default_artwork_1796244191836)
}

private fun constrainBitmap(source: Bitmap, maxDimPx: Int): Bitmap {
    val maxSide = maxOf(source.width, source.height)
    if (maxSide <= maxDimPx) return source
    val scale = maxDimPx.toFloat() / maxSide.toFloat()
    val targetW = (source.width * scale).toInt().coerceAtLeast(1)
    val targetH = (source.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
    if (scaled !== source) {
        source.recycle()
    }
    return scaled
}

/**
 * In-memory LRU + negative cache for strictly downsampled per-track embedded audio artwork.
 * Limits IO decode parallelism and aborts cooperatively when fast-scrolled rows leave the viewport.
 */
private object TrackArtworkCache {
    private val maxCacheKb: Int = ((Runtime.getRuntime().maxMemory() / 1024L) / 16L)
        .toInt()
        .coerceIn(4 * 1024, 20 * 1024)

    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val missingKeys = ConcurrentHashMap.newKeySet<String>()

    fun get(key: String): Bitmap? = bitmapCache.get(key)

    fun isKnownMissing(key: String): Boolean = missingKeys.contains(key)

    fun put(key: String, bitmap: Bitmap) {
        missingKeys.remove(key)
        bitmapCache.put(key, bitmap)
    }

    fun markMissing(key: String) {
        if (missingKeys.size > 512) {
            missingKeys.clear()
        }
        missingKeys.add(key)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(2)

    suspend fun loadEmbeddedArtwork(
        context: Context,
        audioUri: Uri,
        targetSizePx: Int,
        albumId: Long
    ): Bitmap? = withContext(decodeDispatcher) {
        val cappedPx = targetSizePx.coerceIn(64, ARTWORK_FULL_PLAYER_PX)
        val cacheKey = "$audioUri@$cappedPx"
        get(cacheKey)?.let { return@withContext it }
        if (isKnownMissing(cacheKey)) return@withContext null
        if (!currentCoroutineContext().isActive) return@withContext null

        val appContext = context.applicationContext
        var decoded: Bitmap? = loadViaContentResolverThumbnail(appContext, audioUri, cappedPx)
        if (decoded == null && currentCoroutineContext().isActive) {
            decoded = loadViaMediaMetadataRetriever(appContext, audioUri, cappedPx)
        }
        if (decoded == null && currentCoroutineContext().isActive) {
            decoded = loadViaLegacyAlbumArt(appContext, albumId, cappedPx)
        }

        if (decoded != null) {
            val constrained = constrainBitmap(decoded, cappedPx)
            put(cacheKey, constrained)
            constrained
        } else {
            if (currentCoroutineContext().isActive) {
                markMissing(cacheKey)
            }
            null
        }
    }

    private fun loadViaContentResolverThumbnail(
        context: Context,
        uri: Uri,
        targetSizePx: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return runCatching {
            context.contentResolver.loadThumbnail(uri, Size(targetSizePx, targetSizePx), null)
        }.getOrNull()
    }

    private fun loadViaMediaMetadataRetriever(
        context: Context,
        uri: Uri,
        targetSizePx: Int
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val embeddedBytes = retriever.embeddedPicture ?: return null
            decodeSampledBytes(embeddedBytes, targetSizePx)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun loadViaLegacyAlbumArt(
        context: Context,
        albumId: Long,
        targetSizePx: Int
    ): Bitmap? {
        if (albumId <= 0L) return null
        val legacyUri = ContentUris.withAppendedId(LEGACY_ALBUM_ART_URI, albumId)
        val resolver = context.contentResolver
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(legacyUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@runCatching null

            val rawWidth = bounds.outWidth
            val rawHeight = bounds.outHeight
            if (rawWidth <= 0 || rawHeight <= 0) return@runCatching null

            var sampleSize = 1
            while ((rawWidth / (sampleSize * 2)) >= targetSizePx &&
                (rawHeight / (sampleSize * 2)) >= targetSizePx
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            resolver.openInputStream(legacyUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull()
    }

    private fun decodeSampledBytes(bytes: ByteArray, targetSizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawWidth = bounds.outWidth
        val rawHeight = bounds.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return null

        var sampleSize = 1
        while ((rawWidth / (sampleSize * 2)) >= targetSizePx &&
            (rawHeight / (sampleSize * 2)) >= targetSizePx
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}

private fun Uri.isAudioMediaUri(): Boolean {
    val uriString = toString()
    return scheme == ContentResolver.SCHEME_CONTENT &&
        uriString.contains("/audio/media/")
}

private fun Uri.extractLocalDrawableResId(packageName: String): Int? {
    if (scheme != ContentResolver.SCHEME_ANDROID_RESOURCE) return null
    if (authority != packageName) return null
    return lastPathSegment?.toIntOrNull()
}

private object ArtworkAmbientColorCache {
    private val colorCache = LruCache<String, Color>(256)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val sampleDispatcher = Dispatchers.IO.limitedParallelism(2)

    fun get(key: String): Color? = colorCache.get(key)

    suspend fun resolveAmbientColor(
        context: Context,
        artworkUri: Uri?,
        albumId: Long,
        fallback: Color
    ): Color {
        if (artworkUri == null) return fallback
        val key = "$artworkUri#$albumId"
        colorCache.get(key)?.let { return it }

        return withContext(sampleDispatcher) {
            colorCache.get(key)?.let { return@withContext it }

            var shouldRecycle = false
            val bitmap: Bitmap? = runCatching {
                val drawableResId = artworkUri.extractLocalDrawableResId(context.packageName)
                when {
                    drawableResId != null -> {
                        shouldRecycle = true
                        renderDrawableToSampleBitmap(context, drawableResId)
                    }
                    artworkUri.scheme == ContentResolver.SCHEME_FILE -> {
                        shouldRecycle = true
                        decodeFileSampleBitmap(artworkUri.path, 48)
                    }
                    artworkUri.isAudioMediaUri() -> TrackArtworkCache.loadEmbeddedArtwork(
                        context = context,
                        audioUri = artworkUri,
                        targetSizePx = 64,
                        albumId = albumId
                    )
                    artworkUri.scheme == ContentResolver.SCHEME_CONTENT -> {
                        shouldRecycle = true
                        decodeContentSampleBitmap(context, artworkUri, 48)
                    }
                    else -> null
                }
            }.getOrNull()

            val extracted = try {
                bitmap?.let { sampleDominantAccent(it) } ?: fallback
            } finally {
                if (shouldRecycle && bitmap != null && !bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
            colorCache.put(key, extracted)
            extracted
        }
    }

    private fun decodeContentSampleBitmap(context: Context, uri: Uri, targetSizePx: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while ((bounds.outWidth / (sampleSize * 2)) >= targetSizePx &&
            (bounds.outHeight / (sampleSize * 2)) >= targetSizePx
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun decodeFileSampleBitmap(path: String?, targetSizePx: Int): Bitmap? {
        if (path.isNullOrBlank()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while ((bounds.outWidth / (sampleSize * 2)) >= targetSizePx &&
            (bounds.outHeight / (sampleSize * 2)) >= targetSizePx
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun renderDrawableToSampleBitmap(context: Context, resId: Int): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, resId) ?: return null
        val size = 48
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bmp
    }

    private fun sampleDominantAccent(bitmap: Bitmap): Color? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val stepX = (w / 8).coerceAtLeast(1)
        val stepY = (h / 8).coerceAtLeast(1)
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var weightSum = 0f

        var y = 0
        while (y < h) {
            val rowOffset = y * w
            var x = 0
            while (x < w) {
                val pixel = pixels[rowOffset + x]
                val r = ((pixel shr 16) and 0xFF) / 255f
                val g = ((pixel shr 8) and 0xFF) / 255f
                val b = (pixel and 0xFF) / 255f
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val chroma = maxC - minC
                val luma = 0.299f * r + 0.587f * g + 0.114f * b

                // Prefer rich mid-tone artwork hues, ignoring pure pitch-black background pixels
                if (luma in 0.08f..0.92f) {
                    val weight = 0.25f + chroma * 3.0f
                    rSum += r * weight
                    gSum += g * weight
                    bSum += b * weight
                    weightSum += weight
                }
                x += stepX
            }
            y += stepY
        }

        if (weightSum <= 0.01f) return null
        val avgR = (rSum / weightSum).coerceIn(0f, 1f)
        val avgG = (gSum / weightSum).coerceIn(0f, 1f)
        val avgB = (bSum / weightSum).coerceIn(0f, 1f)

        val maxC = maxOf(avgR, avgG, avgB)
        val minC = minOf(avgR, avgG, avgB)
        return if (maxC - minC < 0.06f) {
            null
        } else {
            Color(red = avgR, green = avgG, blue = avgB, alpha = 1f)
        }
    }
}

@Composable
fun rememberArtworkAmbientColor(
    artworkUri: Uri?,
    albumId: Long,
    fallbackColor: Color = MaterialTheme.colorScheme.primary
): Color {
    val context = LocalContext.current
    val cacheKey = remember(artworkUri, albumId) { artworkUri?.let { "$it#$albumId" } }
    val cachedColor = remember(cacheKey) { cacheKey?.let { ArtworkAmbientColorCache.get(it) } }
    var color by remember(cacheKey, fallbackColor) {
        mutableStateOf(cachedColor ?: fallbackColor)
    }

    LaunchedEffect(cacheKey, fallbackColor) {
        if (artworkUri == null || cacheKey == null) {
            color = fallbackColor
            return@LaunchedEffect
        }
        val hit = ArtworkAmbientColorCache.get(cacheKey)
        if (hit != null) {
            color = hit
            return@LaunchedEffect
        }
        color = ArtworkAmbientColorCache.resolveAmbientColor(
            context = context,
            artworkUri = artworkUri,
            albumId = albumId,
            fallback = fallbackColor
        )
    }

    return color
}

/**
 * Strictly offline album artwork presenter optimized for smooth LazyColumn / LazyVerticalGrid scrolling.
 * - Caps list thumbnails to 128px and grid thumbnails to 256px (Full Player capped to 512px).
 * - Disables crossfade during list/grid scrolling and reuses a downsampled RGB_565 default painter.
 * - Resolves embedded artwork off-thread with cooperative fling cancellation and LRU + negative caching.
 */
@Composable
fun AlbumArtwork(
    artworkUri: Uri?,
    contentDescription: String = stringResource(R.string.cd_album_art),
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    isPlayingOverlay: Boolean = false,
    showBorder: Boolean = false,
    thumbnailSizePx: Int = if (cornerRadius >= 20.dp) ARTWORK_THUMBNAIL_GRID_PX else ARTWORK_THUMBNAIL_LIST_PX,
    crossfadeEnabled: Boolean = false,
    albumId: Long = -1L
) {
    val context = LocalContext.current
    val cappedSizePx = thumbnailSizePx.coerceIn(64, ARTWORK_FULL_PLAYER_PX)
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val defaultPainter = rememberDefaultArtworkPainter()

    val localDrawableResId = remember(artworkUri, context.packageName) {
        artworkUri?.extractLocalDrawableResId(context.packageName)
    }
    val isAudioUri = remember(artworkUri) {
        artworkUri?.isAudioMediaUri() == true
    }

    val borderModifier = if (showBorder) {
        val borderColor = if (isPlayingOverlay) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        }
        Modifier.border(
            width = if (isPlayingOverlay) 1.dp else 0.5.dp,
            color = borderColor,
            shape = shape
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(borderModifier),
        contentAlignment = Alignment.Center
    ) {
        when {
            localDrawableResId != null -> {
                Image(
                    painter = painterResource(localDrawableResId),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            artworkUri != null && isAudioUri -> {
                val cacheKey = remember(artworkUri, cappedSizePx) { "$artworkUri@$cappedSizePx" }
                var bitmap by remember(cacheKey) { mutableStateOf(TrackArtworkCache.get(cacheKey)) }

                LaunchedEffect(cacheKey, albumId) {
                    if (bitmap == null && !TrackArtworkCache.isKnownMissing(cacheKey)) {
                        // Brief cooperative pause so items flying past during fast flings cancel before hitting IO
                        if (cappedSizePx <= ARTWORK_THUMBNAIL_GRID_PX) {
                            delay(24L)
                        }
                        bitmap = TrackArtworkCache.loadEmbeddedArtwork(
                            context = context,
                            audioUri = artworkUri,
                            targetSizePx = cappedSizePx,
                            albumId = albumId
                        )
                    }
                }

                val resolvedBitmap = bitmap
                if (resolvedBitmap != null) {
                    val imageBitmap = remember(resolvedBitmap) { resolvedBitmap.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = defaultPainter,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            artworkUri != null -> {
                val imageLoader = remember(context) { SoundboxImageLoader.get(context) }
                val allowCrossfade = crossfadeEnabled && cappedSizePx > ARTWORK_THUMBNAIL_GRID_PX
                val imageRequest = remember(artworkUri, cappedSizePx, allowCrossfade) {
                    ImageRequest.Builder(context)
                        .data(artworkUri)
                        .size(cappedSizePx, cappedSizePx)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .memoryCacheKey("$artworkUri@$cappedSizePx")
                        .diskCacheKey("$artworkUri@$cappedSizePx")
                        .crossfade(allowCrossfade)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    imageLoader = imageLoader,
                    placeholder = defaultPainter,
                    error = defaultPainter,
                    fallback = defaultPainter,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                Image(
                    painter = defaultPainter,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (isPlayingOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                PlayingEqualizerBars()
            }
        }
    }
}

@Composable
fun PlayingEqualizerBars(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 = infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_1"
    )
    val bar2 = infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(340, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_2"
    )
    val bar3 = infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_3"
    )
    val barColor = MaterialTheme.colorScheme.primary

    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val bars = remember(bar1, bar2, bar3) { arrayOf(bar1, bar2, bar3) }
        for (state in bars) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(18.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        scaleY = state.value
                    }
                    .clip(EqBarShape)
                    .background(barColor)
            )
        }
    }
}

private val EqBarShape = RoundedCornerShape(2.dp)
