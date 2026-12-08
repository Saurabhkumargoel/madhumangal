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
    fun `full cycle - speech triggers Madhu without floating button, TTS echo rejected, cooldown ends, next speech triggers`() {
        var nowMs = 10_000L
        val manager = VoiceAssistantManager(context, PreferencesRepository(context), clockMs = { nowMs })
        manager.setPreferencesForTest(UserPreferences(customBotName = "Madhu", appLanguage = "en", aiLanguage = "en"))

        // Always-active listening allows triggering even when service starts without floating button
        AudioRecordingState.isRunning.value = true
        manager.onRecordingSessionStarted()
        assertTrue(manager.isBotListeningAllowed)
        assertEquals(BotAudioState.LISTENING, manager.audioArbitrator.state.value)
        assertFalse(manager.audioArbitrator.isSttLockedOut)

        // Normal non-wake speech continues transcribing cleanly without triggering Assistant Mode
        assertFalse(manager.processTranscriptIfAllowed("Today was a good day at work", isRecording = true))
        assertFalse(manager.isWaitingForFollowUpQuery.value)

        // 1. User speech triggers Madhu directly
        assertTrue(manager.processTranscriptIfAllowed("Madhu, what is the time?", isRecording = true))
        assertTrue(manager.isWaitingForFollowUpQuery.value)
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
    fun `Hindi Devanagari wake word मधु triggers directly in default Hindi bot language across tabs and background`() {
        var nowMs = 20_000L
        val manager = VoiceAssistantManager(context, PreferencesRepository(context), clockMs = { nowMs })
        val defaultPrefs = UserPreferences()
        assertEquals("en", defaultPrefs.appLanguage)
        assertEquals("hi", defaultPrefs.aiLanguage)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, defaultPrefs.selectedSttModel)
        assertTrue(defaultPrefs.allowBackgroundBotListening)
        manager.setPreferencesForTest(defaultPrefs)

        AudioRecordingState.isRunning.value = true
        manager.onRecordingSessionStarted()

        var stopCount = 0
        manager.updateListeningGate(
            ctx = BotListeningContext(isBotTabActive = false, isAppForegroundResumed = false, allowBackgroundBotListening = true),
            isServiceRunning = true,
            onStopBotSession = { stopCount++ }
        )
        assertEquals(0, stopCount)
        assertTrue(manager.isBotListeningAllowed)

        assertTrue(manager.processTranscriptIfAllowed("मधु समय बताओ", isRecording = true))
        assertTrue(manager.isWaitingForFollowUpQuery.value)
        val reply = manager.lastAiResponse.value
        assertNotNull(reply)
        assertTrue("Expected Hindi bot reply for default Bot Language = hi", reply!!.contains("अभी"))
    }

    @Test(timeout = 15_000)
    fun `tab switch and background stop active bot session ONLY when background listening is explicitly disabled`() {
        val manager = VoiceAssistantManager(context, PreferencesRepository(context))
        manager.setPreferencesForTest(UserPreferences(customBotName = "Madhu", allowBackgroundBotListening = false))
        AudioRecordingState.isRunning.value = true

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
