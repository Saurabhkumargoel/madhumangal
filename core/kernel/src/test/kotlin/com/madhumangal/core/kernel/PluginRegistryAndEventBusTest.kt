package com.madhumangal.core.kernel

import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.events.MadhuEvent
import com.madhumangal.core.pluginapi.llm.LlmProviderPlugin
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmResponse
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.mode.ModeDecision
import com.madhumangal.core.pluginapi.mode.ModeEvaluationContext
import com.madhumangal.core.pluginapi.mode.ModePolicy
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SttCapability
import com.madhumangal.core.pluginapi.stt.SttPlugin
import com.madhumangal.core.pluginapi.stt.TranscriptChunk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginRegistryAndEventBusTest {

    @Test
    fun registryDiscoversCategoriesAndFindsById() {
        val stt = FakeSttPlugin("stt-vosk", PluginHealth.Healthy)
        val llm = FakeLlmPlugin("llm-gemini", LlmRoute.GEMINI_CLOUD, priorityOrder = 30, health = PluginHealth.Healthy)
        val mode = FakeModePolicy("mode-reply", OperatingMode.REPLY, PluginHealth.Healthy)

        val registry = PluginRegistry(setOf(llm, mode, stt))

        assertEquals(listOf("llm-gemini", "mode-reply", "stt-vosk"), registry.allPlugins().map { it.pluginId })
        assertEquals(stt, registry.findById("stt-vosk"))
        assertNull(registry.findById("missing-plugin"))
        assertEquals(listOf(stt), registry.byCategory(PluginCategory.STT))
        assertEquals(listOf(llm), registry.byCategory(PluginCategory.LLM))
        assertEquals(listOf(mode), registry.byCategory(PluginCategory.MODE_POLICY))
        assertEquals(listOf(stt), registry.sttPlugins())
        assertEquals(mapOf(OperatingMode.REPLY to mode), registry.modePolicies())
    }

    @Test
    fun llmProvidersAreOrderedByPriorityAscending() {
        val cloud = FakeLlmPlugin("llm-cloud", LlmRoute.GEMINI_CLOUD, priorityOrder = 30)
        val lan = FakeLlmPlugin("llm-lan", LlmRoute.LAN_PC, priorityOrder = 10)
        val local = FakeLlmPlugin("llm-local", LlmRoute.LOCAL_LLM, priorityOrder = 20)

        val registry = PluginRegistry(setOf(cloud, lan, local))

        val orderedIds = registry.llmProviders().map { it.pluginId }
        assertEquals(listOf("llm-lan", "llm-local", "llm-cloud"), orderedIds)
    }

    @Test
    fun healthFilteringHandlesHealthyDegradedUnavailableAndExceptions() = runTest {
        val healthyLlm = FakeLlmPlugin("llm-1", LlmRoute.LAN_PC, priorityOrder = 1, health = PluginHealth.Healthy)
        val degradedLlm = FakeLlmPlugin(
            "llm-2",
            LlmRoute.LOCAL_LLM,
            priorityOrder = 2,
            health = PluginHealth.Degraded("Warming model")
        )
        val unavailableLlm = FakeLlmPlugin(
            "llm-3",
            LlmRoute.GEMINI_CLOUD,
            priorityOrder = 3,
            health = PluginHealth.Unavailable("Missing API key", "Add key")
        )
        val crashingLlm = FakeLlmPlugin(
            "llm-4",
            LlmRoute.GEMINI_CLOUD,
            priorityOrder = 0,
            throwOnHealth = IllegalStateException("Socket probe failed")
        )
        val healthyStt = FakeSttPlugin("stt-1", PluginHealth.Healthy)
        val crashingMode = FakeModePolicy(
            "mode-1",
            OperatingMode.INTERRUPT,
            health = PluginHealth.Healthy,
            throwOnHealth = RuntimeException("Policy init error")
        )

        val registry = PluginRegistry(
            setOf(unavailableLlm, degradedLlm, healthyLlm, crashingLlm, healthyStt, crashingMode)
        )

        val report = registry.healthReport().associate { it.plugin.pluginId to it.health }
        assertEquals(PluginHealth.Healthy, report["llm-1"])
        assertTrue(report["llm-2"] is PluginHealth.Degraded)
        assertTrue(report["llm-3"] is PluginHealth.Unavailable)
        val crashedLlmHealth = report["llm-4"] as PluginHealth.Unavailable
        assertTrue(crashedLlmHealth.reason.contains("Socket probe failed"))
        val crashedModeHealth = report["mode-1"] as PluginHealth.Unavailable
        assertTrue(crashedModeHealth.reason.contains("Policy init error"))

        assertEquals(
            setOf("llm-1", "stt-1"),
            registry.healthyPlugins().map { it.pluginId }.toSet()
        )
        assertEquals(
            listOf("llm-1"),
            registry.healthyLlmProviders().map { it.pluginId }
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun defaultEventBusPublishesAndDeliversOrderedEvents() = runTest {
        val bus = DefaultEventBus()
        val received = mutableListOf<MadhuEvent>()

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            bus.events.take(3).toList(received)
        }

        val e1 = MadhuEvent.TranscriptCaptured(
            segmentId = 1L,
            text = "Kal 10 baje meeting hai",
            speakerLabel = "Self",
            isFinal = true,
            timestampMs = 1000L
        )
        val e2 = MadhuEvent.ModeChanged(
            previous = OperatingMode.RECORD,
            current = OperatingMode.REPLY,
            timestampMs = 2000L
        )
        val e3 = MadhuEvent.BehaviorObserved(
            signalType = "reply_accepted",
            value = 1.0,
            timestampMs = 3000L
        )

        bus.publish(e1)
        assertTrue(bus.tryPublish(e2))
        bus.publish(e3)

        job.join()
        assertEquals(listOf(e1, e2, e3), received)
    }

    private class FakeSttPlugin(
        override val pluginId: String,
        private val health: PluginHealth
    ) : SttPlugin {
        override val displayName: String = pluginId
        override val category: PluginCategory = PluginCategory.STT
        override val capability: SttCapability = SttCapability.BOTH
        override val supportedLanguages: Set<String> = setOf("hi-IN", "en-IN")
        override suspend fun healthCheck(): PluginHealth = health
        override suspend fun transcribeFile(audioFilePath: String, config: AudioStreamConfig): Result<List<TranscriptChunk>> =
            Result.success(emptyList())
        override fun streamLive(audioFrames: Flow<ByteArray>, config: AudioStreamConfig): Flow<TranscriptChunk> =
            emptyFlow()
    }

    private class FakeLlmPlugin(
        override val pluginId: String,
        override val route: LlmRoute,
        override val priorityOrder: Int,
        private val health: PluginHealth = PluginHealth.Healthy,
        private val throwOnHealth: Throwable? = null
    ) : LlmProviderPlugin {
        override val displayName: String = pluginId
        override val category: PluginCategory = PluginCategory.LLM
        override suspend fun healthCheck(): PluginHealth {
            throwOnHealth?.let { throw it }
            return health
        }
        override suspend fun complete(request: LlmRequest): Result<LlmResponse> =
            Result.failure(UnsupportedOperationException("Not invoked"))
    }

    private class FakeModePolicy(
        override val pluginId: String,
        override val mode: OperatingMode,
        private val health: PluginHealth,
        private val throwOnHealth: Throwable? = null
    ) : ModePolicy {
        override val displayName: String = pluginId
        override val category: PluginCategory = PluginCategory.MODE_POLICY
        override suspend fun healthCheck(): PluginHealth {
            throwOnHealth?.let { throw it }
            return health
        }
        override suspend fun evaluate(context: ModeEvaluationContext): ModeDecision = ModeDecision.RecordOnly
    }
}
