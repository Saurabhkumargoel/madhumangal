package com.madhumangal.ui.viewmodel

import com.madhumangal.MadhumangalApplication
import com.madhumangal.ai.GeminiApiService
import com.madhumangal.ai.TinyAiProcessor
import com.madhumangal.cache.AskCachePlugin
import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.database.askcache.AskCacheRepository
import com.madhumangal.data.AiChatDao
import com.madhumangal.data.AiChatMessageEntity
import com.madhumangal.data.AskCacheUiState
import com.madhumangal.data.ChatMessage
import com.madhumangal.data.NoteTask
import com.madhumangal.data.NoteTaskDao
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.TranscriptionDao
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.stt.HindiHinglishSTTEngine
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal class MainViewModelAiDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val prefsRepo: PreferencesRepository,
    private val transcriptionDao: TranscriptionDao,
    private val noteTaskDao: NoteTaskDao,
    private val aiChatDao: AiChatDao,
    private val transcriptions: StateFlow<List<TranscriptionWithAudio>>,
    private val askCacheRepository: AskCacheRepository
) {
    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                isUser = false,
                text = "👋 Hi! I'm your Madhumangal AI Assistant. Ask me anything about your tasks, groceries, or reminders (e.g. \"I'm going to market, what do I need to get?\"). Tap the mic for voice or type below."
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

    suspend fun loadChatHistory() {
        try {
            val history = aiChatDao.getAllMessages()
            if (history.isNotEmpty()) {
                val converted = history.map { entity ->
                    ChatMessage(isUser = entity.isUser, text = entity.text, suggestedGroup = entity.suggestedGroup)
                }
                withContext(Dispatchers.Main) { _chatMessages.value = converted }
            }
        } catch (e: Exception) {
            AppLogger.e("AI", "Failed to load chat history", e)
        }
    }

    fun askAiAssistant(
        query: String,
        bypassCache: Boolean = false,
        onResponse: (ChatMessage) -> Unit
    ) {
        val trimmedQuery = query.trim()
        val userMsg = ChatMessage(isUser = true, text = trimmedQuery)
        _chatMessages.value = _chatMessages.value + userMsg
        _isAiThinking.value = true

        scope.launch(Dispatchers.IO) {
            try {
                aiChatDao.insertMessage(AiChatMessageEntity(isUser = true, text = trimmedQuery))
                val prefs = prefsRepo.userPreferencesFlow.first()
                val cacheEnabled = AskCachePlugin.PLUGIN_ID !in prefs.disabledPluginIds

                if (cacheEnabled && !bypassCache) {
                    val cacheHit = askCacheRepository.lookupBestMatch(trimmedQuery)
                    if (cacheHit != null) {
                        val cachedMsg = ChatMessage(
                            isUser = false,
                            text = cacheHit.entity.sanitizedResponse,
                            cacheEntryId = cacheHit.entity.id,
                            cacheUiState = AskCacheUiState.CACHE_HIT,
                            cacheSimilarity = cacheHit.similarity,
                            sourceQuery = trimmedQuery
                        )
                        aiChatDao.insertMessage(AiChatMessageEntity(isUser = false, text = cachedMsg.text))
                        _chatMessages.value = _chatMessages.value + cachedMsg
                        withContext(Dispatchers.Main) { onResponse(cachedMsg) }
                        return@launch
                    }
                }

                val allTasks = noteTaskDao.getAllTasksList()
                val allTranscripts = transcriptions.value
                val tinyAi = TinyAiProcessor()
                val webResult = if (prefs.isWebSearchEnabled) tinyAi.searchInternet(trimmedQuery) else null

                val (answerText, suggestedItems) = if (prefs.cloudApiKey.isNotBlank()) {
                    val contextInfo = buildString {
                        if (allTasks.isNotEmpty()) {
                            appendLine("User's Active Tasks (${allTasks.size} tasks):")
                            allTasks.take(8).forEach { appendLine("- ${it.title} [${it.categoryGroup}]") }
                        }
                        if (!webResult.isNullOrBlank()) appendLine("\nWeb Search Result:\n$webResult")
                    }
                    val assistantName = prefs.customBotName.ifBlank { "Assistant" }
                    val baseInstruction = prefs.customSystemPrompt.ifBlank {
                        "You are $assistantName, a warm, intelligent, concise personal assistant in Madhumangal. Answer the user helpfully in Hindi, Hinglish, or English depending on their input. Keep responses natural, direct, and conversational."
                    }
                    val languageDirective = when (prefs.aiLanguage.trim().lowercase(Locale.ROOT)) {
                        "hi", "hindi" -> "\n\nCRITICAL: Reply strictly in Hindi using Devanagari script (हिंदी). Do NOT reply in English."
                        "hinglish" -> "\n\nCRITICAL: Reply in natural Romanized Hinglish (Hindi words written in Latin/English script). Do NOT reply in pure English or Devanagari."
                        else -> ""
                    }
                    val geminiResult = GeminiApiService.chatWithGemini(
                        query = query,
                        apiKey = prefs.cloudApiKey,
                        model = GeminiApiService.normalizeModelName(prefs.cloudModelName),
                        systemInstruction = baseInstruction + languageDirective,
                        contextInfo = contextInfo
                    )
                    val text = geminiResult.getOrNull()
                    if (geminiResult.isSuccess && !text.isNullOrBlank()) {
                        Pair(text, emptyList())
                    } else {
                        tinyAi.answerGeneralAssistantQuery(
                            query, allTasks, allTranscripts, prefs.customSystemPrompt, webResult, prefs.aiLanguage
                        )
                    }
                } else {
                    tinyAi.answerGeneralAssistantQuery(
                        query, allTasks, allTranscripts, prefs.customSystemPrompt, webResult, prefs.aiLanguage
                    )
                }

                val qLower = query.lowercase(Locale.ROOT)
                val suggestedGroup = if (suggestedItems.isNotEmpty()) {
                    if (qLower.contains("market") || qLower.contains("vegetable")) "Market Shopping" else "AI Task List"
                } else null

                val storedCache = if (cacheEnabled) {
                    askCacheRepository.storeMissEntry(
                        rawQuery = trimmedQuery,
                        rawResponse = answerText,
                        autoApprove = prefs.askCacheAutoAdd
                    )
                } else null

                val assistantMsg = ChatMessage(
                    isUser = false,
                    text = storedCache?.sanitizedResponse ?: answerText,
                    suggestedGroup = suggestedGroup,
                    suggestedItems = suggestedItems,
                    cacheEntryId = storedCache?.id,
                    cacheUiState = when {
                        storedCache == null -> AskCacheUiState.NONE
                        prefs.askCacheAutoAdd -> AskCacheUiState.CACHE_MISS_AUTO_ADDED
                        else -> AskCacheUiState.CACHE_MISS_PENDING_CONFIRM
                    },
                    sourceQuery = trimmedQuery
                )
                aiChatDao.insertMessage(AiChatMessageEntity(isUser = false, text = assistantMsg.text, suggestedGroup = suggestedGroup))
                _chatMessages.value = _chatMessages.value + assistantMsg
                withContext(Dispatchers.Main) { onResponse(assistantMsg) }
            } catch (e: Exception) {
                val errorMsg = ChatMessage(isUser = false, text = "Sorry, I encountered an issue analyzing your tasks: ${e.message}")
                _chatMessages.value = _chatMessages.value + errorMsg
                withContext(Dispatchers.Main) { onResponse(errorMsg) }
            } finally {
                _isAiThinking.value = false
            }
        }
    }

    fun voteCacheHelpful(messageId: String, entryId: Long, isHelpful: Boolean) {
        scope.launch(Dispatchers.IO) {
            askCacheRepository.voteHelpful(entryId, isHelpful)
            updateChatMessage(messageId) { msg ->
                msg.copy(
                    helpfulVote = if (isHelpful) 1 else -1,
                    cacheActionResolved = isHelpful
                )
            }
        }
    }

    fun removeCacheEntryFromMessage(messageId: String, entryId: Long) {
        scope.launch(Dispatchers.IO) {
            askCacheRepository.deleteEntry(entryId)
            updateChatMessage(messageId) { it.copy(cacheActionResolved = true) }
        }
    }

    fun confirmPendingCacheEntry(messageId: String, entryId: Long, alsoEnableAutoAdd: Boolean) {
        scope.launch(Dispatchers.IO) {
            askCacheRepository.updateApprovalState(entryId, AskCacheEntity.APPROVAL_APPROVED)
            if (alsoEnableAutoAdd) prefsRepo.updateAskCacheAutoAdd(true)
            updateChatMessage(messageId) { it.copy(cacheActionResolved = true) }
        }
    }

    fun dismissPendingCacheEntry(messageId: String, entryId: Long) {
        scope.launch(Dispatchers.IO) {
            askCacheRepository.updateApprovalState(entryId, AskCacheEntity.APPROVAL_REJECTED)
            updateChatMessage(messageId) { it.copy(cacheActionResolved = true) }
        }
    }

    fun markMessageCacheResolved(messageId: String) {
        updateChatMessage(messageId) { it.copy(cacheActionResolved = true) }
    }

    private fun updateChatMessage(messageId: String, transform: (ChatMessage) -> ChatMessage) {
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == messageId) transform(msg) else msg
        }
    }

    fun clearAiChatHistory() {
        scope.launch(Dispatchers.IO) {
            aiChatDao.clearHistory()
            withContext(Dispatchers.Main) {
                _chatMessages.value = listOf(ChatMessage(isUser = false, text = "Chat history cleared. How can I help you today?"))
            }
        }
    }

    fun runCompleteFlow(
        sessionId: String?,
        chunkId: Long?,
        onProgress: (String) -> Unit,
        onComplete: (Boolean, String) -> Unit
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                val prefs = prefsRepo.userPreferencesFlow.first()
                val allTranscripts = transcriptions.value
                val itemsToProcess = when {
                    chunkId != null -> allTranscripts.filter { it.id == chunkId }
                    sessionId != null -> allTranscripts.filter { it.sessionId == sessionId }.sortedBy { it.timestampMillis }
                    else -> allTranscripts.sortedBy { it.timestampMillis }
                }
                if (itemsToProcess.isEmpty()) {
                    withContext(Dispatchers.Main) { onComplete(false, "No recordings found to process") }
                    return@launch
                }

                val total = itemsToProcess.size
                var processedCount = 0
                val sttEngine = HindiHinglishSTTEngine(app, prefsRepo)
                val tinyAi = TinyAiProcessor()

                for ((index, item) in itemsToProcess.withIndex()) {
                    withContext(Dispatchers.Main) {
                        onProgress("Processing ${index + 1}/$total: ${item.filePath.substringAfterLast("/")}")
                    }
                    val audioFile = File(item.filePath)
                    if (!audioFile.exists() || audioFile.length() <= 44) continue

                    var text = item.text
                    val isPlaceholder = text.isBlank() || text.contains("Audio slice captured") ||
                        text.contains("ready for transcription") || text.startsWith("[Pending")
                    if (isPlaceholder) {
                        val res = sttEngine.transcribeAudioFile(audioFile, prefs.selectedSttModel)
                        if (res.isSuccess && !res.getOrNull().isNullOrBlank()) {
                            text = res.getOrNull()!!
                            transcriptionDao.updateTranscriptionText(item.id, text)
                        }
                    }

                    val cleanSpoken = AppStorageManager.stripMetadataFromTranscript(text)
                    if (cleanSpoken.isNotBlank() && !cleanSpoken.startsWith("Audio slice captured")) {
                        val hierarchical = tinyAi.processTranscriptionHierarchical(cleanSpoken, item.id)
                        val insertedTasks = tinyAi.saveHierarchicalTasksToDatabase(noteTaskDao, hierarchical)
                        AppStorageManager.saveTranscriptionToFile(
                            app, audioFile.name, cleanSpoken, item.durationSeconds, item.overlapSeconds,
                            prefs.selectedSttModel, insertedTasks, prefs.transcriptionFolderPath
                        )
                        AppStorageManager.saveNotesToFile(
                            app, audioFile.name, cleanSpoken, insertedTasks, prefs.notesFolderPath
                        )
                    }
                    processedCount++
                }
                withContext(Dispatchers.Main) {
                    onComplete(true, "⚡ Completed flow on $processedCount recordings in chronological order!")
                }
            } catch (e: Exception) {
                AppLogger.e("FLOW", "Error during complete flow execution", e)
                withContext(Dispatchers.Main) { onComplete(false, "Flow failed: ${e.message}") }
            }
        }
    }

    fun saveAiResponseAsGroup(groupName: String, items: List<String>, onComplete: (Boolean, String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                if (items.isEmpty()) {
                    withContext(Dispatchers.Main) { onComplete(false, "No items to save") }
                    return@launch
                }
                val prefs = prefsRepo.userPreferencesFlow.first()
                prefsRepo.updatePinnedCategories(prefs.pinnedCategories + groupName)
                prefsRepo.updateCustomCategories(prefs.customCategories + groupName)

                if (items.size > 1) {
                    val parentId = noteTaskDao.insertTask(
                        NoteTask(
                            transcriptionId = 0L,
                            title = groupName,
                            description = "Created by Madhumangal AI Assistant (${items.size} items)",
                            categoryGroup = groupName,
                            priority = NoteTask.PRIORITY_MEDIUM,
                            isLowHangingFruit = true,
                            autoCompleteOnSubtasksDone = true
                        )
                    )
                    items.forEachIndexed { index, itemTitle ->
                        noteTaskDao.insertTask(
                            NoteTask(
                                transcriptionId = 0L,
                                title = itemTitle,
                                description = "Item in $groupName",
                                categoryGroup = groupName,
                                priority = NoteTask.PRIORITY_MEDIUM,
                                isLowHangingFruit = true,
                                parentId = parentId,
                                orderIndex = index,
                                autoCompleteOnSubtasksDone = true
                            )
                        )
                    }
                } else {
                    noteTaskDao.insertTask(
                        NoteTask(
                            transcriptionId = 0L,
                            title = items.first(),
                            description = "Created by Madhumangal AI Assistant",
                            categoryGroup = groupName,
                            priority = NoteTask.PRIORITY_MEDIUM,
                            isLowHangingFruit = true
                        )
                    )
                }
                withContext(Dispatchers.Main) {
                    onComplete(true, "✅ Pinned \"$groupName\" to top of Dashboard with ${items.size} tasks!")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onComplete(false, "Error saving group: ${e.message}") }
            }
        }
    }
}
