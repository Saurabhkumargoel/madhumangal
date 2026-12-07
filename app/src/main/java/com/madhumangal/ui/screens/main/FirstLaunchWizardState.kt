package com.madhumangal.ui.screens

import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences

enum class FirstLaunchStep(val index: Int) {
    LANGUAGE_AND_NAME(0),
    OFFLINE_MODEL(1),
    READY_AND_MODE(2),
    COMMUNITY_BHIKSHA(3)
}

data class FirstLaunchWizardState(
    val step: FirstLaunchStep = FirstLaunchStep.LANGUAGE_AND_NAME,
    val appLanguage: String = "en",
    val assistantName: String = FirstLaunchWizardReducer.DEFAULT_ASSISTANT_NAME,
    val useOfflineVosk: Boolean = false,
    val skippedOfflineDownload: Boolean = false,
    val operatingMode: String = FirstLaunchWizardReducer.DEFAULT_OPERATING_MODE,
    val shareCommunityPatterns: Boolean = false
)

data class FirstLaunchWizardCompletion(
    val appLanguage: String,
    val aiLanguage: String,
    val speechLanguage: String,
    val assistantName: String,
    val settingsMode: SettingsMode,
    val operatingMode: String,
    val selectedSttModel: String,
    val shareCommunityPatterns: Boolean = false
)

/**
 * Pure state machine driving the 3-step first-launch onboarding wizard.
 * Defaults fresh installs to Smart Mode (`SettingsMode.SMART`) and never
 * triggers Sherpa/diarization downloads during onboarding.
 */
object FirstLaunchWizardReducer {
    const val DEFAULT_ASSISTANT_NAME = "Madhumangal"
    const val DEFAULT_OPERATING_MODE = "REPLY"
    val SUPPORTED_LANGUAGES = setOf("hi", "en", "hinglish")
    val SUPPORTED_OPERATING_MODES = setOf("REPLY", "RECORD", "INTERRUPT")

    fun initial(initialIsHindi: Boolean = false): FirstLaunchWizardState =
        FirstLaunchWizardState(appLanguage = if (initialIsHindi) "hi" else "en")

    fun selectLanguage(state: FirstLaunchWizardState, lang: String): FirstLaunchWizardState {
        val normalized = lang.trim().lowercase().takeIf { it in SUPPORTED_LANGUAGES } ?: "en"
        return state.copy(appLanguage = normalized)
    }

    fun updateAssistantName(state: FirstLaunchWizardState, name: String): FirstLaunchWizardState =
        state.copy(assistantName = name)

    fun recommendedOfflineVoskModel(appLanguage: String): String =
        if (appLanguage.equals("en", ignoreCase = true)) {
            UserPreferences.STT_MODEL_VOSK_EN_IN
        } else {
            UserPreferences.STT_MODEL_VOSK_HINDI
        }

    fun speechLanguageTag(appLanguage: String): String =
        if (appLanguage.equals("en", ignoreCase = true)) "en-IN" else "hi-IN"

    fun markOfflineModelRequested(state: FirstLaunchWizardState): FirstLaunchWizardState =
        state.copy(useOfflineVosk = true, skippedOfflineDownload = false)

    fun skipOfflineModelAndAdvance(state: FirstLaunchWizardState): FirstLaunchWizardState =
        state.copy(
            step = FirstLaunchStep.READY_AND_MODE,
            useOfflineVosk = false,
            skippedOfflineDownload = true
        )

    fun selectOperatingMode(state: FirstLaunchWizardState, mode: String): FirstLaunchWizardState {
        val normalized = mode.trim().uppercase().takeIf { it in SUPPORTED_OPERATING_MODES }
            ?: DEFAULT_OPERATING_MODE
        return state.copy(operatingMode = normalized)
    }

    fun setShareCommunityPatterns(state: FirstLaunchWizardState, enabled: Boolean): FirstLaunchWizardState =
        state.copy(shareCommunityPatterns = enabled)

    fun goNext(state: FirstLaunchWizardState): FirstLaunchWizardState {
        val nextStep = when (state.step) {
            FirstLaunchStep.LANGUAGE_AND_NAME -> FirstLaunchStep.OFFLINE_MODEL
            FirstLaunchStep.OFFLINE_MODEL -> FirstLaunchStep.READY_AND_MODE
            FirstLaunchStep.READY_AND_MODE -> FirstLaunchStep.COMMUNITY_BHIKSHA
            FirstLaunchStep.COMMUNITY_BHIKSHA -> FirstLaunchStep.COMMUNITY_BHIKSHA
        }
        return state.copy(step = nextStep)
    }

    fun goBack(state: FirstLaunchWizardState): FirstLaunchWizardState {
        val prevStep = when (state.step) {
            FirstLaunchStep.LANGUAGE_AND_NAME -> FirstLaunchStep.LANGUAGE_AND_NAME
            FirstLaunchStep.OFFLINE_MODEL -> FirstLaunchStep.LANGUAGE_AND_NAME
            FirstLaunchStep.READY_AND_MODE -> FirstLaunchStep.OFFLINE_MODEL
            FirstLaunchStep.COMMUNITY_BHIKSHA -> FirstLaunchStep.READY_AND_MODE
        }
        return state.copy(step = prevStep)
    }

    fun buildCompletion(
        state: FirstLaunchWizardState,
        isOfflineModelReady: Boolean
    ): FirstLaunchWizardCompletion {
        val cleanName = state.assistantName.trim().ifBlank { DEFAULT_ASSISTANT_NAME }
        val shouldUseVosk = !state.skippedOfflineDownload && (state.useOfflineVosk || isOfflineModelReady)
        val sttModel = if (shouldUseVosk) {
            recommendedOfflineVoskModel(state.appLanguage)
        } else {
            UserPreferences.STT_MODEL_GOOGLE_SPEECH
        }
        val resolvedAppLanguage = if (state.appLanguage.equals("hinglish", ignoreCase = true)) {
            "en"
        } else {
            state.appLanguage
        }
        return FirstLaunchWizardCompletion(
            appLanguage = resolvedAppLanguage,
            aiLanguage = state.appLanguage,
            speechLanguage = speechLanguageTag(state.appLanguage),
            assistantName = cleanName,
            settingsMode = SettingsMode.SMART,
            operatingMode = state.operatingMode,
            selectedSttModel = sttModel,
            shareCommunityPatterns = state.shareCommunityPatterns
        )
    }
}
