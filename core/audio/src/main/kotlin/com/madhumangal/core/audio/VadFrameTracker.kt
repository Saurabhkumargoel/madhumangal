package com.madhumangal.core.audio

import kotlin.math.sqrt

/**
 * Tracks exact 16,000 Hz PCM sample/frame offsets since session start alongside
 * VAD speech-active segments, yielding deterministic utterance timestamps for SRT subtitles.
 */
class VadFrameTracker {

    var totalSamples16k: Long = 0L
        private set

    private var activeUtteranceStartMs: Long? = null
    private var lastSpeechEndMs: Long = 0L
    private var lastResolvedEndMs: Long = 0L

    @Synchronized
    fun markSpeechFrame(pcm16kByteCount: Int, isSpeech: Boolean) {
        val samples = (pcm16kByteCount / BYTES_PER_SAMPLE).coerceAtLeast(0)
        val frameStartMs = (totalSamples16k * 1000L) / SAMPLE_RATE_16K
        totalSamples16k += samples
        val frameEndMs = (totalSamples16k * 1000L) / SAMPLE_RATE_16K

        if (isSpeech && samples > 0) {
            val currentStart = activeUtteranceStartMs
            val gapExceeded = currentStart != null &&
                lastSpeechEndMs > 0L &&
                (frameStartMs - lastSpeechEndMs) > MAX_PAUSE_IN_UTTERANCE_MS

            if (currentStart == null || gapExceeded) {
                activeUtteranceStartMs = frameStartMs.coerceAtLeast(lastResolvedEndMs)
            }
            lastSpeechEndMs = frameEndMs
        }
    }

    @Synchronized
    fun currentTimelineMs(): Long = (totalSamples16k * 1000L) / SAMPLE_RATE_16K

    @Synchronized
    fun resolveUtteranceWindow(estimatedSilenceTailMs: Long = 200L): Pair<Long, Long> {
        val timelineMs = currentTimelineMs()
        val tailMs = estimatedSilenceTailMs.coerceAtLeast(0L)
        val speechStart = activeUtteranceStartMs

        val startMs: Long
        val endMs: Long

        if (speechStart != null && lastSpeechEndMs > speechStart) {
            startMs = speechStart.coerceAtLeast(0L)
            endMs = lastSpeechEndMs
                .coerceAtMost(timelineMs.coerceAtLeast(startMs + 1L))
                .coerceAtLeast(startMs + 1L)
        } else if (speechStart != null) {
            startMs = speechStart.coerceAtLeast(0L)
            endMs = maxOf(timelineMs - tailMs, startMs + 1L)
        } else {
            val candidateEnd = (timelineMs - tailMs).coerceAtLeast(lastResolvedEndMs + 1L)
            startMs = lastResolvedEndMs.coerceIn(0L, candidateEnd - 1L)
            endMs = candidateEnd.coerceAtLeast(startMs + 1L)
        }

        lastResolvedEndMs = endMs
        activeUtteranceStartMs = null
        lastSpeechEndMs = 0L
        return Pair(startMs, endMs)
    }

    @Synchronized
    fun reset() {
        totalSamples16k = 0L
        activeUtteranceStartMs = null
        lastSpeechEndMs = 0L
        lastResolvedEndMs = 0L
    }

    fun isSpeechFrame(
        pcm16k: ByteArray,
        length: Int,
        rmsThreshold: Double = DEFAULT_RMS_THRESHOLD
    ): Boolean {
        val safeLength = length.coerceAtMost(pcm16k.size)
        val samples = safeLength / BYTES_PER_SAMPLE
        if (samples <= 0) return false

        var sumSquares = 0.0
        var i = 0
        while (i < safeLength - 1) {
            val sample = (pcm16k[i].toInt() and 0xFF) or (pcm16k[i + 1].toInt() shl 8)
            val shortVal = sample.toShort().toDouble()
            sumSquares += shortVal * shortVal
            i += 2
        }
        return sqrt(sumSquares / samples.toDouble()) > rmsThreshold
    }

    companion object {
        const val SAMPLE_RATE_16K = 16000L
        const val BYTES_PER_SAMPLE = 2
        const val DEFAULT_RMS_THRESHOLD = 160.0
        private const val MAX_PAUSE_IN_UTTERANCE_MS = 4000L
    }
}
