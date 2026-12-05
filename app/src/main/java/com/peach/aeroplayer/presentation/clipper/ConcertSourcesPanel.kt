package com.peach.aeroplayer.presentation.clipper

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.peach.aeroplayer.data.concert.ProviderLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConcertSourcesPanel(viewModel: ConcertStudioViewModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("concert_provider_links", android.content.Context.MODE_PRIVATE) }
    var links by remember {
        val saved = runCatching { org.json.JSONArray(prefs.getString("ordered_links", "[]") ?: "[]") }.getOrDefault(org.json.JSONArray())
        val result = (0 until saved.length()).map { saved.optString(it) }.mapNotNull(ProviderLinks::normalize)
        mutableStateOf(result.ifEmpty { prefs.getStringSet("links", emptySet()).orEmpty().mapNotNull(ProviderLinks::normalize).sorted() })
    }
    fun save(updated: List<String>) { links = updated.distinct().take(1_000); prefs.edit().remove("links").putString("ordered_links", org.json.JSONArray(links).toString()).apply() }
    fun open(url: String) { runCatching { uriHandler.openUri(url) }.onFailure { message = "No app could open this link" } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val imported = ProviderLinks.parseTakeout(viewModel.readLyrics(uri))
                val before = links.size
                save(links + imported)
                message = "Imported ${links.size - before} new track links. No audio was copied."
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { message = failure.message ?: "Could not import this file" }
        }
    }
    ModalBottomSheet(onDismissRequest = onClose) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 620.dp), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("YouTube Music & Bilibili", style = MaterialTheme.typography.headlineSmall)
                Text("Keep track and playlist links here. They open in the official app or browser; AeroPlayer does not stream or download them in this build.")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = { open("https://music.youtube.com/") }) { Text("YouTube Music") }
                    FilledTonalButton(onClick = { open("https://www.bilibili.com/") }) { Text("Bilibili") }
                }
            }
            item {
                OutlinedTextField(input, { input = it.take(2048) }, label = { Text("Paste a song, video, or playlist link") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = input.isNotBlank(), onClick = {
                        val result = ProviderLinks.normalize(input)
                        if (result == null) message = "Use a full YouTube or bilibili.com video link"
                        else if (links.size >= 1_000 && result !in links) message = "Remove an old link first (1,000 saved links maximum)"
                        else { save(links + result); input = ""; message = "Saved link" }
                    }) { Text("Save link") }
                    TextButton(onClick = { picker.launch(arrayOf("text/*", "application/octet-stream")) }) { Text("Import Takeout CSV") }
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            items(links, key = { it }) { url ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        TextButton(modifier = Modifier.weight(1f), onClick = { ProviderLinks.normalize(url)?.let(::open) }) {
                            Text(url.substringAfter("https://"), maxLines = 2)
                        }
                        TextButton(onClick = { save(links - url) }) { Text("Remove") }
                    }
                }
            }
        }
    }
}
