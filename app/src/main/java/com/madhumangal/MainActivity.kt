package com.madhumangal

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.madhumangal.assist.FloatingAssistBubbleService
import com.madhumangal.assist.MadhumangalVoiceInteractionSession
import com.madhumangal.assist.ScreenCaptureManager
import com.madhumangal.assist.ScreenQrOcrProcessor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.madhumangal.ui.components.ModeAndPersonalizationStrip
import com.madhumangal.ui.screens.MainScreen
import com.madhumangal.ui.theme.MadhumangalTheme
import com.madhumangal.ui.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val screenCaptureManager by lazy { ScreenCaptureManager(this) }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            screenCaptureManager.captureOnce(
                resultCode = result.resultCode,
                data = data,
                onCaptured = { bitmap ->
                    val scanResult = ScreenQrOcrProcessor.processBitmap(bitmap)
                    ScreenQrOcrProcessor.routeToAssistant(
                        result = scanResult,
                        voiceAssistantManager = (applicationContext as MadhumangalApplication).voiceAssistantManager
                    )
                },
                onError = { msg ->
                    (applicationContext as MadhumangalApplication).voiceAssistantManager.speak(msg)
                }
            )
        }
    }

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

        if (viewModel.userPreferences.value.hasCompletedOnboarding) {
            checkAndRequestPermissions()
        }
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
                val isHindi = userPreferences.appLanguage.startsWith("hi")

                Column(modifier = Modifier.fillMaxSize()) {
                    ModeAndPersonalizationStrip(
                        operatingMode = userPreferences.operatingMode,
                        isPersonalizedEnabled = userPreferences.isPersonalizedModeEnabled,
                        isHindi = isHindi,
                        onSelectMode = { viewModel.updateOperatingMode(it) },
                        onTogglePersonalized = { viewModel.updatePersonalizedModeEnabled(it) },
                        onProcessBatchNow = { viewModel.triggerRecordBatchProcessNow() },
                        pendingJobsCount = pendingLanJobCount,
                        onOpenPlugins = { pluginManagerTrigger++ },
                        onOpenPendingJobs = { pendingJobsTrigger++ }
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
                            pendingJobsTrigger = pendingJobsTrigger
                        )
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
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    (applicationContext as MadhumangalApplication).voiceAssistantManager.activateAssistantMode(speakPrompt = false)
                    viewModel.startRecordingService(this)
                }
            }
            FloatingAssistBubbleService.ACTION_SCAN -> {
                screenCaptureLauncher.launch(screenCaptureManager.createScreenCaptureIntent())
            }
            FloatingAssistBubbleService.ACTION_ASK -> {
                (applicationContext as MadhumangalApplication).voiceAssistantManager.activateAssistantMode(speakPrompt = true)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            com.madhumangal.util.AppLogger.logSafeExit()
        }
    }
}
