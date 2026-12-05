package com.peach.aeroplayer.data.concert

/** Counts only forward, actually rendered intervals. A seek never creates an interval. */
internal class ConcertListening(var thresholdPercent: Int) {
    private data class Sample(val position: Long, val clock: Long)
    private var previous: Sample? = null
    private val covered = mutableMapOf<String, MutableList<Pair<Long, Long>>>()
    private val counted = mutableSetOf<String>()

    fun discontinuity() { previous = null }

    fun sample(position: Long, clock: Long, playing: Boolean, speed: Float): LongRange? {
        if (!playing || !speed.isFinite() || speed <= 0) {
            discontinuity()
            return null
        }
        val old = previous
        previous = Sample(position, clock)
        if (old == null) return null
        val elapsed = clock - old.clock
        val delta = position - old.position
        if (elapsed !in 1L..2_000L || delta <= 0 || delta > elapsed * speed + 120) return null
        return old.position until position
    }

    /** Returns rendered media milliseconds once per section per playback pass. */
    fun account(key: String, sectionStart: Long, sectionEnd: Long, interval: LongRange): Long? {
        if (key in counted || sectionEnd <= sectionStart || interval.isEmpty()) return null
        var start = maxOf(sectionStart, interval.first)
        var end = minOf(sectionEnd, interval.last + 1)
        if (end <= start) return null
        val spans = covered.getOrPut(key) { mutableListOf() }
        val cursor = spans.listIterator()
        while (cursor.hasNext()) {
            val (left, right) = cursor.next()
            if (right < start) continue
            if (left > end) { cursor.previous(); break }
            start = minOf(start, left)
            end = maxOf(end, right)
            cursor.remove()
        }
        cursor.add(start to end)
        val heard = spans.sumOf { (left, right) -> right - left }
        val duration = sectionEnd - sectionStart
        // At end-of-item the final UI sample may not land exactly on the last frame.
        val observableEnd = duration - minOf(250L, duration / 10)
        val threshold = minOf(observableEnd, maxOf(30_000L, duration * thresholdPercent.coerceIn(1, 100) / 100))
        return if (heard >= threshold) {
            counted.add(key)
            covered.remove(key)
            heard
        } else null
    }
}
