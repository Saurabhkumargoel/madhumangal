package com.madhumangal.plugins.llm.gemini

import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.llm.LlmProviderPlugin
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmResponse
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

internal data class ParsedGeminiReply(
    val text: String,
    val promptTokens: Int,
    val completionTokens: Int
)

internal interface GeminiJsonCodec {
    fun encodeRequest(request: LlmRequest): String
    fun decodeResponse(rawJson: String): ParsedGeminiReply
}

internal object OrgJsonGeminiCodec : GeminiJsonCodec {
    override fun encodeRequest(request: LlmRequest): String {
        val contents = JSONArray()
        for (msg in request.messages) {
            val geminiRole = if (msg.role.equals("assistant", ignoreCase = true) ||
                msg.role.equals("model", ignoreCase = true)
            ) {
                "model"
            } else {
                "user"
            }
            val parts = JSONArray().put(JSONObject().put("text", msg.content))
            contents.put(
                JSONObject().apply {
                    put("role", geminiRole)
                    put("parts", parts)
                }
            )
        }

        val generationConfig = JSONObject().apply {
            put("temperature", request.temperature.toDouble())
            put("maxOutputTokens", request.maxTokens)
            if (request.expectJson) {
                put("responseMimeType", "application/json")
            }
        }

        return JSONObject().apply {
            put("contents", contents)
            put("generationConfig", generationConfig)
            if (request.systemPrompt.isNotBlank()) {
                val sysParts = JSONArray().put(JSONObject().put("text", request.systemPrompt))
                put("systemInstruction", JSONObject().put("parts", sysParts))
            }
        }.toString()
    }

    override fun decodeResponse(rawJson: String): ParsedGeminiReply {
        val root = JSONObject(rawJson)
        val text = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
            .orEmpty()
        val usage = root.optJSONObject("usageMetadata")
        return ParsedGeminiReply(
            text = text,
            promptTokens = usage?.optInt("promptTokenCount", 0) ?: 0,
            completionTokens = usage?.optInt("candidatesTokenCount", 0) ?: 0
        )
    }
}

/**
 * Cloud Gemini LLM provider plugin backed by CredentialVault and x-goog-api-key header auth.
 * Uses gemini-3.5-flash-lite for fast extraction and gemini-3.8-flash for deep synthesis.
 */
@Singleton
class GeminiLlmPlugin internal constructor(
    private val credentialVault: CredentialVault,
    private val runtimeConfigProvider: LlmRuntimeConfigProvider,
    private val baseUrl: String,
    private val jsonCodec: GeminiJsonCodec = OrgJsonGeminiCodec
) : LlmProviderPlugin {

    @Inject
    constructor(
        credentialVault: CredentialVault,
        runtimeConfigProvider: LlmRuntimeConfigProvider
    ) : this(credentialVault, runtimeConfigProvider, DEFAULT_BASE_URL, OrgJsonGeminiCodec)

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Google Gemini Cloud"
    override val category: PluginCategory = PluginCategory.LLM
    override val route: LlmRoute = LlmRoute.GEMINI_CLOUD
    override val priorityOrder: Int = 30

    override suspend fun healthCheck(): PluginHealth {
        val apiKey = credentialVault.getSecret(SecretAliases.CLOUD_GEMINI_API_KEY)
            .getOrNull()
            ?.trim()
            .orEmpty()
        return if (apiKey.isBlank()) {
            PluginHealth.Unavailable(
                reason = "Gemini API key not configured",
                actionRequired = "Add Gemini API key in Settings"
            )
        } else {
            PluginHealth.Healthy
        }
    }

    override suspend fun complete(request: LlmRequest): Result<LlmResponse> = withContext(Dispatchers.IO) {
        val apiKey = credentialVault.getSecret(SecretAliases.CLOUD_GEMINI_API_KEY)
            .getOrNull()
            ?.trim()
            .orEmpty()
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key not configured"))
        }
        if (request.messages.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("LlmRequest messages must not be empty"))
        }

        val resolvedModel = resolveModel(request.modelId)
        val encodedBody = jsonCodec.encodeRequest(request)
        val endpoint = "${baseUrl.trimEnd('/')}/$resolvedModel:generateContent"

        val startNs = System.nanoTime()
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty(API_KEY_HEADER, apiKey)
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(encodedBody)
                writer.flush()
            }

            val code = connection.responseCode
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)

            if (code == HttpURLConnection.HTTP_OK) {
                val rawBody = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                    .use { it.readText() }
                val parsed = jsonCodec.decodeResponse(rawBody)
                if (parsed.text.isBlank()) {
                    Result.failure(IllegalStateException("Gemini returned empty response text"))
                } else {
                    Result.success(
                        LlmResponse(
                            text = parsed.text,
                            routeUsed = LlmRoute.GEMINI_CLOUD,
                            modelId = resolvedModel,
                            latencyMs = latencyMs,
                            promptTokens = parsed.promptTokens,
                            completionTokens = parsed.completionTokens
                        )
                    )
                }
            } else {
                val errBody = connection.errorStream?.let { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                }.orEmpty()
                Result.failure(IllegalStateException("Gemini API error ($code): $errBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    internal suspend fun resolveModel(requestedModel: String): String {
        val trimmed = requestedModel.trim()
        val configuredFast = normalizeModel(runtimeConfigProvider.geminiFastModel(), DEFAULT_FAST_MODEL)
        val configuredSynthesis = normalizeModel(runtimeConfigProvider.geminiSynthesisModel(), DEFAULT_SYNTHESIS_MODEL)

        if (trimmed.isBlank()) return configuredFast
        if (trimmed.equals(DEFAULT_SYNTHESIS_MODEL, ignoreCase = true) ||
            trimmed.equals("synthesis", ignoreCase = true)
        ) {
            return configuredSynthesis
        }
        if (isLegacyGeminiModel(trimmed)) {
            return configuredFast
        }
        return trimmed
    }

    companion object {
        const val PLUGIN_ID = "gemini_cloud"
        const val DEFAULT_FAST_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_SYNTHESIS_MODEL = "gemini-3.8-flash"
        const val API_KEY_HEADER = "x-goog-api-key"
        private const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 25_000

        fun isLegacyGeminiModel(model: String): Boolean {
            val lower = model.trim().lowercase()
            return lower.startsWith("gemini-1.") || lower.startsWith("gemini-2.")
        }

        fun normalizeModel(model: String?, fallback: String = DEFAULT_FAST_MODEL): String {
            val trimmed = model?.trim().orEmpty()
            if (trimmed.isBlank() || isLegacyGeminiModel(trimmed)) {
                return fallback
            }
            return trimmed
        }
    }
}
