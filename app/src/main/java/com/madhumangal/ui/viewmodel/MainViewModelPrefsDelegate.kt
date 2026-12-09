package com.madhumangal.ui.viewmodel

import com.madhumangal.MadhumangalApplication
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.SttCapability
import com.madhumangal.data.UserPreferences
import com.madhumangal.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class MainViewModelPrefsDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val prefsRepo: PreferencesRepository,
    private val userPreferences: StateFlow<UserPreferences>,
    private val onRefreshStorageAndSync: () -> Unit
) {

    fun updateBotCustomActions(actionsJson: String) = launchPref { prefsRepo.updateBotCustomActions(actionsJson) }
    fun updateLastSeenVersionCode(versionCode: Int) = launchPref { prefsRepo.updateLastSeenVersionCode(versionCode) }

    fun applyImportedPreferences(prefs: UserPreferences) {
        scope.launch {
            prefsRepo.applyImportedPreferences(prefs)
            AppLogger.syncWithPreferences(
                context = app,
                baseFolderPath = prefs.baseFolderPath,
                baseTreeUri = prefs.baseTreeUri,
                audioFolderPath = prefs.audioFolderPath,
                transcriptionFolderPath = prefs.transcriptionFolderPath,
                notesFolderPath = prefs.notesFolderPath,
                logsFolderPath = prefs.logsFolderPath,
                extension = prefs.logFileExtension
            )
            onRefreshStorageAndSync()
        }
    }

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

    fun updateLogsFolderPath(path: String) {
        scope.launch {
            prefsRepo.updateLogsFolderPath(path)
            AppLogger.reinitializeForStorageChange(app, path.ifBlank { null }, userPreferences.value.logFileExtension)
        }
    }

    fun updateBaseFolderPath(path: String) {
        scope.launch {
            prefsRepo.updateBaseFolderPath(path)
            if (path.isBlank()) prefsRepo.updateBaseTreeUri("")
            AppLogger.reinitializeForStorageChange(
                context = app,
                customLogsDir = userPreferences.value.logsFolderPath.ifBlank { null },
                extension = userPreferences.value.logFileExtension
            )
            onRefreshStorageAndSync()
        }
    }

    fun updateBaseStorageSelection(resolvedPath: String?, treeUri: String) {
        scope.launch {
            prefsRepo.updateBaseFolderPath(resolvedPath.orEmpty())
            prefsRepo.updateBaseTreeUri(treeUri)
            AppLogger.reinitializeForStorageChange(
                context = app,
                customLogsDir = userPreferences.value.logsFolderPath.ifBlank { null },
                extension = userPreferences.value.logFileExtension
            )
            onRefreshStorageAndSync()
        }
    }

    fun resetStoragePathsToDefault() {
        scope.launch {
            prefsRepo.updateBaseFolderPath("")
            prefsRepo.updateBaseTreeUri("")
            prefsRepo.updateLastExportSourcePath("")
            prefsRepo.updateAudioFolderPath("")
            prefsRepo.updateTranscriptionFolderPath("")
            prefsRepo.updateNotesFolderPath("")
            prefsRepo.updateLogsFolderPath("")
            AppLogger.reinitializeForStorageChange(app, null, userPreferences.value.logFileExtension)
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
    fun updateWakeGreetingMode(mode: String) = launchPref { prefsRepo.updateWakeGreetingMode(mode) }
    fun updateCustomWakeGreeting(greeting: String) = launchPref { prefsRepo.updateCustomWakeGreeting(greeting) }
    fun addCustomWakeAlias(alias: String) = launchPref { prefsRepo.addCustomWakeAlias(alias) }
    fun removeCustomWakeAlias(alias: String) = launchPref { prefsRepo.removeCustomWakeAlias(alias) }
    fun updateGoogleAccount(email: String, isSignedIn: Boolean) = launchPref { prefsRepo.updateGoogleAccount(email, isSignedIn) }
    fun updateOrbScale(multiplier: Float) = launchPref { prefsRepo.updateOrbScale(multiplier) }
    fun updateOrbOffset(x: Float, y: Float) = launchPref { prefsRepo.updateOrbOffset(x, y) }
    fun updateHomeCardLayout(scale: Float, unit: String, offsetX: Float, offsetY: Float) =
        launchPref { prefsRepo.updateHomeCardLayout(scale, unit, offsetX, offsetY) }
    fun updateMediaViewMode(mode: String) = launchPref { prefsRepo.updateMediaViewMode(mode) }
    fun updateAskCacheAutoAdd(enabled: Boolean) = launchPref { prefsRepo.updateAskCacheAutoAdd(enabled) }
    fun updateOperatingMode(modeName: String) = launchPref { prefsRepo.updateOperatingMode(modeName) }
    fun updateAllowBackgroundBotListening(allow: Boolean) = launchPref { prefsRepo.updateAllowBackgroundBotListening(allow) }
    fun updateMuteRecognizerBeepsAfterFirstStart(mute: Boolean) = launchPref { prefsRepo.updateMuteRecognizerBeepsAfterFirstStart(mute) }
    fun updateAutoSpeakEnabled(enabled: Boolean) = launchPref { prefsRepo.updateAutoSpeakEnabled(enabled) }
    fun updateAutoSpeakOnScreenCapture(enabled: Boolean) = launchPref { prefsRepo.updateAutoSpeakOnScreenCapture(enabled) }
    fun updateScreenCaptureDefaultMode(mode: String) = launchPref { prefsRepo.updateScreenCaptureDefaultMode(mode) }
    fun updateCaptureOverlayCenterColorHex(colorHex: String) = launchPref { prefsRepo.updateCaptureOverlayCenterColorHex(colorHex) }
    fun updateCaptureOverlayBorderColorHex(colorHex: String) = launchPref { prefsRepo.updateCaptureOverlayBorderColorHex(colorHex) }
    fun updateCaptureOverlayOpacity(opacity: Float) = launchPref { prefsRepo.updateCaptureOverlayOpacity(opacity) }
    fun updatePersonalizedModeEnabled(enabled: Boolean) = launchPref { prefsRepo.updatePersonalizedModeEnabled(enabled) }
    fun updateIdeaCaptureMode(mode: String) = launchPref { prefsRepo.updateIdeaCaptureMode(mode) }
    fun updateIdeaStartingEngine(engine: String) = launchPref { prefsRepo.updateIdeaStartingEngine(engine) }
    fun updateIdeaTargetFolder(folder: String) = launchPref { prefsRepo.updateIdeaTargetFolder(folder) }
    fun updateIdeaCreationGate(gate: String) = launchPref { prefsRepo.updateIdeaCreationGate(gate) }
    fun updateIdeaGitPrivacy(privacy: String) = launchPref { prefsRepo.updateIdeaGitPrivacy(privacy) }
    fun updateAutoStartOnBoot(enabled: Boolean) = launchPref { prefsRepo.updateAutoStartOnBoot(enabled) }
    fun updateLanEndpointUrl(url: String) = launchPref { prefsRepo.updateLanEndpointUrl(url) }
    fun updateLanModelName(model: String) = launchPref { prefsRepo.updateLanModelName(model) }
    fun updateLlmRouteOrder(order: String) = launchPref { prefsRepo.updateLlmRouteOrder(order) }
    fun updateLanAuthToken(token: String) = launchPref { prefsRepo.updateLanAuthToken(token) }

    suspend fun saveZeroFirewallPairing(pcId: String, pcName: String, whitelisted: Boolean, token: String) {
        prefsRepo.savePairedPc(pcId, pcName, whitelisted, token)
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
    fun updateSelectedTtsVoice(voiceName: String) = launchPref { prefsRepo.updateSelectedTtsVoice(voiceName) }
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
    ): String = MainViewModelSettingsBackupHelper.exportSelectedSettingsToJson(
        userPreferences.value, includeAudio, includeStt, includeAi, includeAppearance, includeStorage
    )

    fun saveSettingsToFile(jsonContent: String): File? =
        MainViewModelSettingsBackupHelper.saveSettingsToFile(app, jsonContent)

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
            MainViewModelSettingsBackupHelper.importSelectedSettingsFromJson(
                context = app,
                prefsRepo = prefsRepo,
                rawJsonStr = rawJsonStr,
                importAudio = importAudio,
                importStt = importStt,
                importAi = importAi,
                importAppearance = importAppearance,
                importStorage = importStorage,
                onRefreshStorage = onRefreshStorageAndSync,
                onComplete = onComplete
            )
        }
    }

    fun resetAllPreferences(onComplete: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            prefsRepo.resetAllPreferences()
            AppLogger.reinitializeForStorageChange(app, null, "txt")
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    private inline fun launchPref(crossinline block: suspend () -> Unit) {
        scope.launch { block() }
    }
}
