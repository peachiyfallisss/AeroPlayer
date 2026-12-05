package com.peach.aeroplayer.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Returns true if [table] already has a column named [column].
 *
 * Platform Auto Backup can restore a database that reports the right schema version but whose
 * columns have drifted, so migrations guard each `ALTER` with this check instead of assuming a
 * bare `ADD COLUMN` is safe (see the migration notes in CLAUDE.md / CONTRIBUTING).
 */
private fun SupportSQLiteDatabase.hasColumn(table: String, column: String): Boolean {
    query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        if (nameIndex < 0) return false
        while (cursor.moveToNext()) {
            if (cursor.getString(nameIndex) == column) return true
        }
    }
    return false
}

private fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, ddl: String) {
    if (!hasColumn(table, column)) {
        execSQL("ALTER TABLE `$table` ADD COLUMN $ddl")
    }
}

/**
 * v1 -> v2: album-artist support for the unified library (issue #8).
 *
 * - `songs.album_artist_id`: id of the *effective* album artist (the song's `album_artist` when
 *   present, otherwise its primary track artist). Source-independent, so the "Group by Album
 *   Artist" Artists tab can collapse on it at runtime without forcing a re-sync.
 * - `navidrome_songs.album_artist` / `jellyfin_songs.album_artist`: carry the server's
 *   album-artist tag through the cloud cache so the unified projection can populate the above.
 *
 * Additive and idempotent — each column is added only when missing. `album_artist_id` is then
 * backfilled to the existing primary artist so the collapsed Artists tab is populated before the
 * next library sync recomputes precise values (e.g. collapsing compilations under one artist).
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("songs", "album_artist_id", "`album_artist_id` INTEGER NOT NULL DEFAULT 0")
        db.addColumnIfMissing("navidrome_songs", "album_artist", "`album_artist` TEXT")
        db.addColumnIfMissing("jellyfin_songs", "album_artist", "`album_artist` TEXT")

        db.execSQL("UPDATE songs SET album_artist_id = artist_id WHERE album_artist_id = 0")

        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album_artist_id` ON `songs` (`album_artist_id`)")
    }
}

/**
 * v2 -> v3: opt-in ListenBrainz scrobbling + MusicBrainz identifier storage.
 *
 * - `listenbrainz_pending_listens`: offline scrobble queue. Rows snapshot track metadata at
 *   enqueue time and are deleted on successful submission or permanent rejection.
 * - `songs.mb_recording_id` / `mb_release_id` / `mb_artist_id`: MusicBrainz identifiers, read
 *   from embedded file tags or applied via tag lookup. Scrobbles carry the recording MBID when
 *   known for better server-side matching.
 *
 * Additive and idempotent, per the Auto Backup drift guard above.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `listenbrainz_pending_listens` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `listened_at_ms` INTEGER NOT NULL,
                    `track_name` TEXT NOT NULL,
                    `artist_name` TEXT NOT NULL,
                    `release_name` TEXT,
                    `duration_ms` INTEGER,
                    `recording_mbid` TEXT,
                    `source` TEXT NOT NULL,
                    `attempts` INTEGER NOT NULL DEFAULT 0,
                    `created_at_ms` INTEGER NOT NULL
                )
            """.trimIndent()
        )

        db.addColumnIfMissing("songs", "mb_recording_id", "`mb_recording_id` TEXT")
        db.addColumnIfMissing("songs", "mb_release_id", "`mb_release_id` TEXT")
        db.addColumnIfMissing("songs", "mb_artist_id", "`mb_artist_id` TEXT")
    }
}

/**
 * v3 -> v4: audio bookmarks — named position markers inside a track (audiobooks, DJ sets,
 * podcasts), grouped per song on the Bookmarks screen.
 *
 * `audio_bookmarks` snapshots song metadata at save time so a bookmark stays presentable even
 * if the underlying song leaves the library. Additive and idempotent, per the Auto Backup
 * drift guard above.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `audio_bookmarks` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `song_title` TEXT NOT NULL,
                    `artist_name` TEXT NOT NULL,
                    `album_art_uri` TEXT,
                    `title` TEXT NOT NULL,
                    `timestamp_ms` INTEGER NOT NULL,
                    `created_time` INTEGER NOT NULL
                )
            """.trimIndent()
        )
    }
}

/** v4 -> v5: app-private offline copies of Navidrome and Jellyfin tracks. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `offline_tracks` (
                    `download_id` TEXT NOT NULL,
                    `attempt_id` TEXT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `source_uri` TEXT NOT NULL,
                    `provider` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `mime_type` TEXT,
                    `local_path` TEXT,
                    `state` TEXT NOT NULL,
                    `bytes_downloaded` INTEGER NOT NULL,
                    `total_bytes` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `error_message` TEXT,
                    PRIMARY KEY(`download_id`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_offline_tracks_source_uri` " +
                "ON `offline_tracks` (`source_uri`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_offline_tracks_song_id` " +
                "ON `offline_tracks` (`song_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_offline_tracks_state` " +
                "ON `offline_tracks` (`state`)"
        )
    }
}

/**
 * v5 -> v6: playlist positions are unique, while song ids may repeat.
 *
 * M3U playlists can intentionally contain the same track more than once. The previous
 * `(playlist_id, song_id)` primary key silently collapsed those entries during persistence.
 * Existing rows are copied in their current order and assigned dense positions so even legacy
 * databases with duplicate sort values migrate without dropping a song.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `playlist_songs_v6`")
        db.execSQL(
            """
                CREATE TABLE `playlist_songs_v6` (
                    `playlist_id` TEXT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    PRIMARY KEY(`playlist_id`, `sort_order`)
                )
            """.trimIndent()
        )
        db.execSQL(
            """
                INSERT INTO `playlist_songs_v6` (`playlist_id`, `song_id`, `sort_order`)
                SELECT
                    `playlist_id`,
                    `song_id`,
                    ROW_NUMBER() OVER (
                        PARTITION BY `playlist_id`
                        ORDER BY `sort_order`, `rowid`
                    ) - 1
                FROM `playlist_songs`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `playlist_songs`")
        db.execSQL("ALTER TABLE `playlist_songs_v6` RENAME TO `playlist_songs`")
        db.execSQL(
            "CREATE INDEX `index_playlist_songs_playlist_id_sort_order` " +
                "ON `playlist_songs` (`playlist_id`, `sort_order`)"
        )
        db.execSQL(
            "CREATE INDEX `index_playlist_songs_song_id` ON `playlist_songs` (`song_id`)"
        )
    }
}

/**
 * v6 -> v7: online sources (YouTube Music, Bilibili), concert segments, track aliases and the
 * deferred YouTube Music play-report queue.
 *
 * Every table is additive, so no existing row is touched. Column names, affinities, defaults and
 * index names are exactly what Room derives from the entities in `data/database` - Room validates
 * the migrated schema against the generated v7 identity hash on first open.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `online_tracks` (
                    `source_uri` TEXT NOT NULL,
                    `song_id` INTEGER NOT NULL,
                    `source_type` INTEGER NOT NULL,
                    `external_id` TEXT NOT NULL,
                    `sub_id` TEXT,
                    `title` TEXT NOT NULL,
                    `artist` TEXT NOT NULL,
                    `album` TEXT,
                    `duration_ms` INTEGER NOT NULL,
                    `artwork_url` TEXT,
                    `has_video` INTEGER NOT NULL DEFAULT 1,
                    `preferred_mode` TEXT NOT NULL DEFAULT 'AUDIO',
                    `video_local_path` TEXT,
                    `added_at_ms` INTEGER NOT NULL,
                    PRIMARY KEY(`source_uri`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_online_tracks_song_id` " +
                "ON `online_tracks` (`song_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_online_tracks_source_type` " +
                "ON `online_tracks` (`source_type`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_online_tracks_external_id` " +
                "ON `online_tracks` (`external_id`)"
        )

        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `track_segments` (
                    `segment_id` TEXT NOT NULL,
                    `parent_source_uri` TEXT NOT NULL,
                    `clip_song_id` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `artist` TEXT NOT NULL,
                    `start_ms` INTEGER NOT NULL,
                    `end_ms` INTEGER NOT NULL,
                    `saved_as_standalone_clip` INTEGER NOT NULL DEFAULT 0,
                    `trimmed_local_path` TEXT,
                    `created_at_ms` INTEGER NOT NULL,
                    PRIMARY KEY(`segment_id`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_track_segments_parent_source_uri` " +
                "ON `track_segments` (`parent_source_uri`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_track_segments_clip_song_id` " +
                "ON `track_segments` (`clip_song_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_track_segments_parent_source_uri_start_ms` " +
                "ON `track_segments` (`parent_source_uri`, `start_ms`)"
        )

        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `track_aliases` (
                    `source_key` TEXT NOT NULL,
                    `target_ytm_video_id` TEXT NOT NULL,
                    `target_title` TEXT NOT NULL,
                    `target_artist` TEXT NOT NULL,
                    `target_album` TEXT,
                    `target_artwork_url` TEXT,
                    `target_duration_ms` INTEGER NOT NULL,
                    `merge_local_stats` INTEGER NOT NULL DEFAULT 1,
                    `report_to_ytm` INTEGER NOT NULL DEFAULT 1,
                    `created_at_ms` INTEGER NOT NULL,
                    PRIMARY KEY(`source_key`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_track_aliases_target_ytm_video_id` " +
                "ON `track_aliases` (`target_ytm_video_id`)"
        )

        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `ytm_pending_plays` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `ytm_video_id` TEXT NOT NULL,
                    `target_title` TEXT NOT NULL,
                    `target_artist` TEXT NOT NULL,
                    `listened_duration_ms` INTEGER NOT NULL,
                    `track_duration_ms` INTEGER NOT NULL,
                    `played_at_ms` INTEGER NOT NULL,
                    `attempts` INTEGER NOT NULL DEFAULT 0,
                    `last_error` TEXT
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ytm_pending_plays_played_at_ms` " +
                "ON `ytm_pending_plays` (`played_at_ms`)"
        )

        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `online_playlists` (
                    `playlist_id` TEXT NOT NULL,
                    `source_type` INTEGER NOT NULL,
                    `remote_id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `artwork_url` TEXT,
                    `track_count` INTEGER NOT NULL,
                    `last_synced_at_ms` INTEGER NOT NULL,
                    PRIMARY KEY(`playlist_id`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_online_playlists_source_type` " +
                "ON `online_playlists` (`source_type`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_online_playlists_remote_id` " +
                "ON `online_playlists` (`remote_id`)"
        )

        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `online_playlist_items` (
                    `playlist_id` TEXT NOT NULL,
                    `source_uri` TEXT NOT NULL,
                    `position` INTEGER NOT NULL,
                    PRIMARY KEY(`playlist_id`, `source_uri`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_online_playlist_items_playlist_id_position` " +
                "ON `online_playlist_items` (`playlist_id`, `position`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_online_playlist_items_source_uri` " +
                "ON `online_playlist_items` (`source_uri`)"
        )
    }
}
