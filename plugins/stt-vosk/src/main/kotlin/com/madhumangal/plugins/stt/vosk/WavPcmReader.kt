package com.madhumangal.plugins.stt.vosk

import java.io.File
import java.io.FileInputStream
import kotlin.math.sqrt

internal data class WavHeaderInfo(
    val sampleRateHz: Int,
    val channels: Int,
    val dataOffset: Long
)

/**
 * Pure WAV header reader, silence detector, and multi-channel PCM downmixer for offline Vosk decoding.
 */
internal object WavPcmReader {

    const val DEFAULT_SAMPLE_RATE_HZ = 16_000
    private const val CANONICAL_WAV_HEADER_SIZE = 44
    private const val WAV_SCAN_BYTES = 256
    private const val BUFFER_BYTES = 4096
    private const val SILENCE_RMS_THRESHOLD = 10.0

    fun parseHeader(file: File): WavHeaderInfo {
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(WAV_SCAN_BYTES)
                val read = fis.read(header)
                if (read < CANONICAL_WAV_HEADER_SIZE) {
                    return WavHeaderInfo(DEFAULT_SAMPLE_RATE_HZ, 1, CANONICAL_WAV_HEADER_SIZE.toLong())
                }
                val channels = ((header[22].toInt() and 0xFF) or ((header[23].toInt() and 0xFF) shl 8))
                    .coerceAtLeast(1)
                val sampleRate = ((header[24].toInt() and 0xFF) or
                    ((header[25].toInt() and 0xFF) shl 8) or
                    ((header[26].toInt() and 0xFF) shl 16) or
                    ((header[27].toInt() and 0xFF) shl 24))
                    .let { if (it > 0) it else DEFAULT_SAMPLE_RATE_HZ }

                val dataOffset = findDataChunkOffset(header, read) ?: CANONICAL_WAV_HEADER_SIZE.toLong()
                WavHeaderInfo(sampleRate, channels, dataOffset)
            }
        } catch (_: Exception) {
            WavHeaderInfo(DEFAULT_SAMPLE_RATE_HZ, 1, CANONICAL_WAV_HEADER_SIZE.toLong())
        }
    }

    fun isSilentWav(file: File, wavInfo: WavHeaderInfo): Boolean {
        val buffer = ByteArray(BUFFER_BYTES)
        var sumSquares = 0.0
        var sampleCount = 0L
        FileInputStream(file).use { fis ->
            skipBytesFully(fis, wavInfo.dataOffset)
            var bytesRead: Int
            while (fis.read(buffer).also { bytesRead = it } != -1) {
                var i = 0
                while (i < bytesRead - 1) {
                    val sample = ((buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8))
                        .toShort()
                        .toDouble()
                    sumSquares += sample * sample
                    sampleCount++
                    i += 2
                }
            }
        }
        if (sampleCount == 0L) return true
        return sqrt(sumSquares / sampleCount.toDouble()) < SILENCE_RMS_THRESHOLD
    }

    fun downmixToMonoIfNeeded(buffer: ByteArray, length: Int, channels: Int): ByteArray {
        val validLength = length.coerceAtMost(buffer.size)
        if (channels <= 1) {
            return if (validLength == buffer.size) buffer else buffer.copyOf(validLength)
        }
        val frameSize = channels * 2
        val frameCount = validLength / frameSize
        if (frameCount <= 0) return ByteArray(0)
        val mono = ByteArray(frameCount * 2)
        for (frame in 0 until frameCount) {
            var sum = 0
            val baseOffset = frame * frameSize
            for (ch in 0 until channels) {
                val idx = baseOffset + ch * 2
                val sample = ((buffer[idx].toInt() and 0xFF) or (buffer[idx + 1].toInt() shl 8))
                    .toShort()
                    .toInt()
                sum += sample
            }
            val avg = (sum / channels).coerceIn(-32768, 32767)
            mono[frame * 2] = (avg and 0xFF).toByte()
            mono[frame * 2 + 1] = ((avg shr 8) and 0xFF).toByte()
        }
        return mono
    }

    fun skipBytesFully(fis: FileInputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0L) {
            val skipped = fis.skip(remaining)
            if (skipped <= 0L) {
                if (fis.read() == -1) break
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }

    private fun findDataChunkOffset(header: ByteArray, length: Int): Long? {
        var offset = 12
        while (offset + 8 <= length) {
            val isData = header[offset] == 'd'.code.toByte() &&
                header[offset + 1] == 'a'.code.toByte() &&
                header[offset + 2] == 't'.code.toByte() &&
                header[offset + 3] == 'a'.code.toByte()
            if (isData) {
                return (offset + 8).toLong()
            }
            val chunkSize = (header[offset + 4].toInt() and 0xFF) or
                ((header[offset + 5].toInt() and 0xFF) shl 8) or
                ((header[offset + 6].toInt() and 0xFF) shl 16) or
                ((header[offset + 7].toInt() and 0xFF) shl 24)
            if (chunkSize < 0) break
            offset += 8 + chunkSize + (chunkSize and 1)
        }
        return null
    }
}
