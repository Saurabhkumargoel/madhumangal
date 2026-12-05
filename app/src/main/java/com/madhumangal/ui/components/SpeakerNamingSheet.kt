package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.core.database.SpeakerProfile
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val OledSheetBrush = Brush.verticalGradient(
    colors = listOf(Color(0xFF0F141C), Color(0xFF07090E))
)
private val SlateBorder = Color(0xFF222F3E)
private val CardFill = Color(0xFF111822)
private val AccentEmerald = Color(0xFF10B981)

/**
 * Bottom sheet for inspecting detected [SpeakerProfile] clusters (`SPEAKER_001`, sample count,
 * last seen) with 2-tap rename or merge into an existing named speaker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeakerNamingSheet(
    speakers: List<SpeakerProfile>,
    onRenameSpeaker: (speakerId: Long, newLabel: String) -> Unit,
    onMergeSpeaker: (sourceId: Long, targetId: Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0F141C),
        contentColor = TextPrimary,
        modifier = modifier
    ) {
        SpeakerNamingSheetContent(
            speakers = speakers,
            onRenameSpeaker = onRenameSpeaker,
            onMergeSpeaker = onMergeSpeaker,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun SpeakerNamingSheetContent(
    speakers: List<SpeakerProfile>,
    onRenameSpeaker: (speakerId: Long, newLabel: String) -> Unit,
    onMergeSpeaker: (sourceId: Long, targetId: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSpeakerId by remember { mutableStateOf<Long?>(null) }
    var draftName by remember { mutableStateOf("") }
    val namedTargets = remember(speakers) {
        speakers.filter { !it.label.startsWith("SPEAKER_", ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(OledSheetBrush)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Detected Speakers",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tap a cluster to rename or merge into a named speaker",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Done", color = TextPrimary, fontSize = 12.sp)
            }
        }

        if (speakers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No speaker clusters detected yet.",
                    color = TextMuted,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(speakers, key = { it.id }) { profile ->
                    val isSelected = selectedSpeakerId == profile.id
                    val mergeTargets = (namedTargets.ifEmpty { speakers })
                        .filter { it.id != profile.id }
                    SpeakerClusterCard(
                        profile = profile,
                        isSelected = isSelected,
                        draftName = if (isSelected) draftName else "",
                        mergeTargets = mergeTargets,
                        onSelect = {
                            selectedSpeakerId = if (isSelected) null else profile.id
                            draftName = if (profile.label.startsWith("SPEAKER_", ignoreCase = true)) "" else profile.label
                        },
                        onDraftNameChange = { draftName = it },
                        onSaveRename = {
                            val trimmed = draftName.trim()
                            if (trimmed.isNotEmpty()) {
                                onRenameSpeaker(profile.id, trimmed)
                                selectedSpeakerId = null
                            }
                        },
                        onMergeInto = { targetId ->
                            onMergeSpeaker(profile.id, targetId)
                            selectedSpeakerId = null
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeakerClusterCard(
    profile: SpeakerProfile,
    isSelected: Boolean,
    draftName: String,
    mergeTargets: List<SpeakerProfile>,
    onSelect: () -> Unit,
    onDraftNameChange: (String) -> Unit,
    onSaveRename: () -> Unit,
    onMergeInto: (Long) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CardFill,
        border = BorderStroke(1.dp, if (isSelected) AccentEmerald else SlateBorder),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onSelect)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (profile.isSelf) "${profile.label} (You)" else profile.label,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${profile.sampleCount} samples • Last seen ${formatLastSeen(profile.updatedAtMs)}",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = if (isSelected) "Close" else "Edit",
                    color = AccentEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (isSelected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = onDraftNameChange,
                        singleLine = true,
                        label = { Text("Speaker name", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onSaveRename,
                        enabled = draftName.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Save", color = Color.White, fontSize = 13.sp)
                    }
                }

                if (mergeTargets.isNotEmpty()) {
                    Text(
                        text = "Or merge into:",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        mergeTargets.forEach { target ->
                            OutlinedButton(
                                onClick = { onMergeInto(target.id) },
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text(
                                    text = target.label,
                                    color = TextPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatLastSeen(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Unknown"
    val formatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    return formatter.format(Date(timestampMs))
}
