package com.madhumangal.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotListeningGateTest {

    @Test
    fun `always-active multi-tab and background bot listening is enabled by default`() {
        assertTrue(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = true, isAppForegroundResumed = true)
            )
        )
        assertTrue(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = false, isAppForegroundResumed = true)
            )
        )
        assertTrue(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = true, isAppForegroundResumed = false)
            )
        )
        assertTrue(
            BotListeningGate.shouldAllowBotMic(
                BotListeningContext(isBotTabActive = false, isAppForegroundResumed = false)
            )
        )
    }

    @Test
    fun `tab switch or background never stops active session under default always-active policy`() {
        val tabSwitchedCtx = BotListeningContext(isBotTabActive = false, isAppForegroundResumed = true)
        val backgroundedCtx = BotListeningContext(isBotTabActive = false, isAppForegroundResumed = false)

        assertFalse(BotListeningGate.shouldStopBotSession(tabSwitchedCtx, isBotSessionActive = true))
        assertFalse(BotListeningGate.shouldStopBotSession(backgroundedCtx, isBotSessionActive = true))
    }

    @Test
    fun `explicit opt-out restricts bot mic strictly to foreground Bot tab without touching recorder`() {
        val tabSwitchedOptOut = BotListeningContext(
            isBotTabActive = false,
            isAppForegroundResumed = true,
            allowBackgroundBotListening = false
        )
        val backgroundedOptOut = BotListeningContext(
            isBotTabActive = true,
            isAppForegroundResumed = false,
            allowBackgroundBotListening = false
        )
        val foregroundBotOptOut = BotListeningContext(
            isBotTabActive = true,
            isAppForegroundResumed = true,
            allowBackgroundBotListening = false
        )

        assertTrue(BotListeningGate.shouldAllowBotMic(foregroundBotOptOut))
        assertFalse(BotListeningGate.shouldAllowBotMic(tabSwitchedOptOut))
        assertFalse(BotListeningGate.shouldAllowBotMic(backgroundedOptOut))
        assertTrue(BotListeningGate.shouldStopBotSession(tabSwitchedOptOut, isBotSessionActive = true))
        assertTrue(BotListeningGate.shouldStopBotSession(backgroundedOptOut, isBotSessionActive = true))
        assertFalse(BotListeningGate.shouldStopBotSession(tabSwitchedOptOut, isBotSessionActive = false))
    }
}
