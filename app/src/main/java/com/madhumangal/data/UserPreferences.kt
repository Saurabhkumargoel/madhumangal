package com.madhumangal.data

import android.content.Context
import com.madhumangal.ai.GeminiApiService

data class UserPreferences(
    val settingsMode: SettingsMode = SettingsMode.SMART,
    val bufferLengthSeconds: Int = 1800,
    val overlapSeconds: Int = 10,
    val sampleRate: Int = 8000,
    val liveTranscribe: Boolean = true,
    val skipSilence: Boolean = true,
    val autoDeleteAudio: Boolean = false,
    val selectedLanguage: String = "hi-IN",
    val selectedSttModel: String = STT_MODEL_GOOGLE_SPEECH,
    val selectedAiModel: String = AI_MODEL_LOCAL_TINY,
    val cloudApiKey: String = "",
    val cloudModelName: String = GeminiApiService.DEFAULT_FAST_MODEL,
    val audioFolderPath: String = "",
    val transcriptionFolderPath: String = "",
    val notesFolderPath: String = "",
    val logsFolderPath: String = "",
    val baseFolderPath: String = "",
    val baseTreeUri: String = "",
    val lastExportSourcePath: String = "",
    val activeTheme: String = "MIDNIGHT_BLUE",
    val appLanguage: String = "en",
    val isWebSearchEnabled: Boolean = true,
    val customSystemPrompt: String = "",
    val aiLanguage: String = "hi",
    val fontScale: Float = 1.0f,
    val fontMode: String = "DEFAULT",
    val customThemeJson: String = "",
    val customAiModels: String = "",
    val ttsSpeed: Float = 1.0f,
    val selectedTtsVoice: String = "",
    val pinnedCategories: Set<String> = setOf("Urgent", "Shopping"),
    val customCategories: Set<String> = emptySet(),
    val downloadedModels: Set<String> = emptySet(),
    val logFileExtension: String = "txt",
    val huggingFaceToken: String = "",
    val recorderLayoutMode: String = "BOTH_TABS",
    val defaultAbortSelection: String = "ALL_FILES",
    val showLogsTab: Boolean = false,
    val showAiTab: Boolean = true,
    val homeTab: String = "DUMB_ASSISTANT",
    val showDashboardTab: Boolean = true,
    val showRecorderTab: Boolean = true,
    val showMediaTab: Boolean = true,
    val showAssistantTab: Boolean = true,
    val tabOrder: String = "DUMB_ASSISTANT,DASHBOARD,RECORDER,AI,MEDIA,LOGS,SETTINGS",
    val botCustomActions: String = "[]",
    val lastSeenVersionCode: Int = 0,
    val botInterruptionNoiseGateDb: Int = -20,
    val logGroupingGapMinutes: Int = 5,
    val logFilesPerPage: Int = 10,
    val hasCompletedOnboarding: Boolean = false,
    val selectedCalendarApp: String = CALENDAR_APP_GOOGLE,
    val devAdvancedVisibleSettings: Set<String> = DEFAULT_ADVANCED_VISIBLE_SETTINGS,
    val homeTheme: String = HOME_THEME_CHARCOAL,
    val devSettingTierOverrides: Map<String, String> = emptyMap(),
    val inverseRecordingsSort: Boolean = true,
    val mediaViewMode: String = "DETAILED",
    val customBotName: String = "Madhu",
    val customWakeAliases: Set<String> = emptySet(),
    val wakeGreetingMode: String = GREETING_MODE_KAHIYE,
    val customWakeGreeting: String = "",
    val googleAccountEmail: String = "",
    val isGoogleSignedIn: Boolean = false,
    val orbScaleMultiplier: Float = 2.5f,
    val orbOffsetX: Float = 0f,
    val orbOffsetY: Float = 0f,
    val homeCardScale: Float = 1.0f,
    val homeCardUnit: String = "PERCENT",
    val homeCardOffsetX: Float = 0f,
    val homeCardOffsetY: Float = 0f,
    val appLogoStyle: String = "DEFAULT",
    val customAppLogoUri: String = "",
    val autoStartOnBoot: Boolean = false,
    val lanEndpointUrl: String = "",
    val lanModelName: String = "qwen2.5:7b",
    val llmRouteOrder: String = "LAN_PC,LOCAL_LLM,GEMINI_CLOUD",
    val operatingMode: String = "REPLY",
    val isPersonalizedModeEnabled: Boolean = false,
    val registeredReminderTriggersJson: String = "[]",
    val conflictConfidenceFloor: Float = 0.80f,
    val quietHoursStartHour: Int = 23,
    val quietHoursEndHour: Int = 7,
    val disabledPluginIds: Set<String> = emptySet(),
    val ideaCaptureMode: String = IDEA_CAPTURE_EXPLICIT,
    val ideaStartingEngine: String = IDEA_ENGINE_ANTIGRAVITY,
    val ideaTargetFolder: String = IDEA_FOLDER_IDEAS,
    val ideaCreationGate: String = IDEA_GATE_CONFIRM,
    val ideaGitPrivacy: String = IDEA_GIT_LOCAL_ONLY,
    val pairedPcId: String = "",
    val pairedPcName: String = "",
    val whitelistedPcIds: Set<String> = emptySet(),
    val allowBackgroundBotListening: Boolean = true,
    val muteRecognizerBeepsAfterFirstStart: Boolean = false,
    val autoSpeakEnabled: Boolean = true,
    val autoSpeakOnScreenCapture: Boolean = false,
    val screenCaptureDefaultMode: String = SCREEN_CAPTURE_MODE_AUTO,
    val captureOverlayCenterColorHex: String = DEFAULT_CAPTURE_OVERLAY_COLOR_HEX,
    val captureOverlayBorderColorHex: String = DEFAULT_CAPTURE_BORDER_COLOR_HEX,
    val captureOverlayOpacity: Float = DEFAULT_CAPTURE_OVERLAY_OPACITY,
    val askCacheAutoAdd: Boolean = false
) {
    val isDeveloperMode: Boolean get() = settingsMode == SettingsMode.DEVELOPER
    val hasDeveloperAccess: Boolean get() = isDeveloperMode || com.madhumangal.util.AppConstants.IS_DEV_FLAVOR
    val isAdvancedOrDev: Boolean get() = settingsMode == SettingsMode.ADVANCED || settingsMode == SettingsMode.DEVELOPER || hasDeveloperAccess

    fun getEffectiveTier(settingKey: String, defaultTier: String = "DEVELOPER"): String {
        devSettingTierOverrides[settingKey]?.let { return it }
        if (DEFAULT_SMART_VISIBLE_SETTINGS.contains(settingKey)) return "SMART"
        if (DEFAULT_ADVANCED_VISIBLE_SETTINGS.contains(settingKey) || devAdvancedVisibleSettings.contains(settingKey)) return "ADVANCED"
        return defaultTier
    }

    fun isSettingVisible(settingKey: String, defaultTier: String = "DEVELOPER"): Boolean {
        if (hasDeveloperAccess) return true
        val tier = getEffectiveTier(settingKey, defaultTier)
        return when (settingsMode) {
            SettingsMode.DEVELOPER -> true
            SettingsMode.ADVANCED -> tier == "SMART" || tier == "ADVANCED"
            SettingsMode.SMART -> tier == "SMART"
        }
    }

    fun isPowerUserFeatureVisible(settingKey: String, isCurrentlySelected: Boolean = false): Boolean {
        if (isCurrentlySelected || hasDeveloperAccess) return true
        return isSettingVisible(settingKey, defaultTier = "ADVANCED")
    }

    fun isAiModelVisible(modelId: String): Boolean = when {
        hasDeveloperAccess || modelId == selectedAiModel -> true
        settingsMode == SettingsMode.ADVANCED -> devSettingTierOverrides["ai_$modelId"] != "DEVELOPER"
        else -> modelId == AI_MODEL_LOCAL_TINY || devSettingTierOverrides["ai_$modelId"] == "SMART"
    }

    fun isSttModelVisible(modelId: String): Boolean = when {
        hasDeveloperAccess || modelId == selectedSttModel -> true
        settingsMode == SettingsMode.ADVANCED -> devSettingTierOverrides["stt_$modelId"] != "DEVELOPER"
        else -> modelId in setOf(STT_MODEL_GOOGLE_SPEECH, STT_MODEL_VOSK_HINDI) ||
            devSettingTierOverrides["stt_$modelId"] == "SMART"
    }

    fun isThemeVisible(themeId: String): Boolean = when {
        hasDeveloperAccess || themeId == activeTheme -> true
        settingsMode == SettingsMode.ADVANCED -> devSettingTierOverrides["theme_$themeId"] != "DEVELOPER"
        else -> themeId in setOf("GRADIENT_BLACK", "MATERIAL_YOU", "MIDNIGHT_BLUE", "LIGHT") ||
            devSettingTierOverrides["theme_$themeId"] == "SMART"
    }

    fun isCalendarAppVisible(calKey: String): Boolean = when {
        hasDeveloperAccess || calKey == selectedCalendarApp -> true
        settingsMode == SettingsMode.ADVANCED -> devSettingTierOverrides["cal_$calKey"] != "DEVELOPER"
        else -> devSettingTierOverrides["cal_$calKey"] == "SMART"
    }

    companion object {
        const val HOME_THEME_CHARCOAL = "CHARCOAL_OBSIDIAN"
        const val HOME_THEME_MIDNIGHT = "MIDNIGHT_BLUE"
        const val HOME_THEME_EMERALD = "EMERALD_STEALTH"
        const val HOME_THEME_CARBON = "CARBON_CYBER"

        const val SCREEN_CAPTURE_MODE_AUTO = "AUTO"
        const val SCREEN_CAPTURE_MODE_ACCESSIBILITY = "ACCESSIBILITY_ONLY"
        const val SCREEN_CAPTURE_MODE_MEDIA_PROJECTION = "MEDIA_PROJECTION_PIXEL"
        const val SCREEN_CAPTURE_MODE_SYSTEM_TREE = "SYSTEM_TREE"
        const val SCREEN_CAPTURE_MODE_PIXEL_OCR = "PIXEL_OCR"
        const val SCREEN_CAPTURE_MODE_HYBRID = "HYBRID"
        const val DEFAULT_CAPTURE_OVERLAY_COLOR_HEX = "#090D16"
        const val DEFAULT_CAPTURE_BORDER_COLOR_HEX = "#22C55E"
        const val DEFAULT_CAPTURE_OVERLAY_OPACITY = 0.32f
        const val MIN_CAPTURE_OVERLAY_OPACITY = 0.0f
        const val MAX_CAPTURE_OVERLAY_OPACITY = 0.85f

        fun normalizeScreenCaptureMode(mode: String): String = when (mode.trim().uppercase()) {
            SCREEN_CAPTURE_MODE_ACCESSIBILITY, SCREEN_CAPTURE_MODE_SYSTEM_TREE -> SCREEN_CAPTURE_MODE_ACCESSIBILITY
            SCREEN_CAPTURE_MODE_MEDIA_PROJECTION, SCREEN_CAPTURE_MODE_PIXEL_OCR -> SCREEN_CAPTURE_MODE_MEDIA_PROJECTION
            SCREEN_CAPTURE_MODE_AUTO, SCREEN_CAPTURE_MODE_HYBRID -> SCREEN_CAPTURE_MODE_AUTO
            else -> SCREEN_CAPTURE_MODE_AUTO
        }

        fun normalizeCaptureColorHex(colorHex: String, fallback: String = DEFAULT_CAPTURE_OVERLAY_COLOR_HEX): String =
            colorHex.trim().uppercase()
                .takeIf { Regex("^#[0-9A-F]{6}$").matches(it) }
                ?: fallback

        fun normalizeCaptureOverlayOpacity(opacity: Float): Float =
            opacity.coerceIn(MIN_CAPTURE_OVERLAY_OPACITY, MAX_CAPTURE_OVERLAY_OPACITY)

        const val CALENDAR_APP_GOOGLE = "GOOGLE_CALENDAR"
        const val CALENDAR_APP_SAMSUNG = "SAMSUNG_CALENDAR"
        const val CALENDAR_APP_DEFAULT = "SYSTEM_DEFAULT"

        const val GREETING_MODE_KAHIYE = "kahiye"
        const val GREETING_MODE_STANDARD = "standard"
        const val GREETING_MODE_CUSTOM = "custom"

        const val IDEA_CAPTURE_OFF = "OFF"
        const val IDEA_CAPTURE_EXPLICIT = "EXPLICIT_VOICE_ONLY"
        const val IDEA_CAPTURE_PASSIVE = "PASSIVE_AND_EXPLICIT"

        const val IDEA_ENGINE_ANTIGRAVITY = "ANTIGRAVITY_LAN"
        const val IDEA_ENGINE_LOCAL_LLM = "LOCAL_PC_LLM"
        const val IDEA_ENGINE_DRAFT_ONLY = "DRAFT_ONLY"

        const val IDEA_FOLDER_IDEAS = "madhu/ideas/"
        const val IDEA_FOLDER_PROMOTED = "madhu/"

        const val IDEA_GATE_CONFIRM = "CONFIRM_FIRST"
        const val IDEA_GATE_SCAFFOLD = "SCAFFOLD_ONLY"
        const val IDEA_GATE_AUTOPILOT = "FULL_AUTOPILOT"

        const val IDEA_GIT_LOCAL_ONLY = "LOCAL_GIT_ONLY"
        const val IDEA_GIT_PRIVATE_GITHUB = "PRIVATE_GITHUB_REPO"

        val DEFAULT_SMART_VISIBLE_SETTINGS: Set<String> = setOf(
            "sec_general",
            "sec_themes",
            "setting_app_language",
            "setting_font_mode",
            "theme_GRADIENT_BLACK",
            "theme_MIDNIGHT_BLUE",
            "theme_DARK",
            "theme_LIGHT",
            "stt_google_speech",
            "stt_vosk_hindi"
        )

        val DEFAULT_ADVANCED_VISIBLE_SETTINGS: Set<String> = setOf(
            "sec_general",
            "sec_audio_recording",
            "sec_speech_models",
            "sec_ai_lan",
            "sec_themes",
            "sec_backup_export",
            "sec_calendar_config",
            "sec_tabs",
            "theme_MATERIAL_YOU",
            "theme_GRADIENT_BLACK",
            "theme_LIGHT",
            "theme_DARK",
            "theme_SYSTEM",
            "theme_AMOLED_HIGH",
            "theme_AMOLED_BLACK",
            "theme_TELEGRAM",
            "theme_MIDNIGHT_BLUE",
            "theme_DRACULA",
            "theme_EMERALD_FOREST",
            "theme_CYBERPUNK",
            "theme_CUSTOM",
            "stt_google_speech",
            "stt_vosk_hindi",
            "stt_vosk_hindi_large",
            "stt_vosk_en_in",
            "stt_cloud_gemini",
            "ai_local_tiny",
            "ai_cloud_gemini",
            "cal_GOOGLE_CALENDAR",
            "cal_SAMSUNG_CALENDAR",
            "cal_SYSTEM_DEFAULT"
        )

        const val DEFAULT_SYSTEM_PROMPT = """You are an intelligent personal assistant and task extraction expert in Madhumangal.
Objectives:
1. Analyze spoken audio transcripts, notes, and user messages in Hindi, Hinglish, and English.
2. Group tasks into existing categories or dynamically create logical new category groups when relevant.
3. Extract nested attributes (varieties like green/yellow/red, sizes, quantities, specifications) as hierarchical child tasks.
4. Extract temporal deadlines (e.g., today, tomorrow, this evening, specific times).
5. For entities, produce clean, singular-language names without confusing bilingual duplicates.
6. Avoid emojis in task titles unless explicitly requested. Provide concise, direct, and actionable answers."""

        const val QUALITY_TINIEST = 8000
        const val QUALITY_SPEECH = 16000
        const val QUALITY_STANDARD = 22050
        const val QUALITY_HIGH = 44100

        const val STT_MODEL_GOOGLE_SPEECH = ModelCatalog.STT_MODEL_GOOGLE_SPEECH
        const val STT_MODEL_VOSK_HINDI = ModelCatalog.STT_MODEL_VOSK_HINDI
        const val STT_MODEL_VOSK_HINDI_LARGE = ModelCatalog.STT_MODEL_VOSK_HINDI_LARGE
        const val STT_MODEL_SHERPA_ONNX_HINDI = ModelCatalog.STT_MODEL_SHERPA_ONNX_HINDI
        const val STT_MODEL_VOSK_EN_IN = ModelCatalog.STT_MODEL_VOSK_EN_IN
        const val STT_MODEL_WHISPER_BASE = ModelCatalog.STT_MODEL_WHISPER_BASE
        const val STT_MODEL_WHISPER_LARGE = ModelCatalog.STT_MODEL_WHISPER_LARGE
        const val STT_MODEL_CLOUD_GEMINI = ModelCatalog.STT_MODEL_CLOUD_GEMINI
        const val STT_MODEL_WHISPER_TINY = ModelCatalog.STT_MODEL_WHISPER_TINY
        const val STT_MODEL_INDIC_CONFORMER = ModelCatalog.STT_MODEL_INDIC_CONFORMER

        const val AI_MODEL_LOCAL_TINY = ModelCatalog.AI_MODEL_LOCAL_TINY
        const val AI_MODEL_LOCAL_GEMMA_3_1B = ModelCatalog.AI_MODEL_LOCAL_GEMMA_3_1B
        const val AI_MODEL_LOCAL_GEMMA_3_4B = ModelCatalog.AI_MODEL_LOCAL_GEMMA_3_4B
        const val AI_MODEL_LOCAL_GEMMA_3_12B = ModelCatalog.AI_MODEL_LOCAL_GEMMA_3_12B
        const val AI_MODEL_LOCAL_GEMMA = ModelCatalog.AI_MODEL_LOCAL_GEMMA
        const val AI_MODEL_LOCAL_LLAMA = ModelCatalog.AI_MODEL_LOCAL_LLAMA
        const val AI_MODEL_CLOUD_GEMINI = ModelCatalog.AI_MODEL_CLOUD_GEMINI
        const val AI_MODEL_CLOUD_OPENAI = ModelCatalog.AI_MODEL_CLOUD_OPENAI

        val AVAILABLE_STT_MODELS: List<SttModelOption> get() = ModelCatalog.AVAILABLE_STT_MODELS
        val AVAILABLE_AI_MODELS: List<AiModelOption> get() = ModelCatalog.AVAILABLE_AI_MODELS

        fun validateModelSelection(
            prefs: UserPreferences,
            isRecognitionAvailable: Boolean,
            isModelDownloaded: (String) -> Boolean
        ): ModelValidationResult = ModelCatalog.validateModelSelection(
            prefs = prefs,
            isRecognitionAvailable = isRecognitionAvailable,
            isModelDownloaded = isModelDownloaded
        )

        fun getModelCapability(modelId: String): SttCapability = ModelCatalog.getModelCapability(modelId)

        fun isSttModelRequirementFulfilled(
            context: Context,
            modelId: String,
            cloudApiKey: String,
            downloadedModels: Set<String>
        ): Boolean = ModelCatalog.isSttModelRequirementFulfilled(
            context = context,
            modelId = modelId,
            cloudApiKey = cloudApiKey,
            downloadedModels = downloadedModels
        )

        fun isAiModelRequirementFulfilled(
            context: Context,
            modelId: String,
            cloudApiKey: String,
            downloadedModels: Set<String>
        ): Boolean = ModelCatalog.isAiModelRequirementFulfilled(
            context = context,
            modelId = modelId,
            cloudApiKey = cloudApiKey,
            downloadedModels = downloadedModels
        )
    }
}
