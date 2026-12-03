package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Manages user-selected local cover images stored strictly inside app-private storage.
 * Zero network calls, zero broad storage permissions required (uses Android Photo Picker URI).
 */
class CustomCoverManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val coversDir: File
        get() = File(appContext.filesDir, COVERS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun loadCoverOverrides(): Map<String, Uri> {
        val result = LinkedHashMap<String, Uri>()
        prefs.all.forEach { (key, value) ->
            val path = value as? String ?: return@forEach
            val file = File(path)
            if (file.exists() && file.length() > 0L) {
                result[key] = Uri.fromFile(file)
            }
        }
        return result
    }

    suspend fun saveCustomCover(
        pickedImageUri: Uri,
        targetTrack: MusicTrack,
        applyToAlbum: Boolean = true
    ): Uri? = withContext(Dispatchers.IO) {
        val decoded = decodeDownsampledBitmap(pickedImageUri, MAX_COVER_PX) ?: return@withContext null
        val outFile = File(coversDir, "cover_${System.currentTimeMillis()}.jpg")
        val saved = runCatching {
            FileOutputStream(outFile).use { stream ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            }
        }.getOrDefault(false)
        decoded.recycle()
        if (!saved || !outFile.exists() || outFile.length() == 0L) {
            runCatching { outFile.delete() }
            return@withContext null
        }

        val trackKey = trackKey(targetTrack)
        val albumKey = albumKeyIfSpecific(targetTrack)
        val editor = prefs.edit()

        val previousPaths = mutableSetOf<String>()
        prefs.getString(trackKey, null)?.let { previousPaths += it }
        editor.putString(trackKey, outFile.absolutePath)

        if (applyToAlbum && albumKey != null) {
            prefs.getString(albumKey, null)?.let { previousPaths += it }
            editor.putString(albumKey, outFile.absolutePath)
        }
        editor.apply()

        // Clean up orphaned old cover files safely
        val stillReferenced = prefs.all.values.filterIsInstance<String>().toSet()
        previousPaths.forEach { oldPath ->
            if (oldPath != outFile.absolutePath && oldPath !in stillReferenced) {
                runCatching { File(oldPath).delete() }
            }
        }

        Uri.fromFile(outFile)
    }

    suspend fun clearCustomCover(
        targetTrack: MusicTrack,
        clearAlbum: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val trackKey = trackKey(targetTrack)
        val albumKey = albumKeyIfSpecific(targetTrack)
        val editor = prefs.edit()
        val removedPaths = mutableSetOf<String>()
        var changed = false

        prefs.getString(trackKey, null)?.let {
            removedPaths += it
            editor.remove(trackKey)
            changed = true
        }
        if (clearAlbum && albumKey != null) {
            prefs.getString(albumKey, null)?.let {
                removedPaths += it
                editor.remove(albumKey)
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            val stillReferenced = prefs.all.values.filterIsInstance<String>().toSet()
            removedPaths.forEach { oldPath ->
                if (oldPath !in stillReferenced) {
                    runCatching { File(oldPath).delete() }
                }
            }
        }
        changed
    }

    private fun decodeDownsampledBitmap(uri: Uri, maxDimPx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return@runCatching null

            var sampleSize = 1
            while ((rawW / (sampleSize * 2)) >= maxDimPx || (rawH / (sampleSize * 2)) >= maxDimPx) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@runCatching null

            val maxSide = maxOf(bitmap.width, bitmap.height)
            if (maxSide > maxDimPx) {
                val scale = maxDimPx.toFloat() / maxSide.toFloat()
                val scaledW = (bitmap.width * scale).toInt().coerceAtLeast(1)
                val scaledH = (bitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
                if (scaled !== bitmap) bitmap.recycle()
                scaled
            } else {
                bitmap
            }
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "soundbox_custom_covers"
        private const val COVERS_DIR_NAME = "custom_covers"
        private const val MAX_COVER_PX = 720

        fun trackKey(track: MusicTrack): String = "track:${track.contentUri}"

        fun albumKeyIfSpecific(track: MusicTrack): String? {
            val normalized = track.album.trim().lowercase()
            if (normalized.isBlank() || normalized == "single" || normalized == "unknown album") {
                return null
            }
            return "album:$normalized"
        }

        fun resolveArtworkUri(track: MusicTrack, overrides: Map<String, Uri>): Uri? {
            overrides[trackKey(track)]?.let { return it }
            albumKeyIfSpecific(track)?.let { key ->
                overrides[key]?.let { return it }
            }
            return track.artworkUri
        }

        fun hasCustomCover(track: MusicTrack, overrides: Map<String, Uri>): Boolean {
            if (trackKey(track) in overrides) return true
            val albumKey = albumKeyIfSpecific(track)
            return albumKey != null && albumKey in overrides
        }
    }
}
