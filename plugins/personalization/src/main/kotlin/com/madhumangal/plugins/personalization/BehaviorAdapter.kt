package com.madhumangal.plugins.personalization

import com.madhumangal.core.database.BehaviorSignal
import com.madhumangal.core.pluginapi.automation.AdaptationProposal
import com.madhumangal.core.pluginapi.automation.PersonalizationSettingsSnapshot
import kotlin.math.roundToInt

/** Result of computing bounded daily behavioral adaptations. */
data class BoundedTuningPlan(
    val nextSnapshot: PersonalizationSettingsSnapshot,
    val proposals: List<AdaptationProposal>
)

/**
 * Pure bounded tuning engine translating accumulated [BehaviorSignal] events into safe,
 * clamped preference deltas that are logged for 1-tap rollback.
 */
object BehaviorAdapter {

    const val SIGNAL_INTERRUPTION_DISMISSED = "INTERRUPTION_DISMISSED"
    const val SIGNAL_INTERRUPTION_ACCEPTED = "INTERRUPTION_ACCEPTED"
    const val SIGNAL_FALSE_WAKE = "FALSE_WAKE"
    const val SIGNAL_MISSED_WAKE = "MISSED_WAKE"
    const val SIGNAL_TTS_SPEED_PREF = "TTS_SPEED_PREF"
    const val SIGNAL_LANGUAGE_HI_RATIO = "LANGUAGE_HI_RATIO"
    const val SIGNAL_QUIET_HOUR_ACTIVE = "QUIET_HOUR_ACTIVE"

    fun computeBoundedAdaptations(
        current: PersonalizationSettingsSnapshot,
        signals: List<BehaviorSignal>
    ): BoundedTuningPlan {
        if (signals.isEmpty()) return BoundedTuningPlan(current, emptyList())

        val proposals = mutableListOf<AdaptationProposal>()
        var noiseGateDb = current.noiseGateDb.coerceIn(MIN_NOISE_GATE_DB, MAX_NOISE_GATE_DB)
        var confidenceFloor = current.conflictConfidenceFloor.coerceIn(MIN_CONFIDENCE, MAX_CONFIDENCE)
        var ttsSpeed = current.ttsSpeed.coerceIn(MIN_TTS_SPEED, MAX_TTS_SPEED)
        var preferredLanguage = if (current.preferredLanguage == "en-IN") "en-IN" else "hi-IN"
        var quietStart = current.quietHoursStartHour.coerceIn(20, 23)
        var quietEnd = current.quietHoursEndHour.coerceIn(5, 9)

        val dismissedCount = signals.count { it.signalType == SIGNAL_INTERRUPTION_DISMISSED }
        val acceptedCount = signals.count { it.signalType == SIGNAL_INTERRUPTION_ACCEPTED }
        if (dismissedCount >= 2 && dismissedCount > acceptedCount) {
            val nextFloor = (confidenceFloor + 0.03f).coerceIn(MIN_CONFIDENCE, MAX_CONFIDENCE)
            if (nextFloor != confidenceFloor) {
                proposals += AdaptationProposal(
                    parameterKey = "conflict_confidence_floor",
                    oldValue = "%.2f".format(confidenceFloor),
                    newValue = "%.2f".format(nextFloor),
                    rationale = "Raised interruption confidence floor after $dismissedCount dismissed interruptions"
                )
                confidenceFloor = nextFloor
            }
        } else if (acceptedCount >= 3 && dismissedCount == 0) {
            val nextFloor = (confidenceFloor - 0.02f).coerceIn(MIN_CONFIDENCE, MAX_CONFIDENCE)
            if (nextFloor != confidenceFloor) {
                proposals += AdaptationProposal(
                    parameterKey = "conflict_confidence_floor",
                    oldValue = "%.2f".format(confidenceFloor),
                    newValue = "%.2f".format(nextFloor),
                    rationale = "Relaxed interruption confidence floor after $acceptedCount accepted interruptions"
                )
                confidenceFloor = nextFloor
            }
        }

        val falseWakes = signals.count { it.signalType == SIGNAL_FALSE_WAKE }
        val missedWakes = signals.count { it.signalType == SIGNAL_MISSED_WAKE }
        if (falseWakes >= 2 && falseWakes > missedWakes) {
            val nextGate = (noiseGateDb + 2).coerceIn(MIN_NOISE_GATE_DB, MAX_NOISE_GATE_DB)
            if (nextGate != noiseGateDb) {
                proposals += AdaptationProposal(
                    parameterKey = "noise_gate_db",
                    oldValue = noiseGateDb.toString(),
                    newValue = nextGate.toString(),
                    rationale = "Tightened wake noise gate by +2 dB after $falseWakes false wakes"
                )
                noiseGateDb = nextGate
            }
        } else if (missedWakes >= 2 && falseWakes == 0) {
            val nextGate = (noiseGateDb - 2).coerceIn(MIN_NOISE_GATE_DB, MAX_NOISE_GATE_DB)
            if (nextGate != noiseGateDb) {
                proposals += AdaptationProposal(
                    parameterKey = "noise_gate_db",
                    oldValue = noiseGateDb.toString(),
                    newValue = nextGate.toString(),
                    rationale = "Increased wake sensitivity by -2 dB after $missedWakes missed wakes"
                )
                noiseGateDb = nextGate
            }
        }

        val ttsSignals = signals.filter { it.signalType == SIGNAL_TTS_SPEED_PREF }
        if (ttsSignals.isNotEmpty()) {
            val avg = ttsSignals.map { it.value }.average().toFloat()
            val rounded = (((avg.coerceIn(MIN_TTS_SPEED, MAX_TTS_SPEED)) * 20f).roundToInt() / 20f)
            if (rounded != ttsSpeed) {
                proposals += AdaptationProposal(
                    parameterKey = "tts_speed",
                    oldValue = "%.2f".format(ttsSpeed),
                    newValue = "%.2f".format(rounded),
                    rationale = "Aligned TTS playback rate to user preference (${ttsSignals.size} samples)"
                )
                ttsSpeed = rounded
            }
        }

        val langSignals = signals.filter { it.signalType == SIGNAL_LANGUAGE_HI_RATIO }
        if (langSignals.isNotEmpty()) {
            val avgHiRatio = langSignals.map { it.value }.average()
            val nextLang = if (avgHiRatio >= 0.45) "hi-IN" else "en-IN"
            if (nextLang != preferredLanguage) {
                proposals += AdaptationProposal(
                    parameterKey = "preferred_language",
                    oldValue = preferredLanguage,
                    newValue = nextLang,
                    rationale = "Adjusted primary spoken language profile from speech ratio"
                )
                preferredLanguage = nextLang
            }
        }

        val quietSignals = signals.filter { it.signalType == SIGNAL_QUIET_HOUR_ACTIVE }
        if (quietSignals.isNotEmpty()) {
            val candidateHour = quietSignals.first().value.toInt()
            if (candidateHour in 20..23 && candidateHour != quietStart) {
                proposals += AdaptationProposal(
                    parameterKey = "quiet_hours_start_hour",
                    oldValue = quietStart.toString(),
                    newValue = candidateHour.toString(),
                    rationale = "Learned quiet hours start boundary from observed evening quiet signals"
                )
                quietStart = candidateHour
            } else if (candidateHour in 5..9 && candidateHour != quietEnd) {
                proposals += AdaptationProposal(
                    parameterKey = "quiet_hours_end_hour",
                    oldValue = quietEnd.toString(),
                    newValue = candidateHour.toString(),
                    rationale = "Learned quiet hours end boundary from morning activity"
                )
                quietEnd = candidateHour
            }
        }

        val next = PersonalizationSettingsSnapshot(
            noiseGateDb = noiseGateDb,
            conflictConfidenceFloor = confidenceFloor,
            ttsSpeed = ttsSpeed,
            preferredLanguage = preferredLanguage,
            quietHoursStartHour = quietStart,
            quietHoursEndHour = quietEnd
        )
        return BoundedTuningPlan(next, proposals)
    }

    const val MIN_NOISE_GATE_DB = -35
    const val MAX_NOISE_GATE_DB = -10
    const val MIN_CONFIDENCE = 0.75f
    const val MAX_CONFIDENCE = 0.95f
    const val MIN_TTS_SPEED = 0.80f
    const val MAX_TTS_SPEED = 1.40f
}
