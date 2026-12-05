package com.peach.aeroplayer.data.concert

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ConcertListeningTest {
    @Test fun `pauses and seeks don't count as rendered audio`() {
        val tracker = ConcertListening(50)
        assertNull(tracker.sample(0, 10_000, true, 1f))
        assertEquals(0L until 100L, tracker.sample(100, 10_100, true, 1f))
        tracker.discontinuity()
        assertNull(tracker.sample(30_000, 10_200, true, 1f))
        assertNull(tracker.sample(30_100, 10_300, false, 1f))
        assertNull(tracker.sample(30_100, 10_400, true, 1f))
        assertNull(tracker.sample(40_000, 10_500, true, 1f))
    }

    @Test fun `only unique coverage counts and each chapter counts once`() {
        val tracker = ConcertListening(50)
        assertNull(tracker.account("one", 0, 60_000, 0L until 20_000L))
        assertNull(tracker.account("one", 0, 60_000, 0L until 20_000L))
        assertEquals(30_000L, tracker.account("one", 0, 60_000, 20_000L until 30_000L))
        assertNull(tracker.account("one", 0, 60_000, 30_000L until 60_000L))
        assertEquals(30_000L, tracker.account("two", 60_000, 120_000, 50_000L until 90_000L))
    }

    @Test fun `short clips can qualify despite final sample granularity`() {
        val tracker = ConcertListening(50)
        assertNull(tracker.account("short", 0, 1_000, 0L until 800L))
        assertEquals(950L, tracker.account("short", 0, 1_000, 800L until 950L))
    }
}
