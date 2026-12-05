package com.madhumangal.ui.screens

import com.madhumangal.data.NoteTask
import com.madhumangal.data.UserPreferences
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DashboardHelpersTest {

    private val sampleTasks = listOf(
        NoteTask(
            id = 1L,
            title = "Buy milk",
            description = "2 litres",
            categoryGroup = "Shopping",
            priority = NoteTask.PRIORITY_HIGH,
            isLowHangingFruit = true,
            isCompleted = false,
            dueTimeText = "Today",
            orderIndex = 2,
            timestampMillis = 200L
        ),
        NoteTask(
            id = 2L,
            parentId = 1L,
            title = "Whole milk",
            categoryGroup = "Shopping",
            isCompleted = true,
            orderIndex = 0,
            timestampMillis = 210L
        ),
        NoteTask(
            id = 3L,
            title = "Prepare report",
            categoryGroup = "Work",
            priority = NoteTask.PRIORITY_MEDIUM,
            isCompleted = true,
            dueTimeText = "Tomorrow",
            orderIndex = 0,
            timestampMillis = 100L
        ),
        NoteTask(
            id = 4L,
            title = "Archive notes",
            categoryGroup = "Fitness",
            priority = NoteTask.PRIORITY_LOW,
            isCompleted = false,
            dueTimeText = "",
            orderIndex = 1,
            timestampMillis = 300L
        )
    )

    @Test
    fun `computeTaskSummaryStats calculates counts and progress accurately`() {
        val stats = computeTaskSummaryStats(sampleTasks)
        assertEquals(4, stats.totalCount)
        assertEquals(2, stats.completedCount)
        assertEquals(2, stats.pendingCount)
        assertEquals(1, stats.urgentCount)
        assertEquals(1, stats.easyWinsCount)
        assertEquals(0.5f, stats.progressFraction, 0.001f)

        val emptyStats = computeTaskSummaryStats(emptyList())
        assertEquals(0f, emptyStats.progressFraction, 0.001f)
    }

    @Test
    fun `buildAllCategories orders pinned then base then custom and task categories`() {
        val prefs = UserPreferences(
            pinnedCategories = setOf("Fitness"),
            customCategories = setOf("Finance", "Fitness")
        )
        val categories = buildAllCategories(prefs, sampleTasks)
        assertEquals("Fitness", categories.first())
        assertTrue(categories.containsAll(listOf("Shopping", "Work", "Personal", "Urgent", "Ideas", "Finance")))
        assertEquals(categories.distinct().size, categories.size)
    }

    @Test
    fun `processDashboardTaskList filters status horizon search and sorts`() {
        val top = sampleTasks.filter { it.parentId == null }

        val pendingToday = processDashboardTaskList(
            rawList = top,
            selectedStatus = TaskStatusFilter.PENDING,
            selectedHorizon = DueHorizonFilter.TODAY,
            searchQuery = "milk",
            selectedSort = TaskSortOption.CUSTOM
        )
        assertEquals(listOf(1L), pendingToday.map { it.id })

        val upcoming = processDashboardTaskList(
            rawList = top,
            selectedStatus = TaskStatusFilter.ALL,
            selectedHorizon = DueHorizonFilter.UPCOMING,
            searchQuery = "",
            selectedSort = TaskSortOption.CUSTOM
        )
        assertEquals(listOf(3L), upcoming.map { it.id })

        val byCustomOrder = processDashboardTaskList(
            rawList = top,
            selectedStatus = TaskStatusFilter.ALL,
            selectedHorizon = DueHorizonFilter.ALL,
            searchQuery = "",
            selectedSort = TaskSortOption.CUSTOM
        )
        assertEquals(listOf(3L, 4L, 1L), byCustomOrder.map { it.id })

        val byTitle = processDashboardTaskList(
            rawList = top,
            selectedStatus = TaskStatusFilter.ALL,
            selectedHorizon = DueHorizonFilter.ALL,
            searchQuery = "",
            selectedSort = TaskSortOption.TITLE_ASC
        )
        assertEquals(listOf(4L, 1L, 3L), byTitle.map { it.id })
    }

    @Test
    fun `toggleCascadingTaskSelection cascades parent selection and deselection`() {
        val grandchild = NoteTask(id = 5L, parentId = 2L, title = "Organic")
        val tree = sampleTasks + grandchild

        val selected = toggleCascadingTaskSelection(1L, emptySet(), tree)
        assertEquals(setOf(1L, 2L, 5L), selected)

        val deselectedChild = toggleCascadingTaskSelection(2L, selected, tree)
        assertEquals(setOf(1L), deselectedChild)

        val cleared = toggleCascadingTaskSelection(1L, selected, tree)
        assertTrue(cleared.isEmpty())
    }

    @Test
    fun `computeBulkMoveContext enforces sibling boundary packing rules`() {
        val siblings = listOf(
            NoteTask(id = 10L, title = "A"),
            NoteTask(id = 11L, title = "B"),
            NoteTask(id = 12L, title = "C")
        )

        val packedTop = computeBulkMoveContext(setOf(10L, 11L), siblings)
        assertTrue(packedTop.areSameParent)
        assertFalse(packedTop.canMoveUp)
        assertTrue(packedTop.canMoveDown)

        val packedBottom = computeBulkMoveContext(setOf(11L, 12L), siblings)
        assertTrue(packedBottom.canMoveUp)
        assertFalse(packedBottom.canMoveDown)

        val mixedParents = computeBulkMoveContext(setOf(1L, 2L), sampleTasks)
        assertFalse(mixedParents.areSameParent)
        assertFalse(mixedParents.canMoveUp)
        assertFalse(mixedParents.canMoveDown)
    }

    @Test
    fun `buildSelectedTasksExportPayload produces valid output across all 5 formats`() {
        val selected = sampleTasks.filter { it.id in setOf(1L, 2L) }

        val copyOut = buildSelectedTasksExportPayload("copy", selected)
        assertTrue(copyOut.contains("[ ] Buy milk"))
        assertTrue(copyOut.contains("    - [x] Whole milk"))

        val mdOut = buildSelectedTasksExportPayload("md", selected)
        assertTrue(mdOut.contains("- [ ] **Buy milk** `Shopping`"))
        assertTrue(mdOut.contains("  - [x] Whole milk"))

        val txtOut = buildSelectedTasksExportPayload("txt", selected)
        assertTrue(txtOut.contains("Buy milk (Priority: High, Category: Shopping)"))

        val htmlOut = buildSelectedTasksExportPayload("html", selected)
        assertTrue(htmlOut.contains("<strong>Buy milk</strong>"))
        assertTrue(htmlOut.contains("<li class='done'>Whole milk</li>"))

        val jsonOut = buildSelectedTasksExportPayload("json", selected)
        val arr = JSONArray(jsonOut)
        assertEquals(1, arr.length())
        assertEquals("Buy milk", arr.getJSONObject(0).getString("title"))
        assertEquals(1, arr.getJSONObject(0).getJSONArray("subtasks").length())
    }
}
