package com.madhumangal.ai

import com.madhumangal.data.NoteTask
import java.util.Calendar
import java.util.Locale

internal object TinyAiShoppingExtractor {

    fun extractTemporalInfo(text: String): Pair<Long?, String> {
        val lower = text.lowercase(Locale.ROOT)
        val calendar = Calendar.getInstance()

        if (listOf("aaj", "today", "tonight", "this evening", "aaj shaam").any { lower.contains(it) }) {
            calendar.set(Calendar.HOUR_OF_DAY, 20)
            calendar.set(Calendar.MINUTE, 0)
            val label = if (lower.contains("shaam") || lower.contains("evening") || lower.contains("tonight")) "This Evening" else "Today"
            return calendar.timeInMillis to label
        }

        if (listOf("kal", "tomorrow", "kal subah", "kal shaam").any { lower.contains(it) }) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
            calendar.set(Calendar.HOUR_OF_DAY, if (lower.contains("subah") || lower.contains("morning")) 10 else 18)
            calendar.set(Calendar.MINUTE, 0)
            val label = when {
                lower.contains("subah") || lower.contains("morning") -> "Tomorrow Morning"
                lower.contains("shaam") || lower.contains("evening") -> "Tomorrow Evening"
                else -> "Tomorrow"
            }
            return calendar.timeInMillis to label
        }

        if (lower.contains("parso") || lower.contains("day after tomorrow")) {
            calendar.add(Calendar.DAY_OF_YEAR, 2)
            calendar.set(Calendar.HOUR_OF_DAY, 12)
            return calendar.timeInMillis to "In 2 Days"
        }

        if (lower.contains("weekend") || lower.contains("hafte ke end")) {
            calendar.set(Calendar.DAY_OF_WEEK, Calendar.SATURDAY)
            return calendar.timeInMillis to "This Weekend"
        }

        if (lower.contains("next week") || lower.contains("agle hafte") || lower.contains("agla hafta")) {
            calendar.add(Calendar.WEEK_OF_YEAR, 1)
            return calendar.timeInMillis to "Next Week"
        }

        return null to ""
    }

    fun extractShoppingListTasks(
        text: String,
        transcriptionId: Long,
        aiLanguage: String = "auto"
    ): List<TinyAiProcessor.TaskWithSubtasks> {
        val lower = text.lowercase(Locale.ROOT)
        val isDevanagari = text.any { it in '\u0900'..'\u097F' }
        val (dueDate, dueText) = extractTemporalInfo(text)
        val foundItems = mutableListOf<Pair<String, TinyAiProcessor.ItemSpec>>()

        for ((term, spec) in TinyAiLexicon.SHOPPING_ITEMS_MAP) {
            val regex = Regex("\\b${Regex.escape(term)}\\b|${Regex.escape(term)}")
            if ((regex.containsMatchIn(lower) || lower.contains(term)) && foundItems.none { it.second == spec }) {
                foundItems.add(term to spec)
            }
        }
        if (foundItems.isEmpty()) return emptyList()

        val matchedAttributes = TinyAiLexicon.ATTRIBUTES_MAP.entries
            .filter { (word, _) -> lower.contains(word) }
            .map { (_, spec) -> TinyAiLexicon.resolveItemName(spec, aiLanguage, isDevanagari) }
            .distinct()

        val hasGenericFruit = foundItems.any { it.second.en.equals("Fruits", ignoreCase = true) }
        val hasGenericVeg = foundItems.any { lower.contains("सब्जी") || lower.contains("sabzi") || it.second.en.equals("Vegetables", ignoreCase = true) }
        val specificItems = foundItems.filter { !it.second.en.equals("Fruits", ignoreCase = true) && !it.second.en.equals("Vegetables", ignoreCase = true) }
        val itemsToProcess = if (specificItems.isNotEmpty()) specificItems else foundItems
        val useHindi = (aiLanguage == "hi") || (aiLanguage == "auto" && isDevanagari)

        val masterCategoryTitle = when {
            hasGenericFruit -> if (useHindi) "फल खरीदें" else "Buy Fruits"
            hasGenericVeg || lower.contains("सब्जी") || lower.contains("sabzi") -> if (useHindi) "सब्जियां खरीदें" else "Buy Vegetables"
            else -> if (useHindi) "सामान खरीदें" else "Buy Groceries"
        }

        fun buildChildTask(title: String, desc: String, order: Int) = NoteTask(
            transcriptionId = transcriptionId,
            title = title,
            description = desc,
            categoryGroup = "Shopping",
            priority = NoteTask.PRIORITY_MEDIUM,
            isLowHangingFruit = true,
            autoCompleteOnSubtasksDone = true,
            dueDateMillis = dueDate,
            dueTimeText = dueText,
            orderIndex = order,
            timestampMillis = System.currentTimeMillis()
        )

        if (itemsToProcess.size >= 2 || (itemsToProcess.size == 1 && (hasGenericFruit || hasGenericVeg))) {
            val itemNamesList = itemsToProcess.joinToString(", ") { TinyAiLexicon.resolveItemName(it.second, aiLanguage, isDevanagari) }
            val masterTask = buildChildTask("$masterCategoryTitle: $itemNamesList", "Shopping list: $itemNamesList", 0)
            val subtasks = mutableListOf<NoteTask>()
            val grandChildrenMap = mutableMapOf<Int, List<NoteTask>>()

            itemsToProcess.forEachIndexed { index, (_, spec) ->
                val resolvedName = TinyAiLexicon.resolveItemName(spec, aiLanguage, isDevanagari)
                val itemTitle = if (matchedAttributes.isNotEmpty()) "$resolvedName (${matchedAttributes.first()})" else resolvedName
                subtasks.add(buildChildTask(itemTitle, "Item: $resolvedName", index))
                if (matchedAttributes.isNotEmpty()) {
                    grandChildrenMap[index] = matchedAttributes.mapIndexed { gIdx, attr ->
                        buildChildTask(attr, "Specified variety for $resolvedName: $attr", gIdx)
                    }
                }
            }
            return listOf(TinyAiProcessor.TaskWithSubtasks(masterTask, subtasks, grandChildrenMap))
        }

        val (_, spec) = itemsToProcess.first()
        val resolvedName = TinyAiLexicon.resolveItemName(spec, aiLanguage, isDevanagari)
        val itemTitle = if (matchedAttributes.isNotEmpty()) "$resolvedName (${matchedAttributes.first()})" else resolvedName
        val singleTask = buildChildTask(itemTitle, "Shopping item: $resolvedName", 0)
        val childList = matchedAttributes.mapIndexed { idx, attr -> buildChildTask(attr, "Specified variety for $resolvedName: $attr", idx) }
        return listOf(TinyAiProcessor.TaskWithSubtasks(singleTask, childList, emptyMap()))
    }
}
