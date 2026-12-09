package com.madhumangal.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.SurfaceVariantDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextSecondary

/**
 * Central interactive voice orb, status label, and live soundwave visualizer.
 */
@Composable
fun VoiceOrbSection(
    isRecording: Boolean,
    currentAmplitude: Float,
    currentDb: Int,
    isSpeechDetected: Boolean,
    isBotSpeaking: Boolean,
    isAiThinking: Boolean,
    isWaitingForFollowUpQuery: Boolean,
    activeWindowSecondsRemaining: Int,
    botDisplayName: String,
    isHindi: Boolean,
    userPreferences: UserPreferences,
    onToggleRecording: () -> Unit,
    modifier: Modifier = Modifier,
    isMicMuted: Boolean = false,
    onToggleMuteMic: (() -> Unit)? = null,
    onStopListening: (() -> Unit)? = null,
    onInterruptAi: (() -> Unit)? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording || isWaitingForFollowUpQuery) 1.15f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isWaitingForFollowUpQuery) 600 else if (isRecording) 1000 else 2400,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val amplitudeBoost = if (isRecording) (currentAmplitude * 0.45f).coerceIn(0f, 0.4f) else 0f
    val dynamicOrbScale by animateFloatAsState(
        targetValue = pulseScale + amplitudeBoost,
        animationSpec = tween(150),
        label = "orbScale"
    )

    val activeOrbColor by animateColorAsState(
        targetValue = when {
            isRecording && isMicMuted -> Color(0xFFF59E0B)
            isBotSpeaking -> AccentPurple
            isAiThinking -> PrimaryBlue
            isWaitingForFollowUpQuery -> Color(0xFF10B981)
            isRecording -> if (isSpeechDetected) PrimaryBlue else PrimaryBlue.copy(alpha = 0.85f)
            else -> SurfaceVariantDark
        },
        animationSpec = tween(400),
        label = "orbColor"
    )

    val baseOrbScale = userPreferences.orbScaleMultiplier.coerceIn(0.5f, 5.0f)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(userPreferences.orbOffsetX.dp, userPreferences.orbOffsetY.dp)
                .graphicsLayer {
                    scaleX = baseOrbScale / 1.6f
                    scaleY = baseOrbScale / 1.6f
                    transformOrigin = TransformOrigin.Center
                }
                .size(240.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleRecording
                )
        ) {
            if (isRecording || isWaitingForFollowUpQuery) {
                Box(
                    modifier = Modifier
                        .size(230.dp)
                        .scale(dynamicOrbScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    activeOrbColor.copy(alpha = 0.25f),
                                    activeOrbColor.copy(alpha = 0.05f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            Box(
                modifier = Modifier
                    .size(175.dp)
                    .scale(if (isRecording || isWaitingForFollowUpQuery) dynamicOrbScale * 0.95f else 1f)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                activeOrbColor.copy(alpha = 0.5f),
                                activeOrbColor.copy(alpha = 0.15f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(
                        width = if (isRecording || isWaitingForFollowUpQuery) 2.dp else 1.dp,
                        color = activeOrbColor.copy(alpha = 0.6f),
                        shape = CircleShape
                    )
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(118.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = if (isRecording || isWaitingForFollowUpQuery) {
                                listOf(activeOrbColor, activeOrbColor.copy(alpha = 0.75f))
                            } else {
                                listOf(SurfaceDark, SurfaceVariantDark)
                            }
                        )
                    )
                    .shadow(elevation = if (isRecording) 16.dp else 4.dp, shape = CircleShape)
                    .border(
                        width = 2.dp,
                        color = if (isRecording || isWaitingForFollowUpQuery) Color.White.copy(alpha = 0.8f) else TextMuted.copy(alpha = 0.4f),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = when {
                        !isRecording || isMicMuted -> Icons.Default.MicOff
                        isBotSpeaking -> Icons.Default.VolumeUp
                        isAiThinking -> Icons.Default.AutoAwesome
                        isWaitingForFollowUpQuery -> Icons.Default.Hearing
                        else -> Icons.Default.Mic
                    },
                    contentDescription = if (isRecording) "Stop Listening" else "Start Listening",
                    tint = if (isRecording || isWaitingForFollowUpQuery) Color.White else TextSecondary,
                    modifier = Modifier.size(46.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        val statusText = when {
            !isRecording -> if (isHindi) "शुरू करने के लिए टैप करें" else "Tap Orb to Start Listening"
            isMicMuted -> if (isHindi) "माइक म्यूट है" else "Mic Muted • Tap Unmute to Resume"
            isBotSpeaking -> if (isHindi) "$botDisplayName बोल रहा है • बोलने पर चुप होगा" else "$botDisplayName is Speaking • Speak to Interrupt"
            isAiThinking -> if (isHindi) "$botDisplayName सोच रहा है..." else "$botDisplayName is thinking..."
            isWaitingForFollowUpQuery -> if (isHindi) "मैं सुन रहा हूँ! सवाल पूछें (${activeWindowSecondsRemaining}s)" else "Listening for question... (${activeWindowSecondsRemaining}s)"
            isSpeechDetected -> if (isHindi) "आवाज़ सुनाई दे रही है..." else "Hearing Speech..."
            else -> if (isHindi) "\"$botDisplayName\" कहें और सवाल पूछें" else "Listening... Say \"$botDisplayName\" anytime"
        }

        Text(
            text = statusText,
            color = when {
                isRecording && isMicMuted -> Color(0xFFF59E0B)
                isBotSpeaking -> AccentPurple
                isWaitingForFollowUpQuery -> Color(0xFF10B981)
                isRecording -> PrimaryBlue
                else -> TextSecondary
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        if (isRecording) {
            Spacer(modifier = Modifier.height(8.dp))
            AnimatedSoundwaveBars(
                isRecording = isRecording && !isMicMuted,
                amplitude = if (isMicMuted) 0f else currentAmplitude,
                isSpeechDetected = isSpeechDetected && !isMicMuted,
                accentColor = activeOrbColor
            )
            Text(
                text = if (isMicMuted) "MIC MUTED" else "${currentDb} dB • " + if (isSpeechDetected) "Speech Active" else "Quiet",
                color = if (isMicMuted) Color(0xFFF59E0B) else if (isSpeechDetected) Color(0xFF10B981) else TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            if (onToggleMuteMic != null || onStopListening != null || ((isBotSpeaking || isAiThinking) && onInterruptAi != null)) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if ((isBotSpeaking || isAiThinking) && onInterruptAi != null) {
                        val interruptColor = Color(0xFFF59E0B)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = interruptColor.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, interruptColor.copy(alpha = 0.65f)),
                            modifier = Modifier.clickable { onInterruptAi() }
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Stop, contentDescription = null, tint = interruptColor, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Interrupt", color = interruptColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (onToggleMuteMic != null) {
                        val muteColor = if (isMicMuted) Color(0xFFF59E0B) else PrimaryBlue
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = muteColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, muteColor.copy(alpha = 0.55f)),
                            modifier = Modifier.clickable { onToggleMuteMic() }
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (isMicMuted) Icons.Default.Mic else Icons.Default.MicOff, contentDescription = null, tint = muteColor, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isMicMuted) "Unmute Mic" else "Mute Mic", color = muteColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (onStopListening != null) {
                        val stopColor = Color(0xFFEF4444)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = stopColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, stopColor.copy(alpha = 0.55f)),
                            modifier = Modifier.clickable { onStopListening() }
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Stop, contentDescription = null, tint = stopColor, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Listening", color = stopColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Animated vertical soundwave visualizer driven by real-time mic amplitude.
 */
@Composable
fun AnimatedSoundwaveBars(
    isRecording: Boolean,
    amplitude: Float,
    isSpeechDetected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "waveAnim")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val barCount = 18
        for (i in 0 until barCount) {
            val offset = i.toFloat() / barCount * 6.283f
            val baseSin = kotlin.math.abs(kotlin.math.sin(wavePhase + offset))
            val dynamicHeight = if (isRecording) {
                val ampFactor = (amplitude * 3.5f).coerceIn(0.18f, 1f)
                6.dp + (28.dp * baseSin * ampFactor)
            } else {
                4.dp
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(3.5.dp)
                    .height(dynamicHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (isRecording) {
                            if (isSpeechDetected) accentColor else accentColor.copy(alpha = 0.55f)
                        } else {
                            Color(0xFF263345)
                        }
                    )
            )
        }
    }
}
