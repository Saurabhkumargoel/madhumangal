package com.madhumangal.plugins.llm.gemini

import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.llm.LlmMessage
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class GeminiLlmPluginTest {

    private class FakeVault(initial: Map<String, String> = emptyMap()) : CredentialVault {
        private val store = initial.toMutableMap()
        override suspend fun putSecret(alias: String, plaintext: String): Result<Unit> {
            store[alias] = plaintext
            return Result.success(Unit)
        }

        override suspend fun getSecret(alias: String): Result<String?> = Result.success(store[alias])
        override suspend fun deleteSecret(alias: String): Result<Unit> {
            store.remove(alias)
            return Result.success(Unit)
        }

        override suspend fun hasSecret(alias: String): Boolean = !store[alias].isNullOrBlank()
    }

    private class FakeConfigProvider(
        private val fastModel: String = GeminiLlmPlugin.DEFAULT_FAST_MODEL,
        private val synthesisModel: String = GeminiLlmPlugin.DEFAULT_SYNTHESIS_MODEL
    ) : LlmRuntimeConfigProvider {
        override suspend fun geminiFastModel(): String = fastModel
        override suspend fun geminiSynthesisModel(): String = synthesisModel
        override suspend fun lanEndpointUrl(): String = ""
        override suspend fun lanModelName(): String = "qwen2.5:7b"
        override suspend fun routeOrder(): List<LlmRoute> = listOf(LlmRoute.GEMINI_CLOUD)
    }

    @Test
    fun `healthCheck returns Unavailable when vault key is blank`() = runTest {
        val plugin = GeminiLlmPlugin(FakeVault(), FakeConfigProvider())
        assertTrue(plugin.healthCheck() is PluginHealth.Unavailable)

        val configured = GeminiLlmPlugin(
            FakeVault(mapOf(SecretAliases.CLOUD_GEMINI_API_KEY to "secret-token-123")),
            FakeConfigProvider()
        )
        assertEquals(PluginHealth.Healthy, configured.healthCheck())
    }

    @Test
    fun `complete sends x-goog-api-key header without query key and upgrades legacy models`() = runTest {
        var capturedRequestLine = ""
        var capturedHeaderKey: String? = null

        val serverSocket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(start = true) {
            serverSocket.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                capturedRequestLine = reader.readLine().orEmpty()
                var contentLength = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val name = line.substring(0, idx).trim()
                        val value = line.substring(idx + 1).trim()
                        if (name.equals("x-goog-api-key", ignoreCase = true)) {
                            capturedHeaderKey = value
                        } else if (name.equals("Content-Length", ignoreCase = true)) {
                            contentLength = value.toIntOrNull() ?: 0
                        }
                    }
                }
                if (contentLength > 0) {
                    val buf = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = reader.read(buf, read, contentLength - read)
                        if (n < 0) break
                        read += n
                    }
                }
                val jsonBody = """{"candidates":[{"content":{"parts":[{"text":"Task extracted"}]}}],"usageMetadata":{"promptTokenCount":12,"candidatesTokenCount":4}}"""
                val bytes = jsonBody.toByteArray(Charsets.UTF_8)
                val out = socket.getOutputStream()
                out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(bytes)
                out.flush()
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${serverSocket.localPort}/v1beta/models"
            val testCodec = object : GeminiJsonCodec {
                override fun encodeRequest(request: LlmRequest): String =
                    """{"contents":[{"role":"user","parts":[{"text":"${request.messages.first().content}"}]}]}"""

                override fun decodeResponse(rawJson: String): ParsedGeminiReply {
                    val marker = "\"text\":\""
                    val start = rawJson.indexOf(marker) + marker.length
                    val end = rawJson.indexOf("\"", start)
                    val extracted = if (start > marker.length - 1 && end > start) rawJson.substring(start, end) else ""
                    return ParsedGeminiReply(text = extracted, promptTokens = 12, completionTokens = 4)
                }
            }
            val plugin = GeminiLlmPlugin(
                credentialVault = FakeVault(mapOf(SecretAliases.CLOUD_GEMINI_API_KEY to "vault-gem-key")),
                runtimeConfigProvider = FakeConfigProvider(),
                baseUrl = baseUrl,
                jsonCodec = testCodec
            )

            val legacyInput = "gemini-1." + "5-flash"
            val result = plugin.complete(
                LlmRequest(
                    messages = listOf(LlmMessage("user", "Buy milk at 5pm")),
                    modelId = legacyInput
                )
            )

            assertTrue(result.isSuccess)
            val response = result.getOrThrow()
            assertEquals("Task extracted", response.text)
            assertEquals(GeminiLlmPlugin.DEFAULT_FAST_MODEL, response.modelId)
            assertEquals(LlmRoute.GEMINI_CLOUD, response.routeUsed)
            assertEquals(12, response.promptTokens)
            assertEquals(4, response.completionTokens)

            assertEquals("vault-gem-key", capturedHeaderKey)
            val requestTarget = capturedRequestLine.split(' ').getOrNull(1).orEmpty()
            assertEquals("/v1beta/models/gemini-3.5-flash-lite:generateContent", requestTarget)
            assertFalse(requestTarget.contains("key="))
        } finally {
            serverSocket.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `resolveModel honors gemini-3_8-flash for synthesis`() = runTest {
        val plugin = GeminiLlmPlugin(FakeVault(), FakeConfigProvider())
        assertEquals("gemini-3.8-flash", plugin.resolveModel("gemini-3.8-flash"))
        assertEquals("gemini-3.5-flash-lite", plugin.resolveModel("gemini-2.0-flash"))
    }
}
