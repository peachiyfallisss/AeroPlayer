package com.peach.aeroplayer.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A synced remote collection: a YouTube Music playlist / Liked Music, or a Bilibili favourite
 * folder.
 *
 * [playlistId] is namespaced (`ytm_<id>`, `bili_<mediaId>`) so ids from the two services can never
 * collide. Track membership lives in [OnlinePlaylistItemEntity] and points at [OnlineTrackEntity]
 * rows through the shared `sourceUri` convention.
 */
@Entity(
    tableName = "online_playlists",
    indices = [
        Index(value = ["source_type"]),
        Index(value = ["remote_id"]),
    ]
)
data class OnlinePlaylistEntity(
    @PrimaryKey
    @ColumnInfo(name = "playlist_id") val playlistId: String,
    @ColumnInfo(name = "source_type") val sourceType: Int,
    @ColumnInfo(name = "remote_id") val remoteId: String,
    val title: String,
    @ColumnInfo(name = "artwork_url") val artworkUrl: String? = null,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "last_synced_at_ms") val lastSyncedAtMs: Long
)

/**
 * One ordered entry of [OnlinePlaylistEntity].
 *
 * The primary key is `(playlist_id, source_uri)` so re-syncing a playlist cannot duplicate a
 * track; [position] is the remote order and is updated in place on every sync.
 */
@Entity(
    tableName = "online_playlist_items",
    primaryKeys = ["playlist_id", "source_uri"],
    indices = [
        Index(value = ["playlist_id", "position"]),
        Index(value = ["source_uri"]),
    ]
)
data class OnlinePlaylistItemEntity(
    @ColumnInfo(name = "playlist_id") val playlistId: String,
    @ColumnInfo(name = "source_uri") val sourceUri: String,
    val position: Int
)
