package com.madhumangal.ui.components

import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.NoteTask
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.SurfaceDark
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AudioPlayerCard(
    transcription: TranscriptionWithAudio,
    tasks: List<NoteTask> = emptyList(),
    isTranscribing: Boolean = false,
    isProcessingAi: Boolean = false,
    defaultSttModel: String = UserPreferences.STT_MODEL_VOSK_HINDI,
    defaultAiModel: String = UserPreferences.AI_MODEL_LOCAL_TINY,
    onDelete: (Long) -> Unit,
    onRetranscribe: (Long) -> Unit = {},
    onRetranscribeWithModel: (Long, String) -> Unit = { _, _ -> },
    onReprocessAiWithModel: (Long, String) -> Unit = { _, _ -> },
    onUpdateText: (Long, String) -> Unit = { _, _ -> },
    onToggleTaskCompletion: (Long, Boolean) -> Unit = { _, _ -> },
    onUpdateTaskDetails: (Long, String, String, String, Int) -> Unit = { _, _, _, _, _ -> },
    onDeleteTask: (Long) -> Unit = {},
    onRunFlow: (Long) -> Unit = {},
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var isPlaying by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showSttModelMenu by remember { mutableStateOf(false) }
    var showAiModelMenu by remember { mutableStateOf(false) }
    var showFlowActionsPopup by remember { mutableStateOf(false) }

    var selectedSttModel by remember(defaultSttModel) { mutableStateOf(defaultSttModel) }
    var selectedAiModel by remember(defaultAiModel) { mutableStateOf(defaultAiModel) }
    val sttShortName = sttShortNameFor(selectedSttModel)
    val aiShortName = aiShortNameFor(selectedAiModel)

    var showFileViewerDialog by remember { mutableStateOf(false) }
    var showRunFlowConfirmDialog by remember { mutableStateOf(false) }
    var showTasksDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<NoteTask?>(null) }
    var editTextValue by remember { mutableStateOf(transcription.text) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var currentPositionMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember {
        mutableIntStateOf((transcription.durationSeconds * 1000).coerceAtLeast(1000))
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val mp = mediaPlayer
            if (mp != null) {
                try {
                    currentPositionMs = mp.currentPosition
                    if (mp.duration > 0) totalDurationMs = mp.duration
                } catch (_: Exception) {
                }
            }
            delay(100)
        }
    }

    val file = remember(transcription.filePath) { File(transcription.filePath) }
    val audioExists = remember(file) { file.exists() }
    val fileName = remember(file) { file.name }
    val formattedTime = remember(transcription.timestampMillis) {
        formatAudioTimestamp(transcription.timestampMillis)
    }

    val isFailed = transcription.segmentStatus == AudioSegment.STATUS_FAILED ||
        ErrorSeverityClassifier.isError(transcription.text)
    val isPlaceholder = isPlaceholderTranscript(transcription.text)
    val hasValidTranscript = transcription.text.isNotBlank() && !isPlaceholder && !isFailed

    fun togglePlay() {
        if (!audioExists) {
            Toast.makeText(context, "Audio file not found", Toast.LENGTH_SHORT).show()
            return
        }
        if (isPlaying) {
            mediaPlayer?.pause()
            isPlaying = false
        } else {
            try {
                if (mediaPlayer == null) {
                    mediaPlayer = MediaPlayer().apply {
                        setDataSource(transcription.filePath)
                        prepare()
                        setOnCompletionListener {
                            isPlaying = false
                            currentPositionMs = 0
                        }
                    }
                }
                mediaPlayer?.start()
                isPlaying = true
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(context, "Playback error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    DisposableEffect(transcription.filePath) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CardBorder))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            AudioCardHeader(
                formattedTime = formattedTime,
                durationSeconds = transcription.durationSeconds,
                overlapSeconds = transcription.overlapSeconds,
                fileName = fileName,
                onCopy = {
                    val textToCopy = if (isPlaceholder) {
                        "Audio Recording: $fileName (${transcription.durationSeconds}s)"
                    } else {
                        transcription.text
                    }
                    clipboardManager.setText(AnnotatedString(textToCopy))
                    Toast.makeText(context, "Copied transcription to clipboard", Toast.LENGTH_SHORT).show()
                },
                onDelete = { onDelete(transcription.id) }
            )

            Spacer(modifier = Modifier.height(10.dp))

            AudioActionRow(
                isTranscribing = isTranscribing,
                isProcessingAi = isProcessingAi,
                taskCount = tasks.size,
                isHindi = isHindi,
                onConfirmRunFlow = { showRunFlowConfirmDialog = true },
                onOpenFlowOptions = { showFlowActionsPopup = true },
                onOpenNotes = { showFileViewerDialog = true },
                onOpenTasks = { showTasksDialog = true }
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (isFailed) {
                AudioFailedErrorBox(
                    errorText = transcription.text.removePrefix("[ERROR]").trim(),
                    isHindi = isHindi,
                    onRetryClick = { showFlowActionsPopup = true }
                )
            } else if (hasValidTranscript) {
                AudioTranscriptBox(
                    text = transcription.text,
                    isHindi = isHindi,
                    onEditClick = {
                        editTextValue = transcription.text
                        showEditDialog = true
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (audioExists) {
                AudioPlaybackControls(
                    transcriptionId = transcription.id,
                    filePath = transcription.filePath,
                    isPlaying = isPlaying,
                    currentPositionMs = currentPositionMs,
                    totalDurationMs = totalDurationMs,
                    onSeekTo = { targetMs ->
                        mediaPlayer?.seekTo(targetMs)
                        currentPositionMs = targetMs
                    },
                    onTogglePlay = { togglePlay() },
                    onSeekBy = { deltaMs ->
                        val base = mediaPlayer?.currentPosition ?: currentPositionMs
                        val target = (base + deltaMs).coerceIn(0, totalDurationMs)
                        mediaPlayer?.seekTo(target)
                        currentPositionMs = target
                    }
                )
            }
        }
    }

    if (showRunFlowConfirmDialog) {
        RunFlowConfirmDialog(
            sttShortName = sttShortName,
            aiShortName = aiShortName,
            isHindi = isHindi,
            onConfirm = {
                showRunFlowConfirmDialog = false
                Toast.makeText(
                    context,
                    if (isHindi) "फ्लो चल रहा है..." else "Running complete flow for this chunk...",
                    Toast.LENGTH_SHORT
                ).show()
                onRunFlow(transcription.id)
            },
            onDismiss = { showRunFlowConfirmDialog = false }
        )
    }

    if (showFlowActionsPopup) {
        FlowActionsPopupDialog(
            isHindi = isHindi,
            isTranscribing = isTranscribing,
            isProcessingAi = isProcessingAi,
            hasValidTranscript = hasValidTranscript,
            sttShortName = sttShortName,
            aiShortName = aiShortName,
            defaultSttModel = defaultSttModel,
            selectedSttModel = selectedSttModel,
            showSttModelMenu = showSttModelMenu,
            onShowSttModelMenuChange = { showSttModelMenu = it },
            onSelectSttModel = { selectedSttModel = it },
            onRunStt = {
                showFlowActionsPopup = false
                Toast.makeText(context, "Transcribing with $sttShortName...", Toast.LENGTH_SHORT).show()
                onRetranscribeWithModel(transcription.id, selectedSttModel)
            },
            defaultAiModel = defaultAiModel,
            selectedAiModel = selectedAiModel,
            showAiModelMenu = showAiModelMenu,
            onShowAiModelMenuChange = { showAiModelMenu = it },
            onSelectAiModel = { selectedAiModel = it },
            onRunAi = {
                showFlowActionsPopup = false
                Toast.makeText(context, "Extracting notes & tasks via $aiShortName...", Toast.LENGTH_SHORT).show()
                onReprocessAiWithModel(transcription.id, selectedAiModel)
            },
            onDismiss = { showFlowActionsPopup = false }
        )
    }

    if (showFileViewerDialog) {
        TranscriptFileViewerDialog(
            transcription = transcription,
            fileName = fileName,
            onDismiss = { showFileViewerDialog = false }
        )
    }

    if (showTasksDialog) {
        AudioTasksDialog(
            transcription = transcription,
            fileName = fileName,
            formattedTime = formattedTime,
            tasks = tasks,
            onToggleTaskCompletion = onToggleTaskCompletion,
            onEditTask = { editingTask = it },
            onDeleteTask = onDeleteTask,
            onDismiss = { showTasksDialog = false }
        )
    }

    editingTask?.let { taskToEdit ->
        EditTaskDialog(
            task = taskToEdit,
            onSave = onUpdateTaskDetails,
            onDismiss = { editingTask = null }
        )
    }

    if (showEditDialog) {
        EditTranscriptionDialog(
            value = editTextValue,
            onValueChange = { editTextValue = it },
            onSave = {
                onUpdateText(transcription.id, editTextValue)
                showEditDialog = false
                Toast.makeText(context, "Transcription updated", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showEditDialog = false }
        )
    }
}
