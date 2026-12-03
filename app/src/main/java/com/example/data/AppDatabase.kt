package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId"), Index(value = ["playlistId", "trackUri"], unique = true)]
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val trackUri: String,
    val position: Int
)

@Entity(tableName = "favourites")
data class FavouriteEntity(
    @PrimaryKey val trackUri: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recently_played")
data class RecentlyPlayedEntity(
    @PrimaryKey val trackUri: String,
    val playedAt: Long = System.currentTimeMillis(),
    val playCount: Int = 1
)

@Entity(tableName = "playback_resumption")
data class PlaybackResumptionEntity(
    @PrimaryKey val id: Int = 1,
    val currentTrackUri: String,
    val currentTrackTitle: String,
    val currentTrackArtist: String,
    val currentTrackAlbum: String,
    val currentArtworkUri: String?,
    val positionMs: Long,
    val queueUrisCsv: String,
    val currentIndex: Int,
    val shuffleEnabled: Boolean,
    val repeatMode: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "qa_checklist")
data class QaCheckEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val category: String,
    val sortOrder: Int,
    val status: String = QaStatus.UNTESTED.name,
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface MusicDao {

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTracksForPlaylist(playlistId: Long): List<PlaylistTrackEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrack(entry: PlaylistTrackEntity): Long

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackUri = :trackUri")
    suspend fun deleteTrackFromPlaylist(playlistId: Long, trackUri: String)

    @Query("UPDATE playlist_tracks SET position = :position WHERE id = :entryId")
    suspend fun updateTrackPosition(entryId: Long, position: Int)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: Long): Int

    @Transaction
    suspend fun addTrackToPlaylist(playlistId: Long, trackUri: String): Boolean {
        val nextPos = getMaxPlaylistPosition(playlistId) + 1
        val inserted = insertPlaylistTrack(
            PlaylistTrackEntity(playlistId = playlistId, trackUri = trackUri, position = nextPos)
        )
        if (inserted != -1L) {
            touchPlaylist(playlistId)
            return true
        }
        return false
    }

    @Transaction
    suspend fun removeTrackAndReindex(playlistId: Long, trackUri: String) {
        deleteTrackFromPlaylist(playlistId, trackUri)
        val remaining = getTracksForPlaylist(playlistId)
        remaining.forEachIndexed { index, entry ->
            if (entry.position != index) {
                updateTrackPosition(entry.id, index)
            }
        }
        touchPlaylist(playlistId)
    }

    @Transaction
    suspend fun swapPlaylistTrackOrder(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val tracks = getTracksForPlaylist(playlistId)
        if (fromIndex !in tracks.indices || toIndex !in tracks.indices || fromIndex == toIndex) return
        val mutable = tracks.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        mutable.forEachIndexed { index, entry ->
            updateTrackPosition(entry.id, index)
        }
        touchPlaylist(playlistId)
    }

    // Favourites
    @Query("SELECT trackUri FROM favourites ORDER BY addedAt DESC")
    fun observeFavouriteUris(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM favourites WHERE trackUri = :trackUri)")
    suspend fun isFavourite(trackUri: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavourite(entity: FavouriteEntity)

    @Query("DELETE FROM favourites WHERE trackUri = :trackUri")
    suspend fun deleteFavourite(trackUri: String)

    // Recently Played
    @Query("SELECT * FROM recently_played ORDER BY playedAt DESC LIMIT 30")
    fun observeRecentlyPlayed(): Flow<List<RecentlyPlayedEntity>>

    @Query("SELECT * FROM recently_played WHERE trackUri = :trackUri LIMIT 1")
    suspend fun getRecentlyPlayed(trackUri: String): RecentlyPlayedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentlyPlayed(entity: RecentlyPlayedEntity)

    @Transaction
    suspend fun recordTrackPlayed(trackUri: String) {
        val existing = getRecentlyPlayed(trackUri)
        val nextCount = (existing?.playCount ?: 0) + 1
        upsertRecentlyPlayed(
            RecentlyPlayedEntity(
                trackUri = trackUri,
                playedAt = System.currentTimeMillis(),
                playCount = nextCount
            )
        )
    }

    // Playback Resumption (for Android 12+ restart / media button resumption)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePlaybackResumption(entity: PlaybackResumptionEntity)

    @Query("SELECT * FROM playback_resumption WHERE id = 1 LIMIT 1")
    suspend fun getPlaybackResumption(): PlaybackResumptionEntity?

    // Phase 1 Stability & Background QA Checklist
    @Query("SELECT * FROM qa_checklist ORDER BY sortOrder ASC")
    fun observeQaChecklist(): Flow<List<QaCheckEntity>>

    @Query("SELECT COUNT(*) FROM qa_checklist")
    suspend fun getQaItemCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQaItems(items: List<QaCheckEntity>)

    @Query("UPDATE qa_checklist SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateQaStatus(id: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE qa_checklist SET notes = :notes, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateQaNotes(id: String, notes: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE qa_checklist SET status = 'UNTESTED', notes = '', updatedAt = :updatedAt")
    suspend fun resetQaChecklist(updatedAt: Long = System.currentTimeMillis())
}

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        FavouriteEntity::class,
        RecentlyPlayedEntity::class,
        PlaybackResumptionEntity::class,
        QaCheckEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "acdc_music_offline.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
