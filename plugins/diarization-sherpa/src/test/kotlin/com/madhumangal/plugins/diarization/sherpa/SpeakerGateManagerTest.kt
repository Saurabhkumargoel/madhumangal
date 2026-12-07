package com.madhumangal.plugins.diarization.sherpa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerGateManagerTest {

    @Test
    fun `allows commit when disabled or no voiceprint enrolled`() {
        val gate = SpeakerGateManager()
        assertTrue(gate.evaluate(null).allowCommit)

        gate.setEnabled(true)
        assertTrue(gate.evaluate(floatArrayOf(1f, 0f)).allowCommit)
    }

    @Test
    fun `filters background speaker and allows matching target speaker`() {
        val gate = SpeakerGateManager()
        gate.setEnabled(true)
        gate.setThreshold(0.70f)
        gate.setTargetVoiceprint(floatArrayOf(1.0f, 0.0f, 0.0f))

        val match = gate.evaluate(floatArrayOf(0.95f, 0.05f, 0.0f))
        assertTrue(match.allowCommit)
        assertEquals("target_speaker_matched", match.reason)

        val background = gate.evaluate(floatArrayOf(0.0f, 1.0f, 0.0f))
        assertFalse(background.allowCommit)
        assertEquals("background_speaker_filtered", background.reason)

        val invalid = gate.evaluate(floatArrayOf(1.0f))
        assertFalse(invalid.allowCommit)
        assertEquals("invalid_candidate_embedding", invalid.reason)
    }
}
