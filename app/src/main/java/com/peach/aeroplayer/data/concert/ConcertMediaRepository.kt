package com.peach.aeroplayer.data.concert

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.room.withTransaction
import com.peach.aeroplayer.data.database.LyricsEntity
import com.peach.aeroplayer.data.database.PixelPlayerDatabase
import com.peach.aeroplayer.data.database.TrackAliasEntity
import com.peach.aeroplayer.data.database.TrackSegmentEntity
import com.peach.aeroplayer.data.database.toSong
import com.peach.aeroplayer.data.model.Song
import com.peach.aeroplayer.data.stats.PlaybackStatsRepository
import com.peach.aeroplayer.utils.LyricsUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

@Singleton
@OptIn(UnstableApi::class)
internal class ConcertMediaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: PixelPlayerDatabase,
    private val stats: PlaybackStatsRepository
) {
    val segments = db.trackSegmentDao().observeAll()
    val aliases = db.trackAliasDao().observeAll()
    private val mediaFolder get() = File(context.noBackupFilesDir, "concert_media").apply { mkdirs() }
    private val copies = context.getSharedPreferences("concert_offline_records", Context.MODE_PRIVATE)
    private val _offlineCopies = MutableStateFlow<List<OfflineConcert>>(emptyList())
    val offlineCopies = _offlineCopies.asStateFlow()

    private val playlistStore = context.getSharedPreferences("concert_clip_playlists", Context.MODE_PRIVATE)
    private val playlistLock = Mutex()
    private val _clipPlaylists = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val clipPlaylists = _clipPlaylists.asStateFlow()

    suspend fun refreshPlaylists() = withContext(Dispatchers.IO) {
        playlistLock.withLock {
            val data = runCatching { JSONObject(playlistStore.getString("collections", "{}").orEmpty()) }.getOrDefault(JSONObject())
            _clipPlaylists.value = data.keys().asSequence().associateWith { name ->
                val array = data.optJSONArray(name) ?: JSONArray()
                (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
            }.toSortedMap()
        }
    }

    suspend fun changePlaylist(rawName: String, segmentId: String, add: Boolean) = withContext(Dispatchers.IO) {
        playlistLock.withLock {
            val name = rawName.trim()
            require(name.length in 1..80) { "Enter a playlist name (up to 80 characters)" }
            if (add) require(db.trackSegmentDao().getBySegmentId(segmentId) != null) { "This clip no longer exists" }
            val state = _clipPlaylists.value.toMutableMap()
            val old = state[name].orEmpty()
            val ids = if (add) (old + segmentId).distinct() else old - segmentId
            require(ids.size <= 1_000 && (name in state || state.size < 100)) { "Playlist limit reached" }
            if (ids.isEmpty()) state.remove(name) else state[name] = ids
            persistPlaylists(state)
        }
    }

    private fun persistPlaylists(result: Map<String, List<String>>) {
        val json = JSONObject()
        result.forEach { (name, ids) -> json.put(name, JSONArray(ids)) }
        check(playlistStore.edit().putString("collections", json.toString()).commit()) { "Could not save your playlist" }
        _clipPlaylists.value = result.toSortedMap()
    }

    data class OfflineConcert(val sourceUri: String, val title: String)

    private fun sourceFile(sourceUri: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(sourceUri.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return File(mediaFolder, "concert-$hash.media")
    }
    private fun isSourceUri(value: String): Boolean = Uri.parse(value).scheme == "content"

    suspend fun refreshCopies() = withContext(Dispatchers.IO) {
        _offlineCopies.value = copies.all.mapNotNull { (uri, title) ->
            if (isSourceUri(uri) && title is String && sourceFile(uri).isFile) OfflineConcert(uri, title) else null
        }.sortedBy { it.title.lowercase() }
    }

    suspend fun resolveSource(sourceUri: String): Uri = withContext(Dispatchers.IO) {
        require(isSourceUri(sourceUri)) { "Reopen the file from Android's file picker" }
        val local = sourceFile(sourceUri)
        if (local.isFile && local.length() > 0L) Uri.fromFile(local) else Uri.parse(sourceUri)
    }

    suspend fun removeCopy(sourceUri: String) = withContext(Dispatchers.IO) {
        require(isSourceUri(sourceUri))
        val file = sourceFile(sourceUri)
        check(!file.exists() || file.delete()) { "Could not remove the offline copy" }
        copies.edit().remove(sourceUri).commit()
        refreshCopies()
    }

    suspend fun displayName(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.substringBeforeLast('.')?.take(180)?.ifBlank { null } ?: "Concert media"
    }

    suspend fun importCopy(source: Uri, title: String) = withContext(Dispatchers.IO) {
        require(source.scheme == "content")
        val file = sourceFile(source.toString())
        check(!file.isFile) { "An offline copy already exists" }
        val partial = File(mediaFolder, "${UUID.randomUUID()}.part")
        try {
            val input = context.contentResolver.openInputStream(source) ?: error("Cannot read concert media")
            input.use { src ->
                partial.outputStream().use { dst ->
                    val buffer = ByteArray(128 * 1024)
                    var sinceCheck = 0
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = src.read(buffer)
                        if (count < 0) break
                        if (sinceCheck <= 0) {
                            check(StatFs(mediaFolder.absolutePath).availableBytes > 64L * 1024 * 1024) { "Not enough free space" }
                            sinceCheck = 8 * 1024 * 1024
                        }
                        dst.write(buffer, 0, count)
                        sinceCheck -= count
                    }
                }
            }
            check(partial.length() > 0 && partial.renameTo(file)) { "Could not save the offline copy" }
            if (!copies.edit().putString(source.toString(), title).commit()) {
                file.delete()
                error("Could not register the offline copy")
            }
            refreshCopies()
        } finally { partial.delete() }
    }

    suspend fun saveSegment(segment: TrackSegmentEntity, alias: TrackAliasEntity?) = db.withTransaction {
        require(segment.startMs >= 0 && segment.endMs - segment.startMs >= 1_000)
        require(segment.title.isNotBlank())
        require(db.trackSegmentDao().getOverlapping(segment.parentSourceUri, segment.startMs, segment.endMs)
            .none { it.segmentId != segment.segmentId }) { "This selection overlaps another saved song" }
        // Alias edits may arrive with a stale row while an export is finishing.
        val old = db.trackSegmentDao().getBySegmentId(segment.segmentId)
        db.trackSegmentDao().upsert(segment.copy(trimmedLocalPath = old?.trimmedLocalPath ?: segment.trimmedLocalPath))
        val key = "clip://${segment.segmentId}"
        if (alias == null) db.trackAliasDao().deleteBySourceKey(key)
        else db.trackAliasDao().upsert(alias.copy(sourceKey = key, reportToYtm = false))
    }

    suspend fun removeSegment(segment: TrackSegmentEntity) {
        db.withTransaction {
            db.trackAliasDao().deleteBySourceKey("clip://${segment.segmentId}")
            db.lyricsDao().deleteLyrics(segment.clipSongId)
            db.trackSegmentDao().deleteBySegmentId(segment.segmentId)
        }
        withContext(Dispatchers.IO) {
            offlineFile(segment)?.delete()
            playlistLock.withLock {
                persistPlaylists(_clipPlaylists.value.mapValues { (_, ids) -> ids - segment.segmentId }.filterValues { it.isNotEmpty() })
            }
        }
    }

    private fun offlineFile(segment: TrackSegmentEntity): File? = segment.trimmedLocalPath?.let(::File)
        ?.takeIf { it.parentFile == mediaFolder && it.name == "${segment.segmentId}.mp4" && it.isFile }

    data class LyricsInput(val uri: Uri, val startMs: Long, val endMs: Long)
    suspend fun lyricsInput(segment: TrackSegmentEntity): LyricsInput {
        val copy = withContext(Dispatchers.IO) { offlineFile(segment) }
        return if (copy != null) LyricsInput(Uri.fromFile(copy), 0, segment.durationMs)
        else LyricsInput(resolveSource(segment.parentSourceUri), segment.startMs, segment.endMs)
    }

    suspend fun item(segment: TrackSegmentEntity): MediaItem = withContext(Dispatchers.IO) { offlineFile(segment) }?.let {
        MediaItem.fromUri(Uri.fromFile(it))
    } ?: clippedItem(segment)

    private suspend fun clippedItem(segment: TrackSegmentEntity): MediaItem = MediaItem.Builder()
        .setUri(resolveSource(segment.parentSourceUri))
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(segment.startMs).setEndPositionMs(segment.endMs).build())
        .build()

    suspend fun exportClip(segment: TrackSegmentEntity, includeVideo: Boolean = false) = withContext(Dispatchers.Main.immediate) {
        check(offlineFile(segment) == null) { "An offline copy already exists" }
        val part = File(mediaFolder, "${UUID.randomUUID()}.partial.mp4")
        val final = File(mediaFolder, "${segment.segmentId}.mp4")
        try {
            val source = clippedItem(segment)
            suspendCancellableCoroutine<Unit> { continuation ->
                val transformer = Transformer.Builder(context).setUsePlatformDiagnostics(false)
                    .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                    .apply { if (includeVideo) setVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264) }.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (continuation.isActive) continuation.resumeWithException(exportException)
                    }
                }).build()
                continuation.invokeOnCancellation {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        transformer.cancel()
                        part.delete()
                    }
                }
                if (continuation.isActive) transformer.start(
                    EditedMediaItem.Builder(source).setRemoveVideo(!includeVideo).build(),
                    part.absolutePath
                )
            }
            check(part.length() > 0 && part.renameTo(final)) { "Could not finalize the clip" }
            try { db.trackSegmentDao().updateTrimmedLocalPath(segment.segmentId, final.absolutePath) }
            catch (e: Exception) { final.delete(); throw e }
        } finally { part.delete() }
    }

    suspend fun localSuggestions(query: String, limit: Int, artist: String): List<Song> {
        val terms = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(6)
        if (terms.isEmpty()) return emptyList()
        // Query a bounded, ranked set using the longest token, then rank cross-field matches.
        val matches = db.musicDao().findConcertAliasCandidates(terms.maxBy { it.length }, 100)
        return matches.sortedByDescending { row ->
            terms.fold(0) { score, term -> score + (if (row.title.contains(term, ignoreCase = true)) 3 else if (row.artistName.contains(term, ignoreCase = true)) 1 else 0) } +
                (if (artist.isNotBlank() && row.artistName.contains(artist.trim(), ignoreCase = true)) 3 else 0)
        }.take(limit.coerceIn(1, 30)).map { it.toSong() }
    }

    suspend fun record(segment: TrackSegmentEntity, heardMs: Long) {
        val alias = db.trackAliasDao().getBySourceKey("clip://${segment.segmentId}")
        val localId = alias?.takeIf { it.mergeLocalStats }?.targetYtmVideoId
            ?.takeIf { it.startsWith("local:") }?.removePrefix("local:")?.toLongOrNull()
            ?.let { db.musicDao().getSongByIdOnce(it)?.id }
        stats.recordPlayback((localId ?: segment.clipSongId).toString(), heardMs,
            title = segment.title.takeIf { localId == null }, artist = segment.artist.takeIf { localId == null })
    }

    suspend fun saveLyrics(segment: TrackSegmentEntity, input: String, source: String = "concert_lrc_import") = withContext(Dispatchers.Default) {
        require(input.length <= MAX_LYRICS_CHARS) { "Lyrics are too large" }
        val lyrics = LyricsUtils.parseLyrics(input)
        require(!lyrics.synced.isNullOrEmpty()) { "Choose an LRC file with timestamps" }
        db.lyricsDao().insert(LyricsEntity(segment.clipSongId, input, true, source))
    }

    suspend fun lyrics(segment: TrackSegmentEntity): String? = db.lyricsDao().getLyrics(segment.clipSongId)?.content

    companion object { const val MAX_LYRICS_CHARS = 500_000 }
}
