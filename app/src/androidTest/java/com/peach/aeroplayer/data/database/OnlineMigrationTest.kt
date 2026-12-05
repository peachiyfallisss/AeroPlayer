package com.peach.aeroplayer.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guards MIGRATION_6_7: the v7 schema must be reachable from a real v6 database, the new tables
 * must accept rows with their defaults, and the playlists/tracks/segments wiring must stay
 * consistent across the online sources.
 */
@RunWith(AndroidJUnit4::class)
class OnlineMigrationTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = PixelPlayerDatabase::class.java,
    )

    @Test
    @Throws(IOException::class)
    fun migrationFromSixToSevenCreatesOnlineTables() {
        migrationHelper.createDatabase(DATABASE_NAME, 6).close()

        migrationHelper.runMigrationsAndValidate(
            name = DATABASE_NAME,
            version = 7,
            validateDroppedTables = true,
            MIGRATION_6_7,
        ).use { database ->
            database.execSQL(
                """
                INSERT INTO online_tracks
                    (source_uri, song_id, source_type, external_id, sub_id, title, artist,
                     album, duration_ms, artwork_url, added_at_ms)
                VALUES
                    ('ytmusic://dQw4w9WgXcQ', -1001, 7, 'dQw4w9WgXcQ', NULL, 'Never Gonna',
                     'Rick Astley', 'Whenever', 213000, NULL, 1000),
                    ('bilibili://BV1xx411c7mD/123456789', -1002, 8, 'BV1xx411c7mD', '123456789',
                     'Vivarium', 'Ado', NULL, 240000, NULL, 2000)
                """.trimIndent()
            )

            // Defaults must be applied by the migration, not by the Kotlin constructor.
            database.query(
                "SELECT has_video, preferred_mode FROM online_tracks " +
                    "WHERE source_uri = 'ytmusic://dQw4w9WgXcQ'"
            ).use { cursor ->
                assertThat(cursor.moveToFirst()).isTrue()
                assertThat(cursor.getInt(0)).isEqualTo(1)
                assertThat(cursor.getString(1)).isEqualTo("AUDIO")
            }

            database.execSQL(
                """
                INSERT INTO track_segments
                    (segment_id, parent_source_uri, clip_song_id, title, artist,
                     start_ms, end_ms, created_at_ms)
                VALUES
                    ('seg-1', 'bilibili://BV1xx411c7mD/123456789', -2001, 'Vivarium', 'Ado',
                     60000, 240000, 3000)
                """.trimIndent()
            )

            database.execSQL(
                """
                INSERT INTO track_aliases
                    (source_key, target_ytm_video_id, target_title, target_artist,
                     target_duration_ms, created_at_ms)
                VALUES
                    ('clip://seg-1', '_studioVid', 'Vivarium (Studio)', 'Ado', 238000, 4000)
                """.trimIndent()
            )

            database.execSQL(
                """
                INSERT INTO ytm_pending_plays
                    (ytm_video_id, target_title, target_artist, listened_duration_ms,
                     track_duration_ms, played_at_ms)
                VALUES ('_studioVid', 'Vivarium (Studio)', 'Ado', 120000, 238000, 5000)
                """.trimIndent()
            )

            database.execSQL(
                """
                INSERT INTO online_playlists
                    (playlist_id, source_type, remote_id, title, track_count, last_synced_at_ms)
                VALUES ('ytm_LM', 7, 'LM', 'Liked Music', 2, 6000)
                """.trimIndent()
            )

            database.execSQL(
                """
                INSERT INTO online_playlist_items (playlist_id, source_uri, position)
                VALUES
                    ('ytm_LM', 'ytmusic://dQw4w9WgXcQ', 0),
                    ('ytm_LM', 'bilibili://BV1xx411c7mD/123456789', 1)
                """.trimIndent()
            )

            database.query(
                "SELECT COUNT(*) FROM online_playlist_items WHERE playlist_id = 'ytm_LM'"
            ).use { cursor ->
                cursor.moveToFirst()
                assertThat(cursor.getInt(0)).isEqualTo(2)
            }

            database.query("SELECT position FROM ytm_pending_plays").use { cursor ->
                assertThat(cursor.moveToFirst()).isTrue()
                assertThat(cursor.getInt(0)).isEqualTo(0)
            }
        }
    }

    private companion object {
        const val DATABASE_NAME = "online-migration-test.db"
    }
}
