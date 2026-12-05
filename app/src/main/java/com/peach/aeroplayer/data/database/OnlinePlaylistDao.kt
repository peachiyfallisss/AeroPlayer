package com.peach.aeroplayer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface OnlinePlaylistDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(entity: OnlinePlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylists(entities: List<OnlinePlaylistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<OnlinePlaylistItemEntity>)

    @Query("SELECT * FROM online_playlists WHERE source_type = :sourceType ORDER BY title COLLATE NOCASE ASC")
    fun observeBySourceType(sourceType: Int): Flow<List<OnlinePlaylistEntity>>

    @Query("SELECT * FROM online_playlists ORDER BY last_synced_at_ms DESC")
    fun observeAll(): Flow<List<OnlinePlaylistEntity>>

    @Query("SELECT * FROM online_playlists WHERE playlist_id = :playlistId LIMIT 1")
    suspend fun getPlaylist(playlistId: String): OnlinePlaylistEntity?

    @Query(
        "SELECT t.* FROM online_playlist_items i " +
            "INNER JOIN online_tracks t ON t.source_uri = i.source_uri " +
            "WHERE i.playlist_id = :playlistId ORDER BY i.position ASC"
    )
    fun observeTracks(playlistId: String): Flow<List<OnlineTrackEntity>>

    @Query(
        "SELECT t.* FROM online_playlist_items i " +
            "INNER JOIN online_tracks t ON t.source_uri = i.source_uri " +
            "WHERE i.playlist_id = :playlistId ORDER BY i.position ASC"
    )
    suspend fun getTracks(playlistId: String): List<OnlineTrackEntity>

    @Query(
        "SELECT source_uri FROM online_playlist_items WHERE playlist_id = :playlistId " +
            "ORDER BY position ASC"
    )
    suspend fun getItemUris(playlistId: String): List<String>

    @Query("DELETE FROM online_playlist_items WHERE playlist_id = :playlistId")
    suspend fun clearItems(playlistId: String)

    @Query("DELETE FROM online_playlists WHERE playlist_id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    /** Replaces the membership of [playlistId] in one transaction: no half-synced playlist. */
    @Transaction
    suspend fun replaceItems(playlistId: String, items: List<OnlinePlaylistItemEntity>) {
        clearItems(playlistId)
        if (items.isNotEmpty()) upsertItems(items)
    }
}
