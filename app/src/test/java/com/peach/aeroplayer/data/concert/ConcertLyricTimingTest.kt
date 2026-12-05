package com.peach.aeroplayer.data.concert

import com.peach.aeroplayer.utils.LyricsUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ConcertLyricTimingTest {
    private val sample = "0\t1000\t2000\t1120\t48656c6c6f\n0\t1000\t2000\t1530\t20776f726c64\n"

    @Test fun `whisper words round trip through the existing enhanced LRC parser`() {
        val generated = ConcertLyricTiming.format(sample, null)
        assertEquals("[00:01.000]<00:01.120>Hello <00:01.530>world<00:02.000>", generated)
        val line = LyricsUtils.parseLyrics(generated).synced.orEmpty().single()
        assertEquals("Hello world", line.line)
        assertEquals(listOf(1120, 1530), line.words.orEmpty().map { it.time })
    }

    @Test fun `matching uses the lyrics spelling rather than replacing it with the transcript`() {
        assertEquals("[00:01.120]<00:01.120>HELLO, <00:01.530>WORLD!<00:02.000>",
            ConcertLyricTiming.format(sample, "HELLO, WORLD!"))
    }

    @Test fun `unmatched lyric lines do not silently disappear`() {
        assertThrows(IllegalArgumentException::class.java) {
            ConcertLyricTiming.format(sample, "Hello world\nDifferent text")
        }
    }
}
