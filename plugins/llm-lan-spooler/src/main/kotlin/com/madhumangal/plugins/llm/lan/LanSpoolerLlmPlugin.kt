package com.madhumangal.plugins.llm.lan

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.llm.LlmProviderPlugin
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmResponse
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Abstraction for scheduling WorkManager flush tasks so unit tests stay self-contained. */
internal fun interface LanWorkEnqueuer {
    fun enqueueFlush()
}

/**
 * OpenAI-compatible LAN PC LLM provider with fast /health + /v1/models probes and
 * durable Room + WorkManager (NetworkType.UNMETERED) offline spooling.
 */
@Singleton
class LanSpoolerLlmPlugin internal constructor(
    private val runtimeConfigProvider: LlmRuntimeConfigProvider,
    private val credentialVault: CredentialVault,
    private val pendingLlmJobDao: PendingLlmJobDao,
    private val workEnqueuer: LanWorkEnqueuer
) : LlmProviderPlugin {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        runtimeConfigProvider: LlmRuntimeConfigProvider,
        credentialVault: CredentialVault,
        pendingLlmJobDao: PendingLlmJobDao
    ) : this(
        runtimeConfigProvider = runtimeConfigProvider,
        credentialVault = credentialVault,
        pendingLlmJobDao = pendingLlmJobDao,
        workEnqueuer = defaultWorkEnqueuer(context)
    )

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "LAN PC OpenAI Server"
    override val category: PluginCategory = PluginCategory.LLM
    override val route: LlmRoute = LlmRoute.LAN_PC
    override val priorityOrder: Int = 10

    override suspend fun healthCheck(): PluginHealth = withContext(Dispatchers.IO) {
        val baseUrl = LanEndpointValidator.validate(runtimeConfigProvider.lanEndpointUrl())
            .getOrNull()
            ?: return@withContext PluginHealth.Degraded("LAN PC unreachable; jobs spooled to outbox")

        val token = loadAuthToken()
        val reachable = probeGet("$baseUrl/health", token) || probeGet("$baseUrl/v1/models", token)
        if (reachable) {
            PluginHealth.Healthy
        } else {
            PluginHealth.Degraded("LAN PC unreachable; jobs spooled to outbox")
        }
    }

    suspend fun probeModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        val baseUrl = LanEndpointValidator.validate(runtimeConfigProvider.lanEndpointUrl())
            .getOrElse { return@withContext Result.failure(it) }
        val token = loadAuthToken()
        executeGet("$baseUrl/v1/models", token).map { body ->
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: JSONArray()
            val models = mutableListOf<String>()
            for (i in 0 until data.length()) {
                val id = data.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                if (id.isNotBlank()) models.add(id)
            }
            models
        }
    }

    override suspend fun complete(request: LlmRequest): Result<LlmResponse> = withContext(Dispatchers.IO) {
        val baseUrl = LanEndpointValidator.validate(runtimeConfigProvider.lanEndpointUrl())
            .getOrElse { return@withContext Result.failure(it) }
        if (request.messages.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("LlmRequest messages must not be empty"))
        }

        val token = loadAuthToken()
        val configuredModel = runtimeConfigProvider.lanModelName().ifBlank { DEFAULT_LAN_MODEL }
        val modelToUse = request.modelId.trim()
            .takeIf { it.isNotBlank() && !it.startsWith("gemini-", ignoreCase = true) }
            ?: configuredModel

        val bodyJson = buildChatCompletionsPayload(request, modelToUse)
        val startNs = System.nanoTime()
        executePost("$baseUrl/v1/chat/completions", token, bodyJson.toString()).mapCatching { raw ->
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            val root = JSONObject(raw)
            val text = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            if (text.isBlank()) {
                throw IllegalStateException("LAN endpoint returned empty completion text")
            }
            val usage = root.optJSONObject("usage")
            LlmResponse(
                text = text,
                routeUsed = LlmRoute.LAN_PC,
                modelId = root.optString("model").ifBlank { modelToUse },
                latencyMs = latencyMs,
                promptTokens = usage?.optInt("prompt_tokens", 0) ?: 0,
                completionTokens = usage?.optInt("completion_tokens", 0) ?: 0
            )
        }
    }

    suspend fun spoolPendingJob(
        jobType: String,
        payloadJson: String,
        preferredRoute: LlmRoute = LlmRoute.LAN_PC,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val jobId = "lan_${UUID.randomUUID()}"
        pendingLlmJobDao.upsert(
            PendingLlmJob(
                id = jobId,
                jobType = jobType,
                payloadJson = payloadJson,
                preferredRoute = preferredRoute.name,
                status = STATUS_QUEUED,
                retryCount = 0,
                lastError = null,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        )
        workEnqueuer.enqueueFlush()
        return jobId
    }

    private suspend fun loadAuthToken(): String =
        credentialVault.getSecret(SecretAliases.LAN_PC_AUTH_TOKEN)
            .getOrNull()
            ?.trim()
            .orEmpty()

    private fun buildChatCompletionsPayload(request: LlmRequest, model: String): JSONObject {
        val messages = JSONArray()
        if (request.systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.systemPrompt))
        }
        for (msg in request.messages) {
            messages.put(JSONObject().put("role", msg.role).put("content", msg.content))
        }
        return JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", request.temperature.toDouble())
            put("max_tokens", request.maxTokens)
            if (request.expectJson) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }
    }

    private fun probeGet(urlString: String, token: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = PROBE_TIMEOUT_MS
                readTimeout = PROBE_TIMEOUT_MS
                if (token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            connection.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    private fun executeGet(urlString: String, token: String): Result<String> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = PROBE_TIMEOUT_MS
                readTimeout = PROBE_TIMEOUT_MS
                if (token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            val code = connection.responseCode
            if (code in 200..299) {
                val body = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                    .use { it.readText() }
                Result.success(body)
            } else {
                Result.failure(IllegalStateException("LAN GET failed ($code)"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun executePost(urlString: String, token: String, payload: String): Result<String> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                if (token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
            }
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }
            val code = connection.responseCode
            if (code in 200..299) {
                val body = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                    .use { it.readText() }
                Result.success(body)
            } else {
                val err = connection.errorStream?.let { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                }.orEmpty()
                Result.failure(IllegalStateException("LAN POST failed ($code): $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val PLUGIN_ID = "lan_pc_openai"
        const val DEFAULT_LAN_MODEL = "qwen2.5:7b"
        const val STATUS_QUEUED = "QUEUED"
        const val FLUSH_WORK_NAME = "lan_spooler_flush"
        private const val PROBE_TIMEOUT_MS = 2_000
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 30_000

        private fun defaultWorkEnqueuer(context: Context): LanWorkEnqueuer = LanWorkEnqueuer {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .build()
                val workRequest = OneTimeWorkRequestBuilder<LanSpoolerFlushWorker>()
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    FLUSH_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    workRequest
                )
            }
        }
    }
}
