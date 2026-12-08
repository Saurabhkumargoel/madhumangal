package com.madhumangal.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotListeningGateTest {

    @Test
    fun `bot mic requires both active Bot tab and foreground resumed lifecycle by default`() {
        assertTrue(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = true, isAppForegroundResumed = true, allowBackgroundBotListening = false)
            )
        )
        assertFalse(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = false, isAppForegroundResumed = true, allowBackgroundBotListening = false)
            )
        )
        assertFalse(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = true, isAppForegroundResumed = false, allowBackgroundBotListening = false)
            )
        )
        assertFalse(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = false, isAppForegroundResumed = false, allowBackgroundBotListening = false)
            )
        )
    }

    @Test
    fun `tab switch or background stops active bot session without touching explicit recorder session`() {
        val tabSwitchedCtx = BotListeningContext(
            isBotTabActive = false,
            isAppForegroundResumed = true,
            allowBackgroundBotListening = false
        )
        val backgroundedCtx = BotListeningContext(
            isBotTabActive = true,
            isAppForegroundResumed = false,
            allowBackgroundBotListening = false
        )

        assertTrue(BotListeningGate.shouldStopBotSession(tabSwitchedCtx, isBotSessionActive = true))
        assertTrue(BotListeningGate.shouldStopBotSession(backgroundedCtx, isBotSessionActive = true))

        // Separate explicit Recorder / Continuous Transcription service is never stopped by Bot gate
        assertFalse(BotListeningGate.shouldStopBotSession(tabSwitchedCtx, isBotSessionActive = false))
        assertFalse(BotListeningGate.shouldStopBotSession(backgroundedCtx, isBotSessionActive = false))
    }

    @Test
    fun `explicit opt-in allows background bot listening`() {
        val optedInBackground = BotListeningContext(
            isBotTabActive = false,
            isAppForegroundResumed = false,
            allowBackgroundBotListening = true
        )
        assertTrue(BotListeningGate.shouldAllowBotMic(optedInBackground))
        assertFalse(BotListeningGate.shouldStopBotSession(optedInBackground, isBotSessionActive = true))
    }
}
