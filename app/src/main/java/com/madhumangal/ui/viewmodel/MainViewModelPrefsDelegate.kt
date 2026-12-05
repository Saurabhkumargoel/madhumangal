package com.madhumangal.ui.viewmodel

import com.madhumangal.MadhumangalApplication
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.SttCapability
import com.madhumangal.data.UserPreferences
import com.madhumangal.util.AppConstants
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class MainViewModelPrefsDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val prefsRepo: PreferencesRepository,
    private val userPreferences: StateFlow<UserPreferences>,
    private val onRefreshStorageAndSync: () -> Unit
) {

    fun updateBotCustomActions(actionsJson: String) = launchPref { prefsRepo.updateBotCustomActions(actionsJson) }
    fun updateLastSeenVersionCode(versionCode: Int) = launchPref { prefsRepo.updateLastSeenVersionCode(versionCode) }
    fun applyImportedPreferences(prefs: UserPreferences) = launchPref { prefsRepo.applyImportedPreferences(prefs) }
    fun updateBotInterruptionNoiseGateDb(db: Int) = launchPref { prefsRepo.updateBotInterruptionNoiseGateDb(db) }
    fun updateLogGroupingGapMinutes(minutes: Int) = launchPref { prefsRepo.updateLogGroupingGapMinutes(minutes) }
    fun updateLogFilesPerPage(perPage: Int) = launchPref { prefsRepo.updateLogFilesPerPage(perPage) }
    fun updateInverseRecordingsSort(enabled: Boolean) = launchPref { prefsRepo.updateInverseRecordingsSort(enabled) }
    fun updateBufferLength(seconds: Int) = launchPref { prefsRepo.updateBufferLength(seconds) }
    fun updateOverlap(seconds: Int) = launchPref { prefsRepo.updateOverlap(seconds) }
    fun updateSampleRate(sampleRate: Int) = launchPref { prefsRepo.updateSampleRate(sampleRate) }

    fun updateLiveTranscribe(enabled: Boolean) {
        scope.launch {
            prefsRepo.updateLiveTranscribe(enabled)
            val currentPrefs = prefsRepo.userPreferencesFlow.first()
            val currentModel = UserPreferences.AVAILABLE_STT_MODELS.find { it.id == currentPrefs.selectedSttModel }
            if (enabled && currentModel?.capability == SttCapability.FILE_ONLY) {
                prefsRepo.updateSttModel(UserPreferences.STT_MODEL_VOSK_HINDI)
                AppLogger.i("SETTINGS", "Live mode enabled: auto-switched STT model to Vosk Hindi (Offline)")
            } else if (!enabled && currentModel?.capability == SttCapability.LIVE_ONLY) {
                prefsRepo.updateSttModel(UserPreferences.STT_MODEL_VOSK_HINDI)
                AppLogger.i("SETTINGS", "File mode enabled: auto-switched STT model to Vosk Hindi (Offline)")
            }
        }
    }

    fun updateSkipSilence(enabled: Boolean) = launchPref { prefsRepo.updateSkipSilence(enabled) }
    fun updateAutoDelete(autoDelete: Boolean) = launchPref { prefsRepo.updateAutoDeleteAudio(autoDelete) }
    fun updateLanguage(language: String) = launchPref { prefsRepo.updateLanguage(language) }
    fun updateSttModel(modelId: String) = launchPref { prefsRepo.updateSttModel(modelId) }
    fun updateAiModel(modelId: String) = launchPref { prefsRepo.updateAiModel(modelId) }
    fun updateCloudApiKey(apiKey: String) = launchPref { prefsRepo.updateCloudApiKey(apiKey) }
    fun updateAudioFolderPath(path: String) = launchPref { prefsRepo.updateAudioFolderPath(path) }
    fun updateTranscriptionFolderPath(path: String) = launchPref { prefsRepo.updateTranscriptionFolderPath(path) }
    fun updateNotesFolderPath(path: String) = launchPref { prefsRepo.updateNotesFolderPath(path) }
    fun updateLogsFolderPath(path: String) = launchPref { prefsRepo.updateLogsFolderPath(path) }

    fun updateBaseFolderPath(path: String) {
        scope.launch {
            prefsRepo.updateBaseFolderPath(path)
            onRefreshStorageAndSync()
        }
    }

    fun resetStoragePathsToDefault() {
        scope.launch {
            prefsRepo.updateBaseFolderPath("")
            prefsRepo.updateLastExportSourcePath("")
            prefsRepo.updateAudioFolderPath("")
            prefsRepo.updateTranscriptionFolderPath("")
            prefsRepo.updateNotesFolderPath("")
            prefsRepo.updateLogsFolderPath("")
            onRefreshStorageAndSync()
        }
    }

    fun updateSettingsMode(mode: SettingsMode) = launchPref { prefsRepo.updateSettingsMode(mode) }
    fun updateHasCompletedOnboarding(completed: Boolean) = launchPref { prefsRepo.updateHasCompletedOnboarding(completed) }
    fun updateSelectedCalendarApp(appName: String) = launchPref { prefsRepo.updateSelectedCalendarApp(appName) }
    fun updateDevAdvancedVisibleSettings(settings: Set<String>) = launchPref { prefsRepo.updateDevAdvancedVisibleSettings(settings) }
    fun toggleDevAdvancedVisibleSetting(key: String, enable: Boolean) = launchPref { prefsRepo.toggleDevAdvancedVisibleSetting(key, enable) }
    fun updateHomeTheme(theme: String) = launchPref { prefsRepo.updateHomeTheme(theme) }
    fun updateDevSettingTierOverride(key: String, tier: String) = launchPref { prefsRepo.updateDevSettingTierOverride(key, tier) }

    fun updateLogFileExtension(ext: String) {
        scope.launch {
            prefsRepo.updateLogFileExtension(ext)
            AppLogger.setLogFileExtension(ext)
        }
    }

    fun updateHuggingFaceToken(token: String) = launchPref { prefsRepo.updateHuggingFaceToken(token) }
    fun updateRecorderLayoutMode(mode: String) = launchPref { prefsRepo.updateRecorderLayoutMode(mode) }
    fun updateDefaultAbortSelection(selection: String) = launchPref { prefsRepo.updateDefaultAbortSelection(selection) }
    fun updateShowLogsTab(show: Boolean) = launchPref { prefsRepo.updateShowLogsTab(show) }
    fun updateShowAiTab(show: Boolean) = launchPref { prefsRepo.updateShowAiTab(show) }
    fun updateHomeTab(homeTab: String) = launchPref { prefsRepo.updateHomeTab(homeTab) }
    fun updateShowDashboardTab(show: Boolean) = launchPref { prefsRepo.updateShowDashboardTab(show) }
    fun updateShowRecorderTab(show: Boolean) = launchPref { prefsRepo.updateShowRecorderTab(show) }
    fun updateShowMediaTab(show: Boolean) = launchPref { prefsRepo.updateShowMediaTab(show) }
    fun updateShowAssistantTab(show: Boolean) = launchPref { prefsRepo.updateShowAssistantTab(show) }
    fun updateTabOrder(tabOrder: String) = launchPref { prefsRepo.updateTabOrder(tabOrder) }
    fun updateCustomBotName(name: String) = launchPref { prefsRepo.updateCustomBotName(name) }
    fun addCustomWakeAlias(alias: String) = launchPref { prefsRepo.addCustomWakeAlias(alias) }
    fun removeCustomWakeAlias(alias: String) = launchPref { prefsRepo.removeCustomWakeAlias(alias) }
    fun updateGoogleAccount(email: String, isSignedIn: Boolean) = launchPref { prefsRepo.updateGoogleAccount(email, isSignedIn) }
    fun updateOrbScale(multiplier: Float) = launchPref { prefsRepo.updateOrbScale(multiplier) }
    fun updateOrbOffset(x: Float, y: Float) = launchPref { prefsRepo.updateOrbOffset(x, y) }
    fun updateHomeCardLayout(scale: Float, unit: String, offsetX: Float, offsetY: Float) =
        launchPref { prefsRepo.updateHomeCardLayout(scale, unit, offsetX, offsetY) }
    fun updateMediaViewMode(mode: String) = launchPref { prefsRepo.updateMediaViewMode(mode) }
    fun updateOperatingMode(modeName: String) = launchPref { prefsRepo.updateOperatingMode(modeName) }
    fun updatePersonalizedModeEnabled(enabled: Boolean) = launchPref {
        prefsRepo.updatePersonalizedModeEnabled(enabled)
    }
    fun updateAutoStartOnBoot(enabled: Boolean) = launchPref {
        prefsRepo.updateAutoStartOnBoot(enabled)
    }
    fun updateLanEndpointUrl(url: String) = launchPref {
        prefsRepo.updateLanEndpointUrl(url)
    }
    fun updateLanModelName(model: String) = launchPref {
        prefsRepo.updateLanModelName(model)
    }
    fun updateLlmRouteOrder(order: String) = launchPref {
        prefsRepo.updateLlmRouteOrder(order)
    }
    fun updateLanAuthToken(token: String) = launchPref {
        prefsRepo.updateLanAuthToken(token)
    }
    fun loadLanAuthToken(onLoaded: (String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val token = prefsRepo.getLanAuthToken()
            withContext(Dispatchers.Main) { onLoaded(token) }
        }
    }
    fun triggerRecordBatchProcessNow() {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val entry = dagger.hilt.android.EntryPointAccessors.fromApplication(
                    app.applicationContext,
                    com.madhumangal.plugins.mode.ModeEngineEntryPoint::class.java
                )
                entry.backgroundDispatcher().processRecordBatchNow()
            }
        }
    }
    fun updateFontScale(scale: Float) = launchPref { prefsRepo.updateFontScale(scale) }
    fun updateFontMode(mode: String) = launchPref { prefsRepo.updateFontMode(mode) }
    fun updateCustomThemeJson(json: String) = launchPref { prefsRepo.updateCustomThemeJson(json) }
    fun updateAiLanguage(lang: String) = launchPref { prefsRepo.updateAiLanguage(lang) }
    fun updateTtsSpeed(speed: Float) = launchPref { prefsRepo.updateTtsSpeed(speed) }
    fun updateCustomAiModels(models: String) = launchPref { prefsRepo.updateCustomAiModels(models) }
    fun updateActiveTheme(themeKey: String) = launchPref { prefsRepo.updateActiveTheme(themeKey) }
    fun updateCustomSystemPrompt(prompt: String) = launchPref { prefsRepo.updateCustomSystemPrompt(prompt) }
    fun updateAppLanguage(lang: String) = launchPref { prefsRepo.updateAppLanguage(lang) }
    fun updateWebSearchEnabled(enabled: Boolean) = launchPref { prefsRepo.updateWebSearchEnabled(enabled) }

    fun updateLastExportSourcePath(path: String) {
        scope.launch {
            prefsRepo.updateLastExportSourcePath(path)
            onRefreshStorageAndSync()
        }
    }

    fun exportSelectedSettingsToJson(
        includeAudio: Boolean = true,
        includeStt: Boolean = true,
        includeAi: Boolean = true,
        includeAppearance: Boolean = true,
        includeStorage: Boolean = true
    ): String {
        val prefs = userPreferences.value
        val json = JSONObject().apply {
            put("version", 1)
            put("exportedAt", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("appVersion", AppConstants.APP_VERSION)
            if (includeAudio) {
                put("audioConfig", JSONObject().apply {
                    put("bufferLengthSeconds", prefs.bufferLengthSeconds)
                    put("overlapSeconds", prefs.overlapSeconds)
                    put("sampleRate", prefs.sampleRate)
                    put("liveTranscribe", prefs.liveTranscribe)
                    put("skipSilence", prefs.skipSilence)
                    put("autoDeleteAudio", prefs.autoDeleteAudio)
                })
            }
            if (includeStt) {
                put("sttConfig", JSONObject().apply {
                    put("selectedLanguage", prefs.selectedLanguage)
                    put("selectedSttModel", prefs.selectedSttModel)
                })
            }
            if (includeAi) {
                put("aiConfig", JSONObject().apply {
                    put("selectedAiModel", prefs.selectedAiModel)
                    put("aiLanguage", prefs.aiLanguage)
                    put("customSystemPrompt", prefs.customSystemPrompt)
                    put("isWebSearchEnabled", prefs.isWebSearchEnabled)
                    put("customAiModels", prefs.customAiModels)
                    put("ttsSpeed", prefs.ttsSpeed)
                })
            }
            if (includeAppearance) {
                put("appearanceConfig", JSONObject().apply {
                    put("appLanguage", prefs.appLanguage)
                    put("activeTheme", prefs.activeTheme)
                    put("customThemeJson", prefs.customThemeJson)
                    put("fontScale", prefs.fontScale)
                    put("fontMode", prefs.fontMode)
                    put("settingsMode", prefs.settingsMode.name)
                    put("recorderLayoutMode", prefs.recorderLayoutMode)
                    put("defaultAbortSelection", prefs.defaultAbortSelection)
                    put("showLogsTab", prefs.showLogsTab)
                    put("showAiTab", prefs.showAiTab)
                    put("homeTab", prefs.homeTab)
                    put("showDashboardTab", prefs.showDashboardTab)
                    put("showRecorderTab", prefs.showRecorderTab)
                    put("showMediaTab", prefs.showMediaTab)
                    put("showAssistantTab", prefs.showAssistantTab)
                })
            }
            if (includeStorage) {
                put("storageConfig", JSONObject().apply {
                    put("baseFolderPath", prefs.baseFolderPath)
                    put("audioFolderPath", prefs.audioFolderPath)
                    put("transcriptionFolderPath", prefs.transcriptionFolderPath)
                    put("notesFolderPath", prefs.notesFolderPath)
                    put("logsFolderPath", prefs.logsFolderPath)
                    put("logFileExtension", prefs.logFileExtension)
                    put("pinnedCategories", JSONArray(prefs.pinnedCategories))
                    put("customCategories", JSONArray(prefs.customCategories))
                })
            }
        }
        return json.toString(2)
    }

    fun saveSettingsToFile(jsonContent: String): File? = try {
        val dir = AppStorageManager.getNotesDirectory(app)
        val timeStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "madhumangal_settings_backup_$timeStr.json")
        file.writeText(jsonContent)
        AppLogger.i("BACKUP", "Saved settings backup to: ${file.absolutePath}")
        file
    } catch (e: Exception) {
        AppLogger.e("BACKUP", "Failed to save settings file", e)
        null
    }

    fun importSelectedSettingsFromJson(
        rawJsonStr: String,
        importAudio: Boolean,
        importStt: Boolean,
        importAi: Boolean,
        importAppearance: Boolean,
        importStorage: Boolean,
        onComplete: (Boolean, String) -> Unit
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                var cleanStr = rawJsonStr.trim()
                if (cleanStr.startsWith("```json")) {
                    cleanStr = cleanStr.removePrefix("```json").substringBeforeLast("```").trim()
                } else if (cleanStr.startsWith("```")) {
                    cleanStr = cleanStr.removePrefix("```").substringBeforeLast("```").trim()
                }
                cleanStr = cleanStr.lines().joinToString("\n") { line ->
                    if (line.contains("//")) line.substringBefore("//").trim() else line
                }.trim()

                if (cleanStr.isBlank() || cleanStr == "{}" || cleanStr == "[]") {
                    withContext(Dispatchers.Main) { onComplete(false, "JSON is empty. No settings imported.") }
                    return@launch
                }

                val json = JSONObject(cleanStr)
                if (importAudio) applyImportedAudio(json.optJSONObject("audioConfig") ?: json)
                if (importStt) applyImportedStt(json.optJSONObject("sttConfig") ?: json)
                if (importAi) applyImportedAi(json.optJSONObject("aiConfig") ?: json)
                if (importAppearance) applyImportedAppearance(json.optJSONObject("appearanceConfig") ?: json)
                if (importStorage) applyImportedStorage(json.optJSONObject("storageConfig") ?: json)

                withContext(Dispatchers.Main) { onComplete(true, "✅ Selected settings sections successfully imported!") }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onComplete(false, "Could not parse JSON settings: ${e.message}") }
            }
        }
    }

    fun resetAllPreferences(onComplete: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            prefsRepo.resetAllPreferences()
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    private suspend fun applyImportedAudio(obj: JSONObject) {
        if (obj.has("bufferLengthSeconds")) prefsRepo.updateBufferLength(obj.optInt("bufferLengthSeconds", 1800))
        if (obj.has("overlapSeconds")) prefsRepo.updateOverlap(obj.optInt("overlapSeconds", 10))
        if (obj.has("sampleRate")) prefsRepo.updateSampleRate(obj.optInt("sampleRate", 16000))
        if (obj.has("liveTranscribe")) prefsRepo.updateLiveTranscribe(obj.optBoolean("liveTranscribe", true))
        if (obj.has("skipSilence")) prefsRepo.updateSkipSilence(obj.optBoolean("skipSilence", true))
        if (obj.has("autoDeleteAudio")) prefsRepo.updateAutoDeleteAudio(obj.optBoolean("autoDeleteAudio", false))
    }

    private suspend fun applyImportedStt(obj: JSONObject) {
        if (obj.has("selectedLanguage")) prefsRepo.updateLanguage(obj.optString("selectedLanguage", "hi"))
        if (obj.has("selectedSttModel")) prefsRepo.updateSttModel(obj.optString("selectedSttModel", "vosk_hindi"))
    }

    private suspend fun applyImportedAi(obj: JSONObject) {
        if (obj.has("selectedAiModel")) prefsRepo.updateAiModel(obj.optString("selectedAiModel", "local_tiny"))
        if (obj.has("aiLanguage")) prefsRepo.updateAiLanguage(obj.optString("aiLanguage", "auto"))
        if (obj.has("customSystemPrompt")) prefsRepo.updateCustomSystemPrompt(obj.optString("customSystemPrompt", ""))
        if (obj.has("isWebSearchEnabled")) prefsRepo.updateWebSearchEnabled(obj.optBoolean("isWebSearchEnabled", true))
        if (obj.has("customAiModels")) prefsRepo.updateCustomAiModels(obj.optString("customAiModels", ""))
        if (obj.has("ttsSpeed")) prefsRepo.updateTtsSpeed(obj.optDouble("ttsSpeed", 1.0).toFloat())
        if (obj.has("huggingFaceToken")) prefsRepo.updateHuggingFaceToken(obj.optString("huggingFaceToken", ""))
    }

    private suspend fun applyImportedAppearance(obj: JSONObject) {
        if (obj.has("appLanguage")) prefsRepo.updateAppLanguage(obj.optString("appLanguage", "en"))
        if (obj.has("activeTheme")) prefsRepo.updateActiveTheme(obj.optString("activeTheme", "MIDNIGHT_BLUE"))
        if (obj.has("customThemeJson")) prefsRepo.updateCustomThemeJson(obj.optString("customThemeJson", ""))
        if (obj.has("fontScale")) prefsRepo.updateFontScale(obj.optDouble("fontScale", 1.0).toFloat())
        if (obj.has("fontMode")) prefsRepo.updateFontMode(obj.optString("fontMode", "DEFAULT"))
        if (obj.has("recorderLayoutMode")) prefsRepo.updateRecorderLayoutMode(obj.optString("recorderLayoutMode", "BOTH_TABS"))
        if (obj.has("defaultAbortSelection")) prefsRepo.updateDefaultAbortSelection(obj.optString("defaultAbortSelection", "ALL_FILES"))
        if (obj.has("showLogsTab")) prefsRepo.updateShowLogsTab(obj.optBoolean("showLogsTab", false))
        if (obj.has("showAiTab")) prefsRepo.updateShowAiTab(obj.optBoolean("showAiTab", true))
        if (obj.has("showDashboardTab")) prefsRepo.updateShowDashboardTab(obj.optBoolean("showDashboardTab", true))
        if (obj.has("showRecorderTab")) prefsRepo.updateShowRecorderTab(obj.optBoolean("showRecorderTab", true))
        if (obj.has("showMediaTab")) prefsRepo.updateShowMediaTab(obj.optBoolean("showMediaTab", true))
        if (obj.has("showAssistantTab")) prefsRepo.updateShowAssistantTab(obj.optBoolean("showAssistantTab", true))
        if (obj.has("homeTab")) prefsRepo.updateHomeTab(obj.optString("homeTab", "DUMB_ASSISTANT"))
        if (obj.has("settingsMode")) {
            val mode = runCatching { SettingsMode.valueOf(obj.optString("settingsMode", "SMART").uppercase(Locale.ROOT)) }
                .getOrDefault(SettingsMode.SMART)
            prefsRepo.updateSettingsMode(mode)
        }
    }

    private suspend fun applyImportedStorage(obj: JSONObject) {
        if (obj.has("baseFolderPath")) prefsRepo.updateBaseFolderPath(obj.optString("baseFolderPath", ""))
        if (obj.has("audioFolderPath")) prefsRepo.updateAudioFolderPath(obj.optString("audioFolderPath", ""))
        if (obj.has("transcriptionFolderPath")) prefsRepo.updateTranscriptionFolderPath(obj.optString("transcriptionFolderPath", ""))
        if (obj.has("notesFolderPath")) prefsRepo.updateNotesFolderPath(obj.optString("notesFolderPath", ""))
        if (obj.has("logsFolderPath")) prefsRepo.updateLogsFolderPath(obj.optString("logsFolderPath", ""))
        if (obj.has("logFileExtension")) prefsRepo.updateLogFileExtension(obj.optString("logFileExtension", "txt"))
        obj.optJSONArray("pinnedCategories")?.let { arr ->
            prefsRepo.updatePinnedCategories((0 until arr.length()).map { arr.getString(it) }.toSet())
        }
        obj.optJSONArray("customCategories")?.let { arr ->
            prefsRepo.updateCustomCategories((0 until arr.length()).map { arr.getString(it) }.toSet())
        }
    }

    private inline fun launchPref(crossinline block: suspend () -> Unit) {
        scope.launch { block() }
    }
}
