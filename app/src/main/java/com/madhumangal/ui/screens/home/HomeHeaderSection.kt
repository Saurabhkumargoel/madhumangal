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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.BotCustomAction
import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

/**
 * Top home header showing dynamic assistant title, mode pill, recording/window status badge,
 * and header custom action chips.
 */
@Composable
fun HomeHeader(
    botDisplayName: String,
    userPreferences: UserPreferences,
    isRecording: Boolean,
    elapsedSeconds: Long,
    isWaitingForFollowUpQuery: Boolean,
    activeWindowSecondsRemaining: Int,
    headerActions: List<BotCustomAction>,
    isHindi: Boolean,
    onShowHelp: () -> Unit,
    onExecuteCustomAction: (BotCustomAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = botDisplayName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = if (isHindi) "वॉइस असिस्टेंट" else "Voice Assistant",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }

            IconButton(
                onClick = onShowHelp,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.HelpOutline,
                    contentDescription = "Help & Prompts",
                    tint = PrimaryBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val modeLabel = when (userPreferences.settingsMode) {
                SettingsMode.SMART -> if (isHindi) "⚡ स्मार्ट मोड" else "⚡ SMART MODE"
                SettingsMode.ADVANCED -> if (isHindi) "⚙️ एडवांस्ड मोड" else "⚙️ ADVANCED MODE"
                SettingsMode.DEVELOPER -> if (isHindi) "🛠️ डेवलपर मोड" else "🛠️ DEV MODE"
            }
            val modeColor = when (userPreferences.settingsMode) {
                SettingsMode.SMART -> PrimaryBlue
                SettingsMode.ADVANCED -> AccentPurple
                SettingsMode.DEVELOPER -> Color(0xFF10B981)
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF141A24),
                border = BorderStroke(1.dp, modeColor.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Assistant Mode",
                        tint = modeColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = modeLabel,
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            HomeStatusBadge(
                isRecording = isRecording,
                elapsedSeconds = elapsedSeconds,
                isWaitingForFollowUpQuery = isWaitingForFollowUpQuery,
                activeWindowSecondsRemaining = activeWindowSecondsRemaining,
                isHindi = isHindi
            )
        }

        if (headerActions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                headerActions.forEach { action ->
                    CustomActionButton(action = action, onClick = { onExecuteCustomAction(action) })
                }
            }
        }
    }
}

@Composable
private fun HomeStatusBadge(
    isRecording: Boolean,
    elapsedSeconds: Long,
    isWaitingForFollowUpQuery: Boolean,
    activeWindowSecondsRemaining: Int,
    isHindi: Boolean
) {
    when {
        isWaitingForFollowUpQuery -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF10B981).copy(alpha = 0.15f),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "सुन रहा है: ${activeWindowSecondsRemaining}s" else "Listening: ${activeWindowSecondsRemaining}s",
                        color = Color(0xFF10B981),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        isRecording -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ActiveRed.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, ActiveRed.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ActiveRed)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val hrs = elapsedSeconds / 3600
                    val mins = (elapsedSeconds % 3600) / 60
                    val secs = elapsedSeconds % 60
                    Text(
                        text = if (hrs > 0) String.format("%02d:%02d:%02d", hrs, mins, secs) else String.format("%02d:%02d", mins, secs),
                        color = ActiveRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Text(
                    text = if (isHindi) "निष्क्रिय" else "IDLE",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
