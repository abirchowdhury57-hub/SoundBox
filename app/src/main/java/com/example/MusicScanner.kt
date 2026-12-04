package com.example

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.example.data.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Strictly offline MediaStore scanner for local audio files stored on the device.
 */
class MusicScanner(private val context: Context) {

    suspend fun scanDeviceMusic(): List<MusicTrack> = withContext(Dispatchers.IO) {
        queryMediaStoreAudio().distinctBy { it.contentUri.toString() }
    }

    private fun queryMediaStoreAudio(): List<MusicTrack> {
        val tracks = mutableListOf<MusicTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 10000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Track"
                    val rawArtist = cursor.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") {
                        "Unknown Artist"
                    } else rawArtist
                    val rawAlbum = cursor.getString(albumCol)
                    val album = if (rawAlbum.isNullOrBlank() || rawAlbum == "<unknown>") {
                        "Single"
                    } else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val dateAdded = cursor.getLong(dateAddedCol).coerceAtLeast(0L)

                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val (folderName, folderPath) = extractFolderInfo(rawPath, relPath)

                    val rawGenre = if (genreCol >= 0) cursor.getString(genreCol) else null
                    val genre = rawGenre?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Local Audio"

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )

                    tracks += MusicTrack(
                        id = contentUri.toString(),
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = albumId,
                        genre = genre,
                        folderName = folderName,
                        folderPath = folderPath,
                        durationMs = durationMs,
                        dateAddedSec = dateAdded,
                        contentUri = contentUri,
                        artworkUri = contentUri
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet — caller displays graceful audio permission card.
        } catch (_: Exception) {
            // Gracefully ignore malformed MediaStore provider rows on custom OEM ROMs.
        }
        return tracks
    }

    private fun extractFolderInfo(dataPath: String?, relativePath: String?): Pair<String, String> {
        val cleanRel = relativePath?.trim('/')?.takeIf { it.isNotBlank() }
        if (cleanRel != null) {
            val folder = cleanRel.substringAfterLast('/')
            return folder.ifBlank { "Music" } to cleanRel
        }
        val parent = dataPath?.let { File(it).parentFile }
        val name = parent?.name?.takeIf { it.isNotBlank() } ?: "Music"
        val path = parent?.absolutePath ?: "/Music"
        return name to path
    }
}
