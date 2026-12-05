package com.madhumangal.plugins.telemetry

import android.content.Context
import com.madhumangal.core.pluginapi.MadhuPlugin
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Zero-default, 100% local opt-in telemetry plugin (DPDP Act 2023 aligned).
 * Never runs background network uploads; users inspect, share, or erase data manually.
 */
@Singleton
class OptInTelemetryPlugin internal constructor(
    private val preferenceStore: TelemetryPreferenceStore,
    private val buffer: LocalTelemetryBuffer,
    private val clock: () -> Long
) : MadhuPlugin {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        preferenceStore = SharedPrefsTelemetryPreferenceStore(context),
        buffer = LocalTelemetryBuffer(File(context.filesDir, TELEMETRY_DIR_NAME)),
        clock = { System.currentTimeMillis() }
    )

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Opt-In Local Telemetry"
    override val category: PluginCategory = PluginCategory.TELEMETRY

    private val _consentState = MutableStateFlow(preferenceStore.readConsent())
    val consentState: StateFlow<TelemetryConsentState> = _consentState.asStateFlow()

    private val _eventCount = MutableStateFlow(buffer.eventCount())
    val eventCount: StateFlow<Int> = _eventCount.asStateFlow()

    override suspend fun healthCheck(): PluginHealth {
        val current = preferenceStore.readConsent()
        _consentState.value = current
        return if (current.anyEnabled) {
            PluginHealth.Healthy
        } else {
            PluginHealth.Degraded(DISABLED_OPT_IN_REASON)
        }
    }

    fun setCrashDiagnosticsEnabled(enabled: Boolean) =
        updateConsent(_consentState.value.copy(crashDiagnosticsEnabled = enabled))

    fun setSttHealthEnabled(enabled: Boolean) =
        updateConsent(_consentState.value.copy(sttHealthEnabled = enabled))

    fun setCoarseUxCountsEnabled(enabled: Boolean) =
        updateConsent(_consentState.value.copy(coarseUxCountsEnabled = enabled))

    fun updateConsent(newState: TelemetryConsentState) {
        preferenceStore.writeConsent(newState)
        _consentState.value = newState
    }

    fun recordCrashDiagnostic(
        throwable: Throwable,
        appVersion: String,
        apiLevel: Int,
        cpuAbi: String,
        freeRamMb: Long,
        freeDiskMb: Long
    ): Boolean {
        val current = preferenceStore.readConsent()
        if (!current.crashDiagnosticsEnabled) return false
        val fields = mapOf(
            "exceptionClass" to throwable.javaClass.simpleName,
            "message" to TelemetryPiiScrubber.sanitizeText(throwable.message.orEmpty(), 240),
            "stackTrace" to TelemetryPiiScrubber.sanitizeStackTrace(throwable),
            "appVersion" to appVersion,
            "apiLevel" to apiLevel.toString(),
            "cpuAbi" to cpuAbi,
            "freeRamMb" to freeRamMb.coerceAtLeast(0L).toString(),
            "freeDiskMb" to freeDiskMb.coerceAtLeast(0L).toString()
        )
        return recordScrubbed(TelemetryCategory.CRASH_DIAGNOSTICS, "crash_diagnostic", fields)
    }

    fun recordSttHealth(
        oemModel: String,
        rmsEnergyBucket: String,
        speechRecognizerErrorCode: Int? = null,
        voskLatencyMs: Long? = null,
        modelDownloadSuccess: Boolean? = null,
        engineName: String = ""
    ): Boolean {
        val current = preferenceStore.readConsent()
        if (!current.sttHealthEnabled) return false
        val fields = buildMap {
            put("oemModel", oemModel)
            put("rmsEnergyBucket", rmsEnergyBucket)
            if (engineName.isNotBlank()) put("engineName", engineName)
            if (speechRecognizerErrorCode != null) put("speechRecognizerErrorCode", speechRecognizerErrorCode.toString())
            if (voskLatencyMs != null) put("voskLatencyMs", voskLatencyMs.coerceAtLeast(0L).toString())
            if (modelDownloadSuccess != null) put("modelDownloadSuccess", modelDownloadSuccess.toString())
        }
        return recordScrubbed(TelemetryCategory.STT_HEALTH, "stt_health", fields)
    }

    fun recordCoarseUxCount(
        metric: String,
        detail: String = "",
        count: Int = 1
    ): Boolean {
        val current = preferenceStore.readConsent()
        if (!current.coarseUxCountsEnabled) return false
        val nowMs = clock()
        val fields = buildMap {
            put("weekBucket", TelemetryPiiScrubber.isoWeekBucket(nowMs))
            put("metric", metric)
            put("count", count.coerceAtLeast(1).toString())
            if (detail.isNotBlank()) put("detail", detail)
        }
        return recordScrubbed(TelemetryCategory.COARSE_UX_COUNTS, "coarse_ux_count", fields)
    }

    fun exportInspectableJson(): String {
        val current = preferenceStore.readConsent()
        val session = if (current.anyEnabled) {
            TelemetryPiiScrubber.getOrRotateEphemeralId(preferenceStore, clock())
        } else {
            preferenceStore.readEphemeralId()
        }
        return buffer.exportInspectableJson(current, session)
    }

    fun eraseAll() {
        buffer.eraseAll()
        preferenceStore.clearEphemeralId()
        _eventCount.value = 0
    }

    private fun recordScrubbed(
        category: TelemetryCategory,
        eventType: String,
        fields: Map<String, String>
    ): Boolean {
        val nowMs = clock()
        val session = TelemetryPiiScrubber.getOrRotateEphemeralId(preferenceStore, nowMs)
        val count = buffer.appendEvent(
            TelemetryEventRecord(
                category = category,
                eventType = eventType,
                ephemeralId = session.id,
                timestampMs = nowMs,
                fields = fields
            )
        )
        _eventCount.value = count
        return true
    }

    companion object {
        const val PLUGIN_ID = "telemetry_optin"
        const val TELEMETRY_DIR_NAME = "telemetry"
        const val DISABLED_OPT_IN_REASON = "Disabled (Opt-In)"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TelemetryOptInModule {

    @Binds
    @IntoSet
    abstract fun bindOptInTelemetryPlugin(impl: OptInTelemetryPlugin): MadhuPlugin
}
