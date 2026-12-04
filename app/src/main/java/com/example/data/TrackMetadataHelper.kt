package com.example.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Immutable
data class TrackFileDetails(
    val format: String,
    val fileSizeLabel: String,
    val filePath: String,
    val bitrateLabel: String? = null,
    val genre: String? = null
)

/**
 * Offline normalizer for MediaStore and embedded ID3/Vorbis/MP4 genre metadata.
 * Translates ID3v1/Winamp numeric codes (e.g. "(13)", "17", "(17)Rock", "(RX)") into clean
 * human-readable genre names and filters out empty or placeholder values.
 */
object GenreNormalizer {
    const val UNKNOWN_GENRE = "Unknown Genre"

    private val id3v1Genres = arrayOf(
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop",
        "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap",
        "Reggae", "Rock", "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks",
        "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance",
        "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
        "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock",
        "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream",
        "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
        "Native US", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi",
        "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
        "Folk", "Folk-Rock", "National Folk", "Swing", "Fast Fusion", "Bebop", "Latin", "Revival",
        "Celtic", "Bluegrass", "Avantgarde", "Gothic Rock", "Progressive Rock", "Psychedelic Rock", "Symphonic Rock", "Slow Rock",
        "Big Band", "Chorus", "Easy Listening", "Acoustic", "Humour", "Speech", "Chanson", "Opera",
        "Chamber Music", "Sonata", "Symphony", "Booty Bass", "Primus", "Porn Groove", "Satire", "Slow Jam",
        "Club", "Tango", "Samba", "Folklore", "Ballad", "Power Ballad", "Rhythmic Soul", "Freestyle",
        "Duet", "Punk Rock", "Drum Solo", "A Cappella", "Euro-House", "Dance Hall", "Goa", "Drum & Bass",
        "Club-House", "Hardcore", "Terror", "Indie", "BritPop", "Afro-Punk", "Polsk Punk", "Beat",
        "Christian Gangsta Rap", "Heavy Metal", "Black Metal", "Crossover", "Contemporary Christian", "Christian Rock", "Merengue", "Salsa",
        "Thrash Metal", "Anime", "JPop", "Synthpop", "Abstract", "Art Rock", "Baroque", "Bhangra",
        "Big Beat", "Breakbeat", "Chillout", "Downtempo", "Dub", "EBM", "Eclectic", "Electro",
        "Electroclash", "Emo", "Experimental", "Garage", "Global", "IDM", "Illbient", "Industro-Goth",
        "Jam Band", "Krautrock", "Leftfield", "Lounge", "Math Rock", "New Romantic", "Nu-Breakz", "Post-Punk",
        "Post-Rock", "Psytrance", "Shoegaze", "Space Rock", "Trop Rock", "World Music", "Neoclassical", "Audiobook",
        "Audio Theatre", "Neue Deutsche Welle", "Podcast", "Indie Rock", "G-Funk", "Dubstep", "Garage Rock", "Psybient"
    )

    private val parenCodeRegex = Regex("^\\(([^)]+)\\)(.*)$")

    fun normalize(raw: String?): String? {
        val cleaned = raw
            ?.replace('\u0000', ' ')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        val lower = cleaned.lowercase(Locale.US)
        if (lower == "<unknown>" ||
            lower == "unknown" ||
            lower == "unknown genre" ||
            lower == "local audio" ||
            lower == "none" ||
            lower == "null" ||
            lower == "n/a"
        ) {
            return null
        }

        // Pure numeric ID3v1 code (e.g. "13" -> "Pop", "17" -> "Rock")
        cleaned.toIntOrNull()?.let { code ->
            return id3v1Genres.getOrNull(code)
        }

        // Parenthesized ID3v2/v1 code (e.g. "(13)", "(17)Rock", "(13)(17)", "(RX)", "(CR)")
        val match = parenCodeRegex.matchEntire(cleaned)
        if (match != null) {
            val token = match.groupValues[1].trim()
            val remainder = match.groupValues[2].trim()

            // If a human-readable refinement follows (e.g. "(17)Hard Rock"), prefer it
            if (remainder.isNotEmpty() && !remainder.startsWith("(")) {
                normalize(remainder)?.let { return it }
            }

            when (token.uppercase(Locale.US)) {
                "RX" -> return "Remix"
                "CR" -> return "Cover"
                else -> token.toIntOrNull()?.let { code ->
                    id3v1Genres.getOrNull(code)?.let { return it }
                }
            }

            if (remainder.isNotEmpty()) {
                normalize(remainder)?.let { return it }
            }
            return null
        }

        return cleaned
    }

    fun normalizeOrUnknown(raw: String?): String = normalize(raw) ?: UNKNOWN_GENRE
}

enum class SetAsType(val label: String, val subtitle: String, val ringtoneType: Int) {
    RINGTONE(
        label = "Phone ringtone",
        subtitle = "Set as default incoming call ringtone",
        ringtoneType = RingtoneManager.TYPE_RINGTONE
    ),
    ALARM(
        label = "Alarm tone",
        subtitle = "Set as default system alarm sound",
        ringtoneType = RingtoneManager.TYPE_ALARM
    ),
    NOTIFICATION(
        label = "Notification sound",
        subtitle = "Set as default notification alert",
        ringtoneType = RingtoneManager.TYPE_NOTIFICATION
    )
}

sealed class SetAsResult {
    data class Success(val message: String) : SetAsResult()
    data object NeedsWriteSettingsPermission : SetAsResult()
    data class FallbackRequired(val message: String) : SetAsResult()
}

object TrackMetadataHelper {

    suspend fun loadTrackFileDetails(context: Context, track: MusicTrack): TrackFileDetails =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val uri = track.contentUri

            var mimeType: String? = null
            var sizeBytes = -1L
            var displayName: String? = null
            var rawPath: String? = null
            var relativePath: String? = null

            when (uri.scheme) {
                ContentResolver.SCHEME_FILE -> {
                    val file = uri.path?.let { File(it) }
                    if (file != null && file.exists()) {
                        sizeBytes = file.length()
                        rawPath = file.absolutePath
                        displayName = file.name
                    }
                }
                ContentResolver.SCHEME_CONTENT -> {
                    runCatching {
                        val projection = buildList {
                            add(OpenableColumns.DISPLAY_NAME)
                            add(OpenableColumns.SIZE)
                            add(MediaStore.Audio.Media.MIME_TYPE)
                            add(MediaStore.Audio.Media.DATA)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                add(MediaStore.Audio.Media.RELATIVE_PATH)
                            }
                        }.toTypedArray()
                        appContext.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                val mimeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                                val dataIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                                } else -1

                                if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                                if (mimeIdx >= 0) mimeType = cursor.getString(mimeIdx)
                                if (dataIdx >= 0) rawPath = cursor.getString(dataIdx)
                                if (relIdx >= 0) relativePath = cursor.getString(relIdx)
                            }
                        }
                    }
                    if (mimeType.isNullOrBlank()) {
                        mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
                    }
                }
            }

            var bitrateLabel: String? = null
            var embeddedGenre: String? = null
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(appContext, uri)
                if (mimeType.isNullOrBlank()) {
                    mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                }
                val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                if (bitrateBps != null && bitrateBps > 0L) {
                    bitrateLabel = "${bitrateBps / 1000L} kbps"
                }
                embeddedGenre = GenreNormalizer.normalize(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                )
            }
            runCatching { retriever.release() }

            val resolvedPath = when {
                !rawPath.isNullOrBlank() -> rawPath!!
                !relativePath.isNullOrBlank() && !displayName.isNullOrBlank() ->
                    "/${relativePath!!.trim('/')}/$displayName"
                !displayName.isNullOrBlank() -> "${track.folderPath.trimEnd('/')}/$displayName"
                else -> track.folderPath
            }

            val resolvedFormat = resolveAudioFormatLabel(
                mimeType = mimeType,
                fileNameOrPath = displayName ?: resolvedPath
            )

            val resolvedGenre = embeddedGenre ?: GenreNormalizer.normalize(track.genre)

            TrackFileDetails(
                format = resolvedFormat,
                fileSizeLabel = formatFileSize(sizeBytes),
                filePath = resolvedPath,
                bitrateLabel = bitrateLabel,
                genre = resolvedGenre
            )
        }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun resolveAudioFormatLabel(
        mimeType: String?,
        fileNameOrPath: String?
    ): String {
        val ext = fileNameOrPath
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.uppercase(Locale.US)
            ?.takeIf { it.length in 2..5 }
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            mime.contains("mpeg") || ext == "MP3" -> "MP3"
            mime.contains("flac") || ext == "FLAC" -> "FLAC"
            mime.contains("wav") || mime.contains("x-wav") || ext == "WAV" -> "WAV (PCM)"
            mime.contains("mp4") || mime.contains("aac") || ext == "M4A" || ext == "AAC" -> "AAC / M4A"
            mime.contains("ogg") || mime.contains("vorbis") || ext == "OGG" -> "OGG"
            mime.contains("opus") || ext == "OPUS" -> "OPUS"
            ext != null -> ext
            else -> "Local Audio"
        }
    }

    /**
     * Offline "Set as" ringtone / alarm / notification handler with graceful Android permission
     * and OEM fallback support.
     */
    suspend fun setTrackAsSystemSound(
        context: Context,
        track: MusicTrack,
        type: SetAsType
    ): SetAsResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(appContext)) {
            return@withContext SetAsResult.NeedsWriteSettingsPermission
        }

        val targetUri: Uri? = when (track.contentUri.scheme) {
            ContentResolver.SCHEME_CONTENT -> track.contentUri
            ContentResolver.SCHEME_FILE -> exportLocalFileToMediaStore(appContext, track, type)
            else -> null
        }

        if (targetUri == null) {
            return@withContext SetAsResult.FallbackRequired(
                "Could not prepare this local audio track for system sounds. You can pick it manually in Sound settings."
            )
        }

        val applied = runCatching {
            RingtoneManager.setActualDefaultRingtoneUri(appContext, type.ringtoneType, targetUri)
        }
        if (applied.isSuccess) {
            SetAsResult.Success("\"${track.title}\" set as ${type.label.lowercase(Locale.US)}")
        } else {
            SetAsResult.FallbackRequired(
                "Your device restricted direct ringtone changes. Open Sound settings to assign it manually."
            )
        }
    }

    private fun exportLocalFileToMediaStore(
        context: Context,
        track: MusicTrack,
        type: SetAsType
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val sourceFile = track.contentUri.path?.let { File(it) } ?: return null
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null

        val targetDir = when (type) {
            SetAsType.RINGTONE -> Environment.DIRECTORY_RINGTONES
            SetAsType.ALARM -> Environment.DIRECTORY_ALARMS
            SetAsType.NOTIFICATION -> Environment.DIRECTORY_NOTIFICATIONS
        }
        val safeName = track.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").take(40).ifBlank { "soundbox_tone" }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${safeName}.wav")
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/wav")
            put(MediaStore.MediaColumns.RELATIVE_PATH, targetDir)
            put(MediaStore.Audio.Media.TITLE, track.title)
            put(MediaStore.Audio.Media.ARTIST, track.artist)
            put(MediaStore.Audio.Media.IS_RINGTONE, type == SetAsType.RINGTONE)
            put(MediaStore.Audio.Media.IS_ALARM, type == SetAsType.ALARM)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, type == SetAsType.NOTIFICATION)
            put(MediaStore.Audio.Media.IS_MUSIC, false)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val insertedUri = runCatching {
            resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null

        return runCatching {
            resolver.openOutputStream(insertedUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            val doneValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(insertedUri, doneValues, null, null)
            insertedUri
        }.getOrElse {
            runCatching { resolver.delete(insertedUri, null, null) }
            null
        }
    }
}
