package com.peach.aeroplayer.presentation.clipper

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peach.aeroplayer.data.concert.ConcertMediaRepository
import com.peach.aeroplayer.data.concert.ProviderCatalog
import com.peach.aeroplayer.data.concert.ConcertLyricsEngine
import com.peach.aeroplayer.data.database.TrackSegmentEntity
import com.peach.aeroplayer.data.preferences.OnlineSourcePreferencesRepository
import com.peach.aeroplayer.presentation.online.AliasCandidateUi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
internal class ConcertStudioViewModel @Inject constructor(
    val repository: ConcertMediaRepository,
    val preferences: OnlineSourcePreferencesRepository,
    val lyricsEngine: ConcertLyricsEngine,
    val providerCatalog: ProviderCatalog,
    @ApplicationContext private val context: Context
) : ViewModel() {
    init { viewModelScope.launch { repository.refreshCopies(); repository.refreshPlaylists() } }

    private val _removeOffline = MutableStateFlow<String?>(null)
    val removeOffline = _removeOffline.asStateFlow()
    fun requestOfflineRemoval(uri: String?) { _removeOffline.value = uri }
    fun suggestionsEnabled(value: Boolean) { viewModelScope.launch { preferences.setAliasAutoSuggestEnabled(value) } }
    fun suggestionCount(value: Int) { viewModelScope.launch { preferences.setAliasSuggestionCount(value) } }
    fun chaptersEnabled(value: Boolean) { viewModelScope.launch { preferences.setShowSeekbarChapters(value) } }
    fun threshold(value: Int) { viewModelScope.launch { preferences.setSegmentScrobbleThresholdPercent(value) } }
    fun record(segment: TrackSegmentEntity, duration: Long) { viewModelScope.launch { repository.record(segment, duration) } }

    suspend fun suggestions(title: String, artist: String, limit: Int, clean: Boolean): List<AliasCandidateUi> {
        val name = if (clean) title.replace(Regex("\\([^)]*(?:live|concert|cover)[^)]*\\)|【[^】]*】", RegexOption.IGNORE_CASE), " ") else title
        return repository.localSuggestions(name, limit, artist).map {
            AliasCandidateUi("local:${it.id}", it.title, it.artist, it.album, it.duration, it.albumArtUriString, false)
        }
    }

    suspend fun readLyrics(uri: Uri): String = withContext(Dispatchers.IO) {
        val reader = context.contentResolver.openInputStream(uri)?.bufferedReader() ?: error("Cannot read lyrics")
        reader.use {
            val limit = ConcertMediaRepository.MAX_LYRICS_CHARS
            val chars = CharArray(8192)
            val out = StringBuilder()
            while (true) {
                val count = it.read(chars)
                if (count < 0) break
                require(out.length + count <= limit) { "Lyrics are too large" }
                out.append(chars, 0, count)
            }
            out.toString()
        }
    }
}
