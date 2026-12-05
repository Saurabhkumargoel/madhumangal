package com.madhumangal.plugins.mode

import com.madhumangal.core.database.MemoryFact
import com.madhumangal.core.database.MemoryFactDao
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.kernel.DefaultEventBus
import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.CalendarConflictEvent
import com.madhumangal.core.pluginapi.automation.CalendarConflictProvider
import com.madhumangal.core.pluginapi.events.MadhuEvent
import com.madhumangal.core.pluginapi.llm.LlmMessage
import com.madhumangal.core.pluginapi.llm.LlmProviderPlugin
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmResponse
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.mode.ModeDecision
import com.madhumangal.core.pluginapi.mode.ModeRuntimeConfigProvider
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.core.pluginapi.mode.RegisteredReminderTrigger
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import com.madhumangal.plugins.llm.router.HybridLlmRouter
import com.madhumangal.plugins.voiceinterrupter.DynamicVoiceInterrupterPlugin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ModeEngineAndConflictTest {

    private class FakePendingDao : PendingLlmJobDao {
        val jobs = linkedMapOf<String, PendingLlmJob>()
        private val flow = MutableStateFlow(0)
        override suspend fun upsert(job: PendingLlmJob) { jobs[job.id] = job; flow.value = jobs.size }
        override suspend fun getById(id: String): PendingLlmJob? = jobs[id]
        override suspend fun getByStatus(status: String): List<PendingLlmJob> = jobs.values.filter { it.status == status }
        override fun getPendingCountFlow(): Flow<Int> = flow
        override suspend fun updateStatus(id: String, status: String, lastError: String?, updatedAtMs: Long) {
            jobs[id]?.let { jobs[id] = it.copy(status = status, lastError = lastError, updatedAtMs = updatedAtMs) }
        }
        override suspend fun incrementRetry(id: String, status: String, lastError: String?, updatedAtMs: Long) = Unit
        override suspend fun deleteCompletedBefore(beforeMs: Long) = Unit
        override suspend fun deleteById(id: String) { jobs.remove(id) }
    }

    private class FakeMemoryDao(initial: List<MemoryFact> = emptyList()) : MemoryFactDao {
        val facts = initial.toMutableList()
        private val flow = MutableStateFlow(facts.toList())
        override suspend fun insert(fact: MemoryFact): Long { facts.add(fact); flow.value = facts.toList(); return facts.size.toLong() }
        override suspend fun update(fact: MemoryFact) = Unit
        override suspend fun getByKey(factKey: String): List<MemoryFact> = facts.filter { it.factKey == factKey }
        override fun search(query: String): Flow<List<MemoryFact>> = flow
        override fun getAllFlow(): Flow<List<MemoryFact>> = flow
        override fun getByCategory(category: String): Flow<List<MemoryFact>> = flow
        override suspend fun deleteById(id: Long) = Unit
    }

    private class FakeCalendarProvider(
        private val events: List<CalendarConflictEvent>
    ) : CalendarConflictProvider {
        override val pluginId: String = "fake_cal"
        override val displayName: String = "Fake Cal"
        override val category: PluginCategory = PluginCategory.ACTION
        override suspend fun healthCheck(): PluginHealth = PluginHealth.Healthy
        override suspend fun queryConflicts(startMs: Long, endMs: Long): Result<List<CalendarConflictEvent>> =
            Result.success(events)
    }

    private class FakeLlmProvider : LlmProviderPlugin {
        var callCount = 0
        override val pluginId: String = "fake_llm"
        override val displayName: String = "Fake LLM"
        override val category: PluginCategory = PluginCategory.LLM
        override val route: LlmRoute = LlmRoute.LAN_PC
        override val priorityOrder: Int = 10
        override suspend fun healthCheck(): PluginHealth = PluginHealth.Healthy
        override suspend fun complete(request: LlmRequest): Result<LlmResponse> {
            callCount++
            return Result.success(
                LlmResponse("""{"factKey":"plan","factValue":"Meeting note","category":"MEMORY"}""", route, "qwen", 5L)
            )
        }
    }

    private fun testHarness(
        mode: OperatingMode,
        confidenceThreshold: Float = 0.80f,
        calendarEvents: List<CalendarConflictEvent> = emptyList(),
        triggers: List<RegisteredReminderTrigger> = emptyList(),
        botName: String = "Nova"
    ): Triple<ModeEngine, DefaultEventBus, HarnessDeps> {
        val eventBus = DefaultEventBus()
        val voiceConfig = object : VoiceRuntimeConfigProvider {
            override suspend fun currentBotName(): String = botName
            override suspend fun currentWakeAliases(): Set<String> = setOf("नोवा")
            override suspend fun currentNoiseGateDb(): Int = -20
            override suspend fun currentModelsDirectoryPath(): String = ""
            override suspend fun selectedSttPluginId(): String = "vosk_stt"
            override suspend fun selectedLanguageTag(): String = "hi-IN"
        }
        var currentMode = mode
        val modeConfig = object : ModeRuntimeConfigProvider {
            override suspend fun currentOperatingMode(): OperatingMode = currentMode
            override suspend fun isPersonalizedModeEnabled(): Boolean = false
            override suspend fun registeredReminderTriggers(): List<RegisteredReminderTrigger> = triggers
            override suspend fun interruptionConfidenceThreshold(): Float = confidenceThreshold
            override suspend fun interruptionCooldownMs(): Long = 600_000L
        }
        val llmConfig = object : LlmRuntimeConfigProvider {
            override suspend fun geminiFastModel(): String = "gemini-3.5-flash-lite"
            override suspend fun geminiSynthesisModel(): String = "gemini-3.8-flash"
            override suspend fun lanEndpointUrl(): String = "http://127.0.0.1:11434"
            override suspend fun lanModelName(): String = "qwen"
            override suspend fun routeOrder(): List<LlmRoute> = listOf(LlmRoute.LAN_PC)
        }
        val llmProvider = FakeLlmProvider()
        val calProvider = FakeCalendarProvider(calendarEvents)
        val interrupterPlugin = DynamicVoiceInterrupterPlugin(voiceConfig, eventBus)
        val plugins: Set<MadhuPlugin> = setOf(
            calProvider,
            llmProvider,
            interrupterPlugin,
            InterruptModePolicy(),
            ReplyModePolicy(),
            RecordModePolicy()
        )
        val registry = com.madhumangal.core.kernel.PluginRegistry(plugins)
        val pendingDao = FakePendingDao()
        val memoryDao = FakeMemoryDao()
        val router = HybridLlmRouter(registry, llmConfig, pendingDao)
        var batchEnqueued = 0
        val coordinator = ModeBackgroundCoordinator(
            pluginRegistry = registry,
            hybridLlmRouter = router,
            llmConfigProvider = llmConfig,
            pendingLlmJobDao = pendingDao,
            memoryFactDao = memoryDao,
            batchEnqueuer = RecordBatchWorkEnqueuer { batchEnqueued++ }
        )
        val conflictInterrupter = LiveConflictInterrupter(registry, memoryDao, voiceConfig, modeConfig)
        val engine = ModeEngine(registry, eventBus, conflictInterrupter, voiceConfig, modeConfig, coordinator)
        return Triple(
            engine,
            eventBus,
            HarnessDeps(
                pendingDao = pendingDao,
                memoryDao = memoryDao,
                llmProvider = llmProvider,
                coordinator = coordinator,
                getBatchEnqueued = { batchEnqueued },
                setMode = { currentMode = it }
            )
        )
    }

    private data class HarnessDeps(
        val pendingDao: FakePendingDao,
        val memoryDao: FakeMemoryDao,
        val llmProvider: FakeLlmProvider,
        val coordinator: ModeBackgroundCoordinator,
        val getBatchEnqueued: () -> Int,
        val setMode: (OperatingMode) -> Unit
    )

    private fun baseDayMs(): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 4, 14, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun `INTERRUPT speaks conflict alert on claim vs 8PM event and enforces 10m cooldown`() = runTest {
        val now = baseDayMs()
        val eventAt8Pm = CalendarConflictEvent(1L, "Dinner with Client", now + 6 * 3_600_000L, now + 7 * 3_600_000L)
        val (engine, eventBus, _) = testHarness(OperatingMode.INTERRUPT, calendarEvents = listOf(eventAt8Pm))

        val collected = mutableListOf<MadhuEvent>()
        val collectJob = launch { eventBus.events.collect { collected += it } }
        kotlinx.coroutines.yield()

        val first = engine.processUtterance("I'm free tonight", segmentId = 1L, speakerLabel = "SPEAKER_001", inputDb = -10, timestampMs = now)
        assertTrue(first is ModeDecision.InterruptLive)

        val secondWithinCooldown = engine.processUtterance("I'm free tonight", segmentId = 2L, speakerLabel = "SPEAKER_001", inputDb = -10, timestampMs = now + 120_000L)
        assertTrue(secondWithinCooldown is ModeDecision.ExtractSilently)

        val thirdAfterCooldown = engine.processUtterance("I'm free tonight", segmentId = 3L, speakerLabel = "SPEAKER_001", inputDb = -10, timestampMs = now + 610_000L)
        assertTrue(thirdAfterCooldown is ModeDecision.InterruptLive)

        kotlinx.coroutines.yield()
        assertEquals(2, collected.filterIsInstance<MadhuEvent.ConflictDetected>().size)
        assertEquals(2, collected.filterIsInstance<MadhuEvent.ModeSpeechDirective>().count { it.isConflictAlert })
        collectJob.cancel()
    }

    @Test
    fun `INTERRUPT suppresses conflicts below confidence threshold and within 1200ms post-TTS grace`() = runTest {
        val now = baseDayMs()
        val eventAt8Pm = CalendarConflictEvent(1L, "Board Sync", now + 6 * 3_600_000L, now + 7 * 3_600_000L)
        val (engineLowConf, _, _) = testHarness(
            OperatingMode.INTERRUPT,
            confidenceThreshold = 0.95f,
            calendarEvents = listOf(eventAt8Pm)
        )
        val suppressedConf = engineLowConf.processUtterance("I'm free tonight", 1L, "SPEAKER_001", inputDb = -10, timestampMs = now)
        assertTrue(suppressedConf is ModeDecision.ExtractSilently)

        val (engineGrace, eventBusGrace, _) = testHarness(OperatingMode.INTERRUPT, calendarEvents = listOf(eventAt8Pm))
        val graceJob = kotlinx.coroutines.Job(coroutineContext[kotlinx.coroutines.Job])
        engineGrace.startObservingEventBus(kotlinx.coroutines.CoroutineScope(coroutineContext + graceJob))
        kotlinx.coroutines.yield()
        eventBusGrace.publish(MadhuEvent.TtsPlaybackState(isSpeaking = false, timestampMs = now))
        kotlinx.coroutines.yield()
        val suppressedGrace = engineGrace.processUtterance("I'm free tonight", 1L, "SPEAKER_001", inputDb = -10, timestampMs = now + 500L)
        assertTrue(suppressedGrace is ModeDecision.ExtractSilently)
        graceJob.cancel()
    }

    @Test
    fun `REPLY stays silent on conflict claims but speaks on dynamic BotName and allowed triggers`() = runTest {
        val now = baseDayMs()
        val eventAt8Pm = CalendarConflictEvent(1L, "Flight", now + 6 * 3_600_000L, now + 7 * 3_600_000L)
        val trigger = RegisteredReminderTrigger(id = "t1", keywordOrCategory = "doctor", isInterruptAllowed = true)
        val (engine, eventBus, deps) = testHarness(
            mode = OperatingMode.REPLY,
            calendarEvents = listOf(eventAt8Pm),
            triggers = listOf(trigger),
            botName = "Jarvis"
        )
        val directives = mutableListOf<MadhuEvent.ModeSpeechDirective>()
        val job = launch { eventBus.events.collect { if (it is MadhuEvent.ModeSpeechDirective) directives += it } }
        kotlinx.coroutines.yield()

        val silentClaim = engine.processUtterance("I'm free tonight", 1L, "SPEAKER_001", inputDb = -10, timestampMs = now)
        assertTrue(silentClaim is ModeDecision.ExtractSilently)
        assertEquals(1, deps.llmProvider.callCount)
        assertTrue(directives.isEmpty())

        val wakeDecision = engine.processUtterance("Jarvis what was my schedule", 2L, "SPEAKER_001", inputDb = -10, timestampMs = now + 5000L)
        assertTrue(wakeDecision is ModeDecision.SpeakReply)

        val trigDecision = engine.processUtterance("Call doctor at 5 pm", 3L, "SPEAKER_001", inputDb = -10, timestampMs = now + 9000L)
        assertTrue(trigDecision is ModeDecision.SpeakReply)

        kotlinx.coroutines.yield()
        assertEquals(2, directives.size)
        job.cancel()
    }

    @Test
    fun `RECORD emits zero speech directives and defers to WorkManager batch flush`() = runTest {
        val now = baseDayMs()
        val (engine, eventBus, deps) = testHarness(OperatingMode.RECORD, botName = "Jarvis")
        val directives = mutableListOf<MadhuEvent.ModeSpeechDirective>()
        val job = launch { eventBus.events.collect { if (it is MadhuEvent.ModeSpeechDirective) directives += it } }
        kotlinx.coroutines.yield()

        val decision = engine.processUtterance("Jarvis remember to deploy server", 42L, "SPEAKER_001", inputDb = -10, timestampMs = now)
        assertTrue(decision is ModeDecision.ExtractSilently)
        assertTrue((decision as ModeDecision.ExtractSilently).deferToBatchWindow)
        assertEquals(0, deps.llmProvider.callCount)
        assertEquals(1, deps.getBatchEnqueued())
        assertEquals(1, deps.pendingDao.jobs.size)
        assertTrue(directives.isEmpty())

        val flushed = deps.coordinator.processRecordBatchNow()
        assertEquals(1, flushed)
        assertEquals(1, deps.llmProvider.callCount)
        assertEquals(PendingLlmJob.STATUS_COMPLETED, deps.pendingDao.jobs.values.first().status)
        job.cancel()
    }
}
