package com.peach.aeroplayer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackSegmentDao {
    @Query("SELECT * FROM track_segments ORDER BY parent_source_uri, start_ms")
    fun observeAll(): Flow<List<TrackSegmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackSegmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TrackSegmentEntity>)

    @Query("SELECT * FROM track_segments WHERE segment_id = :segmentId LIMIT 1")
    suspend fun getBySegmentId(segmentId: String): TrackSegmentEntity?

    @Query("SELECT * FROM track_segments WHERE segment_id = :segmentId LIMIT 1")
    fun observeBySegmentId(segmentId: String): Flow<TrackSegmentEntity?>

    @Query("SELECT * FROM track_segments WHERE clip_song_id = :clipSongId LIMIT 1")
    suspend fun getByClipSongId(clipSongId: Long): TrackSegmentEntity?

    @Query(
        "SELECT * FROM track_segments WHERE parent_source_uri = :parentSourceUri " +
            "ORDER BY start_ms ASC"
    )
    fun observeByParentUri(parentSourceUri: String): Flow<List<TrackSegmentEntity>>

    @Query(
        "SELECT * FROM track_segments WHERE parent_source_uri = :parentSourceUri " +
            "ORDER BY start_ms ASC"
    )
    suspend fun getByParentUri(parentSourceUri: String): List<TrackSegmentEntity>

    @Query(
        "SELECT * FROM track_segments WHERE parent_source_uri = :parentSourceUri " +
            "AND start_ms < :positionMs AND end_ms > :positionMs ORDER BY start_ms ASC LIMIT 1"
    )
    suspend fun getSegmentAtPosition(parentSourceUri: String, positionMs: Long): TrackSegmentEntity?

    @Query(
        "SELECT * FROM track_segments WHERE parent_source_uri = :parentSourceUri " +
            "AND start_ms < :endMs AND end_ms > :startMs ORDER BY start_ms ASC"
    )
    suspend fun getOverlapping(
        parentSourceUri: String,
        startMs: Long,
        endMs: Long
    ): List<TrackSegmentEntity>

    @Query("UPDATE track_segments SET trimmed_local_path = :path WHERE segment_id = :segmentId")
    suspend fun updateTrimmedLocalPath(segmentId: String, path: String?)

    @Query("UPDATE track_segments SET saved_as_standalone_clip = :saved WHERE segment_id = :segmentId")
    suspend fun updateSavedAsStandaloneClip(segmentId: String, saved: Boolean)

    @Query("DELETE FROM track_segments WHERE segment_id = :segmentId")
    suspend fun deleteBySegmentId(segmentId: String)
}
