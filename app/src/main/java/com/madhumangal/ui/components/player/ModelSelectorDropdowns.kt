package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.ui.theme.TextPrimary

internal data class ModelDropdownEntry(
    val id: String,
    val name: String
)

@Composable
internal fun ModelSelectorDropdownButton(
    shortLabel: String,
    accentColor: Color,
    enabled: Boolean,
    expanded: Boolean,
    contentDescription: String,
    entries: List<ModelDropdownEntry>,
    defaultModelId: String,
    selectedModelId: String,
    border: BorderStroke? = null,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSelectEntry: (ModelDropdownEntry) -> Unit
) {
    Box {
        if (border != null) {
            OutlinedButton(
                onClick = onExpand,
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                border = border,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                ModelButtonContent(shortLabel, accentColor, contentDescription)
            }
        } else {
            OutlinedButton(
                onClick = onExpand,
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                ModelButtonContent(shortLabel, accentColor, contentDescription)
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss
        ) {
            entries.forEach { entry ->
                val isDefault = entry.id == defaultModelId
                val isSelected = entry.id == selectedModelId
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = entry.name,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) accentColor else TextPrimary,
                                    fontSize = 13.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (isDefault) {
                                    ModelBadgeChip(
                                        text = "Default ⚙️",
                                        color = accentColor,
                                        backgroundAlpha = 0.15f
                                    )
                                }
                                if (isSelected) {
                                    ModelBadgeChip(
                                        text = "✓ Selected",
                                        color = Color(0xFF10B981),
                                        backgroundAlpha = 0.2f
                                    )
                                }
                            }
                        }
                    },
                    onClick = { onSelectEntry(entry) }
                )
            }
        }
    }
}

@Composable
private fun ModelButtonContent(
    shortLabel: String,
    accentColor: Color,
    contentDescription: String
) {
    Text(shortLabel, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.width(2.dp))
    Icon(
        imageVector = Icons.Default.ArrowDropDown,
        contentDescription = contentDescription,
        tint = accentColor,
        modifier = Modifier.size(14.dp)
    )
}

@Composable
internal fun ModelBadgeChip(
    text: String,
    color: Color,
    backgroundAlpha: Float
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = backgroundAlpha)
    ) {
        Text(
            text = text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
