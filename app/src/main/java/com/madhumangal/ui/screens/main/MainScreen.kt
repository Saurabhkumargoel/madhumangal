package com.madhumangal.ui.screens

import com.madhumangal.ui.settings.SettingsTab

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.madhumangal.core.audio.LiveTranscriptState
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.AbortSessionDialog
import com.madhumangal.ui.components.AiAskBottomSheet
import com.madhumangal.ui.components.AskCacheViewerSheet
import com.madhumangal.ui.components.CommunityEngagementSheet
import com.madhumangal.ui.components.SpeakerNamingSheet
import com.madhumangal.ui.permissions.PermissionsQuickSettingsSheet
import com.madhumangal.util.CommunityEngagementManager
import com.madhumangal.util.EngagementPromptType
import com.madhumangal.ui.releasenotes.ReleaseEntry
import com.madhumangal.ui.releasenotes.ReleaseNotesRegistry
import com.madhumangal.ui.releasenotes.WhatsNewDialog
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants
import kotlinx.coroutines.launch

internal enum class MainBackAction {
    CLEAR_SELECTION,
    DISMISS_PENDING_LAN_SHEET,
    DISMISS_SPEAKER_SHEET,
    DISMISS_PLUGIN_SHEET,
    DISMISS_PERMISSIONS_SHEET,
    DISMISS_AI_ASK_SHEET,
    DISMISS_WHATS_NEW,
    DISMISS_ABORT_DIALOG,
    CLEAR_SEARCH,
    RETURN_HOME,
    CONFIRM_OR_EXIT
}

internal fun resolveMainBackAction(
    hasActiveSelection: Boolean,
    showPendingLanJobsSheet: Boolean,
    showSpeakerNamingSheet: Boolean,
    showPluginManagerSheet: Boolean,
    showAiAskSheet: Boolean,
    showWhatsNewDialog: Boolean,
    showAbortDialog: Boolean,
    searchQuery: String,
    selectedTab: MainTab,
    defaultHomeTab: MainTab,
    showPermissionsQuickSheet: Boolean = false
): MainBackAction = when {
    hasActiveSelection -> MainBackAction.CLEAR_SELECTION
    showPendingLanJobsSheet -> MainBackAction.DISMISS_PENDING_LAN_SHEET
    showSpeakerNamingSheet -> MainBackAction.DISMISS_SPEAKER_SHEET
    showPluginManagerSheet -> MainBackAction.DISMISS_PLUGIN_SHEET
    showPermissionsQuickSheet -> MainBackAction.DISMISS_PERMISSIONS_SHEET
    showAiAskSheet -> MainBackAction.DISMISS_AI_ASK_SHEET
    showWhatsNewDialog -> MainBackAction.DISMISS_WHATS_NEW
    showAbortDialog -> MainBackAction.DISMISS_ABORT_DIALOG
    searchQuery.isNotBlank() -> MainBackAction.CLEAR_SEARCH
    selectedTab != defaultHomeTab -> MainBackAction.RETURN_HOME
    else -> MainBackAction.CONFIRM_OR_EXIT
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    isServiceRunning: Boolean,
    currentAmplitude: Float,
    currentDb: Int = -60,
    elapsedSeconds: Long = 0L,
    liveTranscript: String = "",
    createdSegmentsCount: Int = 0,
    isSpeechDetected: Boolean = false,
    statusMessage: String = "STANDBY",
    onRequestPermission: () -> Unit = {},
    pluginManagerTrigger: Int = 0,
    pendingJobsTrigger: Int = 0,
    permissionsTrigger: Int = 0,
    onRefreshPermissions: () -> Unit = {},
    hasActiveSelection: Boolean = false,
    onClearSelection: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userPreferences by viewModel.userPreferences.collectAsState(initial = UserPreferences())
    val transcriptions by viewModel.transcriptions.collectAsState(initial = emptyList())
    val transcribingIds by viewModel.transcribingIds.collectAsState(initial = emptySet())
    val processingAiIds by viewModel.processingAiIds.collectAsState(initial = emptySet())
    val searchQuery by viewModel.searchQuery.collectAsState(initial = "")
    val noteTasks by viewModel.noteTasks.collectAsState(initial = emptyList())
    val lowHangingFruits by viewModel.lowHangingFruits.collectAsState(initial = emptyList())
    val pluginHealthEntries by viewModel.pluginHealthEntries.collectAsState(initial = emptyList())
    val isCheckingPlugins by viewModel.isCheckingPlugins.collectAsState(initial = false)
    val pendingLanJobs by viewModel.pendingLanJobs.collectAsState(initial = emptyList())
    val pendingLanJobCount by viewModel.pendingLanJobCount.collectAsState(initial = 0)
    val isFlushingLanJobs by viewModel.isFlushingLanJobs.collectAsState(initial = false)
    val speakerProfiles by viewModel.speakerProfiles.collectAsState(initial = emptyList())
    val modelDownloadStates by viewModel.modelDownloadStates.collectAsState(initial = emptyMap())
    val liveSttError by viewModel.liveSttError.collectAsState(initial = null)
    val liveTranscriptState by viewModel.liveTranscriptState.collectAsState(initial = LiveTranscriptState())

    var showAiAskSheet by remember { mutableStateOf(false) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }
    var releasesToShow by remember { mutableStateOf<List<ReleaseEntry>>(emptyList()) }
    var showAbortDialog by remember { mutableStateOf(false) }
    var showAskCacheSheet by remember { mutableStateOf(false) }
    var abortSegments by remember { mutableStateOf<List<AudioSegment>>(emptyList()) }
    var showPluginManagerSheet by remember { mutableStateOf(false) }
    var showPermissionsQuickSheet by remember { mutableStateOf(false) }
    var showSpeakerNamingSheet by remember { mutableStateOf(false) }
    var showPendingLanJobsSheet by remember { mutableStateOf(false) }

    val isHindi = userPreferences.appLanguage == "hi"
    val visibleTabs = remember(
        userPreferences.settingsMode, userPreferences.homeTab,
        userPreferences.showAssistantTab, userPreferences.showDashboardTab,
        userPreferences.showRecorderTab, userPreferences.showAiTab,
        userPreferences.showMediaTab, userPreferences.showLogsTab,
        userPreferences.tabOrder
    ) { resolveVisibleTabs(userPreferences) }
    val defaultHomeTab = remember(userPreferences.settingsMode, userPreferences.homeTab) {
        resolveDefaultHomeTab(userPreferences)
    }
    var selectedTab by remember { mutableStateOf(defaultHomeTab) }

    val settingsListState = rememberLazyListState()
    val transcriptsListState = rememberLazyListState()
    val logsListState = rememberLazyListState()
    var lastTabClickTime by remember { mutableLongStateOf(0L) }
    var lastClickedTab by remember { mutableStateOf<MainTab?>(null) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    LaunchedEffect(userPreferences.hasCompletedOnboarding, userPreferences.lastSeenVersionCode) {
        if (userPreferences.hasCompletedOnboarding && AppConstants.VERSION_CODE > userPreferences.lastSeenVersionCode) {
            val unread = ReleaseNotesRegistry.getReleasesSince(userPreferences.lastSeenVersionCode)
            if (unread.isNotEmpty()) {
                releasesToShow = unread
                showWhatsNewDialog = true
            }
        }
    }
    LaunchedEffect(pluginManagerTrigger) {
        if (pluginManagerTrigger > 0) {
            showPluginManagerSheet = true
            viewModel.refreshPluginHealth()
        }
    }
    LaunchedEffect(pendingJobsTrigger) {
        if (pendingJobsTrigger > 0) {
            showPendingLanJobsSheet = true
            viewModel.refreshPendingLanJobs()
        }
    }
    LaunchedEffect(permissionsTrigger) { if (permissionsTrigger > 0) showPermissionsQuickSheet = true }
    LaunchedEffect(visibleTabs, userPreferences.settingsMode) {
        if (userPreferences.settingsMode == SettingsMode.SMART) {
            if (selectedTab != MainTab.HOME && selectedTab != MainTab.SETTINGS) selectedTab = MainTab.HOME
        } else if (selectedTab !in visibleTabs) {
            val targetHome = resolveHomeContentTab(userPreferences.homeTab)
            selectedTab = if (targetHome in visibleTabs) targetHome else visibleTabs.firstOrNull() ?: MainTab.SETTINGS
        }
    }

    BackHandler(enabled = true) {
        when (
            resolveMainBackAction(
                hasActiveSelection = hasActiveSelection,
                showPendingLanJobsSheet = showPendingLanJobsSheet,
                showSpeakerNamingSheet = showSpeakerNamingSheet,
                showPluginManagerSheet = showPluginManagerSheet,
                showAiAskSheet = showAiAskSheet,
                showWhatsNewDialog = showWhatsNewDialog,
                showAbortDialog = showAbortDialog,
                searchQuery = searchQuery,
                selectedTab = selectedTab,
                defaultHomeTab = defaultHomeTab,
                showPermissionsQuickSheet = showPermissionsQuickSheet
            )
        ) {
            MainBackAction.CLEAR_SELECTION -> onClearSelection()
            MainBackAction.DISMISS_PENDING_LAN_SHEET -> showPendingLanJobsSheet = false
            MainBackAction.DISMISS_SPEAKER_SHEET -> showSpeakerNamingSheet = false
            MainBackAction.DISMISS_PLUGIN_SHEET -> showPluginManagerSheet = false
            MainBackAction.DISMISS_PERMISSIONS_SHEET -> showPermissionsQuickSheet = false
            MainBackAction.DISMISS_AI_ASK_SHEET -> showAiAskSheet = false
            MainBackAction.DISMISS_WHATS_NEW -> showWhatsNewDialog = false
            MainBackAction.DISMISS_ABORT_DIALOG -> showAbortDialog = false
            MainBackAction.CLEAR_SEARCH -> viewModel.updateSearchQuery("")
            MainBackAction.RETURN_HOME -> selectedTab = defaultHomeTab
            MainBackAction.CONFIRM_OR_EXIT -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 5000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressTime = now
                    val msg = if (isHindi) "ऐप से बाहर निकलने के लिए 5 सेकंड में दोबारा बैक दबाएं" else "Press back again within 5 seconds to exit"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val toggleRecording: () -> Unit = {
        if (isServiceRunning) viewModel.stopRecordingService(context)
        else { onRequestPermission(); viewModel.startRecordingService(context) }
    }
    val toggleBotRecording: () -> Unit = {
        val vm = (context.applicationContext as? com.madhumangal.MadhumangalApplication)?.voiceAssistantManager
        if (isServiceRunning) { vm?.setBotListeningSessionActive(false); viewModel.stopRecordingService(context) }
        else { vm?.setBotListeningSessionActive(true); onRequestPermission(); viewModel.startRecordingService(context) }
    }
    val effectiveTab = if (selectedTab == MainTab.HOME) resolveHomeContentTab(userPreferences.homeTab) else selectedTab
    BotMicLifecycleBinder(
        context = context,
        viewModel = viewModel,
        isBotTabActive = effectiveTab == MainTab.DUMB_ASSISTANT,
        allowBackgroundBotListening = userPreferences.allowBackgroundBotListening,
        isServiceRunning = isServiceRunning,
        onToggleRecording = toggleRecording,
        onStopBotService = { viewModel.stopRecordingService(context) }
    )

    Scaffold(
        containerColor = DarkBackground,
        bottomBar = {
            MainNavigationBar(
                visibleTabs = visibleTabs,
                selectedTab = selectedTab,
                userPreferences = userPreferences,
                isHindi = isHindi,
                onTabClick = { tab ->
                    val now = System.currentTimeMillis()
                    if (selectedTab == tab && lastClickedTab == tab && (now - lastTabClickTime < 650L)) {
                        scope.launch {
                            when (tab) {
                                MainTab.SETTINGS -> settingsListState.animateScrollToItem(0)
                                MainTab.LOGS -> logsListState.animateScrollToItem(Int.MAX_VALUE.coerceAtLeast(0))
                                MainTab.RECORDER, MainTab.MEDIA -> transcriptsListState.animateScrollToItem(0)
                                else -> {}
                            }
                        }
                    } else {
                        selectedTab = tab
                    }
                    lastTabClickTime = now
                    lastClickedTab = tab
                }
            )
        }
    ) { paddingValues ->
        val contentMod = Modifier.padding(paddingValues)
        when (effectiveTab) {
            MainTab.RECORDER -> RecorderTab(
                viewModel = viewModel, isServiceRunning = isServiceRunning, currentAmplitude = currentAmplitude,
                currentDb = currentDb, elapsedSeconds = elapsedSeconds, liveTranscript = liveTranscript,
                createdSegmentsCount = createdSegmentsCount, isSpeechDetected = isSpeechDetected,
                statusMessage = statusMessage, liveSttError = liveSttError, userPreferences = userPreferences,
                onRequestPermission = onRequestPermission, modifier = contentMod
            )
            MainTab.AI -> AiTab(viewModel = viewModel, tasks = noteTasks, modifier = contentMod)
            MainTab.DASHBOARD -> DashboardTab(
                tasks = noteTasks, lowHangingFruits = lowHangingFruits, userPreferences = userPreferences,
                onToggleCompletion = viewModel::toggleTaskCompletion, onDeleteTask = viewModel::deleteTask,
                onCreateTask = viewModel::createTask, onAddSubtask = viewModel::addSubtask,
                onMoveTaskToCategory = viewModel::moveTaskToCategory, onTogglePinCategory = viewModel::togglePinCategory,
                onAddCustomCategory = viewModel::addCustomCategory, onDeleteCustomCategory = viewModel::deleteCustomCategory,
                onExportDashboard = { fmt -> viewModel.exportDashboardToFile(fmt) { _, msg, _ -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } },
                onOpenAiAsk = { if (MainTab.AI in visibleTabs) selectedTab = MainTab.AI else showAiAskSheet = true },
                onEditTask = viewModel::editTask, onReorderTasks = viewModel::reorderTasks,
                onReorderGroups = viewModel::reorderCategoryGroups, onReorderTasksBulk = viewModel::reorderTasksBulk,
                onDeleteTasksBulk = viewModel::deleteTasksBulk, onImportTasksJson = viewModel::importTasksFromJson,
                isRecording = isServiceRunning, elapsedSeconds = elapsedSeconds,
                onToggleRecording = toggleRecording, modifier = contentMod
            )
            MainTab.MEDIA -> TranscriptsTab(
                transcriptions = transcriptions, allTasks = noteTasks, transcribingIds = transcribingIds,
                processingAiIds = processingAiIds, defaultSttModel = userPreferences.selectedSttModel,
                defaultAiModel = userPreferences.selectedAiModel, searchQuery = searchQuery,
                onSearchQueryChange = viewModel::updateSearchQuery, onDeleteTranscription = viewModel::deleteTranscription,
                onRetranscribe = { id -> viewModel.retranscribeSegment(id) { ok, msg -> Toast.makeText(context, if (ok) "✅ Segment #$id transcribed!" else "⚠️ $msg", Toast.LENGTH_LONG).show() } },
                onRetranscribeWithModel = { id, modelId -> viewModel.retranscribeSegment(id, modelId) { ok, msg -> Toast.makeText(context, if (ok) "✅ Segment #$id transcribed!" else "⚠️ $msg", Toast.LENGTH_LONG).show() } },
                onReprocessAiWithModel = { id, aiId -> viewModel.reprocessAiTasks(id, aiId) { ok, msg -> Toast.makeText(context, if (ok) "✅ $msg" else "⚠️ $msg", Toast.LENGTH_LONG).show() } },
                onUpdateText = viewModel::updateTranscriptionText, onToggleTaskCompletion = viewModel::toggleTaskCompletion,
                onUpdateTaskDetails = viewModel::updateTaskDetails, onDeleteTask = viewModel::deleteTask,
                onMergeSession = { sid -> viewModel.mergeSessionTranscriptions(sid) { _, msg, _ -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } },
                onExportMedia = { viewModel.exportAllMedia { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } },
                onSyncMedia = { viewModel.syncStorageFilesWithDatabase { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } },
                onRunFlow = { sid, cid -> viewModel.runCompleteFlow(sid, cid, { s -> Toast.makeText(context, s, Toast.LENGTH_SHORT).show() }) { ok, msg -> Toast.makeText(context, if (ok) "✅ $msg" else "⚠️ $msg", Toast.LENGTH_LONG).show() } },
                isRecording = isServiceRunning, elapsedSeconds = elapsedSeconds, onToggleRecording = toggleRecording,
                onAbortRecording = { scope.launch { abortSegments = viewModel.getCurrentSessionSegments(); showAbortDialog = true } },
                recorderLayoutMode = userPreferences.recorderLayoutMode, inverseRecordingsSort = userPreferences.inverseRecordingsSort,
                mediaViewMode = userPreferences.mediaViewMode, onUpdateViewMode = viewModel::updateMediaViewMode,
                isHindi = isHindi, modifier = contentMod
            )
            MainTab.LOGS -> LogsTab(viewModel = viewModel, userPreferences = userPreferences, listState = logsListState, isHindi = isHindi, modifier = contentMod)
            MainTab.SETTINGS -> SettingsTab(viewModel = viewModel, userPreferences = userPreferences, listState = settingsListState, modifier = contentMod)
            else -> DumbHomeTab(
                viewModel = viewModel, isRecording = isServiceRunning, currentAmplitude = currentAmplitude,
                currentDb = currentDb, elapsedSeconds = elapsedSeconds, liveTranscript = liveTranscript,
                liveSttError = liveSttError, liveTranscriptState = liveTranscriptState, isSpeechDetected = isSpeechDetected,
                userPreferences = userPreferences, onToggleRecording = toggleBotRecording, modifier = contentMod
            )
        }

        if (showAbortDialog) {
            AbortSessionDialog(
                segments = abortSegments,
                defaultSelectionMode = userPreferences.defaultAbortSelection,
                onConfirmAbort = { ids ->
                    showAbortDialog = false
                    viewModel.abortRecordingSession(context, ids) { count ->
                        Toast.makeText(context, if (isHindi) "सत्र निरस्त किया गया। $count फ़ाइलें हटाई गईं।" else "Session aborted. $count audio chunks deleted.", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showAbortDialog = false },
                isHindi = isHindi
            )
        }
        if (showAiAskSheet) AiAskBottomSheet(viewModel = viewModel, onDismissRequest = { showAiAskSheet = false }, isHindi = isHindi)
        if (showWhatsNewDialog) {
            WhatsNewDialog(entriesToShow = releasesToShow, showAllHistoryOption = true, onDismiss = {
                showWhatsNewDialog = false
                viewModel.updateLastSeenVersionCode(AppConstants.VERSION_CODE)
            })
        }
        if (showPluginManagerSheet) {
            PluginManagerSheet(
                entries = pluginHealthEntries, disabledPluginIds = userPreferences.disabledPluginIds,
                pendingLanJobCount = pendingLanJobCount, isRefreshing = isCheckingPlugins,
                onRefresh = viewModel::refreshPluginHealth, onTogglePlugin = viewModel::togglePluginEnabled,
                onOpenSpeakers = { showPluginManagerSheet = false; showSpeakerNamingSheet = true },
                onOpenPendingJobs = { showPluginManagerSheet = false; viewModel.refreshPendingLanJobs(); showPendingLanJobsSheet = true },
                onOpenAskCache = { showPluginManagerSheet = false; showAskCacheSheet = true },
                onDismiss = { showPluginManagerSheet = false }
            )
        }
        if (showAskCacheSheet) AskCacheViewerSheet(viewModel = viewModel, onDismiss = { showAskCacheSheet = false })
        if (showSpeakerNamingSheet) SpeakerNamingSheet(
            speakers = speakerProfiles, onRenameSpeaker = viewModel::renameSpeaker,
            onMergeSpeaker = viewModel::mergeSpeakers, onDismiss = { showSpeakerNamingSheet = false }
        )
        if (showPendingLanJobsSheet) PendingLanJobsSheet(
            jobs = pendingLanJobs, isFlushing = isFlushingLanJobs,
            onFlushNow = { viewModel.flushPendingLanJobs { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() } },
            onDismiss = { showPendingLanJobsSheet = false }
        )
        if (showPermissionsQuickSheet) {
            PermissionsQuickSettingsSheet(
                isHindi = isHindi,
                onStateRefreshed = { onRefreshPermissions() },
                onDismiss = { onRefreshPermissions(); showPermissionsQuickSheet = false }
            )
        }
        val engagementManager = remember(context) { CommunityEngagementManager(context) }
        var activeEngagementPrompt by remember { mutableStateOf(EngagementPromptType.NONE) }
        LaunchedEffect(userPreferences.hasCompletedOnboarding, isServiceRunning) {
            activeEngagementPrompt = if (userPreferences.hasCompletedOnboarding && !isServiceRunning) {
                engagementManager.evaluatePrompt(isOnboardingActive = false, isVoiceOrRecordingActive = false)
            } else EngagementPromptType.NONE
        }
        if (activeEngagementPrompt != EngagementPromptType.NONE) {
            CommunityEngagementSheet(
                promptType = activeEngagementPrompt,
                onDismissMaybeLater = {
                    if (activeEngagementPrompt == EngagementPromptType.FEEDBACK) engagementManager.deferFeedbackMaybeLater()
                    else engagementManager.dismissSupportPermanently()
                    activeEngagementPrompt = EngagementPromptType.NONE
                },
                onDismissPermanently = {
                    if (activeEngagementPrompt == EngagementPromptType.FEEDBACK) engagementManager.dismissFeedbackPermanently()
                    else engagementManager.dismissSupportPermanently()
                    activeEngagementPrompt = EngagementPromptType.NONE
                }
            )
        }
    }
}
