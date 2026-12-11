package com.madhumangal.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.madhumangal.assist.ExternalAssistantTriggerCoordinator
import com.madhumangal.assist.ScreenScanCoordinator
import com.madhumangal.assist.ScreenScanIntent
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher
import com.madhumangal.util.TtsVoiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

class VoiceAssistantManager(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    interface AssistantDelegate {
        fun onAskAi(query: String, onResponse: (String) -> Unit)
        fun onCreateReminder(title: String, dueText: String)
        fun onToggleRecording()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isBotSpeaking = MutableStateFlow(false)
    val isBotSpeaking: StateFlow<Boolean> = _isBotSpeaking.asStateFlow()
    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()
    private val _ttsStartTime = MutableStateFlow(0L)
    val ttsStartTime: StateFlow<Long> = _ttsStartTime.asStateFlow()
    private val _isWaitingForFollowUpQuery = MutableStateFlow(false)
    val isWaitingForFollowUpQuery: StateFlow<Boolean> = _isWaitingForFollowUpQuery.asStateFlow()
    private val _activeWindowSecondsRemaining = MutableStateFlow(0)
    val activeWindowSecondsRemaining: StateFlow<Int> = _activeWindowSecondsRemaining.asStateFlow()
    private val _isExplicitlySilenced = MutableStateFlow(false)
    val isExplicitlySilenced: StateFlow<Boolean> = _isExplicitlySilenced.asStateFlow()
    private val _lastAiResponse = MutableStateFlow<String?>(null)
    val lastAiResponse: StateFlow<String?> = _lastAiResponse.asStateFlow()
    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()
    private val _isBotListeningSessionActive = MutableStateFlow(false)
    val isBotListeningSessionActive: StateFlow<Boolean> = _isBotListeningSessionActive.asStateFlow()
    private val _lastTriggeredScreenScanIntent = MutableStateFlow<ScreenScanIntent?>(null)
    val lastTriggeredScreenScanIntent: StateFlow<ScreenScanIntent?> = _lastTriggeredScreenScanIntent.asStateFlow()
    internal var screenScanTriggerForTest: ((ScreenScanIntent) -> Unit)? = null

    val audioArbitrator = BotAudioArbitrator(clockMs)
    val conversationHistory = AssistantConversationHistory()
    val conversationEntries: StateFlow<List<AssistantTranscriptEntry>> = conversationHistory.entries
    val activeConversationSessionId: StateFlow<String> = conversationHistory.activeSessionId
    @Volatile var isBotListeningAllowed: Boolean = true
        private set

    private var ttsEngine: TextToSpeech? = null
    @Volatile private var isTtsReady = false
    @Volatile private var suppressNextFollowUpWindow = false
    private var latestPrefs: UserPreferences = UserPreferences()
    val currentPreferences: UserPreferences get() = latestPrefs
    @Volatile private var testPrefsOverride = false
    private var delegate: AssistantDelegate? = null
    private var speechSentences: List<String> = emptyList()
    private var currentSentenceIndex: Int = 0
    private var isSentenceMode: Boolean = false
    private var lastProcessedTranscript: String = ""
    private var lastProcessedTime: Long = 0L
    private var followUpCountdownJob: Job? = null
    private var cooldownJob: Job? = null
    private var ttsWatchdogJob: Job? = null
    private var pendingPartialWakeJob: Job? = null
    private var wakeObserverStarted = false
    private var activeAiGenerationId = 0L

    init { initTts(); observePreferences(); startWakeWordObservers() }

    fun setDelegate(assistantDelegate: AssistantDelegate?) { delegate = assistantDelegate }

    internal fun setPreferencesForTest(prefs: UserPreferences) { testPrefsOverride = true; latestPrefs = prefs }

    fun setBotListeningSessionActive(active: Boolean) {
        _isBotListeningSessionActive.value = active
        if (active) { _isExplicitlySilenced.value = false; audioArbitrator.onStartListening() }
        else { pendingPartialWakeJob?.cancel(); audioArbitrator.onStopListening() }
    }

    fun onRecordingSessionStarted() {
        cooldownJob?.cancel(); ttsWatchdogJob?.cancel(); pendingPartialWakeJob?.cancel()
        lastProcessedTranscript = ""; lastProcessedTime = 0L; activeAiGenerationId++
        _isExplicitlySilenced.value = false; _isBotSpeaking.value = false; _isPaused.value = false; _isAiThinking.value = false; suppressNextFollowUpWindow = false
        conversationHistory.startSession(AudioRecordingState.currentSessionId.value.ifBlank { "session_${clockMs()}" })
        if (latestPrefs.allowBackgroundBotListening) { isBotListeningAllowed = true; _isBotListeningSessionActive.value = true }
        audioArbitrator.resetSession(listeningActive = _isBotListeningSessionActive.value || isBotListeningAllowed)
    }

    private fun recordReply(reply: String) {
        _lastAiResponse.value = reply
        conversationHistory.appendAssistantReply(reply, clockMs())
    }

    fun activateAssistantMode(speakPrompt: Boolean = false) {
        ExternalAssistantTriggerCoordinator.shared.onUserReinvokedAssistant()
        _isExplicitlySilenced.value = false; _isBotListeningSessionActive.value = true; isBotListeningAllowed = true; suppressNextFollowUpWindow = false
        AudioRecordingService.setMicMuted(false)
        conversationHistory.ensureActiveSession(AudioRecordingState.currentSessionId.value.ifBlank { "assist_${clockMs()}" })
        audioArbitrator.onStartListening(); startFollowUpWindow()
        if (speakPrompt && !com.madhumangal.plugins.external.ExternalPluginBridge.shouldSuppressDuplicateVoicePrompt(context)) {
            val ack = VoiceAssistantQueryHelpers.buildListeningAck(latestPrefs)
            recordReply(ack); speak(ack)
        }
    }
    fun setMicMuted(muted: Boolean) = AudioRecordingService.setMicMuted(muted)
    fun stopBotListening(stopService: Boolean = true) {
        silenceBot(stopListening = true); _isBotListeningSessionActive.value = false; pendingPartialWakeJob?.cancel(); audioArbitrator.onStopListening()
        if (stopService) AudioRecordingService.stop(context.applicationContext) else AudioRecordingState.clearLiveAudioLevels()
    }

    fun onFinalTranscript(finalText: String) {
        if (finalText.isBlank()) return
        if (!audioArbitrator.shouldRejectTranscript(finalText)) conversationHistory.appendUserFinal(finalText, clockMs())
        scope.launch { processTranscriptIfAllowed(finalText, isRecording = AudioRecordingState.isRunning.value, bypassStreamingDebounce = true) }
    }

    fun updateListeningGate(ctx: BotListeningContext, isServiceRunning: Boolean = AudioRecordingState.isRunning.value, onStopBotSession: () -> Unit) {
        val allowed = BotListeningGate.shouldAllowBotMic(ctx)
        isBotListeningAllowed = allowed
        if (BotListeningGate.shouldStopBotSession(ctx, _isBotListeningSessionActive.value)) {
            _isBotListeningSessionActive.value = false; pendingPartialWakeJob?.cancel()
            if (_isBotSpeaking.value || _isWaitingForFollowUpQuery.value || audioArbitrator.state.value == BotAudioState.TTS_SPEAKING) silenceBot(stopListening = true)
            audioArbitrator.onStopListening()
            if (isServiceRunning) onStopBotSession()
        } else if (!allowed) {
            if (_isBotSpeaking.value || _isWaitingForFollowUpQuery.value) silenceBot(stopListening = true)
        } else if (_isBotListeningSessionActive.value) {
            _isExplicitlySilenced.value = false
            if (audioArbitrator.state.value == BotAudioState.IDLE) audioArbitrator.onStartListening()
        }
    }

    private fun pauseCaptureForTts() { cooldownJob?.cancel(); AudioRecordingState.liveTranscript.value = ""; AudioRecordingService.instance?.pauseSttForTts() }

    private fun schedulePostTtsResume() {
        ttsWatchdogJob?.cancel()
        audioArbitrator.endTtsUtterance()
        cooldownJob?.cancel()
        cooldownJob = scope.launch {
            delay(BotAudioArbitrator.POST_TTS_COOLDOWN_MS)
            if (audioArbitrator.completeCooldownIfElapsed() && isBotListeningAllowed && AudioRecordingState.isRunning.value) {
                AudioRecordingService.instance?.resumeSttAfterTts()
            }
        }
    }

    private fun maybeOpenFollowUpWindow() {
        val shouldOpen = !suppressNextFollowUpWindow && !_isExplicitlySilenced.value && isBotListeningAllowed
        suppressNextFollowUpWindow = false
        if (shouldOpen) startFollowUpWindow()
    }

    private fun recoverFromTtsFailure() {
        ttsWatchdogJob?.cancel(); isSentenceMode = false; speechSentences = emptyList(); currentSentenceIndex = 0
        _isBotSpeaking.value = false; _isPaused.value = false; audioArbitrator.completeTtsWithoutPlayback()
        if (isBotListeningAllowed && AudioRecordingState.isRunning.value) AudioRecordingService.instance?.resumeSttAfterTts()
        maybeOpenFollowUpWindow()
    }

    private fun scheduleTtsWatchdog() {
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = scope.launch {
            delay(TTS_WATCHDOG_TIMEOUT_MS)
            if (_isBotSpeaking.value || audioArbitrator.state.value == BotAudioState.TTS_SPEAKING) {
                _isBotSpeaking.value = false; _isPaused.value = false; isSentenceMode = false; schedulePostTtsResume()
            }
        }
    }

    private fun initTts() { runCatching {
        ttsEngine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) { isTtsReady = true; applyTtsSettings(latestPrefs) }
        }.apply { setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { _isBotSpeaking.value = true; _isPaused.value = false }
            override fun onDone(utteranceId: String?) {
                if (isSentenceMode) {
                    val nextIdx = (utteranceId?.toIntOrNull() ?: 0) + 1
                    if (nextIdx < speechSentences.size && _isBotSpeaking.value && !_isPaused.value) { speakSentenceAt(nextIdx); return }
                    isSentenceMode = false; speechSentences = emptyList(); currentSentenceIndex = 0
                }
                _isBotSpeaking.value = false; _isPaused.value = false; schedulePostTtsResume(); maybeOpenFollowUpWindow()
            }
            override fun onError(utteranceId: String?) {
                _isBotSpeaking.value = false; _isPaused.value = false; isSentenceMode = false
                suppressNextFollowUpWindow = false; schedulePostTtsResume()
            }
        }) }
    } }

    private fun observePreferences() = scope.launch {
        preferencesRepository.userPreferencesFlow.collectLatest { prefs ->
            if (!testPrefsOverride) {
                latestPrefs = prefs; if (prefs.allowBackgroundBotListening) isBotListeningAllowed = true; if (isTtsReady) applyTtsSettings(prefs)
            }
        }
    }

    private fun applyTtsSettings(prefs: UserPreferences) {
        val tts = ttsEngine ?: return
        val locale = if (VoiceAssistantQueryHelpers.isBotHindi(prefs)) Locale("hi", "IN") else Locale.ENGLISH
        TtsVoiceHelper.applyVoice(tts = tts, selectedVoiceName = prefs.selectedTtsVoice, fallbackLocale = locale)
        tts.setSpeechRate(prefs.ttsSpeed)
    }

    private fun startWakeWordObservers() {
        if (wakeObserverStarted) return
        wakeObserverStarted = true
        scope.launch {
            AudioRecordingState.liveTranscript.collect {
                if (it.isBlank()) return@collect
                if (AudioRecordingState.isRealMicCaptureActive() && !_isBotSpeaking.value && !audioArbitrator.shouldRejectTranscript(it)) {
                    conversationHistory.updateLiveUserPartial(it, clockMs())
                }
                processTranscriptIfAllowed(it)
            }
        }
        scope.launch { AudioRecordingState.currentAmplitude.collect { amp -> onUserSpeechBargeIn(amp, AudioRecordingState.currentDb.value) } }
    }

    private fun handleWakeAndFollowUp(trimmed: String, isStreamingPartial: Boolean): Boolean {
        val botName = latestPrefs.customBotName.trim().ifBlank { "Madhu" }
        val wakeAliases = VoiceAssistantQueryHelpers.buildWakeAliases(latestPrefs, botName)
        val wakeMatch = DynamicWakeWordMatcher.matchWakeWord(trimmed, botName, wakeAliases)
        if (wakeMatch != null) {
            val delayMs = if (wakeMatch.strippedQuery.length < 2) BARE_WAKE_PARTIAL_DEBOUNCE_MS else QUERY_PARTIAL_DEBOUNCE_MS
            return runOrDebounce(isStreamingPartial, delayMs, trimmed) { dispatchWakeMatch(trimmed, wakeMatch.strippedQuery) }
        }
        if (_isWaitingForFollowUpQuery.value && trimmed.length >= 2 && trimmed !in VoiceAssistantQueryHelpers.NOISE_ARTIFACTS) {
            return runOrDebounce(isStreamingPartial, QUERY_PARTIAL_DEBOUNCE_MS, trimmed) {
                if (_isBotSpeaking.value) silenceBot(stopListening = false)
                lastProcessedTranscript = trimmed; lastProcessedTime = clockMs(); handleQueryText(trimmed)
            }
        }
        return false
    }

    internal fun processTranscriptIfAllowed(
        liveTranscript: String,
        isRecording: Boolean = AudioRecordingState.isRunning.value,
        bypassStreamingDebounce: Boolean = false
    ): Boolean {
        if (!isRecording || _isAiThinking.value || !isBotListeningAllowed) return false
        if (audioArbitrator.shouldRejectTranscript(liveTranscript)) return false
        val trimmed = liveTranscript.trim()
        val now = clockMs()
        val isDifferent = trimmed != lastProcessedTranscript || (now - lastProcessedTime > UTTERANCE_DEDUPE_MS)
        if (trimmed.isBlank() || !isDifferent) return false
        val isStreamingPartial = !bypassStreamingDebounce && LiveTranscriptBus.state.value.partialText.trim() == trimmed
        return handleWakeAndFollowUp(trimmed, isStreamingPartial)
    }

    private inline fun runOrDebounce(
        isStreamingPartial: Boolean, delayMs: Long, trimmed: String, crossinline action: () -> Unit
    ): Boolean {
        pendingPartialWakeJob?.cancel()
        if (!isStreamingPartial) { action(); return true }
        pendingPartialWakeJob = scope.launch {
            delay(delayMs)
            if (AudioRecordingState.isRunning.value && isBotListeningAllowed && !audioArbitrator.shouldRejectTranscript(trimmed)) action()
        }
        return true
    }

    private fun dispatchWakeMatch(rawTranscript: String, strippedQuery: String) {
        if (_isBotSpeaking.value) silenceBot(stopListening = false)
        lastProcessedTranscript = rawTranscript; lastProcessedTime = clockMs()
        _isExplicitlySilenced.value = false; _isBotListeningSessionActive.value = true; isBotListeningAllowed = true
        suppressNextFollowUpWindow = false; audioArbitrator.onStartListening(); startFollowUpWindow()
        if (strippedQuery.length >= 2) handleQueryText(strippedQuery) else {
            val ack = VoiceAssistantQueryHelpers.buildListeningAck(latestPrefs)
            recordReply(ack); speak(ack)
        }
    }

    fun speak(text: String, utteranceIdPrefix: String = "assistant_speech") {
        val clean = VoiceAssistantQueryHelpers.cleanTtsText(text); if (clean.isBlank()) return
        isSentenceMode = false; _isExplicitlySilenced.value = false
        ttsEngine?.setSpeechRate(latestPrefs.ttsSpeed); speakInternal(clean, "${utteranceIdPrefix}_${clockMs()}")
    }

    fun speakSentences(text: String, speedOverride: Float? = null) {
        val clean = VoiceAssistantQueryHelpers.cleanTtsText(text); if (clean.isBlank()) return
        speechSentences = VoiceAssistantQueryHelpers.splitTtsSentences(clean); isSentenceMode = true; _isExplicitlySilenced.value = false
        speedOverride?.let { ttsEngine?.setSpeechRate(it) }; speakSentenceAt(0)
    }

    private fun speakSentenceAt(index: Int) {
        if (speechSentences.isEmpty() || index >= speechSentences.size) {
            _isBotSpeaking.value = false; _isPaused.value = false; currentSentenceIndex = 0; isSentenceMode = false; return
        }
        currentSentenceIndex = index
        speakInternal(speechSentences[index], index.toString())
    }

    private fun speakInternal(cleanText: String, utteranceId: String) {
        val engine = ttsEngine
        if (engine == null || !isTtsReady) { recoverFromTtsFailure(); return }
        audioArbitrator.beginTtsUtterance(cleanText) { pauseCaptureForTts() }
        _isBotSpeaking.value = true; _isPaused.value = false; _ttsStartTime.value = clockMs()
        val status = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (status != TextToSpeech.SUCCESS) recoverFromTtsFailure() else scheduleTtsWatchdog()
    }

    fun pauseSpeech() { if (_isBotSpeaking.value) { ttsWatchdogJob?.cancel(); ttsEngine?.stop(); _isPaused.value = true; _isBotSpeaking.value = false } }
    fun resumeSpeech() { if (_isPaused.value && speechSentences.isNotEmpty()) speakSentenceAt(currentSentenceIndex) }

    fun stopSpeech() {
        val wasActive = _isBotSpeaking.value || _isPaused.value || audioArbitrator.state.value == BotAudioState.TTS_SPEAKING
        ttsWatchdogJob?.cancel(); pendingPartialWakeJob?.cancel(); isSentenceMode = false; speechSentences = emptyList(); currentSentenceIndex = 0
        ttsEngine?.stop(); _isBotSpeaking.value = false; _isPaused.value = false
        if (wasActive) schedulePostTtsResume()
    }

    fun interruptAi() {
        activeAiGenerationId++; _isAiThinking.value = false; silenceBot(stopListening = false)
        if (isBotListeningAllowed) { _isBotListeningSessionActive.value = true; audioArbitrator.onStartListening() }
    }
    fun onUserSpeechBargeIn(amplitude: Float, db: Int): Boolean {
        if (AudioRecordingState.isMicMuted.value) return false
        val speakingReady = _isBotSpeaking.value && (clockMs() - _ttsStartTime.value > TTS_ECHO_GRACE_MS)
        if ((speakingReady || _isAiThinking.value) && db > latestPrefs.botInterruptionNoiseGateDb && amplitude > 0.30f) {
            interruptAi(); return true
        }
        return false
    }

    fun silenceBot(stopListening: Boolean = false) {
        stopSpeech()
        if (stopListening) {
            _isExplicitlySilenced.value = true; _isWaitingForFollowUpQuery.value = false
            followUpCountdownJob?.cancel(); _activeWindowSecondsRemaining.value = 0
        } else startFollowUpWindow()
    }

    private fun startFollowUpWindow() {
        _isWaitingForFollowUpQuery.value = true; _activeWindowSecondsRemaining.value = FOLLOW_UP_WINDOW_SECONDS
        followUpCountdownJob?.cancel()
        followUpCountdownJob = scope.launch {
            while (_activeWindowSecondsRemaining.value > 0 && _isWaitingForFollowUpQuery.value && !_isBotSpeaking.value) {
                delay(1000); _activeWindowSecondsRemaining.value = (_activeWindowSecondsRemaining.value - 1).coerceAtLeast(0)
            }
            if (_activeWindowSecondsRemaining.value <= 0 && !_isBotSpeaking.value) _isWaitingForFollowUpQuery.value = false
        }
    }

    fun handleQueryText(query: String) {
        AudioRecordingState.liveTranscript.value = ""; lastProcessedTranscript = query; lastProcessedTime = clockMs()
        conversationHistory.appendUserFinal(query, clockMs())
        val scanIntent = VoiceAssistantQueryHelpers.detectScreenScanIntent(query, latestPrefs)
        if (scanIntent != null) {
            _isExplicitlySilenced.value = false; _isBotListeningSessionActive.value = true
            isBotListeningAllowed = true; suppressNextFollowUpWindow = false
            audioArbitrator.onStartListening(); startFollowUpWindow(); _lastTriggeredScreenScanIntent.value = scanIntent
            val testTrigger = screenScanTriggerForTest
            if (testTrigger != null) testTrigger(scanIntent)
            else ScreenScanCoordinator.triggerHandsFreeScan(context, scanIntent, this, VoiceAssistantQueryHelpers.isBotHindi(latestPrefs))
            return
        }
        val localOutcome = VoiceAssistantQueryHelpers.resolveLocalQueryReply(context, query, latestPrefs, delegate)
        if (localOutcome != null) {
            if (localOutcome.closeFollowUpWindow) {
                _isWaitingForFollowUpQuery.value = false; followUpCountdownJob?.cancel()
                _activeWindowSecondsRemaining.value = 0; suppressNextFollowUpWindow = true
            } else suppressNextFollowUpWindow = false
            recordReply(localOutcome.reply); speak(localOutcome.reply); return
        }
        suppressNextFollowUpWindow = false; _isAiThinking.value = true; val reqId = ++activeAiGenerationId
        delegate?.onAskAi(query) { responseText ->
            if (reqId != activeAiGenerationId) return@onAskAi
            _isAiThinking.value = false; recordReply(responseText); speak(responseText)
        } ?: run { _isAiThinking.value = false }
    }

    private companion object {
        const val FOLLOW_UP_WINDOW_SECONDS = 15; const val TTS_ECHO_GRACE_MS = 1200L; const val UTTERANCE_DEDUPE_MS = 2500L
        const val BARE_WAKE_PARTIAL_DEBOUNCE_MS = 650L; const val QUERY_PARTIAL_DEBOUNCE_MS = 450L; const val TTS_WATCHDOG_TIMEOUT_MS = 25_000L
    }
}
