package com.peach.aeroplayer.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A timestamped song inside a longer video (a concert, a live set, a full-album upload).
 *
 * [parentSourceUri] is the URI of the whole item (`bilibili://BV…/cid`, `ytmusic://…` or a local
 * content URI) - the same string the player already has in its queue. [clipSongId] is the stable
 * id used when the segment is played or saved as a standalone clip, so lyrics and stats can be
 * attached to it exactly like a normal song.
 *
 * [trimmedLocalPath] is only set once [SegmentTrimDownloadWorker] exported the `[startMs, endMs]`
 * slice to disk; until then `clip://<segmentId>` plays the parent with a Media3 clipping config.
 */
@Entity(
    tableName = "track_segments",
    indices = [
        Index(value = ["parent_source_uri"]),
        Index(value = ["clip_song_id"], unique = true),
        Index(value = ["parent_source_uri", "start_ms"]),
    ]
)
data class TrackSegmentEntity(
    @PrimaryKey
    @ColumnInfo(name = "segment_id") val segmentId: String,
    @ColumnInfo(name = "parent_source_uri") val parentSourceUri: String,
    @ColumnInfo(name = "clip_song_id") val clipSongId: Long,
    val title: String,
    val artist: String,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long,
    @ColumnInfo(name = "saved_as_standalone_clip", defaultValue = "0") val savedAsStandaloneClip: Boolean = false,
    @ColumnInfo(name = "trimmed_local_path") val trimmedLocalPath: String? = null,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}
