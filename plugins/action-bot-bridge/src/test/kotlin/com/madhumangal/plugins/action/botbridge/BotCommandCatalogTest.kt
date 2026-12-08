package com.madhumangal.plugins.action.botbridge

import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionRequest
import com.madhumangal.core.pluginapi.automation.ActionResult
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BotCommandCatalogTest {

    @Test(timeout = 15_000)
    fun `learns commands dynamically from LAN v1 commands JSON and matches voice triggers`() {
        val lanJson = """
            {
              "ok": true,
              "version": "v7.1",
              "commands": [
                {"command": "status", "aliases": ["s"], "args": "", "description": "Live status", "voice_hints": ["build status", "agent status"], "requires_confirm": false},
                {"command": "drain", "aliases": ["stopafter"], "args": "", "description": "Stop after current task", "voice_hints": ["stop after this task"], "requires_confirm": false},
                {"command": "new", "aliases": ["idea"], "args": "<slug> <short idea>", "description": "Create new idea", "voice_hints": ["new idea"], "requires_confirm": false},
                {"command": "kill", "aliases": [], "args": "", "description": "Force kill worker", "voice_hints": ["kill worker"], "requires_confirm": true},
                {"command": "bench", "aliases": [], "args": "<suite>", "description": "Newly added PC command", "voice_hints": ["run benchmark"], "requires_confirm": false}
              ]
            }
        """.trimIndent()

        val parsed = BotCommandCatalog.parseLanRegistryJson(lanJson).getOrThrow()
        assertEquals(5, parsed.size)

        val statusMatch = BotCommandCatalog.matchVoiceUtterance("check build status please", parsed)
        assertNotNull(statusMatch)
        assertEquals("status", statusMatch?.command?.command)
        assertEquals("/status", statusMatch?.formattedDispatchText)
        assertFalse(statusMatch!!.requiresConfirm)

        val drainMatch = BotCommandCatalog.matchVoiceUtterance("stop after this task", parsed)
        assertEquals("drain", drainMatch?.command?.command)
        assertEquals("/drain", drainMatch?.formattedDispatchText)

        val ideaMatch = BotCommandCatalog.matchVoiceUtterance("new idea offline voice diary", parsed)
        assertEquals("new", ideaMatch?.command?.command)
        assertEquals("/new offline-voice-diary offline voice diary", ideaMatch?.formattedDispatchText)

        val dynamicMatch = BotCommandCatalog.matchVoiceUtterance("run benchmark audio", parsed)
        assertEquals("bench", dynamicMatch?.command?.command)
        assertEquals("/bench audio", dynamicMatch?.formattedDispatchText)

        val killMatch = BotCommandCatalog.matchVoiceUtterance("kill worker", parsed)
        assertEquals("kill", killMatch?.command?.command)
        assertTrue(killMatch!!.requiresConfirm)
    }

    @Test(timeout = 15_000)
    fun `parses Telegram getMyCommands fallback JSON and marks destructive commands`() {
        val tgJson = """
            {
              "ok": true,
              "result": [
                {"command": "status", "description": "Live agent status"},
                {"command": "kill", "description": "Kill hung worker"}
              ]
            }
        """.trimIndent()

        val parsed = BotCommandCatalog.parseTelegramGetMyCommandsJson(tgJson).getOrThrow()
        assertEquals(2, parsed.size)
        assertFalse(parsed.first { it.command == "status" }.requiresConfirm)
        assertTrue(parsed.first { it.command == "kill" }.requiresConfirm)
    }

    @Test(timeout = 15_000)
    fun `plugin enforces confirmation on kill and dispatches safe commands over LAN with bearer token`() = runTest {
        val receivedCommands = mutableListOf<Pair<String?, String>>()
        val serverSocket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(start = true) {
            repeat(3) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: return@repeat
                socket.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                    val reqLine = reader.readLine().orEmpty()
                    val path = reqLine.split(' ').getOrNull(1).orEmpty()
                    var contentLength = 0
                    var authHeader: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0) {
                            val name = line.substring(0, idx).trim()
                            val value = line.substring(idx + 1).trim()
                            if (name.equals("Authorization", ignoreCase = true)) authHeader = value
                            if (name.equals("Content-Length", ignoreCase = true)) contentLength = value.toIntOrNull() ?: 0
                        }
                    }
                    val bodyStr = if (contentLength > 0) {
                        val buf = CharArray(contentLength)
                        var read = 0
                        while (read < contentLength) {
                            val n = reader.read(buf, read, contentLength - read)
                            if (n < 0) break
                            read += n
                        }
                        String(buf, 0, read)
                    } else ""
                    if (path == "/v1/command") {
                        receivedCommands += authHeader to bodyStr
                    }
                    val respJson = if (path == "/v1/commands") {
                        """{"ok":true,"commands":[{"command":"status","aliases":[],"args":"","description":"Live status","voice_hints":["build status"],"requires_confirm":false},{"command":"kill","aliases":[],"args":"","description":"Force kill","voice_hints":["kill worker"],"requires_confirm":true}]}"""
                    } else {
                        """{"ok":true,"reply":"Bridge OK"}"""
                    }
                    val bytes = respJson.toByteArray(Charsets.UTF_8)
                    val out = s.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(bytes)
                    out.flush()
                }
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
            val dao = FakePendingJobDao()
            val plugin = BotBridgeActionPlugin(
                configProvider = FakeConfigProvider(enabled = true, url = baseUrl),
                credentialVault = FakeVault(mapOf(SecretAliases.LAN_PC_AUTH_TOKEN to "secret-lan-tok")),
                pendingLlmJobDao = dao,
                catalogStore = InMemoryBotCommandCatalogStore()
            )

            val synced = plugin.syncCommandsFromLan()
            assertTrue(synced.isSuccess)
            assertEquals(2, synced.getOrThrow().size)

            val unconfirmedKill = plugin.execute(
                ActionRequest(actionType = BotBridgeActionPlugin.ACTION_BOT_COMMAND, payloadJson = """{"utterance":"kill worker"}""")
            )
            assertTrue(unconfirmedKill is ActionResult.NeedsConfirmation)
            assertTrue(receivedCommands.isEmpty())

            val confirmedKill = plugin.execute(
                ActionRequest(
                    actionType = BotBridgeActionPlugin.ACTION_BOT_COMMAND,
                    payloadJson = """{"utterance":"kill worker","confirmed":true}"""
                )
            )
            assertTrue(confirmedKill is ActionResult.Executed)
            assertEquals(1, receivedCommands.size)
            assertEquals("Bearer secret-lan-tok", receivedCommands.first().first)
            assertEquals("/kill", JSONObject(receivedCommands.first().second).getString("text"))

            val statusRes = plugin.execute(
                ActionRequest(actionType = BotBridgeActionPlugin.ACTION_BOT_COMMAND, payloadJson = """{"utterance":"build status"}""")
            )
            assertTrue(statusRes is ActionResult.Executed)
            assertEquals("Bridge OK", (statusRes as ActionResult.Executed).summary)
        } finally {
            serverSocket.close()
            serverThread.join(2000)
        }
    }

    @Test(timeout = 15_000)
    fun `disabled plugin returns Degraded in Core and offline commands queue cleanly`() = runTest {
        val dao = FakePendingJobDao()
        val store = InMemoryBotCommandCatalogStore(
            listOf(LearnedBotCommand(command = "status", voiceHints = listOf("build status")))
        )
        val disabledPlugin = BotBridgeActionPlugin(
            configProvider = FakeConfigProvider(enabled = false, url = "http://127.0.0.1:9931"),
            credentialVault = FakeVault(emptyMap()),
            pendingLlmJobDao = dao,
            catalogStore = store
        )
        val disabledHealth = disabledPlugin.healthCheck()
        assertTrue(disabledHealth is PluginHealth.Degraded)

        val offlinePlugin = BotBridgeActionPlugin(
            configProvider = FakeConfigProvider(enabled = true, url = "http://127.0.0.1:1"),
            credentialVault = FakeVault(emptyMap()),
            pendingLlmJobDao = dao,
            catalogStore = store
        )
        val queuedRes = offlinePlugin.execute(
            ActionRequest(actionType = BotBridgeActionPlugin.ACTION_BOT_COMMAND, payloadJson = """{"utterance":"build status"}""")
        )
        assertTrue(queuedRes is ActionResult.Executed)
        assertEquals(1, dao.jobs.size)
        assertEquals(BotBridgeActionPlugin.JOB_TYPE_BOT_COMMAND, dao.jobs.first().jobType)
    }

    private class FakeConfigProvider(
        private val enabled: Boolean,
        private val url: String
    ) : BotBridgeConfigProvider {
        override suspend fun isPluginEnabled(): Boolean = enabled
        override suspend fun bridgeBaseUrl(): String = url
        override suspend fun ideaTargetFolder(): String = "madhu/ideas/"
        override suspend fun ideaCreationGate(): String = "CONFIRM_FIRST"
    }

    private class FakeVault(private val map: Map<String, String>) : CredentialVault {
        override suspend fun putSecret(alias: String, plaintext: String): Result<Unit> = Result.success(Unit)
        override suspend fun getSecret(alias: String): Result<String?> = Result.success(map[alias])
        override suspend fun deleteSecret(alias: String): Result<Unit> = Result.success(Unit)
        override suspend fun hasSecret(alias: String): Boolean = alias in map
    }

    private class FakePendingJobDao : PendingLlmJobDao {
        val jobs = mutableListOf<PendingLlmJob>()
        override suspend fun upsert(job: PendingLlmJob) {
            jobs.removeAll { it.id == job.id }
            jobs.add(job)
        }
        override suspend fun getById(id: String): PendingLlmJob? = jobs.firstOrNull { it.id == id }
        override suspend fun getByStatus(status: String): List<PendingLlmJob> = jobs.filter { it.status == status }
        override fun getPendingCountFlow(): Flow<Int> = flowOf(jobs.size)
        override suspend fun updateStatus(id: String, status: String, lastError: String?, updatedAtMs: Long) = Unit
        override suspend fun incrementRetry(id: String, status: String, lastError: String?, updatedAtMs: Long) = Unit
        override suspend fun deleteCompletedBefore(beforeMs: Long) = Unit
        override suspend fun deleteById(id: String) { jobs.removeAll { it.id == id } }
    }
}
