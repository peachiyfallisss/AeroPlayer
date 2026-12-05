package com.peach.aeroplayer.data.concert

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ProviderLinksTest {
    @Test fun `canonical links retain only the media identity and video part`() {
        assertEquals("https://music.youtube.com/watch?v=abcdefghijk", ProviderLinks.normalize("https://youtu.be/abcdefghijk?si=unused"))
        assertEquals("https://music.youtube.com/playlist?list=PL_example", ProviderLinks.normalize("https://music.youtube.com/playlist?list=PL_example&si=unused"))
        assertEquals("https://www.bilibili.com/video/BV1xx411c7mD/?p=3", ProviderLinks.normalize("https://www.bilibili.com/video/BV1xx411c7mD?p=3&tracking=discard"))
    }

    @Test fun `other hosts and credential-bearing links are not stored`() {
        listOf("https://music.youtube.com.example.org/watch?v=abcdefghijk", "http://youtu.be/abcdefghijk",
            "https://user:password@music.youtube.com/watch?v=abcdefghijk", "https://youtu.be:443/abcdefghijk").forEach {
            assertNull(ProviderLinks.normalize(it))
        }
    }

    @Test fun `takeout reads quoted IDs in the original order`() {
        assertEquals(listOf("https://music.youtube.com/watch?v=abcdefghijk", "https://music.youtube.com/watch?v=123456789ab"),
            ProviderLinks.parseTakeout("\uFEFFTitle,Video ID\r\n\"One, Two\",\"abcdefghijk\"\r\nOther,123456789ab\r\nDuplicate,abcdefghijk\r\nBad,none"))
    }
}
