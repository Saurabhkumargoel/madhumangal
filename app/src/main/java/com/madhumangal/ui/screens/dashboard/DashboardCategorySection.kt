@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.madhumangal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.madhumangal.data.NoteTask
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.CardBorder
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.ui.theme.SurfaceDark
import com.madhumangal.ui.theme.TextMuted
import com.madhumangal.ui.theme.TextSecondary

@Composable
fun DashboardCategoryTabContent(
    isHindi: Boolean,
    allCategories: List<String>,
    selectedCategoryTag: String,
    userPreferences: UserPreferences,
    topLevelTasks: List<NoteTask>,
    allTasks: List<NoteTask>,
    isSelectionModeActive: Boolean,
    selectedTaskIds: Set<Long>,
    isReorderModeActive: Boolean,
    processTaskList: (List<NoteTask>) -> List<NoteTask>,
    onSelectCategory: (String) -> Unit,
    onOpenAddCategory: () -> Unit,
    onTogglePinCategory: (String) -> Unit,
    onRequestDeleteCategory: (String) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onEnterReorderMode: () -> Unit,
    onToggleCompletion: (Long, Boolean) -> Unit,
    onDeleteTaskConfirm: (NoteTask) -> Unit,
    onAddSubtask: (NoteTask) -> Unit,
    onMoveTask: (NoteTask) -> Unit,
    onEditTask: (NoteTask) -> Unit,
    onReorderTasks: (Int, Int, List<NoteTask>) -> Unit
) {
    Column {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.clickable(onClick = onOpenAddCategory)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Category", tint = PrimaryBlue, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isHindi) "नई श्रेणी" else "New Category", fontSize = 11.sp, color = PrimaryBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }

            items(allCategories) { cat ->
                val isPinned = userPreferences.pinnedCategories.contains(cat)
                val count = topLevelTasks.count { it.categoryGroup.equals(cat, ignoreCase = true) }

                FilterChip(
                    selected = selectedCategoryTag == cat,
                    onClick = { onSelectCategory(cat) },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isPinned) Text("📌 ", fontSize = 10.sp)
                            Text("$cat ($count)", fontSize = 11.sp)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlue,
                        selectedLabelColor = DarkBackground,
                        containerColor = SurfaceDark,
                        labelColor = TextSecondary
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isCurrentPinned = userPreferences.pinnedCategories.contains(selectedCategoryTag)
            val isCustom = userPreferences.customCategories.contains(selectedCategoryTag)

            Text(
                text = if (isHindi) "श्रेणी: $selectedCategoryTag" else "Category: $selectedCategoryTag",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlue
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onTogglePinCategory(selectedCategoryTag) },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(12.dp), tint = if (isCurrentPinned) AccentPurple else TextMuted)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (isCurrentPinned) (if (isHindi) "अनपिन करें" else "Unpin") else (if (isHindi) "पिन करें" else "Pin to Top"),
                        fontSize = 10.sp,
                        color = if (isCurrentPinned) AccentPurple else TextMuted
                    )
                }

                if (isCustom) {
                    OutlinedButton(
                        onClick = { onRequestDeleteCategory(selectedCategoryTag) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(12.dp), tint = ActiveRed)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isHindi) "हटाएं" else "Delete", fontSize = 10.sp, color = ActiveRed)
                    }
                }
            }
        }

        val catTasks = processTaskList(topLevelTasks.filter { it.categoryGroup.equals(selectedCategoryTag, ignoreCase = true) })
        DashboardFlatTaskList(
            tasksList = catTasks,
            allTasks = allTasks,
            emptyMessage = if (isHindi) "$selectedCategoryTag में कोई कार्य नहीं मिला" else "No tasks found under $selectedCategoryTag",
            listState = null,
            isHindi = isHindi,
            isSelectionModeActive = isSelectionModeActive,
            selectedTaskIds = selectedTaskIds,
            isReorderModeActive = isReorderModeActive,
            onToggleSelection = onToggleSelection,
            onEnterReorderMode = onEnterReorderMode,
            onToggleCompletion = onToggleCompletion,
            onDeleteTaskConfirm = onDeleteTaskConfirm,
            onAddSubtask = onAddSubtask,
            onMoveTask = onMoveTask,
            onEditTask = onEditTask,
            onReorderTasks = onReorderTasks
        )
    }
}

@Composable
fun DashboardTabContentRouter(
    selectedMainTab: Int,
    taskGroups: List<TaskGroupDefinition>,
    allCategories: List<String>,
    selectedCategoryTag: String,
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
    processList: (List<NoteTask>) -> List<NoteTask>,
    onSelectCategory: (String) -> Unit,
    onOpenAddCategory: () -> Unit,
    onTogglePinCategory: (String) -> Unit,
    onRequestDeleteCategory: (String) -> Unit,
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
    when (selectedMainTab) {
        0 -> DashboardGroupedTabContent(
            taskGroups = taskGroups,
            topLevelTasks = topLevelTasks,
            allTasks = allTasks,
            expandedGroups = expandedGroups,
            listState = listState,
            isScrolled = isScrolled,
            isHindi = isHindi,
            userPreferences = userPreferences,
            isSelectionModeActive = isSelectionModeActive,
            selectedTaskIds = selectedTaskIds,
            isReorderModeActive = isReorderModeActive,
            processTaskList = processList,
            onToggleSelection = onToggleSelection,
            onEnterReorderMode = onEnterReorderMode,
            onToggleCompletion = onToggleCompletion,
            onDeleteTaskConfirm = onDeleteTaskConfirm,
            onAddSubtask = onAddSubtask,
            onMoveTask = onMoveTask,
            onEditTask = onEditTask,
            onReorderTasks = onReorderTasks,
            onReorderGroups = onReorderGroups,
            onDeleteCustomCategory = onDeleteCustomCategory,
            onRequestAddTaskInCategory = onRequestAddTaskInCategory
        )
        1, 2 -> {
            val rawTasks = if (selectedMainTab == 1) {
                topLevelTasks.sortedWith(
                    compareBy<NoteTask> { it.isCompleted }
                        .thenByDescending { it.priority }
                        .thenByDescending { it.timestampMillis }
                )
            } else {
                topLevelTasks.filter { it.isLowHangingFruit }
            }
            val emptyMessage = if (selectedMainTab == 1) {
                if (isHindi) "वर्तमान फ़िल्टर से कोई जरूरी कार्य नहीं मिला" else "No priority tasks matching current filter"
            } else {
                if (isHindi) "अभी तक कोई त्वरित कार्य नहीं मिला" else "No quick wins detected yet"
            }
            DashboardFlatTaskList(
                tasksList = processList(rawTasks),
                allTasks = allTasks,
                emptyMessage = emptyMessage,
                listState = listState,
                isHindi = isHindi,
                isSelectionModeActive = isSelectionModeActive,
                selectedTaskIds = selectedTaskIds,
                isReorderModeActive = isReorderModeActive,
                onToggleSelection = onToggleSelection,
                onEnterReorderMode = onEnterReorderMode,
                onToggleCompletion = onToggleCompletion,
                onDeleteTaskConfirm = onDeleteTaskConfirm,
                onAddSubtask = onAddSubtask,
                onMoveTask = onMoveTask,
                onEditTask = onEditTask,
                onReorderTasks = onReorderTasks
            )
        }
        3 -> DashboardCategoryTabContent(
            isHindi = isHindi,
            allCategories = allCategories,
            selectedCategoryTag = selectedCategoryTag,
            userPreferences = userPreferences,
            topLevelTasks = topLevelTasks,
            allTasks = allTasks,
            isSelectionModeActive = isSelectionModeActive,
            selectedTaskIds = selectedTaskIds,
            isReorderModeActive = isReorderModeActive,
            processTaskList = processList,
            onSelectCategory = onSelectCategory,
            onOpenAddCategory = onOpenAddCategory,
            onTogglePinCategory = onTogglePinCategory,
            onRequestDeleteCategory = onRequestDeleteCategory,
            onToggleSelection = onToggleSelection,
            onEnterReorderMode = onEnterReorderMode,
            onToggleCompletion = onToggleCompletion,
            onDeleteTaskConfirm = onDeleteTaskConfirm,
            onAddSubtask = onAddSubtask,
            onMoveTask = onMoveTask,
            onEditTask = onEditTask,
            onReorderTasks = onReorderTasks
        )
    }
}
