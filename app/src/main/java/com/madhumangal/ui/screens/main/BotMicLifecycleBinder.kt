package com.madhumangal.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.madhumangal.MadhumangalApplication
import com.madhumangal.audio.BotListeningContext

/**
 * Binds Bot microphone listening strictly to BOTH active Bot tab (`isBotTabActive`)
 * AND foreground resumed lifecycle (`ON_RESUME`). Immediately stops Bot STT/mic capture
 * on any tab switch away from Bot AND on `ON_PAUSE` / `ON_STOP` unless the user
 * explicitly opted into background Bot listening.
 *
 * Separate explicit Recorder / Continuous Transcription sessions are untouched.
 */
@Composable
internal fun BotMicLifecycleBinder(
    context: Context,
    isBotTabActive: Boolean,
    allowBackgroundBotListening: Boolean,
    isServiceRunning: Boolean,
    onStopBotService: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val voiceManager = remember(context) {
        (context.applicationContext as? MadhumangalApplication)?.voiceAssistantManager
    }
    var isForegroundResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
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
        if (!isServiceRunning) {
            voiceManager?.setBotListeningSessionActive(false)
        }
        voiceManager?.updateListeningGate(
            ctx = BotListeningContext(
                isBotTabActive = isBotTabActive,
                isAppForegroundResumed = isForegroundResumed,
                allowBackgroundBotListening = allowBackgroundBotListening
            ),
            onStopBotSession = { if (isServiceRunning) onStopBotService() }
        )
    }
}
