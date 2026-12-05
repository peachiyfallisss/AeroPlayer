package com.peach.aeroplayer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OnlineTrackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OnlineTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<OnlineTrackEntity>)

    @Query("SELECT * FROM online_tracks WHERE source_uri = :sourceUri LIMIT 1")
    suspend fun getBySourceUri(sourceUri: String): OnlineTrackEntity?

    @Query("SELECT * FROM online_tracks WHERE source_uri = :sourceUri LIMIT 1")
    fun observeBySourceUri(sourceUri: String): Flow<OnlineTrackEntity?>

    @Query("SELECT * FROM online_tracks WHERE song_id = :songId LIMIT 1")
    suspend fun getBySongId(songId: Long): OnlineTrackEntity?

    @Query("SELECT * FROM online_tracks WHERE source_type = :sourceType ORDER BY added_at_ms DESC")
    fun observeBySourceType(sourceType: Int): Flow<List<OnlineTrackEntity>>

    @Query(
        "SELECT * FROM online_tracks WHERE title LIKE '%' || :query || '%' " +
            "OR artist LIKE '%' || :query || '%' ORDER BY added_at_ms DESC LIMIT :limit"
    )
    suspend fun search(query: String, limit: Int = 50): List<OnlineTrackEntity>

    @Query("SELECT * FROM online_tracks WHERE external_id = :externalId")
    suspend fun getByExternalId(externalId: String): List<OnlineTrackEntity>

    @Query("UPDATE online_tracks SET preferred_mode = :mode WHERE source_uri = :sourceUri")
    suspend fun updatePreferredMode(sourceUri: String, mode: String)

    @Query("UPDATE online_tracks SET video_local_path = :localPath WHERE source_uri = :sourceUri")
    suspend fun updateVideoLocalPath(sourceUri: String, localPath: String?)

    @Query("DELETE FROM online_tracks WHERE source_uri = :sourceUri")
    suspend fun deleteBySourceUri(sourceUri: String)
}
