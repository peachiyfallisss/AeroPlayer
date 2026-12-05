package com.peach.aeroplayer.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.peach.aeroplayer.presentation.online.AccountConnectionUi
import com.peach.aeroplayer.presentation.online.AiLyricsModelUi
import com.peach.aeroplayer.presentation.online.AiModelDownloadStatus
import com.peach.aeroplayer.presentation.online.DefaultMediaModePreference
import com.peach.aeroplayer.presentation.online.LyricsGenStage
import com.peach.aeroplayer.presentation.online.LyricsGenerationProgressUi
import com.peach.aeroplayer.presentation.online.OnlineAndAiSettingsUiState
import com.peach.aeroplayer.presentation.online.OnlineSource
import kotlin.math.roundToInt

/**
 * Unified Expressive Material 3 Settings Screen covering:
 * - YouTube Music & Bilibili accounts + Wi-Fi badge play queue
 * - Track Alias auto-suggestions toggle & suggestion count (1..10)
 * - Song/Video default mode & seekbar chapters
 * - On-device AI Synced Lyrics settings & Model Manager (Whisper Large-v3 Full F16 default)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineAndAiLyricsSettingsScreen(
    state: OnlineAndAiSettingsUiState,
    onNavigateBack: () -> Unit,
    onConnectAccount: (OnlineSource) -> Unit,
    onDisconnectAccount: (OnlineSource) -> Unit,
    onSyncAccount: (OnlineSource) -> Unit,
    onFlushPendingYtmPlaysNow: () -> Unit,
    onToggleAutoSuggest: (Boolean) -> Unit,
    onSuggestionCountChange: (Int) -> Unit,
    onToggleYtmReport: (Boolean) -> Unit,
    onToggleYtmWifiOnly: (Boolean) -> Unit,
    onSegmentThresholdChange: (Int) -> Unit,
    onDefaultMediaModeChange: (DefaultMediaModePreference) -> Unit,
    onToggleSeekbarChapters: (Boolean) -> Unit,
    onToggleVocalIsolation: (Boolean) -> Unit,
    onToggleWordByWord: (Boolean) -> Unit,
    onDownloadModel: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = "Online & AI Lyrics",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Connected Accounts
            item(key = "section_accounts") {
                SettingsGroupCard(title = "Streaming Accounts") {
                    AccountRow(
                        account = state.ytmAccount,
                        onConnect = { onConnectAccount(OnlineSource.YOUTUBE_MUSIC) },
                        onDisconnect = { onDisconnectAccount(OnlineSource.YOUTUBE_MUSIC) },
                        onSync = { onSyncAccount(OnlineSource.YOUTUBE_MUSIC) }
                    )
                    Spacer(Modifier.height(10.dp))
                    AccountRow(
                        account = state.bilibiliAccount,
                        onConnect = { onConnectAccount(OnlineSource.BILIBILI) },
                        onDisconnect = { onDisconnectAccount(OnlineSource.BILIBILI) },
                        onSync = { onSyncAccount(OnlineSource.BILIBILI) }
                    )

                    if (state.pendingYtmPlaysCount > 0) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "${state.pendingYtmPlaysCount} offline plays queued for YouTube Music",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onFlushPendingYtmPlaysNow,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Sync Now", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Alias & Badge Reporting Settings
            item(key = "section_alias") {
                SettingsGroupCard(title = "Aliases & YouTube Music Badges") {
                    SettingsSwitchRow(
                        title = "Auto-suggest official studio tracks",
                        subtitle = "Suggests matching YouTube Music songs when linking a Bilibili track or concert clip",
                        checked = state.aliasAutoSuggestEnabled,
                        onCheckedChange = onToggleAutoSuggest
                    )

                    if (state.aliasAutoSuggestEnabled) {
                        Spacer(Modifier.height(8.dp))
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Suggestion count",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${state.aliasSuggestionCount} songs",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Slider(
                                value = state.aliasSuggestionCount.toFloat(),
                                onValueChange = { onSuggestionCountChange(it.roundToInt().coerceIn(1, 10)) },
                                valueRange = 1f..10f,
                                steps = 8
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Report plays to YouTube Music",
                        subtitle = "Sends watchtime for YTM tracks & aliased Bilibili/concert plays",
                        checked = state.ytmReportEnabled,
                        onCheckedChange = onToggleYtmReport
                    )

                    SettingsSwitchRow(
                        title = "Sync offline plays on Wi-Fi only",
                        subtitle = "Queues plays while offline and drip-feeds them once on Wi-Fi",
                        checked = state.ytmReportWifiOnly,
                        onCheckedChange = onToggleYtmWifiOnly
                    )

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Concert chapter count threshold",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${state.segmentScrobbleThresholdPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = state.segmentScrobbleThresholdPercent.toFloat(),
                        onValueChange = { onSegmentThresholdChange((it / 5f).roundToInt() * 5) },
                        valueRange = 30f..80f,
                        steps = 9
                    )
                }
            }

            // 3. Playback & Video
            item(key = "section_playback") {
                SettingsGroupCard(title = "Video & Concert Chapters") {
                    Text(
                        text = "Default playback mode",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DefaultMediaModePreference.entries.forEach { pref ->
                            val selected = pref == state.defaultMediaMode
                            Surface(
                                onClick = { onDefaultMediaModeChange(pref) },
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = pref.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SettingsSwitchRow(
                        title = "Show chapters on seekbar",
                        subtitle = "Draws YouTube-style chapter ticks for timestamped concert songs",
                        checked = state.showSeekbarChapters,
                        onCheckedChange = onToggleSeekbarChapters
                    )
                }
            }

            // 4. Local AI Synced Lyrics Engine
            item(key = "section_ai_lyrics_header") {
                SettingsGroupCard(title = "On-Device AI Synced Lyrics") {
                    SettingsSwitchRow(
                        title = "Stage 1: Vocal Isolation (Kim Vocal 2)",
                        subtitle = "Strips instruments & concert crowds before syncing (recommended)",
                        checked = state.vocalIsolationEnabled,
                        onCheckedChange = onToggleVocalIsolation
                    )
                    SettingsSwitchRow(
                        title = "Word-by-word karaoke timing",
                        subtitle = "Exports Enhanced LRC (<mm:ss.xx>word) with Kuromoji JP word splits",
                        checked = state.wordByWordEnabled,
                        onCheckedChange = onToggleWordByWord
                    )
                }
            }

            item(key = "models_title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Local AI Models (Stored On-Device)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            items(state.models, key = { it.id }) { model ->
                AiModelCard(
                    model = model,
                    onDownload = { onDownloadModel(model.id) },
                    onSelect = { onSelectModel(model.id) },
                    onDelete = { onDeleteModel(model.id) }
                )
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun AccountRow(
    account: AccountConnectionUi,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSync: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.source.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (account.isConnected) {
                        account.accountLabel ?: "Connected"
                    } else {
                        "Not connected"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (account.isConnected) {
                IconButton(onClick = onSync, enabled = !account.isSyncing) {
                    Icon(
                        imageVector = if (account.isSyncing) Icons.Rounded.Sync else Icons.Rounded.Refresh,
                        contentDescription = "Sync"
                    )
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Sign Out", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                FilledTonalButton(
                    onClick = onConnect,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Sign In", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AiModelCard(
    model: AiLyricsModelUi,
    onDownload: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = {
            if (model.status == AiModelDownloadStatus.INSTALLED) onSelect()
        },
        shape = RoundedCornerShape(22.dp),
        color = if (model.isSelected && model.status == AiModelDownloadStatus.INSTALLED) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = model.stageTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (model.qualityBadge != null) {
                        Surface(
                            shape = CircleShape,
                            color = if (model.isRecommendedDefault) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            }
                        ) {
                            Text(
                                text = model.qualityBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (model.isRecommendedDefault) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = model.sizeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = model.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = model.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))

            when (model.status) {
                AiModelDownloadStatus.DOWNLOADING -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { model.downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "Downloading… ${(model.downloadProgress * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                AiModelDownloadStatus.INSTALLED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (model.isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (model.isSelected) "Active Default" else "Installed",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!model.isSelected && model.stageTag.contains("Stage 2B")) {
                                FilledTonalButton(
                                    onClick = onSelect,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Use", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete model",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
                AiModelDownloadStatus.NOT_INSTALLED, AiModelDownloadStatus.ERROR -> {
                    FilledTonalButton(
                        onClick = onDownload,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (model.status == AiModelDownloadStatus.ERROR) "Retry Download" else "Download (${model.sizeLabel})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Drop-in banner for PixelPlayerOSS's existing LyricsSheet to trigger or monitor
 * one-time on-device word-by-word synced lyrics generation.
 */
@Composable
fun LyricsGenerationActionBanner(
    progress: LyricsGenerationProgressUi,
    hasSyncedLyrics: Boolean,
    onGenerateClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
    ) {
        if (progress.isRunning) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Step ${progress.stage.stepIndex}/3 • ${progress.stage.label}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (progress.detailText.isNotBlank()) {
                                Text(
                                    text = progress.detailText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onCancelClick,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (progress.progressFraction != null) {
                    LinearProgressIndicator(
                        progress = { progress.progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (hasSyncedLyrics) "Re-sync word-by-word locally" else "Auto-generate synced lyrics",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = if (progress.stage == LyricsGenStage.FAILED) {
                                progress.detailText.ifBlank { "Last run failed — tap to retry" }
                            } else {
                                "Runs once on-device (Whisper Large-v3 F16) & saves"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onGenerateClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (hasSyncedLyrics) "Re-sync" else "Generate",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
