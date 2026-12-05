package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary
import com.madhumangal.util.AppStrings

/**
 * Nested Task Card:
 * - When in Selection Mode, tapping only toggles selection (never edits).
 * - Touch & hold (long press) activates Selection Mode and toggles selection.
 * - Checkboxes used for task completion instead of radio buttons.
 * - Hamburger prefix (≡) and Move Up/Down arrows are hidden until Reorder Mode is active.
 * - Generous 36dp touch hit targets for arrows and handles.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NestedTaskCard(
    task: NoteTask,
    allTasks: List<NoteTask>,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    selectedTaskIds: Set<Long> = emptySet(),
    onToggleSelection: (Long) -> Unit = {},
    isReorderMode: Boolean = false,
    onEnterReorderMode: () -> Unit = {},
    onToggleCompletion: (Long, Boolean) -> Unit,
    onDeleteTask: (NoteTask) -> Unit,
    onAddSubtask: (NoteTask) -> Unit,
    onMoveTask: () -> Unit,
    onEditTask: (NoteTask) -> Unit = {},
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onReorderSubtasks: (Int, Int, List<NoteTask>) -> Unit = { _, _, _ -> },
    isHindi: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    var isMenuOpen by remember { mutableStateOf(false) }
    var isHamburgerPressed by remember { mutableStateOf(false) }

    val directSubtasks = allTasks.filter { it.parentId == task.id }
    val completedSubtasksCount = directSubtasks.count { it.isCompleted }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) PrimaryBlue.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) PrimaryBlue else if (task.priority == NoteTask.PRIORITY_HIGH && !task.isCompleted) ActiveRed.copy(alpha = 0.5f) else CardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelection(task.id)
                    } else {
                        onEditTask(task)
                    }
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleSelection(task.id)
                }
            )
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelection(task.id) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = PrimaryBlue,
                            uncheckedColor = TextMuted,
                            checkmarkColor = DarkBackground
                        ),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                if (isReorderMode) {
                    ReorderDragHandle(
                        boxSize = 36.dp,
                        iconSize = 18.dp,
                        contentDescription = "Drag Handle",
                        onMoveUp = onMoveUp,
                        onMoveDown = onMoveDown,
                        isPressed = isHamburgerPressed,
                        onPressedChange = { isHamburgerPressed = it }
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                }

                IconButton(
                    onClick = { onToggleCompletion(task.id, !task.isCompleted) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = if (task.isCompleted) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = "Toggle Complete",
                        tint = if (task.isCompleted) PrimaryBlue else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = if (task.isCompleted) TextMuted else TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (task.dueTimeText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFF59E0B).copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "⏳ ${task.dueTimeText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF59E0B),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                    fontSize = 9.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = AccentPurple.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = task.categoryGroup,
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentPurple,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                fontSize = 9.sp
                            )
                        }

                        if (directSubtasks.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = PrimaryBlue.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "$completedSubtasksCount/${directSubtasks.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { onAddSubtask(task) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Subtask",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (isReorderMode) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(onClick = onMoveUp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(onClick = onMoveDown),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                    }
                }

                Box {
                    IconButton(
                        onClick = { isMenuOpen = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = TextMuted, modifier = Modifier.size(18.dp))
                    }

                    DropdownMenu(
                        expanded = isMenuOpen,
                        onDismissRequest = { isMenuOpen = false },
                        modifier = Modifier.background(SurfaceDark)
                    ) {
                        DropdownMenuItem(
                            text = { Text(AppStrings.get("edit_task", isHindi), fontSize = 12.sp, color = TextPrimary) },
                            onClick = {
                                isMenuOpen = false
                                onEditTask(task)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(AppStrings.get("add_subtask", isHindi), fontSize = 12.sp, color = TextPrimary) },
                            onClick = {
                                isMenuOpen = false
                                onAddSubtask(task)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(AppStrings.get("move_task", isHindi), fontSize = 12.sp, color = TextPrimary) },
                            onClick = {
                                isMenuOpen = false
                                onMoveTask()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(AppStrings.get("delete_task", isHindi), fontSize = 12.sp, color = ActiveRed) },
                            onClick = {
                                isMenuOpen = false
                                onDeleteTask(task)
                            }
                        )
                    }
                }
            }

            if (directSubtasks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                NestedSubtaskTree(
                    parentId = task.id,
                    allTasks = allTasks,
                    depth = 1,
                    isSelectionMode = isSelectionMode,
                    selectedTaskIds = selectedTaskIds,
                    onToggleSelection = onToggleSelection,
                    isReorderMode = isReorderMode,
                    onEnterReorderMode = onEnterReorderMode,
                    onEditTask = onEditTask,
                    onToggleCompletion = onToggleCompletion,
                    onDeleteTask = onDeleteTask,
                    onAddSubtask = onAddSubtask,
                    onReorderSubtasks = onReorderSubtasks
                )
            }
        }
    }
}
