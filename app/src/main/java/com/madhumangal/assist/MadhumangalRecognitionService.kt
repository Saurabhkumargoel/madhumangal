package com.madhumangal.assist

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.audio.AudioRecordingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 100% FOSS Android RecognitionService backed by Madhumangal's local live transcript pipeline.
 * Required by Android's VoiceInteractionServiceInfo / ROLE_ASSISTANT validation on Android 12-15.
 */
class MadhumangalRecognitionService : RecognitionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var transcriptJob: Job? = null
    private var activeCallback: Callback? = null
    private var latestTranscript: String = ""

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        if (listener == null) return
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            runCatching { listener.error(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) }
            return
        }

        transcriptJob?.cancel()
        activeCallback = listener
        latestTranscript = ""

        (applicationContext as? MadhumangalApplication)
            ?.voiceAssistantManager
            ?.activateAssistantMode(speakPrompt = false)

        runCatching {
            listener.readyForSpeech(Bundle())
            listener.beginningOfSpeech()
        }

        transcriptJob = serviceScope.launch {
            AudioRecordingState.liveTranscript.collectLatest { partial ->
                val trimmed = partial.trim()
                if (trimmed.isNotEmpty() && trimmed != latestTranscript) {
                    latestTranscript = trimmed
                    runCatching { listener.partialResults(buildResultsBundle(trimmed)) }
                }
            }
        }
    }

    override fun onStopListening(listener: Callback?) {
        transcriptJob?.cancel()
        transcriptJob = null
        val target = listener ?: activeCallback ?: return
        runCatching { target.endOfSpeech() }
        val finalText = latestTranscript.trim()
        if (finalText.isNotEmpty()) {
            runCatching { target.results(buildResultsBundle(finalText)) }
        } else {
            runCatching { target.error(SpeechRecognizer.ERROR_NO_MATCH) }
        }
        activeCallback = null
    }

    override fun onCancel(listener: Callback?) {
        transcriptJob?.cancel()
        transcriptJob = null
        activeCallback = null
        latestTranscript = ""
    }

    override fun onDestroy() {
        transcriptJob?.cancel()
        serviceScope.cancel()
        activeCallback = null
        super.onDestroy()
    }

    private fun buildResultsBundle(text: String): Bundle = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
    }
}
