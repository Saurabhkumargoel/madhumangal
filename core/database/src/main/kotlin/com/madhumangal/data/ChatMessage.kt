package com.madhumangal.data

import java.util.UUID

enum class AskCacheUiState {
    NONE,
    CACHE_HIT,
    CACHE_MISS_PENDING_CONFIRM,
    CACHE_MISS_AUTO_ADDED
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val suggestedGroup: String? = null,
    val suggestedItems: List<String> = emptyList(),
    val cacheEntryId: Long? = null,
    val cacheUiState: AskCacheUiState = AskCacheUiState.NONE,
    val cacheSimilarity: Float? = null,
    val sourceQuery: String? = null,
    val helpfulVote: Int = 0,
    val cacheActionResolved: Boolean = false
)
