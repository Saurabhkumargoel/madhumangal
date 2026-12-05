package com.madhumangal.ui.viewmodel

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.kernel.PluginHealthEntry
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.di.AppPluginEntryPoint
import com.madhumangal.plugins.llm.lan.LanEndpointValidator
import com.madhumangal.plugins.llm.lan.LanSpoolerFlushWorker
import com.madhumangal.plugins.llm.lan.LanSpoolerLlmPlugin
import com.madhumangal.plugins.action.botbridge.BotBridgeActionPlugin
import com.madhumangal.plugins.mode.ModeEngineEntryPoint
import com.madhumangal.plugins.telemetry.OptInTelemetryPlugin
import com.madhumangal.plugins.telemetry.TelemetryConsentState
import com.madhumangal.util.AppLogger
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class MainViewModelPluginDelegate(
    private val app: MadhumangalApplication,
    private val scope: CoroutineScope,
    private val prefsRepo: PreferencesRepository,
    private val pendingLlmJobDao: PendingLlmJobDao
) {
    private val _pluginHealthEntries = MutableStateFlow<List<PluginHealthEntry>>(emptyList())
    val pluginHealthEntries: StateFlow<List<PluginHealthEntry>> = _pluginHealthEntries.asStateFlow()

    private val _isCheckingPlugins = MutableStateFlow(false)
    val isCheckingPlugins: StateFlow<Boolean> = _isCheckingPlugins.asStateFlow()

    private val _pendingLanJobs = MutableStateFlow<List<PendingLlmJob>>(emptyList())
    val pendingLanJobs: StateFlow<List<PendingLlmJob>> = _pendingLanJobs.asStateFlow()

    private val _isFlushingLanJobs = MutableStateFlow(false)
    val isFlushingLanJobs: StateFlow<Boolean> = _isFlushingLanJobs.asStateFlow()

    private val _botBridgeStatus = MutableStateFlow("Disabled (Opt-In)")
    val botBridgeStatus: StateFlow<String> = _botBridgeStatus.asStateFlow()

    private val _learnedBotCommandCount = MutableStateFlow(0)
    val learnedBotCommandCount: StateFlow<Int> = _learnedBotCommandCount.asStateFlow()

    private val telemetryPlugin: OptInTelemetryPlugin? by lazy {
        runCatching {
            app.pluginRegistry.findById(OptInTelemetryPlugin.PLUGIN_ID) as? OptInTelemetryPlugin
        }.getOrNull()
    }
    val telemetryConsentState: StateFlow<TelemetryConsentState>
        get() = telemetryPlugin?.consentState ?: fallbackTelemetryConsent
    val telemetryEventCount: StateFlow<Int>
        get() = telemetryPlugin?.eventCount ?: fallbackTelemetryCount

    private val fallbackTelemetryConsent = MutableStateFlow(TelemetryConsentState())
    private val fallbackTelemetryCount = MutableStateFlow(0)

    init {
        scope.launch(Dispatchers.IO) {
            pendingLlmJobDao.getPendingCountFlow().collect {
                loadPendingLanJobsInternal()
            }
        }
    }

    fun refreshPluginHealth() {
        scope.launch(Dispatchers.IO) {
            _isCheckingPlugins.value = true
            runCatching {
                _pluginHealthEntries.value = app.pluginRegistry.healthReport()
            }.onFailure { err ->
                AppLogger.w("PLUGIN", "Plugin health report failed: ${err.message}")
            }
            _isCheckingPlugins.value = false
        }
    }

    fun togglePluginEnabled(pluginId: String, enabled: Boolean) {
        scope.launch(Dispatchers.IO) {
            prefsRepo.togglePluginEnabled(pluginId, enabled)
            telemetryPlugin?.recordCoarseUxCount("plugin_toggled", detail = "$pluginId:$enabled")
            if (pluginId == BotBridgeActionPlugin.PLUGIN_ID) {
                refreshBotBridgeStatusInternal()
            }
        }
    }

    fun refreshBotBridgeStatus() {
        scope.launch(Dispatchers.IO) {
            refreshBotBridgeStatusInternal()
        }
    }

    fun syncBotCommands(onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        scope.launch(Dispatchers.IO) {
            val plugin = app.pluginRegistry.findById(BotBridgeActionPlugin.PLUGIN_ID) as? BotBridgeActionPlugin
            if (plugin == null) {
                withContext(Dispatchers.Main) { onComplete(false, "Bot Command plugin unavailable") }
                return@launch
            }
            val res = plugin.syncCommandsFromLan()
            refreshBotBridgeStatusInternal()
            withContext(Dispatchers.Main) {
                if (res.isSuccess) {
                    val count = res.getOrDefault(emptyList()).size
                    onComplete(true, "Synced $count command(s) from PC Bridge")
                } else {
                    onComplete(false, res.exceptionOrNull()?.message ?: "PC Bridge unreachable")
                }
            }
        }
    }

    private suspend fun refreshBotBridgeStatusInternal() {
        val plugin = app.pluginRegistry.findById(BotBridgeActionPlugin.PLUGIN_ID) as? BotBridgeActionPlugin
        if (plugin == null) {
            _botBridgeStatus.value = "Unavailable"
            _learnedBotCommandCount.value = 0
            return
        }
        _learnedBotCommandCount.value = plugin.cachedCommands().size
        _botBridgeStatus.value = when (val health = runCatching { plugin.healthCheck() }.getOrNull()) {
            PluginHealth.Healthy -> "Connected"
            is PluginHealth.Degraded -> health.reason
            is PluginHealth.Unavailable -> health.reason
            null -> "Unavailable"
        }
    }

    fun updateTelemetryCrashEnabled(enabled: Boolean) {
        telemetryPlugin?.setCrashDiagnosticsEnabled(enabled)
        refreshPluginHealth()
    }

    fun updateTelemetrySttHealthEnabled(enabled: Boolean) {
        telemetryPlugin?.setSttHealthEnabled(enabled)
        refreshPluginHealth()
    }

    fun updateTelemetryCoarseUxEnabled(enabled: Boolean) {
        telemetryPlugin?.setCoarseUxCountsEnabled(enabled)
        refreshPluginHealth()
    }

    fun exportTelemetryJson(): String =
        telemetryPlugin?.exportInspectableJson() ?: "{\"consent\":{\"crashDiagnosticsEnabled\":false,\"sttHealthEnabled\":false,\"coarseUxCountsEnabled\":false},\"eventCount\":0,\"events\":[]}"

    fun eraseLocalTelemetry() {
        telemetryPlugin?.eraseAll()
        refreshPluginHealth()
    }

    fun recordTelemetryUxCount(metric: String, detail: String = "") {
        telemetryPlugin?.recordCoarseUxCount(metric = metric, detail = detail)
    }

    fun refreshPendingLanJobs() {
        scope.launch(Dispatchers.IO) {
            loadPendingLanJobsInternal()
        }
    }

    fun flushPendingLanJobs(onComplete: (Int, String) -> Unit = { _, _ -> }) {
        if (_isFlushingLanJobs.value) return
        scope.launch(Dispatchers.IO) {
            _isFlushingLanJobs.value = true
            try {
                val batchCompleted = runCatching {
                    val entry = EntryPointAccessors.fromApplication(
                        app.applicationContext,
                        ModeEngineEntryPoint::class.java
                    )
                    entry.backgroundDispatcher().processRecordBatchNow()
                }.getOrDefault(0)

                val remainingQueued = (pendingLlmJobDao.getByStatus(PendingLlmJob.STATUS_PENDING) +
                    pendingLlmJobDao.getByStatus(STATUS_QUEUED))
                    .distinctBy { it.id }

                if (remainingQueued.isNotEmpty()) {
                    val req = OneTimeWorkRequestBuilder<LanSpoolerFlushWorker>().build()
                    WorkManager.getInstance(app.applicationContext)
                        .enqueueUniqueWork(UNIQUE_IMMEDIATE_LAN_FLUSH, ExistingWorkPolicy.REPLACE, req)
                }

                loadPendingLanJobsInternal()
                val msg = when {
                    batchCompleted > 0 -> "Flushed $batchCompleted job(s)"
                    remainingQueued.isNotEmpty() -> "LAN flush triggered for ${remainingQueued.size} queued job(s)"
                    else -> "No queued jobs to flush"
                }
                withContext(Dispatchers.Main) { onComplete(batchCompleted, msg) }
            } catch (e: Exception) {
                AppLogger.w("LAN_QUEUE", "Flush failed: ${e.message}")
                withContext(Dispatchers.Main) { onComplete(0, e.message ?: "Flush failed") }
            } finally {
                _isFlushingLanJobs.value = false
            }
        }
    }

    fun deletePendingLanJob(jobId: String) {
        scope.launch(Dispatchers.IO) {
            runCatching { pendingLlmJobDao.deleteById(jobId) }
            loadPendingLanJobsInternal()
        }
    }

    fun renameSpeaker(speakerId: Long, newLabel: String) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val ops = EntryPointAccessors.fromApplication(
                    app.applicationContext,
                    AppPluginEntryPoint::class.java
                ).speakerIdentityOperations()
                ops.renameSpeaker(speakerId, newLabel)
            }.onFailure { err ->
                AppLogger.w("SPEAKER", "Rename speaker $speakerId failed: ${err.message}")
            }
        }
    }

    fun mergeSpeakers(sourceId: Long, targetId: Long) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val ops = EntryPointAccessors.fromApplication(
                    app.applicationContext,
                    AppPluginEntryPoint::class.java
                ).speakerIdentityOperations()
                ops.mergeSpeakers(sourceId, targetId)
            }.onFailure { err ->
                AppLogger.w("SPEAKER", "Merge speaker $sourceId -> $targetId failed: ${err.message}")
            }
        }
    }

    fun resetPersonalizedAdaptations(onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val plugins = app.pluginRegistry.personalizerPlugins()
                if (plugins.isEmpty()) error("Personalizer plugin not registered")
                plugins.forEach { it.revertAll().getOrThrow() }
            }
            refreshPluginHealth()
            withContext(Dispatchers.Main) {
                if (result.isSuccess) {
                    onComplete(true, "Personalised Mode adaptations reverted to baseline")
                } else {
                    onComplete(false, result.exceptionOrNull()?.message ?: "Reset failed")
                }
            }
        }
    }

    fun testLanHealth(url: String, token: String, onResult: (Boolean, String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val validated = LanEndpointValidator.validate(url)
            if (validated.isFailure) {
                val err = validated.exceptionOrNull()?.message ?: "Invalid LAN endpoint URL"
                withContext(Dispatchers.Main) { onResult(false, err) }
                return@launch
            }
            prefsRepo.updateLanEndpointUrl(validated.getOrThrow())
            prefsRepo.updateLanAuthToken(token)
            val plugin = app.pluginRegistry.findById(LanSpoolerLlmPlugin.PLUGIN_ID) as? LanSpoolerLlmPlugin
            val health = runCatching { plugin?.healthCheck() }.getOrNull()
            refreshPluginHealth()
            withContext(Dispatchers.Main) {
                when (health) {
                    PluginHealth.Healthy -> onResult(true, "LAN PC reachable (/health OK)")
                    is PluginHealth.Degraded -> onResult(false, health.reason)
                    is PluginHealth.Unavailable -> onResult(false, health.reason)
                    null -> onResult(false, "LAN plugin unavailable")
                }
            }
        }
    }

    private suspend fun loadPendingLanJobsInternal() {
        val statuses = listOf(
            PendingLlmJob.STATUS_PENDING,
            STATUS_QUEUED,
            PendingLlmJob.STATUS_IN_PROGRESS,
            PendingLlmJob.STATUS_FAILED,
            PendingLlmJob.STATUS_COMPLETED
        )
        val merged = statuses
            .flatMap { status -> runCatching { pendingLlmJobDao.getByStatus(status) }.getOrDefault(emptyList()) }
            .distinctBy { it.id }
            .sortedByDescending { it.updatedAtMs }
        _pendingLanJobs.value = merged
    }

    private companion object {
        const val STATUS_QUEUED = "QUEUED"
        const val UNIQUE_IMMEDIATE_LAN_FLUSH = "madhumangal_lan_flush_now"
    }
}
