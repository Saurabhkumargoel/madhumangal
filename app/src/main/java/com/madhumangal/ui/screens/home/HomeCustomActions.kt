package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.ActionSize
import com.madhumangal.data.BotActionType
import com.madhumangal.data.BotCustomAction
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

/**
 * Developer-mode floating cluster containing floating custom action buttons,
 * the layout inspector FAB, and the Assistant Studio editor FAB.
 */
@Composable
fun HomeDevFabCluster(
    floatingActions: List<BotCustomAction>,
    botDisplayName: String,
    onExecuteCustomAction: (BotCustomAction) -> Unit,
    onOpenInspector: () -> Unit,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(20.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        floatingActions.forEach { action ->
            CustomActionButton(action = action, onClick = { onExecuteCustomAction(action) })
        }

        FloatingActionButton(
            onClick = onOpenInspector,
            shape = CircleShape,
            containerColor = AccentPurple,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
            modifier = Modifier.size(54.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = "Dev Layout Inspector",
                modifier = Modifier.size(24.dp)
            )
        }

        FloatingActionButton(
            onClick = onOpenStudio,
            shape = CircleShape,
            containerColor = PrimaryBlue,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
            modifier = Modifier.size(54.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit $botDisplayName UI",
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Renders a user-defined Studio quick action in Small, Medium, or Large presentation.
 */
@Composable
fun CustomActionButton(
    action: BotCustomAction,
    onClick: () -> Unit
) {
    val actionColor = try {
        Color(android.graphics.Color.parseColor(action.colorHex))
    } catch (_: Exception) {
        PrimaryBlue
    }
    val icon = getCustomIcon(action.actionType)

    when (action.size) {
        ActionSize.SMALL -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = actionColor.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, actionColor.copy(alpha = 0.5f)),
                modifier = Modifier.clickable { onClick() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = actionColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = action.label,
                        color = actionColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        ActionSize.MEDIUM -> {
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = actionColor.copy(alpha = 0.22f),
                    contentColor = actionColor
                ),
                border = BorderStroke(1.dp, actionColor.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = actionColor,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = action.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        ActionSize.LARGE -> {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = actionColor.copy(alpha = 0.18f)),
                border = BorderStroke(1.5.dp, actionColor.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick() }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(actionColor.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = actionColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = action.label,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = action.actionType.description,
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

private fun getCustomIcon(type: BotActionType): ImageVector {
    return when (type) {
        BotActionType.SPEAK_TIME -> Icons.Default.Schedule
        BotActionType.SPEAK_DATE -> Icons.Default.Today
        BotActionType.SPEAK_BATTERY -> Icons.Default.BatteryStd
        BotActionType.WAKE_BOT -> Icons.Default.Mic
        BotActionType.TOGGLE_RECORD -> Icons.Default.RadioButtonChecked
        BotActionType.ASK_AI_PROMPT -> Icons.Default.Psychology
        BotActionType.CLEAR_TRANSCRIPT -> Icons.Default.Clear
    }
}
