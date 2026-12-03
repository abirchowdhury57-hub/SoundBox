package com.example.data

import android.net.Uri
import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val genre: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val contentUri: Uri,
    val artworkUri: Uri?,
    val isDemoTrack: Boolean = false
)

@Immutable
data class AlbumGroup(
    val albumName: String,
    val artistName: String,
    val artworkUri: Uri?,
    val tracks: List<MusicTrack>,
    val trackCountLabel: String = formatTrackCount(tracks.size),
    val subtitle: String = "$artistName | $trackCountLabel",
    val dotSubtitle: String = "$artistName • $trackCountLabel",
    val firstAlbumId: Long = tracks.firstOrNull()?.albumId ?: -1L
)

@Immutable
data class ArtistGroup(
    val artistName: String,
    val artworkUri: Uri?,
    val albumCount: Int,
    val tracks: List<MusicTrack>,
    val trackCountLabel: String = formatTrackCount(tracks.size),
    val subtitle: String = "${formatCount(albumCount, "album")} | $trackCountLabel",
    val dotSubtitle: String = "${formatCount(albumCount, "album")} • ${formatCount(tracks.size, "song")}",
    val firstAlbumId: Long = tracks.firstOrNull()?.albumId ?: -1L
)

@Immutable
data class GenreGroup(
    val genreName: String,
    val tracks: List<MusicTrack>,
    val trackCountLabel: String = formatTrackCount(tracks.size),
    val songCountLabel: String = formatCount(tracks.size, "song"),
    val firstArtworkUri: Uri? = tracks.firstOrNull()?.artworkUri,
    val firstAlbumId: Long = tracks.firstOrNull()?.albumId ?: -1L
)

@Immutable
data class FolderGroup(
    val folderName: String,
    val folderPath: String,
    val tracks: List<MusicTrack>,
    val trackCountLabel: String = formatTrackCount(tracks.size),
    val subtitle: String = "$folderPath | $trackCountLabel",
    val dotSubtitle: String = "$folderPath • ${formatCount(tracks.size, "file")}"
)

@Immutable
data class PlaylistUiModel(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val tracks: List<MusicTrack>,
    val trackCountLabel: String = formatTrackCount(tracks.size),
    val firstArtworkUri: Uri? = tracks.firstOrNull()?.artworkUri,
    val firstAlbumId: Long = tracks.firstOrNull()?.albumId ?: -1L
)

fun formatTrackCount(count: Int): String = formatCount(count, "track")

private fun formatCount(count: Int, singular: String): String =
    if (count == 1) "1 $singular" else "$count ${singular}s"

enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders"),
    FAVOURITES("Favourites")
}

enum class LibrarySortOrder(val label: String) {
    TITLE_ASC("Title (A–Z)"),
    ARTIST_ASC("Artist (A–Z)"),
    DATE_ADDED_DESC("Recently Added"),
    DURATION_DESC("Longest First")
}

enum class QaStatus(val label: String) {
    UNTESTED("Untested"),
    PASSED("Passed"),
    FAILED("Failed")
}

fun formatDuration(durationMs: Long): String {
    val safeMs = durationMs.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val secStr = if (seconds < 10L) "0$seconds" else seconds.toString()
    return if (hours > 0L) {
        val minStr = if (minutes < 10L) "0$minutes" else minutes.toString()
        "$hours:$minStr:$secStr"
    } else {
        "$minutes:$secStr"
    }
}
