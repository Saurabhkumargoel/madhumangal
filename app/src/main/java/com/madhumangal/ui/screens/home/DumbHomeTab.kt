package com.madhumangal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.madhumangal.core.audio.LiveTranscriptState
import com.madhumangal.data.ActionPosition
import com.madhumangal.data.BotCustomAction
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.viewmodel.MainViewModel

/**
 * Minimalist Smart Voice Assistant home tab:
 * - Single master toggle for continuous background listening & transcribing.
 * - Real-time conversational voice assistant driven by dynamic [UserPreferences.customBotName].
 * - Active 15-second follow-up window after wake word so subsequent speech is naturally answered.
 * - Instant on-device voice answers for Time, Date, Battery, and Reminders via TTS.
 * - Developer Mode Custom Action Studio & Layout Inspector when enabled.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DumbHomeTab(
    viewModel: MainViewModel,
    isRecording: Boolean,
    currentAmplitude: Float,
    currentDb: Int,
    elapsedSeconds: Long,
    liveTranscript: String,
    isSpeechDetected: Boolean,
    userPreferences: UserPreferences,
    onToggleRecording: () -> Unit,
    modifier: Modifier = Modifier,
    liveSttError: String? = null,
    liveTranscriptState: LiveTranscriptState = LiveTranscriptState()
) {
    val isHindi = userPreferences.appLanguage == "hi"
    val botDisplayName = remember(userPreferences.customBotName) {
        userPreferences.customBotName.trim().ifBlank { "Assistant" }
    }

    val voiceController = rememberHomeVoiceController(
        viewModel = viewModel,
        isRecording = isRecording,
        currentAmplitude = currentAmplitude,
        currentDb = currentDb,
        liveTranscript = liveTranscript,
        isSpeechDetected = isSpeechDetected,
        userPreferences = userPreferences,
        onToggleRecording = onToggleRecording
    )

    val isMicMuted by viewModel.isMicMuted.collectAsState()
    val conversationEntries by viewModel.assistantConversationEntries.collectAsState()
    var showStudioDialog by remember { mutableStateOf(false) }
    var showDevLayoutInspector by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }

    val customActions = remember(userPreferences.botCustomActions) {
        BotCustomAction.parseList(userPreferences.botCustomActions)
    }
    val headerActions = remember(customActions) { customActions.filter { it.position == ActionPosition.HEADER } }
    val quickActions = remember(customActions) { customActions.filter { it.position == ActionPosition.QUICK_ACTIONS } }
    val bottomActions = remember(customActions) { customActions.filter { it.position == ActionPosition.BOTTOM } }
    val floatingActions = remember(customActions) { customActions.filter { it.position == ActionPosition.FLOATING } }

    val backgroundBrush = when (userPreferences.homeTheme) {
        UserPreferences.HOME_THEME_MIDNIGHT -> Brush.verticalGradient(listOf(Color(0xFF0A1224), Color(0xFF040814)))
        UserPreferences.HOME_THEME_EMERALD -> Brush.verticalGradient(listOf(Color(0xFF071B14), Color(0xFF030D08)))
        UserPreferences.HOME_THEME_CARBON -> Brush.verticalGradient(listOf(Color(0xFF14151A), Color(0xFF090A0C)))
        else -> Brush.verticalGradient(listOf(Color(0xFF0F141C), Color(0xFF07090E)))
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HomeHeader(
                botDisplayName = botDisplayName,
                userPreferences = userPreferences,
                isRecording = isRecording,
                elapsedSeconds = elapsedSeconds,
                isWaitingForFollowUpQuery = voiceController.isWaitingForFollowUpQuery,
                activeWindowSecondsRemaining = voiceController.activeWindowSecondsRemaining,
                headerActions = headerActions,
                isHindi = isHindi,
                onShowHelp = { showHelpDialog = true },
                onExecuteCustomAction = { voiceController.executeCustomAction(it) }
            )

            Spacer(modifier = Modifier.height(24.dp))

            VoiceOrbSection(
                isRecording = isRecording,
                currentAmplitude = currentAmplitude,
                currentDb = currentDb,
                isSpeechDetected = isSpeechDetected,
                isBotSpeaking = voiceController.isBotSpeaking,
                isAiThinking = voiceController.isAiThinking,
                isWaitingForFollowUpQuery = voiceController.isWaitingForFollowUpQuery,
                activeWindowSecondsRemaining = voiceController.activeWindowSecondsRemaining,
                botDisplayName = botDisplayName,
                isHindi = isHindi,
                userPreferences = userPreferences,
                onToggleRecording = onToggleRecording,
                isMicMuted = isMicMuted,
                onToggleMuteMic = viewModel::toggleAssistantMicMute,
                onStopListening = viewModel::stopAssistantListening,
                onInterruptAi = { voiceController.interruptAi() }
            )

            if (quickActions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickActions.forEach { action ->
                        CustomActionButton(
                            action = action,
                            onClick = { voiceController.executeCustomAction(action) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            HomeMessageCards(
                isRecording = isRecording,
                liveTranscript = liveTranscript,
                liveTranscriptState = liveTranscriptState,
                liveSttError = liveSttError,
                isSpeechDetected = isSpeechDetected,
                lastAiResponse = voiceController.lastAiResponse,
                isBotSpeaking = voiceController.isBotSpeaking,
                botDisplayName = botDisplayName,
                userPreferences = userPreferences,
                isHindi = isHindi,
                onSilenceBot = { voiceController.silenceBot() }
            )

            AssistantSessionHistoryCard(
                entries = conversationEntries,
                botDisplayName = botDisplayName,
                isHindi = isHindi
            )

            if (bottomActions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    bottomActions.forEach { action ->
                        CustomActionButton(
                            action = action,
                            onClick = { voiceController.executeCustomAction(action) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            HomeQuickHintFooter(
                botDisplayName = botDisplayName,
                isHindi = isHindi
            )
        }

        if (userPreferences.isDeveloperMode) {
            HomeDevFabCluster(
                floatingActions = floatingActions,
                botDisplayName = botDisplayName,
                onExecuteCustomAction = { voiceController.executeCustomAction(it) },
                onOpenInspector = { showDevLayoutInspector = true },
                onOpenStudio = { showStudioDialog = true },
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        if (showDevLayoutInspector) {
            DevLayoutInspectorDialog(
                userPreferences = userPreferences,
                onUpdateOrbScale = { viewModel.updateOrbScale(it) },
                onUpdateOrbOffset = { x, y -> viewModel.updateOrbOffset(x, y) },
                onUpdateHomeCardLayout = { s, u, x, y -> viewModel.updateHomeCardLayout(s, u, x, y) },
                onDismiss = { showDevLayoutInspector = false },
                isHindi = isHindi
            )
        }

        if (showStudioDialog) {
            MadhuStudioDialog(
                initialActions = customActions,
                onSaveActions = { updated ->
                    viewModel.updateBotCustomActions(BotCustomAction.serializeList(updated))
                },
                onDismiss = { showStudioDialog = false }
            )
        }

        if (showHelpDialog) {
            HomeHelpDialog(
                botDisplayName = botDisplayName,
                isHindi = isHindi,
                onAskPrompt = { voiceController.handleQueryText(it) },
                onDismiss = { showHelpDialog = false }
            )
        }
    }
}
