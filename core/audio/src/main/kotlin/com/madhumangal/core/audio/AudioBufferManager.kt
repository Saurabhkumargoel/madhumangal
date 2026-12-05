package com.madhumangal.core.audio

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sqrt

/**
 * Disk-backed streaming ring writer for continuous PCM audio segmentation.
 * Streams incoming PCM directly to `.active_segment.pcm` in small buffered chunks (8 KB)
 * and flushes periodically so multi-hour recordings consume O(1) heap RAM.
 */
class AudioBufferManager(
    var outputDirectory: File,
    bufferLengthSeconds: Int = 1800,
    overlapSeconds: Int = 10,
    var sampleRate: Int = 16000,
    var skipSilence: Boolean = true,
    private val onSegmentCreated: (file: File, startTimeMillis: Long, endTimeMillis: Long, durationSeconds: Int, overlapSeconds: Int) -> Unit
) {

    val bytesPerSample: Int = 2 // 16-bit mono
    val bytesPerSecond: Int
        get() = sampleRate * bytesPerSample

    var bufferLengthSeconds: Int = bufferLengthSeconds.coerceAtLeast(5)
        set(value) {
            field = value.coerceAtLeast(5)
        }

    var overlapSeconds: Int = overlapSeconds.coerceAtLeast(0)
        set(value) {
            field = value.coerceAtLeast(0)
        }

    private var activeRawFile: File? = null
    private var activeOut: BufferedOutputStream? = null
    private var lastFlushTimeMs: Long = 0L
    private var cycleStartTimeMillis: Long = System.currentTimeMillis()
    private var accumulatedCycleBytes: Long = 0L
    private var activeRawBytes: Long = 0L
    private var sumSquares: Double = 0.0
    private var sampleCount: Long = 0L
    private val segmentCounter = AtomicInteger(1)

    @Synchronized
    fun appendPcmData(data: ByteArray, length: Int) {
        val safeLength = length.coerceAtMost(data.size)
        if (safeLength <= 0) return

        ensureStreamOpen()
        activeOut?.write(data, 0, safeLength)
        activeRawBytes += safeLength
        accumulatedCycleBytes += safeLength
        accumulateRms(data, safeLength)

        val now = System.currentTimeMillis()
        if (now - lastFlushTimeMs >= FLUSH_INTERVAL_MS) {
            activeOut?.flush()
            lastFlushTimeMs = now
        }

        val targetCycleBytes = bufferLengthSeconds.toLong() * bytesPerSecond.toLong()
        if (accumulatedCycleBytes >= targetCycleBytes) {
            flushSegment()
        }
    }

    @Synchronized
    fun flushSegment() {
        closeActiveStream()

        val rawFile = activeRawFile
        if (rawFile == null || !rawFile.exists() || activeRawBytes <= 0L) {
            rawFile?.delete()
            activeRawFile = null
            resetCounters()
            return
        }

        val endTimeMillis = System.currentTimeMillis()
        val bps = bytesPerSecond.coerceAtLeast(1)
        val rawLengthBytes = rawFile.length()
        if (rawLengthBytes <= 0L) {
            rawFile.delete()
            activeRawFile = null
            resetCounters()
            return
        }

        val totalDurationSeconds = (rawLengthBytes / bps).toInt().coerceAtLeast(1)
        val hasSpeech = if (skipSilence) isSpeechPresent(rawLengthBytes) else true

        if (hasSpeech) {
            ensureOutputDirectory()
            val timestampStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(cycleStartTimeMillis))
            val fileName = "chunk_${timestampStr}_${segmentCounter.getAndIncrement()}.wav"
            val outputFile = File(outputDirectory, fileName)

            val success = WavFileWriter.finalizeRawPcmToWav(
                rawPcmFile = rawFile,
                wavOutputFile = outputFile,
                sampleRate = sampleRate,
                channels = 1
            )
            if (success) {
                onSegmentCreated(outputFile, cycleStartTimeMillis, endTimeMillis, totalDurationSeconds, overlapSeconds)
            }
        }

        val overlapBytes = overlapSeconds.toLong() * bps.toLong()
        resetCounters()

        if (rawLengthBytes > overlapBytes && overlapBytes > 0L) {
            carryForwardOverlapTail(rawFile, rawLengthBytes, overlapBytes)
        } else {
            rawFile.delete()
            activeRawFile = null
            cycleStartTimeMillis = System.currentTimeMillis()
        }
    }

    @Synchronized
    fun clear() {
        closeActiveStream()
        activeRawFile?.delete()
        File(outputDirectory, ACTIVE_RAW_FILE_NAME).delete()
        File(outputDirectory, OVERLAP_TMP_FILE_NAME).delete()
        activeRawFile = null
        resetCounters()
        cycleStartTimeMillis = System.currentTimeMillis()
    }

    private fun ensureStreamOpen() {
        if (activeOut != null) return
        ensureOutputDirectory()
        val rawFile = File(outputDirectory, ACTIVE_RAW_FILE_NAME)
        activeRawFile = rawFile
        activeOut = BufferedOutputStream(FileOutputStream(rawFile, false), STREAM_BUFFER_BYTES)
        lastFlushTimeMs = System.currentTimeMillis()
        cycleStartTimeMillis = System.currentTimeMillis()
        resetCounters()
    }

    private fun ensureOutputDirectory() {
        if (!outputDirectory.exists()) {
            outputDirectory.mkdirs()
        }
    }

    private fun closeActiveStream() {
        try {
            activeOut?.flush()
        } catch (_: Exception) {
        }
        try {
            activeOut?.close()
        } catch (_: Exception) {
        }
        activeOut = null
    }

    private fun resetCounters() {
        accumulatedCycleBytes = 0L
        activeRawBytes = 0L
        sumSquares = 0.0
        sampleCount = 0L
    }

    private fun accumulateRms(pcmData: ByteArray, length: Int) {
        var i = 0
        while (i < length - 1) {
            val sample = (pcmData[i].toInt() and 0xFF) or (pcmData[i + 1].toInt() shl 8)
            val shortVal = sample.toShort().toDouble()
            sumSquares += shortVal * shortVal
            sampleCount++
            i += 2
        }
    }

    private fun isSpeechPresent(totalBytes: Long): Boolean {
        if (totalBytes < MIN_SPEECH_CHECK_BYTES || sampleCount <= 0L) return false
        val rms = sqrt(sumSquares / sampleCount.toDouble())
        return rms > SPEECH_RMS_THRESHOLD
    }

    private fun carryForwardOverlapTail(rawFile: File, rawLengthBytes: Long, overlapBytes: Long) {
        ensureOutputDirectory()
        val tmpOverlapFile = File(outputDirectory, OVERLAP_TMP_FILE_NAME)
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        var copiedBytes = 0L

        try {
            RandomAccessFile(rawFile, "r").use { raf ->
                raf.seek(rawLengthBytes - overlapBytes)
                BufferedOutputStream(FileOutputStream(tmpOverlapFile, false), STREAM_BUFFER_BYTES).use { out ->
                    var remaining = overlapBytes
                    while (remaining > 0L) {
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = raf.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        accumulateRms(buffer, read)
                        copiedBytes += read
                        remaining -= read
                    }
                    out.flush()
                }
            }
            rawFile.delete()

            val nextRawFile = File(outputDirectory, ACTIVE_RAW_FILE_NAME)
            if (nextRawFile.exists()) {
                nextRawFile.delete()
            }
            val finalRawFile = if (tmpOverlapFile.renameTo(nextRawFile)) nextRawFile else tmpOverlapFile

            activeRawFile = finalRawFile
            activeRawBytes = copiedBytes
            cycleStartTimeMillis = System.currentTimeMillis() - (overlapSeconds * 1000L)
            activeOut = BufferedOutputStream(FileOutputStream(finalRawFile, true), STREAM_BUFFER_BYTES)
            lastFlushTimeMs = System.currentTimeMillis()
        } catch (_: Exception) {
            rawFile.delete()
            tmpOverlapFile.delete()
            activeRawFile = null
            resetCounters()
            cycleStartTimeMillis = System.currentTimeMillis()
        }
    }

    companion object {
        private const val ACTIVE_RAW_FILE_NAME = ".active_segment.pcm"
        private const val OVERLAP_TMP_FILE_NAME = ".active_segment.overlap.pcm"
        private const val STREAM_BUFFER_BYTES = 8192
        private const val FLUSH_INTERVAL_MS = 2500L
        private const val MIN_SPEECH_CHECK_BYTES = 400L
        private const val SPEECH_RMS_THRESHOLD = 160.0
    }
}
