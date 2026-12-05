package com.madhumangal.ui.screens

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.ui.theme.TextSecondary

@Composable
fun DeleteTaskConfirmDialog(
    task: NoteTask,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: (Long) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "कार्य हटाएं?" else "Delete Task?", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Text(
                text = if (isHindi) "क्या आप वाकई \"${task.title}\" को हटाना चाहते हैं? यह क्रिया पूर्ववत नहीं की जा सकती।"
                else "Are you sure you want to delete \"${task.title}\"? This action cannot be undone.",
                color = TextSecondary,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmDelete(task.id)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ActiveRed)
            ) {
                Text(if (isHindi) "हटाएं" else "Delete", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "रद्द करें" else "Cancel", color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
fun BulkDeleteTasksConfirmDialog(
    selectedCount: Int,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "चयनित कार्य हटाएं?" else "Delete Selected Tasks?", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Text(
                text = if (isHindi) "क्या आप वाकई $selectedCount चयनित कार्यों को हटाना चाहते हैं?"
                else "Are you sure you want to delete $selectedCount selected task(s)?",
                color = TextSecondary,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = ActiveRed)
            ) {
                Text(if (isHindi) "हटाएं" else "Delete", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "रद्द करें" else "Cancel", color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
fun DeleteCategoryConfirmDialog(
    catName: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "श्रेणी हटाएं?" else "Delete Category?", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Text(
                text = if (isHindi) "क्या आप वाकई \"$catName\" श्रेणी को हटाना चाहते हैं?"
                else "Are you sure you want to delete category \"$catName\"?",
                color = TextSecondary,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmDelete(catName)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ActiveRed)
            ) {
                Text(if (isHindi) "हटाएं" else "Delete", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "रद्द करें" else "Cancel", color = TextMuted)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
fun DashboardDialogHost(
    isHindi: Boolean,
    allCategories: List<String>,
    showAddTaskDialog: Boolean,
    onDismissAddTask: () -> Unit,
    onCreateTask: (String, String, Int, Boolean, String, Long?, Boolean) -> Unit,
    subtaskParentTask: NoteTask?,
    onDismissAddSubtask: () -> Unit,
    onAddSubtask: (Long, String) -> Unit,
    showAddCategoryDialog: Boolean,
    onDismissAddCategory: () -> Unit,
    onCreateCategory: (String) -> Unit,
    moveTargetTask: NoteTask?,
    onDismissMoveTask: () -> Unit,
    onMoveTaskToCategory: (Long, String) -> Unit,
    showAddGroupDialog: Boolean,
    onDismissAddGroup: () -> Unit,
    onAddGroup: (String) -> Unit,
    taskToEdit: NoteTask?,
    onDismissEditTask: () -> Unit,
    onEditTask: (Long, String, String, Int, Boolean, String) -> Unit,
    taskToDeleteConfirm: NoteTask?,
    onDismissDeleteTask: () -> Unit,
    onDeleteTask: (Long) -> Unit,
    categoryToDeleteConfirm: String?,
    onDismissDeleteCategory: () -> Unit,
    onConfirmDeleteCategory: (String) -> Unit,
    showBulkDeleteConfirm: Boolean,
    selectedCount: Int,
    onDismissBulkDelete: () -> Unit,
    onConfirmBulkDelete: () -> Unit,
    showImportJsonDialog: Boolean,
    importJsonText: String,
    onImportJsonTextChange: (String) -> Unit,
    onDismissImportJson: () -> Unit,
    onImportTasksJson: ((String, (Boolean, String) -> Unit) -> Unit)?
) {
    val context = LocalContext.current

    if (showAddTaskDialog) {
        AddTaskDialog(
            isHindi = isHindi,
            allCategories = allCategories,
            onDismiss = onDismissAddTask,
            onCreateTask = onCreateTask
        )
    }
    subtaskParentTask?.let { parent ->
        AddSubtaskDialog(
            parent = parent,
            isHindi = isHindi,
            onDismiss = onDismissAddSubtask,
            onAddSubtask = onAddSubtask
        )
    }
    if (showAddCategoryDialog) {
        AddCategoryDialog(
            isHindi = isHindi,
            onDismiss = onDismissAddCategory,
            onCreateCategory = onCreateCategory
        )
    }
    moveTargetTask?.let { target ->
        MoveTaskCategoryDialog(
            target = target,
            allCategories = allCategories,
            isHindi = isHindi,
            onDismiss = onDismissMoveTask,
            onMoveToCategory = onMoveTaskToCategory
        )
    }
    if (showAddGroupDialog) {
        AddGroupDialog(
            isHindi = isHindi,
            onDismiss = onDismissAddGroup,
            onAddGroup = onAddGroup
        )
    }
    taskToEdit?.let { editing ->
        EditTaskDialog(
            editing = editing,
            isHindi = isHindi,
            onDismiss = onDismissEditTask,
            onSaveTask = onEditTask
        )
    }
    taskToDeleteConfirm?.let { task ->
        DeleteTaskConfirmDialog(
            task = task,
            isHindi = isHindi,
            onDismiss = onDismissDeleteTask,
            onConfirmDelete = onDeleteTask
        )
    }
    categoryToDeleteConfirm?.let { catName ->
        DeleteCategoryConfirmDialog(
            catName = catName,
            isHindi = isHindi,
            onDismiss = onDismissDeleteCategory,
            onConfirmDelete = onConfirmDeleteCategory
        )
    }
    if (showBulkDeleteConfirm) {
        BulkDeleteTasksConfirmDialog(
            selectedCount = selectedCount,
            isHindi = isHindi,
            onDismiss = onDismissBulkDelete,
            onConfirmDelete = onConfirmBulkDelete
        )
    }
    if (showImportJsonDialog) {
        ImportTasksJsonDialog(
            importJsonText = importJsonText,
            isHindi = isHindi,
            onImportJsonTextChange = onImportJsonTextChange,
            onDismiss = onDismissImportJson,
            onConfirmImport = {
                if (importJsonText.isNotBlank()) {
                    onImportTasksJson?.invoke(importJsonText) { success, msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (success) {
                            onImportJsonTextChange("")
                            onDismissImportJson()
                        }
                    }
                }
            }
        )
    }
}
