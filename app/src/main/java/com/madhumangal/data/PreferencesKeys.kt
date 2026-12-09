package com.madhumangal.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import org.json.JSONObject

internal object PreferencesKeys {
    val BUFFER_LENGTH_SECONDS = intPreferencesKey("buffer_length_seconds")
    val OVERLAP_SECONDS = intPreferencesKey("overlap_seconds")
    val SAMPLE_RATE = intPreferencesKey("sample_rate")
    val LIVE_TRANSCRIBE = booleanPreferencesKey("live_transcribe")
    val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
    val AUTO_DELETE_AUDIO = booleanPreferencesKey("auto_delete_audio")
    val SELECTED_LANGUAGE = stringPreferencesKey("selected_language")
    val SELECTED_STT_MODEL = stringPreferencesKey("selected_stt_model")
    val SELECTED_AI_MODEL = stringPreferencesKey("selected_ai_model")
    val CLOUD_API_KEY = stringPreferencesKey("cloud_api_key")
    val CLOUD_MODEL_NAME = stringPreferencesKey("cloud_model_name")
    val AUDIO_FOLDER_PATH = stringPreferencesKey("audio_folder_path")
    val TRANSCRIPTION_FOLDER_PATH = stringPreferencesKey("transcription_folder_path")
    val NOTES_FOLDER_PATH = stringPreferencesKey("notes_folder_path")
    val LOGS_FOLDER_PATH = stringPreferencesKey("logs_folder_path")
    val BASE_FOLDER_PATH = stringPreferencesKey("base_folder_path")
    val BASE_TREE_URI = stringPreferencesKey("base_tree_uri")
    val LAST_EXPORT_SOURCE_PATH = stringPreferencesKey("last_export_source_path")
    val ACTIVE_THEME = stringPreferencesKey("active_theme")
    val PINNED_CATEGORIES = stringSetPreferencesKey("pinned_categories")
    val CUSTOM_CATEGORIES = stringSetPreferencesKey("custom_categories")
    val DOWNLOADED_MODELS = stringSetPreferencesKey("downloaded_models")
    val SETTINGS_MODE = stringPreferencesKey("settings_mode")
    val APP_LANGUAGE = stringPreferencesKey("app_language")
    val IS_WEB_SEARCH_ENABLED = booleanPreferencesKey("is_web_search_enabled")
    val CUSTOM_SYSTEM_PROMPT = stringPreferencesKey("custom_system_prompt")
    val AI_LANGUAGE = stringPreferencesKey("ai_language")
    val LOG_FILE_EXTENSION = stringPreferencesKey("log_file_extension")
    val HUGGING_FACE_TOKEN = stringPreferencesKey("hugging_face_token")
    val RECORDER_LAYOUT_MODE = stringPreferencesKey("recorder_layout_mode")
    val DEFAULT_ABORT_SELECTION = stringPreferencesKey("default_abort_selection")
    val SHOW_LOGS_TAB = booleanPreferencesKey("show_logs_tab")
    val SHOW_AI_TAB = booleanPreferencesKey("show_ai_tab")
    val HOME_TAB = stringPreferencesKey("home_tab")
    val SHOW_DASHBOARD_TAB = booleanPreferencesKey("show_dashboard_tab")
    val SHOW_RECORDER_TAB = booleanPreferencesKey("show_recorder_tab")
    val SHOW_MEDIA_TAB = booleanPreferencesKey("show_media_tab")
    val SHOW_ASSISTANT_TAB = booleanPreferencesKey("show_assistant_tab")
    val TAB_ORDER = stringPreferencesKey("tab_order")
    val FONT_SCALE = floatPreferencesKey("font_scale")
    val FONT_MODE = stringPreferencesKey("font_mode")
    val CUSTOM_THEME_JSON = stringPreferencesKey("custom_theme_json")
    val CUSTOM_AI_MODELS = stringPreferencesKey("custom_ai_models")
    val TTS_SPEED = floatPreferencesKey("tts_speed")
    val SELECTED_TTS_VOICE = stringPreferencesKey("selected_tts_voice")
    val BOT_CUSTOM_ACTIONS = stringPreferencesKey("bot_custom_actions")
    val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
    val BOT_INTERRUPTION_NOISE_GATE_DB = intPreferencesKey("bot_interruption_noise_gate_db")
    val LOG_GROUPING_GAP_MINUTES = intPreferencesKey("log_grouping_gap_minutes")
    val LOG_FILES_PER_PAGE = intPreferencesKey("log_files_per_page")
    val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
    val SELECTED_CALENDAR_APP = stringPreferencesKey("selected_calendar_app")
    val DEV_ADVANCED_VISIBLE_SETTINGS = stringSetPreferencesKey("dev_advanced_visible_settings")
    val HOME_THEME = stringPreferencesKey("home_theme")
    val DEV_SETTING_TIER_OVERRIDES = stringPreferencesKey("dev_setting_tier_overrides")
    val INVERSE_RECORDINGS_SORT = booleanPreferencesKey("inverse_recordings_sort")
    val MEDIA_VIEW_MODE = stringPreferencesKey("media_view_mode")
    val CUSTOM_BOT_NAME = stringPreferencesKey("custom_bot_name")
    val CUSTOM_WAKE_ALIASES = stringSetPreferencesKey("custom_wake_aliases")
    val WAKE_GREETING_MODE = stringPreferencesKey("wake_greeting_mode")
    val CUSTOM_WAKE_GREETING = stringPreferencesKey("custom_wake_greeting")
    val GOOGLE_ACCOUNT_EMAIL = stringPreferencesKey("google_account_email")
    val IS_GOOGLE_SIGNED_IN = booleanPreferencesKey("is_google_signed_in")
    val ORB_SCALE_MULTIPLIER = floatPreferencesKey("orb_scale_multiplier")
    val ORB_OFFSET_X = floatPreferencesKey("orb_offset_x")
    val ORB_OFFSET_Y = floatPreferencesKey("orb_offset_y")
    val HOME_CARD_SCALE = floatPreferencesKey("home_card_scale")
    val HOME_CARD_UNIT = stringPreferencesKey("home_card_unit")
    val HOME_CARD_OFFSET_X = floatPreferencesKey("home_card_offset_x")
    val HOME_CARD_OFFSET_Y = floatPreferencesKey("home_card_offset_y")
    val APP_LOGO_STYLE = stringPreferencesKey("app_logo_style")
    val CUSTOM_APP_LOGO_URI = stringPreferencesKey("custom_app_logo_uri")
    val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
    val LAN_ENDPOINT_URL = stringPreferencesKey("lan_endpoint_url")
    val LAN_MODEL_NAME = stringPreferencesKey("lan_model_name")
    val LLM_ROUTE_ORDER = stringPreferencesKey("llm_route_order")
    val OPERATING_MODE = stringPreferencesKey("operating_mode")
    val IS_PERSONALIZED_MODE_ENABLED = booleanPreferencesKey("is_personalized_mode_enabled")
    val REGISTERED_REMINDER_TRIGGERS_JSON = stringPreferencesKey("registered_reminder_triggers_json")
    val CONFLICT_CONFIDENCE_FLOOR = floatPreferencesKey("conflict_confidence_floor")
    val QUIET_HOURS_START_HOUR = intPreferencesKey("quiet_hours_start_hour")
    val QUIET_HOURS_END_HOUR = intPreferencesKey("quiet_hours_end_hour")
    val HAS_PERSONALIZATION_BASELINE = booleanPreferencesKey("has_personalization_baseline")
    val BASELINE_NOISE_GATE_DB = intPreferencesKey("baseline_noise_gate_db")
    val BASELINE_CONFLICT_CONFIDENCE_FLOOR = floatPreferencesKey("baseline_conflict_confidence_floor")
    val BASELINE_TTS_SPEED = floatPreferencesKey("baseline_tts_speed")
    val BASELINE_PREFERRED_LANGUAGE = stringPreferencesKey("baseline_preferred_language")
    val BASELINE_QUIET_HOURS_START_HOUR = intPreferencesKey("baseline_quiet_hours_start_hour")
    val BASELINE_QUIET_HOURS_END_HOUR = intPreferencesKey("baseline_quiet_hours_end_hour")
    val DISABLED_PLUGIN_IDS = stringSetPreferencesKey("disabled_plugin_ids")
    val IDEA_CAPTURE_MODE = stringPreferencesKey("idea_capture_mode")
    val IDEA_STARTING_ENGINE = stringPreferencesKey("idea_starting_engine")
    val IDEA_TARGET_FOLDER = stringPreferencesKey("idea_target_folder")
    val IDEA_CREATION_GATE = stringPreferencesKey("idea_creation_gate")
    val IDEA_GIT_PRIVACY = stringPreferencesKey("idea_git_privacy")
    val PAIRED_PC_ID = stringPreferencesKey("paired_pc_id")
    val PAIRED_PC_NAME = stringPreferencesKey("paired_pc_name")
    val WHITELISTED_PC_IDS = stringSetPreferencesKey("whitelisted_pc_ids")
    val ALLOW_BACKGROUND_BOT_LISTENING = booleanPreferencesKey("allow_background_bot_listening")
    val MUTE_RECOGNIZER_BEEPS_AFTER_FIRST_START = booleanPreferencesKey("mute_recognizer_beeps_after_first_start")
    val AUTO_SPEAK_ENABLED = booleanPreferencesKey("auto_speak_enabled")
    val AUTO_SPEAK_ON_SCREEN_CAPTURE = booleanPreferencesKey("auto_speak_on_screen_capture")
    val SCREEN_CAPTURE_DEFAULT_MODE = stringPreferencesKey("screen_capture_default_mode")
    val CAPTURE_OVERLAY_CENTER_COLOR_HEX = stringPreferencesKey("capture_overlay_center_color_hex")
    val CAPTURE_OVERLAY_BORDER_COLOR_HEX = stringPreferencesKey("capture_overlay_border_color_hex")
    val CAPTURE_OVERLAY_OPACITY = floatPreferencesKey("capture_overlay_opacity")
    val ASK_CACHE_AUTO_ADD = booleanPreferencesKey("ask_cache_auto_add")
}

internal fun mapPreferencesToUserPreferences(
    preferences: Preferences,
    cloudApiKey: String,
    huggingFaceToken: String
): UserPreferences {
    val overridesJson = preferences[PreferencesKeys.DEV_SETTING_TIER_OVERRIDES] ?: "{}"
    val overridesMap = runCatching {
        val json = JSONObject(overridesJson)
        val map = mutableMapOf<String, String>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = json.getString(k)
        }
        map.toMap()
    }.getOrDefault(emptyMap())

    val resolvedCloudModel = GeminiApiService.normalizeModelName(
        preferences[PreferencesKeys.CLOUD_MODEL_NAME]
    )

    return UserPreferences(
        settingsMode = preferences[PreferencesKeys.SETTINGS_MODE]?.let {
            runCatching { SettingsMode.valueOf(it) }.getOrNull()
        } ?: SettingsMode.SMART,
        bufferLengthSeconds = preferences[PreferencesKeys.BUFFER_LENGTH_SECONDS] ?: 1800,
        overlapSeconds = preferences[PreferencesKeys.OVERLAP_SECONDS] ?: 10,
        sampleRate = preferences[PreferencesKeys.SAMPLE_RATE] ?: UserPreferences.QUALITY_TINIEST,
        liveTranscribe = preferences[PreferencesKeys.LIVE_TRANSCRIBE] ?: true,
        skipSilence = preferences[PreferencesKeys.SKIP_SILENCE] ?: true,
        autoDeleteAudio = preferences[PreferencesKeys.AUTO_DELETE_AUDIO] ?: false,
        selectedLanguage = preferences[PreferencesKeys.SELECTED_LANGUAGE] ?: "hi-IN",
        selectedSttModel = preferences[PreferencesKeys.SELECTED_STT_MODEL] ?: UserPreferences.STT_MODEL_GOOGLE_SPEECH,
        selectedAiModel = preferences[PreferencesKeys.SELECTED_AI_MODEL] ?: UserPreferences.AI_MODEL_LOCAL_TINY,
        cloudApiKey = cloudApiKey,
        cloudModelName = resolvedCloudModel,
        audioFolderPath = preferences[PreferencesKeys.AUDIO_FOLDER_PATH] ?: "",
        transcriptionFolderPath = preferences[PreferencesKeys.TRANSCRIPTION_FOLDER_PATH] ?: "",
        notesFolderPath = preferences[PreferencesKeys.NOTES_FOLDER_PATH] ?: "",
        logsFolderPath = preferences[PreferencesKeys.LOGS_FOLDER_PATH] ?: "",
        baseFolderPath = preferences[PreferencesKeys.BASE_FOLDER_PATH] ?: "",
        baseTreeUri = preferences[PreferencesKeys.BASE_TREE_URI] ?: "",
        lastExportSourcePath = preferences[PreferencesKeys.LAST_EXPORT_SOURCE_PATH] ?: "",
        activeTheme = preferences[PreferencesKeys.ACTIVE_THEME] ?: "MIDNIGHT_BLUE",
        appLanguage = preferences[PreferencesKeys.APP_LANGUAGE] ?: "en",
        isWebSearchEnabled = preferences[PreferencesKeys.IS_WEB_SEARCH_ENABLED] ?: true,
        customSystemPrompt = preferences[PreferencesKeys.CUSTOM_SYSTEM_PROMPT] ?: "",
        aiLanguage = preferences[PreferencesKeys.AI_LANGUAGE] ?: "hi",
        fontScale = preferences[PreferencesKeys.FONT_SCALE] ?: 1.0f,
        fontMode = preferences[PreferencesKeys.FONT_MODE] ?: "DEFAULT",
        customThemeJson = preferences[PreferencesKeys.CUSTOM_THEME_JSON] ?: "",
        customAiModels = preferences[PreferencesKeys.CUSTOM_AI_MODELS] ?: "",
        ttsSpeed = preferences[PreferencesKeys.TTS_SPEED] ?: 1.0f,
        selectedTtsVoice = preferences[PreferencesKeys.SELECTED_TTS_VOICE] ?: "",
        pinnedCategories = preferences[PreferencesKeys.PINNED_CATEGORIES] ?: setOf("Urgent", "Shopping"),
        customCategories = preferences[PreferencesKeys.CUSTOM_CATEGORIES] ?: emptySet(),
        downloadedModels = preferences[PreferencesKeys.DOWNLOADED_MODELS] ?: emptySet(),
        logFileExtension = preferences[PreferencesKeys.LOG_FILE_EXTENSION] ?: "txt",
        huggingFaceToken = huggingFaceToken,
        recorderLayoutMode = preferences[PreferencesKeys.RECORDER_LAYOUT_MODE] ?: "BOTH_TABS",
        defaultAbortSelection = preferences[PreferencesKeys.DEFAULT_ABORT_SELECTION] ?: "ALL_FILES",
        showLogsTab = preferences[PreferencesKeys.SHOW_LOGS_TAB] ?: false,
        showAiTab = preferences[PreferencesKeys.SHOW_AI_TAB] ?: true,
        homeTab = preferences[PreferencesKeys.HOME_TAB] ?: "DUMB_ASSISTANT",
        showDashboardTab = preferences[PreferencesKeys.SHOW_DASHBOARD_TAB] ?: true,
        showRecorderTab = preferences[PreferencesKeys.SHOW_RECORDER_TAB] ?: true,
        showMediaTab = preferences[PreferencesKeys.SHOW_MEDIA_TAB] ?: true,
        showAssistantTab = preferences[PreferencesKeys.SHOW_ASSISTANT_TAB] ?: true,
        tabOrder = preferences[PreferencesKeys.TAB_ORDER] ?: "DUMB_ASSISTANT,DASHBOARD,RECORDER,AI,MEDIA,LOGS,SETTINGS",
        botCustomActions = preferences[PreferencesKeys.BOT_CUSTOM_ACTIONS] ?: "[]",
        lastSeenVersionCode = preferences[PreferencesKeys.LAST_SEEN_VERSION_CODE] ?: 0,
        botInterruptionNoiseGateDb = preferences[PreferencesKeys.BOT_INTERRUPTION_NOISE_GATE_DB] ?: -20,
        logGroupingGapMinutes = preferences[PreferencesKeys.LOG_GROUPING_GAP_MINUTES] ?: 5,
        logFilesPerPage = preferences[PreferencesKeys.LOG_FILES_PER_PAGE] ?: 10,
        hasCompletedOnboarding = preferences[PreferencesKeys.HAS_COMPLETED_ONBOARDING] ?: false,
        selectedCalendarApp = preferences[PreferencesKeys.SELECTED_CALENDAR_APP] ?: UserPreferences.CALENDAR_APP_GOOGLE,
        devAdvancedVisibleSettings = preferences[PreferencesKeys.DEV_ADVANCED_VISIBLE_SETTINGS] ?: UserPreferences.DEFAULT_ADVANCED_VISIBLE_SETTINGS,
        homeTheme = preferences[PreferencesKeys.HOME_THEME] ?: UserPreferences.HOME_THEME_CHARCOAL,
        devSettingTierOverrides = overridesMap,
        inverseRecordingsSort = preferences[PreferencesKeys.INVERSE_RECORDINGS_SORT] ?: true,
        mediaViewMode = preferences[PreferencesKeys.MEDIA_VIEW_MODE] ?: "DETAILED",
        customBotName = preferences[PreferencesKeys.CUSTOM_BOT_NAME] ?: "Madhu",
        customWakeAliases = preferences[PreferencesKeys.CUSTOM_WAKE_ALIASES] ?: emptySet(),
        wakeGreetingMode = preferences[PreferencesKeys.WAKE_GREETING_MODE] ?: UserPreferences.GREETING_MODE_KAHIYE,
        customWakeGreeting = preferences[PreferencesKeys.CUSTOM_WAKE_GREETING] ?: "",
        googleAccountEmail = preferences[PreferencesKeys.GOOGLE_ACCOUNT_EMAIL] ?: "",
        isGoogleSignedIn = preferences[PreferencesKeys.IS_GOOGLE_SIGNED_IN] ?: false,
        orbScaleMultiplier = preferences[PreferencesKeys.ORB_SCALE_MULTIPLIER] ?: 2.5f,
        orbOffsetX = preferences[PreferencesKeys.ORB_OFFSET_X] ?: 0f,
        orbOffsetY = preferences[PreferencesKeys.ORB_OFFSET_Y] ?: 0f,
        homeCardScale = preferences[PreferencesKeys.HOME_CARD_SCALE] ?: 1.0f,
        homeCardUnit = preferences[PreferencesKeys.HOME_CARD_UNIT] ?: "PERCENT",
        homeCardOffsetX = preferences[PreferencesKeys.HOME_CARD_OFFSET_X] ?: 0f,
        homeCardOffsetY = preferences[PreferencesKeys.HOME_CARD_OFFSET_Y] ?: 0f,
        appLogoStyle = preferences[PreferencesKeys.APP_LOGO_STYLE] ?: "DEFAULT",
        customAppLogoUri = preferences[PreferencesKeys.CUSTOM_APP_LOGO_URI] ?: "",
        autoStartOnBoot = preferences[PreferencesKeys.AUTO_START_ON_BOOT] ?: false,
        lanEndpointUrl = preferences[PreferencesKeys.LAN_ENDPOINT_URL] ?: "",
        lanModelName = preferences[PreferencesKeys.LAN_MODEL_NAME]?.takeIf { it.isNotBlank() } ?: "qwen2.5:7b",
        llmRouteOrder = preferences[PreferencesKeys.LLM_ROUTE_ORDER]?.takeIf { it.isNotBlank() }
            ?: "LAN_PC,LOCAL_LLM,GEMINI_CLOUD",
        operatingMode = preferences[PreferencesKeys.OPERATING_MODE]?.takeIf { it.isNotBlank() } ?: "REPLY",
        isPersonalizedModeEnabled = preferences[PreferencesKeys.IS_PERSONALIZED_MODE_ENABLED] ?: false,
        registeredReminderTriggersJson = preferences[PreferencesKeys.REGISTERED_REMINDER_TRIGGERS_JSON]
            ?.takeIf { it.isNotBlank() } ?: "[]",
        conflictConfidenceFloor = (preferences[PreferencesKeys.CONFLICT_CONFIDENCE_FLOOR] ?: 0.80f)
            .coerceIn(0.75f, 0.95f),
        quietHoursStartHour = (preferences[PreferencesKeys.QUIET_HOURS_START_HOUR] ?: 23).coerceIn(20, 23),
        quietHoursEndHour = (preferences[PreferencesKeys.QUIET_HOURS_END_HOUR] ?: 7).coerceIn(5, 9),
        disabledPluginIds = preferences[PreferencesKeys.DISABLED_PLUGIN_IDS] ?: defaultDisabledPlugins(),
        ideaCaptureMode = preferences[PreferencesKeys.IDEA_CAPTURE_MODE]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.IDEA_CAPTURE_EXPLICIT,
        ideaStartingEngine = preferences[PreferencesKeys.IDEA_STARTING_ENGINE]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.IDEA_ENGINE_ANTIGRAVITY,
        ideaTargetFolder = preferences[PreferencesKeys.IDEA_TARGET_FOLDER]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.IDEA_FOLDER_IDEAS,
        ideaCreationGate = preferences[PreferencesKeys.IDEA_CREATION_GATE]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.IDEA_GATE_CONFIRM,
        ideaGitPrivacy = preferences[PreferencesKeys.IDEA_GIT_PRIVACY]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.IDEA_GIT_LOCAL_ONLY,
        pairedPcId = preferences[PreferencesKeys.PAIRED_PC_ID] ?: "",
        pairedPcName = preferences[PreferencesKeys.PAIRED_PC_NAME] ?: "",
        whitelistedPcIds = preferences[PreferencesKeys.WHITELISTED_PC_IDS] ?: emptySet(),
        allowBackgroundBotListening = preferences[PreferencesKeys.ALLOW_BACKGROUND_BOT_LISTENING] ?: true,
        muteRecognizerBeepsAfterFirstStart = preferences[PreferencesKeys.MUTE_RECOGNIZER_BEEPS_AFTER_FIRST_START] ?: false,
        autoSpeakEnabled = preferences[PreferencesKeys.AUTO_SPEAK_ENABLED] ?: true,
        autoSpeakOnScreenCapture = preferences[PreferencesKeys.AUTO_SPEAK_ON_SCREEN_CAPTURE] ?: false,
        screenCaptureDefaultMode = preferences[PreferencesKeys.SCREEN_CAPTURE_DEFAULT_MODE]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.SCREEN_CAPTURE_MODE_AUTO,
        captureOverlayCenterColorHex = preferences[PreferencesKeys.CAPTURE_OVERLAY_CENTER_COLOR_HEX]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.DEFAULT_CAPTURE_OVERLAY_COLOR_HEX,
        captureOverlayBorderColorHex = preferences[PreferencesKeys.CAPTURE_OVERLAY_BORDER_COLOR_HEX]
            ?.takeIf { it.isNotBlank() } ?: UserPreferences.DEFAULT_CAPTURE_BORDER_COLOR_HEX,
        captureOverlayOpacity = UserPreferences.normalizeCaptureOverlayOpacity(
            preferences[PreferencesKeys.CAPTURE_OVERLAY_OPACITY] ?: UserPreferences.DEFAULT_CAPTURE_OVERLAY_OPACITY
        ),
        askCacheAutoAdd = preferences[PreferencesKeys.ASK_CACHE_AUTO_ADD] ?: false
    )
}

internal fun defaultDisabledPlugins(): Set<String> =
    if (com.madhumangal.util.AppConstants.PRE_ENABLE_ALL_PLUGINS) {
        emptySet()
    } else {
        setOf(com.madhumangal.plugins.action.botbridge.BotBridgeActionPlugin.PLUGIN_ID)
    }

internal suspend fun migrateLegacyPreferencesAndSecrets(
    dataStore: DataStore<Preferences>,
    preferences: Preferences,
    vault: CredentialVault?,
    currentSecrets: Pair<String, String>,
    onSecretsUpdated: (Pair<String, String>) -> Unit
) {
    val legacyApiKey = preferences[PreferencesKeys.CLOUD_API_KEY]?.trim().orEmpty()
    val legacyHfToken = preferences[PreferencesKeys.HUGGING_FACE_TOKEN]?.trim().orEmpty()
    val storedCloudModel = preferences[PreferencesKeys.CLOUD_MODEL_NAME]
    val normalizedCloudModel = storedCloudModel?.let { GeminiApiService.normalizeModelName(it) }
    val needsModelMigration = storedCloudModel != null && storedCloudModel != normalizedCloudModel

    if (vault != null && (legacyApiKey.isNotEmpty() || legacyHfToken.isNotEmpty())) {
        var currentApi = currentSecrets.first
        var currentHf = currentSecrets.second
        if (legacyApiKey.isNotEmpty() && currentApi.isEmpty()) {
            vault.putSecret(SecretAliases.CLOUD_GEMINI_API_KEY, legacyApiKey)
            currentApi = legacyApiKey
        }
        if (legacyHfToken.isNotEmpty() && currentHf.isEmpty()) {
            vault.putSecret(SecretAliases.HUGGING_FACE_TOKEN, legacyHfToken)
            currentHf = legacyHfToken
        }
        onSecretsUpdated(currentApi to currentHf)
    }

    val removeSecrets = vault != null &&
        (preferences.contains(PreferencesKeys.CLOUD_API_KEY) || preferences.contains(PreferencesKeys.HUGGING_FACE_TOKEN))
    if (removeSecrets || needsModelMigration) {
        dataStore.edit { editable ->
            if (removeSecrets) {
                editable.remove(PreferencesKeys.CLOUD_API_KEY)
                editable.remove(PreferencesKeys.HUGGING_FACE_TOKEN)
            }
            if (needsModelMigration && normalizedCloudModel != null) {
                editable[PreferencesKeys.CLOUD_MODEL_NAME] = normalizedCloudModel
            }
        }
    }
}

internal fun writeUserPreferencesToMutablePrefs(
    preferences: androidx.datastore.preferences.core.MutablePreferences,
    p: UserPreferences
) {
    preferences[PreferencesKeys.SETTINGS_MODE] = p.settingsMode.name
    preferences[PreferencesKeys.BUFFER_LENGTH_SECONDS] = p.bufferLengthSeconds
    preferences[PreferencesKeys.OVERLAP_SECONDS] = p.overlapSeconds
    preferences[PreferencesKeys.SAMPLE_RATE] = p.sampleRate
    preferences[PreferencesKeys.LIVE_TRANSCRIBE] = p.liveTranscribe
    preferences[PreferencesKeys.SKIP_SILENCE] = p.skipSilence
    preferences[PreferencesKeys.AUTO_DELETE_AUDIO] = p.autoDeleteAudio
    preferences[PreferencesKeys.SELECTED_LANGUAGE] = p.selectedLanguage
    preferences[PreferencesKeys.SELECTED_STT_MODEL] = p.selectedSttModel
    preferences[PreferencesKeys.SELECTED_AI_MODEL] = p.selectedAiModel
    preferences[PreferencesKeys.CLOUD_MODEL_NAME] = GeminiApiService.normalizeModelName(p.cloudModelName)
    preferences[PreferencesKeys.AUDIO_FOLDER_PATH] = p.audioFolderPath
    preferences[PreferencesKeys.TRANSCRIPTION_FOLDER_PATH] = p.transcriptionFolderPath
    preferences[PreferencesKeys.NOTES_FOLDER_PATH] = p.notesFolderPath
    preferences[PreferencesKeys.LOGS_FOLDER_PATH] = p.logsFolderPath
    preferences[PreferencesKeys.BASE_FOLDER_PATH] = p.baseFolderPath
    preferences[PreferencesKeys.BASE_TREE_URI] = p.baseTreeUri
    preferences[PreferencesKeys.ACTIVE_THEME] = p.activeTheme
    preferences[PreferencesKeys.APP_LANGUAGE] = p.appLanguage
    preferences[PreferencesKeys.IS_WEB_SEARCH_ENABLED] = p.isWebSearchEnabled
    preferences[PreferencesKeys.CUSTOM_SYSTEM_PROMPT] = p.customSystemPrompt
    preferences[PreferencesKeys.AI_LANGUAGE] = p.aiLanguage
    preferences[PreferencesKeys.FONT_SCALE] = p.fontScale
    preferences[PreferencesKeys.FONT_MODE] = p.fontMode
    preferences[PreferencesKeys.CUSTOM_THEME_JSON] = p.customThemeJson
    preferences[PreferencesKeys.CUSTOM_AI_MODELS] = p.customAiModels
    preferences[PreferencesKeys.TTS_SPEED] = p.ttsSpeed
    preferences[PreferencesKeys.SELECTED_TTS_VOICE] = p.selectedTtsVoice
    preferences[PreferencesKeys.PINNED_CATEGORIES] = p.pinnedCategories
    preferences[PreferencesKeys.CUSTOM_CATEGORIES] = p.customCategories
    preferences[PreferencesKeys.LOG_FILE_EXTENSION] = p.logFileExtension
    preferences[PreferencesKeys.RECORDER_LAYOUT_MODE] = p.recorderLayoutMode
    preferences[PreferencesKeys.DEFAULT_ABORT_SELECTION] = p.defaultAbortSelection
    preferences[PreferencesKeys.SHOW_LOGS_TAB] = p.showLogsTab
    preferences[PreferencesKeys.SHOW_AI_TAB] = p.showAiTab
    preferences[PreferencesKeys.HOME_TAB] = p.homeTab
    preferences[PreferencesKeys.SHOW_DASHBOARD_TAB] = p.showDashboardTab
    preferences[PreferencesKeys.SHOW_RECORDER_TAB] = p.showRecorderTab
    preferences[PreferencesKeys.SHOW_MEDIA_TAB] = p.showMediaTab
    preferences[PreferencesKeys.SHOW_ASSISTANT_TAB] = p.showAssistantTab
    preferences[PreferencesKeys.TAB_ORDER] = p.tabOrder
    preferences[PreferencesKeys.BOT_CUSTOM_ACTIONS] = p.botCustomActions
    preferences[PreferencesKeys.BOT_INTERRUPTION_NOISE_GATE_DB] = p.botInterruptionNoiseGateDb
    preferences[PreferencesKeys.LOG_GROUPING_GAP_MINUTES] = p.logGroupingGapMinutes
    preferences[PreferencesKeys.LOG_FILES_PER_PAGE] = p.logFilesPerPage
    preferences[PreferencesKeys.HAS_COMPLETED_ONBOARDING] = p.hasCompletedOnboarding
    preferences[PreferencesKeys.SELECTED_CALENDAR_APP] = p.selectedCalendarApp
    preferences[PreferencesKeys.DEV_ADVANCED_VISIBLE_SETTINGS] = p.devAdvancedVisibleSettings
    preferences[PreferencesKeys.AUTO_START_ON_BOOT] = p.autoStartOnBoot
    preferences[PreferencesKeys.LAN_ENDPOINT_URL] = p.lanEndpointUrl
    preferences[PreferencesKeys.LAN_MODEL_NAME] = p.lanModelName.ifBlank { "qwen2.5:7b" }
    preferences[PreferencesKeys.LLM_ROUTE_ORDER] = p.llmRouteOrder.ifBlank { "LAN_PC,LOCAL_LLM,GEMINI_CLOUD" }
    preferences[PreferencesKeys.ALLOW_BACKGROUND_BOT_LISTENING] = p.allowBackgroundBotListening
    preferences[PreferencesKeys.MUTE_RECOGNIZER_BEEPS_AFTER_FIRST_START] = p.muteRecognizerBeepsAfterFirstStart
    preferences[PreferencesKeys.AUTO_SPEAK_ENABLED] = p.autoSpeakEnabled
    preferences[PreferencesKeys.AUTO_SPEAK_ON_SCREEN_CAPTURE] = p.autoSpeakOnScreenCapture
    preferences[PreferencesKeys.SCREEN_CAPTURE_DEFAULT_MODE] = p.screenCaptureDefaultMode
    preferences[PreferencesKeys.CAPTURE_OVERLAY_CENTER_COLOR_HEX] = p.captureOverlayCenterColorHex
    preferences[PreferencesKeys.CAPTURE_OVERLAY_BORDER_COLOR_HEX] = p.captureOverlayBorderColorHex
    preferences[PreferencesKeys.CAPTURE_OVERLAY_OPACITY] = UserPreferences.normalizeCaptureOverlayOpacity(p.captureOverlayOpacity)
    preferences[PreferencesKeys.ASK_CACHE_AUTO_ADD] = p.askCacheAutoAdd
}
