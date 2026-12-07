package com.madhumangal.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.data.UserPreferences
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.ui.viewmodel.ModelDownloadProgress
import com.madhumangal.ui.viewmodel.ModelDownloadStatus

private val WizardBgBrush = Brush.verticalGradient(listOf(Color(0xFF0F141C), Color(0xFF07090E)))

@Composable
fun FirstLaunchWizardDialog(
    initialIsHindi: Boolean,
    downloadedModels: Set<String>,
    modelDownloadStates: Map<String, ModelDownloadProgress>,
    onStartOfflineModelDownload: (modelId: String) -> Unit,
    onCancelOfflineModelDownload: (modelId: String) -> Unit,
    onComplete: (FirstLaunchWizardCompletion) -> Unit
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(FirstLaunchWizardReducer.initial(initialIsHindi)) }
    val targetVoskModelId = FirstLaunchWizardReducer.recommendedOfflineVoskModel(state.appLanguage)
    val downloadProgress = modelDownloadStates[targetVoskModelId]
    val isVoskInstalledOnDisk = remember(targetVoskModelId, downloadedModels, downloadProgress?.status) {
        downloadedModels.contains(targetVoskModelId) ||
            downloadProgress?.status == ModelDownloadStatus.COMPLETED ||
            VoskSTTEngine.ModelStatus.isInstalled(
                context,
                if (targetVoskModelId == UserPreferences.STT_MODEL_VOSK_EN_IN) {
                    VoskSTTEngine.MODEL_DIR_EN_IN
                } else {
                    VoskSTTEngine.MODEL_DIR_NAME
                }
            )
    }

    var isMicGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    LaunchedEffect(Unit) {
        isMicGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isMicGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> isMicGranted = granted }

    Dialog(onDismissRequest = { /* Modal first-launch wizard */ }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F141C),
            border = BorderStroke(1.dp, WizardBorder),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .background(WizardBgBrush)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WizardStepHeader(step = state.step, isHindi = state.appLanguage == "hi")

                when (state.step) {
                    FirstLaunchStep.LANGUAGE_AND_NAME -> WizardStepLanguageAndName(
                        state = state,
                        onSelectLanguage = { state = FirstLaunchWizardReducer.selectLanguage(state, it) },
                        onUpdateName = { state = FirstLaunchWizardReducer.updateAssistantName(state, it) },
                        onNext = { state = FirstLaunchWizardReducer.goNext(state) }
                    )
                    FirstLaunchStep.OFFLINE_MODEL -> WizardStepOfflineModel(
                        state = state,
                        targetModelId = targetVoskModelId,
                        isInstalled = isVoskInstalledOnDisk,
                        downloadProgress = downloadProgress,
                        onStartDownload = {
                            state = FirstLaunchWizardReducer.markOfflineModelRequested(state)
                            onStartOfflineModelDownload(targetVoskModelId)
                        },
                        onSkip = {
                            if (downloadProgress?.status == ModelDownloadStatus.DOWNLOADING) {
                                onCancelOfflineModelDownload(targetVoskModelId)
                            }
                            state = FirstLaunchWizardReducer.skipOfflineModelAndAdvance(state)
                        },
                        onBack = { state = FirstLaunchWizardReducer.goBack(state) },
                        onNext = { state = FirstLaunchWizardReducer.goNext(state) }
                    )
                    FirstLaunchStep.READY_AND_MODE -> WizardStepReadyAndMode(
                        state = state,
                        isMicGranted = isMicGranted,
                        isOfflineModelReady = isVoskInstalledOnDisk,
                        onSelectMode = { state = FirstLaunchWizardReducer.selectOperatingMode(state, it) },
                        onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onBack = { state = FirstLaunchWizardReducer.goBack(state) },
                        onFinish = { state = FirstLaunchWizardReducer.goNext(state) }
                    )
                    FirstLaunchStep.COMMUNITY_BHIKSHA -> WizardStepBhiksha(
                        state = state,
                        onToggleShare = { enabled ->
                            state = FirstLaunchWizardReducer.setShareCommunityPatterns(state, enabled)
                        },
                        onBack = { state = FirstLaunchWizardReducer.goBack(state) },
                        onFinishOffline = {
                            val offlineState = FirstLaunchWizardReducer.setShareCommunityPatterns(state, false)
                            onComplete(FirstLaunchWizardReducer.buildCompletion(offlineState, isVoskInstalledOnDisk))
                        },
                        onFinishShare = {
                            val shareState = FirstLaunchWizardReducer.setShareCommunityPatterns(state, true)
                            onComplete(FirstLaunchWizardReducer.buildCompletion(shareState, isVoskInstalledOnDisk))
                        }
                    )
                }
            }
        }
    }
}
