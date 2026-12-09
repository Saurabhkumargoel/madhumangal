package com.madhumangal.core.audio

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Global single source of truth for recording service state.
 * Guarantees 100% synchronous reactivity in Compose UI without service binding race conditions.
 */
object AudioRecordingState {
    val isRunning = MutableStateFlow(false)
    val isAudioRecordCapturing = MutableStateFlow(false)
    val isMicMuted = MutableStateFlow(false)
    val currentAmplitude = MutableStateFlow(0f)
    val currentDb = MutableStateFlow(-60)
    val elapsedSeconds = MutableStateFlow(0L)
    val liveTranscript = MutableStateFlow("")
    val createdSegmentsCount = MutableStateFlow(0)
    val isSpeechDetected = MutableStateFlow(false)
    val statusMessage = MutableStateFlow("STANDBY")
    val liveSttError = MutableStateFlow<String?>(null)
    val actualSampleRate = MutableStateFlow(8000)
    val currentSessionId = MutableStateFlow("")
    val muteRecognizerBeepsAfterFirstStart = MutableStateFlow(false)

    fun isRealMicCaptureActive(): Boolean = isRunning.value && !isMicMuted.value

    fun clearLiveAudioLevels() {
        currentAmplitude.value = 0f
        currentDb.value = -60
        isSpeechDetected.value = false
    }

    fun reset() {
        isRunning.value = false
        isAudioRecordCapturing.value = false
        isMicMuted.value = false
        clearLiveAudioLevels()
        elapsedSeconds.value = 0L
        statusMessage.value = "STANDBY"
        liveSttError.value = null
        currentSessionId.value = ""
    }
}
