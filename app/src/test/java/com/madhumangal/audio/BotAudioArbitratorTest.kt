package com.madhumangal.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotAudioArbitratorTest {

    @Test
    fun `beginTtsUtterance pauses STT before speak and locks out through 750ms cooldown`() {
        var nowMs = 1_000L
        val arbitrator = BotAudioArbitrator(clockMs = { nowMs })

        assertEquals(BotAudioState.IDLE, arbitrator.state.value)
        assertTrue(arbitrator.onStartListening())
        assertEquals(BotAudioState.LISTENING, arbitrator.state.value)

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

        nowMs += 749L
        assertTrue(arbitrator.isSttLockedOut)
        assertFalse(arbitrator.completeCooldownIfElapsed())

        nowMs += 1L
        assertFalse(arbitrator.isSttLockedOut)
        assertTrue(arbitrator.completeCooldownIfElapsed())
        assertEquals(BotAudioState.LISTENING, arbitrator.state.value)
    }

    @Test
    fun `shouldRejectTranscript blocks TTS echo during and shortly after cooldown`() {
        var nowMs = 5_000L
        val arbitrator = BotAudioArbitrator(clockMs = { nowMs })
        arbitrator.onStartListening()

        arbitrator.beginTtsUtterance("Your phone battery is at 84 percent.") {}
        assertTrue(arbitrator.shouldRejectTranscript("hello"))

        nowMs += 1_000L
        arbitrator.endTtsUtterance()
        assertTrue(arbitrator.shouldRejectTranscript("what is the time"))

        // Advance past 750ms cooldown, still within echo memory window
        nowMs += BotAudioArbitrator.POST_TTS_COOLDOWN_MS + 100L
        assertFalse(arbitrator.isSttLockedOut)
        assertTrue(arbitrator.completeCooldownIfElapsed())

        assertTrue(arbitrator.shouldRejectTranscript("your phone battery is at 84 percent"))
        assertTrue(arbitrator.shouldRejectTranscript("battery is at 84 percent!"))
        assertFalse(arbitrator.shouldRejectTranscript("set a reminder for tomorrow morning"))
    }
}
