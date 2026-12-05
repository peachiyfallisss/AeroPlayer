package com.peach.aeroplayer.presentation.online

import androidx.compose.runtime.Immutable

enum class OnlineSource(val label: String, val shortTag: String) {
    YOUTUBE_MUSIC("YouTube Music", "YTM"),
    BILIBILI("Bilibili", "BILI")
}

enum class MediaPlaybackMode(val label: String) {
    SONG("Song"),
    VIDEO("Video")
}

enum class DefaultMediaModePreference(val label: String) {
    SONG("Song"),
    VIDEO("Video"),
    REMEMBER("Remember")
}

enum class OnlineSearchFilter(val label: String) {
    SONGS("Songs"),
    VIDEOS("Videos"),
    PLAYLISTS("Playlists"),
    LIBRARY("My Library")
}

enum class OfflineBadgeState {
    NOT_DOWNLOADED,
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

@Immutable
data class OnlineSearchTrackUi(
    val sourceUri: String,
    val source: OnlineSource,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val hasVideo: Boolean = true,
    val partCount: Int = 1,
    val offlineState: OfflineBadgeState = OfflineBadgeState.NOT_DOWNLOADED,
    val downloadProgress: Float? = null,
    val linkedAliasTitle: String? = null
)

@Immutable
data class OnlinePlaylistUi(
    val playlistId: String,
    val source: OnlineSource,
    val title: String,
    val trackCount: Int,
    val artworkUrl: String?,
    val isDownloadingAll: Boolean = false
)

@Immutable
data class BilibiliPartUi(
    val bvid: String,
    val cid: Long,
    val pageIndex: Int,
    val title: String,
    val durationMs: Long
)

@Immutable
data class AliasCandidateUi(
    val ytmVideoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val artworkUrl: String?,
    val isOfficialTrack: Boolean = true
)

@Immutable
data class LinkedAliasUi(
    val sourceKey: String,
    val targetYtmVideoId: String,
    val targetTitle: String,
    val targetArtist: String,
    val targetArtworkUrl: String?,
    val mergeLocalStats: Boolean = true,
    val reportToYtm: Boolean = true
)

@Immutable
data class AliasPickerUiState(
    val sourceKey: String = "",
    val sourceTitle: String = "",
    val sourceArtist: String = "",
    val currentAlias: LinkedAliasUi? = null,
    val autoSuggestEnabled: Boolean = true,
    val suggestionCount: Int = 5,
    val isLoadingSuggestions: Boolean = false,
    val suggestions: List<AliasCandidateUi> = emptyList(),
    val manualQuery: String = "",
    val isSearchingManual: Boolean = false,
    val manualResults: List<AliasCandidateUi> = emptyList(),
    val mergeLocalStats: Boolean = true,
    val reportToYtm: Boolean = true,
    val errorMessage: String? = null
)

@Immutable
data class ConcertChapterUi(
    val segmentId: String,
    val title: String,
    val artist: String,
    val startMs: Long,
    val endMs: Long,
    val linkedAliasTitle: String? = null,
    val savedAsStandaloneClip: Boolean = false,
    val isTrimmedOffline: Boolean = false
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

enum class ClipperHandleTarget(val label: String) {
    START("Start"),
    PLAYHEAD("Playhead"),
    END("End")
}

@Immutable
data class SegmentClipperUiState(
    val parentSourceUri: String = "",
    val parentTitle: String = "",
    val parentArtist: String = "",
    val parentArtworkUrl: String? = null,
    val hasVideo: Boolean = true,
    val totalDurationMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isLoopingSelection: Boolean = false,
    val selectionStartMs: Long = 0L,
    val selectionEndMs: Long = 30_000L,
    val activeHandle: ClipperHandleTarget = ClipperHandleTarget.PLAYHEAD,
    val zoomLevel: Float = 1f,
    val waveformPeaks: List<Float> = emptyList(),
    val existingSegments: List<ConcertChapterUi> = emptyList(),
    val draftTitle: String = "",
    val draftArtist: String = "",
    val draftLinkedAlias: LinkedAliasUi? = null,
    val saveAsConcertChapter: Boolean = true,
    val saveAsStandaloneClip: Boolean = true,
    val downloadTrimmedClip: Boolean = false,
    val exportClipVideo: Boolean = false,
    val isSaving: Boolean = false
)

enum class AiModelDownloadStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    INSTALLED,
    ERROR
}

@Immutable
data class AiLyricsModelUi(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val stageTag: String,
    val sizeLabel: String,
    val qualityBadge: String?,
    val isRecommendedDefault: Boolean = false,
    val isSelected: Boolean = false,
    val status: AiModelDownloadStatus = AiModelDownloadStatus.NOT_INSTALLED,
    val downloadProgress: Float = 0f
)

enum class LyricsGenStage(val stepIndex: Int, val label: String) {
    IDLE(0, ""),
    ISOLATING_VOCALS(1, "Isolating vocals (Kim Vocal 2)"),
    ALIGNING_OR_TRANSCRIBING(2, "Syncing word-by-word timestamps"),
    SAVING_ENHANCED_LRC(3, "Formatting & saving Enhanced LRC"),
    COMPLETED(3, "Synced lyrics ready"),
    FAILED(0, "Lyrics generation failed")
}

@Immutable
data class LyricsGenerationProgressUi(
    val isRunning: Boolean = false,
    val stage: LyricsGenStage = LyricsGenStage.IDLE,
    val progressFraction: Float? = null,
    val detailText: String = ""
)

@Immutable
data class AccountConnectionUi(
    val source: OnlineSource,
    val isConnected: Boolean = false,
    val accountLabel: String? = null,
    val isSyncing: Boolean = false,
    val lastSyncedLabel: String? = null
)

@Immutable
data class OnlineAndAiSettingsUiState(
    val ytmAccount: AccountConnectionUi = AccountConnectionUi(OnlineSource.YOUTUBE_MUSIC),
    val bilibiliAccount: AccountConnectionUi = AccountConnectionUi(OnlineSource.BILIBILI),
    val pendingYtmPlaysCount: Int = 0,
    val aliasAutoSuggestEnabled: Boolean = true,
    val aliasSuggestionCount: Int = 5,
    val ytmReportEnabled: Boolean = true,
    val ytmReportWifiOnly: Boolean = true,
    val segmentScrobbleThresholdPercent: Int = 50,
    val defaultMediaMode: DefaultMediaModePreference = DefaultMediaModePreference.SONG,
    val showSeekbarChapters: Boolean = true,
    val vocalIsolationEnabled: Boolean = true,
    val wordByWordEnabled: Boolean = true,
    val models: List<AiLyricsModelUi> = defaultAiLyricsModels()
)

fun defaultAiLyricsModels(): List<AiLyricsModelUi> = listOf(
    AiLyricsModelUi(
        id = "large-v3-f16",
        displayName = "Whisper Large-v3 (Full F16)",
        subtitle = "Uncompressed 32-layer model + DTW word timing. Best JP/EN/ZH accuracy on 12 GB RAM.",
        stageTag = "Stage 2B • Transcription",
        sizeLabel = "3.1 GB",
        qualityBadge = "DEFAULT • MAX",
        isRecommendedDefault = true,
        isSelected = true
    ),
    AiLyricsModelUi(
        id = "large-v3-q8_0",
        displayName = "Whisper Large-v3 (Q8_0)",
        subtitle = "Near-lossless 8-bit quantization with full DTW word precision and lower RAM use.",
        stageTag = "Stage 2B • Transcription",
        sizeLabel = "1.66 GB",
        qualityBadge = "HIGH"
    ),
    AiLyricsModelUi(
        id = "large-v3-turbo-q8_0",
        displayName = "Whisper Large-v3 Turbo (Q8_0)",
        subtitle = "4-6x faster transcription. Slightly softer DTW word boundaries.",
        stageTag = "Stage 2B • Transcription",
        sizeLabel = "874 MB",
        qualityBadge = "FAST"
    ),
    AiLyricsModelUi(
        id = "kotoba-whisper-v2-q8_0",
        displayName = "Kotoba-Whisper v2.0 (Q8_0)",
        subtitle = "Japanese-specialized model tuned for Japanese vocals and lyrics.",
        stageTag = "Stage 2B • JP Specialist",
        sizeLabel = "850 MB",
        qualityBadge = "JP"
    ),
    AiLyricsModelUi(
        id = "kim-vocal-2-onnx",
        displayName = "Kim Vocal 2 (ONNX)",
        subtitle = "Isolates singing vocals from drums, guitars, and live concert crowds before syncing.",
        stageTag = "Stage 1 • Vocal Isolation",
        sizeLabel = "65 MB",
        qualityBadge = "REQUIRED"
    ),
    AiLyricsModelUi(
        id = "mms-300m-ctc-onnx",
        displayName = "MMS-300M CTC Forced Aligner",
        subtitle = "Snaps known plain lyrics to isolated vocals (~20-50 ms karaoke accuracy).",
        stageTag = "Stage 2A • Plain Sync",
        sizeLabel = "350 MB",
        qualityBadge = "KARAOKE"
    )
)

internal fun formatTimecodeMs(ms: Long, includeTenths: Boolean = false): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val tenths = (safe % 1000L) / 100L
    val base = if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
    return if (includeTenths) "$base.$tenths" else base
}
