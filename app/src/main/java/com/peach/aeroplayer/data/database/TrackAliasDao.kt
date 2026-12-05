package com.peach.aeroplayer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackAliasDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackAliasEntity)

    @Query("SELECT * FROM track_aliases WHERE source_key = :sourceKey LIMIT 1")
    suspend fun getBySourceKey(sourceKey: String): TrackAliasEntity?

    @Query("SELECT * FROM track_aliases WHERE source_key = :sourceKey LIMIT 1")
    fun observeBySourceKey(sourceKey: String): Flow<TrackAliasEntity?>

    @Query("SELECT * FROM track_aliases WHERE target_ytm_video_id = :videoId")
    suspend fun getByTargetVideoId(videoId: String): List<TrackAliasEntity>

    @Query("SELECT COUNT(*) FROM track_aliases WHERE target_ytm_video_id = :videoId")
    suspend fun countByTargetVideoId(videoId: String): Int

    @Query("SELECT * FROM track_aliases ORDER BY created_at_ms DESC")
    fun observeAll(): Flow<List<TrackAliasEntity>>

    @Query("DELETE FROM track_aliases WHERE source_key = :sourceKey")
    suspend fun deleteBySourceKey(sourceKey: String)
}
