package com.madhumangal.ai

import com.madhumangal.data.NoteTask
import com.madhumangal.data.NoteTaskDao
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.util.AppStorageManager
import java.util.Locale

class TinyAiProcessor {

    companion object {
        fun resolveItemName(spec: ItemSpec, aiLanguage: String, isDevanagari: Boolean): String =
            TinyAiLexicon.resolveItemName(spec, aiLanguage, isDevanagari)
    }

    data class ItemSpec(val hi: String, val en: String)

    data class TaskWithSubtasks(
        val task: NoteTask,
        val subtasks: List<NoteTask> = emptyList(),
        val subtaskChildren: Map<Int, List<NoteTask>> = emptyMap()
    )

    data class ExtractedTask(
        val title: String,
        val description: String,
        val group: String,
        val priority: Int,
        val isLowHangingFruit: Boolean,
        val dueDateMillis: Long? = null,
        val dueTimeText: String = "",
        val autoCompleteOnSubtasksDone: Boolean = true,
        val subtasks: List<ExtractedTask> = emptyList()
    )

    fun extractTemporalInfo(text: String): Pair<Long?, String> =
        TinyAiShoppingExtractor.extractTemporalInfo(text)

    fun processTranscriptionHierarchical(
        text: String,
        transcriptionId: Long,
        aiLanguage: String = "auto"
    ): List<TaskWithSubtasks> {
        val cleanedText = AppStorageManager.stripMetadataFromTranscript(text).trim()
        val ignoredPrefixes = listOf(
            "[",
            "Voice speech recorded in",
            "Captured Hindi/Hinglish speech from",
            "Audio slice ready",
            "Audio chunk recorded",
            "- **Audio Source:",
            "- **",
            "#"
        )
        if (cleanedText.isBlank() || ignoredPrefixes.any { cleanedText.startsWith(it) }) {
            return emptyList()
        }

        val results = mutableListOf<TaskWithSubtasks>()
        results.addAll(TinyAiShoppingExtractor.extractShoppingListTasks(cleanedText, transcriptionId, aiLanguage))

        for (clause in splitIntoActionClauses(cleanedText)) {
            val sentence = clause.trim()
            if (sentence.length < 3) continue
            val extracted = analyzeSentence(sentence) ?: continue
            val (dueDate, dueText) = extractTemporalInfo(sentence)
            results.add(
                TaskWithSubtasks(
                    NoteTask(
                        transcriptionId = transcriptionId,
                        title = extracted.title,
                        description = extracted.description,
                        categoryGroup = extracted.group,
                        priority = extracted.priority,
                        isLowHangingFruit = extracted.isLowHangingFruit,
                        autoCompleteOnSubtasksDone = extracted.autoCompleteOnSubtasksDone,
                        dueDateMillis = dueDate,
                        dueTimeText = dueText,
                        timestampMillis = System.currentTimeMillis()
                    ),
                    emptyList()
                )
            )
        }

        if (results.isEmpty() && cleanedText.length > 3) {
            val group = TinyAiLexicon.categorizeText(cleanedText)
            val (dueDate, dueText) = extractTemporalInfo(cleanedText)
            results.add(
                TaskWithSubtasks(
                    NoteTask(
                        transcriptionId = transcriptionId,
                        title = TinyAiLexicon.rephraseAsCleanTitle(cleanedText, group),
                        description = cleanedText,
                        categoryGroup = group,
                        priority = TinyAiLexicon.determinePriority(cleanedText),
                        isLowHangingFruit = TinyAiLexicon.isQuickWin(cleanedText),
                        dueDateMillis = dueDate,
                        dueTimeText = dueText,
                        timestampMillis = System.currentTimeMillis()
                    ),
                    emptyList()
                )
            )
        }
        return results
    }

    fun processTranscription(text: String, transcriptionId: Long, aiLanguage: String = "auto"): List<NoteTask> {
        val hierarchical = processTranscriptionHierarchical(text, transcriptionId, aiLanguage)
        val flat = mutableListOf<NoteTask>()
        for (item in hierarchical) {
            flat.add(item.task)
            flat.addAll(item.subtasks)
            item.subtaskChildren.values.forEach { flat.addAll(it) }
        }
        return flat
    }

    suspend fun saveHierarchicalTasksToDatabase(
        dao: NoteTaskDao,
        hierarchicalTasks: List<TaskWithSubtasks>
    ): List<NoteTask> {
        val insertedList = mutableListOf<NoteTask>()
        for (item in hierarchicalTasks) {
            val parentId = dao.insertTask(item.task)
            insertedList.add(item.task.copy(id = parentId))
            for ((index, sub) in item.subtasks.withIndex()) {
                val child = sub.copy(parentId = parentId, orderIndex = index)
                val childId = dao.insertTask(child)
                insertedList.add(child.copy(id = childId))
                val grandChildren = item.subtaskChildren[index] ?: emptyList()
                for ((gIdx, grand) in grandChildren.withIndex()) {
                    val grandChild = grand.copy(parentId = childId, orderIndex = gIdx)
                    val grandId = dao.insertTask(grandChild)
                    insertedList.add(grandChild.copy(id = grandId))
                }
            }
        }
        return insertedList
    }

    private fun splitIntoActionClauses(text: String): List<String> =
        text.split(Regex("(?i)[.!?\\n\\u0964]|\\b(aur|and|then|fir|phir|tatha|evam)\\b|,"))
            .map { it.trim() }
            .filter { it.length > 2 }

    private fun analyzeSentence(sentence: String): ExtractedTask? {
        val lower = sentence.lowercase(Locale.ROOT)
        if (TinyAiLexicon.ACTION_KEYWORDS.none { lower.contains(it) }) return null
        val group = TinyAiLexicon.categorizeText(sentence)
        return ExtractedTask(
            title = TinyAiLexicon.rephraseAsCleanTitle(sentence, group),
            description = "Extracted from voice transcript: \"$sentence\"",
            group = group,
            priority = TinyAiLexicon.determinePriority(sentence),
            isLowHangingFruit = TinyAiLexicon.isQuickWin(sentence)
        )
    }

    suspend fun searchInternet(query: String): String? =
        TinyAiQueryResponder.searchInternet(query)

    fun answerTaskQuery(query: String, allTasks: List<NoteTask>): Pair<String, List<String>> =
        TinyAiQueryResponder.answerTaskQuery(query, allTasks, emptyList(), "", null, "en")

    fun answerGeneralAssistantQuery(
        query: String,
        allTasks: List<NoteTask>,
        allTranscripts: List<TranscriptionWithAudio> = emptyList(),
        systemPrompt: String = "",
        webSearchResult: String? = null,
        aiLanguage: String = "auto"
    ): Pair<String, List<String>> =
        TinyAiQueryResponder.answerGeneralAssistantQuery(query, allTasks, allTranscripts, systemPrompt, webSearchResult, aiLanguage)

    fun answerTaskQuery(
        query: String,
        allTasks: List<NoteTask>,
        allTranscripts: List<TranscriptionWithAudio> = emptyList(),
        systemPrompt: String = "",
        webSearchResult: String? = null,
        aiLanguage: String = "en"
    ): Pair<String, List<String>> =
        TinyAiQueryResponder.answerTaskQuery(query, allTasks, allTranscripts, systemPrompt, webSearchResult, aiLanguage)
}
