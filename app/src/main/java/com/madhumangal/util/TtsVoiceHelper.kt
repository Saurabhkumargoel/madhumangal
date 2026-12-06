package com.madhumangal.util

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * Shared helpers for applying persisted TTS voice selection and listing installed voices.
 */
object TtsVoiceHelper {

    /**
     * Applies [selectedVoiceName] via [TextToSpeech.setVoice] when available;
     * otherwise falls back to [fallbackLocale] or the device default locale.
     */
    fun applyVoice(
        tts: TextToSpeech?,
        selectedVoiceName: String,
        fallbackLocale: Locale
    ) {
        if (tts == null) return
        if (selectedVoiceName.isNotBlank()) {
            val matched = runCatching {
                tts.voices?.firstOrNull { it.name == selectedVoiceName }
            }.getOrNull()
            if (matched != null) {
                tts.voice = matched
                return
            }
        }
        val avail = tts.isLanguageAvailable(fallbackLocale)
        tts.language = if (avail >= TextToSpeech.LANG_AVAILABLE) fallbackLocale else Locale.getDefault()
    }

    /**
     * Returns installed TTS voices sorted by locale display name and voice name.
     */
    fun listInstalledVoices(tts: TextToSpeech?): List<Voice> {
        if (tts == null) return emptyList()
        return runCatching {
            tts.voices
                ?.sortedWith(compareBy({ it.locale.displayName }, { it.name }))
                ?: emptyList()
        }.getOrDefault(emptyList())
    }
}
