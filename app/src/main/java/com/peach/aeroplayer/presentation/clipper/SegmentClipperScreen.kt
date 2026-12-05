package com.peach.aeroplayer.presentation.clipper

import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.peach.aeroplayer.presentation.components.SmartImage
import com.peach.aeroplayer.presentation.online.ClipperHandleTarget
import com.peach.aeroplayer.presentation.online.ConcertChapterUi
import com.peach.aeroplayer.presentation.online.SegmentClipperUiState
import com.peach.aeroplayer.presentation.online.formatTimecodeMs
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Simplified CapCut-style timeline clipper screen for timestamping song segments inside
 * concerts/shows. Supports both standalone trimmed clips and whole-concert live chapter markers.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SegmentClipperScreen(
    state: SegmentClipperUiState,
    player: Player?,
    onNavigateBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectionChange: (startMs: Long, endMs: Long) -> Unit,
    onMarkStartAtCurrent: () -> Unit,
    onMarkEndAtCurrent: () -> Unit,
    onToggleLoopSelection: () -> Unit,
    onSelectHandleTarget: (ClipperHandleTarget) -> Unit,
    onNudgeActiveTarget: (deltaMs: Long) -> Unit,
    onZoomChange: (Float) -> Unit,
    onSelectExistingSegment: (ConcertChapterUi) -> Unit,
    onDraftTitleChange: (String) -> Unit,
    onDraftArtistChange: (String) -> Unit,
    onOpenAliasPicker: () -> Unit,
    onToggleSaveAsChapter: (Boolean) -> Unit,
    onToggleSaveAsClip: (Boolean) -> Unit,
    onToggleDownloadTrimmed: (Boolean) -> Unit,
    onConfirmSaveSegment: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHost: @Composable () -> Unit = {},
    requireChapter: Boolean = false,
    onExportClipVideoChange: (Boolean) -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    var showSaveSheet by remember { mutableStateOf(false) }

    val clipDurationMs = (state.selectionEndMs - state.selectionStartMs).coerceAtLeast(0L)

    Scaffold(
        modifier = modifier,
        snackbarHost = snackbarHost,
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Clip & Timestamp",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.parentTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showSaveSheet = true },
                        enabled = clipDurationMs >= 1_000L,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Compact Video / Artwork Preview Surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black)
                    .clickable(onClick = onTogglePlayPause)
            ) {
                if (state.hasVideo && player != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                this.player = player
                            }
                        },
                        onRelease = { view -> view.player = null },
                        update = { view ->
                            if (view.player !== player) view.player = player
                        }
                    )
                } else {
                    SmartImage(
                        model = state.parentArtworkUrl,
                        contentDescription = state.parentTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                // Bottom overlay timecode & play/pause pill
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.48f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledIconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier.size(36.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play"
                            )
                        }
                        Text(
                            text = "${formatTimecodeMs(state.currentPositionMs, includeTenths = true)} / ${formatTimecodeMs(state.totalDurationMs)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = "Clip ${formatTimecodeMs(clipDurationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 2. Existing Segments Quick Strip (so user can tag a full concert setlist cleanly)
            if (state.existingSegments.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(state.existingSegments, key = { it.segmentId }) { seg ->
                        Surface(
                            onClick = { onSelectExistingSegment(seg) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = seg.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatTimecodeMs(seg.startMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 3. Timeline Zoom + Selection Readout Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeBadge(
                        label = "IN",
                        time = formatTimecodeMs(state.selectionStartMs, includeTenths = true),
                        active = state.activeHandle == ClipperHandleTarget.START,
                        onClick = {
                            onSelectHandleTarget(ClipperHandleTarget.START)
                            onSeekTo(state.selectionStartMs)
                        }
                    )
                    TimeBadge(
                        label = "OUT",
                        time = formatTimecodeMs(state.selectionEndMs, includeTenths = true),
                        active = state.activeHandle == ClipperHandleTarget.END,
                        onClick = {
                            onSelectHandleTarget(ClipperHandleTarget.END)
                            onSeekTo(state.selectionEndMs)
                        }
                    )
                }

                // Zoom controls (crucial for 2-hour concerts!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { onZoomChange((state.zoomLevel / 2f).coerceAtLeast(1f)) },
                        enabled = state.zoomLevel > 1f,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out", modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${state.zoomLevel.toInt()}x",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    FilledTonalIconButton(
                        onClick = { onZoomChange((state.zoomLevel * 2f).coerceAtMost(32f)) },
                        enabled = state.zoomLevel < 32f,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in", modifier = Modifier.size(16.dp))
                    }
                }
            }

            // 4. CapCut-Style Interactive Zoomable Waveform Timeline
            CapCutTimelineCanvas(
                totalDurationMs = state.totalDurationMs.coerceAtLeast(1_000L),
                currentPositionMs = state.currentPositionMs,
                selectionStartMs = state.selectionStartMs,
                selectionEndMs = state.selectionEndMs,
                zoomLevel = state.zoomLevel,
                waveformPeaks = state.waveformPeaks,
                existingSegments = state.existingSegments,
                onSeekTo = onSeekTo,
                onSelectionChange = onSelectionChange,
                onActiveHandleChange = onSelectHandleTarget,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
            )

            // 5. Quick-Mark Action Bar (Mark Start | Loop Clip | Mark End)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMarkStartAtCurrent()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.FirstPage, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mark Start", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }

                FilterChip(
                    selected = state.isLoopingSelection,
                    onClick = onToggleLoopSelection,
                    label = {
                        Text(
                            text = "Loop",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.height(44.dp)
                )

                FilledTonalButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMarkEndAtCurrent()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Text("Mark End", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.LastPage, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            // 6. Precision Nudge Panel (Target Selector + Fine Increment Buttons)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Fine Nudge",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ClipperHandleTarget.entries.forEach { target ->
                                val selected = state.activeHandle == target
                                Surface(
                                    onClick = { onSelectHandleTarget(target) },
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        text = target.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val deltas = listOf(
                            "-5s" to -5_000L,
                            "-1s" to -1_000L,
                            "-0.2s" to -200L,
                            "+0.2s" to 200L,
                            "+1s" to 1_000L,
                            "+5s" to 5_000L
                        )
                        deltas.forEach { (label, deltaMs) ->
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNudgeActiveTarget(deltaMs)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveSheet) {
        SaveSegmentBottomSheet(
            state = state,
            onDraftTitleChange = onDraftTitleChange,
            onDraftArtistChange = onDraftArtistChange,
            onOpenAliasPicker = onOpenAliasPicker,
            onToggleSaveAsChapter = onToggleSaveAsChapter,
            requireChapter = requireChapter,
            onToggleSaveAsClip = onToggleSaveAsClip,
            onToggleDownloadTrimmed = onToggleDownloadTrimmed,
            onExportClipVideoChange = onExportClipVideoChange,
            onConfirmSave = {
                onConfirmSaveSegment()
                showSaveSheet = false
            },
            onDismiss = { showSaveSheet = false }
        )
    }
}

@Composable
private fun TimeBadge(
    label: String,
    time: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = time,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Tactile CapCut-style waveform timeline with draggable Start/End brackets,
 * zoomed viewport centered around playhead/selection, and existing segment markers.
 */
@Composable
private fun CapCutTimelineCanvas(
    totalDurationMs: Long,
    currentPositionMs: Long,
    selectionStartMs: Long,
    selectionEndMs: Long,
    zoomLevel: Float,
    waveformPeaks: List<Float>,
    existingSegments: List<ConcertChapterUi>,
    onSeekTo: (Long) -> Unit,
    onSelectionChange: (Long, Long) -> Unit,
    onActiveHandleChange: (ClipperHandleTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var canvasWidthPx by remember { mutableFloatStateOf(1f) }
    var draggingTarget by remember { mutableStateOf<ClipperHandleTarget?>(null) }

    val changeSelection by rememberUpdatedState(onSelectionChange)
    val seek by rememberUpdatedState(onSeekTo)
    val selectHandle by rememberUpdatedState(onActiveHandleChange)
    val latestStart by rememberUpdatedState(selectionStartMs)
    val latestEnd by rememberUpdatedState(selectionEndMs)
    var frozenWindow by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    val windowDurationMs = (totalDurationMs / zoomLevel.coerceAtLeast(1f)).toLong().coerceAtLeast(5_000L)
    val naturalStart = (currentPositionMs - windowDurationMs / 2L)
        .coerceIn(0L, (totalDurationMs - windowDurationMs).coerceAtLeast(0L))
    val latestWindow by rememberUpdatedState(naturalStart to (naturalStart + windowDurationMs).coerceAtMost(totalDurationMs))
    val windowStartMs = frozenWindow?.first ?: naturalStart
    val windowEndMs = frozenWindow?.second ?: (windowStartMs + windowDurationMs).coerceAtMost(totalDurationMs)

    fun msToX(ms: Long): Float {
        val span = (windowEndMs - windowStartMs).coerceAtLeast(1L).toFloat()
        return ((ms - windowStartMs).toFloat() / span) * canvasWidthPx
    }

    fun xToMs(x: Float, window: Pair<Long, Long>): Long {
        val fraction = (x / canvasWidthPx).coerceIn(0f, 1f)
        return window.first + (fraction * (window.second - window.first)).toLong()
    }

    val bgColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val waveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val selectedWaveColor = MaterialTheme.colorScheme.primary
    val selectionFillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val handleColor = MaterialTheme.colorScheme.primary
    val handleGripColor = MaterialTheme.colorScheme.onPrimary
    val existingSegColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
    val playheadColor = MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = bgColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasWidthPx = it.width.coerceAtLeast(1).toFloat() }
                .pointerInput(totalDurationMs) {
                    detectTapGestures { offset ->
                        selectHandle(ClipperHandleTarget.PLAYHEAD)
                        seek(xToMs(offset.x, latestWindow))
                    }
                }
                .pointerInput(totalDurationMs, zoomLevel) {
                    var preview: Long? = null
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val bounds = latestWindow
                            frozenWindow = bounds
                            fun hit(time: Long) = abs(offset.x - (time - bounds.first).toFloat() /
                                (bounds.second - bounds.first).coerceAtLeast(1L) * size.width)
                            val start = hit(latestStart)
                            val end = hit(latestEnd)
                            val slop = 22.dp.toPx()
                            draggingTarget = when {
                                start <= slop && start <= end -> ClipperHandleTarget.START
                                end <= slop -> ClipperHandleTarget.END
                                else -> ClipperHandleTarget.PLAYHEAD
                            }
                            draggingTarget?.let(selectHandle)
                            preview = null
                        },
                        onDragEnd = {
                            preview?.let(seek)
                            draggingTarget = null; frozenWindow = null; preview = null
                        },
                        onDragCancel = { draggingTarget = null; frozenWindow = null; preview = null },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val time = xToMs(change.position.x, frozenWindow ?: latestWindow).coerceIn(0L, totalDurationMs)
                            when (draggingTarget) {
                                ClipperHandleTarget.START -> changeSelection(min(time, latestEnd - 1_000L).coerceAtLeast(0L), latestEnd)
                                ClipperHandleTarget.END -> changeSelection(latestStart, max(time, latestStart + 1_000L).coerceAtMost(totalDurationMs))
                                else -> { preview = time; seek(time) }
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padTop = 18.dp.toPx()
                val padBottom = 14.dp.toPx()
                val trackTop = padTop
                val trackHeight = size.height - padTop - padBottom

                // Draw existing saved segments as muted background blocks
                existingSegments.forEach { seg ->
                    val sX = msToX(seg.startMs).coerceIn(0f, size.width)
                    val eX = msToX(seg.endMs).coerceIn(0f, size.width)
                    if (eX > sX) {
                        drawRoundRect(
                            color = existingSegColor,
                            topLeft = Offset(sX, trackTop),
                            size = Size(eX - sX, trackHeight),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }
                }

                // Draw waveform bars
                val selStartX = msToX(selectionStartMs)
                val selEndX = msToX(selectionEndMs)
                if (waveformPeaks.isEmpty()) {
                    // Ruler for sources without waveform analysis. No fabricated audio peaks.
                    for (i in 0..24) {
                        val x = i * size.width / 24
                        val tick = if (i % 6 == 0) 12.dp else 6.dp
                        drawLine(waveColor, Offset(x, trackTop), Offset(x, trackTop + tick.toPx()), 1.dp.toPx())
                    }
                    drawLine(waveColor, Offset(0f, trackTop + trackHeight / 2), Offset(size.width, trackTop + trackHeight / 2))
                } else {
                    val step = size.width / 96
                    repeat(96) { index ->
                        val x = (index + .5f) * step
                        val time = windowStartMs + (windowEndMs - windowStartMs) * index / 96
                        val peak = (time.toDouble() / totalDurationMs * waveformPeaks.lastIndex).toInt().coerceIn(0, waveformPeaks.lastIndex)
                        val height = trackHeight * .8f * waveformPeaks[peak].coerceIn(.02f, 1f)
                        drawLine(if (x in selStartX..selEndX) selectedWaveColor else waveColor,
                            Offset(x, trackTop + (trackHeight - height) / 2), Offset(x, trackTop + (trackHeight + height) / 2), step * .6f)
                    }
                }

                // Draw active selection bracket box + thick CapCut grab handles
                val clampedStartX = selStartX.coerceIn(0f, size.width)
                val clampedEndX = selEndX.coerceIn(0f, size.width)
                val handleWidth = 14.dp.toPx()

                if (clampedEndX > clampedStartX) {
                    drawRect(
                        color = selectionFillColor,
                        topLeft = Offset(clampedStartX, trackTop),
                        size = Size(clampedEndX - clampedStartX, trackHeight)
                    )
                    // Top & bottom selection border bars
                    val borderH = 3.dp.toPx()
                    drawRect(
                        color = handleColor,
                        topLeft = Offset(clampedStartX, trackTop),
                        size = Size(clampedEndX - clampedStartX, borderH)
                    )
                    drawRect(
                        color = handleColor,
                        topLeft = Offset(clampedStartX, trackTop + trackHeight - borderH),
                        size = Size(clampedEndX - clampedStartX, borderH)
                    )
                }

                // Left [Start] handle
                if (selStartX in -handleWidth..(size.width + handleWidth)) {
                    drawRoundRect(
                        color = handleColor,
                        topLeft = Offset(selStartX - handleWidth / 2f, trackTop),
                        size = Size(handleWidth, trackHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawLine(
                        color = handleGripColor,
                        start = Offset(selStartX, trackTop + trackHeight * 0.32f),
                        end = Offset(selStartX, trackTop + trackHeight * 0.68f),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Right [End] handle
                if (selEndX in -handleWidth..(size.width + handleWidth)) {
                    drawRoundRect(
                        color = handleColor,
                        topLeft = Offset(selEndX - handleWidth / 2f, trackTop),
                        size = Size(handleWidth, trackHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawLine(
                        color = handleGripColor,
                        start = Offset(selEndX, trackTop + trackHeight * 0.32f),
                        end = Offset(selEndX, trackTop + trackHeight * 0.68f),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Playhead needle + top cap triangle
                val playheadX = msToX(currentPositionMs).coerceIn(0f, size.width)
                drawLine(
                    color = playheadColor,
                    start = Offset(playheadX, 6.dp.toPx()),
                    end = Offset(playheadX, size.height - 6.dp.toPx()),
                    strokeWidth = 2.5.dp.toPx()
                )
                val cap = Path().apply {
                    moveTo(playheadX, 15.dp.toPx())
                    lineTo(playheadX - 6.dp.toPx(), 5.dp.toPx())
                    lineTo(playheadX + 6.dp.toPx(), 5.dp.toPx())
                    close()
                }
                drawPath(cap, color = playheadColor)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveSegmentBottomSheet(
    state: SegmentClipperUiState,
    onDraftTitleChange: (String) -> Unit,
    onDraftArtistChange: (String) -> Unit,
    onOpenAliasPicker: () -> Unit,
    onToggleSaveAsChapter: (Boolean) -> Unit,
    requireChapter: Boolean,
    onToggleSaveAsClip: (Boolean) -> Unit,
    onToggleDownloadTrimmed: (Boolean) -> Unit,
    onExportClipVideoChange: (Boolean) -> Unit,
    onConfirmSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Save Song Segment",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${formatTimecodeMs(state.selectionStartMs)}  →  ${formatTimecodeMs(state.selectionEndMs)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = formatTimecodeMs((state.selectionEndMs - state.selectionStartMs).coerceAtLeast(0L)),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            OutlinedTextField(
                value = state.draftTitle,
                onValueChange = onDraftTitleChange,
                label = { Text("Song Title") },
                placeholder = { Text("e.g., Vivarium (Live)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.draftArtist,
                onValueChange = onDraftArtistChange,
                label = { Text("Artist") },
                placeholder = { Text("e.g., Ado") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Linked YouTube Music Alias Card
            Surface(
                onClick = onOpenAliasPicker,
                shape = RoundedCornerShape(20.dp),
                color = if (state.draftLinkedAlias != null) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.draftLinkedAlias != null) {
                        SmartImage(
                            model = state.draftLinkedAlias.targetArtworkUrl,
                            contentDescription = state.draftLinkedAlias.targetTitle,
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.draftLinkedAlias?.targetTitle ?: "Link studio track",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.draftLinkedAlias?.let {
                                "${it.targetArtist} · Local listening stats"
                            } ?: "Find a studio track to group your listening stats",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }

            // Save Mode Options
            if (!requireChapter) SaveModeOptionCard(
                icon = Icons.Rounded.BookmarkAdd,
                title = "Keep as chapter on full concert",
                subtitle = "Shows a seekbar marker and counts qualifying listens locally",
                checked = state.saveAsConcertChapter,
                onCheckedChange = onToggleSaveAsChapter
            )

            SaveModeOptionCard(
                icon = Icons.Rounded.PlaylistAdd,
                title = "Save as standalone song clip",
                subtitle = "Makes this section playable from Saved clips",
                checked = state.saveAsStandaloneClip,
                onCheckedChange = onToggleSaveAsClip
            )

            SaveModeOptionCard(
                icon = Icons.Rounded.Download,
                title = "Save trimmed clip offline",
                subtitle = "Exports just this selection from the source file",
                checked = state.downloadTrimmedClip,
                onCheckedChange = onToggleDownloadTrimmed
            )
            if (state.downloadTrimmedClip && state.hasVideo) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !state.exportClipVideo, onClick = { onExportClipVideoChange(false) },
                        label = { Text("Audio only") })
                    FilterChip(selected = state.exportClipVideo, onClick = { onExportClipVideoChange(true) },
                        label = { Text("Video + audio") })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirmSave,
                    enabled = state.draftTitle.isNotBlank() && !state.isSaving &&
                        (state.saveAsConcertChapter || state.saveAsStandaloneClip),
                    shape = CircleShape,
                    modifier = Modifier.weight(1.4f)
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Save Segment", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveModeOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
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
            Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
