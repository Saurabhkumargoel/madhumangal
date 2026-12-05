package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.core.audio.LiveMicArbiter
import com.madhumangal.core.audio.LiveTranscriptState
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.ErrorSeverityClassifier
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

/**
 * Auto-scrolling Live Transcript Card on Home showing committed sentences,
 * real-time streaming partial speech, active STT engine badge, and error state.
 */
@Composable
fun LiveTranscriptCard(
    isRecording: Boolean,
    liveTranscript: String,
    liveTranscriptState: LiveTranscriptState,
    liveSttError: String?,
    isSpeechDetected: Boolean,
    userPreferences: UserPreferences,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val activeError = liveSttError?.takeIf { it.isNotBlank() }
        ?: liveTranscriptState.errorText?.takeIf { it.isNotBlank() }
    val hasLiveError = activeError != null ||
        (isRecording && ErrorSeverityClassifier.isError(liveTranscript))

    val committed = liveTranscriptState.committedText.trim()
    val partial = liveTranscriptState.partialText.trim()
        .ifBlank { if (liveTranscriptState.combinedText.isBlank() && !hasLiveError) liveTranscript.trim() else "" }
    val combinedDisplay = listOf(committed, partial).filter { it.isNotBlank() }.joinToString(" ")
    val shouldShow = hasLiveError || isRecording || liveTranscriptState.isListening || combinedDisplay.isNotBlank()
    if (!shouldShow) return

    val badgeLabel = liveTranscriptState.engineBadge.ifBlank {
        LiveMicArbiter.resolve(
            selectedSttModel = userPreferences.selectedSttModel,
            liveTranscribeEnabled = userPreferences.liveTranscribe,
            operatingMode = userPreferences.operatingMode
        ).engineBadgeLabel
    }

    val liveBorder = if (hasLiveError) ErrorSeverityClassifier.ErrorRed else CardBorder
    val liveSurface = if (hasLiveError) ErrorSeverityClassifier.ErrorSurfaceTint else SurfaceDark.copy(alpha = 0.92f)
    val scrollState = rememberScrollState()

    LaunchedEffect(combinedDisplay, activeError) {
        if (scrollState.maxValue > 0) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when {
                            hasLiveError -> if (isHindi) "वाक् पहचान त्रुटि" else "STT ERROR"
                            isHindi -> "लाइव ट्रांसक्रिप्ट"
                            else -> "LIVE TRANSCRIPT"
                        },
                        color = if (hasLiveError) ErrorSeverityClassifier.ErrorRed else PrimaryBlue,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    if (isSpeechDetected && !hasLiveError) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(PrimaryBlue)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (hasLiveError) {
                        ErrorSeverityClassifier.ErrorRed.copy(alpha = 0.16f)
                    } else {
                        PrimaryBlue.copy(alpha = 0.14f)
                    },
                    border = BorderStroke(
                        width = 0.8.dp,
                        color = (if (hasLiveError) ErrorSeverityClassifier.ErrorRed else PrimaryBlue).copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = badgeLabel,
                        color = if (hasLiveError) ErrorSeverityClassifier.ErrorRed else PrimaryBlue,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp, max = 160.dp)
                    .verticalScroll(scrollState)
            ) {
                when {
                    hasLiveError -> Text(
                        text = activeError ?: liveTranscript,
                        color = ErrorSeverityClassifier.ErrorRed,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    combinedDisplay.isNotBlank() -> Text(
                        text = buildAnnotatedString {
                            if (committed.isNotBlank()) {
                                withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.Normal)) {
                                    append(committed)
                                }
                            }
                            if (partial.isNotBlank()) {
                                if (committed.isNotBlank()) append(" ")
                                withStyle(
                                    SpanStyle(
                                        color = Color(0xFF93C5FD),
                                        fontStyle = FontStyle.Italic
                                    )
                                ) {
                                    append(partial)
                                }
                            }
                        },
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    else -> Text(
                        text = if (isHindi) "बोलने की प्रतीक्षा में…" else "Listening for speech…",
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontStyle = FontStyle.Italic
                    )
                }
            }
        }
    }
}
