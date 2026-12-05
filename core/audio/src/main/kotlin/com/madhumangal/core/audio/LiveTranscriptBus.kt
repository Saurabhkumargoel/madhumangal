package com.madhumangal.core.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Immutable UI & session snapshot of streaming speech recognition on Home.
 */
data class LiveTranscriptState(
    val isListening: Boolean = false,
    val committedText: String = "",
    val partialText: String = "",
    val engineBadge: String = "",
    val errorText: String? = null,
    val sessionId: String = ""
) {
    val combinedText: String
        get() = listOf(committedText.trim(), partialText.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")

    val hasContent: Boolean
        get() = combinedText.isNotBlank() || !errorText.isNullOrBlank()
}

/**
 * Shared reactive transcript bus collecting streaming partials and committed finals
 * from live STT engines (`AndroidSpeechSttPlugin`, `VoskLiveTranscriber`, `LiveSpeechRecognizer`).
 */
object LiveTranscriptBus {

    private val _state = MutableStateFlow(LiveTranscriptState())
    val state: StateFlow<LiveTranscriptState> = _state.asStateFlow()

    fun startSession(sessionId: String, engineBadge: String) {
        _state.value = LiveTranscriptState(
            isListening = true,
            committedText = "",
            partialText = "",
            engineBadge = engineBadge,
            errorText = null,
            sessionId = sessionId
        )
        AudioRecordingState.liveTranscript.value = ""
        AudioRecordingState.liveSttError.value = null
    }

    fun onPartial(partial: String) {
        val clean = partial.trim()
        if (clean.isEmpty()) return
        _state.update { current ->
            current.copy(
                partialText = clean,
                errorText = null
            )
        }
        AudioRecordingState.liveSttError.value = null
        AudioRecordingState.liveTranscript.value = clean
    }

    fun onFinal(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _state.update { current ->
            val nextCommitted = if (current.committedText.isBlank()) {
                clean
            } else {
                "${current.committedText} $clean"
            }
            current.copy(
                committedText = nextCommitted,
                partialText = "",
                errorText = null
            )
        }
        AudioRecordingState.liveSttError.value = null
        AudioRecordingState.liveTranscript.value = clean
    }

    fun onError(message: String?) {
        val clean = message?.trim()?.takeIf { it.isNotEmpty() }
        _state.update { it.copy(errorText = clean) }
        AudioRecordingState.liveSttError.value = clean
    }

    fun finishSession(clearTranscript: Boolean = false): String {
        val accumulated = _state.value.combinedText
        _state.update { current ->
            if (clearTranscript) {
                LiveTranscriptState()
            } else {
                current.copy(
                    isListening = false,
                    committedText = accumulated,
                    partialText = ""
                )
            }
        }
        return accumulated
    }

    fun reset() {
        _state.value = LiveTranscriptState()
    }
}
