package com.madhumangal.assist

import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.audio.AudioRecordingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal object VoiceInteractionSessionObserverHelper {

    private data class AssistantStatusTuple(
        val isRunning: Boolean,
        val isMuted: Boolean,
        val isSpeech: Boolean,
        val isSpeaking: Boolean,
        val isThinking: Boolean
    )

    fun start(
        scope: CoroutineScope,
        app: MadhumangalApplication?,
        hasMicPermission: () -> Boolean,
        resolveFallbackName: () -> String,
        getBotName: () -> String,
        setBotName: (String) -> Unit,
        getOverlay: () -> VoiceInteractionSessionOverlay?
    ): Job? {
        if (app == null) return null
        return scope.launch {
            launch {
                app.preferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                    val name = prefs.customBotName.trim().ifBlank { resolveFallbackName() }
                    setBotName(name)
                    val overlay = getOverlay()
                    overlay?.titleView?.text = "$name Assistant"
                    overlay?.renderConversationHistory(app.voiceAssistantManager.conversationEntries.value, name)
                }
            }
            launch {
                combine(
                    AudioRecordingState.isRunning,
                    AudioRecordingState.isMicMuted,
                    AudioRecordingState.isSpeechDetected,
                    app.voiceAssistantManager.isBotSpeaking,
                    app.voiceAssistantManager.isAiThinking
                ) { isRunning, isMuted, isSpeech, isSpeaking, isThinking ->
                    AssistantStatusTuple(isRunning, isMuted, isSpeech, isSpeaking, isThinking)
                }.collectLatest { snap ->
                    val micGranted = hasMicPermission()
                    val activeRunning = micGranted && snap.isRunning
                    val overlay = getOverlay()
                    overlay?.updateStatus(
                        hasMicPermission = micGranted,
                        isRunning = activeRunning,
                        isMicMuted = snap.isMuted,
                        isBotSpeaking = snap.isSpeaking,
                        isAiThinking = snap.isThinking,
                        isSpeechDetected = snap.isSpeech
                    )
                    if (!activeRunning || snap.isMuted) {
                        overlay?.waveformView?.updateAudioState(0f, isActive = activeRunning, isMuted = snap.isMuted)
                    }
                }
            }
            launch {
                AudioRecordingState.currentAmplitude.collectLatest { amp ->
                    val activeRunning = hasMicPermission() && AudioRecordingState.isRunning.value
                    getOverlay()?.waveformView?.updateAudioState(
                        amp,
                        isActive = activeRunning,
                        isMuted = AudioRecordingState.isMicMuted.value
                    )
                }
            }
            launch {
                app.voiceAssistantManager.conversationEntries.collectLatest { entries ->
                    getOverlay()?.renderConversationHistory(entries, getBotName())
                }
            }
        }
    }
}
