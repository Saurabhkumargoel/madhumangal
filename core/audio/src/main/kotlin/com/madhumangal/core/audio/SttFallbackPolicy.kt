package com.madhumangal.core.audio

/**
 * Explicit decision returned by [SttFallbackPolicy] when a live speech stream
 * yields no transcript or an offline file segment needs decoding.
 */
sealed class SttFallbackDecision {
    data class UseOfflineVoskFallback(val reason: String) : SttFallbackDecision()
    data class GoogleNoMatch(val diagnosticMessage: String) : SttFallbackDecision()
    data class DecodeWithSelectedEngine(val modelId: String) : SttFallbackDecision()
    data class MissingOfflineModel(val diagnosticMessage: String) : SttFallbackDecision()
}

/**
 * Pure-Kotlin fallback resolver ensuring `google_speech` never emits spurious
 * `"Vosk Hindi Small is not downloaded"` errors when Vosk is not installed.
 */
object SttFallbackPolicy {

    const val DEFAULT_GOOGLE_NO_MATCH_MESSAGE =
        "No speech recognized by Google Voice — check mic/internet or install offline Vosk in Settings"
    const val DEFAULT_VOSK_MISSING_MESSAGE =
        "Offline Vosk model not installed — download it in Settings or First-Start Wizard"

    fun resolve(
        selectedSttModel: String,
        hasAudioFile: Boolean,
        isVoskInstalled: Boolean,
        activeGoogleError: String? = null
    ): SttFallbackDecision {
        val model = selectedSttModel.trim()
        if (model.equals(LiveMicArbiter.ENGINE_GOOGLE_SPEECH, ignoreCase = true)) {
            return if (isVoskInstalled && hasAudioFile) {
                SttFallbackDecision.UseOfflineVoskFallback(
                    "Google live stream blank; decoding saved audio with installed offline Vosk"
                )
            } else {
                val diagnostic = activeGoogleError
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && !it.contains("Vosk", ignoreCase = true) }
                    ?: DEFAULT_GOOGLE_NO_MATCH_MESSAGE
                SttFallbackDecision.GoogleNoMatch(diagnostic)
            }
        }

        if (model.startsWith(LiveMicArbiter.ENGINE_VOSK_PREFIX, ignoreCase = true)) {
            return if (isVoskInstalled) {
                SttFallbackDecision.DecodeWithSelectedEngine(model)
            } else {
                SttFallbackDecision.MissingOfflineModel(DEFAULT_VOSK_MISSING_MESSAGE)
            }
        }

        return SttFallbackDecision.DecodeWithSelectedEngine(model)
    }
}
