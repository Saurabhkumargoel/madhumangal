package com.madhumangal.core.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class DiskStreamingAudioBufferTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun streamsToActiveSegmentFileAndWritesValidRiffWavOnSpeechRotation() {
        val outputDir = tempFolder.newFolder("audio_segments")
        val emitted = mutableListOf<EmittedSegment>()

        val manager = AudioBufferManager(
            outputDirectory = outputDir,
            bufferLengthSeconds = 5,
            overlapSeconds = 0,
            sampleRate = 16000,
            skipSilence = true
        ) { file, startMs, endMs, durationSec, overlapSec ->
            emitted.add(EmittedSegment(file, startMs, endMs, durationSec, overlapSec))
        }

        // Write 2 seconds (64,000 bytes > 8 KB internal buffer) and verify incremental disk write
        val speechTwoSec = generateSpeechSine(sampleRate = 16000, seconds = 2, amplitude = 4000.0)
        manager.appendPcmData(speechTwoSec, speechTwoSec.size)

        val activeRaw = File(outputDir, ".active_segment.pcm")
        assertTrue("Expected .active_segment.pcm to exist mid-segment", activeRaw.exists())
        assertTrue("Expected non-zero bytes flushed incrementally to disk", activeRaw.length() > 0L)
        assertEquals(0, emitted.size)

        // Write 3 more seconds to hit the 5-second rotation threshold
        val speechThreeSec = generateSpeechSine(sampleRate = 16000, seconds = 3, amplitude = 4000.0)
        manager.appendPcmData(speechThreeSec, speechThreeSec.size)

        assertEquals(1, emitted.size)
        val wavFile = emitted.first().file
        assertTrue(wavFile.exists())
        assertEquals(5, emitted.first().durationSeconds)

        val expectedPcmBytes = 5 * 16000 * 2
        assertEquals(44L + expectedPcmBytes, wavFile.length())
        assertValidRiffWavHeader(wavFile, expectedSampleRate = 16000, expectedPcmBytes = expectedPcmBytes)
    }

    @Test
    fun carriesForwardOverlapTailBytesAccuratelyAcrossRotations() {
        val outputDir = tempFolder.newFolder("overlap_test")
        val emitted = mutableListOf<File>()

        val manager = AudioBufferManager(
            outputDirectory = outputDir,
            bufferLengthSeconds = 5,
            overlapSeconds = 2,
            sampleRate = 16000,
            skipSilence = true
        ) { file, _, _, _, _ ->
            emitted.add(file)
        }

        val segmentOnePcm = generateTaggedSpeechPcm(sampleRate = 16000, seconds = 5, tagOffset = 1000)
        manager.appendPcmData(segmentOnePcm, segmentOnePcm.size)
        assertEquals(1, emitted.size)

        val overlapBytesCount = 2 * 16000 * 2
        val expectedTail = segmentOnePcm.copyOfRange(segmentOnePcm.size - overlapBytesCount, segmentOnePcm.size)

        val activeRawAfterRotation = File(outputDir, ".active_segment.pcm")
        assertTrue(activeRawAfterRotation.exists())
        assertEquals(overlapBytesCount.toLong(), activeRawAfterRotation.length())

        // Append another 5s cycle; emitted WAV #2 must start with the exact 2s overlap tail
        val segmentTwoNewPcm = generateTaggedSpeechPcm(sampleRate = 16000, seconds = 5, tagOffset = 2000)
        manager.appendPcmData(segmentTwoNewPcm, segmentTwoNewPcm.size)
        assertEquals(2, emitted.size)

        val secondWavBytes = emitted[1].readBytes()
        val expectedSecondPcmSize = overlapBytesCount + segmentTwoNewPcm.size
        assertEquals(44 + expectedSecondPcmSize, secondWavBytes.size)
        val actualCarriedTail = secondWavBytes.copyOfRange(44, 44 + overlapBytesCount)
        assertArrayEquals(expectedTail, actualCarriedTail)
    }

    @Test
    fun syntheticSilenceAndSubThresholdNoiseEmitZeroWavSegmentsAndClearCleansFiles() {
        val outputDir = tempFolder.newFolder("silence_test")
        val emitted = mutableListOf<File>()

        val manager = AudioBufferManager(
            outputDirectory = outputDir,
            bufferLengthSeconds = 5,
            overlapSeconds = 1,
            sampleRate = 16000,
            skipSilence = true
        ) { file, _, _, _, _ ->
            emitted.add(file)
        }

        // 5s deterministic zero PCM triggers auto-rotation
        val zeroPcm = ByteArray(5 * 16000 * 2)
        manager.appendPcmData(zeroPcm, zeroPcm.size)
        assertEquals("Zero PCM must produce zero WAV segments", 0, emitted.size)

        // 5s deterministic low-amplitude noise (RMS ~ 50.0 < SPEECH_RMS_THRESHOLD 160.0)
        val subThresholdNoise = ByteArray(5 * 16000 * 2)
        for (i in 0 until subThresholdNoise.size step 2) {
            val valShort: Short = if ((i / 2) % 2 == 0) 50 else -50
            subThresholdNoise[i] = (valShort.toInt() and 0xFF).toByte()
            subThresholdNoise[i + 1] = ((valShort.toInt() shr 8) and 0xFF).toByte()
        }
        manager.appendPcmData(subThresholdNoise, subThresholdNoise.size)
        manager.flushSegment()
        assertEquals("Sub-threshold noise must produce zero WAV segments", 0, emitted.size)

        val wavFiles = outputDir.listFiles { f -> f.extension == "wav" } ?: emptyArray()
        assertEquals(0, wavFiles.size)

        // Clear removes .active_segment.pcm and temp overlap file cleanly
        manager.appendPcmData(ByteArray(3200), 3200)
        assertTrue(File(outputDir, ".active_segment.pcm").exists())
        manager.clear()
        assertFalse(File(outputDir, ".active_segment.pcm").exists())
        assertFalse(File(outputDir, ".active_segment.overlap.pcm").exists())
    }

    private fun generateSpeechSine(sampleRate: Int, seconds: Int, amplitude: Double): ByteArray {
        val totalSamples = sampleRate * seconds
        val pcm = ByteArray(totalSamples * 2)
        for (i in 0 until totalSamples) {
            val sample = (sin(2.0 * PI * 440.0 * i / sampleRate) * amplitude)
                .roundToInt()
                .coerceIn(-32768, 32767)
            pcm[i * 2] = (sample and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }
        return pcm
    }

    private fun generateTaggedSpeechPcm(sampleRate: Int, seconds: Int, tagOffset: Int): ByteArray {
        val totalSamples = sampleRate * seconds
        val pcm = ByteArray(totalSamples * 2)
        for (i in 0 until totalSamples) {
            val sign = if (i % 2 == 0) 1 else -1
            val sample = (sign * (3000 + ((i + tagOffset) % 500))).coerceIn(-32768, 32767)
            pcm[i * 2] = (sample and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }
        return pcm
    }

    private fun assertValidRiffWavHeader(wavFile: File, expectedSampleRate: Int, expectedPcmBytes: Int) {
        val bytes = wavFile.readBytes()
        assertTrue(bytes.size >= 44)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(bytes, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(bytes, 36, 4, Charsets.US_ASCII))

        val headerBuf = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(expectedPcmBytes + 36, headerBuf.getInt(4))
        assertEquals(16, headerBuf.getInt(16))
        assertEquals(1.toShort(), headerBuf.getShort(20)) // PCM format
        assertEquals(1.toShort(), headerBuf.getShort(22)) // Mono
        assertEquals(expectedSampleRate, headerBuf.getInt(24))
        assertEquals(expectedSampleRate * 2, headerBuf.getInt(28))
        assertEquals(2.toShort(), headerBuf.getShort(32)) // Block align
        assertEquals(16.toShort(), headerBuf.getShort(34)) // Bits per sample
        assertEquals(expectedPcmBytes, headerBuf.getInt(40))
    }

    private data class EmittedSegment(
        val file: File,
        val startMs: Long,
        val endMs: Long,
        val durationSeconds: Int,
        val overlapSeconds: Int
    )
}
