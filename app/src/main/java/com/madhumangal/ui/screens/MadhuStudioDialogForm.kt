package com.madhumangal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.madhumangal.data.ActionPosition
import com.madhumangal.data.ActionSize
import com.madhumangal.data.BotActionType
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MadhuStudioActionForm(
    isEditing: Boolean,
    actionLabel: String,
    onActionLabelChange: (String) -> Unit,
    selectedType: BotActionType,
    onSelectType: (BotActionType) -> Unit,
    customPrompt: String,
    onCustomPromptChange: (String) -> Unit,
    selectedPosition: ActionPosition,
    onSelectPosition: (ActionPosition) -> Unit,
    selectedSize: ActionSize,
    onSelectSize: (ActionSize) -> Unit,
    selectedColor: String,
    onSelectColor: (String) -> Unit,
    colorPalette: List<String>,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = if (isEditing) "Edit Custom Action" else "Create New Bot Action",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = PrimaryBlue
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = actionLabel,
            onValueChange = onActionLabelChange,
            label = { Text("Button Title", fontSize = 12.sp) },
            placeholder = { Text("e.g. Current Time, Battery...", fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrimaryBlue,
                unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text("Action Behavior:", fontSize = 12.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BotActionType.values().forEach { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { onSelectType(type) },
                    label = { Text(type.title, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlue.copy(alpha = 0.25f),
                        selectedLabelColor = PrimaryBlue
                    )
                )
            }
        }

        if (selectedType == BotActionType.ASK_AI_PROMPT) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = customPrompt,
                onValueChange = onCustomPromptChange,
                label = { Text("AI Prompt Query", fontSize = 12.sp) },
                placeholder = { Text("e.g. Give me a 1-sentence motivation", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryBlue,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.15f)
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Screen Position:", fontSize = 12.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionPosition.values().forEach { pos ->
                FilterChip(
                    selected = selectedPosition == pos,
                    onClick = { onSelectPosition(pos) },
                    label = { Text(pos.title.substringBefore(" "), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlue.copy(alpha = 0.25f),
                        selectedLabelColor = PrimaryBlue
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Button Size:", fontSize = 12.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionSize.values().forEach { size ->
                FilterChip(
                    selected = selectedSize == size,
                    onClick = { onSelectSize(size) },
                    label = { Text(size.name, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlue.copy(alpha = 0.25f),
                        selectedLabelColor = PrimaryBlue
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Accent Color:", fontSize = 12.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colorPalette.forEach { hex ->
                val color = Color(android.graphics.Color.parseColor(hex))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable { onSelectColor(hex) }
                        .border(
                            width = if (selectedColor == hex) 2.dp else 0.dp,
                            color = if (selectedColor == hex) Color.White else Color.Transparent,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedColor == hex) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("Cancel", color = TextMuted) }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onSave, colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)) {
                Text("Save Action", color = Color.White)
            }
        }
    }
}
