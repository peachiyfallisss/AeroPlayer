package com.peach.aeroplayer.data.concert

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import java.nio.ByteOrder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Decodes only the requested section, preserving its time origin, including leading silence. */
internal object ConcertAudioDecoder {
    const val MAX_DURATION_MS = 10 * 60 * 1_000L
    private const val RATE = 16_000

    suspend fun decode(context: Context, uri: Uri, startMs: Long, endMs: Long): FloatArray {
        require(startMs >= 0 && endMs - startMs in 1L..MAX_DURATION_MS) { "Choose a clip of up to 10 minutes" }
        val clock = currentCoroutineContext()
        val pcm = FloatArray(((endMs - startMs) * RATE / 1000).toInt())
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val stream = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("This file has no audio track")
            val format = extractor.getTrackFormat(stream)
            fun MediaFormat.integer(key: String, fallback: Int) = if (containsKey(key)) getInteger(key) else fallback
            var rate = format.integer(MediaFormat.KEY_SAMPLE_RATE, 0)
            var channels = format.integer(MediaFormat.KEY_CHANNEL_COUNT, 0)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val codec = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()
            extractor.selectTrack(stream)
            extractor.seekTo(startMs * 1_000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var inputEnded = false
            var outputEnded = false
            var wroteAudio = false
            var lastProgress = SystemClock.elapsedRealtime()
            val info = MediaCodec.BufferInfo()
            val startUs = startMs * 1_000
            val endUs = endMs * 1_000
            var nextOutputFrame = 0
            while (!outputEnded) {
                clock.ensureActive()
                check(SystemClock.elapsedRealtime() - lastProgress < 15_000) { "Audio decoder stopped responding" }
                if (!inputEnded) {
                    val index = codec.dequeueInputBuffer(5_000)
                    if (index >= 0) {
                        val sampleTime = extractor.sampleTime
                        val input = requireNotNull(codec.getInputBuffer(index))
                        input.clear()
                        val count = if (sampleTime < 0 || sampleTime >= endUs + 250_000) -1 else extractor.readSampleData(input, 0)
                        if (count < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(index, 0, count, sampleTime, 0)
                            extractor.advance()
                        }
                        lastProgress = SystemClock.elapsedRealtime()
                    }
                }
                when (val index = codec.dequeueOutputBuffer(info, 5_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val output = codec.outputFormat
                        rate = output.integer(MediaFormat.KEY_SAMPLE_RATE, rate)
                        channels = output.integer(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        encoding = output.integer(MediaFormat.KEY_PCM_ENCODING, encoding)
                    }
                    else -> if (index >= 0) {
                        try {
                            if (info.size > 0 && info.presentationTimeUs < endUs) {
                                require(channels in 1..32 && rate in 8_000..384_000)
                                val sampleBytes = when (encoding) {
                                    AudioFormat.ENCODING_PCM_16BIT -> 2
                                    AudioFormat.ENCODING_PCM_FLOAT -> 4
                                    else -> error("This decoder returned an unsupported PCM format")
                                }
                                val frameBytes = channels * sampleBytes
                                val frames = info.size / frameBytes
                                val buffer = requireNotNull(codec.getOutputBuffer(index)).order(ByteOrder.nativeOrder())
                                val offset = info.offset
                                val pts = info.presentationTimeUs
                                val first = kotlin.math.ceil((pts - startUs).toDouble() * RATE / 1_000_000).toInt()
                                val stop = kotlin.math.ceil((pts - startUs).toDouble() * RATE / 1_000_000 + frames.toDouble() * RATE / rate).toInt()
                                fun mono(frame: Int): Float {
                                    val base = offset + frame.coerceIn(0, frames - 1) * frameBytes
                                    var value = 0f
                                    repeat(channels) { channel ->
                                        val at = base + channel * sampleBytes
                                        value += if (sampleBytes == 2) buffer.getShort(at) / 32768f else buffer.getFloat(at)
                                    }
                                    return (value / channels).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                                }
                                val begin = maxOf(0, first, nextOutputFrame)
                                val finish = stop.coerceAtMost(pcm.size)
                                if (frames > 0 && finish > begin) {
                                    for (i in begin until finish) {
                                        val src = ((i.toDouble() * 1_000_000 / RATE + startUs - pts) * rate / 1_000_000)
                                            .coerceIn(0.0, (frames - 1).toDouble())
                                        val frame = src.toInt()
                                        val a = mono(frame)
                                        pcm[i] = a + (mono(frame + 1) - a) * (src - frame).toFloat()
                                    }
                                    nextOutputFrame = finish
                                    wroteAudio = true
                                }
                            }
                            outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || nextOutputFrame >= pcm.size
                            lastProgress = SystemClock.elapsedRealtime()
                        } finally { codec.releaseOutputBuffer(index, false) }
                    }
                }
            }
            check(wroteAudio && pcm.any { kotlin.math.abs(it) > .0001f }) { "No audible audio was found in this clip" }
            return pcm
        } finally {
            try { decoder?.release() } finally { extractor.release() }
        }
    }
}
