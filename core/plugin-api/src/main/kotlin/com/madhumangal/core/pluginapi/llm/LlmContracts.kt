package com.madhumangal.core.pluginapi.llm

import com.madhumangal.core.pluginapi.MadhuPlugin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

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

data class LlmCapabilities(
    val maxContextTokens: Int,
    val supportsJsonMode: Boolean,
    val estimatedRamMb: Int,
    val isOnDevice: Boolean
)

/** Contract for swappable LAN, local edge, and cloud LLM backends. */
interface LlmProviderPlugin : MadhuPlugin {
    val route: LlmRoute
    val priorityOrder: Int
    val capabilities: LlmCapabilities
        get() = LlmCapabilities(
            maxContextTokens = 8192,
            supportsJsonMode = true,
            estimatedRamMb = 0,
            isOnDevice = route == LlmRoute.LOCAL_LLM
        )

    suspend fun complete(request: LlmRequest): Result<LlmResponse>

    fun streamComplete(request: LlmRequest): Flow<String> = flow {
        emit(complete(request).getOrThrow().text)
    }

    suspend fun warmUp(): Result<Unit> = Result.success(Unit)

    suspend fun releaseMemory() {}
}

/** Runtime LLM routing & endpoint preferences supplied by the host application. */
interface LlmRuntimeConfigProvider {
    suspend fun geminiFastModel(): String
    suspend fun geminiSynthesisModel(): String
    suspend fun lanEndpointUrl(): String
    suspend fun lanModelName(): String
    suspend fun routeOrder(): List<LlmRoute>
}
