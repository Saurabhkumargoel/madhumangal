@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.madhumangal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.madhumangal.data.NoteTask
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.DarkBackground
import com.madhumangal.util.AppStrings
import java.util.Locale

@Composable
fun DashboardTab(
    tasks: List<NoteTask>,
    lowHangingFruits: List<NoteTask>,
    userPreferences: UserPreferences,
    onToggleCompletion: (Long, Boolean) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onCreateTask: (String, String, Int, Boolean, String, Long?, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onAddSubtask: (Long, String) -> Unit = { _, _ -> },
    onMoveTaskToCategory: (Long, String) -> Unit = { _, _ -> },
    onTogglePinCategory: (String) -> Unit = {},
    onAddCustomCategory: (String) -> Unit = {},
    onDeleteCustomCategory: (String) -> Unit = {},
    onExportDashboard: (String) -> Unit = {},
    onOpenAiAsk: () -> Unit = {},
    onEditTask: (Long, String, String, Int, Boolean, String) -> Unit = { _, _, _, _, _, _ -> },
    onReorderTasks: (Int, Int, List<NoteTask>) -> Unit = { _, _, _ -> },
    onReorderGroups: (Int, Int, List<String>) -> Unit = { _, _, _ -> },
    onReorderTasksBulk: ((Set<Long>, Boolean, List<NoteTask>) -> Unit)? = null,
    onDeleteTasksBulk: ((Set<Long>) -> Unit)? = null,
    onImportTasksJson: ((String, (Boolean, String) -> Unit) -> Unit)? = null,
    isRecording: Boolean = false,
    elapsedSeconds: Long = 0L,
    onToggleRecording: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHindi = userPreferences.appLanguage == "hi"
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 40 }
    }

    var selectedMainTab by remember { mutableIntStateOf(0) }
    var selectedSort by remember { mutableStateOf(TaskSortOption.CUSTOM) }
    var selectedStatus by remember { mutableStateOf(TaskStatusFilter.ALL) }
    var selectedHorizon by remember { mutableStateOf(DueHorizonFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var isSortMenuOpen by remember { mutableStateOf(false) }
    var selectedCategoryTag by remember { mutableStateOf("Shopping") }

    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddGroupDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<NoteTask?>(null) }
    var subtaskParentTask by remember { mutableStateOf<NoteTask?>(null) }
    var moveTargetTask by remember { mutableStateOf<NoteTask?>(null) }

    var isSelectionModeActive by remember { mutableStateOf(false) }
    var selectedTaskIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var taskToDeleteConfirm by remember { mutableStateOf<NoteTask?>(null) }
    var categoryToDeleteConfirm by remember { mutableStateOf<String?>(null) }
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }

    var isReorderModeActive by remember { mutableStateOf(false) }
    var isFabExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = isSelectionModeActive || isReorderModeActive) {
        if (isSelectionModeActive) {
            isSelectionModeActive = false
            selectedTaskIds = emptySet()
        } else {
            isReorderModeActive = false
        }
    }

    fun toggleTaskSelection(taskId: Long) {
        val updated = toggleCascadingTaskSelection(taskId, selectedTaskIds, tasks)
        selectedTaskIds = updated
        isSelectionModeActive = updated.isNotEmpty()
    }

    val expandedGroups = remember {
        mutableStateMapOf(
            "urgent" to true,
            "quick_wins" to true,
            "shopping" to true,
            "work" to true,
            "personal" to true,
            "ideas" to true
        )
    }

    val timerStr = String.format(Locale.US, "%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
    val summaryStats = computeTaskSummaryStats(tasks)
    val allCategories = remember(userPreferences.customCategories, tasks) {
        buildAllCategories(userPreferences, tasks)
    }
    val taskGroups = remember(userPreferences.pinnedCategories, userPreferences.customCategories, isHindi) {
        buildTaskGroupDefinitions(userPreferences, isHindi)
    }
    val mainTabs = if (isHindi) {
        listOf(
            AppStrings.get("tab_grouped", true),
            AppStrings.get("tab_priority", true),
            AppStrings.get("tab_easy_wins", true),
            AppStrings.get("tab_categories", true)
        )
    } else {
        listOf("All (Grouped)", "🚨 Priority", "⚡ Easy Wins", "🏷️ By Category")
    }

    val topLevelTasks = tasks.filter { it.parentId == null }
    val processList: (List<NoteTask>) -> List<NoteTask> = { raw ->
        processDashboardTaskList(raw, selectedStatus, selectedHorizon, searchQuery, selectedSort)
    }
    val handleReorderTasks: (Int, Int, List<NoteTask>) -> Unit = { from, to, list ->
        selectedSort = TaskSortOption.CUSTOM
        onReorderTasks(from, to, list)
    }
    val handleReorderGroups: (Int, Int, List<String>) -> Unit = { from, to, names ->
        selectedSort = TaskSortOption.CUSTOM
        onReorderGroups(from, to, names)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            DashboardTopBar(
                isScrolled = isScrolled,
                isHindi = isHindi,
                isRecording = isRecording,
                timerStr = timerStr,
                onExportDashboard = onExportDashboard,
                onToggleRecording = onToggleRecording
            )

            Spacer(modifier = Modifier.height(8.dp))

            DashboardSummarySection(
                isScrolled = isScrolled,
                isHindi = isHindi,
                stats = summaryStats
            )

            ReorderModeBanner(
                visible = isReorderModeActive,
                isHindi = isHindi,
                onDismiss = { isReorderModeActive = false }
            )

            Spacer(modifier = Modifier.height(8.dp))

            DashboardMainTabsRow(
                mainTabs = mainTabs,
                selectedMainTab = selectedMainTab,
                onSelectTab = { selectedMainTab = it }
            )

            Spacer(modifier = Modifier.height(8.dp))

            DashboardFilterBar(
                isHindi = isHindi,
                selectedStatus = selectedStatus,
                onSelectStatus = { selectedStatus = it },
                selectedHorizon = selectedHorizon,
                onSelectHorizon = { selectedHorizon = it },
                selectedSort = selectedSort,
                onSelectSort = { selectedSort = it },
                isSortMenuOpen = isSortMenuOpen,
                onSortMenuOpenChange = { isSortMenuOpen = it },
                isSearchExpanded = isSearchExpanded,
                onToggleSearch = {
                    isSearchExpanded = !isSearchExpanded
                    if (!isSearchExpanded) searchQuery = ""
                },
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onOpenImportJson = { showImportJsonDialog = true }
            )

            DashboardSelectionBar(
                visible = isSelectionModeActive,
                isHindi = isHindi,
                selectedTaskIds = selectedTaskIds,
                tasks = tasks,
                onExitSelection = {
                    isSelectionModeActive = false
                    selectedTaskIds = emptySet()
                },
                onBulkMove = { moveUp, siblingList ->
                    selectedSort = TaskSortOption.CUSTOM
                    onReorderTasksBulk?.invoke(selectedTaskIds, moveUp, siblingList)
                },
                onRequestBulkDelete = { showBulkDeleteConfirm = true },
                onExportSelected = { format ->
                    executeSelectedTasksExport(context, format, selectedTaskIds, tasks, isHindi)
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            DashboardTabContentRouter(
                selectedMainTab = selectedMainTab,
                taskGroups = taskGroups,
                allCategories = allCategories,
                selectedCategoryTag = selectedCategoryTag,
                topLevelTasks = topLevelTasks,
                allTasks = tasks,
                expandedGroups = expandedGroups,
                listState = listState,
                isScrolled = isScrolled,
                isHindi = isHindi,
                userPreferences = userPreferences,
                isSelectionModeActive = isSelectionModeActive,
                selectedTaskIds = selectedTaskIds,
                isReorderModeActive = isReorderModeActive,
                processList = processList,
                onSelectCategory = { selectedCategoryTag = it },
                onOpenAddCategory = { showAddCategoryDialog = true },
                onTogglePinCategory = onTogglePinCategory,
                onRequestDeleteCategory = { categoryToDeleteConfirm = it },
                onToggleSelection = ::toggleTaskSelection,
                onEnterReorderMode = { isReorderModeActive = true },
                onToggleCompletion = onToggleCompletion,
                onDeleteTaskConfirm = { taskToDeleteConfirm = it },
                onAddSubtask = { subtaskParentTask = it },
                onMoveTask = { moveTargetTask = it },
                onEditTask = { taskToEdit = it },
                onReorderTasks = handleReorderTasks,
                onReorderGroups = handleReorderGroups,
                onDeleteCustomCategory = onDeleteCustomCategory,
                onRequestAddTaskInCategory = { cat ->
                    selectedCategoryTag = cat
                    showAddTaskDialog = true
                }
            )
        }

        DashboardFabSpeedDial(
            isExpanded = isFabExpanded,
            isHindi = isHindi,
            onToggleExpanded = { isFabExpanded = !isFabExpanded },
            onAddGroup = {
                isFabExpanded = false
                showAddGroupDialog = true
            },
            onAddTask = {
                isFabExpanded = false
                showAddTaskDialog = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 20.dp, end = 16.dp)
                .zIndex(15f)
        )

        DashboardAskAiPill(
            isHindi = isHindi,
            onClick = onOpenAiAsk,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp)
                .zIndex(14f)
        )

        DashboardDialogHost(
            isHindi = isHindi,
            allCategories = allCategories,
            showAddTaskDialog = showAddTaskDialog,
            onDismissAddTask = { showAddTaskDialog = false },
            onCreateTask = onCreateTask,
            subtaskParentTask = subtaskParentTask,
            onDismissAddSubtask = { subtaskParentTask = null },
            onAddSubtask = onAddSubtask,
            showAddCategoryDialog = showAddCategoryDialog,
            onDismissAddCategory = { showAddCategoryDialog = false },
            onCreateCategory = { name ->
                onAddCustomCategory(name)
                selectedCategoryTag = name.trim()
            },
            moveTargetTask = moveTargetTask,
            onDismissMoveTask = { moveTargetTask = null },
            onMoveTaskToCategory = onMoveTaskToCategory,
            showAddGroupDialog = showAddGroupDialog,
            onDismissAddGroup = { showAddGroupDialog = false },
            onAddGroup = onAddCustomCategory,
            taskToEdit = taskToEdit,
            onDismissEditTask = { taskToEdit = null },
            onEditTask = onEditTask,
            taskToDeleteConfirm = taskToDeleteConfirm,
            onDismissDeleteTask = { taskToDeleteConfirm = null },
            onDeleteTask = onDeleteTask,
            categoryToDeleteConfirm = categoryToDeleteConfirm,
            onDismissDeleteCategory = { categoryToDeleteConfirm = null },
            onConfirmDeleteCategory = { deleted ->
                onDeleteCustomCategory(deleted)
                if (selectedCategoryTag == deleted) selectedCategoryTag = "Shopping"
            },
            showBulkDeleteConfirm = showBulkDeleteConfirm,
            selectedCount = selectedTaskIds.size,
            onDismissBulkDelete = { showBulkDeleteConfirm = false },
            onConfirmBulkDelete = {
                onDeleteTasksBulk?.invoke(selectedTaskIds)
                selectedTaskIds = emptySet()
                isSelectionModeActive = false
                showBulkDeleteConfirm = false
            },
            showImportJsonDialog = showImportJsonDialog,
            importJsonText = importJsonText,
            onImportJsonTextChange = { importJsonText = it },
            onDismissImportJson = { showImportJsonDialog = false },
            onImportTasksJson = onImportTasksJson
        )
    }
}
