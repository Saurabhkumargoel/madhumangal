package com.madhumangal.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class DualBusResamplerAndVadTest {

    @Test
    fun dualBusSplitterAlwaysOutputs16kHzAnalysisStreamAcrossHardwareAndArchivalRates() {
        val hardwareRates = listOf(8000, 44100, 48000)
        val archivalRates = listOf(8000, 22050)
        val durationSeconds = 1.0
        val toneHz = 440.0

        for (hwRate in hardwareRates) {
            val inputPcm = generateSineWavePcm(
                sampleRateHz = hwRate,
                frequencyHz = toneHz,
                durationSeconds = durationSeconds,
                amplitude = 8000.0
            )
            for (archivalRate in archivalRates) {
                val splitter = DualBusAudioSplitter(
                    hardwareSampleRate = hwRate,
                    archivalSampleRate = archivalRate
                )
                val frame = splitter.split(inputPcm, inputPcm.size)

                // Branch A must ALWAYS be 16,000 Hz mono 16-bit PCM = 32,000 bytes for 1.0s
                val expectedAnalysisBytes = 16000 * 2
                assertEquals(
                    "Branch A byte length mismatch for hw=$hwRate, archival=$archivalRate",
                    expectedAnalysisBytes,
                    frame.analysisPcm16kHz.size
                )

                // Branch B must independently match the configured archival sample rate
                val expectedArchivalBytes = archivalRate * 2
                assertEquals(
                    "Branch B byte length mismatch for hw=$hwRate, archival=$archivalRate",
                    expectedArchivalBytes,
                    frame.archivalPcm.size
                )

                // Frequency of Branch A must remain 440 Hz regardless of hwRate or archivalRate
                val estimatedFreqHz = estimateFrequencyHz(
                    pcm16BitMono = frame.analysisPcm16kHz,
                    sampleRateHz = DualBusAudioSplitter.ANALYSIS_SAMPLE_RATE_HZ
                )
                assertTrue(
                    "Expected ~440 Hz on Branch A for hw=$hwRate, archival=$archivalRate, got $estimatedFreqHz Hz",
                    abs(estimatedFreqHz - toneHz) <= 3.0
                )
            }
        }
    }

    @Test
    fun vadFrameTrackerComputesExactFrameOffsetTimestampsWithoutHardcodedDeltas() {
        val tracker = VadFrameTracker()
        val bytesPerMs = 32 // 16,000 Hz * 2 bytes/sample / 1000 ms

        // 1000 ms silence -> 1500 ms speech -> 500 ms silence (total 3000 ms)
        tracker.markSpeechFrame(1000 * bytesPerMs, isSpeech = false)
        tracker.markSpeechFrame(1500 * bytesPerMs, isSpeech = true)
        tracker.markSpeechFrame(500 * bytesPerMs, isSpeech = false)

        assertEquals(3000L, tracker.currentTimelineMs())
        val (firstStart, firstEnd) = tracker.resolveUtteranceWindow(estimatedSilenceTailMs = 200L)
        assertEquals(1000L, firstStart)
        assertEquals(2500L, firstEnd)

        // Second utterance: 2000 ms silence (timeline 5000) -> 800 ms speech (timeline 5800)
        tracker.markSpeechFrame(2000 * bytesPerMs, isSpeech = false)
        tracker.markSpeechFrame(800 * bytesPerMs, isSpeech = true)

        assertEquals(5800L, tracker.currentTimelineMs())
        val (secondStart, secondEnd) = tracker.resolveUtteranceWindow(estimatedSilenceTailMs = 200L)
        assertEquals(5000L, secondStart)
        assertEquals(5800L, secondEnd)

        tracker.reset()
        assertEquals(0L, tracker.totalSamples16k)
        assertEquals(0L, tracker.currentTimelineMs())
    }

    @Test
    fun vadFrameTrackerDetectsSpeechAboveThresholdAndRejectsSilence() {
        val tracker = VadFrameTracker()
        val silence = ByteArray(3200) // 100 ms of zero PCM
        assertFalse(tracker.isSpeechFrame(silence, silence.size))

        val lowNoise = ByteArray(3200) { idx -> if (idx % 2 == 0) 40 else 0 }
        assertFalse(tracker.isSpeechFrame(lowNoise, lowNoise.size))

        val speechSine = generateSineWavePcm(
            sampleRateHz = 16000,
            frequencyHz = 440.0,
            durationSeconds = 0.1,
            amplitude = 4000.0
        )
        assertTrue(tracker.isSpeechFrame(speechSine, speechSine.size))
    }

    private fun generateSineWavePcm(
        sampleRateHz: Int,
        frequencyHz: Double,
        durationSeconds: Double,
        amplitude: Double
    ): ByteArray {
        val sampleCount = (sampleRateHz * durationSeconds).roundToInt()
        val pcm = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val angle = 2.0 * PI * frequencyHz * i / sampleRateHz.toDouble()
            val sample = (sin(angle) * amplitude).roundToInt().coerceIn(-32768, 32767)
            pcm[i * 2] = (sample and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }
        return pcm
    }

    private fun estimateFrequencyHz(pcm16BitMono: ByteArray, sampleRateHz: Int): Double {
        val sampleCount = pcm16BitMono.size / 2
        if (sampleCount < 2) return 0.0
        var upwardCrossings = 0
        var prev = readSample(pcm16BitMono, 0)
        for (i in 1 until sampleCount) {
            val curr = readSample(pcm16BitMono, i)
            if (prev <= 0 && curr > 0) {
                upwardCrossings++
            }
            prev = curr
        }
        val durationSec = sampleCount.toDouble() / sampleRateHz.toDouble()
        return upwardCrossings / durationSec
    }

    private fun readSample(pcm: ByteArray, index: Int): Short {
        val low = pcm[index * 2].toInt() and 0xFF
        val high = pcm[index * 2 + 1].toInt()
        return ((high shl 8) or low).toShort()
    }
}
