package com.peach.aeroplayer.presentation.clipper

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.peach.aeroplayer.data.concert.ConcertMediaRepository
import com.peach.aeroplayer.data.database.TrackSegmentEntity
import com.peach.aeroplayer.data.preferences.LyricsWordHighlightStyle
import com.peach.aeroplayer.presentation.components.SyncedWordFlow
import com.peach.aeroplayer.presentation.components.buildLyricClusters
import com.peach.aeroplayer.utils.LyricsUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
internal fun ConcertFullscreen(player: Player, onTogglePlayback: () -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onClose) { Text("Exit fullscreen", color = Color.White) }
                TextButton(onClick = onTogglePlayback) { Text("Play / pause", color = Color.White) }
            }
            AndroidView(factory = { context -> PlayerView(context).apply {
                layoutParams = ViewGroup.LayoutParams(-1, -1)
                this.player = player
                useController = false
            } }, modifier = Modifier.fillMaxWidth().weight(1f), onRelease = { it.player = null }, update = { it.player = player })
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConcertLyricsSheet(segment: TrackSegmentEntity, repository: ConcertMediaRepository, position: Long,
    onSeek: (Long) -> Unit, onClose: () -> Unit) {
    var loading by remember { mutableStateOf(true) }
    val lines by produceState(initialValue = emptyList<com.peach.aeroplayer.data.model.SyncedLine>(), segment.segmentId) {
        try { value = withContext(Dispatchers.Default) { LyricsUtils.parseLyrics(repository.lyrics(segment)).synced.orEmpty() } }
        finally { loading = false }
    }
    val positionState = rememberUpdatedState(position)
    val active = lines.indexOfLast { it.time.toLong() <= position }
    val listState = rememberLazyListState()
    LaunchedEffect(active) { if (active >= 0) listState.animateScrollToItem(active) }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Text(segment.title, style = MaterialTheme.typography.headlineSmall)
            if (loading) Text("Loading lyrics…")
            else if (lines.isEmpty()) Text("Import a synced LRC for this performance. Enhanced LRC adds word-by-word highlighting.")
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 430.dp), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(lines) { index, line ->
                    val clusters = remember(line) { buildLyricClusters(line.words) }
                    val colors = MaterialTheme.colorScheme
                    Surface(onClick = { onSeek(line.time.toLong()) }, shape = MaterialTheme.shapes.medium,
                        color = if (index == active) colors.primaryContainer else colors.surfaceContainer) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            if (clusters != null && index == active) SyncedWordFlow(clusters, { positionState.value },
                                line.time.toLong(), lines.getOrNull(index + 1)?.time?.toLong() ?: segment.durationMs,
                                MaterialTheme.typography.titleMedium, FontWeight.SemiBold, false, colors.onPrimaryContainer,
                                colors.onPrimaryContainer.copy(alpha = .65f), LyricsWordHighlightStyle.DEFAULT, false, "left")
                            else Text(line.line, style = MaterialTheme.typography.titleMedium)
                            line.romanization?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConcertStudioOptions(suggestions: Boolean, count: Int, chapters: Boolean, threshold: Int,
    onSuggestions: (Boolean) -> Unit, onCount: (Int) -> Unit, onChapters: (Boolean) -> Unit,
    onThreshold: (Int) -> Unit, onDone: () -> Unit) {
    AlertDialog(onDismissRequest = onDone, title = { Text("Concert Studio options") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Suggest local studio tracks", modifier = Modifier.weight(1f).padding(top = 8.dp))
                Switch(suggestions, onSuggestions)
            }
            if (suggestions) {
                Text("Suggestions: $count")
                Slider(count.toFloat(), { onCount(it.roundToInt()) }, valueRange = 1f..10f, steps = 8)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Show seekbar chapters", modifier = Modifier.weight(1f).padding(top = 8.dp))
                Switch(chapters, onChapters)
            }
            Text("Playback coverage: $threshold%")
            Slider(threshold.coerceIn(10, 100).toFloat(), { onThreshold(it.roundToInt()) }, valueRange = 10f..100f, steps = 8)
            Text("Counts locally only. No YouTube Music listening activity is sent.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = onDone) { Text("Done") } })
}
