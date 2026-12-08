package com.madhumangal.ui.screens

import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences

enum class FirstLaunchStep(val index: Int) {
    SETUP(0)
}

data class FirstLaunchWizardState(
    val step: FirstLaunchStep = FirstLaunchStep.SETUP,
    val appLanguage: String = FirstLaunchWizardReducer.DEFAULT_APP_LANGUAGE,
    val botLanguage: String = FirstLaunchWizardReducer.DEFAULT_BOT_LANGUAGE,
    val assistantName: String = FirstLaunchWizardReducer.DEFAULT_ASSISTANT_NAME,
    val operatingMode: String = FirstLaunchWizardReducer.DEFAULT_OPERATING_MODE
)

data class FirstLaunchWizardCompletion(
    val appLanguage: String,
    val aiLanguage: String,
    val speechLanguage: String,
    val assistantName: String,
    val settingsMode: SettingsMode,
    val operatingMode: String,
    val selectedSttModel: String
)

/**
 * Pure state machine driving the clean single-screen first-launch setup.
 * Defaults to Google SpeechRecognizer, English app UI, Hindi bot voice,
 * and Smart Mode with zero Vosk download or telemetry prompts.
 */
object FirstLaunchWizardReducer {
    const val DEFAULT_ASSISTANT_NAME = "Madhu"
    const val DEFAULT_APP_LANGUAGE = "en"
    const val DEFAULT_BOT_LANGUAGE = "hi"
    const val DEFAULT_OPERATING_MODE = "REPLY"
    const val DEFAULT_STT_MODEL = UserPreferences.STT_MODEL_GOOGLE_SPEECH

    val SUPPORTED_APP_LANGUAGES = setOf("en", "hi")
    val SUPPORTED_BOT_LANGUAGES = setOf("hi", "en", "auto")
    val SUPPORTED_OPERATING_MODES = setOf("REPLY", "RECORD", "INTERRUPT")

    fun initial(initialIsHindi: Boolean = false): FirstLaunchWizardState =
        FirstLaunchWizardState(
            appLanguage = if (initialIsHindi) "hi" else DEFAULT_APP_LANGUAGE,
            botLanguage = DEFAULT_BOT_LANGUAGE
        )

    fun selectAppLanguage(state: FirstLaunchWizardState, lang: String): FirstLaunchWizardState {
        val normalized = lang.trim().lowercase().takeIf { it in SUPPORTED_APP_LANGUAGES } ?: DEFAULT_APP_LANGUAGE
        return state.copy(appLanguage = normalized)
    }

    fun selectBotLanguage(state: FirstLaunchWizardState, lang: String): FirstLaunchWizardState {
        val normalized = lang.trim().lowercase().takeIf { it in SUPPORTED_BOT_LANGUAGES } ?: DEFAULT_BOT_LANGUAGE
        return state.copy(botLanguage = normalized)
    }

    fun updateAssistantName(state: FirstLaunchWizardState, name: String): FirstLaunchWizardState =
        state.copy(assistantName = name)

    fun speechLanguageTag(botLanguage: String): String =
        if (botLanguage.equals("en", ignoreCase = true)) "en-IN" else "hi-IN"

    fun selectOperatingMode(state: FirstLaunchWizardState, mode: String): FirstLaunchWizardState {
        val normalized = mode.trim().uppercase().takeIf { it in SUPPORTED_OPERATING_MODES }
            ?: DEFAULT_OPERATING_MODE
        return state.copy(operatingMode = normalized)
    }

    fun buildCompletion(state: FirstLaunchWizardState): FirstLaunchWizardCompletion {
        val cleanName = state.assistantName.trim().ifBlank { DEFAULT_ASSISTANT_NAME }
        return FirstLaunchWizardCompletion(
            appLanguage = state.appLanguage,
            aiLanguage = state.botLanguage,
            speechLanguage = speechLanguageTag(state.botLanguage),
            assistantName = cleanName,
            settingsMode = SettingsMode.SMART,
            operatingMode = state.operatingMode,
            selectedSttModel = DEFAULT_STT_MODEL
        )
    }
}
