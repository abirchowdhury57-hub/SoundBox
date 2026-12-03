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
import androidx.core.content.ContextCompat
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private val LEGACY_ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")

/**
 * Shared strictly-offline Coil ImageLoader with bounded LRU memory (15% heap) and disk (32 MB) caches,
 * RGB_565 bitmaps, disabled network observers, disabled crossfade for jank-free fast scrolling,
 * and bounded IO decode parallelism so flings never saturate UI frame pacing.
 */
private object SoundboxImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(4)

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: buildLoader(context.applicationContext).also { instance = it }
        }
    }

    private fun buildLoader(appContext: Context): ImageLoader {
        return ImageLoader.Builder(appContext)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "soundbox_artwork_disk_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .fetcherDispatcher(Dispatchers.IO)
            .decoderDispatcher(decodeDispatcher)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .respectCacheHeaders(false)
            .networkObserverEnabled(false)
            .build()
    }
}

/**
 * In-memory LRU + negative cache for downsampled per-track embedded audio artwork.
 * Prevents repeated MediaStore/MediaMetadataRetriever I/O during fast LazyColumn scrolling.
 */
private object TrackArtworkCache {
    private val maxCacheKb: Int = ((Runtime.getRuntime().maxMemory() / 1024L) / 16L)
        .toInt()
        .coerceIn(4 * 1024, 24 * 1024)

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
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(4)

    suspend fun loadEmbeddedArtwork(
        context: Context,
        audioUri: Uri,
        targetSizePx: Int,
        albumId: Long
    ): Bitmap? = withContext(decodeDispatcher) {
        val cacheKey = "$audioUri@$targetSizePx"
        get(cacheKey)?.let { return@withContext it }
        if (isKnownMissing(cacheKey)) return@withContext null

        val appContext = context.applicationContext
        val decoded: Bitmap? =
            loadViaContentResolverThumbnail(appContext, audioUri, targetSizePx)
                ?: loadViaMediaMetadataRetriever(appContext, audioUri, targetSizePx)
                ?: loadViaLegacyAlbumArt(appContext, albumId, targetSizePx)

        if (decoded != null) {
            put(cacheKey, decoded)
        } else {
            markMissing(cacheKey)
        }
        decoded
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
    private val colorCache = LruCache<String, Color>(128)

    fun get(key: String): Color? = colorCache.get(key)

    suspend fun resolveAmbientColor(
        context: Context,
        artworkUri: Uri?,
        albumId: Long,
        fallback: Color
    ): Color = withContext(Dispatchers.IO) {
        if (artworkUri == null) return@withContext fallback
        val key = "$artworkUri#$albumId"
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
                    decodeFileSampleBitmap(artworkUri.path, 64)
                }
                artworkUri.isAudioMediaUri() -> TrackArtworkCache.loadEmbeddedArtwork(
                    context = context,
                    audioUri = artworkUri,
                    targetSizePx = 64,
                    albumId = albumId
                )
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

        val stepX = (w / 8).coerceAtLeast(1)
        val stepY = (h / 8).coerceAtLeast(1)
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var weightSum = 0f

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val pixel = bitmap.getPixel(x, y)
                val r = android.graphics.Color.red(pixel) / 255f
                val g = android.graphics.Color.green(pixel) / 255f
                val b = android.graphics.Color.blue(pixel) / 255f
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

        // Ensure subtle visible warmth if artwork is mostly grayscale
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
    var color by remember(cacheKey, fallbackColor) {
        mutableStateOf(cacheKey?.let { ArtworkAmbientColorCache.get(it) } ?: fallbackColor)
    }

    LaunchedEffect(cacheKey, fallbackColor) {
        if (artworkUri != null) {
            color = ArtworkAmbientColorCache.resolveAmbientColor(
                context = context,
                artworkUri = artworkUri,
                albumId = albumId,
                fallback = fallbackColor
            )
        } else {
            color = fallbackColor
        }
    }

    return color
}

/**
 * Strictly offline album artwork presenter optimized for smooth LazyColumn scrolling.
 * - Resolves per-track embedded artwork via Android 10+ loadThumbnail / MediaMetadataRetriever off the main thread with LRU caching.
 * - Renders local demo track android.resource drawables synchronously with zero flicker.
 * - Memoizes Coil ImageRequest, downsamples thumbnails, and disables crossfade during list scrolling.
 */
@Composable
fun AlbumArtwork(
    artworkUri: Uri?,
    contentDescription: String = stringResource(R.string.cd_album_art),
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    isPlayingOverlay: Boolean = false,
    showBorder: Boolean = false,
    thumbnailSizePx: Int = if (cornerRadius >= 20.dp) 512 else 144,
    crossfadeEnabled: Boolean = false,
    albumId: Long = -1L
) {
    val context = LocalContext.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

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
                val cacheKey = remember(artworkUri, thumbnailSizePx) { "$artworkUri@$thumbnailSizePx" }
                var bitmap by remember(cacheKey) { mutableStateOf(TrackArtworkCache.get(cacheKey)) }

                LaunchedEffect(cacheKey, albumId) {
                    if (bitmap == null && !TrackArtworkCache.isKnownMissing(cacheKey)) {
                        bitmap = TrackArtworkCache.loadEmbeddedArtwork(
                            context = context,
                            audioUri = artworkUri,
                            targetSizePx = thumbnailSizePx,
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
                        painter = painterResource(R.drawable.img_default_artwork_1796244191836),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            artworkUri != null -> {
                val imageLoader = remember(context) { SoundboxImageLoader.get(context) }
                val imageRequest = remember(artworkUri, thumbnailSizePx, crossfadeEnabled) {
                    ImageRequest.Builder(context)
                        .data(artworkUri)
                        .size(thumbnailSizePx, thumbnailSizePx)
                        .precision(Precision.INEXACT)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .memoryCacheKey("$artworkUri@$thumbnailSizePx")
                        .diskCacheKey("$artworkUri@$thumbnailSizePx")
                        .crossfade(crossfadeEnabled)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    imageLoader = imageLoader,
                    placeholder = painterResource(R.drawable.img_default_artwork_1796244191836),
                    error = painterResource(R.drawable.img_default_artwork_1796244191836),
                    fallback = painterResource(R.drawable.img_default_artwork_1796244191836),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                Image(
                    painter = painterResource(R.drawable.img_default_artwork_1796244191836),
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
