package com.example

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import com.example.data.GenreNormalizer
import com.example.data.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Strictly offline MediaStore scanner for local audio files stored on the device.
 * Resolves real track genres via MediaStore.Audio.Media.GENRE (API 30+),
 * MediaStore.Audio.Genres.Members mapping, and an off-main-thread MediaMetadataRetriever fallback.
 */
class MusicScanner(private val context: Context) {

    private val embeddedGenreCache = ConcurrentHashMap<String, String>()

    suspend fun scanDeviceMusic(): List<MusicTrack> = withContext(Dispatchers.IO) {
        queryMediaStoreAudio().distinctBy { it.contentUri.toString() }
    }

    /**
     * Reads embedded METADATA_KEY_GENRE via MediaMetadataRetriever on Dispatchers.IO for any
     * tracks whose MediaStore rows did not include a genre. Results are cached in memory so
     * subsequent rescans stay instant.
     */
    suspend fun enrichMissingGenres(tracks: List<MusicTrack>): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            val missing = tracks.filter {
                it.genre == GenreNormalizer.UNKNOWN_GENRE && !embeddedGenreCache.containsKey(it.id)
            }
            if (missing.isEmpty()) return@withContext tracks

            var changed = false
            val appCtx = context.applicationContext
            for (track in missing) {
                val extracted = extractEmbeddedGenre(appCtx, track)
                val resolved = extracted ?: GenreNormalizer.UNKNOWN_GENRE
                embeddedGenreCache[track.id] = resolved
                if (resolved != GenreNormalizer.UNKNOWN_GENRE) {
                    changed = true
                }
            }
            if (!changed) return@withContext tracks

            tracks.map { track ->
                if (track.genre == GenreNormalizer.UNKNOWN_GENRE) {
                    val cached = embeddedGenreCache[track.id]
                    if (cached != null && cached != GenreNormalizer.UNKNOWN_GENRE) {
                        track.copy(genre = cached)
                    } else {
                        track
                    }
                } else {
                    track
                }
            }
        }

    private fun extractEmbeddedGenre(appContext: Context, track: MusicTrack): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, track.contentUri)
            GenreNormalizer.normalize(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Builds a map of MediaStore audio _ID -> normalized genre name from MediaStore.Audio.Genres.
     * Works across all Android versions including devices where Media.GENRE is blank or unsupported.
     */
    private fun queryMediaStoreGenresMap(): Map<Long, String> {
        val result = HashMap<Long, String>()
        val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
        val genreProjection = arrayOf(
            MediaStore.Audio.Genres._ID,
            MediaStore.Audio.Genres.NAME
        )
        runCatching {
            context.contentResolver.query(
                genresUri,
                genreProjection,
                null,
                null,
                null
            )?.use { genresCursor ->
                val genreIdCol = genresCursor.getColumnIndex(MediaStore.Audio.Genres._ID)
                val genreNameCol = genresCursor.getColumnIndex(MediaStore.Audio.Genres.NAME)
                if (genreIdCol < 0 || genreNameCol < 0) return@use

                val memberProjection = arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID)
                while (genresCursor.moveToNext()) {
                    val genreId = genresCursor.getLong(genreIdCol)
                    val normalizedName = GenreNormalizer.normalize(genresCursor.getString(genreNameCol))
                        ?: continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    runCatching {
                        context.contentResolver.query(
                            membersUri,
                            memberProjection,
                            null,
                            null,
                            null
                        )?.use { membersCursor ->
                            val audioIdCol = membersCursor.getColumnIndex(MediaStore.Audio.Genres.Members.AUDIO_ID)
                            if (audioIdCol < 0) return@use
                            while (membersCursor.moveToNext()) {
                                val audioId = membersCursor.getLong(audioIdCol)
                                if (audioId > 0L && !result.containsKey(audioId)) {
                                    result[audioId] = normalizedName
                                }
                            }
                        }
                    }
                }
            }
        }
        return result
    }

    private fun queryMediaStoreAudio(): List<MusicTrack> {
        val tracks = mutableListOf<MusicTrack>()
        val genresByAudioId = queryMediaStoreGenresMap()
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

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    val idStr = contentUri.toString()

                    val rawMediaGenre = if (genreCol >= 0) cursor.getString(genreCol) else null
                    val genre = GenreNormalizer.normalize(rawMediaGenre)
                        ?: genresByAudioId[mediaId]
                        ?: embeddedGenreCache[idStr]?.takeIf { it != GenreNormalizer.UNKNOWN_GENRE }
                        ?: GenreNormalizer.UNKNOWN_GENRE

                    tracks += MusicTrack(
                        id = idStr,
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
