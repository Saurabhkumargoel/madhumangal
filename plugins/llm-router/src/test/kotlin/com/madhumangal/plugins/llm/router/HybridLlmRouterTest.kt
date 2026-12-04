package com.madhumangal.plugins.llm.router

import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.llm.LlmMessage
import com.madhumangal.core.pluginapi.llm.LlmProviderPlugin
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmResponse
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.llm.PrivacyTier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridLlmRouterTest {

    private class FakePendingDao : PendingLlmJobDao {
        val jobs = linkedMapOf<String, PendingLlmJob>()
        private val countFlow = MutableStateFlow(0)

        override suspend fun upsert(job: PendingLlmJob) {
            jobs[job.id] = job
            countFlow.value = jobs.size
        }

        override suspend fun getById(id: String): PendingLlmJob? = jobs[id]
        override suspend fun getByStatus(status: String): List<PendingLlmJob> =
            jobs.values.filter { it.status == status }

        override fun getPendingCountFlow(): Flow<Int> = countFlow
        override suspend fun updateStatus(id: String, status: String, lastError: String?, updatedAtMs: Long) = Unit
        override suspend fun incrementRetry(id: String, status: String, lastError: String?, updatedAtMs: Long) = Unit
        override suspend fun deleteCompletedBefore(beforeMs: Long) = Unit
        override suspend fun deleteById(id: String) = Unit
    }

    private class FakeProvider(
        override val pluginId: String,
        override val route: LlmRoute,
        override val priorityOrder: Int,
        var health: PluginHealth = PluginHealth.Healthy,
        var completionResult: Result<LlmResponse> = Result.success(
            LlmResponse("ok-$pluginId", route, "test-model", 10L)
        )
    ) : LlmProviderPlugin {
        var calls = 0
        override val displayName: String = pluginId
        override val category: PluginCategory = PluginCategory.LLM
        override suspend fun healthCheck(): PluginHealth = health
        override suspend fun complete(request: LlmRequest): Result<LlmResponse> {
            calls++
            return completionResult
        }
    }

    private class FakeConfig(
        var order: List<LlmRoute> = listOf(LlmRoute.LAN_PC, LlmRoute.LOCAL_LLM, LlmRoute.GEMINI_CLOUD)
    ) : LlmRuntimeConfigProvider {
        override suspend fun geminiFastModel(): String = "gemini-3.5-flash-lite"
        override suspend fun geminiSynthesisModel(): String = "gemini-3.8-flash"
        override suspend fun lanEndpointUrl(): String = "http://192.168.1.10:11434"
        override suspend fun lanModelName(): String = "qwen2.5:7b"
        override suspend fun routeOrder(): List<LlmRoute> = order
    }

    @Test
    fun `STANDARD tier skips unhealthy LAN and LOCAL_LLM and uses healthy GEMINI_CLOUD`() = runTest {
        val lan = FakeProvider("lan", LlmRoute.LAN_PC, 10, health = PluginHealth.Degraded("Offline"))
        val local = FakeProvider("local", LlmRoute.LOCAL_LLM, 20, health = PluginHealth.Unavailable("No weights"))
        val gemini = FakeProvider("gemini", LlmRoute.GEMINI_CLOUD, 30, health = PluginHealth.Healthy)
        val dao = FakePendingDao()

        val router = HybridLlmRouter(
            pluginRegistry = PluginRegistry(setOf(lan, local, gemini)),
            runtimeConfigProvider = FakeConfig(),
            pendingLlmJobDao = dao
        )

        val result = router.routeAndComplete(
            LlmRequest(listOf(LlmMessage("user", "Summarize")), "gemini-3.5-flash-lite", privacyTier = PrivacyTier.STANDARD)
        )

        assertTrue(result.isSuccess)
        assertEquals(LlmRoute.GEMINI_CLOUD, result.getOrThrow().routeUsed)
        assertEquals(0, lan.calls)
        assertEquals(0, local.calls)
        assertEquals(1, gemini.calls)
        assertEquals(LlmRoute.GEMINI_CLOUD, router.activeRoute.value)
        assertTrue(dao.jobs.isEmpty())
    }

    @Test
    fun `LAN_ONLY never routes to GEMINI_CLOUD when LAN offline and spools PendingLlmJob`() = runTest {
        val lan = FakeProvider("lan", LlmRoute.LAN_PC, 10, health = PluginHealth.Degraded("Unreachable"))
        val local = FakeProvider("local", LlmRoute.LOCAL_LLM, 20, health = PluginHealth.Healthy)
        val gemini = FakeProvider("gemini", LlmRoute.GEMINI_CLOUD, 30, health = PluginHealth.Healthy)
        val dao = FakePendingDao()

        val router = HybridLlmRouter(
            pluginRegistry = PluginRegistry(setOf(lan, local, gemini)),
            runtimeConfigProvider = FakeConfig(),
            pendingLlmJobDao = dao
        )

        val result = router.routeAndComplete(
            LlmRequest(listOf(LlmMessage("user", "Private memo")), "", privacyTier = PrivacyTier.LAN_ONLY),
            jobType = "PRIVATE_EXTRACT",
            nowMs = 12345L
        )

        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue(ex is LanSpoolQueuedException)
        assertEquals(0, gemini.calls)
        assertEquals(0, local.calls)

        val jobId = (ex as LanSpoolQueuedException).jobId
        val spooled = dao.getById(jobId)!!
        assertEquals("QUEUED", spooled.status)
        assertEquals("LAN_PC", spooled.preferredRoute)
        assertEquals("PRIVATE_EXTRACT", spooled.jobType)
    }

    @Test
    fun `LOCAL_ONLY only invokes healthy LOCAL_LLM and never touches LAN or GEMINI_CLOUD`() = runTest {
        val lan = FakeProvider("lan", LlmRoute.LAN_PC, 10, health = PluginHealth.Healthy)
        val local = FakeProvider("local", LlmRoute.LOCAL_LLM, 20, health = PluginHealth.Unavailable("No model"))
        val gemini = FakeProvider("gemini", LlmRoute.GEMINI_CLOUD, 30, health = PluginHealth.Healthy)
        val dao = FakePendingDao()

        val router = HybridLlmRouter(
            pluginRegistry = PluginRegistry(setOf(lan, local, gemini)),
            runtimeConfigProvider = FakeConfig(),
            pendingLlmJobDao = dao
        )

        val result = router.routeAndComplete(
            LlmRequest(listOf(LlmMessage("user", "Local only")), "", privacyTier = PrivacyTier.LOCAL_ONLY)
        )

        assertTrue(result.isFailure)
        assertEquals(0, lan.calls)
        assertEquals(0, gemini.calls)
    }

    @Test
    fun `STANDARD tier honors custom configurable priority order and falls back on provider error`() = runTest {
        val lan = FakeProvider("lan", LlmRoute.LAN_PC, 10, health = PluginHealth.Healthy)
        val local = FakeProvider(
            "local",
            LlmRoute.LOCAL_LLM,
            20,
            health = PluginHealth.Healthy,
            completionResult = Result.failure(IllegalStateException("Runtime OOM"))
        )
        val gemini = FakeProvider("gemini", LlmRoute.GEMINI_CLOUD, 30, health = PluginHealth.Healthy)
        val dao = FakePendingDao()
        val config = FakeConfig(order = listOf(LlmRoute.LOCAL_LLM, LlmRoute.GEMINI_CLOUD, LlmRoute.LAN_PC))

        val router = HybridLlmRouter(
            pluginRegistry = PluginRegistry(setOf(lan, local, gemini)),
            runtimeConfigProvider = config,
            pendingLlmJobDao = dao
        )

        val result = router.routeAndComplete(
            LlmRequest(listOf(LlmMessage("user", "Draft prompt")), "gemini-3.8-flash", privacyTier = PrivacyTier.STANDARD)
        )

        assertTrue(result.isSuccess)
        assertEquals(LlmRoute.GEMINI_CLOUD, result.getOrThrow().routeUsed)
        assertEquals(1, local.calls)
        assertEquals(1, gemini.calls)
        assertEquals(0, lan.calls)
        assertEquals(LlmRoute.GEMINI_CLOUD, router.activeRoute.value)
    }
}
