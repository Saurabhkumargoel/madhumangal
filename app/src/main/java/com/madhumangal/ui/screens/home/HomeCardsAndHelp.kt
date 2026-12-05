package com.madhumangal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.ErrorSeverityClassifier
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import java.util.Locale

/**
 * Transformable container holding the live speech transcript card and assistant response card.
 */
@Composable
fun HomeMessageCards(
    isRecording: Boolean,
    liveTranscript: String,
    isSpeechDetected: Boolean,
    lastAiResponse: String?,
    isBotSpeaking: Boolean,
    botDisplayName: String,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    onSilenceBot: () -> Unit,
    modifier: Modifier = Modifier,
    liveSttError: String? = null
) {
    val effectiveScale = userPreferences.homeCardScale.coerceIn(0.5f, 3.0f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = effectiveScale
                scaleY = effectiveScale
                translationX = userPreferences.homeCardOffsetX
                translationY = userPreferences.homeCardOffsetY
                transformOrigin = TransformOrigin.Center
            },
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val hasLiveError = !liveSttError.isNullOrBlank() || (isRecording && ErrorSeverityClassifier.isError(liveTranscript))
        if (hasLiveError || (isRecording && liveTranscript.isNotBlank())) {
            val liveBorder = if (hasLiveError) ErrorSeverityClassifier.ErrorRed else CardBorder
            val liveSurface = if (hasLiveError) ErrorSeverityClassifier.ErrorSurfaceTint else SurfaceDark.copy(alpha = 0.9f)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = liveSurface),
                border = BorderStroke(1.dp, liveBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when {
                                hasLiveError -> if (isHindi) "वाक् पहचान त्रुटि" else "STT ERROR"
                                isHindi -> "लाइव आवाज़ ट्रांसक्रिप्ट"
                                else -> "LIVE SPEECH"
                            },
                            color = if (hasLiveError) ErrorSeverityClassifier.ErrorRed else PrimaryBlue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        if (isSpeechDetected && !hasLiveError) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(PrimaryBlue)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = liveSttError?.takeIf { it.isNotBlank() } ?: liveTranscript,
                        color = if (hasLiveError) ErrorSeverityClassifier.ErrorRed else TextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = lastAiResponse != null || isBotSpeaking,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val isAiError = lastAiResponse != null && ErrorSeverityClassifier.isError(lastAiResponse)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isAiError) ErrorSeverityClassifier.ErrorSurfaceTint else SurfaceDark
                ),
                border = BorderStroke(
                    width = 1.5.dp,
                    color = when {
                        isAiError -> ErrorSeverityClassifier.ErrorRed
                        isBotSpeaking -> AccentPurple
                        else -> CardBorder
                    }
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = if (isAiError) ErrorSeverityClassifier.ErrorRed else AccentPurple,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "$botDisplayName उत्तर" else "${botDisplayName.uppercase(Locale.ROOT)} RESPONSE",
                                color = if (isAiError) ErrorSeverityClassifier.ErrorRed else AccentPurple,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                        }

                        if (isBotSpeaking) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ActiveRed.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, ActiveRed.copy(alpha = 0.4f)),
                                modifier = Modifier.clickable { onSilenceBot() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VolumeOff,
                                        contentDescription = "Silence",
                                        tint = ActiveRed,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isHindi) "रोकें" else "Hush / Silence",
                                        color = ActiveRed,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = lastAiResponse ?: "",
                        color = if (isAiError) ErrorSeverityClassifier.ErrorRed else TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }
    }
}

/**
 * Footer hint banner displaying the dynamic wake phrase and 15-second continuous listening note.
 */
@Composable
fun HomeQuickHintFooter(
    botDisplayName: String,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark.copy(alpha = 0.5f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isHindi) "💡 संकेत: \"$botDisplayName\" कहें (जैसे: \"$botDisplayName, अभी क्या टाइम हुआ है?\")"
                else "💡 Trigger: Say \"$botDisplayName, what time is it?\" or ask follow-ups naturally",
                color = TextSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isHindi) "🎙️ रिकॉर्डिंग कभी बंद नहीं होगी, बोलते समय भी सुनता रहेगा।"
                else "🎙️ Continuous listening: 15s conversational window active on wake word.",
                color = TextMuted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Interactive help dialog showing voice interaction instructions and clickable sample prompts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeHelpDialog(
    botDisplayName: String,
    isHindi: Boolean,
    onAskPrompt: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.HelpOutline,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "$botDisplayName गाइड व निर्देश" else "$botDisplayName Guide & Instructions",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isHindi) "🎙️ बातचीत कैसे करें:" else "🎙️ How to Talk with $botDisplayName:",
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue,
                    fontSize = 13.sp
                )
                Text(
                    text = if (isHindi)
                        "• केंद्र में स्थित वॉइस बटन को दबाएं या सीधे \"$botDisplayName\" कहें।\n• बॉट जब बोल रहा हो, आप बीच में बात करके उसे रोक (Interrupt) सकते हैं।\n• एक्टिव विंडो में अगला सवाल बिना \"$botDisplayName\" कहे सीधे पूछें।"
                    else
                        "• Tap the central voice orb or say \"$botDisplayName\" anytime.\n• You can interrupt the bot while it is speaking simply by speaking.\n• During the active window, ask follow-up questions directly without repeating \"$botDisplayName\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isHindi) "💡 उदाहरण सवाल (टैप करके पूछें):" else "💡 Example Prompts (Tap to ask):",
                    fontWeight = FontWeight.Bold,
                    color = AccentPurple,
                    fontSize = 13.sp
                )

                val promptSuggestions = if (isHindi) listOf(
                    "🔔 मुझे याद दिलाना कल 10 बजे मीटिंग है" to "मुझे याद दिलाना कल 10 बजे मीटिंग है",
                    "⏰ समय क्या है?" to "समय क्या है?",
                    "📅 आज क्या तारीख है?" to "आज क्या तारीख है?",
                    "🔋 बैटरी कितनी है?" to "बैटरी कितनी है?"
                ) else listOf(
                    "🔔 Remind me tomorrow 10am meeting" to "Remind me tomorrow at 10 AM for meeting",
                    "⏰ What's the time?" to "What is the time?",
                    "📅 What's the date?" to "What is the date?",
                    "🔋 Battery level?" to "Battery level?"
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    promptSuggestions.forEach { (label, prompt) ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF141923),
                            border = BorderStroke(1.dp, Color(0xFF263346)),
                            modifier = Modifier.clickable {
                                onDismiss()
                                onAskPrompt(prompt)
                            }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "समझ गया" else "Got It", color = PrimaryBlue, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceDark
    )
}
