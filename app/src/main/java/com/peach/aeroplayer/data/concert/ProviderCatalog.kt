package com.peach.aeroplayer.data.concert

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal enum class CatalogKind { VIDEO, PLAYLIST, BILIBILI_PART }
internal enum class YoutubeSearchKind(val apiValue: String) { VIDEOS("video"), PLAYLISTS("playlist") }
internal data class CatalogEntry(
    val url: String,
    val title: String,
    val byline: String,
    val thumbnail: String? = null,
    val kind: CatalogKind = CatalogKind.VIDEO,
    val durationMs: Long? = null
)
internal data class CatalogPage(val entries: List<CatalogEntry>, val nextPage: String?)
internal data class BilibiliVideo(val title: String, val uploader: String, val thumbnail: String?, val parts: List<CatalogEntry>, val requestedPart: Int?)

/** Public catalog only. Does not have a cookie jar or follow redirects. */
@Singleton
internal class ProviderCatalog @Inject constructor() {
    private val client = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(15, TimeUnit.SECONDS).build()

    suspend fun youtubeSearch(query: String, kind: YoutubeSearchKind, apiKey: String, nextPage: String?): CatalogPage {
        val trimmed = query.trim()
        require(trimmed.length in 1..180) { "Enter a search up to 180 characters" }
        val builder = youtubeEndpoint("search", apiKey, nextPage)
            .addQueryParameter("type", kind.apiValue).addQueryParameter("q", trimmed)
        if (kind == YoutubeSearchKind.VIDEOS) builder.addQueryParameter("videoCategoryId", "10")
        return CatalogResponses.youtube(get(builder.build(), isYoutube = true), search = true)
    }

    suspend fun youtubePlaylist(url: String, apiKey: String, nextPage: String?): CatalogPage {
        val id = ProviderLinks.youtubePlaylistId(url) ?: throw IllegalArgumentException("Enter a public YouTube playlist link")
        return CatalogResponses.youtube(get(youtubeEndpoint("playlistItems", apiKey, nextPage)
            .addQueryParameter("playlistId", id).build(), isYoutube = true), search = false)
    }

    suspend fun bilibili(input: String): BilibiliVideo {
        val normalized = ProviderLinks.bilibiliLookupLink(input)
            ?: throw IllegalArgumentException("Enter a Bilibili video URL or BV identifier")
        val id = normalized.substringAfter("/video/").substringBefore('/')
        val page = normalized.substringAfter("?p=", "").toIntOrNull()
        val url = "https://api.bilibili.com/x/web-interface/view".toHttpUrl().newBuilder().addQueryParameter("bvid", id).build()
        return CatalogResponses.bilibili(get(url, isYoutube = false), id, page)
    }

    private fun youtubeEndpoint(path: String, apiKey: String, nextPage: String?): HttpUrl.Builder {
        require(ProviderLinks.isYouTubeKey(apiKey)) { "Enter a YouTube Data API key first" }
        val url = "https://youtube.googleapis.com/youtube/v3/".toHttpUrl().newBuilder().addPathSegment(path)
            .addQueryParameter("part", "snippet").addQueryParameter("maxResults", "20").addQueryParameter("key", apiKey.trim())
        if (nextPage != null) url.addQueryParameter("pageToken", nextPage)
        return url
    }

    private suspend fun get(url: HttpUrl, isYoutube: Boolean): JsonObject = suspendCancellableCoroutine { continuation ->
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        val call = client.newCall(req)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(IOException("Couldn’t reach the provider. Check your connection."))
            }
            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        if (!it.isSuccessful) {
                            val message = when (it.code) {
                                401, 403 -> if (isYoutube) "YouTube denied the request. Check your API key, permissions, and quota." else "Bilibili denied the request. You can still open the video on Bilibili."
                                404 -> "This item isn’t publicly available."
                                429 -> "The provider is rate limiting requests. Try again later."
                                else -> "The provider returned an error (${it.code})."
                            }
                            throw CatalogException(message)
                        }
                        val body = it.body ?: throw CatalogException("The provider sent an empty response.")
                        val source = body.source()
                        if (body.contentLength() > 2_000_000L || source.request(2_000_001L))
                            throw CatalogException("The provider response exceeded the size limit.")
                        JsonParser.parseString(source.readUtf8()).asJsonObject
                    }
                }
                if (continuation.isActive) result.fold({ continuation.resume(it) }) { failure ->
                    continuation.resumeWithException(if (failure is CatalogException) failure else CatalogException("The provider sent an unreadable response."))
                }
            }
        })
    }
}

private class CatalogException(message: String) : IOException(message)

internal object CatalogResponses {
    fun youtube(body: JsonObject, search: Boolean): CatalogPage {
        val items = body.arr("items") ?: throw CatalogException("YouTube did not return a result list.")
        val entries = items.objects().take(50).mapNotNull { item ->
            val info = item.obj("snippet") ?: return@mapNotNull null
            val id = item.obj("id")
            val playlist = if (search) id?.string("playlistId") else null
            val video = if (search) id?.string("videoId") else info.obj("resourceId")?.string("videoId")
            val url = if (playlist != null) ProviderLinks.fromPlaylistId(playlist) else video?.let(ProviderLinks::fromVideoId)
            if (url == null) return@mapNotNull null
            val thumb = info.obj("thumbnails")?.let { images ->
                listOf("medium", "default", "high").firstNotNullOfOrNull { images.obj(it)?.string("url")?.let { url -> ProviderLinks.safeArtwork(url, bilibili = false) } }
            }
            CatalogEntry(url, info.string("title")?.take(240) ?: "Untitled", info.string("videoOwnerChannelTitle")?.take(120)
                ?: info.string("channelTitle")?.take(120).orEmpty(), thumb, if (playlist == null) CatalogKind.VIDEO else CatalogKind.PLAYLIST)
        }.toList()
        return CatalogPage(entries, body.string("nextPageToken")?.takeIf { it.length in 1..512 })
    }

    fun bilibili(body: JsonObject, bvid: String, requestedPart: Int?): BilibiliVideo {
        val code = body.number("code") ?: throw CatalogException("Bilibili sent an unreadable response.")
        if (code != 0L) throw CatalogException("Bilibili did not provide this video’s details (code $code). Try opening it on Bilibili.")
        val data = body.obj("data") ?: throw CatalogException("Bilibili returned no video details.")
        if (data.string("bvid") != bvid) throw CatalogException("Bilibili returned a different video than requested.")
        val title = data.string("title")?.take(240) ?: "Bilibili video"
        val uploader = data.obj("owner")?.string("name")?.take(120).orEmpty()
        val thumbnail = data.string("pic")?.let { ProviderLinks.safeArtwork(it, bilibili = true) }
        val parts = data.arr("pages")?.objects()?.take(500)?.mapNotNull { row ->
            val number = row.number("page")?.takeIf { it in 1L..10_000L }?.toInt() ?: return@mapNotNull null
            val url = ProviderLinks.bilibiliPartLink(bvid, number) ?: return@mapNotNull null
            CatalogEntry(url, row.string("part")?.take(240) ?: "Part $number", "Part $number", thumbnail,
                CatalogKind.BILIBILI_PART, duration(row.number("duration")))
        }?.distinctBy { it.url }?.toList().orEmpty()
        val rows = parts.ifEmpty {
            listOf(CatalogEntry(requireNotNull(ProviderLinks.bilibiliPartLink(bvid, 1)), title, uploader, thumbnail,
                CatalogKind.BILIBILI_PART, duration(data.number("duration"))))
        }
        return BilibiliVideo(title, uploader, thumbnail, rows, requestedPart)
    }

    private fun duration(seconds: Long?): Long? = seconds?.takeIf { it in 1L..604_800L }?.times(1_000L)
    private fun JsonArray.objects(): Sequence<JsonObject> = asSequence().mapNotNull { if (it.isJsonObject) it.asJsonObject else null }
    private fun JsonObject.obj(name: String) = child(name)?.takeIf(JsonElement::isJsonObject)?.asJsonObject
    private fun JsonObject.arr(name: String) = child(name)?.takeIf(JsonElement::isJsonArray)?.asJsonArray
    private fun JsonObject.child(name: String) = get(name)?.takeUnless(JsonElement::isJsonNull)
    private fun JsonObject.string(name: String) = child(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
        ?.asString?.takeIf(String::isNotBlank)
    private fun JsonObject.number(name: String) = child(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
        ?.asString?.toLongOrNull()
}
