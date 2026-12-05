package com.madhumangal.plugins.stt.android

import android.speech.SpeechRecognizer

/**
 * Maps Android [SpeechRecognizer] error codes (including API 31-33 language pack errors)
 * to `(ERROR_CONSTANT, humanReadableDescription)` pairs for diagnostic logs and UI banners.
 */
internal object SpeechRecognizerErrorMapper {

    const val ERROR_TOO_MANY_REQUESTS = 10
    const val ERROR_SERVER_DISCONNECTED = 11
    const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
    const val ERROR_LANGUAGE_UNAVAILABLE = 13
    const val ERROR_CANNOT_CHECK_SUPPORT = 14
    const val ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS = 15

    fun map(error: Int): Pair<String, String> = when (error) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "ERROR_NETWORK_TIMEOUT" to "Network operation timed out"
        SpeechRecognizer.ERROR_NETWORK ->
            "ERROR_NETWORK" to "Network error or no internet connection"
        SpeechRecognizer.ERROR_AUDIO ->
            "ERROR_AUDIO" to "Audio recording error (microphone may be held by active AudioRecord)"
        SpeechRecognizer.ERROR_SERVER ->
            "ERROR_SERVER" to "Speech server returned an error"
        SpeechRecognizer.ERROR_CLIENT ->
            "ERROR_CLIENT" to "Client-side SpeechRecognizer error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "ERROR_SPEECH_TIMEOUT" to "No speech input detected before timeout"
        SpeechRecognizer.ERROR_NO_MATCH ->
            "ERROR_NO_MATCH" to "No recognition match in utterance slice"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
            "ERROR_RECOGNIZER_BUSY" to "Recognizer service busy (concurrent mic capture conflict)"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "ERROR_INSUFFICIENT_PERMISSIONS" to "Missing RECORD_AUDIO permission"
        ERROR_TOO_MANY_REQUESTS ->
            "ERROR_TOO_MANY_REQUESTS" to "Too many recognition requests from client"
        ERROR_SERVER_DISCONNECTED ->
            "ERROR_SERVER_DISCONNECTED" to "Recognition server disconnected"
        ERROR_LANGUAGE_NOT_SUPPORTED ->
            "ERROR_LANGUAGE_NOT_SUPPORTED" to "Requested recognition language is not supported"
        ERROR_LANGUAGE_UNAVAILABLE ->
            "ERROR_LANGUAGE_UNAVAILABLE" to "Offline language pack not downloaded for requested language"
        ERROR_CANNOT_CHECK_SUPPORT ->
            "ERROR_CANNOT_CHECK_SUPPORT" to "Recognizer does not support language availability checks"
        ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS ->
            "ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS" to "Cannot listen to model download events"
        else ->
            "ERROR_UNKNOWN_$error" to "Unrecognized SpeechRecognizer error code ($error)"
    }
}
