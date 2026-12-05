package com.madhumangal.plugins.mode

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.madhumangal.core.database.MemoryFact
import com.madhumangal.core.database.MemoryFactDao
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionRequest
import com.madhumangal.core.pluginapi.llm.LlmMessage
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.llm.PrivacyTier
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.plugins.llm.router.HybridLlmRouter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Interface allowing JVM unit tests to verify RECORD batch WorkManager constraint scheduling. */
fun interface RecordBatchWorkEnqueuer {
    fun enqueueWifiChargingBatch()
}

/**
 * Coordinates background memory extraction, silent action execution (INTERRUPT/REPLY),
 * and deferred Wi-Fi+charging WorkManager spooling (RECORD).
 */
@Singleton
class ModeBackgroundCoordinator internal constructor(
    private val pluginRegistry: PluginRegistry,
    private val hybridLlmRouter: HybridLlmRouter,
    private val llmConfigProvider: LlmRuntimeConfigProvider,
    private val pendingLlmJobDao: PendingLlmJobDao,
    private val memoryFactDao: MemoryFactDao,
    private val batchEnqueuer: RecordBatchWorkEnqueuer
) : ModeBackgroundDispatcher {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        pluginRegistry: PluginRegistry,
        hybridLlmRouter: HybridLlmRouter,
        llmConfigProvider: LlmRuntimeConfigProvider,
        pendingLlmJobDao: PendingLlmJobDao,
        memoryFactDao: MemoryFactDao
    ) : this(
        pluginRegistry = pluginRegistry,
        hybridLlmRouter = hybridLlmRouter,
        llmConfigProvider = llmConfigProvider,
        pendingLlmJobDao = pendingLlmJobDao,
        memoryFactDao = memoryFactDao,
        batchEnqueuer = RecordBatchWorkEnqueuer {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresCharging(true)
                .build()
            val req = OneTimeWorkRequestBuilder<RecordBatchFlushWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_RECORD_BATCH_WORK, ExistingWorkPolicy.KEEP, req)
        }
    )

    override suspend fun dispatchBackgroundWork(
        mode: OperatingMode,
        utteranceText: String,
        segmentId: Long,
        speakerLabel: String,
        timestampMs: Long
    ) {
        val clean = utteranceText.trim()
        if (clean.isBlank()) return

        if (mode == OperatingMode.RECORD) {
            val jobId = "record_${segmentId}_$timestampMs"
            val payload = buildJsonObject {
                put("segmentId", segmentId)
                put("speakerLabel", speakerLabel)
                put("utteranceText", clean)
                put("timestampMs", timestampMs)
            }.toString()
            pendingLlmJobDao.upsert(
                PendingLlmJob(
                    id = jobId,
                    jobType = JOB_TYPE_RECORD_BATCH,
                    payloadJson = payload,
                    preferredRoute = "LAN_PC",
                    status = PendingLlmJob.STATUS_PENDING,
                    createdAtMs = timestampMs,
                    updatedAtMs = timestampMs
                )
            )
            batchEnqueuer.enqueueWifiChargingBatch()
            return
        }

        // INTERRUPT and REPLY perform quiet background extraction + silent actions
        executeSilentActionIfDetected(clean, timestampMs)
        extractFactOrIdeaViaRouter(clean, speakerLabel, timestampMs)
    }

    override suspend fun processRecordBatchNow(): Int {
        val queued = (pendingLlmJobDao.getByStatus(PendingLlmJob.STATUS_PENDING) +
            pendingLlmJobDao.getByStatus(STATUS_QUEUED))
            .distinctBy { it.id }
            .filter { it.jobType == JOB_TYPE_RECORD_BATCH || it.jobType == JOB_TYPE_IDEA_TO_PROMPT }

        var completedCount = 0
        for (job in queued) {
            val nowMs = System.currentTimeMillis()
            pendingLlmJobDao.updateStatus(job.id, PendingLlmJob.STATUS_IN_PROGRESS, null, nowMs)
            val payloadObj = runCatching { Json.parseToJsonElement(job.payloadJson).jsonObject }.getOrNull()
            val text = payloadObj?.get("utteranceText")?.jsonPrimitive?.contentOrNull ?: job.payloadJson
            val speaker = payloadObj?.get("speakerLabel")?.jsonPrimitive?.contentOrNull ?: "SPEAKER_000"

            val req = buildExtractionRequest(text, speaker)
            val res = hybridLlmRouter.routeAndComplete(req, jobType = job.jobType, nowMs = nowMs)
            if (res.isSuccess) {
                persistExtractedFact(text, res.getOrThrow().text, nowMs)
                pendingLlmJobDao.updateStatus(job.id, PendingLlmJob.STATUS_COMPLETED, null, nowMs)
                completedCount++
            } else {
                pendingLlmJobDao.incrementRetry(
                    id = job.id,
                    status = STATUS_QUEUED,
                    lastError = res.exceptionOrNull()?.message ?: "Batch deferral retry",
                    updatedAtMs = nowMs
                )
            }
        }
        return completedCount
    }

    private suspend fun executeSilentActionIfDetected(text: String, nowMs: Long) {
        val lower = text.lowercase(Locale.ROOT)
        val actionType = when {
            lower.contains("alarm") || lower.contains("अलार्म") || lower.contains("jagna") -> "ALARM_SET"
            lower.contains("remind") || lower.contains("yaad dila") || lower.contains("याद दिला") ||
                lower.contains("calendar") || lower.contains("meeting") -> "REMINDER_SET"
            else -> null
        } ?: return

        val executor = pluginRegistry.actionExecutors().firstOrNull { exec ->
            actionType in exec.supportedActionTypes &&
                runCatching { exec.healthCheck() != PluginHealth.Unavailable("") }.getOrDefault(false)
        } ?: return

        val payload = buildJsonObject {
            put("title", text.take(80))
            put("description", text)
            put("startMs", nowMs + 3_600_000L)
            put("endMs", nowMs + 5_400_000L)
            put("triggerAtMs", nowMs + 3_600_000L)
            put("silentOnly", true)
        }.toString()

        runCatching {
            executor.execute(
                ActionRequest(
                    actionType = actionType,
                    payloadJson = payload,
                    requiresConfirmation = false
                )
            )
        }
    }

    private suspend fun extractFactOrIdeaViaRouter(
        text: String,
        speakerLabel: String,
        timestampMs: Long
    ) {
        val isIdea = text.lowercase(Locale.ROOT).let {
            it.contains("idea") || it.contains("build") || it.contains("project") ||
                it.contains("आईडिया") || it.contains("योजना")
        }
        val req = buildExtractionRequest(text, speakerLabel, isIdea = isIdea)
        val jobType = if (isIdea) JOB_TYPE_IDEA_TO_PROMPT else JOB_TYPE_MEMORY_EXTRACT
        val res = hybridLlmRouter.routeAndComplete(req, jobType = jobType, nowMs = timestampMs)
        if (res.isSuccess) {
            persistExtractedFact(text, res.getOrThrow().text, timestampMs)
        }
    }

    private suspend fun buildExtractionRequest(
        text: String,
        speakerLabel: String,
        isIdea: Boolean = false
    ): LlmRequest {
        val modelId = if (isIdea) {
            runCatching { llmConfigProvider.geminiSynthesisModel() }.getOrDefault("gemini-3.8-flash")
        } else {
            runCatching { llmConfigProvider.geminiFastModel() }.getOrDefault("gemini-3.5-flash-lite")
        }
        val prompt = if (isIdea) {
            "Convert this spoken idea by $speakerLabel into a concise structured JSON prompt {factKey, factValue, category}:\n$text"
        } else {
            "Extract any commitment, fact, or preference by $speakerLabel as JSON {factKey, factValue, category}:\n$text"
        }
        return LlmRequest(
            messages = listOf(LlmMessage(role = "user", content = prompt)),
            modelId = modelId,
            expectJson = true,
            privacyTier = PrivacyTier.STANDARD
        )
    }

    private suspend fun persistExtractedFact(sourceText: String, rawOutput: String, nowMs: Long) {
        val parsed = runCatching { Json.parseToJsonElement(rawOutput.trim()).jsonObject }.getOrNull()
        val key = parsed?.get("factKey")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "utterance_${nowMs}"
        val value = parsed?.get("factValue")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: rawOutput.take(300)
        val category = parsed?.get("category")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "MEMORY"

        memoryFactDao.insert(
            MemoryFact(
                utteranceId = null,
                factKey = key,
                factValue = value,
                category = category,
                confidence = 0.85f,
                sourceSummary = sourceText.take(160),
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        )
    }

    companion object {
        const val UNIQUE_RECORD_BATCH_WORK = "madhumangal_record_batch_flush"
        const val JOB_TYPE_RECORD_BATCH = "RECORD_BATCH_EXTRACT"
        const val JOB_TYPE_IDEA_TO_PROMPT = "IDEA_TO_PROMPT"
        const val JOB_TYPE_MEMORY_EXTRACT = "MEMORY_EXTRACT"
        const val STATUS_QUEUED = "QUEUED"
    }
}
