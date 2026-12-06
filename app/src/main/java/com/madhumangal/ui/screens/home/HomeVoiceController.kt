package com.madhumangal.ui.screens

import android.content.Context
import android.os.BatteryManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.madhumangal.audio.AudioRecordingState
import com.madhumangal.data.BotActionType
import com.madhumangal.data.BotCustomAction
import com.madhumangal.data.NoteTask
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.TtsVoiceHelper
import com.madhumangal.util.ReminderHelper
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val FOLLOW_UP_WINDOW_SECONDS = 15
private const val BATTERY_WINDOW_SECONDS = 12
private const val TTS_ECHO_GRACE_MS = 1200L
private const val UTTERANCE_DEDUPE_MS = 2500L

/**
 * State and conversational controller for the home voice assistant:
 * manages TTS playback, 1200ms post-TTS echo grace, 15s follow-up window,
 * dynamic [UserPreferences.customBotName] wake matching, and local/AI query dispatch.
 */
@Stable
class HomeVoiceController internal constructor(
    private val context: Context,
    private val viewModel: MainViewModel,
    private val onToggleRecording: () -> Unit
) {
    var lastProcessedTranscript by mutableStateOf("")
        internal set
    var lastProcessedTime by mutableLongStateOf(0L)
        internal set
    var lastAiResponse by mutableStateOf<String?>(null)
        internal set
    var isAiThinking by mutableStateOf(false)
        internal set
    var isBotSpeaking by mutableStateOf(false)
        internal set
    var isExplicitlySilenced by mutableStateOf(false)
        internal set
    var ttsStartTime by mutableLongStateOf(0L)
        internal set
    var isWaitingForFollowUpQuery by mutableStateOf(false)
        internal set
    var activeWindowSecondsRemaining by mutableIntStateOf(0)
        internal set

    internal var ttsEngine: TextToSpeech? = null
    internal var latestPrefs: UserPreferences = UserPreferences()

    private val isHindi: Boolean
        get() = latestPrefs.appLanguage == "hi"

    /** Speaks [text] through Android TTS after stripping markdown formatting characters. */
    fun speakBot(text: String) {
        val clean = text.replace(Regex("[*•_#\\[\\]\\-]"), " ").trim()
        if (clean.isBlank()) return
        isExplicitlySilenced = false
        isBotSpeaking = true
        ttsStartTime = System.currentTimeMillis()
        ttsEngine?.setSpeechRate(latestPrefs.ttsSpeed)
        ttsEngine?.speak(
            clean,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "assistant_speech_${System.currentTimeMillis()}"
        )
    }

    /** Stops active TTS playback; either closes or refreshes the follow-up window. */
    fun silenceBot(stopListening: Boolean = false) {
        ttsEngine?.stop()
        isBotSpeaking = false
        if (stopListening) {
            isExplicitlySilenced = true
            isWaitingForFollowUpQuery = false
        } else {
            isWaitingForFollowUpQuery = true
            activeWindowSecondsRemaining = FOLLOW_UP_WINDOW_SECONDS
        }
    }

    /** Dispatches a user voice/prompt query across dismissal, local utilities, reminders, or AI. */
    fun handleQueryText(query: String) {
        val qLower = query.lowercase(Locale.ROOT).trim()

        AudioRecordingState.liveTranscript.value = ""
        lastProcessedTranscript = query
        lastProcessedTime = System.currentTimeMillis()

        if (isDismissalQuery(query, qLower)) {
            val farewell = if (isHindi) {
                "धन्यवाद! जब भी जरूरत हो, बुला लीजिएगा।"
            } else {
                "You're welcome! Just call me if you need anything."
            }
            lastAiResponse = farewell
            isWaitingForFollowUpQuery = false
            speakBot(farewell)
            return
        }

        if (ReminderHelper.isReminderQuery(query)) {
            val reminder = ReminderHelper.parseReminder(query)
            viewModel.createTask(
                title = reminder.title,
                categoryGroup = "Reminders",
                priority = NoteTask.PRIORITY_HIGH,
                isLowHangingFruit = false,
                dueText = reminder.formattedTime,
                parentId = null,
                autoCompleteOnSubtasksDone = false
            )
            ReminderHelper.launchCalendarReminder(
                context = context,
                reminder = reminder,
                targetCalendarApp = latestPrefs.selectedCalendarApp
            )
            val answer = if (isHindi) {
                "मैंने ${reminder.formattedTime} पर '${reminder.title}' के लिए कैलेंडर रिमाइंडर खोल दिया है।"
            } else {
                "I've opened the calendar reminder for '${reminder.title}' at ${reminder.formattedTime}."
            }
            announceAndListen(answer)
            return
        }

        val hasTime = isTimeQuery(qLower)
        val hasDate = isDateQuery(qLower)
        val isBattery = isBatteryQuery(qLower)

        when {
            hasTime && hasDate -> speakCurrentTimeAndDate()
            hasTime -> speakCurrentTime()
            hasDate -> speakCurrentDate()
            isBattery -> speakBatteryLevel()
            else -> {
                isAiThinking = true
                viewModel.askAiAssistant(query) { response ->
                    isAiThinking = false
                    announceAndListen(response.text)
                }
            }
        }
    }

    /** Executes a user-configured Studio action button. */
    fun executeCustomAction(action: BotCustomAction) {
        when (action.actionType) {
            BotActionType.SPEAK_TIME -> speakCurrentTime()
            BotActionType.SPEAK_DATE -> speakCurrentDate()
            BotActionType.SPEAK_BATTERY -> speakBatteryLevel()
            BotActionType.WAKE_BOT -> {
                val ack = if (isHindi) {
                    "हाँ, मैं सुन रहा हूँ! क्या पूछना चाहते हैं?"
                } else {
                    "Yes, I'm listening! What would you like to know?"
                }
                announceAndListen(ack)
            }
            BotActionType.TOGGLE_RECORD -> onToggleRecording()
            BotActionType.ASK_AI_PROMPT -> {
                if (action.promptText.isNotBlank()) {
                    handleQueryText(action.promptText)
                }
            }
            BotActionType.CLEAR_TRANSCRIPT -> {
                AudioRecordingState.liveTranscript.value = ""
            }
        }
    }

    private fun announceAndListen(answer: String, windowSeconds: Int = FOLLOW_UP_WINDOW_SECONDS) {
        lastAiResponse = answer
        speakBot(answer)
        isWaitingForFollowUpQuery = true
        activeWindowSecondsRemaining = windowSeconds
    }

    private fun speakCurrentTime() {
        val timeStr = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
        val answer = if (isHindi) "अभी समय $timeStr हुआ है।" else "The current time is $timeStr."
        announceAndListen(answer)
    }

    private fun speakCurrentDate() {
        val locale = if (isHindi) Locale("hi", "IN") else Locale.US
        val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", locale).format(Date())
        val answer = if (isHindi) "आज $dateStr है।" else "Today is $dateStr."
        announceAndListen(answer)
    }

    private fun speakCurrentTimeAndDate() {
        val timeStr = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
        val locale = if (isHindi) Locale("hi", "IN") else Locale.US
        val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", locale).format(Date())
        val answer = if (isHindi) {
            "अभी समय $timeStr हुआ है और आज $dateStr है।"
        } else {
            "The current time is $timeStr and today is $dateStr."
        }
        announceAndListen(answer)
    }

    private fun speakBatteryLevel() {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val answer = if (level >= 0) {
            if (isHindi) "डिवाइस की बैटरी $level प्रतिशत है।" else "The device battery is at $level percent."
        } else {
            if (isHindi) "बैटरी स्तर उपलब्ध नहीं है।" else "Battery level is unavailable."
        }
        announceAndListen(answer, BATTERY_WINDOW_SECONDS)
    }
}

/** Creates and wires a lifecycle-aware [HomeVoiceController] for [DumbHomeTab]. */
@Composable
fun rememberHomeVoiceController(
    viewModel: MainViewModel,
    isRecording: Boolean,
    currentAmplitude: Float,
    currentDb: Int,
    liveTranscript: String,
    isSpeechDetected: Boolean,
    userPreferences: UserPreferences,
    onToggleRecording: () -> Unit
): HomeVoiceController {
    val context = LocalContext.current
    val currentOnToggle by rememberUpdatedState(onToggleRecording)
    val controller = remember(context, viewModel) {
        HomeVoiceController(context, viewModel) { currentOnToggle() }
    }
    controller.latestPrefs = userPreferences

    DisposableEffect(userPreferences.aiLanguage, userPreferences.ttsSpeed, userPreferences.selectedTtsVoice) {
        var ttsInstance: TextToSpeech? = null
        ttsInstance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val locale = if (userPreferences.aiLanguage == "hi") Locale("hi", "IN") else Locale.ENGLISH
                TtsVoiceHelper.applyVoice(
                    tts = ttsInstance,
                    selectedVoiceName = userPreferences.selectedTtsVoice,
                    fallbackLocale = locale
                )
                ttsInstance?.setSpeechRate(userPreferences.ttsSpeed)
            }
        }
        ttsInstance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                controller.isBotSpeaking = true
            }

            override fun onDone(utteranceId: String?) {
                controller.isBotSpeaking = false
                if (!controller.isExplicitlySilenced) {
                    controller.isWaitingForFollowUpQuery = true
                    controller.activeWindowSecondsRemaining = FOLLOW_UP_WINDOW_SECONDS
                }
            }

            override fun onError(utteranceId: String?) {
                controller.isBotSpeaking = false
            }
        })
        controller.ttsEngine = ttsInstance
        onDispose {
            ttsInstance.stop()
            ttsInstance.shutdown()
            controller.ttsEngine = null
        }
    }

    LaunchedEffect(isSpeechDetected, currentAmplitude, currentDb, controller.isBotSpeaking) {
        if (controller.isBotSpeaking) {
            val now = System.currentTimeMillis()
            if (now - controller.ttsStartTime > TTS_ECHO_GRACE_MS) {
                val noiseGate = userPreferences.botInterruptionNoiseGateDb
                if (currentDb > noiseGate && currentAmplitude > 0.30f) {
                    controller.silenceBot(stopListening = false)
                }
            }
        }
    }

    LaunchedEffect(controller.isWaitingForFollowUpQuery, controller.isBotSpeaking) {
        if (controller.isWaitingForFollowUpQuery && !controller.isBotSpeaking) {
            if (controller.activeWindowSecondsRemaining <= 0) {
                controller.activeWindowSecondsRemaining = FOLLOW_UP_WINDOW_SECONDS
            }
            while (controller.activeWindowSecondsRemaining > 0 &&
                controller.isWaitingForFollowUpQuery &&
                !controller.isBotSpeaking
            ) {
                delay(1000)
                controller.activeWindowSecondsRemaining--
            }
            if (controller.activeWindowSecondsRemaining <= 0 && !controller.isBotSpeaking) {
                controller.isWaitingForFollowUpQuery = false
            }
        }
    }

    val botName = remember(userPreferences.customBotName) {
        userPreferences.customBotName.trim().ifBlank { "Assistant" }
    }
    val wakeAliases = remember(botName, userPreferences.customWakeAliases) {
        buildSet {
            addAll(userPreferences.customWakeAliases)
            add("$botName bot")
            add("$botName बॉट")
        }
    }

    LaunchedEffect(liveTranscript, isRecording, botName, wakeAliases) {
        if (!isRecording || controller.isAiThinking) return@LaunchedEffect

        val trimmed = liveTranscript.trim()
        val now = System.currentTimeMillis()
        val isDifferent = trimmed != controller.lastProcessedTranscript ||
            (now - controller.lastProcessedTime > UTTERANCE_DEDUPE_MS)
        if (trimmed.isBlank() || !isDifferent) return@LaunchedEffect

        val wakeMatch = DynamicWakeWordMatcher.matchWakeWord(trimmed, botName, wakeAliases)
        if (wakeMatch != null) {
            if (controller.isBotSpeaking) controller.silenceBot(stopListening = false)
            controller.lastProcessedTranscript = trimmed
            controller.lastProcessedTime = now

            if (wakeMatch.strippedQuery.length >= 2) {
                controller.handleQueryText(wakeMatch.strippedQuery)
            } else {
                controller.isWaitingForFollowUpQuery = true
                controller.activeWindowSecondsRemaining = FOLLOW_UP_WINDOW_SECONDS
                val ack = if (userPreferences.appLanguage == "hi") {
                    "हाँ, मैं सुन रहा हूँ! क्या पूछना चाहते हैं?"
                } else {
                    "Yes, I'm listening! What would you like to know?"
                }
                controller.lastAiResponse = ack
                controller.speakBot(ack)
            }
        } else {
            val qLower = trimmed.lowercase(Locale.ROOT)
            val isDirectUtility = isTimeQuery(qLower) ||
                isDateQuery(qLower) ||
                ReminderHelper.isReminderQuery(trimmed) ||
                isBatteryQuery(qLower)

            if ((isDirectUtility || controller.isWaitingForFollowUpQuery) &&
                trimmed.length >= 2 &&
                trimmed !in NOISE_ARTIFACTS
            ) {
                if (controller.isBotSpeaking) controller.silenceBot(stopListening = false)
                controller.lastProcessedTranscript = trimmed
                controller.lastProcessedTime = now
                controller.handleQueryText(trimmed)
            }
        }
    }

    return controller
}
