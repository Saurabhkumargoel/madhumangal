package com.madhumangal.core.pluginapi.llm

import com.madhumangal.core.pluginapi.MadhuPlugin

/** Hybrid inference destination ordered by local/LAN/cloud preference. */
enum class LlmRoute {
    LAN_PC,
    LOCAL_LLM,
    GEMINI_CLOUD
}

/** Per-job routing privacy enforcement policy. */
enum class PrivacyTier {
    STANDARD,
    LAN_ONLY,
    LOCAL_ONLY
}

data class LlmMessage(val role: String, val content: String)

data class LlmRequest(
    val messages: List<LlmMessage>,
    val modelId: String,
    val systemPrompt: String = "",
    val temperature: Float = 0.2f,
    val maxTokens: Int = 1024,
    val expectJson: Boolean = false,
    val privacyTier: PrivacyTier = PrivacyTier.STANDARD
)

data class LlmResponse(
    val text: String,
    val routeUsed: LlmRoute,
    val modelId: String,
    val latencyMs: Long,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0
)

/** Contract for swappable LAN, local edge, and cloud LLM backends. */
interface LlmProviderPlugin : MadhuPlugin {
    val route: LlmRoute
    val priorityOrder: Int
    suspend fun complete(request: LlmRequest): Result<LlmResponse>
}

/** Runtime LLM routing & endpoint preferences supplied by the host application. */
interface LlmRuntimeConfigProvider {
    suspend fun geminiFastModel(): String
    suspend fun geminiSynthesisModel(): String
    suspend fun lanEndpointUrl(): String
    suspend fun lanModelName(): String
    suspend fun routeOrder(): List<LlmRoute>
}
