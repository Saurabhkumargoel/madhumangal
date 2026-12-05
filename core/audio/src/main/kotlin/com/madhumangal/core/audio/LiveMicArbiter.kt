package com.madhumangal.core.audio

/**
 * Result of hardware microphone arbitration between external Android [SpeechRecognizer]
 * and in-process [android.media.AudioRecord] capture.
 */
data class LiveMicDecision(
    val shouldCaptureAudioRecord: Boolean,
    val useExternalSpeechRecognizer: Boolean,
    val activeEngineId: String,
    val engineBadgeLabel: String
)

/**
 * Pure-Kotlin hardware mic arbiter preventing Android 10–14+ concurrent microphone
 * silence contention between [android.media.AudioRecord] and Google [android.speech.SpeechRecognizer].
 */
object LiveMicArbiter {

    const val ENGINE_GOOGLE_SPEECH = "google_speech"
    const val ENGINE_VOSK_PREFIX = "vosk"

    fun resolve(
        selectedSttModel: String,
        liveTranscribeEnabled: Boolean,
        operatingMode: String = "REPLY"
    ): LiveMicDecision {
        val normalizedModel = selectedSttModel.trim().ifBlank { ENGINE_GOOGLE_SPEECH }
        val isExternalGoogle = normalizedModel.equals(ENGINE_GOOGLE_SPEECH, ignoreCase = true)

        if (!liveTranscribeEnabled) {
            return LiveMicDecision(
                shouldCaptureAudioRecord = true,
                useExternalSpeechRecognizer = false,
                activeEngineId = normalizedModel,
                engineBadgeLabel = if (isExternalGoogle) "Audio Archival" else "Offline • Archival"
            )
        }

        if (isExternalGoogle) {
            return LiveMicDecision(
                shouldCaptureAudioRecord = false,
                useExternalSpeechRecognizer = true,
                activeEngineId = ENGINE_GOOGLE_SPEECH,
                engineBadgeLabel = "Google Voice • Live"
            )
        }

        val badge = when {
            normalizedModel.startsWith(ENGINE_VOSK_PREFIX, ignoreCase = true) -> "Vosk Offline • Live"
            operatingMode.equals("RECORD", ignoreCase = true) -> "Offline • Record"
            else -> "$normalizedModel • Live"
        }
        return LiveMicDecision(
            shouldCaptureAudioRecord = true,
            useExternalSpeechRecognizer = false,
            activeEngineId = normalizedModel,
            engineBadgeLabel = badge
        )
    }
}
