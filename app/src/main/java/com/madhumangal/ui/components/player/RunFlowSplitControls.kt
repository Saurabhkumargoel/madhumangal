package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@Composable
internal fun AudioActionRow(
    isTranscribing: Boolean,
    isProcessingAi: Boolean,
    taskCount: Int,
    isHindi: Boolean,
    onConfirmRunFlow: () -> Unit,
    onOpenFlowOptions: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenTasks: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isBusy = isTranscribing || isProcessingAi
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (!isBusy) AccentPurple else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier
                .weight(1.5f)
                .height(38.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(enabled = !isBusy, onClick = onConfirmRunFlow)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTranscribing) {
                                if (isHindi) "ट्रांसक्राइब..." else "Transcribing..."
                            } else {
                                if (isHindi) "कार्य..." else "Extracting..."
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    } else {
                        Text("⚡", fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isHindi) "फ्लो चलाएं" else "Run Flow",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight(0.6f)
                        .background(Color.White.copy(alpha = 0.3f))
                )

                Box(
                    modifier = Modifier
                        .width(30.dp)
                        .fillMaxHeight()
                        .clickable(enabled = !isBusy, onClick = onOpenFlowOptions),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = "Flow Options",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onOpenNotes,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.6f)),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = if (isHindi) "नोट्स" else "Notes",
                color = PrimaryBlue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        OutlinedButton(
            onClick = onOpenTasks,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                if (taskCount > 0) Color(0xFF10B981) else TextMuted.copy(alpha = 0.5f)
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .height(38.dp)
        ) {
            Text("📋", fontSize = 12.sp)
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = if (taskCount > 0) {
                    "$taskCount " + (if (isHindi) "कार्य" else "Tasks")
                } else {
                    if (isHindi) "कार्य" else "Tasks"
                },
                color = if (taskCount > 0) Color(0xFF10B981) else TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun RunFlowConfirmDialog(
    sttShortName: String,
    aiShortName: String,
    isHindi: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚡", fontSize = 18.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "फ्लो चलाने की पुष्टि करें" else "Confirm Run Flow",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHindi) {
                        "क्या आप इस टुकड़े पर पूरी एआई और ट्रांसक्रिप्शन पाइपलाइन चलाना चाहते हैं?"
                    } else {
                        "Run complete AI and speech processing pipeline on this audio slice?"
                    },
                    fontSize = 13.sp,
                    color = TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RunFlowStepItem(
                            if (isHindi) "वाक् प्रतिलेखन ($sttShortName)" else "Speech-to-Text ($sttShortName)"
                        )
                        RunFlowStepItem(
                            if (isHindi) "एआई नोट्स व सारांश ($aiShortName)" else "AI Notes & Summary ($aiShortName)"
                        )
                        RunFlowStepItem(
                            if (isHindi) "कार्य एवं कार्य-सूचियां" else "Action Items & Tasks"
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = if (isHindi) "अभी चलाएं" else "Run Now",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "रद्द करें" else "Cancel", color = TextMuted)
            }
        },
        containerColor = SurfaceDark,
        tonalElevation = 6.dp
    )
}

@Composable
private fun RunFlowStepItem(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("✓", color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, fontSize = 12.sp, color = TextPrimary)
    }
}
