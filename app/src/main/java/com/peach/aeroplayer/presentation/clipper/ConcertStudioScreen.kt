package com.peach.aeroplayer.presentation.clipper

import android.content.Intent
import androidx.compose.ui.platform.LocalUriHandler
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.peach.aeroplayer.data.concert.ConcertListening
import com.peach.aeroplayer.data.concert.ConcertLyricsEngine
import com.peach.aeroplayer.data.concert.NativeConcertWhisper
import com.peach.aeroplayer.data.database.TrackAliasEntity
import com.peach.aeroplayer.data.database.TrackSegmentEntity
import com.peach.aeroplayer.presentation.alias.AliasPickerBottomSheet
import com.peach.aeroplayer.presentation.components.player.ChapterAwareSeekbar
import com.peach.aeroplayer.presentation.components.player.ConcertChaptersBottomSheet
import com.peach.aeroplayer.presentation.components.player.NowPlayingMediaSurface
import com.peach.aeroplayer.presentation.components.player.SongVideoModeToggle
import com.peach.aeroplayer.presentation.online.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConcertStudioScreen(onBack: () -> Unit, onPlayInStudio: () -> Unit, viewModel: ConcertStudioViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val offlineCopies by viewModel.repository.offlineCopies.collectAsStateWithLifecycle()
    val clipPlaylists by viewModel.repository.clipPlaylists.collectAsStateWithLifecycle()
    val segments by viewModel.repository.segments.collectAsStateWithLifecycle(initialValue = emptyList())
    val aliasRows by viewModel.repository.aliases.collectAsStateWithLifecycle(initialValue = emptyList())
    val suggestionsEnabled by viewModel.preferences.aliasAutoSuggestEnabled.collectAsStateWithLifecycle(true)
    val suggestionCount by viewModel.preferences.aliasSuggestionCount.collectAsStateWithLifecycle(5)
    val showMarkers by viewModel.preferences.showSeekbarChapters.collectAsStateWithLifecycle(true)
    val preferredMode by viewModel.preferences.defaultMediaMode.collectAsStateWithLifecycle("VIDEO")
    val threshold by viewModel.preferences.segmentScrobbleThresholdPercent.collectAsStateWithLifecycle(50)
    var parentKey by rememberSaveable { mutableStateOf<String?>(null) }
    var parentTitle by rememberSaveable { mutableStateOf("") }
    var queuedList by rememberSaveable { mutableStateOf<String?>(null) }
    var queuedIndex by rememberSaveable { mutableIntStateOf(0) }
    var playlistTarget by remember { mutableStateOf<TrackSegmentEntity?>(null) }
    var playlistName by remember { mutableStateOf("") }
    var expandedPlaylist by rememberSaveable { mutableStateOf<String?>(null) }
    var clipId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var chaptersOpen by rememberSaveable { mutableStateOf(false) }
    var sourcesOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var generatorOpen by rememberSaveable { mutableStateOf(false) }
    var knownLyrics by remember { mutableStateOf("") }
    var generatorStatus by remember { mutableStateOf<String?>(null) }
    var generatorError by remember { mutableStateOf<String?>(null) }
    var lyricsJob by remember { mutableStateOf<Job?>(null) }
    var modelInstalled by remember { mutableStateOf(viewModel.lyricsEngine.installed) }
    var lyricVersion by remember { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(MediaPlaybackMode.VIDEO) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var aliasState by remember { mutableStateOf<AliasPickerUiState?>(null) }
    var editAliasFor by remember { mutableStateOf<TrackSegmentEntity?>(null) }
    var selectedAlias by remember { mutableStateOf<TrackAliasEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<TrackSegmentEntity?>(null) }
    var draft by remember { mutableStateOf(SegmentClipperUiState(saveAsStandaloneClip = false)) }
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var hasVideo by remember { mutableStateOf(false) }
    var hasAudio by remember { mutableStateOf(false) }
    var pass by remember { mutableIntStateOf(0) }
    val key = parentKey
    val clip = segments.firstOrNull { it.segmentId == clipId }
    val hasItem = key != null && (clipId == null || clip != null)
    val latestQueue by rememberUpdatedState(queuedList?.let { clipPlaylists[it] }.orEmpty())
    val latestSegments by rememberUpdatedState(segments)
    val latestOnPlay by rememberUpdatedState(onPlayInStudio)
    val latestClip by rememberUpdatedState(clip)
    val parentSegments = remember(segments, key) { segments.filter { it.parentSourceUri == key } }
    val aliasMap = remember(aliasRows) { aliasRows.associateBy { it.sourceKey } }
    val chapterUi = remember(parentSegments, aliasMap) { parentSegments.map { it.chapter(aliasMap["clip://${it.segmentId}"]) } }
    val active = if (clipId == null) chapterUi.firstOrNull { position >= it.startMs && position < it.endMs } else null

    val player = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
        }
    }
    val latestDraft by rememberUpdatedState(draft)
    val listening = remember(key, clipId, pass) { ConcertListening(threshold) }
    SideEffect { listening.thresholdPercent = threshold }
    val currentListening by rememberUpdatedState(listening)
    DisposableEffect(player, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                hasVideo = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }
                hasAudio = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
            }
            override fun onPlayerError(playerError: PlaybackException) {
                error = "Could not play this file (${playerError.errorCodeName}). Reopen the original media or try a different file."
                currentListening.discontinuity()
            }
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                currentListening.discontinuity()
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && latestClip != null && queuedList != null) {
                    val nextIndex = queuedIndex + 1
                    val next = latestQueue.getOrNull(nextIndex)?.let { id -> latestSegments.firstOrNull { it.segmentId == id } }
                    if (next != null) {
                        queuedIndex = nextIndex
                        parentKey = next.parentSourceUri
                        clipId = next.segmentId
                        pass++
                    } else queuedList = null
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (!isPlaying) currentListening.discontinuity()
            }
        }
        lifecycle.addObserver(observer)
        player.addListener(listener)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(key, clip?.segmentId) {
        player.stop()
        player.clearMediaItems()
        duration = 0
        position = 0
        hasVideo = false
        hasAudio = false
        error = null
        if (key != null && hasItem) {
            try {
                val item = if (clip != null) viewModel.repository.item(clip)
                    else MediaItem.fromUri(viewModel.repository.resolveSource(key))
                player.setMediaItem(item)
                player.prepare()
                if (queuedList != null && clip != null) {
                    generatorOpen = false
                    showLyrics = false
                    fullscreen = false
                    latestOnPlay()
                    player.play()
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { error = "Open the concert again from Files to restore access." }
        }
    }
    LaunchedEffect(player, mode, editing, hasAudio, key, clipId) {
        // Keep the video track enabled for silent files and when the editor is open.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, hasAudio && mode == MediaPlaybackMode.SONG && !editing)
            .build()
    }
    LaunchedEffect(player, key, clip, listening, parentSegments, editing, hasAudio, draft.isLoopingSelection) {
        listening.discontinuity()
        while (true) {
            duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            position = player.currentPosition.coerceAtLeast(0L)
            if (editing && draft.isLoopingSelection && player.isPlaying && position >= latestDraft.selectionEndMs) {
                player.seekTo(latestDraft.selectionStartMs)
            }
            val range = listening.sample(position, SystemClock.elapsedRealtime(), player.isPlaying && !editing && hasAudio, player.playbackParameters.speed)
            if (range != null) {
                if (clip != null) {
                    listening.account(clip.segmentId, 0, clip.durationMs, range)?.let { heard -> viewModel.record(clip, heard) }
                } else {
                    parentSegments.forEach { segment ->
                        listening.account(segment.segmentId, segment.startMs, segment.endMs, range)?.let { viewModel.record(segment, it) }
                    }
                }
            }
            delay(100)
        }
    }
    fun tell(message: String) { scope.launch { snackbar.showSnackbar(message) } }
    fun task(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { tell(failure.message?.take(160) ?: "That action could not be completed") }
            finally { busy = false }
        }
    }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && lyricsJob?.isActive != true) {
            generatorError = null
            lyricsJob = scope.launch {
                generatorStatus = "Copying and verifying the 3.1 GB F16 model…"
                try { viewModel.lyricsEngine.install(uri); modelInstalled = viewModel.lyricsEngine.installed }
                catch (cancel: CancellationException) { throw cancel }
                catch (failure: Exception) { generatorError = failure.message ?: "Could not install the model" }
                finally { generatorStatus = null }
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            parentTitle = viewModel.repository.displayName(uri)
            parentKey = uri.toString()
            clipId = null
            mode = if (preferredMode == "AUDIO") MediaPlaybackMode.SONG else MediaPlaybackMode.VIDEO
            pass++
        }
    }
    val lyricsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = latestClip
        if (uri != null && target != null) task {
            val input = viewModel.readLyrics(uri)
            viewModel.repository.saveLyrics(target, input)
            lyricVersion++
            showLyrics = true
            tell("Synced lyrics saved for this clip")
        }
    }
    fun leavePlayer() {
        queuedList = null; player.stop(); clipId = null; parentKey = null; fullscreen = false; showLyrics = false
    }
    fun seek(ms: Long) {
        currentListening.discontinuity()
        player.seekTo(ms.coerceIn(0L, duration.coerceAtLeast(0L)))
    }
    fun togglePlay() {
        when {
            player.isPlaying || player.playWhenReady && player.playbackState == Player.STATE_BUFFERING -> player.pause()
            player.playbackState == Player.STATE_IDLE && player.playerError != null -> { onPlayInStudio(); error = null; player.prepare(); player.play() }
            else -> {
                onPlayInStudio()
                if (player.playbackState == Player.STATE_ENDED) { pass++; player.seekTo(0) }
                player.play()
            }
        }
    }
    fun openEditor() {
        if (duration < 1_000 || key == null || clipId != null) return
        player.pause()
        val start = position.coerceIn(0L, duration - 1_000)
        draft = SegmentClipperUiState(parentSourceUri = key, parentTitle = parentTitle, hasVideo = hasVideo,
            totalDurationMs = duration, selectionStartMs = start, selectionEndMs = (start + 30_000).coerceAtMost(duration),
            saveAsStandaloneClip = false)
        selectedAlias = null
        editing = true
    }
    fun updateSelection(start: Long, end: Long) {
        if (duration < 1_000) return
        val first = start.coerceIn(0L, duration - 1_000)
        draft = draft.copy(selectionStartMs = first, selectionEndMs = end.coerceIn(first + 1_000, duration))
    }
    fun openAlias(segment: TrackSegmentEntity?) {
        val current = segment?.let { aliasMap["clip://${it.segmentId}"] } ?: selectedAlias.takeIf { segment == null }
        editAliasFor = segment
        val title = segment?.title ?: draft.draftTitle
        val artist = segment?.artist ?: draft.draftArtist
        aliasState = AliasPickerUiState(sourceKey = segment?.let { "clip://${it.segmentId}" }.orEmpty(),
            sourceTitle = title, sourceArtist = artist, currentAlias = current?.ui(), mergeLocalStats = current?.mergeLocalStats ?: true,
            autoSuggestEnabled = suggestionsEnabled, suggestionCount = suggestionCount, reportToYtm = false)
    }
    LaunchedEffect(aliasState?.sourceKey, aliasState?.sourceTitle, suggestionsEnabled, suggestionCount) {
        val initial = aliasState ?: return@LaunchedEffect
        aliasState = initial.copy(autoSuggestEnabled = suggestionsEnabled, suggestionCount = suggestionCount,
            isLoadingSuggestions = suggestionsEnabled, suggestions = emptyList(), errorMessage = null)
        if (suggestionsEnabled) {
            try {
                val rows = viewModel.suggestions(initial.sourceTitle, initial.sourceArtist, suggestionCount, true)
                aliasState = aliasState?.copy(suggestions = rows, isLoadingSuggestions = false)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { aliasState = aliasState?.copy(isLoadingSuggestions = false, errorMessage = "Could not search your local library") }
        }
    }
    LaunchedEffect(aliasState?.sourceKey, aliasState?.manualQuery) {
        val query = aliasState?.manualQuery?.trim().orEmpty()
        if (query.isBlank()) return@LaunchedEffect
        aliasState = aliasState?.copy(isSearchingManual = true, manualResults = emptyList(), errorMessage = null)
        delay(250)
        try {
            val rows = viewModel.suggestions(query, "", 30, false)
            aliasState = aliasState?.copy(manualResults = rows, isSearchingManual = false)
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { aliasState = aliasState?.copy(isSearchingManual = false, errorMessage = "Could not search your local library") }
    }
    fun closeStudio() {
        when {
            settingsOpen -> settingsOpen = false
            aliasState != null -> aliasState = null
            fullscreen -> fullscreen = false
            editing -> { editing = false; player.pause() }
            key != null -> leavePlayer()
            else -> onBack()
        }
    }
    BackHandler(enabled = key != null || settingsOpen || aliasState != null, onBack = ::closeStudio)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        if (editing && key != null) {
            SegmentClipperScreen(
                state = draft.copy(totalDurationMs = duration, currentPositionMs = position, isPlaying = playing,
                    existingSegments = chapterUi, draftLinkedAlias = selectedAlias?.ui(), isSaving = busy),
                player = player,
                onNavigateBack = { editing = false; player.pause() },
                onTogglePlayPause = ::togglePlay, onSeekTo = ::seek, onSelectionChange = ::updateSelection,
                onMarkStartAtCurrent = { updateSelection(position.coerceAtMost(draft.selectionEndMs - 1_000), draft.selectionEndMs) },
                onMarkEndAtCurrent = { updateSelection(draft.selectionStartMs, position) },
                onToggleLoopSelection = {
                    val enable = !draft.isLoopingSelection
                    draft = draft.copy(isLoopingSelection = enable)
                    if (enable && (position < draft.selectionStartMs || position >= draft.selectionEndMs)) seek(draft.selectionStartMs)
                },
                onSelectHandleTarget = { draft = draft.copy(activeHandle = it) },
                onNudgeActiveTarget = { delta -> when (draft.activeHandle) {
                    ClipperHandleTarget.START -> updateSelection((draft.selectionStartMs + delta).coerceAtMost(draft.selectionEndMs - 1_000), draft.selectionEndMs)
                    ClipperHandleTarget.END -> updateSelection(draft.selectionStartMs, draft.selectionEndMs + delta)
                    ClipperHandleTarget.PLAYHEAD -> seek(position + delta)
                } },
                onZoomChange = { draft = draft.copy(zoomLevel = it) },
                onSelectExistingSegment = { seek(it.startMs) },
                onDraftTitleChange = { draft = draft.copy(draftTitle = it.take(180)) },
                onDraftArtistChange = { draft = draft.copy(draftArtist = it.take(180)) },
                onOpenAliasPicker = { openAlias(null) },
                onToggleSaveAsChapter = { draft = draft.copy(saveAsConcertChapter = it) },
                onToggleSaveAsClip = { draft = draft.copy(saveAsStandaloneClip = it) },
                onToggleDownloadTrimmed = { draft = draft.copy(downloadTrimmedClip = it) },
                onExportClipVideoChange = { draft = draft.copy(exportClipVideo = it) },
                onConfirmSaveSegment = {
                    val captured = draft
                    val alias = selectedAlias
                    task {
                        require(duration >= captured.selectionEndMs) { "Wait for the file to load" }
                        val id = UUID.randomUUID()
                        val row = TrackSegmentEntity(id.toString(), key, id.mostSignificantBits or Long.MIN_VALUE,
                            captured.draftTitle.trim(), captured.draftArtist.trim(), captured.selectionStartMs,
                            captured.selectionEndMs, captured.saveAsStandaloneClip || captured.downloadTrimmedClip, createdAtMs = System.currentTimeMillis())
                        viewModel.repository.saveSegment(row, alias)
                        player.pause()
                        editing = false
                        if (captured.downloadTrimmedClip) {
                            try { viewModel.repository.exportClip(row, includeVideo = captured.hasVideo && captured.exportClipVideo); tell("Chapter and offline clip saved") }
                            catch (cancel: CancellationException) { throw cancel }
                            catch (_: Exception) { tell("Chapter saved. Clip export failed; you can still play it from the original file.") }
                        } else tell("Chapter saved")
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) }, requireChapter = true
            )
        } else {
            Scaffold(topBar = {
                CenterAlignedTopAppBar(title = { Text(if (key == null) "Concert Studio" else clip?.title ?: parentTitle, maxLines = 1) },
                    navigationIcon = { IconButton(onClick = ::closeStudio) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                    actions = { TextButton(onClick = { settingsOpen = true }) { Text("Options") } })
            }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (key == null) {
                        Text("Make a setlist out of a concert", style = MaterialTheme.typography.headlineSmall)
                        Text("Open an audio or video file you can access. Mark songs, keep chapters on the full concert, and link versions for local listening stats.")
                        Button(enabled = !busy, onClick = { filePicker.launch(arrayOf("video/*", "audio/*")) }) { Text("Open concert file") }
                        OutlinedButton(onClick = { sourcesOpen = true }) { Text("Online Sources") }
                        if (offlineCopies.isNotEmpty()) Text("Offline concerts", style = MaterialTheme.typography.titleLarge)
                        offlineCopies.forEach { copy ->
                            ElevatedCard(onClick = { parentKey = copy.sourceUri; parentTitle = copy.title; clipId = null; pass++ }, enabled = !busy) {
                                Text(copy.title, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        if (clipPlaylists.isNotEmpty()) Text("Clip playlists", style = MaterialTheme.typography.titleLarge)
                        clipPlaylists.forEach { (name, ids) ->
                            val rows = ids.mapNotNull { id -> segments.firstOrNull { it.segmentId == id } }
                            ElevatedCard {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text(name, style = MaterialTheme.typography.titleMedium)
                                    Row {
                                        TextButton(enabled = rows.isNotEmpty() && !busy, onClick = {
                                            queuedList = name; queuedIndex = ids.indexOf(rows.first().segmentId)
                                            parentKey = rows.first().parentSourceUri; clipId = rows.first().segmentId; pass++
                                        }) { Text("Play playlist") }
                                        TextButton(onClick = { expandedPlaylist = if (expandedPlaylist == name) null else name }) {
                                            Text(if (expandedPlaylist == name) "Hide clips" else "${rows.size} clips")
                                        }
                                    }
                                    if (expandedPlaylist == name) rows.forEach { row ->
                                        ListItem(headlineContent = { Text(row.title) }, trailingContent = {
                                            TextButton(enabled = !busy, onClick = { task { viewModel.repository.changePlaylist(name, row.segmentId, false) } }) { Text("Remove") }
                                        })
                                    }
                                }
                            }
                        }
                        if (segments.isNotEmpty()) Text("Saved chapters & clips", style = MaterialTheme.typography.titleLarge)
                        segments.forEach { row ->
                            val linked = aliasMap["clip://${row.segmentId}"]
                            ElevatedCard {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(row.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${formatTimecodeMs(row.startMs)} – ${formatTimecodeMs(row.endMs)}" + if (row.trimmedLocalPath != null) " · Offline clip" else "", style = MaterialTheme.typography.bodySmall)
                                    if (linked != null) Text("Linked locally to ${linked.targetTitle}", style = MaterialTheme.typography.bodySmall)
                                    Row {
                                        if (row.savedAsStandaloneClip || row.trimmedLocalPath != null) TextButton(enabled = !busy, onClick = {
                                            parentKey = row.parentSourceUri; parentTitle = row.title; clipId = row.segmentId; pass++
                                        }) { Text("Play clip") }
                                        TextButton(enabled = !busy, onClick = {
                                            parentKey = row.parentSourceUri; parentTitle = "Full concert"; clipId = null; pass++
                                        }) { Text("Open concert") }
                                    }
                                    Row {
                                        if (row.trimmedLocalPath == null) TextButton(enabled = !busy, onClick = { task { viewModel.repository.exportClip(row); tell("Offline audio saved") } }) { Text("Save offline audio") }
                                        TextButton(enabled = !busy, onClick = { openAlias(row) }) { Text("Link song") }
                                        TextButton(enabled = !busy, onClick = { pendingDelete = row }) { Text("Delete") }
                                    }
                                    if (row.savedAsStandaloneClip || row.trimmedLocalPath != null) Row {
                                        TextButton(enabled = !busy, onClick = { playlistName = ""; playlistTarget = row }) { Text("Add to clip playlist") }
                                    }
                                }
                            }
                        }
                    } else {
                        if (hasVideo && hasAudio) SongVideoModeToggle(mode, { mode = it }, Modifier.align(Alignment.CenterHorizontally))
                        NowPlayingMediaSurface(artworkModel = null, mode = if (hasVideo && (!hasAudio || mode == MediaPlaybackMode.VIDEO)) MediaPlaybackMode.VIDEO else MediaPlaybackMode.SONG,
                            player = if (fullscreen) null else player, activeSegment = active,
                            onOpenFullscreenVideo = { fullscreen = true }, onOpenClipper = ::openEditor,
                            onActiveSegmentClick = { chaptersOpen = true },
                            modifier = Modifier.fillMaxWidth(), showClipAction = clipId == null && duration > 0)
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        ChapterAwareSeekbar(position, duration, if (clipId == null) chapterUi else emptyList(), showMarkers, ::seek, { chaptersOpen = true })
                        FilledIconButton(onClick = ::togglePlay, enabled = hasItem && (duration > 0L || error != null), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play")
                        }
                        if (clip != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = { showLyrics = true }) { Text("Lyrics") }
                                OutlinedButton(enabled = !busy, onClick = { lyricsPicker.launch(arrayOf("text/*", "application/octet-stream")) }) { Text("Import LRC") }
                            }
                            TextButton(enabled = !busy, onClick = {
                                player.pause(); knownLyrics = ""; generatorError = null; generatorOpen = true
                            }) { Text("Generate synced lyrics") }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = ::openEditor, enabled = duration >= 1_000 && !busy) {
                                    Icon(Icons.Rounded.ContentCut, null); Spacer(Modifier.width(8.dp)); Text("Mark a song")
                                }
                                OutlinedButton(onClick = { chaptersOpen = true }) { Text("Chapters") }
                            }
                            if (offlineCopies.none { it.sourceUri == key }) TextButton(enabled = !busy, onClick = {
                                task {
                                    viewModel.repository.importCopy(Uri.parse(key), parentTitle)
                                    tell("Full concert saved offline. Existing timestamps still work.")
                                }
                            }) { Text("Keep entire concert offline") }
                            else TextButton(enabled = !busy, onClick = { viewModel.requestOfflineRemoval(key) }) { Text("Manage offline copy") }
                        }
                    }
                }
            }
        }
    }
    if (sourcesOpen) ConcertSourcesPanel(
        viewModel, onOpenMediaFile = { filePicker.launch(arrayOf("video/*", "audio/*")) },
        onPlayInStudio = { player.pause(); onPlayInStudio() }, onClose = { sourcesOpen = false }
    )
    if (chaptersOpen && key != null) ConcertChaptersBottomSheet(parentTitle, chapterUi, active?.segmentId,
        { seek(it.startMs) }, { ui -> chaptersOpen = false; parentSegments.firstOrNull { it.segmentId == ui.segmentId }?.let(::openAlias) },
        ::openEditor, { chaptersOpen = false })
    if (fullscreen && key != null && hasVideo) ConcertFullscreen(player, ::togglePlay) { fullscreen = false }
    if (showLyrics && clip != null) androidx.compose.runtime.key(clip.segmentId, lyricVersion) { ConcertLyricsSheet(clip, viewModel.repository, position, ::seek, { showLyrics = false }) }
    if (generatorOpen && clip != null) {
        val available = NativeConcertWhisper.available
        AlertDialog(
            onDismissRequest = { if (generatorStatus == null) generatorOpen = false },
            title = { Text("Generate synced lyrics") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Whisper Large-v3 · Full F16", style = MaterialTheme.typography.titleMedium)
                    Text("Processing stays on this phone. Singing, crowd noise, and repeated choruses can affect accuracy. Clips up to 10 minutes.")
                    if (!available) Text("This APK was built without the arm64 Whisper engine. See the optional native build instructions, or import an Enhanced LRC instead.")
                    else if (!modelInstalled) {
                        Text("Install the verified 3.1 GB model once. After that, generation works offline.")
                        TextButton(enabled = generatorStatus == null, onClick = {
                            runCatching { uriHandler.openUri(ConcertLyricsEngine.MODEL_URL) }
                                .onFailure { generatorError = "Could not open the model download" }
                        }) { Text("Open model download") }
                        OutlinedButton(enabled = generatorStatus == null, onClick = { modelPicker.launch(arrayOf("*/*")) }) { Text("Choose downloaded model") }
                    } else {
                        OutlinedTextField(knownLyrics, { knownLyrics = it.take(16_000) },
                            label = { Text("Known lyrics (optional)") },
                            supportingText = { Text("Paste the sung lyrics to match their words, or leave blank to transcribe from audio.") },
                            modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5, enabled = generatorStatus == null)
                    }
                    generatorStatus?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(it) }
                    generatorError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = available && modelInstalled && generatorStatus == null && lyricsJob?.isActive != true, onClick = {
                    val pasted = knownLyrics.trim().takeIf { it.isNotEmpty() }
                    generatorError = null
                    lyricsJob = scope.launch {
                        generatorStatus = "Reading the saved clip…"
                        try {
                            val audio = viewModel.repository.lyricsInput(clip)
                            val result = viewModel.lyricsEngine.generate(audio.uri, audio.startMs, audio.endMs, pasted) { generatorStatus = it }
                            viewModel.repository.saveLyrics(clip, result, if (pasted == null) "concert_whisper_f16" else "concert_whisper_matched")
                            generatorOpen = false
                            lyricVersion++
                            showLyrics = true
                            tell("Synced lyrics saved")
                        } catch (cancel: CancellationException) { throw cancel }
                        catch (failure: Exception) { generatorError = failure.message ?: "Could not generate lyrics" }
                        finally { generatorStatus = null }
                    }
                }) { Text(if (knownLyrics.isBlank()) "Transcribe" else "Match & sync") }
            },
            dismissButton = { TextButton(onClick = {
                if (generatorStatus != null) lyricsJob?.cancel() else generatorOpen = false
            }) { Text(if (generatorStatus != null) "Cancel" else "Close") } }
        )
    }
    if (settingsOpen) ConcertStudioOptions(suggestionsEnabled, suggestionCount, showMarkers, threshold,
        viewModel::suggestionsEnabled, viewModel::suggestionCount, viewModel::chaptersEnabled, viewModel::threshold) { settingsOpen = false }
    if (!settingsOpen) aliasState?.let { state ->
        AliasPickerBottomSheet(state, onSelectCandidate = { candidate ->
            val row = TrackAliasEntity(state.sourceKey, candidate.ytmVideoId, candidate.title, candidate.artist,
                candidate.album, targetDurationMs = candidate.durationMs, mergeLocalStats = state.mergeLocalStats,
                reportToYtm = false, createdAtMs = System.currentTimeMillis())
            val target = editAliasFor
            if (target == null) { selectedAlias = row; aliasState = null }
            else task { viewModel.repository.saveSegment(target, row); aliasState = null; tell("Linked for local listening stats") }
        }, onManualQueryChange = { aliasState = aliasState?.copy(manualQuery = it.take(180), manualResults = emptyList()) },
            onSubmitManualSearch = {}, onToggleMergeStats = { aliasState = aliasState?.copy(mergeLocalStats = it) },
            onToggleReportToYtm = {}, onClearAlias = {
                val target = editAliasFor
                if (target == null) { selectedAlias = null; aliasState = null }
                else task { viewModel.repository.saveSegment(target, null); aliasState = null }
            }, onOpenSuggestionSettings = { settingsOpen = true }, onDismiss = { aliasState = null }, localLibraryOnly = true)
    }
    playlistTarget?.let { target ->
        AlertDialog(onDismissRequest = { playlistTarget = null }, title = { Text("Add to clip playlist") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 340.dp)) {
                clipPlaylists.keys.forEach { name ->
                    TextButton(onClick = { playlistName = name }) { Text(name) }
                }
                OutlinedTextField(playlistName, { playlistName = it.take(80) }, label = { Text("Playlist name") }, singleLine = true)
            }
        }, confirmButton = { TextButton(enabled = playlistName.isNotBlank() && !busy, onClick = {
            val name = playlistName
            playlistTarget = null
            task { viewModel.repository.changePlaylist(name, target.segmentId, true); tell("Added to $name") }
        }) { Text("Add") } }, dismissButton = { TextButton(onClick = { playlistTarget = null }) { Text("Cancel") } })
    }
    pendingDelete?.let { row ->
        AlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("Delete ${row.title}?") },
            text = { Text("This removes the timestamp, its linked song, lyrics, and any trimmed copy. Your original concert file is untouched.") },
            confirmButton = { TextButton(onClick = { pendingDelete = null; task { viewModel.repository.removeSegment(row) } }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } })
    }
    val removeUri by viewModel.removeOffline.collectAsStateWithLifecycle()
    removeUri?.let { uri ->
        AlertDialog(onDismissRequest = { viewModel.requestOfflineRemoval(null) }, title = { Text("Remove full offline copy?") },
            text = { Text("Saved chapters and any separately trimmed audio remain. You’ll need the original file to play the whole concert again.") },
            confirmButton = { TextButton(onClick = { viewModel.requestOfflineRemoval(null); task { player.stop(); viewModel.repository.removeCopy(uri); leavePlayer() } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { viewModel.requestOfflineRemoval(null) }) { Text("Cancel") } })
    }
}

private fun TrackSegmentEntity.chapter(alias: TrackAliasEntity?) = ConcertChapterUi(segmentId, title, artist, startMs, endMs,
    alias?.targetTitle, savedAsStandaloneClip, trimmedLocalPath != null)
private fun TrackAliasEntity.ui() = LinkedAliasUi(sourceKey, targetYtmVideoId, targetTitle, targetArtist, targetArtworkUrl, mergeLocalStats, false)
