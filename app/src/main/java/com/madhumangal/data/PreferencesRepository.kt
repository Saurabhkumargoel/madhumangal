package com.madhumangal.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

class PreferencesRepository(
    private val context: Context,
    private val credentialVault: CredentialVault? = null
) {

    private val _secretsFlow = MutableStateFlow("" to "")

    @Volatile
    private var secretsLoaded = false

    val userPreferencesFlow: Flow<UserPreferences> = combine(
        context.dataStore.data
            .onStart { ensureSecretsLoaded() }
            .onEach { migrateLegacyDataStoreEntries(it) },
        _secretsFlow
    ) { preferences, secrets ->
        val apiKey = if (credentialVault != null) {
            secrets.first
        } else {
            preferences[PreferencesKeys.CLOUD_API_KEY].orEmpty()
        }
        val hfToken = if (credentialVault != null) {
            secrets.second
        } else {
            preferences[PreferencesKeys.HUGGING_FACE_TOKEN].orEmpty()
        }
        mapPreferencesToUserPreferences(preferences, apiKey, hfToken)
    }

    private suspend fun ensureSecretsLoaded() {
        if (secretsLoaded || credentialVault == null) return
        val apiKey = credentialVault.getSecret(SecretAliases.CLOUD_GEMINI_API_KEY).getOrNull().orEmpty()
        val hfToken = credentialVault.getSecret(SecretAliases.HUGGING_FACE_TOKEN).getOrNull().orEmpty()
        _secretsFlow.value = apiKey to hfToken
        secretsLoaded = true
    }

    private suspend fun migrateLegacyDataStoreEntries(preferences: Preferences) {
        val vault = credentialVault
        val legacyApiKey = preferences[PreferencesKeys.CLOUD_API_KEY]?.trim().orEmpty()
        val legacyHfToken = preferences[PreferencesKeys.HUGGING_FACE_TOKEN]?.trim().orEmpty()
        val storedCloudModel = preferences[PreferencesKeys.CLOUD_MODEL_NAME]
        val normalizedCloudModel = storedCloudModel?.let { GeminiApiService.normalizeModelName(it) }
        val needsModelMigration = storedCloudModel != null && storedCloudModel != normalizedCloudModel

        if (vault != null && (legacyApiKey.isNotEmpty() || legacyHfToken.isNotEmpty())) {
            var currentApi = _secretsFlow.value.first
            var currentHf = _secretsFlow.value.second
            if (legacyApiKey.isNotEmpty() && currentApi.isEmpty()) {
                vault.putSecret(SecretAliases.CLOUD_GEMINI_API_KEY, legacyApiKey)
                currentApi = legacyApiKey
            }
            if (legacyHfToken.isNotEmpty() && currentHf.isEmpty()) {
                vault.putSecret(SecretAliases.HUGGING_FACE_TOKEN, legacyHfToken)
                currentHf = legacyHfToken
            }
            _secretsFlow.value = currentApi to currentHf
        }

        val shouldRemoveSecretsFromDataStore =
            vault != null && (preferences.contains(PreferencesKeys.CLOUD_API_KEY) || preferences.contains(PreferencesKeys.HUGGING_FACE_TOKEN))
        if (shouldRemoveSecretsFromDataStore || needsModelMigration) {
            context.dataStore.edit { editable ->
                if (shouldRemoveSecretsFromDataStore) {
                    editable.remove(PreferencesKeys.CLOUD_API_KEY)
                    editable.remove(PreferencesKeys.HUGGING_FACE_TOKEN)
                }
                if (needsModelMigration && normalizedCloudModel != null) {
                    editable[PreferencesKeys.CLOUD_MODEL_NAME] = normalizedCloudModel
                }
            }
        }
    }

    private suspend fun <T> setKey(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }

    suspend fun updateBufferLength(seconds: Int) = setKey(PreferencesKeys.BUFFER_LENGTH_SECONDS, seconds)
    suspend fun updateOverlap(seconds: Int) = setKey(PreferencesKeys.OVERLAP_SECONDS, seconds)
    suspend fun updateSampleRate(sampleRate: Int) = setKey(PreferencesKeys.SAMPLE_RATE, sampleRate)
    suspend fun updateLiveTranscribe(enabled: Boolean) = setKey(PreferencesKeys.LIVE_TRANSCRIBE, enabled)
    suspend fun updateSkipSilence(enabled: Boolean) = setKey(PreferencesKeys.SKIP_SILENCE, enabled)
    suspend fun updateAutoDeleteAudio(autoDelete: Boolean) = setKey(PreferencesKeys.AUTO_DELETE_AUDIO, autoDelete)
    suspend fun updateLanguage(lang: String) = setKey(PreferencesKeys.SELECTED_LANGUAGE, lang)
    suspend fun updateSttModel(modelId: String) = setKey(PreferencesKeys.SELECTED_STT_MODEL, modelId)
    suspend fun updateAiModel(modelId: String) = setKey(PreferencesKeys.SELECTED_AI_MODEL, modelId)

    suspend fun updateCloudApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        val vault = credentialVault
        if (vault != null) {
            if (trimmed.isEmpty()) {
                vault.deleteSecret(SecretAliases.CLOUD_GEMINI_API_KEY)
            } else {
                vault.putSecret(SecretAliases.CLOUD_GEMINI_API_KEY, trimmed)
            }
            secretsLoaded = true
            _secretsFlow.value = trimmed to _secretsFlow.value.second
            context.dataStore.edit { it.remove(PreferencesKeys.CLOUD_API_KEY) }
        } else {
            setKey(PreferencesKeys.CLOUD_API_KEY, trimmed)
        }
    }

    suspend fun updateHuggingFaceToken(token: String) {
        val trimmed = token.trim()
        val vault = credentialVault
        if (vault != null) {
            if (trimmed.isEmpty()) {
                vault.deleteSecret(SecretAliases.HUGGING_FACE_TOKEN)
            } else {
                vault.putSecret(SecretAliases.HUGGING_FACE_TOKEN, trimmed)
            }
            secretsLoaded = true
            _secretsFlow.value = _secretsFlow.value.first to trimmed
            context.dataStore.edit { it.remove(PreferencesKeys.HUGGING_FACE_TOKEN) }
        } else {
            setKey(PreferencesKeys.HUGGING_FACE_TOKEN, trimmed)
        }
    }

    suspend fun updateAudioFolderPath(path: String) = setKey(PreferencesKeys.AUDIO_FOLDER_PATH, path.trim())
    suspend fun updateTranscriptionFolderPath(path: String) = setKey(PreferencesKeys.TRANSCRIPTION_FOLDER_PATH, path.trim())
    suspend fun updateNotesFolderPath(path: String) = setKey(PreferencesKeys.NOTES_FOLDER_PATH, path.trim())
    suspend fun updateLogsFolderPath(path: String) = setKey(PreferencesKeys.LOGS_FOLDER_PATH, path.trim())
    suspend fun updateBaseFolderPath(path: String) = setKey(PreferencesKeys.BASE_FOLDER_PATH, path.trim())
    suspend fun updateLastExportSourcePath(path: String) = setKey(PreferencesKeys.LAST_EXPORT_SOURCE_PATH, path.trim())
    suspend fun updateActiveTheme(theme: String) = setKey(PreferencesKeys.ACTIVE_THEME, theme)
    suspend fun updatePinnedCategories(pinned: Set<String>) = setKey(PreferencesKeys.PINNED_CATEGORIES, pinned)
    suspend fun updateCustomCategories(custom: Set<String>) = setKey(PreferencesKeys.CUSTOM_CATEGORIES, custom)

    suspend fun setModelDownloaded(modelId: String, isDownloaded: Boolean) {
        context.dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.DOWNLOADED_MODELS] ?: emptySet()
            preferences[PreferencesKeys.DOWNLOADED_MODELS] = if (isDownloaded) current + modelId else current - modelId
        }
    }

    suspend fun updateSettingsMode(mode: SettingsMode) = setKey(PreferencesKeys.SETTINGS_MODE, mode.name)
    suspend fun updateAppLanguage(lang: String) = setKey(PreferencesKeys.APP_LANGUAGE, lang)
    suspend fun updateCustomSystemPrompt(prompt: String) = setKey(PreferencesKeys.CUSTOM_SYSTEM_PROMPT, prompt)
    suspend fun updateWebSearchEnabled(enabled: Boolean) = setKey(PreferencesKeys.IS_WEB_SEARCH_ENABLED, enabled)
    suspend fun updateAiLanguage(lang: String) = setKey(PreferencesKeys.AI_LANGUAGE, lang)
    suspend fun updateFontScale(scale: Float) = setKey(PreferencesKeys.FONT_SCALE, scale)
    suspend fun updateFontMode(mode: String) = setKey(PreferencesKeys.FONT_MODE, mode)
    suspend fun updateCustomThemeJson(json: String) = setKey(PreferencesKeys.CUSTOM_THEME_JSON, json)
    suspend fun updateCustomAiModels(json: String) = setKey(PreferencesKeys.CUSTOM_AI_MODELS, json)
    suspend fun updateTtsSpeed(speed: Float) = setKey(PreferencesKeys.TTS_SPEED, speed)
    suspend fun updateLogFileExtension(ext: String) = setKey(PreferencesKeys.LOG_FILE_EXTENSION, ext)
    suspend fun updateRecorderLayoutMode(mode: String) = setKey(PreferencesKeys.RECORDER_LAYOUT_MODE, mode)
    suspend fun updateDefaultAbortSelection(selection: String) = setKey(PreferencesKeys.DEFAULT_ABORT_SELECTION, selection)
    suspend fun updateShowLogsTab(show: Boolean) = setKey(PreferencesKeys.SHOW_LOGS_TAB, show)
    suspend fun updateShowAiTab(show: Boolean) = setKey(PreferencesKeys.SHOW_AI_TAB, show)
    suspend fun updateHomeTab(homeTab: String) = setKey(PreferencesKeys.HOME_TAB, homeTab)
    suspend fun updateShowDashboardTab(show: Boolean) = setKey(PreferencesKeys.SHOW_DASHBOARD_TAB, show)
    suspend fun updateShowRecorderTab(show: Boolean) = setKey(PreferencesKeys.SHOW_RECORDER_TAB, show)
    suspend fun updateShowMediaTab(show: Boolean) = setKey(PreferencesKeys.SHOW_MEDIA_TAB, show)
    suspend fun updateShowAssistantTab(show: Boolean) = setKey(PreferencesKeys.SHOW_ASSISTANT_TAB, show)
    suspend fun updateTabOrder(tabOrder: String) = setKey(PreferencesKeys.TAB_ORDER, tabOrder)
    suspend fun updateBotCustomActions(actionsJson: String) = setKey(PreferencesKeys.BOT_CUSTOM_ACTIONS, actionsJson)
    suspend fun updateLastSeenVersionCode(versionCode: Int) = setKey(PreferencesKeys.LAST_SEEN_VERSION_CODE, versionCode)
    suspend fun updateHasCompletedOnboarding(completed: Boolean) = setKey(PreferencesKeys.HAS_COMPLETED_ONBOARDING, completed)
    suspend fun updateSelectedCalendarApp(calendarApp: String) = setKey(PreferencesKeys.SELECTED_CALENDAR_APP, calendarApp)
    suspend fun updateDevAdvancedVisibleSettings(settings: Set<String>) = setKey(PreferencesKeys.DEV_ADVANCED_VISIBLE_SETTINGS, settings)

    suspend fun toggleDevAdvancedVisibleSetting(settingKey: String, enable: Boolean) {
        context.dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.DEV_ADVANCED_VISIBLE_SETTINGS] ?: UserPreferences.DEFAULT_ADVANCED_VISIBLE_SETTINGS
            preferences[PreferencesKeys.DEV_ADVANCED_VISIBLE_SETTINGS] = if (enable) current + settingKey else current - settingKey
        }
    }

    suspend fun updateHomeTheme(theme: String) = setKey(PreferencesKeys.HOME_THEME, theme)

    suspend fun updateDevSettingTierOverride(settingKey: String, tier: String) {
        context.dataStore.edit { preferences ->
            val currentJson = preferences[PreferencesKeys.DEV_SETTING_TIER_OVERRIDES] ?: "{}"
            val json = runCatching { JSONObject(currentJson) }.getOrElse { JSONObject() }
            json.put(settingKey, tier)
            preferences[PreferencesKeys.DEV_SETTING_TIER_OVERRIDES] = json.toString()
        }
    }

    suspend fun updateBotInterruptionNoiseGateDb(db: Int) = setKey(PreferencesKeys.BOT_INTERRUPTION_NOISE_GATE_DB, db)
    suspend fun updateLogGroupingGapMinutes(minutes: Int) = setKey(PreferencesKeys.LOG_GROUPING_GAP_MINUTES, minutes)
    suspend fun updateLogFilesPerPage(perPage: Int) = setKey(PreferencesKeys.LOG_FILES_PER_PAGE, perPage)
    suspend fun updateInverseRecordingsSort(enabled: Boolean) = setKey(PreferencesKeys.INVERSE_RECORDINGS_SORT, enabled)
    suspend fun updateMediaViewMode(mode: String) = setKey(PreferencesKeys.MEDIA_VIEW_MODE, mode)
    suspend fun updateCustomBotName(name: String) = setKey(PreferencesKeys.CUSTOM_BOT_NAME, name)

    suspend fun addCustomWakeAlias(alias: String) {
        if (alias.isBlank()) return
        context.dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.CUSTOM_WAKE_ALIASES] ?: emptySet()
            preferences[PreferencesKeys.CUSTOM_WAKE_ALIASES] = current + alias.trim()
        }
    }

    suspend fun removeCustomWakeAlias(alias: String) {
        context.dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.CUSTOM_WAKE_ALIASES] ?: emptySet()
            preferences[PreferencesKeys.CUSTOM_WAKE_ALIASES] = current - alias
        }
    }

    suspend fun updateGoogleAccount(email: String, isSignedIn: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.GOOGLE_ACCOUNT_EMAIL] = email
            preferences[PreferencesKeys.IS_GOOGLE_SIGNED_IN] = isSignedIn
        }
    }

    suspend fun updateOrbScale(multiplier: Float) = setKey(PreferencesKeys.ORB_SCALE_MULTIPLIER, multiplier)

    suspend fun updateOrbOffset(x: Float, y: Float) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ORB_OFFSET_X] = x
            preferences[PreferencesKeys.ORB_OFFSET_Y] = y
        }
    }

    suspend fun updateHomeCardLayout(scale: Float, unit: String, offsetX: Float, offsetY: Float) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HOME_CARD_SCALE] = scale
            preferences[PreferencesKeys.HOME_CARD_UNIT] = unit
            preferences[PreferencesKeys.HOME_CARD_OFFSET_X] = offsetX
            preferences[PreferencesKeys.HOME_CARD_OFFSET_Y] = offsetY
        }
    }

    suspend fun updateAppLogoStyle(style: String, customUri: String = "") {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LOGO_STYLE] = style
            preferences[PreferencesKeys.CUSTOM_APP_LOGO_URI] = customUri
        }
    }

    suspend fun updateAutoStartOnBoot(enabled: Boolean) {
        setKey(PreferencesKeys.AUTO_START_ON_BOOT, enabled)
        syncBootPrefs(enabled)
    }

    suspend fun updateLanEndpointUrl(url: String) = setKey(PreferencesKeys.LAN_ENDPOINT_URL, url.trim())

    suspend fun updateLanModelName(model: String) =
        setKey(PreferencesKeys.LAN_MODEL_NAME, model.trim().ifBlank { "qwen2.5:7b" })

    suspend fun updateLlmRouteOrder(order: String) =
        setKey(PreferencesKeys.LLM_ROUTE_ORDER, order.trim().ifBlank { "LAN_PC,LOCAL_LLM,GEMINI_CLOUD" })

    suspend fun updateLanAuthToken(token: String) {
        val trimmed = token.trim()
        val vault = credentialVault ?: return
        if (trimmed.isEmpty()) {
            vault.deleteSecret(SecretAliases.LAN_PC_AUTH_TOKEN)
        } else {
            vault.putSecret(SecretAliases.LAN_PC_AUTH_TOKEN, trimmed)
        }
    }

    suspend fun getLanAuthToken(): String =
        credentialVault?.getSecret(SecretAliases.LAN_PC_AUTH_TOKEN)?.getOrNull().orEmpty()

    suspend fun updateOperatingMode(modeName: String) {
        val normalized = modeName.trim().uppercase()
            .takeIf { it == "INTERRUPT" || it == "REPLY" || it == "RECORD" } ?: "REPLY"
        setKey(PreferencesKeys.OPERATING_MODE, normalized)
    }

    suspend fun updatePersonalizedModeEnabled(enabled: Boolean) =
        setKey(PreferencesKeys.IS_PERSONALIZED_MODE_ENABLED, enabled)

    suspend fun togglePluginEnabled(pluginId: String, enabled: Boolean) {
        val cleanId = pluginId.trim()
        if (cleanId.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.DISABLED_PLUGIN_IDS] ?: emptySet()
            preferences[PreferencesKeys.DISABLED_PLUGIN_IDS] = if (enabled) current - cleanId else current + cleanId
        }
    }

    suspend fun updateRegisteredReminderTriggersJson(json: String) =
        setKey(PreferencesKeys.REGISTERED_REMINDER_TRIGGERS_JSON, json.ifBlank { "[]" })

    suspend fun updateConflictConfidenceFloor(floor: Float) =
        setKey(PreferencesKeys.CONFLICT_CONFIDENCE_FLOOR, floor.coerceIn(0.75f, 0.95f))

    suspend fun readPersonalizationSnapshot() =
        PersonalizationSnapshotDataStore.readSnapshot(context.dataStore)

    suspend fun applyAdaptedSnapshot(
        snapshot: com.madhumangal.core.pluginapi.automation.PersonalizationSettingsSnapshot
    ) = PersonalizationSnapshotDataStore.applyAdaptedSnapshot(context.dataStore, snapshot)

    suspend fun resetPersonalizationBaseline() =
        PersonalizationSnapshotDataStore.resetToBaseline(context.dataStore)

    private fun syncBootPrefs(enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(BOOT_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_START_ON_BOOT, enabled)
            .apply()
    }

    suspend fun applyImportedPreferences(p: UserPreferences) {
        if (p.cloudApiKey.isNotBlank()) updateCloudApiKey(p.cloudApiKey)
        if (p.huggingFaceToken.isNotBlank()) updateHuggingFaceToken(p.huggingFaceToken)

        context.dataStore.edit { preferences ->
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
        }
        syncBootPrefs(p.autoStartOnBoot)
    }

    suspend fun resetAllPreferences() {
        credentialVault?.let { vault ->
            vault.deleteSecret(SecretAliases.CLOUD_GEMINI_API_KEY)
            vault.deleteSecret(SecretAliases.HUGGING_FACE_TOKEN)
            vault.deleteSecret(SecretAliases.LAN_PC_AUTH_TOKEN)
        }
        _secretsFlow.value = "" to ""
        context.dataStore.edit { it.clear() }
        syncBootPrefs(false)
    }

    companion object {
        private const val BOOT_PREFS_NAME = "madhumangal_boot_prefs"
        private const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot"
    }
}
