package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.BuildConfig
import com.madhumangal.feedback.FeedbackCategory
import com.madhumangal.feedback.FeedbackEmailTrigger
import com.madhumangal.feedback.FeedbackLaunchResult
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuggestionsBoxDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(FeedbackCategory.FEATURE) }
    var message by remember { mutableStateOf("") }
    var includeDeviceInfo by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Text(
                text = if (isHindi) "सुझाव और फ़ीडबैक" else "Suggestions & Feedback",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isHindi) {
                        "शून्य नेटवर्क अनुमतियाँ — आपका संदेश सीधे आपके चुने हुए ऐप में खुलता है।"
                    } else {
                        "Zero permissions — your draft opens directly in your chosen app."
                    },
                    fontSize = 11.sp,
                    color = TextMuted
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FeedbackCategory.entries.forEach { category ->
                        val selected = selectedCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = category },
                            label = {
                                Text(
                                    text = if (isHindi) category.labelHi else category.label,
                                    fontSize = 11.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlue.copy(alpha = 0.22f),
                                selectedLabelColor = TextPrimary,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = {
                        Text(
                            text = if (isHindi) "अपना सुझाव या समस्या लिखें" else "Your suggestion or issue",
                            fontSize = 12.sp
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) {
                                "गैर-PII डिवाइस/संस्करण जानकारी जोड़ें"
                            } else {
                                "Include non-PII device & version info"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isHindi) {
                                "ऐप संस्करण, Android API स्तर और डिवाइस मॉडल (कोई व्यक्तिगत डेटा नहीं)"
                            } else {
                                "App version, Android API level, and device model only"
                            },
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = includeDeviceInfo,
                        onCheckedChange = { includeDeviceInfo = it }
                    )
                }

                Button(
                    onClick = {
                        when (
                            FeedbackEmailTrigger.launchEmail(
                                context = context,
                                category = selectedCategory,
                                message = message,
                                includeDeviceInfo = includeDeviceInfo
                            )
                        ) {
                            FeedbackLaunchResult.Launched -> onDismiss()
                            FeedbackLaunchResult.ClipboardFallback -> {
                                val msg = if (isHindi) {
                                    "ईमेल ऐप नहीं मिला — ड्राफ्ट व ${BuildConfig.FEEDBACK_EMAIL} कॉपी किया गया।"
                                } else {
                                    "No email app found — copied draft & ${BuildConfig.FEEDBACK_EMAIL} to clipboard."
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                            FeedbackLaunchResult.EmptyMessage -> {
                                val msg = if (isHindi) "कृपया पहले संदेश लिखें।" else "Please enter a message first."
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                            FeedbackLaunchResult.NoHandlerFound -> {
                                val msg = if (isHindi) "ईमेल ऐप उपलब्ध नहीं है।" else "No email client available."
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "ईमेल भेजें (${BuildConfig.FEEDBACK_EMAIL})" else "Email (${BuildConfig.FEEDBACK_EMAIL})",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }

                OutlinedButton(
                    onClick = {
                        val res = FeedbackEmailTrigger.launchTelegramCommunity(
                            context = context,
                            category = selectedCategory,
                            message = message,
                            includeDeviceInfo = includeDeviceInfo
                        )
                        if (res == FeedbackLaunchResult.NoHandlerFound) {
                            val msg = if (isHindi) "Telegram या ब्राउज़र नहीं मिला।" else "No Telegram app or browser found."
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        } else if (message.isNotBlank()) {
                            val msg = if (isHindi) "ड्राफ्ट क्लिपबोर्ड पर कॉपी किया गया — Telegram में पेस्ट करें।" else "Draft copied to clipboard — paste in Telegram."
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Forum, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "Telegram समुदाय (t.me/fossrevive)" else "Telegram Community (t.me/fossrevive)",
                        fontSize = 12.sp,
                        color = TextPrimary
                    )
                }

                OutlinedButton(
                    onClick = {
                        when (
                            FeedbackEmailTrigger.launchGitHubIssue(
                                context = context,
                                category = selectedCategory,
                                message = message,
                                includeDeviceInfo = includeDeviceInfo
                            )
                        ) {
                            FeedbackLaunchResult.Launched -> onDismiss()
                            FeedbackLaunchResult.EmptyMessage -> {
                                val msg = if (isHindi) "कृपया पहले संदेश लिखें।" else "Please enter a message first."
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                            else -> {
                                val msg = if (isHindi) "ब्राउज़र उपलब्ध नहीं है।" else "No browser available to open GitHub."
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.BugReport, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "GitHub Issue (प्री-फ़िल्ड)" else "Pre-filled GitHub Issue",
                        fontSize = 12.sp,
                        color = TextPrimary
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "बंद करें" else "Close", color = TextMuted)
            }
        }
    )
}
