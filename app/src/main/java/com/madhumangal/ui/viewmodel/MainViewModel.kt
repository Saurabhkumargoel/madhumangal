package com.madhumangal.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.madhumangal.MadhumangalApplication
import com.madhumangal.audio.AssistantTranscriptEntry
import com.madhumangal.audio.AudioRecordingState
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.core.audio.LiveTranscriptState
import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.SpeakerProfile
import com.madhumangal.core.database.askcache.AskSimilarityTestResult
import com.madhumangal.core.kernel.PluginHealthEntry
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.ChatMessage
import com.madhumangal.data.ModelValidationResult
import com.madhumangal.data.NoteTask
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.telemetry.TelemetryConsentState
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MadhumangalApplication
    private val prefsRepo = app.preferencesRepository
    private val transcriptionDao = app.database.transcriptionDao()
    private val noteTaskDao = app.database.noteTaskDao()
    private val aiChatDao = app.database.aiChatDao()
    private val pendingLlmJobDao = app.database.pendingLlmJobDao()
    private val speakerProfileDao = app.database.speakerProfileDao()

    val userPreferences: StateFlow<UserPreferences> = prefsRepo.userPreferencesFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, UserPreferences())

    val noteTasks: StateFlow<List<NoteTask>> = noteTaskDao.getAllTasksSortedByPriority()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val lowHangingFruits: StateFlow<List<NoteTask>> = noteTaskDao.getLowHangingFruits()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val speakerProfiles: StateFlow<List<SpeakerProfile>> = speakerProfileDao.getActiveProfilesFlow()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val pendingLanJobCount: StateFlow<Int> = pendingLlmJobDao.getPendingCountFlow()
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    val isServiceRunning: StateFlow<Boolean> = AudioRecordingState.isRunning
    val isMicMuted: StateFlow<Boolean> = com.madhumangal.core.audio.AudioRecordingState.isMicMuted
    val currentAmplitude: StateFlow<Float> = AudioRecordingState.currentAmplitude
    val currentDb: StateFlow<Int> = AudioRecordingState.currentDb
    val elapsedSeconds: StateFlow<Long> = AudioRecordingState.elapsedSeconds
    val liveTranscript: StateFlow<String> = AudioRecordingState.liveTranscript
    val createdSegmentsCount: StateFlow<Int> = AudioRecordingState.createdSegmentsCount
    val isSpeechDetected: StateFlow<Boolean> = AudioRecordingState.isSpeechDetected
    val statusMessage: StateFlow<String> = AudioRecordingState.statusMessage
    val liveSttError: StateFlow<String?> = AudioRecordingState.liveSttError
    val liveTranscriptState: StateFlow<LiveTranscriptState> = LiveTranscriptBus.state
    val assistantConversationEntries: StateFlow<List<AssistantTranscriptEntry>> = app.voiceAssistantManager.conversationEntries

    fun toggleAssistantMicMute() = app.voiceAssistantManager.setMicMuted(!com.madhumangal.core.audio.AudioRecordingState.isMicMuted.value)
    fun stopAssistantListening() = app.voiceAssistantManager.stopBotListening(stopService = true)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val transcriptions: StateFlow<List<TranscriptionWithAudio>> = _searchQuery
        .flatMapLatest { query ->
            if (query.isBlank()) transcriptionDao.getAllTranscriptionsWithAudio()
            else transcriptionDao.searchTranscriptions(query)
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val mediaDelegate = MainViewModelMediaDelegate(app, viewModelScope, prefsRepo, transcriptionDao, noteTaskDao)
    private val modelDelegate = MainViewModelModelDelegate(app, viewModelScope, prefsRepo, userPreferences)
    private val prefsDelegate = MainViewModelPrefsDelegate(app, viewModelScope, prefsRepo, userPreferences) {
        mediaDelegate.refreshStorageUsage()
        mediaDelegate.syncStorageFilesWithDatabase()
    }
    private val taskDelegate = MainViewModelTaskDelegate(app, viewModelScope, noteTaskDao, prefsRepo)
    private val aiDelegate = MainViewModelAiDelegate(app, viewModelScope, prefsRepo, transcriptionDao, noteTaskDao, aiChatDao, transcriptions, app.askCacheRepository)
    private val transcriptDelegate = MainViewModelTranscriptDelegate(app, viewModelScope, prefsRepo, transcriptionDao, noteTaskDao)
    private val pluginDelegate = MainViewModelPluginDelegate(app, viewModelScope, prefsRepo, pendingLlmJobDao)
    private val cacheDelegate = MainViewModelCacheDelegate(viewModelScope, app.askCacheRepository)

    val modelDownloadStates: StateFlow<Map<String, ModelDownloadProgress>> = modelDelegate.modelDownloadStates
    val transcribingIds: StateFlow<Set<Long>> = transcriptDelegate.transcribingIds
    val processingAiIds: StateFlow<Set<Long>> = transcriptDelegate.processingAiIds
    val audioStorageMb: StateFlow<Float> = mediaDelegate.audioStorageMb
    val isExporting: StateFlow<Boolean> = mediaDelegate.isExporting
    val exportMessage: StateFlow<String?> = mediaDelegate.exportMessage
    val isSyncingFiles: StateFlow<Boolean> = mediaDelegate.isSyncingFiles
    val preferencesRepository: PreferencesRepository get() = prefsRepo
    val chatMessages: StateFlow<List<ChatMessage>> = aiDelegate.chatMessages
    val isAiThinking: StateFlow<Boolean> = aiDelegate.isAiThinking
    val pluginHealthEntries: StateFlow<List<PluginHealthEntry>> = pluginDelegate.pluginHealthEntries
    val isCheckingPlugins: StateFlow<Boolean> = pluginDelegate.isCheckingPlugins
    val pendingLanJobs: StateFlow<List<PendingLlmJob>> = pluginDelegate.pendingLanJobs
    val isFlushingLanJobs: StateFlow<Boolean> = pluginDelegate.isFlushingLanJobs
    val telemetryConsentState: StateFlow<TelemetryConsentState> = pluginDelegate.telemetryConsentState
    val telemetryEventCount: StateFlow<Int> = pluginDelegate.telemetryEventCount
    val botBridgeStatus: StateFlow<String> = pluginDelegate.botBridgeStatus
    val learnedBotCommandCount: StateFlow<Int> = pluginDelegate.learnedBotCommandCount
    val askCacheEntries: StateFlow<List<AskCacheEntity>> = cacheDelegate.allEntries
    val askCacheFilteredEntries: StateFlow<List<AskCacheEntity>> = cacheDelegate.filteredEntries
    val askCacheSearchQuery: StateFlow<String> = cacheDelegate.searchQuery
    val askCacheStatusFilter: StateFlow<String?> = cacheDelegate.statusFilter
    val askSimilarityTestResult: StateFlow<AskSimilarityTestResult?> = cacheDelegate.similarityTestResult

    var isSettingsGeneralExpanded by mutableStateOf(true)
    var isSettingsStorageExpanded by mutableStateOf(true)
    var isSettingsThemesExpanded by mutableStateOf(true)
    var isSettingsAudioExpanded by mutableStateOf(false)
    var isSettingsSttExpanded by mutableStateOf(true)
    var isSettingsAiExpanded by mutableStateOf(true)
    var isSettingsSystemPromptExpanded by mutableStateOf(false)
    var isSettingsBackupExpanded by mutableStateOf(false)

    init {
        mediaDelegate.refreshStorageUsage()
        viewModelScope.launch(Dispatchers.IO) {
            mediaDelegate.runStartupCleanup()
            mediaDelegate.syncStorageFilesWithDatabase()
            val prefs = prefsRepo.userPreferencesFlow.first()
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
            val voskInstalled = VoskSTTEngine.ModelStatus.isInstalled(app, VoskSTTEngine.MODEL_DIR_NAME)
            val shouldAutoDownloadVosk = !voskInstalled &&
                prefs.hasCompletedOnboarding &&
                prefs.selectedSttModel == UserPreferences.STT_MODEL_VOSK_HINDI &&
                !modelDelegate.isAutoDownloadCancelled(UserPreferences.STT_MODEL_VOSK_HINDI)
            if (shouldAutoDownloadVosk) {
                AppLogger.i("MODEL", "Vosk Hindi model missing for active Vosk config; initiating background download...")
                startOrResumeModelDownload(UserPreferences.STT_MODEL_VOSK_HINDI)
            }
            aiDelegate.loadChatHistory()
        }
    }

    fun updateSearchQuery(query: String) { _searchQuery.value = query }
    fun updateBotCustomActions(actionsJson: String) = prefsDelegate.updateBotCustomActions(actionsJson)
    fun updateLastSeenVersionCode(versionCode: Int) = prefsDelegate.updateLastSeenVersionCode(versionCode)
    fun applyImportedPreferences(prefs: UserPreferences) = prefsDelegate.applyImportedPreferences(prefs)
    fun updateBotInterruptionNoiseGateDb(db: Int) = prefsDelegate.updateBotInterruptionNoiseGateDb(db)
    fun updateLogGroupingGapMinutes(minutes: Int) = prefsDelegate.updateLogGroupingGapMinutes(minutes)
    fun updateLogFilesPerPage(perPage: Int) = prefsDelegate.updateLogFilesPerPage(perPage)
    fun updateInverseRecordingsSort(enabled: Boolean) = prefsDelegate.updateInverseRecordingsSort(enabled)
    fun updateBufferLength(seconds: Int) = prefsDelegate.updateBufferLength(seconds)
    fun updateOverlap(seconds: Int) = prefsDelegate.updateOverlap(seconds)
    fun updateSampleRate(sampleRate: Int) = prefsDelegate.updateSampleRate(sampleRate)
    fun updateLiveTranscribe(enabled: Boolean) = prefsDelegate.updateLiveTranscribe(enabled)
    fun updateSkipSilence(enabled: Boolean) = prefsDelegate.updateSkipSilence(enabled)
    fun updateAutoDelete(autoDelete: Boolean) = prefsDelegate.updateAutoDelete(autoDelete)
    fun updateLanguage(language: String) = prefsDelegate.updateLanguage(language)
    fun updateSttModel(modelId: String) = prefsDelegate.updateSttModel(modelId)
    fun updateAiModel(modelId: String) = prefsDelegate.updateAiModel(modelId)
    fun updateCloudApiKey(apiKey: String) = prefsDelegate.updateCloudApiKey(apiKey)
    fun updateAudioFolderPath(path: String) = prefsDelegate.updateAudioFolderPath(path)
    fun updateTranscriptionFolderPath(path: String) = prefsDelegate.updateTranscriptionFolderPath(path)
    fun updateNotesFolderPath(path: String) = prefsDelegate.updateNotesFolderPath(path)
    fun updateLogsFolderPath(path: String) = prefsDelegate.updateLogsFolderPath(path)
    fun updateBaseFolderPath(path: String) = prefsDelegate.updateBaseFolderPath(path)
    fun updateBaseStorageSelection(resolvedPath: String?, treeUri: String) =
        prefsDelegate.updateBaseStorageSelection(resolvedPath, treeUri)
    fun resetStoragePathsToDefault() = prefsDelegate.resetStoragePathsToDefault()
    fun updateSettingsMode(mode: SettingsMode) = prefsDelegate.updateSettingsMode(mode)
    fun updateHasCompletedOnboarding(completed: Boolean) {
        prefsDelegate.updateHasCompletedOnboarding(completed)
        if (completed) pluginDelegate.recordTelemetryUxCount("onboarding_completed", "done")
    }
    fun completeOnboarding() = updateHasCompletedOnboarding(true)
    fun updateSelectedCalendarApp(app: String) = prefsDelegate.updateSelectedCalendarApp(app)
    fun updateDevAdvancedVisibleSettings(settings: Set<String>) = prefsDelegate.updateDevAdvancedVisibleSettings(settings)
    fun toggleDevAdvancedVisibleSetting(key: String, enable: Boolean) = prefsDelegate.toggleDevAdvancedVisibleSetting(key, enable)
    fun updateHomeTheme(theme: String) = prefsDelegate.updateHomeTheme(theme)
    fun updateDevSettingTierOverride(key: String, tier: String) = prefsDelegate.updateDevSettingTierOverride(key, tier)
    fun updateLogFileExtension(ext: String) = prefsDelegate.updateLogFileExtension(ext)
    fun updateHuggingFaceToken(token: String) = prefsDelegate.updateHuggingFaceToken(token)
    fun updateRecorderLayoutMode(mode: String) = prefsDelegate.updateRecorderLayoutMode(mode)
    fun updateDefaultAbortSelection(selection: String) = prefsDelegate.updateDefaultAbortSelection(selection)
    fun updateShowLogsTab(show: Boolean) = prefsDelegate.updateShowLogsTab(show)
    fun updateShowAiTab(show: Boolean) = prefsDelegate.updateShowAiTab(show)
    fun updateHomeTab(homeTab: String) = prefsDelegate.updateHomeTab(homeTab)
    fun updateShowDashboardTab(show: Boolean) = prefsDelegate.updateShowDashboardTab(show)
    fun updateShowRecorderTab(show: Boolean) = prefsDelegate.updateShowRecorderTab(show)
    fun updateShowMediaTab(show: Boolean) = prefsDelegate.updateShowMediaTab(show)
    fun updateShowAssistantTab(show: Boolean) = prefsDelegate.updateShowAssistantTab(show)
    fun updateTabOrder(tabOrder: String) = prefsDelegate.updateTabOrder(tabOrder)
    fun updateCustomBotName(name: String) = prefsDelegate.updateCustomBotName(name)
    fun updateWakeGreetingMode(mode: String) = prefsDelegate.updateWakeGreetingMode(mode)
    fun updateCustomWakeGreeting(greeting: String) = prefsDelegate.updateCustomWakeGreeting(greeting)
    fun addCustomWakeAlias(alias: String) = prefsDelegate.addCustomWakeAlias(alias)
    fun removeCustomWakeAlias(alias: String) = prefsDelegate.removeCustomWakeAlias(alias)
    fun updateGoogleAccount(email: String, isSignedIn: Boolean) = prefsDelegate.updateGoogleAccount(email, isSignedIn)
    fun updateOrbScale(multiplier: Float) = prefsDelegate.updateOrbScale(multiplier)
    fun updateOrbOffset(x: Float, y: Float) = prefsDelegate.updateOrbOffset(x, y)
    fun updateHomeCardLayout(scale: Float, unit: String, offsetX: Float, offsetY: Float) =
        prefsDelegate.updateHomeCardLayout(scale, unit, offsetX, offsetY)
    fun updateMediaViewMode(mode: String) = prefsDelegate.updateMediaViewMode(mode)
    fun updateAskCacheAutoAdd(enabled: Boolean) = prefsDelegate.updateAskCacheAutoAdd(enabled)
    fun updateOperatingMode(modeName: String) {
        prefsDelegate.updateOperatingMode(modeName)
        pluginDelegate.recordTelemetryUxCount("mode_switch", modeName)
    }
    fun updatePersonalizedModeEnabled(enabled: Boolean) = prefsDelegate.updatePersonalizedModeEnabled(enabled)
    fun updateIdeaCaptureMode(mode: String) = prefsDelegate.updateIdeaCaptureMode(mode)
    fun updateIdeaStartingEngine(engine: String) = prefsDelegate.updateIdeaStartingEngine(engine)
    fun updateIdeaTargetFolder(folder: String) = prefsDelegate.updateIdeaTargetFolder(folder)
    fun updateIdeaCreationGate(gate: String) = prefsDelegate.updateIdeaCreationGate(gate)
    fun updateIdeaGitPrivacy(privacy: String) = prefsDelegate.updateIdeaGitPrivacy(privacy)
    fun refreshBotBridgeStatus() = pluginDelegate.refreshBotBridgeStatus()
    fun syncBotCommands(onComplete: (Boolean, String) -> Unit = { _, _ -> }) = pluginDelegate.syncBotCommands(onComplete)
    fun updateAutoStartOnBoot(enabled: Boolean) = prefsDelegate.updateAutoStartOnBoot(enabled)
    fun updateAllowBackgroundBotListening(allow: Boolean) = prefsDelegate.updateAllowBackgroundBotListening(allow)
    fun updateMuteRecognizerBeepsAfterFirstStart(mute: Boolean) = prefsDelegate.updateMuteRecognizerBeepsAfterFirstStart(mute)
    fun updateAutoSpeakEnabled(enabled: Boolean) = prefsDelegate.updateAutoSpeakEnabled(enabled)
    fun updateAutoSpeakOnScreenCapture(enabled: Boolean) = prefsDelegate.updateAutoSpeakOnScreenCapture(enabled)
    fun updateScreenCaptureDefaultMode(mode: String) = prefsDelegate.updateScreenCaptureDefaultMode(mode)
    fun updateCaptureOverlayCenterColorHex(colorHex: String) = prefsDelegate.updateCaptureOverlayCenterColorHex(colorHex)
    fun updateCaptureOverlayBorderColorHex(colorHex: String) = prefsDelegate.updateCaptureOverlayBorderColorHex(colorHex)
    fun updateCaptureOverlayOpacity(opacity: Float) = prefsDelegate.updateCaptureOverlayOpacity(opacity)
    fun updateLanEndpointUrl(url: String) = prefsDelegate.updateLanEndpointUrl(url)
    fun updateLanModelName(model: String) = prefsDelegate.updateLanModelName(model)
    fun updateLlmRouteOrder(order: String) = prefsDelegate.updateLlmRouteOrder(order)
    fun updateLanAuthToken(token: String) = prefsDelegate.updateLanAuthToken(token)
    suspend fun saveZeroFirewallPairing(pcId: String, pcName: String, whitelisted: Boolean, token: String) =
        prefsDelegate.saveZeroFirewallPairing(pcId, pcName, whitelisted, token)
    fun loadLanAuthToken(onLoaded: (String) -> Unit) = prefsDelegate.loadLanAuthToken(onLoaded)
    fun resetPersonalizedAdaptations(onComplete: (Boolean, String) -> Unit = { _, _ -> }) =
        pluginDelegate.resetPersonalizedAdaptations(onComplete)
    fun testLanHealth(url: String, token: String, onResult: (Boolean, String) -> Unit) =
        pluginDelegate.testLanHealth(url, token, onResult)
    fun triggerRecordBatchProcessNow() = prefsDelegate.triggerRecordBatchProcessNow()
    fun refreshPluginHealth() = pluginDelegate.refreshPluginHealth()
    fun togglePluginEnabled(pluginId: String, enabled: Boolean) = pluginDelegate.togglePluginEnabled(pluginId, enabled)
    fun updateTelemetryCrashEnabled(enabled: Boolean) = pluginDelegate.updateTelemetryCrashEnabled(enabled)
    fun updateTelemetrySttHealthEnabled(enabled: Boolean) = pluginDelegate.updateTelemetrySttHealthEnabled(enabled)
    fun updateTelemetryCoarseUxEnabled(enabled: Boolean) = pluginDelegate.updateTelemetryCoarseUxEnabled(enabled)
    fun exportTelemetryJson(): String = pluginDelegate.exportTelemetryJson()
    fun eraseLocalTelemetry() = pluginDelegate.eraseLocalTelemetry()
    fun recordTelemetryUxCount(metric: String, detail: String = "") = pluginDelegate.recordTelemetryUxCount(metric, detail)
    fun refreshPendingLanJobs() = pluginDelegate.refreshPendingLanJobs()
    fun flushPendingLanJobs(onComplete: (Int, String) -> Unit = { _, _ -> }) = pluginDelegate.flushPendingLanJobs(onComplete)
    fun deletePendingLanJob(jobId: String) = pluginDelegate.deletePendingLanJob(jobId)
    fun renameSpeaker(speakerId: Long, newLabel: String) = pluginDelegate.renameSpeaker(speakerId, newLabel)
    fun mergeSpeakers(sourceId: Long, targetId: Long) = pluginDelegate.mergeSpeakers(sourceId, targetId)
    fun updateFontScale(scale: Float) = prefsDelegate.updateFontScale(scale)
    fun updateFontMode(mode: String) = prefsDelegate.updateFontMode(mode)
    fun updateCustomThemeJson(json: String) = prefsDelegate.updateCustomThemeJson(json)
    fun updateAiLanguage(lang: String) = prefsDelegate.updateAiLanguage(lang)
    fun updateTtsSpeed(speed: Float) = prefsDelegate.updateTtsSpeed(speed)
    fun updateSelectedTtsVoice(voiceName: String) = prefsDelegate.updateSelectedTtsVoice(voiceName)
    fun updateCustomAiModels(models: String) = prefsDelegate.updateCustomAiModels(models)
    fun updateActiveTheme(themeKey: String) = prefsDelegate.updateActiveTheme(themeKey)
    fun updateLastExportSourcePath(path: String) = prefsDelegate.updateLastExportSourcePath(path)
    fun updateCustomSystemPrompt(prompt: String) = prefsDelegate.updateCustomSystemPrompt(prompt)
    fun updateAppLanguage(lang: String) = prefsDelegate.updateAppLanguage(lang)
    fun updateWebSearchEnabled(enabled: Boolean) = prefsDelegate.updateWebSearchEnabled(enabled)
    fun exportSettingsToJson(): String = exportSelectedSettingsToJson(true, true, true, true, true)
    fun exportSelectedSettingsToJson(includeAudio: Boolean = true, includeStt: Boolean = true, includeAi: Boolean = true, includeAppearance: Boolean = true, includeStorage: Boolean = true): String =
        prefsDelegate.exportSelectedSettingsToJson(includeAudio, includeStt, includeAi, includeAppearance, includeStorage)
    fun saveSettingsToFile(jsonContent: String): File? = prefsDelegate.saveSettingsToFile(jsonContent)
    fun importSettingsFromJson(rawJsonStr: String, onComplete: (Boolean, String) -> Unit) =
        importSelectedSettingsFromJson(rawJsonStr, true, true, true, true, true, onComplete)
    fun importSelectedSettingsFromJson(rawJsonStr: String, importAudio: Boolean = true, importStt: Boolean = true, importAi: Boolean = true, importAppearance: Boolean = true, importStorage: Boolean = true, onComplete: (Boolean, String) -> Unit) =
        prefsDelegate.importSelectedSettingsFromJson(rawJsonStr, importAudio, importStt, importAi, importAppearance, importStorage, onComplete)
    fun resetAllPreferences(onComplete: () -> Unit = {}) = prefsDelegate.resetAllPreferences(onComplete)

    fun downloadModel(modelId: String, onProgress: (Float) -> Unit = {}, onComplete: (Boolean) -> Unit = {}) =
        startOrResumeModelDownload(modelId, onProgress, onComplete)
    fun startOrResumeModelDownload(modelId: String, onProgress: (Float) -> Unit = {}, onComplete: (Boolean) -> Unit = {}) =
        modelDelegate.startOrResumeModelDownload(modelId, onProgress, onComplete)
    fun pauseModelDownload(modelId: String) = modelDelegate.pauseModelDownload(modelId)
    fun cancelModelDownload(modelId: String) = modelDelegate.cancelModelDownload(modelId)
    fun importModelZipFromUri(uri: Uri, modelId: String, onComplete: (Boolean, String) -> Unit) =
        modelDelegate.importModelZipFromUri(uri, modelId, onComplete)
    fun importModelFileFromUri(uri: Uri, targetModelId: String, onComplete: (Boolean, String) -> Unit) =
        modelDelegate.importModelFileFromUri(uri, targetModelId, onComplete)
    fun exportModelsDirectory(onResult: (Boolean, String) -> Unit) = modelDelegate.exportModelsDirectory(onResult)
    fun exportModelsZip(onResult: (Boolean, String) -> Unit) = modelDelegate.exportModelsZip(onResult)
    fun deleteModel(modelId: String) = modelDelegate.deleteModel(modelId)
    fun deployLocalAiModel(modelId: String, onProgress: (Float) -> Unit = {}, onComplete: (Boolean, String) -> Unit = { _, _ -> }) =
        modelDelegate.deployLocalAiModel(modelId, onProgress, onComplete)
    fun validateCurrentModel(context: Context): ModelValidationResult = modelDelegate.validateCurrentModel(context)

    fun syncStorageFilesWithDatabase(onComplete: ((Boolean, String) -> Unit)? = null) = mediaDelegate.syncStorageFilesWithDatabase(onComplete)
    fun exportAllMedia(onComplete: (Boolean, String) -> Unit = { _, _ -> }) = mediaDelegate.exportAllMedia(onComplete)
    fun refreshStorageUsage() = mediaDelegate.refreshStorageUsage()
    fun clearAudioCache() = mediaDelegate.clearAudioCache()
    fun deleteTranscription(id: Long) = mediaDelegate.deleteTranscription(id)
    fun startRecordingService(context: Context) = mediaDelegate.startRecordingService(context)
    fun stopRecordingService(context: Context) = mediaDelegate.stopRecordingService(context)
    suspend fun getCurrentSessionSegments(): List<AudioSegment> = mediaDelegate.getCurrentSessionSegments()
    fun abortRecordingSession(context: Context, segmentIdsToDelete: Set<Long>, onComplete: (Int) -> Unit = {}) =
        mediaDelegate.abortRecordingSession(context, segmentIdsToDelete, onComplete)
    fun isIgnoringBatteryOptimizations(context: Context): Boolean = mediaDelegate.isIgnoringBatteryOptimizations(context)
    fun requestBatteryOptimizationExemption(context: Context) = mediaDelegate.requestBatteryOptimizationExemption(context)
    fun importAudioFile(uri: Uri, onResult: (Boolean, String) -> Unit = { _, _ -> }) = mediaDelegate.importAudioFile(uri, onResult)
    fun mergeSessionTranscriptions(sessionId: String, onComplete: (Boolean, String, File?) -> Unit = { _, _, _ -> }) =
        mediaDelegate.mergeSessionTranscriptions(sessionId, onComplete)

    fun updateTranscriptionText(transcriptionId: Long, newText: String) = transcriptDelegate.updateTranscriptionText(transcriptionId, newText)
    fun retranscribeSegment(transcriptionId: Long, modelIdOverride: String? = null, onResult: (Boolean, String) -> Unit = { _, _ -> }) =
        transcriptDelegate.retranscribeSegment(transcriptionId, modelIdOverride, onResult)
    fun reprocessAiTasks(transcriptionId: Long, aiModelOverride: String? = null, onResult: (Boolean, String) -> Unit = { _, _ -> }) =
        transcriptDelegate.reprocessAiTasks(transcriptionId, aiModelOverride, onResult)
    fun askAiAssistant(query: String, bypassCache: Boolean = false, onResponse: (ChatMessage) -> Unit = {}) =
        aiDelegate.askAiAssistant(query, bypassCache, onResponse)
    fun voteCacheHelpful(messageId: String, entryId: Long, isHelpful: Boolean) = aiDelegate.voteCacheHelpful(messageId, entryId, isHelpful)
    fun removeCacheEntryFromMessage(messageId: String, entryId: Long) = aiDelegate.removeCacheEntryFromMessage(messageId, entryId)
    fun confirmPendingCacheEntry(messageId: String, entryId: Long, alsoEnableAutoAdd: Boolean) =
        aiDelegate.confirmPendingCacheEntry(messageId, entryId, alsoEnableAutoAdd)
    fun dismissPendingCacheEntry(messageId: String, entryId: Long) = aiDelegate.dismissPendingCacheEntry(messageId, entryId)
    fun updateAskCacheSearch(query: String) = cacheDelegate.updateSearchQuery(query)
    fun updateAskCacheStatusFilter(filter: String?) = cacheDelegate.updateStatusFilter(filter)
    fun runLiveSimilarityTest(query: String) = cacheDelegate.runLiveSimilarityTest(query)
    fun approveCacheEntry(entryId: Long) = cacheDelegate.approveEntry(entryId)
    fun editCacheEntryResponse(entryId: Long, newResponse: String, onDone: (Boolean) -> Unit = {}) =
        cacheDelegate.editEntryResponse(entryId, newResponse, onDone)
    fun deleteCacheEntry(entryId: Long) = cacheDelegate.deleteEntry(entryId)
    fun purgeUnhelpfulCacheEntries(onDone: (Int) -> Unit = {}) = cacheDelegate.purgeUnhelpful(onDone)
    fun purgeAllCacheEntries(onDone: (Int) -> Unit = {}) = cacheDelegate.purgeAll(onDone)
    fun clearAiChatHistory() = aiDelegate.clearAiChatHistory()
    fun runCompleteFlow(sessionId: String? = null, chunkId: Long? = null, onProgress: (String) -> Unit = {}, onComplete: (Boolean, String) -> Unit = { _, _ -> }) =
        aiDelegate.runCompleteFlow(sessionId, chunkId, onProgress, onComplete)
    fun saveAiResponseAsGroup(groupName: String, items: List<String>, onComplete: (Boolean, String) -> Unit = { _, _ -> }) =
        aiDelegate.saveAiResponseAsGroup(groupName, items, onComplete)

    fun toggleTaskCompletion(id: Long, isCompleted: Boolean) = taskDelegate.toggleTaskCompletion(id, isCompleted)
    fun createTask(
        title: String,
        categoryGroup: String = "Ideas",
        priority: Int = NoteTask.PRIORITY_MEDIUM,
        isLowHangingFruit: Boolean = false,
        dueText: String = "",
        parentId: Long? = null,
        autoCompleteOnSubtasksDone: Boolean = true
    ) = taskDelegate.createTask(title, categoryGroup, priority, isLowHangingFruit, dueText, parentId, autoCompleteOnSubtasksDone)
    fun addSubtask(parentId: Long, title: String) = taskDelegate.addSubtask(parentId, title)
    fun deleteTask(id: Long) = taskDelegate.deleteTask(id)
    fun moveTaskToCategory(id: Long, newCategory: String) = taskDelegate.moveTaskToCategory(id, newCategory)
    fun togglePinCategory(categoryName: String) = taskDelegate.togglePinCategory(categoryName)
    fun addCustomCategory(categoryName: String) = taskDelegate.addCustomCategory(categoryName)
    fun deleteCustomCategory(categoryName: String) = taskDelegate.deleteCustomCategory(categoryName)
    fun editTask(id: Long, title: String, category: String, priority: Int, isLowHangingFruit: Boolean, dueText: String = "") =
        taskDelegate.editTask(id, title, category, priority, isLowHangingFruit, dueText)
    fun reorderTasks(fromIndex: Int, toIndex: Int, tasks: List<NoteTask>) = taskDelegate.reorderTasks(fromIndex, toIndex, tasks)
    fun moveTaskUpInGroup(task: NoteTask, siblingTasks: List<NoteTask>) = taskDelegate.moveTaskRelative(task, siblingTasks, -1)
    fun moveTaskDownInGroup(task: NoteTask, siblingTasks: List<NoteTask>) = taskDelegate.moveTaskRelative(task, siblingTasks, 1)
    fun moveSubtaskUp(subtask: NoteTask, siblingSubtasks: List<NoteTask>) = taskDelegate.moveTaskRelative(subtask, siblingSubtasks, -1)
    fun moveSubtaskDown(subtask: NoteTask, siblingSubtasks: List<NoteTask>) = taskDelegate.moveTaskRelative(subtask, siblingSubtasks, 1)
    fun reorderTasksBulk(selectedIds: Set<Long>, moveUp: Boolean, siblingTasks: List<NoteTask>) =
        taskDelegate.reorderTasksBulk(selectedIds, moveUp, siblingTasks)
    fun deleteTasksBulk(taskIds: Set<Long>) = taskDelegate.deleteTasksBulk(taskIds)
    fun importTasksFromJson(rawJsonStr: String, onComplete: (Boolean, String) -> Unit) = taskDelegate.importTasksFromJson(rawJsonStr, onComplete)
    fun reorderCategoryGroups(fromIndex: Int, toIndex: Int, categories: List<String>) =
        taskDelegate.reorderCategoryGroups(fromIndex, toIndex, categories)
    fun updateTaskDetails(id: Long, title: String, description: String, category: String, priority: Int) =
        taskDelegate.updateTaskDetails(id, title, description, category, priority)
    fun exportDashboardToFile(format: String = "md", onComplete: (Boolean, String, File?) -> Unit = { _, _, _ -> }) =
        taskDelegate.exportDashboardToFile(format, onComplete)
}
