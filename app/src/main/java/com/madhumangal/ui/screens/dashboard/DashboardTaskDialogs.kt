package com.madhumangal.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary
import com.madhumangal.util.AppStrings

@Composable
fun AddTaskDialog(
    isHindi: Boolean,
    allCategories: List<String>,
    onDismiss: () -> Unit,
    onCreateTask: (String, String, Int, Boolean, String, Long?, Boolean) -> Unit
) {
    var taskTitle by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf(allCategories.firstOrNull() ?: "Shopping") }
    var priority by remember { mutableIntStateOf(NoteTask.PRIORITY_MEDIUM) }
    var isQuickWin by remember { mutableStateOf(false) }
    var dueText by remember { mutableStateOf("") }
    var autoDone by remember { mutableStateOf(true) }
    val textFieldColors = dashboardTextFieldColors()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isHindi) "➕ नया कार्य जोड़ें" else "➕ Add New Task",
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHindi) "कार्य शीर्षक" else "Task Title",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryBlue
                )
                OutlinedTextField(
                    value = taskTitle,
                    onValueChange = { taskTitle = it },
                    placeholder = {
                        Text(
                            text = if (isHindi) "उदा. सब्जियां लाएं..." else "e.g. Buy vegetables...",
                            color = TextMuted.copy(alpha = 0.45f),
                            fontStyle = FontStyle.Italic
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = textFieldColors
                )

                Text(if (isHindi) "श्रेणी:" else "Category:", fontSize = 12.sp, color = TextMuted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allCategories) { cat ->
                        FilterChip(
                            selected = selectedCat == cat,
                            onClick = { selectedCat = cat },
                            label = { Text(cat, fontSize = 11.sp) }
                        )
                    }
                }

                Text(if (isHindi) "प्राथमिकता:" else "Priority:", fontSize = 12.sp, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Triple(NoteTask.PRIORITY_HIGH, if (isHindi) "उच्च" else "High", ActiveRed),
                        Triple(NoteTask.PRIORITY_MEDIUM, if (isHindi) "मध्यम" else "Medium", Color(0xFFF59E0B)),
                        Triple(NoteTask.PRIORITY_LOW, if (isHindi) "कम" else "Low", PrimaryBlue)
                    ).forEach { (p, label, color) ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(label, fontSize = 11.sp, color = if (priority == p) DarkBackground else color) }
                        )
                    }
                }

                Text(if (isHindi) "समय सीमा:" else "Timing Horizon:", fontSize = 12.sp, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Pair("Today", if (isHindi) "आज" else "Today"),
                        Pair("Tomorrow", if (isHindi) "कल" else "Tomorrow"),
                        Pair("Next Week", if (isHindi) "अगले सप्ताह" else "Next Week"),
                        Pair("", if (isHindi) "कोई नहीं" else "None")
                    ).forEach { (valKey, displayLabel) ->
                        FilterChip(
                            selected = dueText == valKey,
                            onClick = { dueText = valKey },
                            label = { Text(displayLabel, fontSize = 10.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isHindi) "उप-कार्य पूर्ण होने पर स्वतः पूर्ण करें" else "Auto-complete on subtasks done",
                        fontSize = 12.sp,
                        color = TextPrimary
                    )
                    Switch(
                        checked = autoDone,
                        onCheckedChange = { autoDone = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = DarkBackground, checkedTrackColor = PrimaryBlue)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (taskTitle.isNotBlank()) {
                        onCreateTask(taskTitle, selectedCat, priority, isQuickWin, dueText, null, autoDone)
                        onDismiss()
                    }
                }
            ) {
                Text(AppStrings.get("add_task", isHindi))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel", isHindi), color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
fun AddSubtaskDialog(
    parent: NoteTask,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onAddSubtask: (Long, String) -> Unit
) {
    var subtaskTitle by remember { mutableStateOf("") }
    val textFieldColors = dashboardTextFieldColors()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isHindi) "➕ \"${parent.title.take(25)}\" में उप-कार्य जोड़ें" else "➕ Add Subtask to \"${parent.title.take(25)}\"",
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column {
                Text(
                    if (isHindi) "आइटम जोड़ें (उदा. आलू, टमाटर, बैंगन) अपनी चेकबॉक्स के साथ:" else "Add an item (e.g. आलू, टमाटर, बैंगन) with its own independent checkbox:",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isHindi) "उप-कार्य का शीर्षक" else "Subtask Title",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryBlue
                )
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedTextField(
                    value = subtaskTitle,
                    onValueChange = { subtaskTitle = it },
                    placeholder = {
                        Text(
                            text = if (isHindi) "उदा. 1 किलो आलू..." else "e.g. 1kg potatoes...",
                            color = TextMuted.copy(alpha = 0.45f),
                            fontStyle = FontStyle.Italic
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = textFieldColors
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (subtaskTitle.isNotBlank()) {
                        onAddSubtask(parent.id, subtaskTitle)
                        onDismiss()
                    }
                }
            ) {
                Text(AppStrings.get("add_subtask", isHindi))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel", isHindi), color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
fun EditTaskDialog(
    editing: NoteTask,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSaveTask: (Long, String, String, Int, Boolean, String) -> Unit
) {
    var editTitle by remember { mutableStateOf(editing.title) }
    val editCat by remember { mutableStateOf(editing.categoryGroup) }
    val editPrio by remember { mutableIntStateOf(editing.priority) }
    var editFruit by remember { mutableStateOf(editing.isLowHangingFruit) }
    var editDue by remember { mutableStateOf(editing.dueTimeText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(AppStrings.get("edit_task", isHindi), fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = AppStrings.get("title", isHindi),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryBlue
                )
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    placeholder = { Text(if (isHindi) "कार्य का शीर्षक..." else "Task title...") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isHindi) "समय सीमा (उदा. आज)" else "Timing Horizon (e.g. Today)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryBlue
                )
                OutlinedTextField(
                    value = editDue,
                    onValueChange = { editDue = it },
                    placeholder = { Text(if (isHindi) "उदा. आज, कल..." else "e.g. Today, Tomorrow...") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isHindi) "त्वरित कार्य (आसान जीत):" else "Quick Win (Easy Fruit):", fontSize = 12.sp, color = TextPrimary)
                    Switch(checked = editFruit, onCheckedChange = { editFruit = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (editTitle.isNotBlank()) {
                        onSaveTask(editing.id, editTitle, editCat, editPrio, editFruit, editDue)
                        onDismiss()
                    }
                }
            ) {
                Text(AppStrings.get("save", isHindi))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get("cancel", isHindi), color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}
