package com.madhumangal.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.madhumangal.core.pluginapi.automation.PersonalizationSettingsSnapshot
import kotlinx.coroutines.flow.first

/**
 * Encapsulates bounded Personalised Mode snapshot reads, first-adaptation baseline capture,
 * and atomic rollback in DataStore Preferences.
 */
internal object PersonalizationSnapshotDataStore {

    suspend fun readSnapshot(dataStore: DataStore<Preferences>): PersonalizationSettingsSnapshot {
        val prefs = dataStore.data.first()
        return PersonalizationSettingsSnapshot(
            noiseGateDb = (prefs[PreferencesKeys.BOT_INTERRUPTION_NOISE_GATE_DB] ?: -20)
                .coerceIn(-35, -10),
            conflictConfidenceFloor = (prefs[PreferencesKeys.CONFLICT_CONFIDENCE_FLOOR] ?: 0.80f)
                .coerceIn(0.75f, 0.95f),
            ttsSpeed = (prefs[PreferencesKeys.TTS_SPEED] ?: 1.0f).coerceIn(0.80f, 1.40f),
            preferredLanguage = normalizeLanguage(prefs[PreferencesKeys.SELECTED_LANGUAGE]),
            quietHoursStartHour = (prefs[PreferencesKeys.QUIET_HOURS_START_HOUR] ?: 23)
                .coerceIn(20, 23),
            quietHoursEndHour = (prefs[PreferencesKeys.QUIET_HOURS_END_HOUR] ?: 7)
                .coerceIn(5, 9)
        )
    }

    suspend fun applyAdaptedSnapshot(
        dataStore: DataStore<Preferences>,
        snapshot: PersonalizationSettingsSnapshot
    ) {
        val clamped = clamp(snapshot)
        dataStore.edit { prefs ->
            captureBaselineIfNeeded(prefs)
            prefs[PreferencesKeys.BOT_INTERRUPTION_NOISE_GATE_DB] = clamped.noiseGateDb
            prefs[PreferencesKeys.CONFLICT_CONFIDENCE_FLOOR] = clamped.conflictConfidenceFloor
            prefs[PreferencesKeys.TTS_SPEED] = clamped.ttsSpeed
            prefs[PreferencesKeys.SELECTED_LANGUAGE] = clamped.preferredLanguage
            prefs[PreferencesKeys.QUIET_HOURS_START_HOUR] = clamped.quietHoursStartHour
            prefs[PreferencesKeys.QUIET_HOURS_END_HOUR] = clamped.quietHoursEndHour
        }
    }

    suspend fun resetToBaseline(
        dataStore: DataStore<Preferences>
    ): PersonalizationSettingsSnapshot {
        var restored = PersonalizationSettingsSnapshot()
        dataStore.edit { prefs ->
            val hasBaseline = prefs[PreferencesKeys.HAS_PERSONALIZATION_BASELINE] == true
            restored = if (hasBaseline) {
                clamp(
                    PersonalizationSettingsSnapshot(
                        noiseGateDb = prefs[PreferencesKeys.BASELINE_NOISE_GATE_DB] ?: -20,
                        conflictConfidenceFloor = prefs[PreferencesKeys.BASELINE_CONFLICT_CONFIDENCE_FLOOR] ?: 0.80f,
                        ttsSpeed = prefs[PreferencesKeys.BASELINE_TTS_SPEED] ?: 1.0f,
                        preferredLanguage = normalizeLanguage(prefs[PreferencesKeys.BASELINE_PREFERRED_LANGUAGE]),
                        quietHoursStartHour = prefs[PreferencesKeys.BASELINE_QUIET_HOURS_START_HOUR] ?: 23,
                        quietHoursEndHour = prefs[PreferencesKeys.BASELINE_QUIET_HOURS_END_HOUR] ?: 7
                    )
                )
            } else {
                PersonalizationSettingsSnapshot()
            }

            prefs[PreferencesKeys.BOT_INTERRUPTION_NOISE_GATE_DB] = restored.noiseGateDb
            prefs[PreferencesKeys.CONFLICT_CONFIDENCE_FLOOR] = restored.conflictConfidenceFloor
            prefs[PreferencesKeys.TTS_SPEED] = restored.ttsSpeed
            prefs[PreferencesKeys.SELECTED_LANGUAGE] = restored.preferredLanguage
            prefs[PreferencesKeys.QUIET_HOURS_START_HOUR] = restored.quietHoursStartHour
            prefs[PreferencesKeys.QUIET_HOURS_END_HOUR] = restored.quietHoursEndHour

            prefs.remove(PreferencesKeys.HAS_PERSONALIZATION_BASELINE)
            prefs.remove(PreferencesKeys.BASELINE_NOISE_GATE_DB)
            prefs.remove(PreferencesKeys.BASELINE_CONFLICT_CONFIDENCE_FLOOR)
            prefs.remove(PreferencesKeys.BASELINE_TTS_SPEED)
            prefs.remove(PreferencesKeys.BASELINE_PREFERRED_LANGUAGE)
            prefs.remove(PreferencesKeys.BASELINE_QUIET_HOURS_START_HOUR)
            prefs.remove(PreferencesKeys.BASELINE_QUIET_HOURS_END_HOUR)
        }
        return restored
    }

    private fun captureBaselineIfNeeded(prefs: MutablePreferences) {
        if (prefs[PreferencesKeys.HAS_PERSONALIZATION_BASELINE] == true) return
        prefs[PreferencesKeys.BASELINE_NOISE_GATE_DB] =
            (prefs[PreferencesKeys.BOT_INTERRUPTION_NOISE_GATE_DB] ?: -20).coerceIn(-35, -10)
        prefs[PreferencesKeys.BASELINE_CONFLICT_CONFIDENCE_FLOOR] =
            (prefs[PreferencesKeys.CONFLICT_CONFIDENCE_FLOOR] ?: 0.80f).coerceIn(0.75f, 0.95f)
        prefs[PreferencesKeys.BASELINE_TTS_SPEED] =
            (prefs[PreferencesKeys.TTS_SPEED] ?: 1.0f).coerceIn(0.80f, 1.40f)
        prefs[PreferencesKeys.BASELINE_PREFERRED_LANGUAGE] =
            normalizeLanguage(prefs[PreferencesKeys.SELECTED_LANGUAGE])
        prefs[PreferencesKeys.BASELINE_QUIET_HOURS_START_HOUR] =
            (prefs[PreferencesKeys.QUIET_HOURS_START_HOUR] ?: 23).coerceIn(20, 23)
        prefs[PreferencesKeys.BASELINE_QUIET_HOURS_END_HOUR] =
            (prefs[PreferencesKeys.QUIET_HOURS_END_HOUR] ?: 7).coerceIn(5, 9)
        prefs[PreferencesKeys.HAS_PERSONALIZATION_BASELINE] = true
    }

    private fun clamp(snapshot: PersonalizationSettingsSnapshot): PersonalizationSettingsSnapshot =
        PersonalizationSettingsSnapshot(
            noiseGateDb = snapshot.noiseGateDb.coerceIn(-35, -10),
            conflictConfidenceFloor = snapshot.conflictConfidenceFloor.coerceIn(0.75f, 0.95f),
            ttsSpeed = snapshot.ttsSpeed.coerceIn(0.80f, 1.40f),
            preferredLanguage = normalizeLanguage(snapshot.preferredLanguage),
            quietHoursStartHour = snapshot.quietHoursStartHour.coerceIn(20, 23),
            quietHoursEndHour = snapshot.quietHoursEndHour.coerceIn(5, 9)
        )

    private fun normalizeLanguage(raw: String?): String =
        if (raw == "en-IN") "en-IN" else "hi-IN"
}
