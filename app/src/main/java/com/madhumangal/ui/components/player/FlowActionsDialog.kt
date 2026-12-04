package com.madhumangal.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@Composable
internal fun FlowActionsPopupDialog(
    isHindi: Boolean,
    isTranscribing: Boolean,
    isProcessingAi: Boolean,
    hasValidTranscript: Boolean,
    sttShortName: String,
    aiShortName: String,
    defaultSttModel: String,
    selectedSttModel: String,
    showSttModelMenu: Boolean,
    onShowSttModelMenuChange: (Boolean) -> Unit,
    onSelectSttModel: (String) -> Unit,
    onRunStt: () -> Unit,
    defaultAiModel: String,
    selectedAiModel: String,
    showAiModelMenu: Boolean,
    onShowAiModelMenuChange: (Boolean) -> Unit,
    onSelectAiModel: (String) -> Unit,
    onRunAi: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚡", fontSize = 18.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "अलग-अलग इंजन व मॉडल क्रियाएं" else "Individual Flow Actions & Models",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isHindi) {
                        "आप किसी विशिष्ट मॉडल से ट्रांसक्राइब या एआई नोट्स अलग से निकाल सकते हैं:"
                    } else {
                        "Run individual processing stages with specific models:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                // 1. Speech-to-Text Section
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isHindi) "1. स्पीच-टू-टेक्स्ट (STT)" else "1. Speech-to-Text (STT)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = PrimaryBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onRunStt,
                                enabled = !isTranscribing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (!hasValidTranscript) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1.3f)
                            ) {
                                Icon(
                                    imageVector = if (!hasValidTranscript) Icons.Default.AutoAwesome else Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = if (!hasValidTranscript) DarkBackground else PrimaryBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = when {
                                        isTranscribing -> if (isHindi) "जारी..." else "Transcribing..."
                                        !hasValidTranscript -> if (isHindi) "ट्रांसक्राइब" else "Transcribe"
                                        else -> if (isHindi) "पुनः ट्रांसक्राइब" else "Transcribe"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = if (!hasValidTranscript) DarkBackground else TextPrimary,
                                    fontSize = 11.sp
                                )
                            }

                            ModelSelectorDropdownButton(
                                shortLabel = sttShortName,
                                accentColor = PrimaryBlue,
                                enabled = !isTranscribing,
                                expanded = showSttModelMenu,
                                contentDescription = "Select STT Model",
                                entries = UserPreferences.AVAILABLE_STT_MODELS.map { ModelDropdownEntry(it.id, it.name) },
                                defaultModelId = defaultSttModel,
                                selectedModelId = selectedSttModel,
                                onExpand = { onShowSttModelMenuChange(true) },
                                onDismiss = { onShowSttModelMenuChange(false) },
                                onSelectEntry = { entry ->
                                    if (isSttModelInstalled(context, entry.id)) {
                                        onSelectSttModel(entry.id)
                                        onShowSttModelMenuChange(false)
                                        Toast.makeText(context, "Selected for chunk: ${entry.name}", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onShowSttModelMenuChange(false)
                                        Toast.makeText(
                                            context,
                                            "⚠️ ${entry.name} is not installed! Download it from Settings first.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                }

                // 2. AI Notes Section
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isHindi) "2. एआई नोट्स व कार्य निष्कर्षण" else "2. AI Notes & Task Extraction",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = AccentPurple
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onRunAi,
                                enabled = !isProcessingAi && hasValidTranscript,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentPurple.copy(alpha = 0.2f),
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1.3f)
                            ) {
                                if (isProcessingAi) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = AccentPurple
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Text("🤖", fontSize = 13.sp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = if (isProcessingAi) {
                                        if (isHindi) "कार्य निकाले जा रहे हैं..." else "Extracting..."
                                    } else {
                                        if (isHindi) "एआई विश्लेषण" else "AI Notes"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = AccentPurple,
                                    fontSize = 11.sp
                                )
                            }

                            ModelSelectorDropdownButton(
                                shortLabel = aiShortName,
                                accentColor = AccentPurple,
                                enabled = !isProcessingAi,
                                expanded = showAiModelMenu,
                                contentDescription = "Select AI Model",
                                entries = UserPreferences.AVAILABLE_AI_MODELS.map { ModelDropdownEntry(it.id, it.name) },
                                defaultModelId = defaultAiModel,
                                selectedModelId = selectedAiModel,
                                border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.6f)),
                                onExpand = { onShowAiModelMenuChange(true) },
                                onDismiss = { onShowAiModelMenuChange(false) },
                                onSelectEntry = { entry ->
                                    onSelectAiModel(entry.id)
                                    onShowAiModelMenuChange(false)
                                    Toast.makeText(context, "Selected AI: ${entry.name}", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isHindi) "बंद करें" else "Close",
                    color = PrimaryBlue,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        containerColor = SurfaceDark
    )
}
