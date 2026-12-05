package com.peach.aeroplayer.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A track that lives outside the local library but is part of the user's online collection:
 * YouTube Music songs/videos and Bilibili videos.
 *
 * [sourceUri] is the canonical identity and follows the app-wide URI convention, so queue items,
 * playlists, offline downloads and lyrics can all resolve the same row:
 *
 * - `ytmusic://<videoId>`
 * - `bilibili://<bvid>/<cid>`
 *
 * [songId] is a deterministic id derived from the URI. It is deliberately in the negative range
 * so it can never collide with Room's auto-generated local ids, and it is what
 * [LyricsEntity.songId] stores for online tracks.
 */
@Entity(
    tableName = "online_tracks",
    indices = [
        Index(value = ["song_id"], unique = true),
        Index(value = ["source_type"]),
        Index(value = ["external_id"]),
    ]
)
data class OnlineTrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "source_uri") val sourceUri: String,
    @ColumnInfo(name = "song_id") val songId: Long,
    @ColumnInfo(name = "source_type") val sourceType: Int,
    /** Video id for YouTube Music, `BV…` id for Bilibili. */
    @ColumnInfo(name = "external_id") val externalId: String,
    /** Bilibili `cid` for multi-part videos, null for YouTube Music. */
    @ColumnInfo(name = "sub_id") val subId: String? = null,
    val title: String,
    val artist: String,
    val album: String? = null,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "artwork_url") val artworkUrl: String? = null,
    @ColumnInfo(name = "has_video", defaultValue = "1") val hasVideo: Boolean = true,
    /** `AUDIO` or `VIDEO`; persisted per track so "Remember" mode survives relaunches. */
    @ColumnInfo(name = "preferred_mode", defaultValue = "'AUDIO'") val preferredMode: String = "AUDIO",
    /** Path of an app-private muxed copy when the video was also downloaded. */
    @ColumnInfo(name = "video_local_path") val videoLocalPath: String? = null,
    @ColumnInfo(name = "added_at_ms") val addedAtMs: Long
) {
    companion object {
        const val MODE_AUDIO = "AUDIO"
        const val MODE_VIDEO = "VIDEO"
    }
}
