package com.madhumangal.core.audio

import kotlin.math.roundToInt

/**
 * Dual-bus audio output frame separating the invariant 16 kHz analysis stream
 * from the user-configured archival recording stream.
 */
data class DualBusFrame(
    val analysisPcm16kHz: ByteArray,
    val archivalPcm: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DualBusFrame) return false
        return analysisPcm16kHz.contentEquals(other.analysisPcm16kHz) &&
            archivalPcm.contentEquals(other.archivalPcm)
    }

    override fun hashCode(): Int {
        var result = analysisPcm16kHz.contentHashCode()
        result = 31 * result + archivalPcm.contentHashCode()
        return result
    }
}

/**
 * Splits raw hardware PCM once into two independent streams:
 * - Branch A (Analysis Bus): ALWAYS 16,000 Hz, mono, 16-bit PCM for STT/VAD/Diarization.
 * - Branch B (Archival Bus): Resampled independently to [archivalSampleRate].
 */
class DualBusAudioSplitter(
    val hardwareSampleRate: Int,
    val archivalSampleRate: Int
) {
    private val analysisResampler = PcmResampler(hardwareSampleRate, ANALYSIS_SAMPLE_RATE_HZ)
    private val archivalResampler = PcmResampler(hardwareSampleRate, archivalSampleRate)

    fun split(input: ByteArray, length: Int): DualBusFrame {
        if (length <= 0) return DualBusFrame(ByteArray(0), ByteArray(0))
        val analysisPcm = analysisResampler.resample(input, length)
        val archivalPcm = if (archivalSampleRate == ANALYSIS_SAMPLE_RATE_HZ) {
            analysisPcm.copyOf()
        } else {
            archivalResampler.resample(input, length)
        }
        return DualBusFrame(
            analysisPcm16kHz = analysisPcm,
            archivalPcm = archivalPcm
        )
    }

    companion object {
        const val ANALYSIS_SAMPLE_RATE_HZ = 16000
    }
}

/**
 * Linear-interpolation PCM Resampler for 16-bit Mono Little-Endian Audio.
 * Converts PCM audio stream between any hardware sampling rate (e.g. 16000, 44100, 48000)
 * and target sampling rate (8000, 16000, 22050, 44100) with zero pitch distortion.
 */
class PcmResampler(
    val inSampleRate: Int,
    val outSampleRate: Int
) {
    init {
        require(inSampleRate > 0) { "inSampleRate must be > 0, got $inSampleRate" }
        require(outSampleRate > 0) { "outSampleRate must be > 0, got $outSampleRate" }
    }

    private val isPassThrough = (inSampleRate == outSampleRate)
    private val ratio = inSampleRate.toDouble() / outSampleRate.toDouble()

    /**
     * Resamples the given 16-bit mono PCM byte array from [inSampleRate] to [outSampleRate].
     * @param input Raw bytes of 16-bit little-endian PCM
     * @param length Number of valid bytes in [input]
     * @return New byte array resampled to [outSampleRate]
     */
    fun resample(input: ByteArray, length: Int): ByteArray {
        val safeLength = length.coerceAtMost(input.size)
        if (safeLength <= 0) return ByteArray(0)
        if (isPassThrough) {
            return input.copyOf(safeLength)
        }

        val inSamplesCount = safeLength / 2
        if (inSamplesCount == 0) return ByteArray(0)

        val outSamplesCount = (inSamplesCount / ratio).roundToInt().coerceAtLeast(1)
        val output = ByteArray(outSamplesCount * 2)

        for (i in 0 until outSamplesCount) {
            val inPos = i * ratio
            val idx = inPos.toInt()
            val frac = inPos - idx

            val s1 = getSample(input, idx, inSamplesCount)
            val s2 = if (idx + 1 < inSamplesCount) getSample(input, idx + 1, inSamplesCount) else s1

            val interpolated = ((1.0 - frac) * s1 + frac * s2).roundToInt().coerceIn(-32768, 32767)

            output[i * 2] = (interpolated and 0xFF).toByte()
            output[i * 2 + 1] = ((interpolated shr 8) and 0xFF).toByte()
        }

        return output
    }

    private fun getSample(buffer: ByteArray, index: Int, maxSamples: Int): Short {
        if (index < 0 || index >= maxSamples) return 0
        val byteIndex = index * 2
        val low = buffer[byteIndex].toInt() and 0xFF
        val high = buffer[byteIndex + 1].toInt()
        return ((high shl 8) or low).toShort()
    }
}
