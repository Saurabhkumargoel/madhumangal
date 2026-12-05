package com.madhumangal.plugins.mode

import com.madhumangal.core.database.MemoryFact
import com.madhumangal.core.database.MemoryFactDao
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.automation.CalendarConflictEvent
import com.madhumangal.core.pluginapi.automation.CalendarConflictProvider
import com.madhumangal.core.pluginapi.mode.ModeRuntimeConfigProvider
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class ConflictCheckResult(
    val hasConflict: Boolean,
    val topicKey: String? = null,
    val confidence: Float = 0f,
    val summary: String = "",
    val suppressedByGuardrail: Boolean = false
)

/**
 * Evaluates finalized utterances against Calendar conflicts and stored Room commitments in <500ms,
 * enforcing confidence >= 0.80, 10-minute per-topic cooldown, and anti-echo speaker grace gating.
 */
@Singleton
class LiveConflictInterrupter @Inject constructor(
    private val pluginRegistry: PluginRegistry,
    private val memoryFactDao: MemoryFactDao,
    private val voiceConfigProvider: VoiceRuntimeConfigProvider,
    private val modeConfigProvider: ModeRuntimeConfigProvider
) {
    private val lastInterruptedByTopic = ConcurrentHashMap<String, Long>()

    suspend fun evaluateConflict(
        utteranceText: String,
        inputDb: Int,
        nowMs: Long,
        isTtsSpeaking: Boolean,
        lastTtsEndedMs: Long
    ): ConflictCheckResult {
        val noiseGateDb = voiceConfigProvider.currentNoiseGateDb()
        if (isTtsSpeaking) {
            return ConflictCheckResult(hasConflict = false, suppressedByGuardrail = true)
        }
        if (lastTtsEndedMs > 0L && (nowMs - lastTtsEndedMs) < POST_TTS_GRACE_MS) {
            return ConflictCheckResult(hasConflict = false, suppressedByGuardrail = true)
        }
        if (inputDb < noiseGateDb) {
            return ConflictCheckResult(hasConflict = false, suppressedByGuardrail = true)
        }

        val claim = ClaimConflictAnalyzer.analyze(utteranceText, nowMs)
            ?: return ConflictCheckResult(hasConflict = false)

        val minConfidence = modeConfigProvider.interruptionConfidenceThreshold().coerceAtLeast(DEFAULT_CONFIDENCE_FLOOR)
        val cooldownMs = modeConfigProvider.interruptionCooldownMs().coerceAtLeast(60_000L)

        val lastInterruptedMs = lastInterruptedByTopic[claim.topicKey]
        if (lastInterruptedMs != null && (nowMs - lastInterruptedMs) < cooldownMs) {
            return ConflictCheckResult(
                hasConflict = true,
                topicKey = claim.topicKey,
                confidence = claim.claimConfidence,
                suppressedByGuardrail = true
            )
        }

        val evidence = queryConflictsFast(claim) ?: return ConflictCheckResult(hasConflict = false)
        val combinedConfidence = maxOf(claim.claimConfidence, evidence.confidence)
        if (combinedConfidence < minConfidence) {
            return ConflictCheckResult(
                hasConflict = true,
                topicKey = claim.topicKey,
                confidence = combinedConfidence,
                summary = evidence.summary,
                suppressedByGuardrail = true
            )
        }

        return ConflictCheckResult(
            hasConflict = true,
            topicKey = claim.topicKey,
            confidence = combinedConfidence,
            summary = evidence.summary,
            suppressedByGuardrail = false
        )
    }

    /** Records an emitted conflict interruption so cooldown applies only after delivery. */
    fun markInterrupted(topicKey: String, nowMs: Long) {
        lastInterruptedByTopic[topicKey] = nowMs
    }

    fun lastInterruptedTimestamp(topicKey: String): Long? = lastInterruptedByTopic[topicKey]

    private suspend fun queryConflictsFast(claim: ParsedTemporalClaim): ConflictEvidence? {
        return withTimeoutOrNull(CONFLICT_QUERY_BUDGET_MS) {
            coroutineScope {
                val calendarDeferred = async { queryCalendarEvents(claim.startMs, claim.endMs) }
                val factsDeferred = async {
                    runCatching { memoryFactDao.getAllFlow().first() }.getOrDefault(emptyList())
                }

                val events = calendarDeferred.await()
                if (events.isNotEmpty()) {
                    val top = events.first()
                    return@coroutineScope ConflictEvidence(
                        confidence = 0.92f,
                        summary = "Calendar conflict: '${top.title}' is scheduled during that time."
                    )
                }

                val matchingFact = findConflictingMemoryFact(factsDeferred.await(), claim)
                if (matchingFact != null) {
                    return@coroutineScope ConflictEvidence(
                        confidence = 0.86f,
                        summary = "Saved commitment conflict: ${matchingFact.factValue}"
                    )
                }
                null
            }
        }
    }

    private suspend fun queryCalendarEvents(startMs: Long, endMs: Long): List<CalendarConflictEvent> {
        val providers = pluginRegistry.allPlugins().filterIsInstance<CalendarConflictProvider>()
        for (provider in providers) {
            val res = runCatching { provider.queryConflicts(startMs, endMs) }.getOrNull()
            val events = res?.getOrNull()
            if (!events.isNullOrEmpty()) return events
        }
        return emptyList()
    }

    private fun findConflictingMemoryFact(facts: List<MemoryFact>, claim: ParsedTemporalClaim): MemoryFact? {
        val commitmentFacts = facts.filter {
            it.category.equals("COMMITMENT", ignoreCase = true) ||
                it.category.equals("SCHEDULE", ignoreCase = true) ||
                it.factKey.contains("meeting", ignoreCase = true) ||
                it.factKey.contains("schedule", ignoreCase = true)
        }
        return commitmentFacts.firstOrNull { fact ->
            val combined = "${fact.factKey} ${fact.factValue} ${fact.sourceSummary}".lowercase()
            claim.keywords.any { kw -> kw.length >= 3 && combined.contains(kw) }
        }
    }

    private data class ConflictEvidence(
        val confidence: Float,
        val summary: String
    )

    companion object {
        const val POST_TTS_GRACE_MS = 1200L
        const val DEFAULT_CONFIDENCE_FLOOR = 0.80f
        const val DEFAULT_COOLDOWN_MS = 600_000L
        const val CONFLICT_QUERY_BUDGET_MS = 450L
    }
}
