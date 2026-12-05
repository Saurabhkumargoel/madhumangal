package com.madhumangal.plugins.llm.lan

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.madhumangal.core.database.MemoryFact
import com.madhumangal.core.database.MemoryFactDao
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.pluginapi.llm.LlmMessage
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.PrivacyTier
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import org.json.JSONArray
import org.json.JSONObject

/** Hilt EntryPoint exposing Room DAOs and LanSpoolerLlmPlugin to WorkManager worker. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface LanSpoolerWorkerEntryPoint {
    fun pendingLlmJobDao(): PendingLlmJobDao
    fun memoryFactDao(): MemoryFactDao
    fun lanSpoolerLlmPlugin(): LanSpoolerLlmPlugin
}

/**
 * WorkManager worker flushing QUEUED LAN LLM jobs when unmetered Wi-Fi returns.
 * Persists extracted MemoryFacts into Room and retains failed jobs with retryCount increments.
 */
class LanSpoolerFlushWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            LanSpoolerWorkerEntryPoint::class.java
        )
        return flushQueuedJobs(
            pendingLlmJobDao = entryPoint.pendingLlmJobDao(),
            memoryFactDao = entryPoint.memoryFactDao(),
            lanPlugin = entryPoint.lanSpoolerLlmPlugin()
        )
    }

    internal companion object {
        suspend fun flushQueuedJobs(
            pendingLlmJobDao: PendingLlmJobDao,
            memoryFactDao: MemoryFactDao,
            lanPlugin: LanSpoolerLlmPlugin,
            nowMs: Long = System.currentTimeMillis()
        ): Result {
            val queued = (pendingLlmJobDao.getByStatus(LanSpoolerLlmPlugin.STATUS_QUEUED) +
                pendingLlmJobDao.getByStatus(PendingLlmJob.STATUS_PENDING))
                .distinctBy { it.id }

            if (queued.isEmpty()) return Result.success()

            var anyFailed = false
            for (job in queued) {
                pendingLlmJobDao.updateStatus(
                    id = job.id,
                    status = PendingLlmJob.STATUS_IN_PROGRESS,
                    lastError = null,
                    updatedAtMs = nowMs
                )

                val request = decodeRequest(job.payloadJson)
                val completion = lanPlugin.complete(request)
                if (completion.isSuccess) {
                    val responseText = completion.getOrThrow().text
                    persistFacts(job, responseText, memoryFactDao, nowMs)
                    pendingLlmJobDao.updateStatus(
                        id = job.id,
                        status = PendingLlmJob.STATUS_COMPLETED,
                        lastError = null,
                        updatedAtMs = nowMs
                    )
                } else {
                    anyFailed = true
                    val errorMsg = completion.exceptionOrNull()?.message ?: "LAN completion failed"
                    pendingLlmJobDao.incrementRetry(
                        id = job.id,
                        status = LanSpoolerLlmPlugin.STATUS_QUEUED,
                        lastError = errorMsg,
                        updatedAtMs = nowMs
                    )
                }
            }
            return if (anyFailed) Result.retry() else Result.success()
        }

        private fun decodeRequest(payloadJson: String): LlmRequest {
            val obj = runCatching { JSONObject(payloadJson) }.getOrNull()
            if (obj == null) {
                return LlmRequest(
                    messages = listOf(LlmMessage("user", payloadJson)),
                    modelId = ""
                )
            }
            val msgs = mutableListOf<LlmMessage>()
            val arr = obj.optJSONArray("messages")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val role = item.optString("role", "user")
                    val content = item.optString("content")
                    if (content.isNotBlank()) msgs.add(LlmMessage(role, content))
                }
            }
            if (msgs.isEmpty()) {
                val fallbackText = obj.optString("prompt")
                    .ifBlank { obj.optString("transcript") }
                    .ifBlank { obj.optString("text") }
                    .ifBlank { payloadJson }
                msgs.add(LlmMessage("user", fallbackText))
            }
            val tier = runCatching {
                PrivacyTier.valueOf(obj.optString("privacyTier", PrivacyTier.LAN_ONLY.name))
            }.getOrDefault(PrivacyTier.LAN_ONLY)

            return LlmRequest(
                messages = msgs,
                modelId = obj.optString("modelId"),
                systemPrompt = obj.optString("systemPrompt"),
                temperature = obj.optDouble("temperature", 0.2).toFloat(),
                maxTokens = obj.optInt("maxTokens", 1024),
                expectJson = obj.optBoolean("expectJson", false),
                privacyTier = tier
            )
        }

        private suspend fun persistFacts(
            job: PendingLlmJob,
            responseText: String,
            memoryFactDao: MemoryFactDao,
            nowMs: Long
        ) {
            val json = runCatching { JSONObject(responseText) }.getOrNull()
            val factsArray: JSONArray? = json?.optJSONArray("facts")
            if (factsArray != null && factsArray.length() > 0) {
                for (i in 0 until factsArray.length()) {
                    val item = factsArray.optJSONObject(i) ?: continue
                    val key = item.optString("factKey").ifBlank { job.jobType }
                    val value = item.optString("factValue").ifBlank { item.toString() }
                    memoryFactDao.insert(
                        MemoryFact(
                            factKey = key,
                            factValue = value,
                            category = item.optString("category", "lan_sync"),
                            confidence = item.optDouble("confidence", 0.9).toFloat(),
                            sourceSummary = "LAN spooler job ${job.id}",
                            createdAtMs = nowMs,
                            updatedAtMs = nowMs
                        )
                    )
                }
                return
            }

            val factKey = json?.optString("factKey")?.takeIf { it.isNotBlank() } ?: job.jobType
            val factValue = json?.optString("factValue")?.takeIf { it.isNotBlank() } ?: responseText
            memoryFactDao.insert(
                MemoryFact(
                    factKey = factKey,
                    factValue = factValue,
                    category = json?.optString("category")?.ifBlank { "lan_sync" } ?: "lan_sync",
                    confidence = 1.0f,
                    sourceSummary = "LAN spooler job ${job.id}",
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs
                )
            )
        }
    }
}
