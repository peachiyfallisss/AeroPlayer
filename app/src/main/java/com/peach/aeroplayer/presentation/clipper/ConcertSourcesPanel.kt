package com.peach.aeroplayer.presentation.clipper

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.peach.aeroplayer.data.concert.BilibiliVideo
import com.peach.aeroplayer.data.concert.CatalogEntry
import com.peach.aeroplayer.data.concert.CatalogKind
import com.peach.aeroplayer.data.concert.CatalogPage
import com.peach.aeroplayer.data.concert.ProviderLinks
import com.peach.aeroplayer.data.concert.YoutubeSearchKind
import com.peach.aeroplayer.presentation.components.SmartImage
import com.peach.aeroplayer.presentation.online.formatTimecodeMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray

private enum class SourceTab(val title: String) { YOUTUBE("YouTube"), BILIBILI("Bilibili"), SAVED("Saved") }
private data class CatalogRequest(val label: String, val query: String = "", val playlistUrl: String? = null,
    val kind: YoutubeSearchKind = YoutubeSearchKind.VIDEOS)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConcertSourcesPanel(viewModel: ConcertStudioViewModel, onOpenMediaFile: () -> Unit,
    onPlayInStudio: () -> Unit, onClose: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var tab by remember { mutableStateOf(SourceTab.YOUTUBE) }
    var query by remember { mutableStateOf("") }
    var biliInput by remember { mutableStateOf("") }
    var savedInput by remember { mutableStateOf("") }
    var youtubeKind by remember { mutableStateOf(YoutubeSearchKind.VIDEOS) }
    // Kept in memory only. Neither saveable state nor preferences contains the key.
    var apiKey by remember { mutableStateOf("") }
    var keyDialog by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<CatalogEntry?>(null) }
    var request by remember { mutableStateOf<CatalogRequest?>(null) }
    var page by remember { mutableStateOf<CatalogPage?>(null) }
    var parentResult by remember { mutableStateOf<Pair<CatalogRequest, CatalogPage>?>(null) }
    var bili by remember { mutableStateOf<BilibiliVideo?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Job?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    val prefs = remember(context) { context.getSharedPreferences("concert_provider_links", Context.MODE_PRIVATE) }
    var links by remember {
        val saved = runCatching { JSONArray(prefs.getString("ordered_links", "[]") ?: "[]") }.getOrDefault(JSONArray())
        val stored = (0 until minOf(saved.length(), 1_000)).mapNotNull { ProviderLinks.normalize(saved.optString(it)) }.distinct()
        mutableStateOf(stored.ifEmpty { prefs.getStringSet("links", emptySet()).orEmpty().mapNotNull(ProviderLinks::normalize).sorted().take(1_000) })
    }
    fun close() { pending?.cancel(); onClose() }
    fun save(updated: List<String>) {
        links = updated.distinct().take(1_000)
        prefs.edit().remove("links").putString("ordered_links", JSONArray(links).toString()).apply()
    }
    fun open(url: String) {
        onPlayInStudio()
        runCatching { uriHandler.openUri(url) }.onFailure { status = "No app could open this link." }
    }
    fun rememberLink(url: String) {
        val normalized = ProviderLinks.normalize(url) ?: return
        if (normalized in links) { status = "Already saved."; return }
        if (links.size >= 1_000) { status = "Remove an old link first (1,000 saved links maximum)."; return }
        save(links + normalized)
        status = "Link saved. Media was not downloaded."
    }
    fun cancelPending() { generation++; pending?.cancel(); pending = null; isLoading = false }
    fun switchTab(target: SourceTab) {
        if (tab == target) return
        cancelPending(); status = null; tab = target
        scope.launch { listState.scrollToItem(0) }
    }
    fun load(work: suspend () -> Unit) {
        cancelPending()
        val current = generation
        isLoading = true; status = null
        pending = scope.launch {
            try { work() }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { if (current == generation) status = failure.message ?: "Couldn’t load this item." }
            finally { if (current == generation) isLoading = false }
        }
    }
    fun youtube(target: CatalogRequest, more: Boolean = false) {
        if (!ProviderLinks.isYouTubeKey(apiKey)) { keyDialog = true; return }
        val current = if (more) page else null
        val token = if (more) current?.nextPage ?: return else null
        val credential = apiKey
        if (!more) { request = target; page = null; scope.launch { listState.scrollToItem(0) } }
        load {
            val result = if (target.playlistUrl != null) viewModel.providerCatalog.youtubePlaylist(target.playlistUrl, credential, token)
            else viewModel.providerCatalog.youtubeSearch(target.query, target.kind, credential, token)
            val batch = (current?.entries.orEmpty() + result.entries).take(400)
            page = CatalogPage(batch, result.nextPage?.takeUnless { it == token || batch.size >= 400 })
        }
    }
    fun inspectBilibili(input: String) {
        if (ProviderLinks.bilibiliLookupLink(input) == null) { status = "Paste a full Bilibili video link or BV identifier."; return }
        bili = null
        scope.launch { listState.scrollToItem(0) }
        load { bili = viewModel.providerCatalog.bilibili(input) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) load {
            val imported = ProviderLinks.parseTakeout(viewModel.readLyrics(uri))
            val before = links.size
            save(links + imported)
            status = "Imported ${links.size - before} new track links. No audio was copied."
        }
    }

    ModalBottomSheet(onDismissRequest = ::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 720.dp), state = listState,
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Online Sources", style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = ::close) { Icon(Icons.Rounded.Close, "Close online sources") }
                }
                Text("Browse public content, preview supported videos, or add a file you can use offline.", style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SourceTab.entries.forEach { option -> FilterChip(tab == option, { switchTab(option) }, { Text(option.title) }) }
                }
            }
            when (tab) {
                SourceTab.YOUTUBE -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Public YouTube catalog", style = MaterialTheme.typography.titleMedium)
                        Text("Music video results come from YouTube, not your private YouTube Music library.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(query, { query = it.take(2_048) }, label = { Text("Artist, song, or playlist URL") }, singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, null) }, modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = {
                                if (query.isNotBlank() && !isLoading) {
                                    parentResult = null
                                    val url = ProviderLinks.normalize(query)?.takeIf { ProviderLinks.youtubePlaylistId(it) != null }
                                    youtube(CatalogRequest(if (url != null) "Playlist tracks" else query.trim(), query, url, youtubeKind))
                                }
                            }))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(youtubeKind == YoutubeSearchKind.VIDEOS, { youtubeKind = YoutubeSearchKind.VIDEOS }, { Text("Music videos") })
                            FilterChip(youtubeKind == YoutubeSearchKind.PLAYLISTS, { youtubeKind = YoutubeSearchKind.PLAYLISTS }, { Text("Playlists") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = query.isNotBlank() && !isLoading, onClick = {
                                parentResult = null
                                val url = ProviderLinks.normalize(query)?.takeIf { ProviderLinks.youtubePlaylistId(it) != null }
                                youtube(CatalogRequest(if (url != null) "Playlist tracks" else query.trim(), query, url, youtubeKind))
                            }) { Text("Search / browse") }
                            TextButton(enabled = !isLoading, onClick = { keyDialog = true }) { Text(if (apiKey.isEmpty()) "Set API key" else "Change API key") }
                        }
                        TextButton(onClick = { open("https://music.youtube.com/") }) { Text("Open YouTube Music") }
                    }
                }
                SourceTab.BILIBILI -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Find a Bilibili video", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(biliInput, { biliInput = it.take(2_048) }, label = { Text("Video URL or BV identifier") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { if (!isLoading) inspectBilibili(biliInput) }))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !isLoading && biliInput.isNotBlank(), onClick = { inspectBilibili(biliInput) }) { Text("Show video & parts") }
                            TextButton(onClick = { open(ProviderLinks.bilibiliLookupLink(biliInput) ?: "https://www.bilibili.com/") }) { Text("Open Bilibili") }
                        }
                    }
                }
                SourceTab.SAVED -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Saved links", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(savedInput, { savedInput = it.take(2_048) }, label = { Text("Paste a video or playlist URL") },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = savedInput.isNotBlank() && !isLoading, onClick = {
                                val url = ProviderLinks.normalize(savedInput)
                                if (url == null) status = "Use a full YouTube or Bilibili video link."
                                else { rememberLink(url); savedInput = "" }
                            }) { Text("Save link") }
                            TextButton(enabled = !isLoading, onClick = { picker.launch(arrayOf("text/*", "application/octet-stream")) }) { Text("Import Takeout CSV") }
                        }
                    }
                }
            }
            if (isLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            status?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            when (tab) {
                SourceTab.YOUTUBE -> {
                    val current = request
                    if (current != null) item {
                        if (current.playlistUrl != null) TextButton(onClick = {
                            cancelPending(); status = null
                            request = parentResult?.first; page = parentResult?.second; parentResult = null
                        }) { Text("Back to search") }
                        Text(current.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (page?.entries?.isEmpty() == true && !isLoading) Text("No public results found.")
                    }
                    items(page?.entries.orEmpty()) { row -> CatalogRow(row, row.url in links,
                        onSelect = {
                            if (row.kind == CatalogKind.PLAYLIST) {
                                if (current != null && page != null) parentResult = current to requireNotNull(page)
                                youtube(CatalogRequest(row.title, playlistUrl = row.url))
                            } else preview = row
                        }, onSave = { rememberLink(row.url) }) }
                    if (current != null && page?.nextPage != null) item {
                        FilledTonalButton(enabled = !isLoading, onClick = { youtube(current, more = true) }) { Text("Load more") }
                    }
                }
                SourceTab.BILIBILI -> {
                    bili?.let { video ->
                        item { Text(video.title, style = MaterialTheme.typography.titleLarge); Text(video.uploader, style = MaterialTheme.typography.bodySmall) }
                        items(video.parts, key = { it.url }) { row ->
                            val chosen = ProviderLinks.bilibiliPartLink(row.url.substringAfter("/video/").substringBefore('/'), video.requestedPart ?: 1) == row.url
                            CatalogRow(row, row.url in links, onSelect = { preview = row }, onSave = { rememberLink(row.url) },
                                suffix = if (chosen && video.parts.size > 1) "Selected part" else null)
                        }
                    }
                }
                SourceTab.SAVED -> {
                    if (links.isEmpty()) item { Text("No links saved yet.", style = MaterialTheme.typography.bodyMedium) }
                    items(links, key = { it }) { url ->
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    when {
                                        ProviderLinks.youtubePlaylistId(url) != null -> { switchTab(SourceTab.YOUTUBE); query = url; parentResult = null; youtube(CatalogRequest("Saved playlist", playlistUrl = url)) }
                                        ProviderLinks.bilibiliLookupLink(url) != null -> { switchTab(SourceTab.BILIBILI); biliInput = url; inspectBilibili(url) }
                                        else -> preview = CatalogEntry(url, "Saved video", "YouTube")
                                    }
                                }, modifier = Modifier.weight(1f)) { Text(url.substringAfter("https://"), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                TextButton(onClick = { open(url) }) { Text("Open") }
                                IconButton(onClick = { save(links - url) }) { Icon(Icons.Rounded.Close, "Remove saved link") }
                            }
                        }
                    }
                }
            }
            item {
                HorizontalDivider()
                TextButton(onClick = { close(); onOpenMediaFile() }) { Text("Use my media file in Concert Studio") }
            }
        }
    }
    if (keyDialog) {
        var draft by remember { mutableStateOf(apiKey) }
        AlertDialog(onDismissRequest = { keyDialog = false }, title = { Text("YouTube Data API key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Use a key from your Google Cloud project with YouTube Data API v3 enabled. It is sent only to Google and forgotten when you close Online Sources.")
                    OutlinedTextField(draft, { draft = it.take(120) }, singleLine = true, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation())
                    if (draft.isNotBlank() && !ProviderLinks.isYouTubeKey(draft)) Text("Check the key format.", color = MaterialTheme.colorScheme.error)
                }
            }, confirmButton = {
                TextButton(enabled = draft.isBlank() || ProviderLinks.isYouTubeKey(draft), onClick = {
                    apiKey = draft.trim(); keyDialog = false
                    status = if (apiKey.isEmpty()) "API key cleared." else "Key set. Start a search or select the playlist again."
                }) { Text("Done") }
            }, dismissButton = { TextButton(onClick = { keyDialog = false }) { Text("Cancel") } })
    }
    preview?.let { item ->
        ProviderVideoPreview(item, onOpen = { open(item.url) }, onStart = onPlayInStudio, onClose = { preview = null })
    }
}

@Composable
private fun CatalogRow(row: CatalogEntry, saved: Boolean, onSelect: () -> Unit, onSave: () -> Unit, suffix: String? = null) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onSelect, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SmartImage(model = row.thumbnail, contentDescription = null, modifier = Modifier.width(76.dp).height(46.dp), shape = MaterialTheme.shapes.medium)
                    Column(Modifier.weight(1f)) {
                        Text(row.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val details = listOfNotNull(row.byline.takeIf { it.isNotBlank() }, row.durationMs?.let { formatTimecodeMs(it) }, suffix).joinToString(" · ")
                        if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            IconButton(onClick = onSave, enabled = !saved) { Icon(Icons.Rounded.BookmarkAdd, if (saved) "Link already saved" else "Save link") }
        }
    }
}
