package com.madhumangal.plugins.telemetry

import android.content.Context
import android.content.SharedPreferences

/**
 * Independent opt-in consent toggles for local, zero-tracker diagnostics.
 * Every toggle defaults strictly to `false` (DPDP Act 2023 aligned).
 */
data class TelemetryConsentState(
    val crashDiagnosticsEnabled: Boolean = false,
    val sttHealthEnabled: Boolean = false,
    val coarseUxCountsEnabled: Boolean = false
) {
    val anyEnabled: Boolean
        get() = crashDiagnosticsEnabled || sttHealthEnabled || coarseUxCountsEnabled

    fun isEnabledFor(category: TelemetryCategory): Boolean = when (category) {
        TelemetryCategory.CRASH_DIAGNOSTICS -> crashDiagnosticsEnabled
        TelemetryCategory.STT_HEALTH -> sttHealthEnabled
        TelemetryCategory.COARSE_UX_COUNTS -> coarseUxCountsEnabled
    }
}

enum class TelemetryCategory(val wireName: String) {
    CRASH_DIAGNOSTICS("crash_diagnostics"),
    STT_HEALTH("stt_health"),
    COARSE_UX_COUNTS("coarse_ux_counts")
}

data class EphemeralSessionId(
    val id: String,
    val expiresAtMs: Long
)

/** Persistence abstraction for consent booleans and 7-day rotating ephemeral UUID. */
interface TelemetryPreferenceStore {
    fun readConsent(): TelemetryConsentState
    fun writeConsent(state: TelemetryConsentState)
    fun readEphemeralId(): EphemeralSessionId?
    fun writeEphemeralId(sessionId: EphemeralSessionId)
    fun clearEphemeralId()
}

/** App-private SharedPreferences store; never reads Android ID, IMEI, or account identifiers. */
class SharedPrefsTelemetryPreferenceStore(
    context: Context
) : TelemetryPreferenceStore {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun readConsent(): TelemetryConsentState = TelemetryConsentState(
        crashDiagnosticsEnabled = prefs.getBoolean(KEY_CRASH_ENABLED, false),
        sttHealthEnabled = prefs.getBoolean(KEY_STT_HEALTH_ENABLED, false),
        coarseUxCountsEnabled = prefs.getBoolean(KEY_COARSE_UX_ENABLED, false)
    )

    override fun writeConsent(state: TelemetryConsentState) {
        prefs.edit()
            .putBoolean(KEY_CRASH_ENABLED, state.crashDiagnosticsEnabled)
            .putBoolean(KEY_STT_HEALTH_ENABLED, state.sttHealthEnabled)
            .putBoolean(KEY_COARSE_UX_ENABLED, state.coarseUxCountsEnabled)
            .apply()
    }

    override fun readEphemeralId(): EphemeralSessionId? {
        val id = prefs.getString(KEY_EPHEMERAL_UUID, null)?.takeIf { it.isNotBlank() } ?: return null
        val expiresAt = prefs.getLong(KEY_EPHEMERAL_EXPIRES_AT_MS, 0L)
        if (expiresAt <= 0L) return null
        return EphemeralSessionId(id = id, expiresAtMs = expiresAt)
    }

    override fun writeEphemeralId(sessionId: EphemeralSessionId) {
        prefs.edit()
            .putString(KEY_EPHEMERAL_UUID, sessionId.id)
            .putLong(KEY_EPHEMERAL_EXPIRES_AT_MS, sessionId.expiresAtMs)
            .apply()
    }

    override fun clearEphemeralId() {
        prefs.edit()
            .remove(KEY_EPHEMERAL_UUID)
            .remove(KEY_EPHEMERAL_EXPIRES_AT_MS)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "madhumangal_telemetry_optin"
        private const val KEY_CRASH_ENABLED = "crash_diagnostics_enabled"
        private const val KEY_STT_HEALTH_ENABLED = "stt_health_enabled"
        private const val KEY_COARSE_UX_ENABLED = "coarse_ux_counts_enabled"
        private const val KEY_EPHEMERAL_UUID = "ephemeral_uuid"
        private const val KEY_EPHEMERAL_EXPIRES_AT_MS = "ephemeral_uuid_expires_at_ms"
    }
}
