package com.madhumangal.plugins.llm.router

import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.llm.LlmProviderPlugin
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmResponse
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.llm.PrivacyTier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hybrid LLM router resolving healthy provider plugins in configurable priority order
 * (LAN_PC -> LOCAL_LLM -> GEMINI_CLOUD) while strictly enforcing PrivacyTier policies
 * and spooling offline/LAN-only requests into PendingLlmJobDao.
 */
@Singleton
class HybridLlmRouter internal constructor(
    private val pluginRegistry: PluginRegistry,
    private val runtimeConfigProvider: LlmRuntimeConfigProvider,
    private val pendingLlmJobDao: PendingLlmJobDao,
    private val idleReleaseTimeoutMs: Long,
    private val idleScope: CoroutineScope
) {
    @Inject
    constructor(
        pluginRegistry: PluginRegistry,
        runtimeConfigProvider: LlmRuntimeConfigProvider,
        pendingLlmJobDao: PendingLlmJobDao
    ) : this(
        pluginRegistry = pluginRegistry,
        runtimeConfigProvider = runtimeConfigProvider,
        pendingLlmJobDao = pendingLlmJobDao,
        idleReleaseTimeoutMs = DEFAULT_IDLE_RELEASE_MS,
        idleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    )

    private val _activeRoute = MutableStateFlow<LlmRoute?>(null)
    val activeRoute: StateFlow<LlmRoute?> = _activeRoute.asStateFlow()

    val pendingSpoolCountFlow: Flow<Int> = pendingLlmJobDao.getPendingCountFlow()

    @Volatile
    private var idleReleaseJob: Job? = null

    suspend fun routeAndComplete(
        request: LlmRequest,
        jobType: String = DEFAULT_JOB_TYPE,
        nowMs: Long = System.currentTimeMillis()
    ): Result<LlmResponse> {
        val configuredOrder = resolveEffectiveOrder()
        val allowedRoutes = allowedRoutesFor(request.privacyTier, configuredOrder)
        val candidates = orderedHealthyCandidates(allowedRoutes)

        var lastError: String? = null
        for (provider in candidates) {
            val outcome = runCatching { provider.complete(request) }
                .getOrElse { err -> Result.failure(err) }
            if (outcome.isSuccess) {
                _activeRoute.value = provider.route
                if (isOnDeviceProvider(provider)) {
                    scheduleIdleRelease()
                }
                return outcome
            }
            if (isOnDeviceProvider(provider)) {
                runCatching { provider.releaseMemory() }
            }
            lastError = outcome.exceptionOrNull()?.message
        }

        return when (request.privacyTier) {
            PrivacyTier.LAN_ONLY -> {
                val jobId = spoolToOutbox(
                    request = request,
                    jobType = jobType,
                    preferredRoute = LlmRoute.LAN_PC,
                    lastError = lastError ?: "LAN_PC route offline or unavailable",
                    nowMs = nowMs
                )
                Result.failure(LanSpoolQueuedException(jobId))
            }
            PrivacyTier.LOCAL_ONLY -> {
                Result.failure(
                    IllegalStateException(
                        lastError ?: "No healthy LOCAL_LLM plugin available for LOCAL_ONLY request"
                    )
                )
            }
            PrivacyTier.STANDARD -> {
                val preferred = configuredOrder.firstOrNull() ?: LlmRoute.LAN_PC
                val jobId = spoolToOutbox(
                    request = request,
                    jobType = jobType,
                    preferredRoute = preferred,
                    lastError = lastError ?: "All configured LLM routes failed or unavailable",
                    nowMs = nowMs
                )
                Result.failure(
                    LanSpoolQueuedException(
                        jobId = jobId,
                        message = "All LLM routes unavailable; spooled to outbox ($jobId)"
                    )
                )
            }
        }
    }

    /** Releases on-device LLM runtime memory immediately on OS memory pressure or teardown. */
    suspend fun onMemoryPressure() {
        idleReleaseJob?.cancel()
        idleReleaseJob = null
        releaseOnDeviceMemory()
    }

    /** Invokes [LlmProviderPlugin.releaseMemory] on all discovered on-device LLM plugins. */
    suspend fun releaseOnDeviceMemory() {
        val onDeviceProviders = pluginRegistry.llmProviders().filter(::isOnDeviceProvider)
        for (provider in onDeviceProviders) {
            runCatching { provider.releaseMemory() }
        }
    }

    private fun isOnDeviceProvider(provider: LlmProviderPlugin): Boolean =
        provider.capabilities.isOnDevice || provider.route == LlmRoute.LOCAL_LLM

    private fun scheduleIdleRelease() {
        idleReleaseJob?.cancel()
        if (idleReleaseTimeoutMs <= 0L) return
        idleReleaseJob = idleScope.launch {
            delay(idleReleaseTimeoutMs)
            releaseOnDeviceMemory()
        }
    }

    private suspend fun resolveEffectiveOrder(): List<LlmRoute> {
        val raw = runCatching { runtimeConfigProvider.routeOrder() }.getOrDefault(emptyList())
        return if (raw.isEmpty()) DEFAULT_ROUTE_ORDER else raw.distinct()
    }

    private fun allowedRoutesFor(
        privacyTier: PrivacyTier,
        configuredOrder: List<LlmRoute>
    ): List<LlmRoute> = when (privacyTier) {
        PrivacyTier.LAN_ONLY -> listOf(LlmRoute.LAN_PC)
        PrivacyTier.LOCAL_ONLY -> listOf(LlmRoute.LOCAL_LLM)
        PrivacyTier.STANDARD -> configuredOrder
    }

    private suspend fun orderedHealthyCandidates(
        allowedRoutes: List<LlmRoute>
    ): List<LlmProviderPlugin> {
        val providersByRoute = pluginRegistry.llmProviders().groupBy { it.route }
        val result = mutableListOf<LlmProviderPlugin>()
        for (route in allowedRoutes) {
            val providers = providersByRoute[route].orEmpty().sortedBy { it.priorityOrder }
            for (provider in providers) {
                val isHealthy = runCatching {
                    provider.healthCheck() == PluginHealth.Healthy
                }.getOrDefault(false)
                if (isHealthy) {
                    result.add(provider)
                }
            }
        }
        return result
    }

    private suspend fun spoolToOutbox(
        request: LlmRequest,
        jobType: String,
        preferredRoute: LlmRoute,
        lastError: String?,
        nowMs: Long
    ): String {
        val jobId = "job_${UUID.randomUUID()}"
        pendingLlmJobDao.upsert(
            PendingLlmJob(
                id = jobId,
                jobType = jobType,
                payloadJson = serializeRequest(request),
                preferredRoute = preferredRoute.name,
                status = STATUS_QUEUED,
                retryCount = 0,
                lastError = lastError,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        )
        return jobId
    }

    private fun serializeRequest(request: LlmRequest): String {
        val messages = JSONArray()
        for (msg in request.messages) {
            val msgObj = JSONObject().apply {
                put("role", msg.role)
                put("content", msg.content)
            }
            messages.put(msgObj)
        }
        val json = JSONObject().apply {
            put("messages", messages)
            put("modelId", request.modelId)
            put("systemPrompt", request.systemPrompt)
            put("temperature", request.temperature.toDouble())
            put("maxTokens", request.maxTokens)
            put("expectJson", request.expectJson)
            put("privacyTier", request.privacyTier.name)
        }
        val encoded: String? = json.toString()
        return encoded ?: "{}"
    }

    companion object {
        const val DEFAULT_JOB_TYPE = "LLM_COMPLETION"
        const val STATUS_QUEUED = "QUEUED"
        const val DEFAULT_IDLE_RELEASE_MS = 60_000L
        val DEFAULT_ROUTE_ORDER = listOf(
            LlmRoute.LAN_PC,
            LlmRoute.LOCAL_LLM,
            LlmRoute.GEMINI_CLOUD
        )
    }
}
