package com.madhumangal.ui.viewmodel

import com.madhumangal.MadhumangalApplication
import com.madhumangal.ai.TinyAiProcessor
import com.madhumangal.data.NoteTask
import com.madhumangal.data.NoteTaskDao
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class MainViewModelTaskDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val noteTaskDao: NoteTaskDao,
    private val prefsRepo: PreferencesRepository
) {

    fun toggleTaskCompletion(id: Long, isCompleted: Boolean) {
        scope.launch(Dispatchers.IO) {
            noteTaskDao.updateTaskCompletion(id, isCompleted)
            val current = noteTaskDao.getTaskById(id) ?: return@launch
            var currentParentId = current.parentId
            while (currentParentId != null) {
                val parent = noteTaskDao.getTaskById(currentParentId) ?: break
                if (parent.autoCompleteOnSubtasksDone) {
                    val siblings = noteTaskDao.getSubtasksForParent(currentParentId)
                    val allCompleted = siblings.isNotEmpty() && siblings.all { it.isCompleted }
                    if (allCompleted != parent.isCompleted) {
                        noteTaskDao.updateTaskCompletion(currentParentId, allCompleted)
                    }
                }
                currentParentId = parent.parentId
            }
        }
    }

    fun createTask(
        title: String,
        categoryGroup: String,
        priority: Int,
        isLowHangingFruit: Boolean,
        dueText: String,
        parentId: Long?,
        autoCompleteOnSubtasksDone: Boolean
    ) {
        scope.launch(Dispatchers.IO) {
            val (dueDate, parsedDueText) = if (dueText.isNotBlank()) {
                Pair(null, dueText)
            } else {
                TinyAiProcessor().extractTemporalInfo(title)
            }
            val task = NoteTask(
                transcriptionId = null,
                title = title.trim(),
                description = "Manually created task",
                categoryGroup = categoryGroup.trim().ifBlank { "Ideas" },
                priority = priority,
                isLowHangingFruit = isLowHangingFruit,
                parentId = parentId,
                autoCompleteOnSubtasksDone = autoCompleteOnSubtasksDone,
                dueDateMillis = dueDate,
                dueTimeText = parsedDueText.ifBlank { dueText },
                timestampMillis = System.currentTimeMillis()
            )
            try {
                noteTaskDao.insertTask(task)
                AppLogger.i("TASK", "Created manual task: '${task.title}' under group '${task.categoryGroup}'")
            } catch (e: Exception) {
                AppLogger.e("TASK", "Failed to insert manual task '${task.title}'", e)
            }
        }
    }

    fun addSubtask(parentId: Long, title: String) {
        scope.launch(Dispatchers.IO) {
            val parent = noteTaskDao.getTaskById(parentId) ?: return@launch
            val existingSubtasks = noteTaskDao.getSubtasksForParent(parentId)
            val subtask = NoteTask(
                transcriptionId = parent.transcriptionId,
                title = title.trim(),
                description = "Subtask of: ${parent.title}",
                categoryGroup = parent.categoryGroup,
                priority = parent.priority,
                isLowHangingFruit = parent.isLowHangingFruit,
                parentId = parentId,
                autoCompleteOnSubtasksDone = true,
                orderIndex = existingSubtasks.size,
                timestampMillis = System.currentTimeMillis()
            )
            noteTaskDao.insertTask(subtask)
            if (parent.isCompleted && parent.autoCompleteOnSubtasksDone) {
                noteTaskDao.updateTaskCompletion(parentId, false)
            }
        }
    }

    fun deleteTask(id: Long) {
        scope.launch(Dispatchers.IO) {
            noteTaskDao.deleteSubtasks(id)
            noteTaskDao.deleteTask(id)
        }
    }

    fun moveTaskToCategory(id: Long, newCategory: String) {
        scope.launch(Dispatchers.IO) {
            noteTaskDao.updateTaskCategory(id, newCategory)
            val subtasks = noteTaskDao.getSubtasksForParent(id)
            for (sub in subtasks) {
                noteTaskDao.updateTaskCategory(sub.id, newCategory)
            }
        }
    }

    fun togglePinCategory(categoryName: String) {
        scope.launch {
            val prefs = prefsRepo.userPreferencesFlow.first()
            val updated = prefs.pinnedCategories.toMutableSet().apply {
                if (!add(categoryName)) remove(categoryName)
            }
            prefsRepo.updatePinnedCategories(updated)
        }
    }

    fun addCustomCategory(categoryName: String) {
        if (categoryName.isBlank()) return
        scope.launch {
            val prefs = prefsRepo.userPreferencesFlow.first()
            prefsRepo.updateCustomCategories(prefs.customCategories + categoryName.trim())
        }
    }

    fun deleteCustomCategory(categoryName: String) {
        scope.launch {
            val prefs = prefsRepo.userPreferencesFlow.first()
            prefsRepo.updateCustomCategories(prefs.customCategories - categoryName)
            if (prefs.pinnedCategories.contains(categoryName)) {
                prefsRepo.updatePinnedCategories(prefs.pinnedCategories - categoryName)
            }
        }
    }

    fun editTask(
        id: Long,
        title: String,
        category: String,
        priority: Int,
        isLowHangingFruit: Boolean,
        dueText: String
    ) {
        scope.launch(Dispatchers.IO) {
            val existing = noteTaskDao.getTaskById(id) ?: return@launch
            val (dueDate, parsedDueText) = if (dueText.isNotBlank()) {
                Pair(null, dueText)
            } else {
                TinyAiProcessor().extractTemporalInfo(title)
            }
            noteTaskDao.insertTask(
                existing.copy(
                    title = title.trim(),
                    categoryGroup = category.trim().ifBlank { existing.categoryGroup },
                    priority = priority,
                    isLowHangingFruit = isLowHangingFruit,
                    dueDateMillis = dueDate ?: existing.dueDateMillis,
                    dueTimeText = parsedDueText.ifBlank { dueText }
                )
            )
        }
    }

    fun reorderTasks(fromIndex: Int, toIndex: Int, tasks: List<NoteTask>) {
        scope.launch(Dispatchers.IO) {
            val mutableList = tasks.toMutableList()
            if (fromIndex in mutableList.indices && toIndex in mutableList.indices) {
                val item = mutableList.removeAt(fromIndex)
                mutableList.add(toIndex, item)
                mutableList.forEachIndexed { index, task ->
                    noteTaskDao.updateTaskOrder(task.id, index)
                }
            }
        }
    }

    fun moveTaskRelative(task: NoteTask, siblings: List<NoteTask>, delta: Int) {
        val index = siblings.indexOfFirst { it.id == task.id }
        val target = index + delta
        if (index in siblings.indices && target in siblings.indices) {
            reorderTasks(index, target, siblings)
        }
    }

    fun reorderTasksBulk(selectedIds: Set<Long>, moveUp: Boolean, siblingTasks: List<NoteTask>) {
        if (selectedIds.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val list = siblingTasks.toMutableList()
            val n = list.size
            if (moveUp) {
                for (i in 1 until n) {
                    if (list[i].id in selectedIds && list[i - 1].id !in selectedIds) {
                        val temp = list[i]; list[i] = list[i - 1]; list[i - 1] = temp
                    }
                }
            } else {
                for (i in n - 2 downTo 0) {
                    if (list[i].id in selectedIds && list[i + 1].id !in selectedIds) {
                        val temp = list[i]; list[i] = list[i + 1]; list[i + 1] = temp
                    }
                }
            }
            list.forEachIndexed { index, task -> noteTaskDao.updateTaskOrder(task.id, index) }
        }
    }

    fun deleteTasksBulk(taskIds: Set<Long>) {
        if (taskIds.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            taskIds.forEach { id ->
                noteTaskDao.deleteSubtasks(id)
                noteTaskDao.deleteTask(id)
            }
        }
    }

    fun importTasksFromJson(rawJsonStr: String, onComplete: (Boolean, String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                var cleanStr = rawJsonStr.trim()
                if (cleanStr.startsWith("```json")) {
                    cleanStr = cleanStr.removePrefix("```json").substringBeforeLast("```").trim()
                } else if (cleanStr.startsWith("```")) {
                    cleanStr = cleanStr.removePrefix("```").substringBeforeLast("```").trim()
                }
                cleanStr = cleanStr.lines().joinToString("\n") { line ->
                    if (line.contains("//")) line.substringBefore("//").trim() else line
                }.trim()

                if (cleanStr.isBlank() || cleanStr == "{}" || cleanStr == "[]") {
                    withContext(Dispatchers.Main) { onComplete(false, "JSON is empty. No tasks imported.") }
                    return@launch
                }

                val tasksArray = if (cleanStr.startsWith("[")) {
                    JSONArray(cleanStr)
                } else {
                    val root = JSONObject(cleanStr)
                    root.optJSONArray("tasks") ?: root.optJSONArray("data") ?: JSONArray().apply { put(root) }
                }

                var importedCount = 0
                for (i in 0 until tasksArray.length()) {
                    val obj = tasksArray.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isBlank()) continue
                    val cat = obj.optString("category", obj.optString("categoryGroup", "General"))
                    val parentTask = NoteTask(
                        title = title,
                        description = obj.optString("description", ""),
                        categoryGroup = cat,
                        priority = obj.optInt("priority", NoteTask.PRIORITY_MEDIUM),
                        isLowHangingFruit = obj.optBoolean("isLowHangingFruit", false),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        autoCompleteOnSubtasksDone = obj.optBoolean("autoCompleteOnSubtasksDone", true),
                        dueDateMillis = if (obj.has("dueDateMillis") && !obj.isNull("dueDateMillis")) obj.getLong("dueDateMillis") else null,
                        dueTimeText = obj.optString("dueTimeText", "")
                    )
                    val parentId = noteTaskDao.insertTask(parentTask)
                    importedCount++

                    val subtasksArray = obj.optJSONArray("subtasks") ?: obj.optJSONArray("children")
                    if (subtasksArray != null) {
                        for (s in 0 until subtasksArray.length()) {
                            val subObj = subtasksArray.optJSONObject(s)
                            val subTitle = subObj?.optString("title", "")?.trim() ?: subtasksArray.optString(s, "").trim()
                            if (subTitle.isNotBlank()) {
                                noteTaskDao.insertTask(
                                    NoteTask(
                                        parentId = parentId,
                                        title = subTitle,
                                        categoryGroup = cat,
                                        priority = subObj?.optInt("priority", NoteTask.PRIORITY_MEDIUM) ?: NoteTask.PRIORITY_MEDIUM,
                                        isCompleted = subObj?.optBoolean("isCompleted", false) ?: false
                                    )
                                )
                                importedCount++
                            }
                        }
                    }
                }
                withContext(Dispatchers.Main) { onComplete(true, "Successfully imported $importedCount task(s)!") }
            } catch (e: Exception) {
                AppLogger.e("IMPORT", "Failed importing tasks from JSON", e)
                withContext(Dispatchers.Main) { onComplete(false, "Failed to import tasks: ${e.message}") }
            }
        }
    }

    fun reorderCategoryGroups(fromIndex: Int, toIndex: Int, categories: List<String>) {
        scope.launch(Dispatchers.IO) {
            val mutableList = categories.toMutableList()
            if (fromIndex in mutableList.indices && toIndex in mutableList.indices) {
                val item = mutableList.removeAt(fromIndex)
                mutableList.add(toIndex, item)
                prefsRepo.updateCustomCategories(mutableList.toSet())
            }
        }
    }

    fun updateTaskDetails(id: Long, title: String, description: String, category: String, priority: Int) {
        scope.launch(Dispatchers.IO) {
            noteTaskDao.updateTaskDetails(id, title.trim(), description.trim(), category.trim(), priority)
        }
    }

    fun exportDashboardToFile(format: String, onComplete: (Boolean, String, File?) -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val allTasks = noteTaskDao.getAllTasksList()
                val prefs = prefsRepo.userPreferencesFlow.first()
                val notesDir = AppStorageManager.getNotesDirectory(app, prefs.notesFolderPath)
                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val isHtml = format.lowercase(Locale.ROOT) == "html"
                val exportFile = File(notesDir, if (isHtml) "dashboard_tasks_$timeStamp.html" else "dashboard_tasks_$timeStamp.md")
                exportFile.writeText(if (isHtml) buildDashboardHtml(allTasks) else buildDashboardMarkdown(allTasks))
                withContext(Dispatchers.Main) {
                    onComplete(true, "✅ Exported to ${exportFile.name} in Notes folder!", exportFile)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onComplete(false, "Export failed: ${e.message}", null) }
            }
        }
    }

    private fun buildDashboardHtml(allTasks: List<NoteTask>): String = buildString {
        append("<!DOCTYPE html>\n<html>\n<head>\n<meta charset=\"UTF-8\">\n")
        append("<title>Madhumangal Task Dashboard</title>\n<style>\n")
        append("body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; background: #0F172A; color: #F8FAFC; padding: 24px; line-height: 1.6; }\n")
        append("h1 { color: #38BDF8; font-size: 26px; border-bottom: 2px solid #1E293B; padding-bottom: 8px; }\n")
        append(".group { background: #1E293B; border-radius: 12px; padding: 16px; margin-bottom: 20px; border: 1px solid #334155; }\n")
        append(".group-title { font-size: 18px; font-weight: bold; color: #A855F7; margin-bottom: 12px; }\n")
        append(".task { margin: 8px 0; font-size: 15px; display: flex; align-items: center; }\n")
        append(".subtask { margin: 6px 0 6px 28px; font-size: 14px; color: #94A3B8; }\n")
        append(".done { text-decoration: line-through; color: #64748B; }\n")
        append(".badge { font-size: 11px; padding: 2px 8px; border-radius: 6px; margin-left: 8px; font-weight: bold; }\n")
        append(".badge-urgent { background: #EF4444; color: white; }\n.badge-due { background: #F59E0B; color: black; }\n")
        append("</style>\n</head>\n<body>\n<h1>📋 Task Dashboard & Action Items</h1>\n")
        append("<p>Exported on ${Date()} • Total: ${allTasks.size} tasks</p>\n")
        val topLevel = allTasks.filter { it.parentId == null }
        for (cat in topLevel.map { it.categoryGroup }.distinct()) {
            append("<div class=\"group\">\n<div class=\"group-title\">🏷️ $cat</div>\n")
            for (task in topLevel.filter { it.categoryGroup == cat }) {
                val done = if (task.isCompleted) " done" else ""
                val chk = if (task.isCompleted) "☑️" else "⬜"
                val due = if (task.dueTimeText.isNotBlank()) "<span class=\"badge badge-due\">⏳ ${task.dueTimeText}</span>" else ""
                val prio = if (task.priority == NoteTask.PRIORITY_HIGH) "<span class=\"badge badge-urgent\">URGENT</span>" else ""
                append("<div class=\"task$done\">$chk <strong>${task.title}</strong>$due$prio</div>\n")
                for (sub in allTasks.filter { it.parentId == task.id }) {
                    append("<div class=\"subtask${if (sub.isCompleted) " done" else ""}\">${if (sub.isCompleted) "☑️" else "⬜"} ${sub.title}</div>\n")
                }
            }
            append("</div>\n")
        }
        append("</body>\n</html>")
    }

    private fun buildDashboardMarkdown(allTasks: List<NoteTask>): String = buildString {
        append("# 📋 Madhumangal Task Dashboard\n\n*Exported on: ${Date()} • Total: ${allTasks.size} items*\n\n")
        val topLevel = allTasks.filter { it.parentId == null }
        for (cat in topLevel.map { it.categoryGroup }.distinct()) {
            append("## 🏷️ $cat\n\n")
            for (task in topLevel.filter { it.categoryGroup == cat }) {
                val chk = if (task.isCompleted) "[x]" else "[ ]"
                val due = if (task.dueTimeText.isNotBlank()) " *(⏳ ${task.dueTimeText})*" else ""
                val prio = if (task.priority == NoteTask.PRIORITY_HIGH) " **[URGENT]**" else ""
                append("- $chk **${task.title}**$due$prio\n")
                for (sub in allTasks.filter { it.parentId == task.id }) {
                    append("  - ${if (sub.isCompleted) "[x]" else "[ ]"} ${sub.title}\n")
                }
            }
            append("\n")
        }
    }
}
