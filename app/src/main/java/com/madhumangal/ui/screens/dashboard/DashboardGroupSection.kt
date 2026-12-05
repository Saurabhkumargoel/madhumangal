@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.madhumangal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.madhumangal.data.NoteTask
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.util.AppStrings

@Composable
fun DashboardGroupedTabContent(
    taskGroups: List<TaskGroupDefinition>,
    topLevelTasks: List<NoteTask>,
    allTasks: List<NoteTask>,
    expandedGroups: MutableMap<String, Boolean>,
    listState: LazyListState,
    isScrolled: Boolean,
    isHindi: Boolean,
    userPreferences: UserPreferences,
    isSelectionModeActive: Boolean,
    selectedTaskIds: Set<Long>,
    isReorderModeActive: Boolean,
    processTaskList: (List<NoteTask>) -> List<NoteTask>,
    onToggleSelection: (Long) -> Unit,
    onEnterReorderMode: () -> Unit,
    onToggleCompletion: (Long, Boolean) -> Unit,
    onDeleteTaskConfirm: (NoteTask) -> Unit,
    onAddSubtask: (NoteTask) -> Unit,
    onMoveTask: (NoteTask) -> Unit,
    onEditTask: (NoteTask) -> Unit,
    onReorderTasks: (Int, Int, List<NoteTask>) -> Unit,
    onReorderGroups: (Int, Int, List<String>) -> Unit,
    onDeleteCustomCategory: (String) -> Unit,
    onRequestAddTaskInCategory: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isHindi) "कार्य समूह (${taskGroups.size})" else "TASK GROUPS (${taskGroups.size})",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = TextMuted
        )

        val allExpanded = taskGroups.all { expandedGroups[it.id] != false }
        TextButton(
            onClick = {
                val target = !allExpanded
                taskGroups.forEach { expandedGroups[it.id] = target }
            },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = if (allExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (allExpanded) AppStrings.get("collapse_all", isHindi) else AppStrings.get("expand_all", isHindi),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryBlue
            )
        }
    }

    if (topLevelTasks.isEmpty()) {
        EmptyTasksPlaceholder(isHindi = isHindi)
        return
    }

    val moveGroup: (TaskGroupDefinition, Int) -> Unit = { group, delta ->
        val idx = taskGroups.indexOf(group)
        val target = idx + delta
        if (idx >= 0 && target in taskGroups.indices) {
            val names = taskGroups.map { it.title.removePrefix("📌 ") }
            onReorderGroups(idx, target, names)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = if (isScrolled) 4.dp else 0.dp, bottom = 90.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            taskGroups.forEach { group ->
                val rawGroupTasks = topLevelTasks.filter(group.taskFilter)
                val processedGroupTasks = processTaskList(rawGroupTasks)
                val isExpanded = expandedGroups[group.id] ?: true

                if (rawGroupTasks.isEmpty()) {
                    item(key = "empty_${group.id}") {
                        Box(modifier = Modifier.animateItemPlacement()) {
                            CompactEmptyGroupCard(
                                group = group,
                                isReorderMode = isReorderModeActive,
                                onEnterReorderMode = onEnterReorderMode,
                                onMoveUp = { moveGroup(group, -1) },
                                onMoveDown = { moveGroup(group, 1) },
                                onDeleteGroup = {
                                    onDeleteCustomCategory(group.title.removePrefix("📌 ").trim())
                                },
                                isCustomCategory = userPreferences.customCategories.contains(
                                    group.title.removePrefix("📌 ").trim()
                                ),
                                onAddGroupTask = {
                                    onRequestAddTaskInCategory(group.title.removePrefix("📌 ").trim())
                                }
                            )
                        }
                    }
                } else {
                    stickyHeader(key = "header_${group.id}") {
                        StickyGroupHeader(
                            group = group,
                            totalCount = rawGroupTasks.size,
                            pendingCount = rawGroupTasks.count { !it.isCompleted },
                            isExpanded = isExpanded,
                            onToggleExpand = { expandedGroups[group.id] = !isExpanded },
                            onAddGroupTask = {
                                onRequestAddTaskInCategory(group.title.removePrefix("📌 ").trim())
                            },
                            onMoveUp = { moveGroup(group, -1) },
                            onMoveDown = { moveGroup(group, 1) }
                        )
                    }

                    if (isExpanded) {
                        items(processedGroupTasks, key = { "${group.id}_task_${it.id}" }) { task ->
                            Box(modifier = Modifier.animateItemPlacement()) {
                                NestedTaskCard(
                                    task = task,
                                    allTasks = allTasks,
                                    isSelectionMode = isSelectionModeActive,
                                    isSelected = task.id in selectedTaskIds,
                                    selectedTaskIds = selectedTaskIds,
                                    onToggleSelection = onToggleSelection,
                                    isReorderMode = isReorderModeActive,
                                    onEnterReorderMode = onEnterReorderMode,
                                    onToggleCompletion = onToggleCompletion,
                                    onDeleteTask = onDeleteTaskConfirm,
                                    onAddSubtask = onAddSubtask,
                                    onMoveTask = { onMoveTask(task) },
                                    onEditTask = onEditTask,
                                    onMoveUp = {
                                        val idx = processedGroupTasks.indexOf(task)
                                        if (idx > 0) onReorderTasks(idx, idx - 1, processedGroupTasks)
                                    },
                                    onMoveDown = {
                                        val idx = processedGroupTasks.indexOf(task)
                                        if (idx < processedGroupTasks.size - 1) onReorderTasks(idx, idx + 1, processedGroupTasks)
                                    },
                                    onReorderSubtasks = onReorderTasks,
                                    isHindi = isHindi
                                )
                            }
                        }
                    }
                }
            }
        }

        val activeGroupInfo by remember(taskGroups, topLevelTasks, allTasks) {
            derivedStateOf {
                val visible = listState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty() || !isScrolled) null
                else {
                    val key = visible.firstOrNull()?.key?.toString() ?: ""
                    val group = taskGroups.firstOrNull { g ->
                        key.startsWith("header_${g.id}") ||
                            key.startsWith("empty_${g.id}") ||
                            topLevelTasks.filter(g.taskFilter).any { t ->
                                key == "${g.id}_task_${t.id}" || key == "task_${t.id}" || key == "${t.id}"
                            }
                    } ?: taskGroups.firstOrNull { g ->
                        val groupTasks = topLevelTasks.filter(g.taskFilter)
                        groupTasks.any { gt ->
                            allTasks.any { sub ->
                                sub.parentId == gt.id && (key.contains("subtask_${sub.id}") || key == "${sub.id}")
                            }
                        }
                    }

                    val task = topLevelTasks.firstOrNull { t ->
                        key.contains("_task_${t.id}") || key == "task_${t.id}" || key == "${t.id}" ||
                            allTasks.filter { it.parentId == t.id }.any { sub ->
                                key.contains("subtask_${sub.id}") || key == "${sub.id}"
                            }
                    }
                    Pair(group, task)
                }
            }
        }

        val activeGroup = activeGroupInfo?.first
        val activeTask = activeGroupInfo?.second

        AnimatedVisibility(
            visible = isScrolled && activeGroup != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(30f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkBackground)
                    .padding(bottom = 4.dp)
            ) {
                activeGroup?.let { group ->
                    val rawGroupTasks = topLevelTasks.filter(group.taskFilter)
                    VsCodeStickyGroupBar(
                        group = group,
                        totalCount = rawGroupTasks.size,
                        pendingCount = rawGroupTasks.count { !it.isCompleted },
                        isExpanded = expandedGroups[group.id] ?: true,
                        onToggleExpand = {
                            val curr = expandedGroups[group.id] ?: true
                            expandedGroups[group.id] = !curr
                        },
                        onAddGroupTask = {
                            onRequestAddTaskInCategory(group.title.removePrefix("📌 ").trim())
                        },
                        onMoveUp = { moveGroup(group, -1) },
                        onMoveDown = { moveGroup(group, 1) }
                    )
                }

                if (activeTask != null && allTasks.any { it.parentId == activeTask.id }) {
                    val directSubtasks = allTasks.filter { it.parentId == activeTask.id }
                    VsCodeStickyTaskBar(
                        task = activeTask,
                        completedCount = directSubtasks.count { it.isCompleted },
                        totalCount = directSubtasks.size,
                        onToggleComplete = { onToggleCompletion(activeTask.id, !activeTask.isCompleted) },
                        onAddSubtask = { onAddSubtask(activeTask) }
                    )
                }
            }
        }
    }
}

@Composable
fun DashboardFlatTaskList(
    tasksList: List<NoteTask>,
    allTasks: List<NoteTask>,
    emptyMessage: String,
    listState: LazyListState?,
    isHindi: Boolean,
    isSelectionModeActive: Boolean,
    selectedTaskIds: Set<Long>,
    isReorderModeActive: Boolean,
    onToggleSelection: (Long) -> Unit,
    onEnterReorderMode: () -> Unit,
    onToggleCompletion: (Long, Boolean) -> Unit,
    onDeleteTaskConfirm: (NoteTask) -> Unit,
    onAddSubtask: (NoteTask) -> Unit,
    onMoveTask: (NoteTask) -> Unit,
    onEditTask: (NoteTask) -> Unit,
    onReorderTasks: (Int, Int, List<NoteTask>) -> Unit
) {
    if (tasksList.isEmpty()) {
        EmptyTasksPlaceholder(message = emptyMessage, isHindi = isHindi)
        return
    }
    val renderItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        items(tasksList, key = { it.id }) { task ->
            Box(modifier = Modifier.animateItemPlacement()) {
                NestedTaskCard(
                    task = task,
                    allTasks = allTasks,
                    isSelectionMode = isSelectionModeActive,
                    isSelected = task.id in selectedTaskIds,
                    selectedTaskIds = selectedTaskIds,
                    onToggleSelection = onToggleSelection,
                    isHindi = isHindi,
                    isReorderMode = isReorderModeActive,
                    onEnterReorderMode = onEnterReorderMode,
                    onToggleCompletion = onToggleCompletion,
                    onDeleteTask = onDeleteTaskConfirm,
                    onAddSubtask = onAddSubtask,
                    onMoveTask = { onMoveTask(task) },
                    onEditTask = onEditTask,
                    onMoveUp = {
                        val idx = tasksList.indexOf(task)
                        if (idx > 0) onReorderTasks(idx, idx - 1, tasksList)
                    },
                    onMoveDown = {
                        val idx = tasksList.indexOf(task)
                        if (idx < tasksList.size - 1) onReorderTasks(idx, idx + 1, tasksList)
                    },
                    onReorderSubtasks = onReorderTasks
                )
            }
        }
    }
    if (listState != null) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 90.dp),
            content = renderItems
        )
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 90.dp),
            content = renderItems
        )
    }
}
