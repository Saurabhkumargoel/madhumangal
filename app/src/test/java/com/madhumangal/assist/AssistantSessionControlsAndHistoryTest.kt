package com.madhumangal.assist

import android.content.Context
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.view.View
import com.madhumangal.audio.AssistantConversationHistory
import com.madhumangal.audio.AssistantSpeaker
import com.madhumangal.audio.AudioRecordingService
import com.madhumangal.audio.BotAudioState
import com.madhumangal.audio.VoiceAssistantManager
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AssistantSessionControlsAndHistoryTest {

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
    fun `real mic state never reports Listening without active unmuted capture`() {
        assertEquals(
            "Mic permission required",
            VoiceInteractionSessionOverlay.resolveAssistantStatusText(
                hasMicPermission = false,
                isRunning = true,
                isMicMuted = false,
                isBotSpeaking = false,
                isAiThinking = false,
                isSpeechDetected = true
            )
        )
        assertEquals(
            "Stopped — mic released",
            VoiceInteractionSessionOverlay.resolveAssistantStatusText(
                hasMicPermission = true,
                isRunning = false,
                isMicMuted = false,
                isBotSpeaking = false,
                isAiThinking = false,
                isSpeechDetected = false
            )
        )
        assertEquals(
            "Mic muted",
            VoiceInteractionSessionOverlay.resolveAssistantStatusText(
                hasMicPermission = true,
                isRunning = true,
                isMicMuted = true,
                isBotSpeaking = false,
                isAiThinking = false,
                isSpeechDetected = false
            )
        )
        assertEquals(
            "Listening…",
            VoiceInteractionSessionOverlay.resolveAssistantStatusText(
                hasMicPermission = true,
                isRunning = true,
                isMicMuted = false,
                isBotSpeaking = false,
                isAiThinking = false,
                isSpeechDetected = false
            )
        )
    }

    @Test(timeout = 15_000)
    fun `waveform view tracks real amplitude when active and drops cleanly when muted or stopped`() {
        val waveform = AssistantWaveformView(context)
        waveform.updateAudioState(amplitude = 0.72f, isActive = true, isMuted = false)
        assertEquals(0.72f, waveform.currentPeakAmplitude(), 0.001f)

        waveform.updateAudioState(amplitude = 0.85f, isActive = true, isMuted = true)
        assertEquals(AssistantWaveformView.IDLE_LEVEL, waveform.currentPeakAmplitude(), 0.001f)

        waveform.updateAudioState(amplitude = 0.90f, isActive = false, isMuted = false)
        assertEquals(AssistantWaveformView.IDLE_LEVEL, waveform.currentPeakAmplitude(), 0.001f)
    }

    @Test(timeout = 15_000)
    fun `mute mic toggle keeps session active while clearing audio levels and updating overlay`() {
        val overlay = VoiceInteractionSessionOverlay.build(
            context = context,
            initialTitle = "Madhu Assistant",
            onClose = {},
            onScreenCapture = {},
            onScreenRecord = {},
            onOpenApp = {}
        )

        AudioRecordingState.isRunning.value = true
        AudioRecordingState.currentAmplitude.value = 0.6f
        AudioRecordingState.currentDb.value = -12
        AudioRecordingState.isSpeechDetected.value = true

        AudioRecordingService.setMicMuted(true)
        assertTrue(AudioRecordingState.isMicMuted.value)
        assertTrue(AudioRecordingState.isRunning.value)
        assertFalse(AudioRecordingState.isRealMicCaptureActive())
        assertEquals(0f, AudioRecordingState.currentAmplitude.value, 0.001f)
        assertEquals(-60, AudioRecordingState.currentDb.value)
        assertFalse(AudioRecordingState.isSpeechDetected.value)

        overlay.updateMicControls(isCapturing = true, isMuted = true)
        assertEquals("Unmute Mic", overlay.muteMicButton.text.toString())
        assertTrue(overlay.muteMicButton.isEnabled)

        AudioRecordingService.setMicMuted(false)
        assertFalse(AudioRecordingState.isMicMuted.value)
        assertTrue(AudioRecordingState.isRealMicCaptureActive())
        overlay.updateMicControls(isCapturing = true, isMuted = false)
        assertEquals("Mute Mic", overlay.muteMicButton.text.toString())
    }

    @Test(timeout = 15_000)
    fun `stop bot listening tears down active listening state and updates overlay controls`() {
        var nowMs = 5_000L
        val manager = VoiceAssistantManager(context, PreferencesRepository(context), clockMs = { nowMs })
        manager.setPreferencesForTest(UserPreferences(customBotName = "Madhu", appLanguage = "en", aiLanguage = "en"))

        AudioRecordingState.isRunning.value = true
        AudioRecordingState.currentAmplitude.value = 0.55f
        manager.activateAssistantMode(speakPrompt = false)
        assertTrue(manager.isBotListeningSessionActive.value)
        assertEquals(BotAudioState.LISTENING, manager.audioArbitrator.state.value)

        manager.stopBotListening(stopService = false)
        assertFalse(manager.isBotListeningSessionActive.value)
        assertFalse(manager.isWaitingForFollowUpQuery.value)
        assertEquals(BotAudioState.IDLE, manager.audioArbitrator.state.value)
        assertEquals(0f, AudioRecordingState.currentAmplitude.value, 0.001f)

        val overlay = VoiceInteractionSessionOverlay.build(
            context = context,
            initialTitle = "Madhu Assistant",
            onClose = {},
            onScreenCapture = {},
            onScreenRecord = {},
            onOpenApp = {}
        )
        overlay.updateMicControls(isCapturing = false, isMuted = false)
        assertFalse(overlay.muteMicButton.isEnabled)
        assertTrue(overlay.stopListeningButton.isEnabled)
        assertEquals("Start Listening", overlay.stopListeningButton.text.toString())

        overlay.updateMicControls(isCapturing = true, isMuted = false)
        assertTrue(overlay.stopListeningButton.isEnabled)
        assertEquals("Stop Listening", overlay.stopListeningButton.text.toString())
    }

    @Test(timeout = 15_000)
    fun `per-session conversation history records user speech and assistant replies and isolates sessions`() {
        val history = AssistantConversationHistory()
        history.startSession("session_1")

        history.updateLiveUserPartial("what is the", 100L)
        assertEquals(1, history.entries.value.size)
        assertTrue(history.entries.value[0].isPartial)

        history.appendUserFinal("what is the time", 200L)
        assertEquals(1, history.entries.value.size)
        assertFalse(history.entries.value[0].isPartial)
        assertEquals(AssistantSpeaker.USER, history.entries.value[0].speaker)

        history.appendAssistantReply("The current time is 11:45 AM.", 300L)
        assertEquals(2, history.entries.value.size)
        assertEquals(AssistantSpeaker.ASSISTANT, history.entries.value[1].speaker)

        val formatted = VoiceInteractionSessionOverlay.formatConversationTranscript(history.entries.value, "Madhu")
        assertTrue(formatted.contains("You: what is the time"))
        assertTrue(formatted.contains("Madhu: The current time is 11:45 AM."))

        history.startSession("session_2")
        assertTrue(history.entries.value.isEmpty())

        history.startSession("session_1")
        assertEquals(2, history.entries.value.size)
    }

    @Test(timeout = 15_000)
    fun `voice-launched session shows overlay unless explicit silent mode flag is set`() {
        assertTrue(MadhumangalVoiceInteractionSession.shouldShowOverlay(args = null, showFlags = 0))
        assertTrue(
            MadhumangalVoiceInteractionSession.shouldShowOverlay(
                args = Bundle(),
                showFlags = VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK
            )
        )
        assertFalse(
            MadhumangalVoiceInteractionSession.shouldShowOverlay(
                args = Bundle().apply { putBoolean(MadhumangalVoiceInteractionSession.EXTRA_SILENT_MODE, true) },
                showFlags = VoiceInteractionSession.SHOW_WITH_ASSIST
            )
        )
        assertFalse(
            MadhumangalVoiceInteractionSession.shouldShowOverlay(
                args = Bundle().apply { putBoolean("silent_mode", true) }
            )
        )
        assertFalse(
            MadhumangalVoiceInteractionSession.shouldShowOverlay(
                args = Bundle().apply { putBoolean("suppress_ui", true) }
            )
        )
    }

    @Test(timeout = 15_000)
    fun `voice-launched assistant session attaches and displays overlay controls when shown`() {
        val session = MadhumangalVoiceInteractionSession(context)
        session.onPrepareShow(args = null, showFlags = 0)
        session.onShow(args = null, showFlags = 0)

        val overlay = session.currentOverlayForTest()
        assertTrue(overlay != null)
        assertEquals(View.VISIBLE, overlay!!.root.visibility)
        assertEquals(View.VISIBLE, overlay.waveformView.visibility)
        assertEquals(View.VISIBLE, overlay.muteMicButton.visibility)
        assertEquals(View.VISIBLE, overlay.stopListeningButton.visibility)
        assertEquals(View.VISIBLE, overlay.historyTextView.visibility)

        session.onShow(
            args = Bundle().apply { putBoolean(MadhumangalVoiceInteractionSession.EXTRA_SILENT_MODE, true) },
            showFlags = 0
        )
        assertEquals(View.GONE, overlay.root.visibility)

        session.onShow(args = null, showFlags = VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK)
        assertEquals(View.VISIBLE, overlay.root.visibility)
        session.onDestroy()
    }
}
