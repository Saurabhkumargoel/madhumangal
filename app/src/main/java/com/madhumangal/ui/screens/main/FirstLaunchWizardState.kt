package com.madhumangal.ui.screens

import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.permissions.PermissionItemState
import com.madhumangal.ui.permissions.PermissionQuickState

enum class FirstLaunchStep(val index: Int) {
    PERMISSIONS(0),
    SETTINGS(1)
}

data class FirstLaunchWizardState(
    val step: FirstLaunchStep = FirstLaunchStep.PERMISSIONS,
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
 * Pure state machine driving the 2-page initial setup:
 * Step 1 (PERMISSIONS): hard-gates Continue & Skip until all compulsory permissions are granted.
 * Step 2 (SETTINGS): App Language (en), Bot Language (hi), Google SpeechRecognizer, Back & Finish.
 * Zero Vosk download or telemetry prompts. Optional permissions never block Continue or Skip.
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
            step = FirstLaunchStep.PERMISSIONS,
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

    fun hasAllCompulsoryPermissions(quickState: PermissionQuickState): Boolean =
        quickState.coreUngrantedCount == 0

    fun missingCompulsoryPermissions(quickState: PermissionQuickState): List<PermissionItemState> =
        quickState.coreItems.filter { !it.isGranted }

    fun canContinueToSettings(quickState: PermissionQuickState): Boolean =
        hasAllCompulsoryPermissions(quickState)

    fun canProceed(
        @Suppress("UNUSED_PARAMETER") state: FirstLaunchWizardState,
        quickState: PermissionQuickState
    ): Boolean = hasAllCompulsoryPermissions(quickState)

    fun canSkip(
        @Suppress("UNUSED_PARAMETER") state: FirstLaunchWizardState,
        quickState: PermissionQuickState
    ): Boolean = hasAllCompulsoryPermissions(quickState)

    fun goToSettings(
        state: FirstLaunchWizardState,
        quickState: PermissionQuickState
    ): FirstLaunchWizardState =
        if (hasAllCompulsoryPermissions(quickState)) {
            state.copy(step = FirstLaunchStep.SETTINGS)
        } else {
            state
        }

    fun goBackToPermissions(state: FirstLaunchWizardState): FirstLaunchWizardState =
        state.copy(step = FirstLaunchStep.PERMISSIONS)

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

    fun buildSkipCompletion(state: FirstLaunchWizardState): FirstLaunchWizardCompletion =
        buildCompletion(state)
}
