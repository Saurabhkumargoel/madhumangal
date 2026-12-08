package com.madhumangal.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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

    val audioArbitrator = BotAudioArbitrator(clockMs)
    @Volatile var isBotListeningAllowed: Boolean = false
        private set

    private var ttsEngine: TextToSpeech? = null
    @Volatile private var isTtsReady = false
    private var latestPrefs: UserPreferences = UserPreferences()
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

    init {
        initTts()
        observePreferences()
        startWakeWordObservers()
    }

    fun setDelegate(assistantDelegate: AssistantDelegate?) { delegate = assistantDelegate }

    internal fun setPreferencesForTest(prefs: UserPreferences) {
        testPrefsOverride = true
        latestPrefs = prefs
    }

    fun setBotListeningSessionActive(active: Boolean) {
        _isBotListeningSessionActive.value = active
        if (active) {
            _isExplicitlySilenced.value = false
            audioArbitrator.onStartListening()
        } else {
            pendingPartialWakeJob?.cancel()
            audioArbitrator.onStopListening()
        }
    }

    fun onRecordingSessionStarted() {
        cooldownJob?.cancel()
        ttsWatchdogJob?.cancel()
        pendingPartialWakeJob?.cancel()
        lastProcessedTranscript = ""
        lastProcessedTime = 0L
        _isExplicitlySilenced.value = false
        _isBotSpeaking.value = false
        _isPaused.value = false
        audioArbitrator.resetSession(listeningActive = _isBotListeningSessionActive.value)
    }

    fun updateListeningGate(
        ctx: BotListeningContext,
        isServiceRunning: Boolean = AudioRecordingState.isRunning.value,
        onStopBotSession: () -> Unit
    ) {
        val allowed = BotListeningGate.shouldAllowBotMic(ctx)
        isBotListeningAllowed = allowed
        if (BotListeningGate.shouldStopBotSession(ctx, _isBotListeningSessionActive.value)) {
            _isBotListeningSessionActive.value = false
            pendingPartialWakeJob?.cancel()
            if (_isBotSpeaking.value || _isWaitingForFollowUpQuery.value || audioArbitrator.state.value == BotAudioState.TTS_SPEAKING) {
                silenceBot(stopListening = true)
            }
            audioArbitrator.onStopListening()
            if (isServiceRunning) onStopBotSession()
        } else if (!allowed) {
            if (_isBotSpeaking.value || _isWaitingForFollowUpQuery.value) silenceBot(stopListening = true)
        } else if (_isBotListeningSessionActive.value) {
            _isExplicitlySilenced.value = false
            if (audioArbitrator.state.value == BotAudioState.IDLE) audioArbitrator.onStartListening()
        }
    }

    private fun pauseCaptureForTts() {
        cooldownJob?.cancel()
        AudioRecordingState.liveTranscript.value = ""
        AudioRecordingService.instance?.pauseSttForTts()
    }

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

    private fun recoverFromTtsFailure() {
        ttsWatchdogJob?.cancel()
        isSentenceMode = false; speechSentences = emptyList(); currentSentenceIndex = 0
        _isBotSpeaking.value = false; _isPaused.value = false
        audioArbitrator.completeTtsWithoutPlayback()
        if (isBotListeningAllowed && AudioRecordingState.isRunning.value) AudioRecordingService.instance?.resumeSttAfterTts()
        if (!_isExplicitlySilenced.value && isBotListeningAllowed) startFollowUpWindow()
    }

    private fun scheduleTtsWatchdog() {
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = scope.launch {
            delay(TTS_WATCHDOG_TIMEOUT_MS)
            if (_isBotSpeaking.value || audioArbitrator.state.value == BotAudioState.TTS_SPEAKING) {
                _isBotSpeaking.value = false; _isPaused.value = false; isSentenceMode = false
                schedulePostTtsResume()
            }
        }
    }

    private fun initTts() {
        runCatching {
            ttsEngine = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) { isTtsReady = true; applyTtsSettings(latestPrefs) }
            }.apply {
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { _isBotSpeaking.value = true; _isPaused.value = false }
                    override fun onDone(utteranceId: String?) {
                        if (isSentenceMode) {
                            val nextIdx = (utteranceId?.toIntOrNull() ?: 0) + 1
                            if (nextIdx < speechSentences.size && _isBotSpeaking.value && !_isPaused.value) { speakSentenceAt(nextIdx); return }
                            isSentenceMode = false; speechSentences = emptyList(); currentSentenceIndex = 0
                        }
                        _isBotSpeaking.value = false; _isPaused.value = false
                        schedulePostTtsResume()
                        if (!_isExplicitlySilenced.value && isBotListeningAllowed) startFollowUpWindow()
                    }
                    override fun onError(utteranceId: String?) {
                        _isBotSpeaking.value = false; _isPaused.value = false; isSentenceMode = false
                        schedulePostTtsResume()
                    }
                })
            }
        }
    }

    private fun observePreferences() {
        scope.launch {
            preferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                if (!testPrefsOverride) {
                    latestPrefs = prefs
                    if (isTtsReady) applyTtsSettings(prefs)
                }
            }
        }
    }

    private fun applyTtsSettings(prefs: UserPreferences) {
        val tts = ttsEngine ?: return
        val locale = if (prefs.aiLanguage == "hi") Locale("hi", "IN") else Locale.ENGLISH
        TtsVoiceHelper.applyVoice(tts = tts, selectedVoiceName = prefs.selectedTtsVoice, fallbackLocale = locale)
        tts.setSpeechRate(prefs.ttsSpeed)
    }

    private fun startWakeWordObservers() {
        if (wakeObserverStarted) return
        wakeObserverStarted = true
        scope.launch {
            AudioRecordingState.liveTranscript.collect { liveTranscript ->
                if (liveTranscript.isNotBlank()) processTranscriptIfAllowed(liveTranscript)
            }
        }
        scope.launch {
            AudioRecordingState.currentAmplitude.collect { amp ->
                if (_isBotSpeaking.value && (clockMs() - _ttsStartTime.value > TTS_ECHO_GRACE_MS)) {
                    if (AudioRecordingState.currentDb.value > latestPrefs.botInterruptionNoiseGateDb && amp > 0.30f) {
                        silenceBot(stopListening = false)
                    }
                }
            }
        }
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
        val botName = latestPrefs.customBotName.trim().ifBlank { "Assistant" }
        val wakeAliases = buildSet { addAll(latestPrefs.customWakeAliases); add("$botName bot"); add("$botName बॉट") }

        val wakeMatch = DynamicWakeWordMatcher.matchWakeWord(trimmed, botName, wakeAliases)
        if (wakeMatch != null) {
            pendingPartialWakeJob?.cancel()
            if (isStreamingPartial) {
                val delayMs = if (wakeMatch.strippedQuery.length < 2) BARE_WAKE_PARTIAL_DEBOUNCE_MS else QUERY_PARTIAL_DEBOUNCE_MS
                pendingPartialWakeJob = scope.launch {
                    delay(delayMs)
                    if (AudioRecordingState.isRunning.value && isBotListeningAllowed && !audioArbitrator.shouldRejectTranscript(trimmed)) {
                        dispatchWakeMatch(trimmed, wakeMatch.strippedQuery)
                    }
                }
                return true
            }
            dispatchWakeMatch(trimmed, wakeMatch.strippedQuery)
            return true
        }

        val isEligibleFollowUp = VoiceAssistantQueryHelpers.isDirectUtilityQuery(trimmed) || _isWaitingForFollowUpQuery.value
        if (isEligibleFollowUp && trimmed.length >= 2 && trimmed !in VoiceAssistantQueryHelpers.NOISE_ARTIFACTS) {
            pendingPartialWakeJob?.cancel()
            if (isStreamingPartial) {
                pendingPartialWakeJob = scope.launch {
                    delay(QUERY_PARTIAL_DEBOUNCE_MS)
                    if (AudioRecordingState.isRunning.value && isBotListeningAllowed && !audioArbitrator.shouldRejectTranscript(trimmed)) {
                        if (_isBotSpeaking.value) silenceBot(stopListening = false)
                        lastProcessedTranscript = trimmed; lastProcessedTime = clockMs()
                        handleQueryText(trimmed)
                    }
                }
                return true
            }
            if (_isBotSpeaking.value) silenceBot(stopListening = false)
            lastProcessedTranscript = trimmed; lastProcessedTime = now
            handleQueryText(trimmed)
            return true
        }
        return false
    }

    private fun dispatchWakeMatch(rawTranscript: String, strippedQuery: String) {
        if (_isBotSpeaking.value) silenceBot(stopListening = false)
        lastProcessedTranscript = rawTranscript; lastProcessedTime = clockMs()
        if (strippedQuery.length >= 2) {
            handleQueryText(strippedQuery)
        } else {
            startFollowUpWindow()
            val ack = if (latestPrefs.appLanguage == "hi") "हाँ, मैं सुन रहा हूँ! क्या पूछना चाहते हैं?"
            else "Yes, I'm listening! What would you like to know?"
            _lastAiResponse.value = ack
            speak(ack)
        }
    }

    fun speak(text: String, utteranceIdPrefix: String = "assistant_speech") {
        val clean = text.replace(Regex("[*•_#\\[\\]\\-]"), " ").trim()
        if (clean.isBlank()) return
        isSentenceMode = false; _isExplicitlySilenced.value = false
        ttsEngine?.setSpeechRate(latestPrefs.ttsSpeed)
        speakInternal(clean, "${utteranceIdPrefix}_${clockMs()}")
    }

    fun speakSentences(text: String, speedOverride: Float? = null) {
        val clean = text.replace(Regex("[*•_#\\[\\]\\-]"), " ").trim()
        if (clean.isBlank()) return
        val sList = clean.split(Regex("(?<=[.?!।\n])\\s+")).map { it.trim() }.filter { it.isNotBlank() }
        speechSentences = if (sList.isNotEmpty()) sList else listOf(clean)
        isSentenceMode = true; _isExplicitlySilenced.value = false
        speedOverride?.let { ttsEngine?.setSpeechRate(it) }
        speakSentenceAt(0)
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

    fun pauseSpeech() {
        if (_isBotSpeaking.value) {
            ttsWatchdogJob?.cancel(); ttsEngine?.stop(); _isPaused.value = true; _isBotSpeaking.value = false
        }
    }

    fun resumeSpeech() { if (_isPaused.value && speechSentences.isNotEmpty()) speakSentenceAt(currentSentenceIndex) }

    fun stopSpeech() {
        val wasActive = _isBotSpeaking.value || _isPaused.value || audioArbitrator.state.value == BotAudioState.TTS_SPEAKING
        ttsWatchdogJob?.cancel(); pendingPartialWakeJob?.cancel()
        isSentenceMode = false; speechSentences = emptyList(); currentSentenceIndex = 0
        ttsEngine?.stop(); _isBotSpeaking.value = false; _isPaused.value = false
        if (wasActive) schedulePostTtsResume()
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
                delay(1000)
                _activeWindowSecondsRemaining.value = (_activeWindowSecondsRemaining.value - 1).coerceAtLeast(0)
            }
            if (_activeWindowSecondsRemaining.value <= 0 && !_isBotSpeaking.value) _isWaitingForFollowUpQuery.value = false
        }
    }

    fun handleQueryText(query: String) {
        AudioRecordingState.liveTranscript.value = ""
        lastProcessedTranscript = query; lastProcessedTime = clockMs()
        val localOutcome = VoiceAssistantQueryHelpers.resolveLocalQueryReply(context, query, latestPrefs, delegate)
        if (localOutcome != null) {
            if (localOutcome.closeFollowUpWindow) _isWaitingForFollowUpQuery.value = false
            _lastAiResponse.value = localOutcome.reply
            speak(localOutcome.reply)
            return
        }
        _isAiThinking.value = true
        delegate?.onAskAi(query) { responseText ->
            _isAiThinking.value = false; _lastAiResponse.value = responseText; speak(responseText)
        } ?: run { _isAiThinking.value = false }
    }

    private companion object {
        const val FOLLOW_UP_WINDOW_SECONDS = 15
        const val TTS_ECHO_GRACE_MS = 1200L
        const val UTTERANCE_DEDUPE_MS = 2500L
        const val BARE_WAKE_PARTIAL_DEBOUNCE_MS = 650L
        const val QUERY_PARTIAL_DEBOUNCE_MS = 450L
        const val TTS_WATCHDOG_TIMEOUT_MS = 25_000L
    }
}
