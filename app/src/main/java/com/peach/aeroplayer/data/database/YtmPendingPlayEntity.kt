package com.peach.aeroplayer.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A YouTube Music play report waiting to be sent.
 *
 * This mirrors [ListenBrainzPendingListenEntity]: the row is the queue entry and it is deleted
 * after a successful report, so there is no status column. Metadata is snapshotted at enqueue time
 * because the local song may be edited or removed before the queue drains.
 */
@Entity(
    tableName = "ytm_pending_plays",
    indices = [
        Index(value = ["played_at_ms"]),
    ]
)
data class YtmPendingPlayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "ytm_video_id") val ytmVideoId: String,
    @ColumnInfo(name = "target_title") val targetTitle: String,
    @ColumnInfo(name = "target_artist") val targetArtist: String,
    @ColumnInfo(name = "listened_duration_ms") val listenedDurationMs: Long,
    @ColumnInfo(name = "track_duration_ms") val trackDurationMs: Long,
    @ColumnInfo(name = "played_at_ms") val playedAtMs: Long,
    @ColumnInfo(name = "attempts", defaultValue = "0") val attempts: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null
)
