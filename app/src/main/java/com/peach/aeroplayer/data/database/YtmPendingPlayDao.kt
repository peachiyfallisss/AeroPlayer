package com.peach.aeroplayer.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface YtmPendingPlayDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: YtmPendingPlayEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<YtmPendingPlayEntity>)

    @Query("SELECT * FROM ytm_pending_plays ORDER BY played_at_ms ASC LIMIT :limit")
    suspend fun getPending(limit: Int = 15): List<YtmPendingPlayEntity>

    @Query("SELECT COUNT(*) FROM ytm_pending_plays")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM ytm_pending_plays")
    suspend fun pendingCount(): Int

    @Query(
        "UPDATE ytm_pending_plays SET attempts = attempts + 1, last_error = :error " +
            "WHERE id = :id"
    )
    suspend fun markAttemptFailed(id: Long, error: String?)

    @Query("DELETE FROM ytm_pending_plays WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM ytm_pending_plays")
    suspend fun clear()
}
