package com.madhumangal.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Centralized state machine preventing TTS-to-STT self-echo loops.
 *
 * Lifecycle:
 * - [BotAudioState.IDLE] -> [BotAudioState.LISTENING] when mic/STT arms.
 * - [beginTtsUtterance] pauses mic/STT BEFORE `TextToSpeech.speak` starts and
 *   transitions to [BotAudioState.TTS_SPEAKING].
 * - [endTtsUtterance] transitions to [BotAudioState.POST_TTS_COOLDOWN] for
 *   [POST_TTS_COOLDOWN_MS] (1200 ms) after `onDone` / `onError`.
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
        cooldownUntilMs = 0L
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

    fun resetSession(listeningActive: Boolean = false) = synchronized(lock) {
        cooldownUntilMs = 0L
        wasListeningBeforeTts = listeningActive
        _state.value = if (listeningActive) BotAudioState.LISTENING else BotAudioState.IDLE
    }

    /**
     * Transitions to [BotAudioState.TTS_SPEAKING] and invokes [onBeforeSpeakPauseStt]
     * synchronously BEFORE `TextToSpeech.speak` is called.
     */
    fun beginTtsUtterance(@Suppress("UNUSED_PARAMETER") spokenText: String, onBeforeSpeakPauseStt: () -> Unit) {
        synchronized(lock) {
            if (_state.value == BotAudioState.LISTENING) {
                wasListeningBeforeTts = true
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
        _state.value = BotAudioState.POST_TTS_COOLDOWN
        cooldownUntilMs
    }

    /**
     * Immediately recovers from [BotAudioState.TTS_SPEAKING] when playback did not
     * start (e.g., TTS engine not initialized or returned an immediate error).
     */
    fun completeTtsWithoutPlayback(): Boolean = synchronized(lock) {
        cooldownUntilMs = 0L
        val shouldResume = wasListeningBeforeTts
        _state.value = if (shouldResume) BotAudioState.LISTENING else BotAudioState.IDLE
        shouldResume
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
     * Rejects transcripts ONLY while TTS is actively speaking or inside the
     * post-TTS acoustic cooldown window; never rejects normal user speech in
     * [BotAudioState.IDLE] or [BotAudioState.LISTENING].
     */
    fun shouldRejectTranscript(candidateText: String): Boolean = synchronized(lock) {
        if (candidateText.isBlank()) return false
        when (_state.value) {
            BotAudioState.IDLE, BotAudioState.LISTENING -> false
            BotAudioState.TTS_SPEAKING -> true
            BotAudioState.POST_TTS_COOLDOWN -> clockMs() < cooldownUntilMs
        }
    }

    fun clearEchoMemory() = Unit

    companion object {
        const val POST_TTS_COOLDOWN_MS = 1200L
    }
}
