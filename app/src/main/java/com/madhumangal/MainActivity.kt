package com.madhumangal

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.madhumangal.assist.ExternalAssistantTriggerCoordinator
import com.madhumangal.assist.FloatingAssistBubbleService
import com.madhumangal.assist.FloatingBubbleState
import com.madhumangal.assist.MadhumangalVoiceInteractionSession
import com.madhumangal.assist.ScreenScanAction
import com.madhumangal.assist.ScreenScanCaptureMode
import com.madhumangal.assist.ScreenScanCoordinator
import com.madhumangal.assist.ScreenScanIntent
import com.madhumangal.assist.ScreenScanOverlayService
import com.madhumangal.assist.ShizukuStartupPermissionCoordinator
import com.madhumangal.core.audio.AudioRecordingState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.madhumangal.ui.components.ModeAndPersonalizationStrip
import com.madhumangal.ui.permissions.PermissionQuickStateEvaluator
import com.madhumangal.ui.screens.FirstLaunchSetupScreen
import com.madhumangal.ui.screens.MainScreen
import com.madhumangal.ui.theme.MadhumangalTheme
import com.madhumangal.ui.viewmodel.MainViewModel
import com.madhumangal.util.AppConstants
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var launchedInAssistantMode = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val recordAudioGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: false
        if (recordAudioGranted) {
            val vm = (applicationContext as MadhumangalApplication).voiceAssistantManager
            if (vm.isBotListeningAllowed) {
                vm.setBotListeningSessionActive(true)
            }
            viewModel.startRecordingService(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            com.madhumangal.util.AppLogger.startNewSession(this)
        }
        ExternalAssistantTriggerCoordinator.bindApplicationContext(applicationContext)
        ShizukuStartupPermissionCoordinator.shared.onAppStartup(applicationContext)

        if (viewModel.userPreferences.value.hasCompletedOnboarding) {
            checkAndRequestPermissions()
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (ScreenScanOverlayService.instance != null) {
                    ScreenScanOverlayService.dismissOverlay(this@MainActivity)
                    return
                }
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        })
        handleAssistOrBubbleIntent(intent)

        setContent {
            val userPreferences by viewModel.userPreferences.collectAsState()
            MadhumangalTheme(
                themeName = userPreferences.activeTheme,
                customThemeJson = userPreferences.customThemeJson,
                fontScale = userPreferences.fontScale,
                fontMode = userPreferences.fontMode
            ) {
                val isServiceRunning by viewModel.isServiceRunning.collectAsState()
                val currentAmplitude by viewModel.currentAmplitude.collectAsState()
                val currentDb by viewModel.currentDb.collectAsState()
                val elapsedSeconds by viewModel.elapsedSeconds.collectAsState()
                val liveTranscript by viewModel.liveTranscript.collectAsState()
                val createdSegmentsCount by viewModel.createdSegmentsCount.collectAsState()
                val isSpeechDetected by viewModel.isSpeechDetected.collectAsState()
                val statusMessage by viewModel.statusMessage.collectAsState()
                val pendingLanJobCount by viewModel.pendingLanJobCount.collectAsState()
                var pluginManagerTrigger by remember { mutableIntStateOf(0) }
                var pendingJobsTrigger by remember { mutableIntStateOf(0) }
                var permissionsTrigger by remember { mutableIntStateOf(0) }
                var permissionTick by remember { mutableIntStateOf(0) }
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val obs = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) permissionTick++
                    }
                    lifecycleOwner.lifecycle.addObserver(obs)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
                }
                val permissionQuickState = remember(permissionTick) {
                    PermissionQuickStateEvaluator.evaluate(this@MainActivity)
                }
                val isHindi = userPreferences.appLanguage.startsWith("hi")

                if (!userPreferences.hasCompletedOnboarding) {
                    FirstLaunchSetupScreen(
                        initialIsHindi = isHindi,
                        onComplete = { completion ->
                            viewModel.updateAppLanguage(completion.appLanguage)
                            viewModel.updateAiLanguage(completion.aiLanguage)
                            viewModel.updateLanguage(completion.speechLanguage)
                            viewModel.updateCustomBotName(completion.assistantName)
                            viewModel.updateSettingsMode(completion.settingsMode)
                            viewModel.updateOperatingMode(completion.operatingMode)
                            viewModel.updateSttModel(completion.selectedSttModel)
                            viewModel.updateLastSeenVersionCode(AppConstants.VERSION_CODE)
                            viewModel.completeOnboarding()
                            permissionTick++
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        ModeAndPersonalizationStrip(
                            operatingMode = userPreferences.operatingMode,
                            isPersonalizedEnabled = userPreferences.isPersonalizedModeEnabled,
                            isHindi = isHindi,
                            onSelectMode = { viewModel.updateOperatingMode(it) },
                            onTogglePersonalized = { viewModel.updatePersonalizedModeEnabled(it) },
                            onProcessBatchNow = { viewModel.triggerRecordBatchProcessNow() },
                            pendingJobsCount = pendingLanJobCount,
                            ungrantedPermissionsCount = permissionQuickState.ungrantedCount,
                            onOpenPlugins = { pluginManagerTrigger++ },
                            onOpenPendingJobs = { pendingJobsTrigger++ },
                            onOpenPermissions = { permissionsTrigger++ }
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            MainScreen(
                                viewModel = viewModel,
                                isServiceRunning = isServiceRunning,
                                currentAmplitude = currentAmplitude,
                                currentDb = currentDb,
                                elapsedSeconds = elapsedSeconds,
                                liveTranscript = liveTranscript,
                                createdSegmentsCount = createdSegmentsCount,
                                isSpeechDetected = isSpeechDetected,
                                statusMessage = statusMessage,
                                onRequestPermission = { checkAndRequestPermissions() },
                                pluginManagerTrigger = pluginManagerTrigger,
                                pendingJobsTrigger = pendingJobsTrigger,
                                permissionsTrigger = permissionsTrigger,
                                onRefreshPermissions = { permissionTick++ }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val permissionsToRequest = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    override fun onResume() {
        super.onResume()
        ExternalAssistantTriggerCoordinator.shared.onTriggeredAppClosed()
        if (!com.madhumangal.audio.AudioRecordingState.isRunning.value) {
            com.madhumangal.audio.AudioRecordingService.cancelRemnantNotification(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAssistOrBubbleIntent(intent)
    }

    private fun handleAssistOrBubbleIntent(intent: Intent?) {
        if (intent == null) return
        val isAssist = intent.action == Intent.ACTION_ASSIST ||
            intent.getBooleanExtra(MadhumangalVoiceInteractionSession.EXTRA_ASSIST_LAUNCH, false)
        if (isAssist) {
            launchedInAssistantMode = true
            val voiceManager = (applicationContext as MadhumangalApplication).voiceAssistantManager
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                voiceManager.activateAssistantMode(speakPrompt = false)
                viewModel.startRecordingService(this)
            }
            val assistText = intent.getStringExtra(MadhumangalVoiceInteractionSession.EXTRA_ASSIST_TEXT)
            if (!assistText.isNullOrBlank()) {
                voiceManager.handleQueryText("Screen context:\n$assistText")
            }
            return
        }

        when (intent.getStringExtra(FloatingAssistBubbleService.EXTRA_BUBBLE_ACTION)) {
            FloatingAssistBubbleService.ACTION_LISTEN -> {
                launchedInAssistantMode = true
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    (applicationContext as MadhumangalApplication).voiceAssistantManager.activateAssistantMode(speakPrompt = false)
                    viewModel.startRecordingService(this)
                }
            }
            FloatingAssistBubbleService.ACTION_SCAN,
            FloatingAssistBubbleService.ACTION_SCREEN_CAPTURE,
            FloatingAssistBubbleService.ACTION_SCREEN_RECORD -> {
                val action = intent.getStringExtra(FloatingAssistBubbleService.EXTRA_BUBBLE_ACTION)
                val captureMode = when (action) {
                    FloatingAssistBubbleService.ACTION_SCREEN_CAPTURE -> ScreenScanCaptureMode.ACCESSIBILITY_ONLY
                    FloatingAssistBubbleService.ACTION_SCREEN_RECORD -> ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL
                    else -> ScreenScanCaptureMode.AUTO
                }
                val voiceManager = (applicationContext as MadhumangalApplication).voiceAssistantManager
                ScreenScanCoordinator.triggerHandsFreeScan(
                    context = applicationContext,
                    scanIntent = ScreenScanIntent(
                        action = if (action == FloatingAssistBubbleService.ACTION_SCREEN_CAPTURE) ScreenScanAction.READ_AND_OVERLAY else ScreenScanAction.SCAN_AND_OVERLAY,
                        shouldSpeakSummary = voiceManager.currentPreferences.autoSpeakOnScreenCapture,
                        prioritizeQr = action != FloatingAssistBubbleService.ACTION_SCREEN_CAPTURE,
                        matchedPhrase = "bubble_$action",
                        captureMode = captureMode
                    ),
                    voiceAssistantManager = voiceManager
                )
            }
            FloatingAssistBubbleService.ACTION_ASK -> {
                launchedInAssistantMode = true
                (applicationContext as MadhumangalApplication).voiceAssistantManager.activateAssistantMode(speakPrompt = true)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !isFinishing && launchedInAssistantMode &&
            ExternalAssistantTriggerCoordinator.shared.canShowAssistantOverlay()
        ) {
            val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
            val isListening = AudioRecordingState.isRunning.value || vm?.isBotListeningSessionActive?.value == true
            if (isListening && Settings.canDrawOverlays(this) && !FloatingBubbleState.isActive.value) {
                FloatingAssistBubbleService.start(applicationContext)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            ShizukuStartupPermissionCoordinator.shared.releaseListener()
            com.madhumangal.util.AppLogger.logSafeExit()
        }
    }
}
