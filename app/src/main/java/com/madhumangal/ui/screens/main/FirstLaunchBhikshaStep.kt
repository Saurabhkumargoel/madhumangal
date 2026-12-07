package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val SAMPLE_BHIKSHA_JSON = """{
  "schema": "bhiksha_pattern_v1",
  "locale": "en-IN",
  "intent": "REMINDER_CREATE",
  "scrubbed_utterance": "remind me to <TASK> at <TIME>",
  "audio_included": false,
  "pii_scrubbed": true
}"""

@Composable
internal fun WizardStepBhiksha(
    state: FirstLaunchWizardState,
    onToggleShare: (Boolean) -> Unit,
    onBack: () -> Unit,
    onFinishOffline: () -> Unit,
    onFinishShare: () -> Unit
) {
    var showPreviewDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF111824),
            border = BorderStroke(1.dp, WizardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BhikshaMonkBowlIllustration(modifier = Modifier.size(96.dp))
                Text(
                    text = "Help Madhumangal Learn (Optional Bhiksha)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = WizardTextPrimary
                )
                Text(
                    text = "Madhumangal works 100% offline by default. If you choose to opt in, only anonymized command structures are shared — never your name, numbers, contacts, or audio.",
                    fontSize = 11.sp,
                    color = WizardTextSecondary
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF111824),
            border = BorderStroke(1.dp, WizardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share Scrubbed Patterns",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WizardTextPrimary
                    )
                    Text(
                        text = "Default OFF · Zero network traffic unless enabled",
                        fontSize = 10.sp,
                        color = WizardTextSecondary
                    )
                }
                Switch(
                    checked = state.shareCommunityPatterns,
                    onCheckedChange = onToggleShare
                )
            }
        }

        OutlinedButton(
            onClick = { showPreviewDialog = true },
            border = BorderStroke(1.dp, WizardBorder),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp)
        ) {
            Text("Preview Exact JSON", fontSize = 11.sp, color = WizardAccent)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onFinishOffline,
                border = BorderStroke(1.dp, WizardBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Stay 100% Offline", fontSize = 11.sp, color = WizardTextPrimary, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onFinishShare,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WizardAccent),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Share Scrubbed Patterns", fontSize = 11.sp, color = Color(0xFF07090E), fontWeight = FontWeight.Bold)
            }
        }

        TextButton(onClick = onBack, modifier = Modifier.defaultMinSize(minHeight = 36.dp)) {
            Text("← Back", color = WizardTextSecondary, fontSize = 12.sp)
        }
    }

    if (showPreviewDialog) {
        AlertDialog(
            onDismissRequest = { showPreviewDialog = false },
            title = { Text("Exact Scrubbed Payload", fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Zero names, phone numbers, or audio leave your device:",
                        fontSize = 11.sp,
                        color = WizardTextSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF07090E),
                        border = BorderStroke(1.dp, WizardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = SAMPLE_BHIKSHA_JSON,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = WizardEmerald,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreviewDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun BhikshaMonkBowlIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val saffron = Color(0xFFF59E0B)
        val sky = Color(0xFF38BDF8)
        val stroke = Stroke(width = w * 0.045f, cap = StrokeCap.Round)

        // Subtle halo behind monk
        drawCircle(
            color = saffron.copy(alpha = 0.14f),
            radius = w * 0.42f,
            center = Offset(w * 0.5f, h * 0.48f)
        )
        // Monk head
        drawCircle(
            color = saffron,
            radius = w * 0.12f,
            center = Offset(w * 0.5f, h * 0.28f),
            style = stroke
        )
        // Monk robe shoulders
        val robePath = Path().apply {
            moveTo(w * 0.28f, h * 0.64f)
            quadraticBezierTo(w * 0.5f, h * 0.40f, w * 0.72f, h * 0.64f)
        }
        drawPath(path = robePath, color = saffron, style = stroke)

        // Begging bowl (Bhiksha patra)
        drawArc(
            color = sky,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.56f),
            size = Size(w * 0.40f, h * 0.28f),
            style = stroke
        )
        drawLine(
            color = sky,
            start = Offset(w * 0.30f, h * 0.70f),
            end = Offset(w * 0.70f, h * 0.70f),
            strokeWidth = w * 0.04f,
            cap = StrokeCap.Round
        )
    }
}
