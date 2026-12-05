package com.madhumangal.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextPrimary

/**
 * Recursive arbitrary-depth subtask tree renderer with CheckBox, selection support,
 * Up/Down arrows, and delete button positioned on the RIGHT side.
 * Reordering is strictly bounded to the same parent task!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NestedSubtaskTree(
    parentId: Long,
    allTasks: List<NoteTask>,
    depth: Int = 1,
    isSelectionMode: Boolean = false,
    selectedTaskIds: Set<Long> = emptySet(),
    onToggleSelection: (Long) -> Unit = {},
    isReorderMode: Boolean = false,
    onEnterReorderMode: () -> Unit = {},
    onEditTask: (NoteTask) -> Unit = {},
    onToggleCompletion: (Long, Boolean) -> Unit,
    onDeleteTask: (NoteTask) -> Unit,
    onAddSubtask: (NoteTask) -> Unit,
    onReorderSubtasks: (Int, Int, List<NoteTask>) -> Unit = { _, _, _ -> }
) {
    val haptic = LocalHapticFeedback.current
    val children = allTasks.filter { it.parentId == parentId }.sortedBy { it.orderIndex }
    if (children.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (14 * depth.coerceAtMost(3)).dp)
    ) {
        children.forEachIndexed { subIdx, sub ->
            val grandChildren = allTasks.filter { it.parentId == sub.id }
            val completedGrandCount = grandChildren.count { it.isCompleted }
            var isHamburgerPressed by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .combinedClickable(
                        onClick = {
                            if (isSelectionMode) {
                                onToggleSelection(sub.id)
                            } else {
                                onEditTask(sub)
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleSelection(sub.id)
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = sub.id in selectedTaskIds,
                        onCheckedChange = { onToggleSelection(sub.id) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = PrimaryBlue,
                            uncheckedColor = TextMuted,
                            checkmarkColor = DarkBackground
                        ),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                }

                Icon(
                    imageVector = Icons.Default.SubdirectoryArrowRight,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))

                IconButton(
                    onClick = { onToggleCompletion(sub.id, !sub.isCompleted) },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = if (sub.isCompleted) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = "Toggle Subtask",
                        tint = if (sub.isCompleted) PrimaryBlue else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))

                Text(
                    text = sub.title,
                    style = MaterialTheme.typography.bodySmall.copy(
                        textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (sub.isCompleted) TextMuted else TextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (grandChildren.isNotEmpty()) {
                    Text(
                        text = "($completedGrandCount/${grandChildren.size})",
                        fontSize = 10.sp,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                IconButton(
                    onClick = { onAddSubtask(sub) },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add nested subtask", tint = PrimaryBlue, modifier = Modifier.size(14.dp))
                }

                if (isReorderMode) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(enabled = subIdx > 0) {
                                if (subIdx > 0) {
                                    onReorderSubtasks(subIdx, subIdx - 1, children)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Move Subtask Up",
                            tint = if (subIdx > 0) PrimaryBlue else TextMuted.copy(alpha = 0.2f),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(enabled = subIdx < children.size - 1) {
                                if (subIdx < children.size - 1) {
                                    onReorderSubtasks(subIdx, subIdx + 1, children)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Move Subtask Down",
                            tint = if (subIdx < children.size - 1) PrimaryBlue else TextMuted.copy(alpha = 0.2f),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    ReorderDragHandle(
                        boxSize = 36.dp,
                        iconSize = 16.dp,
                        contentDescription = "Reorder Handle",
                        canMoveUp = subIdx > 0,
                        canMoveDown = subIdx < children.size - 1,
                        onMoveUp = { onReorderSubtasks(subIdx, subIdx - 1, children) },
                        onMoveDown = { onReorderSubtasks(subIdx, subIdx + 1, children) },
                        isPressed = isHamburgerPressed,
                        onPressedChange = { isHamburgerPressed = it }
                    )

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable { onDeleteTask(sub) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Delete Subtask",
                            tint = ActiveRed,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            NestedSubtaskTree(
                parentId = sub.id,
                allTasks = allTasks,
                depth = depth + 1,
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
