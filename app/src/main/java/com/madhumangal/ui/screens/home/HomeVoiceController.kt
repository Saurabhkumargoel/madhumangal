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

    private val voiceManager: com.madhumangal.audio.VoiceAssistantManager
        get() = (context.applicationContext as com.madhumangal.MadhumangalApplication).voiceAssistantManager

    /** Speaks [text] through Android TTS after stripping markdown formatting characters. */
    fun speakBot(text: String) {
        voiceManager.speak(text)
    }

    /** Stops active TTS playback; either closes or refreshes the follow-up window. */
    fun silenceBot(stopListening: Boolean = false) {
        voiceManager.silenceBot(stopListening)
    }

    /** Immediately cancels AI speech/generation while keeping listening active. */
    fun interruptAi() {
        voiceManager.interruptAi()
    }

    /** Dispatches a user voice/prompt query across dismissal, local utilities, reminders, or AI. */
    fun handleQueryText(query: String) {
        voiceManager.handleQueryText(query)
    }

    /** Executes a user-configured Studio action button. */
    fun executeCustomAction(action: BotCustomAction) {
        when (action.actionType) {
            BotActionType.SPEAK_TIME -> handleQueryText("what is the time")
            BotActionType.SPEAK_DATE -> handleQueryText("what is the date")
            BotActionType.SPEAK_BATTERY -> handleQueryText("what is the battery")
            BotActionType.WAKE_BOT -> voiceManager.activateAssistantMode(speakPrompt = true)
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
    val voiceManager = remember(context) {
        (context.applicationContext as com.madhumangal.MadhumangalApplication).voiceAssistantManager
    }

    LaunchedEffect(voiceManager, viewModel) {
        voiceManager.setDelegate(object : com.madhumangal.audio.VoiceAssistantManager.AssistantDelegate {
            override fun onAskAi(query: String, onResponse: (String) -> Unit) {
                viewModel.askAiAssistant(query) { response -> onResponse(response.text) }
            }

            override fun onCreateReminder(title: String, dueText: String) {
                viewModel.createTask(
                    title = title,
                    categoryGroup = "Reminders",
                    priority = NoteTask.PRIORITY_HIGH,
                    isLowHangingFruit = false,
                    dueText = dueText,
                    parentId = null,
                    autoCompleteOnSubtasksDone = false
                )
            }

            override fun onToggleRecording() {
                currentOnToggle()
            }
        })
    }

    LaunchedEffect(voiceManager) {
        voiceManager.isBotSpeaking.collect { controller.isBotSpeaking = it }
    }
    LaunchedEffect(voiceManager) {
        voiceManager.isWaitingForFollowUpQuery.collect { controller.isWaitingForFollowUpQuery = it }
    }
    LaunchedEffect(voiceManager) {
        voiceManager.activeWindowSecondsRemaining.collect { controller.activeWindowSecondsRemaining = it }
    }
    LaunchedEffect(voiceManager) {
        voiceManager.lastAiResponse.collect { controller.lastAiResponse = it }
    }
    LaunchedEffect(voiceManager) {
        voiceManager.isAiThinking.collect { controller.isAiThinking = it }
    }

    return controller
}
