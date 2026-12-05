package com.peach.aeroplayer.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Preferences owned by the online-source features: YouTube Music / Bilibili playback, track
 * aliasing, deferred play reporting and the on-device AI lyrics pipeline.
 *
 * Kept separate from the very large [UserPreferencesRepository] so the online feature stack stays
 * reviewable; all values live in the same DataStore instance and therefore the same backup.
 */
@Singleton
class OnlineSourcePreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val ALIAS_AUTO_SUGGEST = booleanPreferencesKey("online_alias_auto_suggest_enabled")
        val ALIAS_SUGGESTION_COUNT = intPreferencesKey("online_alias_suggestion_count")
        val YTM_REPORT = booleanPreferencesKey("online_ytm_report_enabled")
        val YTM_REPORT_WIFI_ONLY = booleanPreferencesKey("online_ytm_report_wifi_only")
        val DEFAULT_MEDIA_MODE = stringPreferencesKey("online_default_media_mode")
        val SHOW_SEEKBAR_CHAPTERS = booleanPreferencesKey("online_show_seekbar_chapters")
        val LYRICS_WHISPER_MODEL = stringPreferencesKey("online_lyrics_whisper_model")
        val LYRICS_VOCAL_ISOLATION = booleanPreferencesKey("online_lyrics_vocal_isolation")
        val LYRICS_WORD_BY_WORD = booleanPreferencesKey("online_lyrics_word_by_word")
        val SEGMENT_SCROBBLE_THRESHOLD = intPreferencesKey("online_segment_scrobble_threshold_percent")
    }

    val aliasAutoSuggestEnabled: Flow<Boolean> =
        dataStore.data.map { it[Keys.ALIAS_AUTO_SUGGEST] ?: DEFAULT_ALIAS_AUTO_SUGGEST }

    val aliasSuggestionCount: Flow<Int> =
        dataStore.data.map { (it[Keys.ALIAS_SUGGESTION_COUNT] ?: DEFAULT_ALIAS_SUGGESTION_COUNT).coerceIn(MIN_ALIAS_SUGGESTIONS, MAX_ALIAS_SUGGESTIONS) }

    val ytmReportEnabled: Flow<Boolean> =
        dataStore.data.map { it[Keys.YTM_REPORT] ?: false }

    val ytmReportWifiOnly: Flow<Boolean> =
        dataStore.data.map { it[Keys.YTM_REPORT_WIFI_ONLY] ?: true }

    val defaultMediaMode: Flow<String> =
        dataStore.data.map { it[Keys.DEFAULT_MEDIA_MODE] ?: MEDIA_MODE_AUDIO }

    val showSeekbarChapters: Flow<Boolean> =
        dataStore.data.map { it[Keys.SHOW_SEEKBAR_CHAPTERS] ?: true }

    val lyricsWhisperModel: Flow<String> =
        dataStore.data.map { it[Keys.LYRICS_WHISPER_MODEL] ?: DEFAULT_WHISPER_MODEL }

    val lyricsVocalIsolationEnabled: Flow<Boolean> =
        dataStore.data.map { it[Keys.LYRICS_VOCAL_ISOLATION] ?: true }

    val lyricsWordByWordEnabled: Flow<Boolean> =
        dataStore.data.map { it[Keys.LYRICS_WORD_BY_WORD] ?: true }

    val segmentScrobbleThresholdPercent: Flow<Int> =
        dataStore.data.map {
            (it[Keys.SEGMENT_SCROBBLE_THRESHOLD] ?: DEFAULT_SEGMENT_SCROBBLE_PERCENT)
                .coerceIn(MIN_SEGMENT_SCROBBLE_PERCENT, MAX_SEGMENT_SCROBBLE_PERCENT)
        }

    suspend fun setAliasAutoSuggestEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ALIAS_AUTO_SUGGEST] = enabled }
    }

    suspend fun setAliasSuggestionCount(count: Int) {
        dataStore.edit {
            it[Keys.ALIAS_SUGGESTION_COUNT] = count.coerceIn(MIN_ALIAS_SUGGESTIONS, MAX_ALIAS_SUGGESTIONS)
        }
    }

    suspend fun setYtmReportEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.YTM_REPORT] = enabled }
    }

    suspend fun setYtmReportWifiOnly(enabled: Boolean) {
        dataStore.edit { it[Keys.YTM_REPORT_WIFI_ONLY] = enabled }
    }

    suspend fun setDefaultMediaMode(mode: String) {
        val sanitized = when (mode) {
            MEDIA_MODE_VIDEO, MEDIA_MODE_REMEMBER -> mode
            else -> MEDIA_MODE_AUDIO
        }
        dataStore.edit { it[Keys.DEFAULT_MEDIA_MODE] = sanitized }
    }

    suspend fun setShowSeekbarChapters(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_SEEKBAR_CHAPTERS] = enabled }
    }

    suspend fun setLyricsWhisperModel(modelId: String) {
        dataStore.edit { it[Keys.LYRICS_WHISPER_MODEL] = modelId }
    }

    suspend fun setLyricsVocalIsolationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LYRICS_VOCAL_ISOLATION] = enabled }
    }

    suspend fun setLyricsWordByWordEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LYRICS_WORD_BY_WORD] = enabled }
    }

    suspend fun setSegmentScrobbleThresholdPercent(percent: Int) {
        dataStore.edit {
            it[Keys.SEGMENT_SCROBBLE_THRESHOLD] = percent.coerceIn(
                MIN_SEGMENT_SCROBBLE_PERCENT,
                MAX_SEGMENT_SCROBBLE_PERCENT
            )
        }
    }

    /** One-shot snapshot for workers and one-off flows that do not need live updates. */
    suspend fun snapshot(): OnlineSourcePreferences {
        val prefs = dataStore.data.first()
        return OnlineSourcePreferences(
            aliasAutoSuggestEnabled = prefs[Keys.ALIAS_AUTO_SUGGEST] ?: DEFAULT_ALIAS_AUTO_SUGGEST,
            aliasSuggestionCount = (prefs[Keys.ALIAS_SUGGESTION_COUNT]
                ?: DEFAULT_ALIAS_SUGGESTION_COUNT)
                .coerceIn(MIN_ALIAS_SUGGESTIONS, MAX_ALIAS_SUGGESTIONS),
            ytmReportEnabled = prefs[Keys.YTM_REPORT] ?: false,
            ytmReportWifiOnly = prefs[Keys.YTM_REPORT_WIFI_ONLY] ?: true,
            defaultMediaMode = prefs[Keys.DEFAULT_MEDIA_MODE] ?: MEDIA_MODE_AUDIO,
            showSeekbarChapters = prefs[Keys.SHOW_SEEKBAR_CHAPTERS] ?: true,
            lyricsWhisperModel = prefs[Keys.LYRICS_WHISPER_MODEL] ?: DEFAULT_WHISPER_MODEL,
            lyricsVocalIsolationEnabled = prefs[Keys.LYRICS_VOCAL_ISOLATION] ?: true,
            lyricsWordByWordEnabled = prefs[Keys.LYRICS_WORD_BY_WORD] ?: true,
            segmentScrobbleThresholdPercent = (prefs[Keys.SEGMENT_SCROBBLE_THRESHOLD]
                ?: DEFAULT_SEGMENT_SCROBBLE_PERCENT)
                .coerceIn(MIN_SEGMENT_SCROBBLE_PERCENT, MAX_SEGMENT_SCROBBLE_PERCENT)
        )
    }

    companion object {
        const val MEDIA_MODE_AUDIO = "AUDIO"
        const val MEDIA_MODE_VIDEO = "VIDEO"
        const val MEDIA_MODE_REMEMBER = "REMEMBER"

        const val MIN_ALIAS_SUGGESTIONS = 1
        const val MAX_ALIAS_SUGGESTIONS = 10
        const val DEFAULT_ALIAS_SUGGESTION_COUNT = 5
        const val DEFAULT_ALIAS_AUTO_SUGGEST = true

        const val DEFAULT_WHISPER_MODEL = "large-v3-f16"
        val WHISPER_MODEL_IDS = listOf(
            "large-v3-f16",
            "large-v3-q8_0",
            "large-v3-turbo-q8_0",
            "kotoba-whisper-v2-q8_0"
        )

        const val MIN_SEGMENT_SCROBBLE_PERCENT = 1
        const val MAX_SEGMENT_SCROBBLE_PERCENT = 100
        const val DEFAULT_SEGMENT_SCROBBLE_PERCENT = 50

        /** Floor for a segment listen, regardless of the percentage setting. */
        const val MIN_SEGMENT_LISTEN_MS = 30_000L
    }
}

/** Immutable view of every online-source preference, used by workers and the settings screen. */
data class OnlineSourcePreferences(
    val aliasAutoSuggestEnabled: Boolean = true,
    val aliasSuggestionCount: Int = 5,
    val ytmReportEnabled: Boolean = false,
    val ytmReportWifiOnly: Boolean = true,
    val defaultMediaMode: String = OnlineSourcePreferencesRepository.MEDIA_MODE_AUDIO,
    val showSeekbarChapters: Boolean = true,
    val lyricsWhisperModel: String = OnlineSourcePreferencesRepository.DEFAULT_WHISPER_MODEL,
    val lyricsVocalIsolationEnabled: Boolean = true,
    val lyricsWordByWordEnabled: Boolean = true,
    val segmentScrobbleThresholdPercent: Int = 50
)
