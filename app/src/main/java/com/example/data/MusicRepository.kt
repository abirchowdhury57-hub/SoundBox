package com.example.data

import kotlinx.coroutines.flow.Flow

class MusicRepository(private val dao: MusicDao) {

    val playlistsFlow: Flow<List<PlaylistEntity>> = dao.observePlaylists()
    val playlistTracksFlow: Flow<List<PlaylistTrackEntity>> = dao.observeAllPlaylistTracks()
    val favouriteUrisFlow: Flow<List<String>> = dao.observeFavouriteUris()
    val recentlyPlayedFlow: Flow<List<RecentlyPlayedEntity>> = dao.observeRecentlyPlayed()
    val qaChecklistFlow: Flow<List<QaCheckEntity>> = dao.observeQaChecklist()

    suspend fun createPlaylist(name: String): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Playlist name cannot be blank" }
        return dao.insertPlaylist(PlaylistEntity(name = trimmed))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            dao.renamePlaylist(playlistId, trimmed)
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackUri: String): Boolean {
        return dao.addTrackToPlaylist(playlistId, trackUri)
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackUri: String) {
        dao.removeTrackAndReindex(playlistId, trackUri)
    }

    suspend fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        dao.swapPlaylistTrackOrder(playlistId, fromIndex, toIndex)
    }

    suspend fun toggleFavourite(trackUri: String): Boolean {
        return if (dao.isFavourite(trackUri)) {
            dao.deleteFavourite(trackUri)
            false
        } else {
            dao.insertFavourite(FavouriteEntity(trackUri = trackUri))
            true
        }
    }

    suspend fun recordTrackPlayed(trackUri: String) {
        dao.recordTrackPlayed(trackUri)
    }

    suspend fun savePlaybackResumption(
        track: MusicTrack,
        positionMs: Long,
        queueUris: List<String>,
        currentIndex: Int,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ) {
        dao.savePlaybackResumption(
            PlaybackResumptionEntity(
                currentTrackUri = track.contentUri.toString(),
                currentTrackTitle = track.title,
                currentTrackArtist = track.artist,
                currentTrackAlbum = track.album,
                currentArtworkUri = track.artworkUri?.toString(),
                positionMs = positionMs.coerceAtLeast(0L),
                queueUrisCsv = queueUris.joinToString("\n"),
                currentIndex = currentIndex.coerceAtLeast(0),
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode
            )
        )
    }

    suspend fun getPlaybackResumption(): PlaybackResumptionEntity? {
        return dao.getPlaybackResumption()
    }

    suspend fun ensureQaChecklistSeeded() {
        if (dao.getQaItemCount() == 0) {
            dao.insertQaItems(defaultPhase1QaItems())
        }
    }

    suspend fun updateQaStatus(id: String, status: QaStatus) {
        dao.updateQaStatus(id, status.name)
    }

    suspend fun updateQaNotes(id: String, notes: String) {
        dao.updateQaNotes(id, notes)
    }

    suspend fun resetQaChecklist() {
        dao.resetQaChecklist()
    }

    companion object {
        fun defaultPhase1QaItems(): List<QaCheckEntity> = listOf(
            QaCheckEntity(
                id = "qa_lock_screen_5min",
                title = "Lock-screen playback (5+ minutes)",
                description = "Lock device while audio plays; verify zero stuttering, dropout, or service kill over 5 minutes.",
                category = "Background",
                sortOrder = 1
            ),
            QaCheckEntity(
                id = "qa_app_switching",
                title = "Playback while switching apps",
                description = "Open browser, settings, and camera/gallery while playing; verify uninterrupted audio.",
                category = "Background",
                sortOrder = 2
            ),
            QaCheckEntity(
                id = "qa_notification_controls",
                title = "Notification Previous / Play-Pause / Next",
                description = "Trigger all three controls from notification shade and lock screen; verify instant sync in UI.",
                category = "Notification",
                sortOrder = 3
            ),
            QaCheckEntity(
                id = "qa_screen_off_on",
                title = "Screen off and screen on transitions",
                description = "Toggle display off/on repeatedly; verify progress bar and track title stay synced without restart.",
                category = "Background",
                sortOrder = 4
            ),
            QaCheckEntity(
                id = "qa_rapid_skip",
                title = "Rapid Previous / Next stress test",
                description = "Tap Next and Previous rapidly 10+ times; confirm no crash, index desync, or frozen playback.",
                category = "Controls",
                sortOrder = 5
            ),
            QaCheckEntity(
                id = "qa_repeated_play_pause",
                title = "Repeated Play / Pause toggling",
                description = "Toggle Play/Pause rapidly from Mini Player, Full Player, and Notification without audio focus glitch.",
                category = "Controls",
                sortOrder = 6
            ),
            QaCheckEntity(
                id = "qa_mini_full_gestures",
                title = "Mini ↔ Full Player swipe & tap gestures",
                description = "Swipe up/down and tap Mini Player while playing; confirm audio never pauses or restarts.",
                category = "Gestures",
                sortOrder = 7
            ),
            QaCheckEntity(
                id = "qa_background_return",
                title = "App backgrounding & foreground return",
                description = "Press Home, wait 2 minutes, reopen app via launcher or notification; verify state matches service.",
                category = "Lifecycle",
                sortOrder = 8
            ),
            QaCheckEntity(
                id = "qa_device_restart",
                title = "Device restart & session resumption",
                description = "Reboot device, reopen Soundbox or tap media resumption; confirm last track & playlists persist.",
                category = "Persistence",
                sortOrder = 9
            ),
            QaCheckEntity(
                id = "qa_audio_focus_noisy",
                title = "Audio focus & headset unplug auto-pause",
                description = "Disconnect wired/Bluetooth headphones or play another media clip; confirm clean pause/duck behavior.",
                category = "Audio Focus",
                sortOrder = 10
            )
        )
    }
}
