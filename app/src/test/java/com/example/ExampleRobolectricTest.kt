package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.MusicRepository
import com.example.data.QaStatus
import com.example.data.formatDuration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appNameMatchesAcdcMusic() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("AC/DC Music", context.getString(R.string.app_name))
    }

    @Test
    fun durationFormattingIsAccurate() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("3:05", formatDuration(185_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    @Test
    fun offlineRoomPlaylistsFavouritesAndQaWork() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MusicRepository(db.musicDao())

            // Playlist CRUD + reorder
            val playlistId = repo.createPlaylist("Road Trip")
            assertTrue(repo.addTrackToPlaylist(playlistId, "file:///track_a.wav"))
            assertTrue(repo.addTrackToPlaylist(playlistId, "file:///track_b.wav"))
            assertFalse(repo.addTrackToPlaylist(playlistId, "file:///track_a.wav")) // duplicate ignored

            repo.moveTrackInPlaylist(playlistId, 0, 1)
            val ordered = db.musicDao().getTracksForPlaylist(playlistId).map { it.trackUri }
            assertEquals(listOf("file:///track_b.wav", "file:///track_a.wav"), ordered)

            repo.renamePlaylist(playlistId, "Late Night Drive")
            assertEquals("Late Night Drive", repo.playlistsFlow.first().first().name)

            repo.removeTrackFromPlaylist(playlistId, "file:///track_b.wav")
            assertEquals(listOf("file:///track_a.wav"), db.musicDao().getTracksForPlaylist(playlistId).map { it.trackUri })

            repo.deletePlaylist(playlistId)
            assertTrue(repo.playlistsFlow.first().isEmpty())

            // Favourites toggle
            assertTrue(repo.toggleFavourite("file:///track_a.wav"))
            assertFalse(repo.toggleFavourite("file:///track_a.wav"))

            // QA checklist seeding & status update
            repo.ensureQaChecklistSeeded()
            val qaItems = repo.qaChecklistFlow.first()
            assertEquals(10, qaItems.size)
            repo.updateQaStatus(qaItems.first().id, QaStatus.PASSED)
            assertEquals(QaStatus.PASSED.name, repo.qaChecklistFlow.first().first().status)
        } finally {
            db.close()
        }
    }
}
