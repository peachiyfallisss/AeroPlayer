package com.peach.aeroplayer.data.concert

import com.google.gson.JsonParser
import java.io.IOException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ProviderCatalogTest {
    @Test fun `public search results keep video and playlist routes apart`() {
        val page = CatalogResponses.youtube(JsonParser.parseString("""
            {"nextPageToken":"next", "items":[
              {"id":{"videoId":"abcdefghijk"}, "snippet":{"title":"Music video", "channelTitle":"Artist", "thumbnails":{"medium":{"url":"https://i.ytimg.com/example.jpg"}}}},
              {"id":{"playlistId":"PL_example"}, "snippet":{"title":"Favorites", "channelTitle":"Channel"}},
              {"id":{"videoId":"invalid"}, "snippet":{"title":"Do not show"}}, null]}
        """.trimIndent()).asJsonObject, search = true)
        assertEquals("next", page.nextPage)
        assertEquals(listOf(CatalogKind.VIDEO, CatalogKind.PLAYLIST), page.entries.map { it.kind })
        assertEquals("https://i.ytimg.com/example.jpg", page.entries.first().thumbnail)
        assertEquals("https://music.youtube.com/playlist?list=PL_example", page.entries.last().url)
    }

    @Test fun `playlist decoding keeps order, duplicates, and track channel when available`() {
        val page = CatalogResponses.youtube(JsonParser.parseString("""
            {"items":[
              {"id":"entry-1", "snippet":{"title":"First", "channelTitle":"Playlist owner", "videoOwnerChannelTitle":"Music channel", "resourceId":{"videoId":"abcdefghijk"}}},
              {"id":"entry-2", "snippet":{"title":"Repeat", "resourceId":{"videoId":"abcdefghijk"}}}]}
        """.trimIndent()).asJsonObject, search = false)
        assertEquals(listOf("First", "Repeat"), page.entries.map { it.title })
        assertEquals("Music channel", page.entries.first().byline)
        assertNull(page.nextPage)
    }

    @Test fun `Bilibili results preserve parts and actual durations`() {
        val body = JsonParser.parseString("""
            {"code":0,"data":{"bvid":"BV1xx411c7mD","title":"Concert","pic":"http://i0.hdslb.com/a.jpg","owner":{"name":"Band"},
            "pages":[{"page":1,"part":"Opening","duration":7200},{"page":2,"part":"Encore","duration":200},{"page":0,"part":"Bad"}]}}
        """.trimIndent()).asJsonObject
        val result = CatalogResponses.bilibili(body, "BV1xx411c7mD", 2)
        assertEquals(2, result.requestedPart)
        assertEquals(listOf(7_200_000L, 200_000L), result.parts.map { it.durationMs })
        assertEquals("https://i0.hdslb.com/a.jpg", result.thumbnail)
        assertEquals("https://www.bilibili.com/video/BV1xx411c7mD/?p=2", result.parts.last().url)
        assertThrows(IOException::class.java) { CatalogResponses.bilibili(body, "BV1rpWjevEip", null) }
    }

    @Test fun `embeds use only validated IDs and preserve Bilibili part selection`() {
        assertEquals("https://www.youtube.com/embed/abcdefghijk?playsinline=1&fs=0",
            ProviderLinks.videoEmbed("https://youtu.be/abcdefghijk?autoplay=1")?.url)
        assertEquals("https://player.bilibili.com/player.html?bvid=BV1xx411c7mD&page=9&autoplay=0",
            ProviderLinks.videoEmbed("https://www.bilibili.com/video/BV1xx411c7mD?p=9")?.url)
        assertNull(ProviderLinks.videoEmbed("https://music.youtube.com/playlist?list=PL_example"))
        assertNull(ProviderLinks.videoEmbed("https://music.youtube.com.example.com/watch?v=abcdefghijk"))
        assertNull(ProviderLinks.safeArtwork("https://ytimg.com.example.com/image.jpg", bilibili = false))
        assertNull(ProviderLinks.safeArtwork("https://a.hdslb.com:443/image.jpg", bilibili = true))
    }
}
