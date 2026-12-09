package com.madhumangal.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AssistantSpeaker {
    USER,
    ASSISTANT
}

data class AssistantTranscriptEntry(
    val id: Long,
    val sessionId: String,
    val speaker: AssistantSpeaker,
    val text: String,
    val timestampMs: Long,
    val isPartial: Boolean = false
)

/**
 * Thread-safe per-session chronological conversation history for Assistant Mode.
 * Scopes user speech (live partial + final) and assistant replies strictly to the active session.
 */
class AssistantConversationHistory {
    private val lock = Any()
    private val sessionMap = LinkedHashMap<String, MutableList<AssistantTranscriptEntry>>()
    private var nextId = 1L

    private val _activeSessionId = MutableStateFlow("")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _entries = MutableStateFlow<List<AssistantTranscriptEntry>>(emptyList())
    val entries: StateFlow<List<AssistantTranscriptEntry>> = _entries.asStateFlow()

    fun startSession(sessionId: String) {
        val normalized = sessionId.trim().ifBlank { "default_session" }
        synchronized(lock) {
            _activeSessionId.value = normalized
            val list = sessionMap.getOrPut(normalized) { mutableListOf() }
            _entries.value = list.toList()
        }
    }

    fun ensureActiveSession(fallbackSessionId: String): String {
        synchronized(lock) {
            val current = _activeSessionId.value
            if (current.isNotBlank()) return current
            val normalized = fallbackSessionId.trim().ifBlank { "default_session" }
            _activeSessionId.value = normalized
            val list = sessionMap.getOrPut(normalized) { mutableListOf() }
            _entries.value = list.toList()
            return normalized
        }
    }

    fun updateLiveUserPartial(text: String, timestampMs: Long) {
        val trimmed = text.trim()
        synchronized(lock) {
            val sid = _activeSessionId.value
            if (sid.isBlank()) return
            val list = sessionMap.getOrPut(sid) { mutableListOf() }
            val last = list.lastOrNull()
            if (trimmed.isEmpty()) {
                if (last != null && last.speaker == AssistantSpeaker.USER && last.isPartial) {
                    list.removeAt(list.lastIndex)
                    _entries.value = list.toList()
                }
                return
            }
            if (last != null && last.speaker == AssistantSpeaker.USER && last.isPartial) {
                list[list.lastIndex] = last.copy(text = trimmed, timestampMs = timestampMs)
                _entries.value = list.toList()
                return
            }
            if (last != null && last.speaker == AssistantSpeaker.USER && !last.isPartial && last.text == trimmed) {
                return
            }
            list.add(
                AssistantTranscriptEntry(
                    id = nextId++,
                    sessionId = sid,
                    speaker = AssistantSpeaker.USER,
                    text = trimmed,
                    timestampMs = timestampMs,
                    isPartial = true
                )
            )
            _entries.value = list.toList()
        }
    }

    fun appendUserFinal(text: String, timestampMs: Long) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        synchronized(lock) {
            val sid = ensureActiveSession("assist_$timestampMs")
            val list = sessionMap.getOrPut(sid) { mutableListOf() }
            val last = list.lastOrNull()
            if (last != null && last.speaker == AssistantSpeaker.USER && last.isPartial) {
                list[list.lastIndex] = last.copy(text = trimmed, timestampMs = timestampMs, isPartial = false)
                _entries.value = list.toList()
                return
            }
            if (last != null && last.speaker == AssistantSpeaker.USER && !last.isPartial &&
                last.text == trimmed && (timestampMs - last.timestampMs) <= FINAL_DEDUPE_MS
            ) {
                return
            }
            list.add(
                AssistantTranscriptEntry(
                    id = nextId++,
                    sessionId = sid,
                    speaker = AssistantSpeaker.USER,
                    text = trimmed,
                    timestampMs = timestampMs,
                    isPartial = false
                )
            )
            _entries.value = list.toList()
        }
    }

    fun appendAssistantReply(text: String, timestampMs: Long) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        synchronized(lock) {
            val sid = ensureActiveSession("assist_$timestampMs")
            val list = sessionMap.getOrPut(sid) { mutableListOf() }
            val last = list.lastOrNull()
            if (last != null && last.speaker == AssistantSpeaker.ASSISTANT &&
                last.text == trimmed && (timestampMs - last.timestampMs) <= FINAL_DEDUPE_MS
            ) {
                return
            }
            list.add(
                AssistantTranscriptEntry(
                    id = nextId++,
                    sessionId = sid,
                    speaker = AssistantSpeaker.ASSISTANT,
                    text = trimmed,
                    timestampMs = timestampMs,
                    isPartial = false
                )
            )
            _entries.value = list.toList()
        }
    }

    fun clearSession(sessionId: String = _activeSessionId.value) {
        synchronized(lock) {
            sessionMap.remove(sessionId)
            if (_activeSessionId.value == sessionId) {
                _entries.value = emptyList()
            }
        }
    }

    private companion object {
        const val FINAL_DEDUPE_MS = 3000L
    }
}
