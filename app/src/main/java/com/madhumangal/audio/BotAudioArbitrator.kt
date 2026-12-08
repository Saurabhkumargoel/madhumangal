package com.madhumangal.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Centralized state machine preventing TTS-to-STT self-echo loops.
 *
 * Lifecycle:
 * - [BotAudioState.IDLE] -> [BotAudioState.LISTENING] when mic/STT arms.
 * - [beginTtsUtterance] pauses mic/STT BEFORE `TextToSpeech.speak` starts and
 *   transitions to [BotAudioState.TTS_SPEAKING].
 * - [endTtsUtterance] transitions to [BotAudioState.POST_TTS_COOLDOWN] for
 *   [POST_TTS_COOLDOWN_MS] (750 ms) after `onDone` / `onError`.
 * - [completeCooldownIfElapsed] returns to [BotAudioState.LISTENING] (if
 *   listening was active) or [BotAudioState.IDLE].
 */
enum class BotAudioState {
    IDLE,
    LISTENING,
    TTS_SPEAKING,
    POST_TTS_COOLDOWN
}

class BotAudioArbitrator(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()

    private val _state = MutableStateFlow(BotAudioState.IDLE)
    val state: StateFlow<BotAudioState> = _state.asStateFlow()

    @Volatile private var wasListeningBeforeTts: Boolean = false
    @Volatile private var cooldownUntilMs: Long = 0L
    @Volatile private var lastSpokenNormalized: String = ""
    @Volatile private var lastSpokenTokens: Set<String> = emptySet()
    @Volatile private var lastSpokenTimestampMs: Long = 0L

    val isSttLockedOut: Boolean
        get() = synchronized(lock) {
            when (_state.value) {
                BotAudioState.TTS_SPEAKING -> true
                BotAudioState.POST_TTS_COOLDOWN -> clockMs() < cooldownUntilMs
                BotAudioState.IDLE, BotAudioState.LISTENING -> false
            }
        }

    fun onStartListening(): Boolean = synchronized(lock) {
        if (_state.value == BotAudioState.TTS_SPEAKING) return false
        if (_state.value == BotAudioState.POST_TTS_COOLDOWN && clockMs() < cooldownUntilMs) {
            wasListeningBeforeTts = true
            return false
        }
        wasListeningBeforeTts = true
        _state.value = BotAudioState.LISTENING
        true
    }

    fun onStopListening() = synchronized(lock) {
        wasListeningBeforeTts = false
        if (_state.value != BotAudioState.TTS_SPEAKING) {
            cooldownUntilMs = 0L
            _state.value = BotAudioState.IDLE
        }
    }

    /**
     * Transitions to [BotAudioState.TTS_SPEAKING] and invokes [onBeforeSpeakPauseStt]
     * synchronously BEFORE `TextToSpeech.speak` is called.
     */
    fun beginTtsUtterance(spokenText: String, onBeforeSpeakPauseStt: () -> Unit) {
        val norm = normalizeForEcho(spokenText)
        synchronized(lock) {
            if (_state.value == BotAudioState.LISTENING) {
                wasListeningBeforeTts = true
            }
            if (norm.isNotEmpty()) {
                lastSpokenNormalized = norm
                lastSpokenTokens = tokenize(norm)
                lastSpokenTimestampMs = clockMs()
            }
            cooldownUntilMs = 0L
            _state.value = BotAudioState.TTS_SPEAKING
        }
        onBeforeSpeakPauseStt()
    }

    /**
     * Marks TTS utterance completion (`onDone` or `onError`) and enters
     * [BotAudioState.POST_TTS_COOLDOWN] for [POST_TTS_COOLDOWN_MS].
     */
    fun endTtsUtterance(): Long = synchronized(lock) {
        val now = clockMs()
        cooldownUntilMs = now + POST_TTS_COOLDOWN_MS
        lastSpokenTimestampMs = now
        _state.value = BotAudioState.POST_TTS_COOLDOWN
        cooldownUntilMs
    }

    /**
     * Completes cooldown if [POST_TTS_COOLDOWN_MS] has elapsed.
     * @return true if STT should re-arm into [BotAudioState.LISTENING].
     */
    fun completeCooldownIfElapsed(): Boolean = synchronized(lock) {
        if (_state.value != BotAudioState.POST_TTS_COOLDOWN) {
            return _state.value == BotAudioState.LISTENING
        }
        if (clockMs() < cooldownUntilMs) return false
        val shouldResume = wasListeningBeforeTts
        _state.value = if (shouldResume) BotAudioState.LISTENING else BotAudioState.IDLE
        shouldResume
    }

    /**
     * Defense-in-depth rejection filter for STT transcripts:
     * 1. Rejects any transcript while [isSttLockedOut] is true.
     * 2. Rejects normalized text matching the recently spoken TTS utterance
     *    within [ECHO_TEXT_MEMORY_WINDOW_MS].
     */
    fun shouldRejectTranscript(candidateText: String): Boolean = synchronized(lock) {
        if (isSttLockedOut) return true
        val normCandidate = normalizeForEcho(candidateText)
        if (normCandidate.isEmpty() || lastSpokenNormalized.isEmpty()) return false

        val elapsed = clockMs() - lastSpokenTimestampMs
        if (elapsed > ECHO_TEXT_MEMORY_WINDOW_MS) return false

        if (normCandidate == lastSpokenNormalized) return true
        if (normCandidate.length >= 4 && lastSpokenNormalized.contains(normCandidate)) return true
        if (lastSpokenNormalized.length >= 4 && normCandidate.contains(lastSpokenNormalized)) return true

        val candidateTokens = tokenize(normCandidate)
        if (candidateTokens.size >= 2 && lastSpokenTokens.isNotEmpty()) {
            val overlapCount = candidateTokens.count { it in lastSpokenTokens }
            if (overlapCount * 10 >= candidateTokens.size * 7) return true
        }
        false
    }

    fun clearEchoMemory() = synchronized(lock) {
        lastSpokenNormalized = ""
        lastSpokenTokens = emptySet()
        lastSpokenTimestampMs = 0L
    }

    companion object {
        const val POST_TTS_COOLDOWN_MS = 750L
        const val ECHO_TEXT_MEMORY_WINDOW_MS = 4000L

        internal fun normalizeForEcho(text: String): String =
            text.lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun tokenize(normalized: String): Set<String> =
            normalized.split(' ').filter { it.length >= 2 }.toSet()
    }
}
