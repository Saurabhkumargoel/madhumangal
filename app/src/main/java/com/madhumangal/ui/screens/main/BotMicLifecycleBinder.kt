package com.madhumangal.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.MadhumangalApplication
import com.madhumangal.audio.BotListeningContext
import com.madhumangal.audio.VoiceAssistantManager
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.viewmodel.MainViewModel

/**
 * Binds [VoiceAssistantManager] delegate across ALL tabs and enforces [BotListeningGate].
 * With always-active background/multi-tab listening enabled by default, tab switches and
 * backgrounding keep the foreground listening service active seamlessly.
 */
@Composable
internal fun BotMicLifecycleBinder(
    context: Context,
    viewModel: MainViewModel,
    isBotTabActive: Boolean,
    allowBackgroundBotListening: Boolean,
    isServiceRunning: Boolean,
    onToggleRecording: () -> Unit,
    onStopBotService: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnToggle by rememberUpdatedState(onToggleRecording)
    val voiceManager = remember(context) {
        (context.applicationContext as? MadhumangalApplication)?.voiceAssistantManager
    }
    var isForegroundResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var wasServiceRunning by remember { mutableStateOf(isServiceRunning) }

    LaunchedEffect(voiceManager, viewModel) {
        voiceManager?.setDelegate(object : VoiceAssistantManager.AssistantDelegate {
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

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isForegroundResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isForegroundResumed = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isBotTabActive, isForegroundResumed, allowBackgroundBotListening, isServiceRunning) {
        val serviceJustStopped = wasServiceRunning && !isServiceRunning
        wasServiceRunning = isServiceRunning
        if (serviceJustStopped || (!isServiceRunning && !isBotTabActive && !allowBackgroundBotListening)) {
            voiceManager?.setBotListeningSessionActive(false)
        }
        voiceManager?.updateListeningGate(
            ctx = BotListeningContext(
                isBotTabActive = isBotTabActive,
                isAppForegroundResumed = isForegroundResumed,
                allowBackgroundBotListening = allowBackgroundBotListening
            ),
            isServiceRunning = isServiceRunning,
            onStopBotSession = { if (isServiceRunning) onStopBotService() }
        )
    }
}
