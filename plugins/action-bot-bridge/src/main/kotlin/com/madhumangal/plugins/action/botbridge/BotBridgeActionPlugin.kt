package com.madhumangal.plugins.action.botbridge

import android.content.Context
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionExecutorPlugin
import com.madhumangal.core.pluginapi.automation.ActionRequest
import com.madhumangal.core.pluginapi.automation.ActionResult
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Host configuration supplied to BotBridgeActionPlugin without coupling to :app prefs. */
interface BotBridgeConfigProvider {
    suspend fun isPluginEnabled(): Boolean
    suspend fun bridgeBaseUrl(): String
    suspend fun ideaTargetFolder(): String
    suspend fun ideaCreationGate(): String
}

/**
 * Self-learning voice-to-bot command executor plugin (:plugins:action-bot-bridge).
 * OFF by default in Core flavor; learns commands from LAN GET /v1/commands (or
 * Telegram getMyCommands fallback JSON), enforces confirmation on destructive commands
 * such as /kill, and spools offline commands cleanly into PendingLlmJobDao.
 */
@Singleton
class BotBridgeActionPlugin internal constructor(
    private val configProvider: BotBridgeConfigProvider,
    private val credentialVault: CredentialVault,
    private val pendingLlmJobDao: PendingLlmJobDao,
    private val catalogStore: BotCommandCatalogStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : ActionExecutorPlugin {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        configProvider: BotBridgeConfigProvider,
        credentialVault: CredentialVault,
        pendingLlmJobDao: PendingLlmJobDao
    ) : this(
        configProvider = configProvider,
        credentialVault = credentialVault,
        pendingLlmJobDao = pendingLlmJobDao,
        catalogStore = FileBotCommandCatalogStore(File(context.filesDir, "bot_bridge/commands_cache.json"))
    )

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Bot Command Bridge"
    override val category: PluginCategory = PluginCategory.ACTION
    override val supportedActionTypes: Set<String> = setOf(ACTION_BOT_COMMAND, ACTION_NEW_IDEA)

    private val _learnedCommands = MutableStateFlow(catalogStore.loadCommands())
    val learnedCommands: StateFlow<List<LearnedBotCommand>> = _learnedCommands.asStateFlow()

    override suspend fun healthCheck(): PluginHealth = withContext(Dispatchers.IO) {
        if (!configProvider.isPluginEnabled()) {
            return@withContext PluginHealth.Degraded(DISABLED_IN_CORE_REASON)
        }
        val baseUrl = resolveBridgeBaseUrl(configProvider.bridgeBaseUrl()).getOrNull()
            ?: return@withContext PluginHealth.Degraded("PC bridge URL not configured")

        val token = loadBearerToken()
        val ok = probeGet("$baseUrl/health", token) || syncCommandsInternal(baseUrl, token).isSuccess
        if (ok) {
            PluginHealth.Healthy
        } else {
            PluginHealth.Degraded("PC bridge unreachable; offline command queue active")
        }
    }

    suspend fun syncCommandsFromLan(): Result<List<LearnedBotCommand>> = withContext(Dispatchers.IO) {
        val baseUrl = resolveBridgeBaseUrl(configProvider.bridgeBaseUrl())
            .getOrElse { return@withContext Result.failure(it) }
        val token = loadBearerToken()
        syncCommandsInternal(baseUrl, token)
    }

    fun learnFromCatalogJson(rawJson: String): Result<List<LearnedBotCommand>> {
        val parsed = BotCommandCatalog.parseAnyCatalogJson(rawJson)
        parsed.onSuccess { list ->
            catalogStore.saveCommands(list)
            _learnedCommands.value = list
        }
        return parsed
    }

    fun cachedCommands(): List<LearnedBotCommand> = catalogStore.loadCommands()

    override suspend fun execute(request: ActionRequest): ActionResult = withContext(Dispatchers.IO) {
        if (request.actionType !in supportedActionTypes) {
            return@withContext ActionResult.Failed("Unsupported action type: ${request.actionType}")
        }
        if (!configProvider.isPluginEnabled()) {
            return@withContext ActionResult.Failed("Bot Command Bridge is disabled in settings")
        }

        val payload = runCatching { JSONObject(request.payloadJson) }.getOrElse { err ->
            return@withContext ActionResult.Failed("Invalid bot action JSON: ${err.message}")
        }
        val confirmed = payload.optBoolean("confirmed", false)

        if (request.actionType == ACTION_NEW_IDEA) {
            return@withContext executeNewIdea(payload, confirmed)
        }

        val utterance = payload.optString("commandText", "")
            .ifBlank { payload.optString("utterance", "") }
            .trim()
        if (utterance.isBlank()) {
            return@withContext ActionResult.Failed("Missing utterance or commandText")
        }

        val commands = catalogStore.loadCommands().ifEmpty {
            syncCommandsFromLan().getOrDefault(emptyList())
        }
        val match = BotCommandCatalog.matchVoiceUtterance(utterance, commands)
            ?: return@withContext ActionResult.Failed("No learned bot command matched '$utterance'")

        if ((match.requiresConfirm || request.requiresConfirmation) && !confirmed) {
            val detail = match.command.description.ifBlank { "destructive bridge operation" }
            return@withContext ActionResult.NeedsConfirmation(
                "Confirm bot command '/${match.command.command}' ($detail)?"
            )
        }

        dispatchOrQueueCommand(
            endpointPath = "/v1/command",
            requestBody = JSONObject().apply {
                put("text", match.formattedDispatchText)
                put("mirror_telegram", payload.optBoolean("mirrorTelegram", true))
            },
            jobType = JOB_TYPE_BOT_COMMAND,
            commandId = match.command.command
        )
    }

    private suspend fun executeNewIdea(payload: JSONObject, confirmed: Boolean): ActionResult {
        val pitch = payload.optString("pitch", "")
            .ifBlank { payload.optString("utterance", "") }
            .trim()
        if (pitch.isBlank()) {
            return ActionResult.Failed("Idea pitch cannot be empty")
        }
        val slug = payload.optString("slug", "").trim().ifBlank { BotCommandCatalog.slugifyIdea(pitch) }
        val gate = configProvider.ideaCreationGate().trim().lowercase()
        val folder = configProvider.ideaTargetFolder().trim()
        val tier = if (folder == "madhu/") "madhu" else "ideas"
        val gateParam = when (gate) {
            "scaffold_only" -> "scaffold"
            "full_autopilot" -> "autopilot"
            else -> "confirm"
        }

        if (gateParam == "autopilot" && !confirmed) {
            return ActionResult.NeedsConfirmation("Confirm Full Autopilot blueprint creation for '$slug'?")
        }

        val body = JSONObject().apply {
            put("slug", slug)
            put("title", payload.optString("title", slug).ifBlank { slug })
            put("pitch", pitch)
            put("gate", gateParam)
            put("target_tier", tier)
        }
        return dispatchOrQueueCommand(
            endpointPath = "/v1/ideas",
            requestBody = body,
            jobType = JOB_TYPE_NEW_IDEA,
            commandId = "new:$slug"
        )
    }

    private suspend fun dispatchOrQueueCommand(
        endpointPath: String,
        requestBody: JSONObject,
        jobType: String,
        commandId: String
    ): ActionResult {
        val baseUrl = resolveBridgeBaseUrl(configProvider.bridgeBaseUrl()).getOrNull()
        val token = loadBearerToken()
        if (baseUrl != null) {
            val postRes = executePost("$baseUrl$endpointPath", token, requestBody.toString())
            if (postRes.isSuccess) {
                val raw = postRes.getOrThrow()
                val summary = runCatching {
                    val obj = JSONObject(raw)
                    obj.optString("reply").ifBlank { obj.optString("status") }
                }.getOrDefault("").ifBlank { "Executed $commandId" }
                return ActionResult.Executed(externalRefId = commandId, summary = summary)
            }
        }

        val nowMs = clock()
        val jobId = "bot_${UUID.randomUUID()}"
        val spooledPayload = JSONObject().apply {
            put("endpointPath", endpointPath)
            put("commandId", commandId)
            put("body", requestBody)
        }.toString()
        pendingLlmJobDao.upsert(
            PendingLlmJob(
                id = jobId,
                jobType = jobType,
                payloadJson = spooledPayload,
                preferredRoute = "LAN_PC",
                status = STATUS_QUEUED,
                retryCount = 0,
                lastError = "PC bridge offline",
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        )
        return ActionResult.Executed(
            externalRefId = jobId,
            summary = "PC bridge offline; queued '$commandId' ($jobId)"
        )
    }

    private fun syncCommandsInternal(baseUrl: String, token: String): Result<List<LearnedBotCommand>> {
        val response = executeGet("$baseUrl/v1/commands", token).getOrElse {
            return Result.failure(it)
        }
        return learnFromCatalogJson(response)
    }

    private suspend fun loadBearerToken(): String =
        credentialVault.getSecret(SecretAliases.LAN_PC_AUTH_TOKEN)
            .getOrNull()
            ?.trim()
            .orEmpty()

    private fun probeGet(urlString: String, token: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = PROBE_TIMEOUT_MS
                readTimeout = PROBE_TIMEOUT_MS
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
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
                readTimeout = READ_TIMEOUT_MS
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            }
            val code = connection.responseCode
            if (code in 200..299) {
                val body = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                    .use { it.readText() }
                Result.success(body)
            } else {
                Result.failure(IllegalStateException("Bridge GET failed ($code)"))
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
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
                connectTimeout = PROBE_TIMEOUT_MS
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
                Result.failure(IllegalStateException("Bridge POST failed ($code)"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val PLUGIN_ID = "action_bot_bridge"
        const val ACTION_BOT_COMMAND = "BOT_COMMAND"
        const val ACTION_NEW_IDEA = "NEW_IDEA"
        const val JOB_TYPE_BOT_COMMAND = "BOT_BRIDGE_COMMAND"
        const val JOB_TYPE_NEW_IDEA = "BOT_BRIDGE_NEW_IDEA"
        const val STATUS_QUEUED = "QUEUED"
        const val DEFAULT_BRIDGE_PORT = 9931
        const val DISABLED_IN_CORE_REASON = "Disabled by default in Core (enable in Plugin Manager)"
        private const val PROBE_TIMEOUT_MS = 2_500
        private const val READ_TIMEOUT_MS = 10_000

        fun resolveBridgeBaseUrl(rawUrl: String): Result<String> {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isBlank()) {
                return Result.failure(IllegalArgumentException("Bridge URL is blank"))
            }
            val uri = runCatching { URI(trimmed) }.getOrElse { err ->
                return Result.failure(IllegalArgumentException("Malformed bridge URL: ${err.message}"))
            }
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase()?.trim('[', ']').orEmpty()
            if (host.isBlank()) {
                return Result.failure(IllegalArgumentException("Bridge URL missing host"))
            }
            if (scheme != "https" && !(scheme == "http" && isPrivateOrLocalHost(host))) {
                return Result.failure(SecurityException("Cleartext HTTP forbidden for non-LAN host: $host"))
            }
            val port = if (uri.port > 0) uri.port else DEFAULT_BRIDGE_PORT
            val formattedHost = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
            return Result.success("$scheme://$formattedHost:$port")
        }

        private fun isPrivateOrLocalHost(host: String): Boolean {
            if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
                return true
            }
            val parts = host.split('.')
            if (parts.size != 4) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            return octets[0] == 10 ||
                (octets[0] == 172 && octets[1] in 16..31) ||
                (octets[0] == 192 && octets[1] == 168)
        }
    }
}
