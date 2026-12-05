package com.peach.aeroplayer.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Links a playable item that is *not* a YouTube Music studio track to the studio track it
 * represents.
 *
 * [sourceKey] is either a content URI (`bilibili://…`, a local `content://…`) or
 * `clip://<segmentId>` for a concert timestamp. The target is always a YouTube Music video id,
 * because that is what the badge / history reporter can count.
 *
 * Stats merging is opt-in per alias: a Bilibili upload can contribute to the studio song's play
 * count without the user ever wanting that listen to appear in their YouTube Music history.
 */
@Entity(
    tableName = "track_aliases",
    indices = [
        Index(value = ["target_ytm_video_id"]),
    ]
)
data class TrackAliasEntity(
    @PrimaryKey
    @ColumnInfo(name = "source_key") val sourceKey: String,
    @ColumnInfo(name = "target_ytm_video_id") val targetYtmVideoId: String,
    @ColumnInfo(name = "target_title") val targetTitle: String,
    @ColumnInfo(name = "target_artist") val targetArtist: String,
    @ColumnInfo(name = "target_album") val targetAlbum: String? = null,
    @ColumnInfo(name = "target_artwork_url") val targetArtworkUrl: String? = null,
    @ColumnInfo(name = "target_duration_ms") val targetDurationMs: Long,
    @ColumnInfo(name = "merge_local_stats", defaultValue = "1") val mergeLocalStats: Boolean = true,
    @ColumnInfo(name = "report_to_ytm", defaultValue = "1") val reportToYtm: Boolean = true,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long
)
