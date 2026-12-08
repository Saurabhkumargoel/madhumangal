package com.madhumangal.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotAudioArbitratorTest {

    @Test
    fun `beginTtsUtterance pauses STT before speak and locks out through 1200ms cooldown`() {
        var nowMs = 1_000L
        val arbitrator = BotAudioArbitrator(clockMs = { nowMs })

        assertEquals(BotAudioState.IDLE, arbitrator.state.value)
        assertFalse(arbitrator.shouldRejectTranscript("Madhu, what is the time?"))
        assertTrue(arbitrator.onStartListening())
        assertEquals(BotAudioState.LISTENING, arbitrator.state.value)
        assertFalse(arbitrator.shouldRejectTranscript("Madhu, what is the time?"))

        var pausedBeforeSpeak = false
        arbitrator.beginTtsUtterance("The current time is 09:30 AM.") {
            pausedBeforeSpeak = arbitrator.state.value == BotAudioState.TTS_SPEAKING && arbitrator.isSttLockedOut
        }
        assertTrue(pausedBeforeSpeak)
        assertEquals(BotAudioState.TTS_SPEAKING, arbitrator.state.value)
        assertTrue(arbitrator.isSttLockedOut)

        nowMs += 1_500L
        arbitrator.endTtsUtterance()
        assertEquals(BotAudioState.POST_TTS_COOLDOWN, arbitrator.state.value)
        assertTrue(arbitrator.isSttLockedOut)
        assertFalse(arbitrator.completeCooldownIfElapsed())

        nowMs += BotAudioArbitrator.POST_TTS_COOLDOWN_MS - 1L
        assertTrue(arbitrator.isSttLockedOut)
        assertFalse(arbitrator.completeCooldownIfElapsed())

        nowMs += 1L
        assertFalse(arbitrator.isSttLockedOut)
        assertTrue(arbitrator.completeCooldownIfElapsed())
        assertEquals(BotAudioState.LISTENING, arbitrator.state.value)
    }

    @Test
    fun `shouldRejectTranscript rejects ONLY during TTS or cooldown and never normal user speech`() {
        var nowMs = 5_000L
        val arbitrator = BotAudioArbitrator(clockMs = { nowMs })

        // Normal user speech in IDLE and LISTENING is never rejected
        assertFalse(arbitrator.shouldRejectTranscript("what is the time"))
        arbitrator.onStartListening()
        assertFalse(arbitrator.shouldRejectTranscript("Your phone battery is at 84 percent."))

        // During TTS speaking, echo is rejected
        arbitrator.beginTtsUtterance("Your phone battery is at 84 percent.") {}
        assertTrue(arbitrator.shouldRejectTranscript("your phone battery is at 84 percent"))
        assertTrue(arbitrator.shouldRejectTranscript("hello"))

        // During post-TTS cooldown, echo is rejected
        nowMs += 1_000L
        arbitrator.endTtsUtterance()
        assertTrue(arbitrator.shouldRejectTranscript("your phone battery is at 84 percent"))
        assertTrue(arbitrator.shouldRejectTranscript("what is the time"))

        // Once cooldown finishes, normal user speech (even overlapping words) triggers cleanly
        nowMs += BotAudioArbitrator.POST_TTS_COOLDOWN_MS
        assertFalse(arbitrator.isSttLockedOut)
        assertTrue(arbitrator.completeCooldownIfElapsed())
        assertFalse(arbitrator.shouldRejectTranscript("what is the time"))
        assertFalse(arbitrator.shouldRejectTranscript("your phone battery is at 84 percent"))
        assertFalse(arbitrator.shouldRejectTranscript("set a reminder for tomorrow morning"))
    }

    @Test
    fun `completeTtsWithoutPlayback recovers immediately without getting stuck in TTS_SPEAKING`() {
        val arbitrator = BotAudioArbitrator(clockMs = { 2_000L })
        arbitrator.onStartListening()
        arbitrator.beginTtsUtterance("Hello") {}
        assertEquals(BotAudioState.TTS_SPEAKING, arbitrator.state.value)

        assertTrue(arbitrator.completeTtsWithoutPlayback())
        assertEquals(BotAudioState.LISTENING, arbitrator.state.value)
        assertFalse(arbitrator.isSttLockedOut)
        assertFalse(arbitrator.shouldRejectTranscript("Madhu, what is the date?"))
    }
}
