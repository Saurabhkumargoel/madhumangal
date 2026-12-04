package com.madhumangal.plugins.llm.lan

import androidx.work.ListenableWorker
import com.madhumangal.core.database.MemoryFact
import com.madhumangal.core.database.MemoryFactDao
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class LanSpoolerTest {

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

    private class FakePendingDao : PendingLlmJobDao {
        val jobs = linkedMapOf<String, PendingLlmJob>()
        private val countFlow = MutableStateFlow(0)

        override suspend fun upsert(job: PendingLlmJob) {
            jobs[job.id] = job
            refreshCount()
        }

        override suspend fun getById(id: String): PendingLlmJob? = jobs[id]
        override suspend fun getByStatus(status: String): List<PendingLlmJob> =
            jobs.values.filter { it.status == status }

        override fun getPendingCountFlow(): Flow<Int> = countFlow

        override suspend fun updateStatus(id: String, status: String, lastError: String?, updatedAtMs: Long) {
            jobs[id]?.let {
                jobs[id] = it.copy(status = status, lastError = lastError, updatedAtMs = updatedAtMs)
            }
            refreshCount()
        }

        override suspend fun incrementRetry(id: String, status: String, lastError: String?, updatedAtMs: Long) {
            jobs[id]?.let {
                jobs[id] = it.copy(
                    retryCount = it.retryCount + 1,
                    status = status,
                    lastError = lastError,
                    updatedAtMs = updatedAtMs
                )
            }
            refreshCount()
        }

        override suspend fun deleteCompletedBefore(beforeMs: Long) = Unit
        override suspend fun deleteById(id: String) {
            jobs.remove(id)
            refreshCount()
        }

        private fun refreshCount() {
            countFlow.value = jobs.values.count {
                it.status == PendingLlmJob.STATUS_PENDING ||
                    it.status == PendingLlmJob.STATUS_IN_PROGRESS ||
                    it.status == LanSpoolerLlmPlugin.STATUS_QUEUED
            }
        }
    }

    private class FakeMemoryFactDao : MemoryFactDao {
        val facts = mutableListOf<MemoryFact>()
        private val flow = MutableStateFlow<List<MemoryFact>>(emptyList())

        override suspend fun insert(fact: MemoryFact): Long {
            val id = (facts.size + 1).toLong()
            facts.add(fact.copy(id = id))
            flow.value = facts.toList()
            return id
        }

        override suspend fun update(fact: MemoryFact) = Unit
        override suspend fun getByKey(factKey: String): List<MemoryFact> = facts.filter { it.factKey == factKey }
        override fun search(query: String): Flow<List<MemoryFact>> = flow
        override fun getAllFlow(): Flow<List<MemoryFact>> = flow
        override fun getByCategory(category: String): Flow<List<MemoryFact>> = flow
        override suspend fun deleteById(id: Long) = Unit
    }

    private class FakeConfig(var endpoint: String) : LlmRuntimeConfigProvider {
        override suspend fun geminiFastModel(): String = "gemini-3.5-flash-lite"
        override suspend fun geminiSynthesisModel(): String = "gemini-3.8-flash"
        override suspend fun lanEndpointUrl(): String = endpoint
        override suspend fun lanModelName(): String = "qwen2.5:7b"
        override suspend fun routeOrder(): List<LlmRoute> = listOf(LlmRoute.LAN_PC)
    }

    @Test
    fun `LanEndpointValidator allows RFC1918 and HTTPS and rejects public HTTP`() {
        assertTrue(LanEndpointValidator.validate("http://192.168.1.50:11434/").isSuccess)
        assertEquals("http://192.168.1.50:11434", LanEndpointValidator.validate("http://192.168.1.50:11434/").getOrNull())
        assertTrue(LanEndpointValidator.validate("http://10.0.0.12:8000").isSuccess)
        assertTrue(LanEndpointValidator.validate("http://172.16.4.2:8000").isSuccess)
        assertTrue(LanEndpointValidator.validate("http://127.0.0.1:11434").isSuccess)
        assertTrue(LanEndpointValidator.validate("http://workstation.local:11434").isSuccess)
        assertTrue(LanEndpointValidator.validate("https://llm.example.com").isSuccess)

        assertTrue(LanEndpointValidator.validate("http://llm.example.com").isFailure)
        assertTrue(LanEndpointValidator.validate("http://8.8.8.8:8080").isFailure)
        assertTrue(LanEndpointValidator.validate("http://172.32.0.1:8080").isFailure)
    }

    @Test
    fun `spoolPendingJob queues job and flush worker persists MemoryFacts on LAN success`() = runTest {
        var capturedAuth: String? = null
        val serverSocket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(start = true) {
            repeat(2) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: return@repeat
                socket.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                    val reqLine = reader.readLine().orEmpty()
                    val path = reqLine.split(' ').getOrNull(1).orEmpty()
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0) {
                            val name = line.substring(0, idx).trim()
                            val value = line.substring(idx + 1).trim()
                            if (name.equals("Authorization", ignoreCase = true) && path == "/v1/chat/completions") {
                                capturedAuth = value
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
                    val respJson = if (path == "/health") {
                        """{"status":"ok"}"""
                    } else {
                        """{"model":"qwen2.5:7b","choices":[{"message":{"content":"{\"factKey\":\"groceries\",\"factValue\":\"Buy coffee beans\"}"}}],"usage":{"prompt_tokens":10,"completion_tokens":8}}"""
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
            val endpoint = "http://127.0.0.1:${serverSocket.localPort}"
            val pendingDao = FakePendingDao()
            val memoryDao = FakeMemoryFactDao()
            var enqueuedCount = 0
            val plugin = LanSpoolerLlmPlugin(
                runtimeConfigProvider = FakeConfig(endpoint),
                credentialVault = FakeVault(mapOf(SecretAliases.LAN_PC_AUTH_TOKEN to "lan-secret")),
                pendingLlmJobDao = pendingDao,
                workEnqueuer = LanWorkEnqueuer { enqueuedCount++ }
            )

            assertEquals(PluginHealth.Healthy, plugin.healthCheck())

            val jobId = plugin.spoolPendingJob(
                jobType = "MEMORY_EXTRACT",
                payloadJson = """{"prompt":"Remember to buy coffee beans"}"""
            )
            assertEquals(1, enqueuedCount)
            assertEquals("QUEUED", pendingDao.getById(jobId)?.status)

            val workerResult = LanSpoolerFlushWorker.flushQueuedJobs(pendingDao, memoryDao, plugin, nowMs = 5000L)
            assertEquals(ListenableWorker.Result.success(), workerResult)
            assertEquals("Bearer lan-secret", capturedAuth)
            assertEquals(PendingLlmJob.STATUS_COMPLETED, pendingDao.getById(jobId)?.status)
            assertEquals(1, memoryDao.facts.size)
            assertEquals("groceries", memoryDao.facts.first().factKey)
            assertEquals("Buy coffee beans", memoryDao.facts.first().factValue)
        } finally {
            serverSocket.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `flush worker retains job and increments retryCount when LAN unreachable`() = runTest {
        val pendingDao = FakePendingDao()
        val memoryDao = FakeMemoryFactDao()
        val plugin = LanSpoolerLlmPlugin(
            runtimeConfigProvider = FakeConfig(""),
            credentialVault = FakeVault(),
            pendingLlmJobDao = pendingDao,
            workEnqueuer = LanWorkEnqueuer {}
        )

        assertTrue(plugin.healthCheck() is PluginHealth.Degraded)
        val jobId = plugin.spoolPendingJob("MEMORY_EXTRACT", """{"prompt":"Offline note"}""")

        val workerResult = LanSpoolerFlushWorker.flushQueuedJobs(pendingDao, memoryDao, plugin, nowMs = 9000L)
        assertEquals(ListenableWorker.Result.retry(), workerResult)
        val job = pendingDao.getById(jobId)!!
        assertEquals("QUEUED", job.status)
        assertEquals(1, job.retryCount)
        assertTrue(memoryDao.facts.isEmpty())
    }

    @Test
    fun `spooled job retries on failure then completes and persists MemoryFact when LAN recovers`() = runTest {
        val serverSocket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(start = true) {
            repeat(2) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: return@repeat
                socket.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                    val reqLine = reader.readLine().orEmpty()
                    val path = reqLine.split(' ').getOrNull(1).orEmpty()
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0 && line.substring(0, idx).trim().equals("Content-Length", ignoreCase = true)) {
                            contentLength = line.substring(idx + 1).trim().toIntOrNull() ?: 0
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
                    val respJson = if (path == "/health") {
                        """{"status":"ok"}"""
                    } else {
                        """{"model":"qwen2.5:7b","choices":[{"message":{"content":"{\"factKey\":\"travel\",\"factValue\":\"Renew passport\"}"}}]}"""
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
            val pendingDao = FakePendingDao()
            val memoryDao = FakeMemoryFactDao()
            val config = FakeConfig("")
            val plugin = LanSpoolerLlmPlugin(
                runtimeConfigProvider = config,
                credentialVault = FakeVault(),
                pendingLlmJobDao = pendingDao,
                workEnqueuer = LanWorkEnqueuer {}
            )

            val jobId = plugin.spoolPendingJob("MEMORY_EXTRACT", """{"prompt":"Remember to renew passport"}""")
            val firstAttempt = LanSpoolerFlushWorker.flushQueuedJobs(pendingDao, memoryDao, plugin, nowMs = 1000L)
            assertEquals(ListenableWorker.Result.retry(), firstAttempt)
            assertEquals(1, pendingDao.getById(jobId)?.retryCount)

            config.endpoint = "http://127.0.0.1:${serverSocket.localPort}"
            val secondAttempt = LanSpoolerFlushWorker.flushQueuedJobs(pendingDao, memoryDao, plugin, nowMs = 2000L)
            assertEquals(ListenableWorker.Result.success(), secondAttempt)
            assertEquals(PendingLlmJob.STATUS_COMPLETED, pendingDao.getById(jobId)?.status)
            assertEquals(1, memoryDao.facts.size)
            assertEquals("travel", memoryDao.facts.first().factKey)
            assertEquals("Renew passport", memoryDao.facts.first().factValue)
        } finally {
            serverSocket.close()
            serverThread.join(2000)
        }
    }
}
