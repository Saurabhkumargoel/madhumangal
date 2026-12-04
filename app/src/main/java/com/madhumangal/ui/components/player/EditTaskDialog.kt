package com.madhumangal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@Composable
internal fun EditTaskDialog(
    task: NoteTask,
    onSave: (Long, String, String, String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var editTitle by remember(task.id) { mutableStateOf(task.title) }
    var editDesc by remember(task.id) { mutableStateOf(task.description) }
    var editCat by remember(task.id) { mutableStateOf(task.categoryGroup) }
    var editPriority by remember(task.id) { mutableStateOf(task.priority) }

    val categories = listOf("Shopping", "Work", "Personal", "Urgent", "Ideas", "General")
    val priorities = listOf(
        Triple(NoteTask.PRIORITY_LOW, "🟢 Low", Color(0xFF10B981)),
        Triple(NoteTask.PRIORITY_MEDIUM, "🟡 Medium", Color(0xFFF59E0B)),
        Triple(NoteTask.PRIORITY_HIGH, "🔴 High", ActiveRed)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = PrimaryBlue)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Edit Fetched Task", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Task Title", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Text("Details / Description", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                OutlinedTextField(
                    value = editDesc,
                    onValueChange = { editDesc = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4
                )

                Text("Category", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                CategoryChipRow(
                    categories = categories.take(3),
                    selectedCategory = editCat,
                    onSelect = { editCat = it }
                )
                CategoryChipRow(
                    categories = categories.drop(3),
                    selectedCategory = editCat,
                    onSelect = { editCat = it }
                )

                Text("Priority", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    priorities.forEach { (prioVal, label, color) ->
                        val isSel = editPriority == prioVal
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) color.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (isSel) BorderStroke(1.dp, color) else null,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editPriority = prioVal }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSel) color else TextSecondary,
                                modifier = Modifier.padding(vertical = 6.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (editTitle.isNotBlank()) {
                        onSave(task.id, editTitle.trim(), editDesc.trim(), editCat, editPriority)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Save Changes", color = DarkBackground, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@Composable
private fun CategoryChipRow(
    categories: List<String>,
    selectedCategory: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        categories.forEach { cat ->
            val isSel = selectedCategory == cat
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSel) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(cat) }
            ) {
                Text(
                    text = cat,
                    fontSize = 11.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSel) DarkBackground else TextPrimary,
                    modifier = Modifier.padding(vertical = 6.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
