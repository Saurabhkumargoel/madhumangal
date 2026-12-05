package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.AudioPlayerCard
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TranscriptsTab(
    transcriptions: List<TranscriptionWithAudio>,
    allTasks: List<NoteTask> = emptyList(),
    transcribingIds: Set<Long> = emptySet(),
    processingAiIds: Set<Long> = emptySet(),
    defaultSttModel: String = UserPreferences.STT_MODEL_VOSK_HINDI,
    defaultAiModel: String = UserPreferences.AI_MODEL_LOCAL_TINY,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onDeleteTranscription: (Long) -> Unit,
    onRetranscribe: (Long) -> Unit = {},
    onRetranscribeWithModel: (Long, String) -> Unit = { _, _ -> },
    onReprocessAiWithModel: (Long, String) -> Unit = { _, _ -> },
    onUpdateText: (Long, String) -> Unit = { _, _ -> },
    onToggleTaskCompletion: (Long, Boolean) -> Unit = { _, _ -> },
    onUpdateTaskDetails: (Long, String, String, String, Int) -> Unit = { _, _, _, _, _ -> },
    onDeleteTask: (Long) -> Unit = {},
    onMergeSession: (String) -> Unit = {},
    onExportMedia: () -> Unit = {},
    onSyncMedia: () -> Unit = {},
    onRunFlow: (sessionId: String?, chunkId: Long?) -> Unit = { _, _ -> },
    isRecording: Boolean = false,
    elapsedSeconds: Long = 0L,
    onToggleRecording: () -> Unit = {},
    onAbortRecording: () -> Unit = {},
    recorderLayoutMode: String = "BOTH_TABS",
    inverseRecordingsSort: Boolean = true,
    mediaViewMode: String = "DETAILED",
    onUpdateViewMode: (String) -> Unit = {},
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    val orderedTranscriptions = remember(transcriptions, inverseRecordingsSort) {
        if (inverseRecordingsSort) transcriptions.sortedByDescending { it.timestampMillis }
        else transcriptions.sortedBy { it.timestampMillis }
    }
    val groupedSessions = remember(orderedTranscriptions) {
        orderedTranscriptions.groupBy { item ->
            item.sessionId.ifBlank {
                val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(item.timestampMillis))
                "session_legacy_$dateTag"
            }
        }.toList()
    }
    var currentViewMode by remember(mediaViewMode) { mutableStateOf(mediaViewMode) }
    var expandedSessions by remember(groupedSessions) { mutableStateOf(groupedSessions.map { it.first }.toSet()) }
    val allExpanded = expandedSessions.size == groupedSessions.size && groupedSessions.isNotEmpty()

    Column(modifier = modifier.fillMaxSize().background(DarkBackground).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(if (isHindi) "रिकॉर्डिंग और मीडिया" else "Recordings & Media", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(if (isHindi) "सभी ऑडियो टुकड़े, वाक् प्रतिलेखन व फ़ाइलें" else "All audio chunks, transcriptions & saved markdown files", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onSyncMedia, modifier = Modifier.size(42.dp).background(AccentPurple.copy(alpha = 0.15f), RoundedCornerShape(10.dp))) {
                    Icon(Icons.Default.Refresh, contentDescription = "Scan & Sync Files", tint = AccentPurple, modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = onExportMedia, modifier = Modifier.size(42.dp).background(PrimaryBlue.copy(alpha = 0.15f), RoundedCornerShape(10.dp))) {
                    Icon(Icons.Default.DriveFileMove, contentDescription = "Export All Media", tint = PrimaryBlue, modifier = Modifier.size(22.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(if (isHindi) "प्रतिलेखन खोजें..." else "Search transcriptions...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = PrimaryBlue) },
            trailingIcon = { if (searchQuery.isNotEmpty()) IconButton(onClick = { onSearchQueryChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted) } },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = SurfaceDark, unfocusedContainerColor = SurfaceDark, focusedBorderColor = PrimaryBlue, unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (transcriptions.isNotEmpty()) {
            Button(onClick = { onRunFlow(null, null) }, colors = ButtonDefaults.buttonColors(containerColor = AccentPurple), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text("⚡", fontSize = 15.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isHindi) "सभी को ट्रांसक्राइब और प्रोसेस करें" else "Transcribe & Process All (Chronological Flow)", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (groupedSessions.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isHindi) "📁 ${groupedSessions.size} सत्र • ${transcriptions.size} टुकड़े" else "📁 ${groupedSessions.size} Sessions • ${transcriptions.size} Audio Chunks", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), border = BorderStroke(1.dp, CardBorder)) {
                        Row(modifier = Modifier.padding(2.dp)) {
                            listOf("LIST" to (if (isHindi) "≡ सूची" else "≡ List"), "GRID" to (if (isHindi) "⊞ ग्रिड" else "⊞ Grid"), "DETAILED" to (if (isHindi) "☰ विवरण" else "☰ Detail")).forEach { (mode, label) ->
                                val isSel = currentViewMode == mode
                                Surface(shape = RoundedCornerShape(6.dp), color = if (isSel) PrimaryBlue else Color.Transparent, modifier = Modifier.clickable { currentViewMode = mode; onUpdateViewMode(mode) }) {
                                    Text(label, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal, color = if (isSel) DarkBackground else TextSecondary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        onClick = { expandedSessions = if (allExpanded) emptySet() else groupedSessions.map { it.first }.toSet() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(if (allExpanded) (if (isHindi) "समेटें 🔼" else "Collapse 🔼") else (if (isHindi) "खोलें 🔽" else "Expand 🔽"), color = PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))

        if (transcriptions.isEmpty()) {
            TranscriptsEmptyState(searchQuery, isHindi, onSyncMedia, Modifier.weight(1f))
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                groupedSessions.forEach { (sessionId, sessionChunks) ->
                    val isExpanded = expandedSessions.contains(sessionId)
                    val orderedChunks = if (inverseRecordingsSort) sessionChunks.sortedByDescending { it.timestampMillis } else sessionChunks.sortedBy { it.timestampMillis }

                    stickyHeader(key = "header_$sessionId") {
                        TranscriptSessionStickyHeader(
                            sessionId = sessionId,
                            sessionChunks = sessionChunks,
                            isExpanded = isExpanded,
                            isHindi = isHindi,
                            onToggleExpand = { expandedSessions = if (isExpanded) expandedSessions - sessionId else expandedSessions + sessionId },
                            onRunFlow = { onRunFlow(sessionId, null) },
                            onMergeSession = { onMergeSession(sessionId) }
                        )
                    }

                    if (isExpanded) {
                        when (currentViewMode) {
                            "LIST" -> items(orderedChunks, key = { "chunk_list_${it.id}" }) { chunk ->
                                CompactAudioPlayerRow(chunk, onDeleteTranscription, onRetranscribe, { onRunFlow(sessionId, it) }, isHindi, Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                            "GRID" -> items(orderedChunks.chunked(2), key = { pair -> "grid_${pair.joinToString("_") { it.id.toString() }}" }) { pair ->
                                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { chunk ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            GridAudioPlayerCard(chunk, transcribingIds.contains(chunk.id), processingAiIds.contains(chunk.id), onDeleteTranscription, onRetranscribe, { onRunFlow(sessionId, it) }, isHindi)
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                            else -> items(orderedChunks, key = { "chunk_det_${it.id}" }) { chunk ->
                                val chunkTasks = remember(allTasks, chunk.id) { allTasks.filter { it.transcriptionId == chunk.id } }
                                AudioPlayerCard(
                                    transcription = chunk, tasks = chunkTasks, isTranscribing = transcribingIds.contains(chunk.id), isProcessingAi = processingAiIds.contains(chunk.id),
                                    defaultSttModel = defaultSttModel, defaultAiModel = defaultAiModel, onDelete = onDeleteTranscription, onRetranscribe = onRetranscribe,
                                    onRetranscribeWithModel = onRetranscribeWithModel, onReprocessAiWithModel = onReprocessAiWithModel, onUpdateText = onUpdateText,
                                    onToggleTaskCompletion = onToggleTaskCompletion, onUpdateTaskDetails = onUpdateTaskDetails, onDeleteTask = onDeleteTask,
                                    onRunFlow = { onRunFlow(sessionId, it) }, isHindi = isHindi, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (recorderLayoutMode != "DEDICATED_TAB_ONLY") {
            Spacer(modifier = Modifier.height(8.dp))
            TranscriptsBottomRecorderBar(isRecording, elapsedSeconds, isHindi, onToggleRecording, onAbortRecording)
        }
    }
}
