package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.util.AppStrings

@Composable
fun dashboardTextFieldColors(
    placeholderAlpha: Float = 0.35f
): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color(0xFF1E293B),
    unfocusedContainerColor = Color(0xFF0F172A),
    focusedBorderColor = PrimaryBlue,
    unfocusedBorderColor = Color(0xFF334155),
    focusedTextColor = Color(0xFFF8FAFC),
    unfocusedTextColor = Color(0xFFF8FAFC),
    focusedPlaceholderColor = TextMuted.copy(alpha = placeholderAlpha),
    unfocusedPlaceholderColor = TextMuted.copy(alpha = placeholderAlpha),
    focusedLabelColor = PrimaryBlue,
    unfocusedLabelColor = TextMuted
)

@Composable
fun ReorderDragHandle(
    boxSize: Dp,
    iconSize: Dp,
    contentDescription: String,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    canMoveUp: Boolean = true,
    canMoveDown: Boolean = true,
    isPressed: Boolean? = null,
    onPressedChange: ((Boolean) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var internalPressed by remember { mutableStateOf(false) }
    val pressed = isPressed ?: internalPressed
    val setPressed: (Boolean) -> Unit = { value ->
        internalPressed = value
        onPressedChange?.invoke(value)
    }
    val latestOnMoveUp by rememberUpdatedState(onMoveUp)
    val latestOnMoveDown by rememberUpdatedState(onMoveDown)
    val latestCanMoveUp by rememberUpdatedState(canMoveUp)
    val latestCanMoveDown by rememberUpdatedState(canMoveDown)
    var verticalDragAccumulator by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .size(boxSize)
            .scale(if (pressed) 1.25f else 1.0f)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        setPressed(true)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        verticalDragAccumulator = 0f
                    },
                    onDragEnd = {
                        setPressed(false)
                        verticalDragAccumulator = 0f
                    },
                    onDragCancel = {
                        setPressed(false)
                        verticalDragAccumulator = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        verticalDragAccumulator += dragAmount
                        val threshold = 32f
                        if (verticalDragAccumulator <= -threshold) {
                            if (latestCanMoveUp) {
                                latestOnMoveUp()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            verticalDragAccumulator = 0f
                        } else if (verticalDragAccumulator >= threshold) {
                            if (latestCanMoveDown) {
                                latestOnMoveDown()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            verticalDragAccumulator = 0f
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Menu,
            contentDescription = contentDescription,
            tint = if (pressed) AccentPurple else TextPrimary,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun EmptyTasksPlaceholder(
    message: String? = null,
    isHindi: Boolean = false
) {
    val displayMessage = message ?: if (isHindi) "कोई कार्य या एक्शन आइटम नहीं मिला" else "No tasks or action items found"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = displayMessage,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isHindi) "ऑडियो रिकॉर्ड करें या नया कार्य जोड़ने के लिए '➕ कार्य' दबाएं।" else "Record continuous audio or tap '➕ Task' to add action items.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}

/**
 * Reusable IconButton that provides Haptic feedback and a helpful Toast hint
 * when touched and held (long pressed).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HintIconButton(
    onClick: () -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    Toast.makeText(context, hint, Toast.LENGTH_SHORT).show()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardFabSpeedDial(
    isExpanded: Boolean,
    isHindi: Boolean,
    onToggleExpanded: () -> Unit,
    onAddGroup: () -> Unit,
    onAddTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn(tween(150)) + expandVertically(tween(150)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(150))
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AccentPurple,
                    shadowElevation = 8.dp,
                    modifier = Modifier.clickable(onClick = onAddGroup)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = AppStrings.get("add_group", isHindi),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryBlue,
                    shadowElevation = 8.dp,
                    modifier = Modifier.clickable(onClick = onAddTask)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = AppStrings.get("add_task", isHindi),
                            color = DarkBackground,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = PrimaryBlue,
            shadowElevation = 10.dp,
            modifier = Modifier
                .size(56.dp)
                .combinedClickable(
                    onClick = onToggleExpanded,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        Toast.makeText(
                            context,
                            if (isHindi) "त्वरित कार्य (नया कार्य या समूह जोड़ें)" else "Quick Actions (Add Task or Group)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = "Quick Actions",
                    tint = DarkBackground,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun DashboardAskAiPill(
    isHindi: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = AccentPurple,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = "Ask AI",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isHindi) "✨ AI से पूछें" else "✨ Ask AI",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}
