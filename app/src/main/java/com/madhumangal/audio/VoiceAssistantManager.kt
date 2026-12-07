package com.madhumangal.audio

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher
import com.madhumangal.util.ReminderHelper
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App-scoped singleton managing TextToSpeech playback, wake-word detection,
 * and follow-up voice query state across all tabs and foreground service sessions.
 */
class VoiceAssistantManager(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository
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

    private var ttsEngine: TextToSpeech? = null
    private var isTtsReady = false
    private var latestPrefs: UserPreferences = UserPreferences()
    private var delegate: AssistantDelegate? = null

    private var speechSentences: List<String> = emptyList()
    private var currentSentenceIndex: Int = 0
    private var isSentenceMode: Boolean = false

    private var lastProcessedTranscript: String = ""
    private var lastProcessedTime: Long = 0L
    private var followUpCountdownJob: Job? = null
    private var wakeObserverStarted = false

    init {
        initTts()
        observePreferences()
        startWakeWordObservers()
    }

    fun setDelegate(assistantDelegate: AssistantDelegate?) {
        delegate = assistantDelegate
    }

    private fun initTts() {
        ttsEngine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                applyTtsSettings(latestPrefs)
            }
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isBotSpeaking.value = true
                    _isPaused.value = false
                }

                override fun onDone(utteranceId: String?) {
                    if (isSentenceMode) {
                        val nextIdx = (utteranceId?.toIntOrNull() ?: 0) + 1
                        if (nextIdx < speechSentences.size && _isBotSpeaking.value && !_isPaused.value) {
                            speakSentenceAt(nextIdx)
                            return
                        }
                        isSentenceMode = false
                        speechSentences = emptyList()
                        currentSentenceIndex = 0
                    }
                    _isBotSpeaking.value = false
                    _isPaused.value = false
                    if (!_isExplicitlySilenced.value) {
                        startFollowUpWindow()
                    }
                }

                override fun onError(utteranceId: String?) {
                    _isBotSpeaking.value = false
                    _isPaused.value = false
                    isSentenceMode = false
                }
            })
        }
    }

    private fun observePreferences() {
        scope.launch {
            preferencesRepository.userPreferencesFlow.collectLatest { prefs ->
                latestPrefs = prefs
                if (isTtsReady) applyTtsSettings(prefs)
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
            AudioRecordingState.liveTranscript.collectLatest { liveTranscript ->
                val isRecording = AudioRecordingState.isRunning.value
                if (!isRecording || _isAiThinking.value) return@collectLatest
                processLiveTranscript(liveTranscript)
            }
        }

        scope.launch {
            AudioRecordingState.currentAmplitude.collectLatest { amp ->
                if (_isBotSpeaking.value) {
                    val now = System.currentTimeMillis()
                    if (now - _ttsStartTime.value > TTS_ECHO_GRACE_MS) {
                        val db = AudioRecordingState.currentDb.value
                        if (db > latestPrefs.botInterruptionNoiseGateDb && amp > 0.30f) {
                            silenceBot(stopListening = false)
                        }
                    }
                }
            }
        }
    }

    private fun processLiveTranscript(liveTranscript: String) {
        val trimmed = liveTranscript.trim()
        val now = System.currentTimeMillis()
        val isDifferent = trimmed != lastProcessedTranscript || (now - lastProcessedTime > UTTERANCE_DEDUPE_MS)
        if (trimmed.isBlank() || !isDifferent) return

        val botName = latestPrefs.customBotName.trim().ifBlank { "Assistant" }
        val wakeAliases = buildSet {
            addAll(latestPrefs.customWakeAliases)
            add("$botName bot")
            add("$botName बॉट")
        }

        val wakeMatch = DynamicWakeWordMatcher.matchWakeWord(trimmed, botName, wakeAliases)
        if (wakeMatch != null) {
            if (_isBotSpeaking.value) silenceBot(stopListening = false)
            lastProcessedTranscript = trimmed
            lastProcessedTime = now

            if (wakeMatch.strippedQuery.length >= 2) {
                handleQueryText(wakeMatch.strippedQuery)
            } else {
                startFollowUpWindow()
                val ack = if (latestPrefs.appLanguage == "hi") {
                    "हाँ, मैं सुन रहा हूँ! क्या पूछना चाहते हैं?"
                } else {
                    "Yes, I'm listening! What would you like to know?"
                }
                _lastAiResponse.value = ack
                speak(ack)
            }
        } else {
            val qLower = trimmed.lowercase(Locale.ROOT)
            val isDirectUtility = isTimeQuery(qLower) ||
                isDateQuery(qLower) ||
                ReminderHelper.isReminderQuery(trimmed) ||
                isBatteryQuery(qLower)

            if ((isDirectUtility || _isWaitingForFollowUpQuery.value) &&
                trimmed.length >= 2 &&
                trimmed !in NOISE_ARTIFACTS
            ) {
                if (_isBotSpeaking.value) silenceBot(stopListening = false)
                lastProcessedTranscript = trimmed
                lastProcessedTime = now
                handleQueryText(trimmed)
            }
        }
    }

    fun speak(text: String, utteranceIdPrefix: String = "assistant_speech") {
        val clean = text.replace(Regex("[*•_#\\[\\]\\-]"), " ").trim()
        if (clean.isBlank()) return
        isSentenceMode = false; _isExplicitlySilenced.value = false
        _isBotSpeaking.value = true; _isPaused.value = false
        _ttsStartTime.value = System.currentTimeMillis()
        ttsEngine?.setSpeechRate(latestPrefs.ttsSpeed)
        ttsEngine?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "${utteranceIdPrefix}_${System.currentTimeMillis()}")
    }

    fun speakSentences(text: String, speedOverride: Float? = null) {
        val clean = text.replace(Regex("[*•_#\\[\\]\\-]"), " ").trim()
        if (clean.isBlank()) return
        val sList = clean.split(Regex("(?<=[.?!।\n])\\s+")).map { it.trim() }.filter { it.isNotBlank() }
        speechSentences = if (sList.isNotEmpty()) sList else listOf(clean)
        isSentenceMode = true
        _isExplicitlySilenced.value = false
        speedOverride?.let { ttsEngine?.setSpeechRate(it) }
        speakSentenceAt(0)
    }

    private fun speakSentenceAt(index: Int) {
        if (speechSentences.isEmpty() || index >= speechSentences.size) {
            _isBotSpeaking.value = false
            _isPaused.value = false
            currentSentenceIndex = 0
            isSentenceMode = false
            return
        }
        currentSentenceIndex = index
        _isBotSpeaking.value = true
        _isPaused.value = false
        _ttsStartTime.value = System.currentTimeMillis()
        ttsEngine?.speak(speechSentences[index], TextToSpeech.QUEUE_FLUSH, null, index.toString())
    }

    fun pauseSpeech() {
        if (_isBotSpeaking.value) {
            ttsEngine?.stop()
            _isPaused.value = true
            _isBotSpeaking.value = false
        }
    }

    fun resumeSpeech() {
        if (_isPaused.value && speechSentences.isNotEmpty()) {
            speakSentenceAt(currentSentenceIndex)
        }
    }

    fun stopSpeech() {
        isSentenceMode = false
        speechSentences = emptyList()
        currentSentenceIndex = 0
        ttsEngine?.stop()
        _isBotSpeaking.value = false
        _isPaused.value = false
    }

    fun silenceBot(stopListening: Boolean = false) {
        stopSpeech()
        if (stopListening) {
            _isExplicitlySilenced.value = true
            _isWaitingForFollowUpQuery.value = false
            followUpCountdownJob?.cancel()
            _activeWindowSecondsRemaining.value = 0
        } else {
            startFollowUpWindow()
        }
    }

    private fun startFollowUpWindow() {
        _isWaitingForFollowUpQuery.value = true
        _activeWindowSecondsRemaining.value = FOLLOW_UP_WINDOW_SECONDS
        followUpCountdownJob?.cancel()
        followUpCountdownJob = scope.launch {
            while (_activeWindowSecondsRemaining.value > 0 &&
                _isWaitingForFollowUpQuery.value &&
                !_isBotSpeaking.value
            ) {
                delay(1000)
                _activeWindowSecondsRemaining.value = (_activeWindowSecondsRemaining.value - 1).coerceAtLeast(0)
            }
            if (_activeWindowSecondsRemaining.value <= 0 && !_isBotSpeaking.value) {
                _isWaitingForFollowUpQuery.value = false
            }
        }
    }

    fun handleQueryText(query: String) {
        val qLower = query.lowercase(Locale.ROOT).trim()
        val isHindi = latestPrefs.appLanguage == "hi"

        AudioRecordingState.liveTranscript.value = ""
        lastProcessedTranscript = query
        lastProcessedTime = System.currentTimeMillis()

        if (isDismissalQuery(query, qLower)) {
            val farewell = if (isHindi) {
                "धन्यवाद! जब भी जरूरत हो, बुला लीजिएगा।"
            } else {
                "You're welcome! Just call me if you need anything."
            }
            _lastAiResponse.value = farewell
            _isWaitingForFollowUpQuery.value = false
            speak(farewell)
            return
        }

        if (ReminderHelper.isReminderQuery(query)) {
            val parsed = ReminderHelper.parseReminder(query)
            delegate?.onCreateReminder(parsed.title, parsed.formattedTime)
            ReminderHelper.launchCalendarReminder(context, parsed, latestPrefs.selectedCalendarApp)
            val answer = if (isHindi) "मैंने ${parsed.formattedTime} पर '${parsed.title}' के लिए कैलेंडर रिमाइंडर खोल दिया है।"
            else "I've opened the calendar reminder for '${parsed.title}' at ${parsed.formattedTime}."
            _lastAiResponse.value = answer
            speak(answer)
            return
        }

        when {
            isTimeQuery(qLower) -> {
                val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                val reply = if (isHindi) "अभी $timeStr हो रहे हैं।" else "The current time is $timeStr."
                _lastAiResponse.value = reply; speak(reply)
            }
            isDateQuery(qLower) -> {
                val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
                val reply = if (isHindi) "आज $dateStr है।" else "Today is $dateStr."
                _lastAiResponse.value = reply; speak(reply)
            }
            isBatteryQuery(qLower) -> {
                val reply = buildBatteryReply(isHindi)
                _lastAiResponse.value = reply; speak(reply)
            }
            qLower.contains("stop listening") || qLower.contains("रिकॉर्डिंग बंद") -> {
                val reply = if (isHindi) "जी, सुनना बंद कर रहा हूँ।" else "Okay, stopping recording."
                _lastAiResponse.value = reply; speak(reply)
                if (AudioRecordingState.isRunning.value) delegate?.onToggleRecording()
            }
            else -> {
                _isAiThinking.value = true
                delegate?.onAskAi(query) { responseText ->
                    _isAiThinking.value = false; _lastAiResponse.value = responseText; speak(responseText)
                } ?: run { _isAiThinking.value = false }
            }
        }
    }

    private fun buildBatteryReply(isHindi: Boolean): String {
        val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        return if (pct >= 0) {
            if (isHindi) "फोन की बैटरी $pct प्रतिशत है।" else "Your phone battery is at $pct percent."
        } else {
            if (isHindi) "बैटरी की जानकारी नहीं मिल पाई।" else "I couldn't check the battery level."
        }
    }

    private fun isDismissalQuery(raw: String, lower: String): Boolean =
        lower in DISMISSAL_PHRASES || raw.contains("धन्यवाद") || raw.contains("शुक्रिया") || raw.contains("बाय") ||
            lower.contains("shukriya") || lower.contains("dhanyawad") || lower.contains("bas itna hi")

    private fun isTimeQuery(lower: String) =
        lower.contains("time") || lower.contains("kya baja") || lower.contains("kitne baje") || lower.contains("समय")
    private fun isDateQuery(lower: String) =
        lower.contains("date") || lower.contains("today") || lower.contains("tareekh") || lower.contains("tarikh") || lower.contains("तारीख")
    private fun isBatteryQuery(lower: String) = lower.contains("battery") || lower.contains("बैटरी")

    private companion object {
        const val FOLLOW_UP_WINDOW_SECONDS = 15
        const val TTS_ECHO_GRACE_MS = 1200L
        const val UTTERANCE_DEDUPE_MS = 3500L
        val NOISE_ARTIFACTS = setOf(".", ",", "?", "!", "uh", "um", "hmm", "the", "a")
        val DISMISSAL_PHRASES = setOf(
            "thank you", "thanks", "thanks a lot", "thank u", "bye", "goodbye", "good bye",
            "okay bye", "ok bye", "that's all", "nothing else", "no thanks", "nevermind", "never mind"
        )
    }
}
