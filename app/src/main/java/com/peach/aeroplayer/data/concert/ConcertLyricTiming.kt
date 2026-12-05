package com.peach.aeroplayer.data.concert

import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale

internal object ConcertLyricTiming {
    private data class Token(val start: Long, val bytes: ByteArray)
    private data class Segment(val start: Long, val end: Long, val tokens: MutableList<Token> = mutableListOf())
    private data class Word(val text: String, val start: Long?, val end: Long?, val offset: Int)

    fun format(raw: String, knownLyrics: String?): String {
        val segments = linkedMapOf<Int, Segment>()
        require(raw.length <= 4_000_000) { "The transcription output is too large" }
        raw.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val fields = line.split('\t', limit = 5)
            require(fields.size == 5)
            val id = fields[0].toInt()
            val start = fields[1].toLong()
            val end = fields[2].toLong()
            val at = fields[3].toLong()
            val hex = fields[4]
            require(hex.length % 2 == 0 && end > start && start >= 0)
            val bytes = ByteArray(hex.length / 2) { index -> hex.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
            segments.getOrPut(id) { Segment(start, end) }.tokens.add(Token(at, bytes))
        }
        val recognized = segments.values.mapNotNull(::segmentWords)
        require(recognized.isNotEmpty()) { "No usable vocals were recognized" }
        return if (knownLyrics.isNullOrBlank()) {
            recognized.joinToString("\n") { (text, start, words) -> render(text, start, words) }
        } else {
            alignKnown(knownLyrics, recognized.flatMap { it.third }.filter { it.start != null })
        }
    }

    private fun segmentWords(segment: Segment): Triple<String, Long, List<Word>>? {
        val bytes = segment.tokens.flatMap { it.bytes.asIterable() }.toByteArray()
        val original = bytes.toString(Charsets.UTF_8)
        val text = original.trim()
        if (text.isBlank() || '\uFFFD' in text) return null
        val offset = original.indexOf(text)
        val tokenBoundary = IntArray(segment.tokens.size + 1)
        segment.tokens.forEachIndexed { i, token -> tokenBoundary[i + 1] = tokenBoundary[i] + token.bytes.size }
        val words = split(text).map { word ->
            val from = original.substring(0, offset + word.offset).toByteArray().size
            val until = from + word.text.toByteArray().size
            val token = segment.tokens.indices.firstOrNull { i -> tokenBoundary[i + 1] > from && tokenBoundary[i] < until && segment.tokens[i].start in segment.start until segment.end }
            word.copy(start = token?.let { segment.tokens[it].start })
        }
        return Triple(text, segment.start, words.mapIndexed { index, word ->
            word.copy(end = words.drop(index + 1).firstNotNullOfOrNull { it.start?.takeIf { next -> next > (word.start ?: Long.MAX_VALUE) } } ?: segment.end)
        })
    }

    private fun split(text: String): List<Word> {
        val locale = if (text.any { it in '\u3040'..'\u30ff' }) Locale.JAPANESE
        else if (text.any { it in '\u4e00'..'\u9fff' }) Locale.CHINESE else Locale.ROOT
        val iterator = BreakIterator.getWordInstance(locale).apply { setText(text) }
        val result = mutableListOf<Word>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            val term = text.substring(start, end)
            if (term.any { it.isLetterOrDigit() }) result += Word(term, null, null, start)
            start = end
            end = iterator.next()
        }
        return result
    }

    private fun alignKnown(input: String, recognized: List<Word>): String {
        val lines = input.lineSequence().map(String::trim).filter(String::isNotEmpty).take(300).toList()
        val localWords = lines.map(::split)
        val flat = localWords.flatten()
        require(flat.isNotEmpty() && flat.size <= 2000 && recognized.size in 1..4000) { "Use the lyrics for one song" }
        val m = recognized.size
        val n = flat.size
        val keysA = flat.map { key(it.text) }
        val keysB = recognized.map { key(it.text) }
        val stride = m + 1
        val dp = ShortArray((n + 1) * stride)
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            dp[i * stride + j] = if (keysA[i] == keysB[j]) (1 + dp[(i + 1) * stride + j + 1]).toShort()
            else maxOf(dp[(i + 1) * stride + j], dp[i * stride + j + 1])
        }
        require(dp[0] * 100 >= n * 50) { "Too few words matched this performance. Try a cleaner recording or transcribe without pasted lyrics." }
        val wordMatches = arrayOfNulls<Word>(n)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            if (keysA[i] == keysB[j]) { wordMatches[i] = recognized[j]; i++; j++ }
            else if (dp[(i + 1) * stride + j] > dp[i * stride + j + 1]) i++ else j++
        }
        var cursor = 0
        val output = lines.mapIndexedNotNull { index, text ->
            val words = localWords[index].map { word ->
                val recognizedWord = wordMatches[cursor++]
                word.copy(start = recognizedWord?.start, end = recognizedWord?.end)
            }
            val first = words.firstNotNullOfOrNull { it.start } ?: return@mapIndexedNotNull null
            // Preserve original text; use line-only timing where we cannot time every word reliably.
            render(text, first, if (words.all { it.start != null }) words else emptyList())
        }
        require(output.size == lines.size) { "Some lines could not be located. No existing lyrics were replaced." }
        return output.joinToString("\n")
    }

    private fun key(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
    private fun render(text: String, start: Long, words: List<Word>): String {
        fun safe(s: String) = s.replace('<', '‹').replace('>', '›').replace('[', '［').replace(']', '］')
        val simple = "[${timestamp(start)}]${safe(text)}"
        if (words.isEmpty() || words.any { it.start == null } || words.zipWithNext().any { (a, b) -> b.start!! <= a.start!! }) return simple
        return buildString {
            append('[').append(timestamp(start)).append(']')
            append(safe(text.take(words.first().offset)))
            words.forEachIndexed { index, word ->
                append('<').append(timestamp(word.start!!)).append('>')
                val next = words.getOrNull(index + 1)?.offset ?: text.length
                append(safe(text.substring(word.offset, next)))
            }
            words.last().end?.takeIf { it > words.last().start!! }?.let { append('<').append(timestamp(it)).append('>') }
        }
    }

    private fun timestamp(ms: Long) = String.format(Locale.ROOT, "%02d:%02d.%03d", ms / 60_000, ms / 1_000 % 60, ms % 1_000)
}
