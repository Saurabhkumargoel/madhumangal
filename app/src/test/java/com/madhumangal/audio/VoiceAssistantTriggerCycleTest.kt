package com.madhumangal.audio

import android.content.Context
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceAssistantTriggerCycleTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        AudioRecordingState.reset()
        LiveTranscriptBus.reset()
    }

    @After
    fun tearDown() {
        LiveTranscriptBus.reset()
        AudioRecordingState.reset()
    }

    @Test(timeout = 15_000)
    fun `full cycle - speech triggers Madhu, TTS echo rejected, cooldown ends, next speech triggers cleanly`() {
        var nowMs = 10_000L
        val manager = VoiceAssistantManager(context, PreferencesRepository(context), clockMs = { nowMs })
        manager.setPreferencesForTest(UserPreferences(customBotName = "Madhu", appLanguage = "en"))

        // Pending Bot session starts BEFORE AudioRecordingState.isRunning flips true
        manager.setBotListeningSessionActive(true)
        manager.updateListeningGate(
            ctx = BotListeningContext(isBotTabActive = true, isAppForegroundResumed = true, allowBackgroundBotListening = false),
            isServiceRunning = false,
            onStopBotSession = {}
        )
        assertTrue(manager.isBotListeningAllowed)
        assertTrue(manager.isBotListeningSessionActive.value)
        assertEquals(BotAudioState.LISTENING, manager.audioArbitrator.state.value)

        // Service flips active
        AudioRecordingState.isRunning.value = true
        manager.onRecordingSessionStarted()
        assertEquals(BotAudioState.LISTENING, manager.audioArbitrator.state.value)
        assertFalse(manager.audioArbitrator.isSttLockedOut)

        // 1. User speech triggers Madhu
        assertTrue(manager.processTranscriptIfAllowed("Madhu, what is the time?", isRecording = true))
        val firstReply = manager.lastAiResponse.value
        assertNotNull(firstReply)
        assertTrue(firstReply!!.contains("The current time is"))

        // 2. Simulate active TTS playback -> echo rejected
        var sttPausedBeforeSpeak = false
        manager.audioArbitrator.beginTtsUtterance(firstReply) {
            sttPausedBeforeSpeak = manager.audioArbitrator.state.value == BotAudioState.TTS_SPEAKING
        }
        assertTrue(sttPausedBeforeSpeak)
        assertFalse(manager.processTranscriptIfAllowed(firstReply, isRecording = true))

        // 3. TTS ends -> post-TTS cooldown rejects echo
        nowMs += 1_500L
        manager.audioArbitrator.endTtsUtterance()
        assertFalse(manager.processTranscriptIfAllowed(firstReply, isRecording = true))

        // 4. Cooldown finishes -> next user speech triggers Madhu cleanly
        nowMs += BotAudioArbitrator.POST_TTS_COOLDOWN_MS
        assertTrue(manager.audioArbitrator.completeCooldownIfElapsed())
        assertEquals(BotAudioState.LISTENING, manager.audioArbitrator.state.value)

        nowMs += 3_000L
        assertTrue(manager.processTranscriptIfAllowed("Madhu, what is the date?", isRecording = true))
        val secondReply = manager.lastAiResponse.value
        assertNotNull(secondReply)
        assertTrue(secondReply!!.contains("Today is"))
    }

    @Test(timeout = 15_000)
    fun `tab switch and background stop active bot session while leaving recorder-only session active`() {
        val manager = VoiceAssistantManager(context, PreferencesRepository(context))
        manager.setPreferencesForTest(UserPreferences(customBotName = "Madhu"))
        AudioRecordingState.isRunning.value = true

        // Active Bot session stops on tab switch
        manager.setBotListeningSessionActive(true)
        var stopCount = 0
        manager.updateListeningGate(
            ctx = BotListeningContext(isBotTabActive = false, isAppForegroundResumed = true, allowBackgroundBotListening = false),
            isServiceRunning = true,
            onStopBotSession = { stopCount++ }
        )
        assertEquals(1, stopCount)
        assertFalse(manager.isBotListeningSessionActive.value)
        assertFalse(manager.isBotListeningAllowed)

        // Active Bot session stops on backgrounding
        manager.setBotListeningSessionActive(true)
        manager.updateListeningGate(
            ctx = BotListeningContext(isBotTabActive = true, isAppForegroundResumed = false, allowBackgroundBotListening = false),
            isServiceRunning = true,
            onStopBotSession = { stopCount++ }
        )
        assertEquals(2, stopCount)
        assertFalse(manager.isBotListeningSessionActive.value)

        // Explicit Recorder-only session (isBotListeningSessionActive == false) is NOT stopped
        manager.updateListeningGate(
            ctx = BotListeningContext(isBotTabActive = false, isAppForegroundResumed = false, allowBackgroundBotListening = false),
            isServiceRunning = true,
            onStopBotSession = { stopCount++ }
        )
        assertEquals(2, stopCount)
    }
}
