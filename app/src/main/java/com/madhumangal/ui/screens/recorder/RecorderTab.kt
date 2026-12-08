package com.madhumangal.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.ModelValidationResult
import com.madhumangal.data.UserPreferences
import com.madhumangal.stt.VoskSTTEngine
import com.madhumangal.ui.components.AbortSessionDialog
import com.madhumangal.ui.components.AudioWaveformVisualizer
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecorderTab(
    viewModel: MainViewModel,
    isServiceRunning: Boolean,
    currentAmplitude: Float,
    currentDb: Int,
    elapsedSeconds: Long,
    liveTranscript: String,
    createdSegmentsCount: Int,
    isSpeechDetected: Boolean,
    @Suppress("UNUSED_PARAMETER") statusMessage: String,
    userPreferences: UserPreferences,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
    liveSttError: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = userPreferences.appLanguage == "hi"
    var validationError by remember { mutableStateOf<ModelValidationResult?>(null) }
    var showAbortDialog by remember { mutableStateOf(false) }
    var abortSegments by remember { mutableStateOf<List<AudioSegment>>(emptyList()) }
    var showMissingModelDialog by remember { mutableStateOf(false) }

    fun triggerAbortDialog() {
        scope.launch {
            abortSegments = viewModel.getCurrentSessionSegments()
            showAbortDialog = true
        }
    }

    if (showAbortDialog) {
        AbortSessionDialog(
            segments = abortSegments,
            defaultSelectionMode = userPreferences.defaultAbortSelection,
            onConfirmAbort = { idsToDelete ->
                showAbortDialog = false
                viewModel.abortRecordingSession(context, idsToDelete) { count ->
                    Toast.makeText(context, if (isHindi) "सत्र निरस्त: $count फ़ाइलें हटाई गईं।" else "Session aborted. $count chunks deleted.", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showAbortDialog = false },
            isHindi = isHindi
        )
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { viewModel.importAudioFile(it) { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } }
    }

    val isVoskModelSelected = userPreferences.selectedSttModel.startsWith("vosk")
    val isVoskInstalled = remember(userPreferences.downloadedModels) {
        VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_NAME) ||
            VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_EN_IN) ||
            VoskSTTEngine.ModelStatus.isInstalled(context, VoskSTTEngine.MODEL_DIR_HINDI_LARGE)
    }
    val modelDownloadStates by viewModel.modelDownloadStates.collectAsState()
    val voskDownload = modelDownloadStates[UserPreferences.STT_MODEL_VOSK_HINDI]

    val onStartRecordingAttempt = {
        if (isVoskModelSelected && !isVoskInstalled) {
            showMissingModelDialog = true
        } else {
            val validation = viewModel.validateCurrentModel(context)
            if (validation is ModelValidationResult.Valid) {
                if (!userPreferences.allowBackgroundBotListening) {
                    (context.applicationContext as? com.madhumangal.MadhumangalApplication)
                        ?.voiceAssistantManager
                        ?.setBotListeningSessionActive(false)
                }
                onRequestPermission()
                viewModel.startRecordingService(context)
            } else {
                validationError = validation
            }
        }
    }

    val pulseScale by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1.0f,
        targetValue = if (isServiceRunning) 1.22f else 1.0f,
        animationSpec = infiniteRepeatable(animation = tween(900, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "pulseScale"
    )

    val formattedTimer = remember(elapsedSeconds) {
        val h = elapsedSeconds / 3600; val m = (elapsedSeconds % 3600) / 60; val s = elapsedSeconds % 60
        if (h > 0) String.format("%02d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
    }
    val qualityLabel = when (userPreferences.sampleRate) {
        UserPreferences.QUALITY_TINIEST -> if (isHindi) "8 kHz (न्यूनतम)" else "8 kHz (Tiniest)"
        UserPreferences.QUALITY_SPEECH -> if (isHindi) "16 kHz (ध्वनि)" else "16 kHz (Speech)"
        UserPreferences.QUALITY_STANDARD -> "22.05 kHz"
        else -> if (isHindi) "44.1 kHz (एचडी)" else "44.1 kHz (HD)"
    }
    val activeModelName = when (userPreferences.selectedSttModel) {
        UserPreferences.STT_MODEL_VOSK_HINDI -> "Vosk Hindi"
        UserPreferences.STT_MODEL_VOSK_HINDI_LARGE -> "Vosk Hindi (Large)"
        UserPreferences.STT_MODEL_VOSK_EN_IN -> "Vosk Indian English"
        UserPreferences.STT_MODEL_CLOUD_GEMINI -> "Gemini Cloud"
        else -> "Google Speech"
    }

    Column(
        modifier = modifier.fillMaxSize().background(DarkBackground).padding(horizontal = 20.dp, vertical = 12.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Madhumangal", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(if (isHindi) "$qualityLabel • ${userPreferences.bufferLengthSeconds}s टुकड़े" else "$qualityLabel • ${userPreferences.bufferLengthSeconds}s Chunks", style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
            }
            Surface(shape = RoundedCornerShape(20.dp), color = if (isServiceRunning) ActiveRed.copy(alpha = 0.25f) else SurfaceDark, border = BorderStroke(1.5.dp, if (isServiceRunning) ActiveRed else CardBorder)) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = if (isServiceRunning) ActiveRed else TextMuted, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isServiceRunning) (if (isHindi) "लाइव रिकॉर्डिंग" else "RECORDING LIVE") else (if (isHindi) "तैयार" else "STANDBY"), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (isServiceRunning) ActiveRed else TextMuted)
                }
            }
        }

        if (isVoskModelSelected) {
            Spacer(modifier = Modifier.height(14.dp))
            RecorderVoskStatusBanner(isVoskInstalled, isServiceRunning, voskDownload, isHindi) {
                viewModel.downloadModel(UserPreferences.STT_MODEL_VOSK_HINDI)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (isServiceRunning) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formattedTimer, fontSize = 46.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = if (isSpeechDetected) PrimaryBlue else TextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VolumeUp, contentDescription = "Sound Level", tint = if (isSpeechDetected) PrimaryBlue else TextMuted, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "$currentDb dB • ${if (isSpeechDetected) "आवाज सक्रिय 🎤" else "शांत"}" else "$currentDb dB • ${if (isSpeechDetected) "Voice Active 🎤" else "Ambient / Silence"}",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (isSpeechDetected) PrimaryBlue else TextMuted
                    )
                }
            }
        } else {
            Text(if (isHindi) "निरंतर सुनने के लिए नीचे 'रिकॉर्डिंग शुरू करें' दबाएं" else "Tap Start Recording below to begin continuous listening", style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(vertical = 12.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))
        AudioWaveformVisualizer(amplitude = currentAmplitude, isRecording = isServiceRunning)
        Spacer(modifier = Modifier.height(24.dp))

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(150.dp)) {
            if (isServiceRunning) Box(modifier = Modifier.size(150.dp).scale(pulseScale).background(ActiveRed.copy(alpha = 0.25f), CircleShape))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(115.dp)
                    .background(if (isServiceRunning) Brush.radialGradient(listOf(ActiveRed, Color(0xFF991B1B))) else Brush.radialGradient(listOf(PrimaryBlue, AccentPurple)), CircleShape)
                    .combinedClickable(
                        onClick = { if (isServiceRunning) viewModel.stopRecordingService(context) else onStartRecordingAttempt() },
                        onLongClick = { if (isServiceRunning) triggerAbortDialog() }
                    )
            ) { Icon(if (isServiceRunning) Icons.Default.Stop else Icons.Default.Mic, contentDescription = "Record Toggle", tint = TextPrimary, modifier = Modifier.size(52.dp)) }
        }

        Spacer(modifier = Modifier.height(16.dp))
        if (isServiceRunning) {
            Row(modifier = Modifier.fillMaxWidth(0.85f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { viewModel.stopRecordingService(context) }, colors = ButtonDefaults.buttonColors(containerColor = ActiveRed), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                    Icon(Icons.Default.Stop, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "रोकें" else "STOP", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                }
                Button(onClick = { triggerAbortDialog() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D)), border = BorderStroke(1.dp, ActiveRed), shape = RoundedCornerShape(14.dp), modifier = Modifier.height(48.dp)) {
                    Text(if (isHindi) "🚫 निरस्त" else "🚫 ABORT", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                }
            }
        } else {
            Button(onClick = { onStartRecordingAttempt() }, colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(0.75f).height(48.dp)) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isHindi) "रिकॉर्डिंग शुरू करें" else "START RECORDING", fontWeight = FontWeight.Bold, color = DarkBackground, fontSize = 15.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = { audioPickerLauncher.launch("audio/*") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(0.75f).height(42.dp), border = BorderStroke(1.dp, CardBorder)) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (isHindi) "📁 ऑडियो फ़ाइल चुनें" else "📁 Files for Audio Source", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }

        Spacer(modifier = Modifier.height(24.dp))
        RecorderLiveTranscriptCard(isServiceRunning, liveTranscript, liveSttError, activeModelName, userPreferences.bufferLengthSeconds, isHindi)
        Spacer(modifier = Modifier.height(18.dp))
        RecorderSessionStatsCard(userPreferences, createdSegmentsCount, isHindi)
    }

    validationError?.let { err ->
        RecorderValidationDialog(
            err = err,
            isHindi = isHindi,
            onDismiss = { validationError = null },
            onAutoFixAndRecord = { suggested -> viewModel.updateSttModel(suggested); validationError = null; onRequestPermission(); viewModel.startRecordingService(context) },
            onDownloadMissing = { modelId -> viewModel.downloadModel(modelId); validationError = null; Toast.makeText(context, "Download started!", Toast.LENGTH_SHORT).show() },
            onPickAudioFile = { validationError = null; audioPickerLauncher.launch("audio/*") }
        )
    }
    if (showMissingModelDialog) {
        RecorderMissingModelDialog(
            isHindi = isHindi,
            onDismiss = { showMissingModelDialog = false },
            onDownloadAndRecord = { showMissingModelDialog = false; viewModel.downloadModel(UserPreferences.STT_MODEL_VOSK_HINDI); onRequestPermission(); viewModel.startRecordingService(context) },
            onRecordAudioOnly = { showMissingModelDialog = false; onRequestPermission(); viewModel.startRecordingService(context) }
        )
    }
}
