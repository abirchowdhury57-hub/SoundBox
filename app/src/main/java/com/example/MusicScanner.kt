package com.example

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.DrawableRes
import com.example.data.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class MusicScanner(private val context: Context) {

    private val demoDirectory: File
        get() = File(context.filesDir, DEMO_DIR_NAME)

    suspend fun scanDeviceMusic(): List<MusicTrack> = withContext(Dispatchers.IO) {
        val deviceTracks = queryMediaStoreAudio()
        val existingDemoTracks = loadExistingDemoTracks()
        (deviceTracks + existingDemoTracks).distinctBy { it.contentUri.toString() }
    }

    fun hasDemoTracksInstalled(): Boolean {
        val dir = demoDirectory
        return dir.exists() && (dir.listFiles()?.any { it.extension.equals("wav", ignoreCase = true) } == true)
    }

    suspend fun installOfflineDemoTracks(): List<MusicTrack> = withContext(Dispatchers.IO) {
        val dir = demoDirectory
        if (!dir.exists()) {
            dir.mkdirs()
        }
        DEMO_SPECS.forEach { spec ->
            val file = File(dir, spec.fileName)
            if (!file.exists() || file.length() < 1024L) {
                synthesizeOfflineWav(file, spec)
            }
        }
        scanDeviceMusic()
    }

    suspend fun clearOfflineDemoTracks(): List<MusicTrack> = withContext(Dispatchers.IO) {
        val dir = demoDirectory
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
        scanDeviceMusic()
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
                        // Use per-track contentUri so AlbumArtwork resolves embedded artwork /
                        // Android 10+ loadThumbnail per song instead of relying solely on albumart/<albumId>.
                        artworkUri = contentUri,
                        isDemoTrack = false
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

    private fun loadExistingDemoTracks(): List<MusicTrack> {
        val dir = demoDirectory
        if (!dir.exists()) return emptyList()
        return DEMO_SPECS.mapIndexedNotNull { index, spec ->
            val file = File(dir, spec.fileName)
            if (!file.exists() || file.length() < 1024L) return@mapIndexedNotNull null
            val uri = Uri.fromFile(file)
            val demoArtworkUri = Uri.parse(
                "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${spec.artworkResId}"
            )
            MusicTrack(
                id = uri.toString(),
                title = spec.title,
                artist = spec.artist,
                album = spec.album,
                albumId = -(index + 1L),
                genre = spec.genre,
                folderName = spec.folderName,
                folderPath = "App Storage/${spec.folderName}",
                durationMs = spec.durationSeconds * 1000L,
                dateAddedSec = (file.lastModified() / 1000L) - index * 60L,
                contentUri = uri,
                artworkUri = demoArtworkUri,
                isDemoTrack = true
            )
        }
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

    private fun synthesizeOfflineWav(targetFile: File, spec: DemoTrackSpec) {
        val sampleRate = 22050
        val totalSamples = sampleRate * spec.durationSeconds
        val dataByteCount = totalSamples * 2 // 16-bit mono PCM

        BufferedOutputStream(FileOutputStream(targetFile)).use { out ->
            // Standard 44-byte RIFF/WAVE PCM header
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataByteCount)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM chunk size
                putShort(1) // PCM audio format
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(sampleRate * 2) // Byte rate
                putShort(2) // Block align
                putShort(16) // Bits per sample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataByteCount)
            }
            out.write(header.array())

            val chunkSamples = 2048
            val chunkBytes = ByteArray(chunkSamples * 2)
            val chordDurationSec = spec.durationSeconds.toDouble() / spec.chordsHz.size
            val beatPeriodSec = 60.0 / spec.bpm

            var sampleIdx = 0
            while (sampleIdx < totalSamples) {
                val count = minOf(chunkSamples, totalSamples - sampleIdx)
                for (i in 0 until count) {
                    val globalIdx = sampleIdx + i
                    val t = globalIdx.toDouble() / sampleRate
                    val chordIdx = ((t / chordDurationSec).toInt()).coerceIn(0, spec.chordsHz.lastIndex)
                    val chord = spec.chordsHz[chordIdx]

                    // Gentle beat pulse + warm harmonic pad + soft melody arpeggio
                    val beatPhase = (t % beatPeriodSec) / beatPeriodSec
                    val pulse = 0.68 + 0.32 * kotlin.math.exp(-beatPhase * 4.5)
                    val arpIdx = ((t / (beatPeriodSec / 2.0)).toInt()) % chord.size
                    val arpFreq = chord[arpIdx] * 2.0
                    val arpEnv = kotlin.math.exp(-(((t % (beatPeriodSec / 2.0)) / (beatPeriodSec / 2.0)) * 5.0))

                    var signal = 0.0
                    for (freq in chord) {
                        signal += sin(2.0 * PI * freq * t) * 0.16
                        signal += sin(2.0 * PI * (freq * 0.5) * t) * 0.08
                    }
                    signal += sin(2.0 * PI * arpFreq * t) * 0.14 * arpEnv
                    signal *= pulse

                    // Smooth fade-in and fade-out to avoid click artifacts on track skips
                    val fadeIn = (t / 0.4).coerceIn(0.0, 1.0)
                    val fadeOut = ((spec.durationSeconds - t) / 0.5).coerceIn(0.0, 1.0)
                    val sampleVal = (signal * fadeIn * fadeOut * 22000.0)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())

                    chunkBytes[i * 2] = (sampleVal and 0xFF).toByte()
                    chunkBytes[i * 2 + 1] = ((sampleVal shr 8) and 0xFF).toByte()
                }
                out.write(chunkBytes, 0, count * 2)
                sampleIdx += count
            }
        }
    }

    private data class DemoTrackSpec(
        val fileName: String,
        val title: String,
        val artist: String,
        val album: String,
        val genre: String,
        val folderName: String,
        @DrawableRes val artworkResId: Int,
        val durationSeconds: Int,
        val bpm: Double,
        val chordsHz: List<List<Double>>
    )

    companion object {
        private const val DEMO_DIR_NAME = "acdc_demo_audio"

        private val DEMO_SPECS = listOf(
            DemoTrackSpec(
                fileName = "01_high_voltage_pulse.wav",
                title = "High Voltage Pulse",
                artist = "Neon Voltage",
                album = "Midnight Amp Sessions",
                genre = "Rock",
                folderName = "Studio Sessions",
                artworkResId = R.drawable.ic_demo_art_voltage,
                durationSeconds = 20,
                bpm = 116.0,
                chordsHz = listOf(
                    listOf(220.0, 261.63, 329.63),
                    listOf(196.0, 246.94, 293.66),
                    listOf(174.61, 220.0, 261.63),
                    listOf(164.81, 207.65, 246.94)
                )
            ),
            DemoTrackSpec(
                fileName = "02_thunder_circuit.wav",
                title = "Thunder Circuit",
                artist = "Neon Voltage",
                album = "Midnight Amp Sessions",
                genre = "Rock",
                folderName = "Studio Sessions",
                artworkResId = R.drawable.ic_demo_art_thunder,
                durationSeconds = 18,
                bpm = 124.0,
                chordsHz = listOf(
                    listOf(164.81, 196.0, 246.94),
                    listOf(196.0, 246.94, 293.66),
                    listOf(220.0, 261.63, 329.63),
                    listOf(146.83, 185.0, 220.0)
                )
            ),
            DemoTrackSpec(
                fileName = "03_obsidian_horizon.wav",
                title = "Obsidian Horizon",
                artist = "Carbon Echo",
                album = "Dark Matter Acoustics",
                genre = "Ambient",
                folderName = "Late Night",
                artworkResId = R.drawable.ic_demo_art_obsidian,
                durationSeconds = 22,
                bpm = 92.0,
                chordsHz = listOf(
                    listOf(146.83, 174.61, 220.0, 261.63),
                    listOf(130.81, 164.81, 196.0, 246.94),
                    listOf(174.61, 220.0, 261.63, 329.63),
                    listOf(164.81, 196.0, 246.94, 293.66)
                )
            ),
            DemoTrackSpec(
                fileName = "04_limewire_groove.wav",
                title = "Lime Frequency",
                artist = "Pulse Drive",
                album = "Analog Telemetry",
                genre = "Electronic",
                folderName = "Synth Vault",
                artworkResId = R.drawable.ic_demo_art_lime_freq,
                durationSeconds = 19,
                bpm = 118.0,
                chordsHz = listOf(
                    listOf(261.63, 311.13, 392.0),
                    listOf(233.08, 293.66, 349.23),
                    listOf(207.65, 261.63, 311.13),
                    listOf(196.0, 246.94, 293.66)
                )
            ),
            DemoTrackSpec(
                fileName = "05_backstage_drift.wav",
                title = "Backstage Drift",
                artist = "Carbon Echo",
                album = "Dark Matter Acoustics",
                genre = "Chill",
                folderName = "Late Night",
                artworkResId = R.drawable.ic_demo_art_backstage,
                durationSeconds = 20,
                bpm = 88.0,
                chordsHz = listOf(
                    listOf(196.0, 246.94, 293.66, 369.99),
                    listOf(164.81, 196.0, 246.94, 293.66),
                    listOf(220.0, 261.63, 329.63, 392.0),
                    listOf(146.83, 185.0, 220.0, 261.63)
                )
            ),
            DemoTrackSpec(
                fileName = "06_static_overdrive.wav",
                title = "Static Overdrive",
                artist = "Pulse Drive",
                album = "Analog Telemetry",
                genre = "Electronic",
                folderName = "Synth Vault",
                artworkResId = R.drawable.ic_demo_art_overdrive,
                durationSeconds = 18,
                bpm = 128.0,
                chordsHz = listOf(
                    listOf(220.0, 277.18, 329.63),
                    listOf(185.0, 220.0, 277.18),
                    listOf(146.83, 185.0, 220.0),
                    listOf(164.81, 207.65, 246.94)
                )
            )
        )
    }
}
