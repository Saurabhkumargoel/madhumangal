package com.madhumangal.ui.screens

import androidx.compose.ui.graphics.Color
import com.madhumangal.data.NoteTask
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.theme.AccentPurple
import com.madhumangal.ui.theme.ActiveRed
import com.madhumangal.ui.theme.PrimaryBlue
import com.madhumangal.util.AppStrings
import java.util.Locale

enum class TaskSortOption(val label: String) {
    CUSTOM("Custom Order (Draggable)"),
    PRIORITY_DESC("Priority (High → Low)"),
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    TITLE_ASC("Title (A → Z)"),
    STATUS("Pending First")
}

enum class TaskStatusFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    COMPLETED("Done")
}

enum class DueHorizonFilter(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    UPCOMING("Upcoming"),
    NO_DUE("No Date")
}

data class TaskGroupDefinition(
    val id: String,
    val title: String,
    val icon: String,
    val accentColor: Color,
    val taskFilter: (NoteTask) -> Boolean
)

data class DashboardSummaryStats(
    val totalCount: Int,
    val completedCount: Int,
    val pendingCount: Int,
    val urgentCount: Int,
    val easyWinsCount: Int,
    val progressFraction: Float
)

data class BulkMoveContext(
    val areSameParent: Boolean,
    val siblingList: List<NoteTask>,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean
)

private val CORE_CATEGORY_NAMES = listOf("Urgent", "Shopping", "Work", "Personal", "Ideas")
private val BASE_CATEGORIES = listOf("Shopping", "Work", "Personal", "Urgent", "Ideas")

fun computeTaskSummaryStats(tasks: List<NoteTask>): DashboardSummaryStats {
    val totalCount = tasks.size
    val completedCount = tasks.count { it.isCompleted }
    val pendingCount = totalCount - completedCount
    val urgentCount = tasks.count {
        (it.priority == NoteTask.PRIORITY_HIGH || it.categoryGroup.equals("Urgent", ignoreCase = true)) && !it.isCompleted
    }
    val easyWinsCount = tasks.count { it.isLowHangingFruit && !it.isCompleted }
    val progressFraction = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
    return DashboardSummaryStats(
        totalCount = totalCount,
        completedCount = completedCount,
        pendingCount = pendingCount,
        urgentCount = urgentCount,
        easyWinsCount = easyWinsCount,
        progressFraction = progressFraction
    )
}

fun buildAllCategories(userPreferences: UserPreferences, tasks: List<NoteTask>): List<String> {
    val set = linkedSetOf<String>()
    userPreferences.pinnedCategories.forEach { set.add(it) }
    BASE_CATEGORIES.forEach { set.add(it) }
    userPreferences.customCategories.forEach { set.add(it) }
    tasks.map { it.categoryGroup }.forEach { if (it.isNotBlank()) set.add(it) }
    return set.toList()
}

fun buildTaskGroupDefinitions(
    userPreferences: UserPreferences,
    isHindi: Boolean
): List<TaskGroupDefinition> {
    val list = mutableListOf<TaskGroupDefinition>()

    userPreferences.pinnedCategories.forEach { pinnedCat ->
        if (pinnedCat !in CORE_CATEGORY_NAMES) {
            list.add(
                TaskGroupDefinition(
                    id = "pinned_$pinnedCat",
                    title = "📌 $pinnedCat",
                    icon = "⭐",
                    accentColor = AccentPurple,
                    taskFilter = { it.categoryGroup.equals(pinnedCat, ignoreCase = true) }
                )
            )
        }
    }

    list.add(
        TaskGroupDefinition(
            id = "urgent",
            title = if (isHindi) AppStrings.get("cat_urgent", true) else "Urgent & High Priority",
            icon = "🚨",
            accentColor = ActiveRed,
            taskFilter = {
                it.priority == NoteTask.PRIORITY_HIGH ||
                    it.categoryGroup.equals("Urgent", ignoreCase = true) ||
                    it.categoryGroup.contains("ज़रूरी", ignoreCase = true) ||
                    it.categoryGroup.contains("आवश्यक", ignoreCase = true)
            }
        )
    )
    list.add(
        TaskGroupDefinition(
            id = "quick_wins",
            title = if (isHindi) AppStrings.get("cat_quick_wins", true) else "Low-Hanging Fruits (Easy Wins)",
            icon = "⚡",
            accentColor = Color(0xFFF59E0B),
            taskFilter = { it.isLowHangingFruit }
        )
    )
    list.add(
        TaskGroupDefinition(
            id = "shopping",
            title = if (isHindi) AppStrings.get("cat_shopping", true) else "Shopping & Vegetables",
            icon = "🛒",
            accentColor = Color(0xFF10B981),
            taskFilter = {
                it.categoryGroup.equals("Shopping", ignoreCase = true) ||
                    it.categoryGroup.contains("सब्जी", ignoreCase = true) ||
                    it.categoryGroup.contains("खरीदारी", ignoreCase = true)
            }
        )
    )
    list.add(
        TaskGroupDefinition(
            id = "work",
            title = if (isHindi) AppStrings.get("cat_work", true) else "Work & Projects",
            icon = "💼",
            accentColor = PrimaryBlue,
            taskFilter = {
                it.categoryGroup.equals("Work", ignoreCase = true) ||
                    it.categoryGroup.contains("काम", ignoreCase = true) ||
                    it.categoryGroup.contains("कार्य", ignoreCase = true)
            }
        )
    )
    list.add(
        TaskGroupDefinition(
            id = "personal",
            title = if (isHindi) AppStrings.get("cat_personal", true) else "Personal & Family",
            icon = "🏡",
            accentColor = AccentPurple,
            taskFilter = {
                it.categoryGroup.equals("Personal", ignoreCase = true) ||
                    it.categoryGroup.contains("परिवार", ignoreCase = true) ||
                    it.categoryGroup.contains("व्यक्तिगत", ignoreCase = true)
            }
        )
    )
    list.add(
        TaskGroupDefinition(
            id = "ideas",
            title = if (isHindi) AppStrings.get("cat_ideas", true) else "Ideas & Notes",
            icon = "💡",
            accentColor = Color(0xFF06B6D4),
            taskFilter = {
                it.categoryGroup.equals("Ideas", ignoreCase = true) ||
                    it.categoryGroup.equals("General", ignoreCase = true) ||
                    it.categoryGroup.contains("विचार", ignoreCase = true) ||
                    it.categoryGroup.contains("नोट्स", ignoreCase = true)
            }
        )
    )

    userPreferences.customCategories.forEach { customCat ->
        if (list.none { it.id == "pinned_$customCat" || it.id.equals(customCat, ignoreCase = true) }) {
            list.add(
                TaskGroupDefinition(
                    id = "custom_$customCat",
                    title = customCat,
                    icon = "🏷️",
                    accentColor = PrimaryBlue,
                    taskFilter = { it.categoryGroup.equals(customCat, ignoreCase = true) }
                )
            )
        }
    }

    return list
}

fun processDashboardTaskList(
    rawList: List<NoteTask>,
    selectedStatus: TaskStatusFilter,
    selectedHorizon: DueHorizonFilter,
    searchQuery: String,
    selectedSort: TaskSortOption
): List<NoteTask> {
    var filtered = when (selectedStatus) {
        TaskStatusFilter.ALL -> rawList
        TaskStatusFilter.PENDING -> rawList.filter { !it.isCompleted }
        TaskStatusFilter.COMPLETED -> rawList.filter { it.isCompleted }
    }

    filtered = when (selectedHorizon) {
        DueHorizonFilter.ALL -> filtered
        DueHorizonFilter.TODAY -> filtered.filter {
            it.dueTimeText.contains("Today", ignoreCase = true) ||
                it.dueTimeText.contains("Evening", ignoreCase = true)
        }
        DueHorizonFilter.UPCOMING -> filtered.filter {
            it.dueTimeText.isNotBlank() && !it.dueTimeText.contains("Today", ignoreCase = true)
        }
        DueHorizonFilter.NO_DUE -> filtered.filter { it.dueTimeText.isBlank() }
    }

    if (searchQuery.isNotBlank()) {
        val q = searchQuery.lowercase(Locale.ROOT)
        filtered = filtered.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.description.lowercase(Locale.ROOT).contains(q) ||
                it.categoryGroup.lowercase(Locale.ROOT).contains(q)
        }
    }

    return when (selectedSort) {
        TaskSortOption.CUSTOM -> filtered.sortedWith(
            compareBy<NoteTask> { it.orderIndex }
                .thenByDescending { it.timestampMillis }
        )
        TaskSortOption.PRIORITY_DESC -> filtered.sortedWith(
            compareBy<NoteTask> { it.isCompleted }
                .thenByDescending { it.priority }
                .thenByDescending { it.timestampMillis }
        )
        TaskSortOption.DATE_DESC -> filtered.sortedByDescending { it.timestampMillis }
        TaskSortOption.DATE_ASC -> filtered.sortedBy { it.timestampMillis }
        TaskSortOption.TITLE_ASC -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
        TaskSortOption.STATUS -> filtered.sortedWith(
            compareBy<NoteTask> { it.isCompleted }
                .thenByDescending { it.priority }
        )
    }
}

fun toggleCascadingTaskSelection(
    taskId: Long,
    selectedTaskIds: Set<Long>,
    tasks: List<NoteTask>
): Set<Long> {
    val descendants = mutableSetOf<Long>()
    fun collectDescendants(pid: Long) {
        tasks.filter { it.parentId == pid }.forEach { child ->
            descendants.add(child.id)
            collectDescendants(child.id)
        }
    }
    collectDescendants(taskId)
    return if (taskId in selectedTaskIds) {
        selectedTaskIds - taskId - descendants
    } else {
        selectedTaskIds + taskId + descendants
    }
}

fun canBulkMoveUp(selectedIds: Set<Long>, siblings: List<NoteTask>): Boolean {
    if (selectedIds.isEmpty()) return false
    val indices = siblings.mapIndexedNotNull { idx, task -> if (task.id in selectedIds) idx else null }
    if (indices.size != selectedIds.size) return false
    val isPackedAtTop = indices.mapIndexed { i, idx -> idx == i }.all { it }
    return !isPackedAtTop
}

fun canBulkMoveDown(selectedIds: Set<Long>, siblings: List<NoteTask>): Boolean {
    if (selectedIds.isEmpty()) return false
    val indices = siblings.mapIndexedNotNull { idx, task -> if (task.id in selectedIds) idx else null }
    if (indices.size != selectedIds.size) return false
    val n = siblings.size
    val k = indices.size
    val isPackedAtBottom = indices.mapIndexed { i, idx -> idx == n - k + i }.all { it }
    return !isPackedAtBottom
}

fun computeBulkMoveContext(selectedTaskIds: Set<Long>, tasks: List<NoteTask>): BulkMoveContext {
    val selectedList = tasks.filter { it.id in selectedTaskIds }
    val firstPid = selectedList.firstOrNull()?.parentId
    val areSameParent = selectedList.isNotEmpty() && selectedList.all { it.parentId == firstPid }
    val siblingList = if (areSameParent) {
        if (firstPid == null) {
            tasks.filter { it.parentId == null }
        } else {
            tasks.filter { it.parentId == firstPid }
        }
    } else {
        emptyList()
    }
    return BulkMoveContext(
        areSameParent = areSameParent,
        siblingList = siblingList,
        canMoveUp = areSameParent && canBulkMoveUp(selectedTaskIds, siblingList),
        canMoveDown = areSameParent && canBulkMoveDown(selectedTaskIds, siblingList)
    )
}
