package com.madhumangal.core.pluginapi.automation

import com.madhumangal.core.pluginapi.MadhuPlugin
import kotlinx.coroutines.flow.Flow

data class ActionRequest(
    val actionType: String,
    val payloadJson: String,
    val sourceUtteranceId: Long? = null,
    val requiresConfirmation: Boolean = false
)

sealed interface ActionResult {
    data class Executed(val externalRefId: String?, val summary: String) : ActionResult
    data class NeedsConfirmation(val promptText: String) : ActionResult
    data class Failed(val reason: String) : ActionResult
}

/** Contract for calendar, alarm, reminder, or custom action plugins. */
interface ActionExecutorPlugin : MadhuPlugin {
    val supportedActionTypes: Set<String>
    suspend fun execute(request: ActionRequest): ActionResult
}

/** Calendar event returned by conflict queries for proactive interruption decisions. */
data class CalendarConflictEvent(
    val eventId: Long,
    val title: String,
    val startMs: Long,
    val endMs: Long
)

/** Contract allowing interruption policies to query calendar overlaps without module coupling. */
interface CalendarConflictProvider : MadhuPlugin {
    suspend fun queryConflicts(startMs: Long, endMs: Long): Result<List<CalendarConflictEvent>>
}

enum class TriggerType {
    SCHEDULE,
    GEOFENCE,
    CALENDAR_CONFLICT,
    KEYWORD
}

data class TriggerSpec(
    val triggerId: String,
    val type: TriggerType,
    val conditionJson: String,
    val actionPayloadJson: String,
    val enabled: Boolean = true
)

data class TriggerFiredEvent(
    val triggerId: String,
    val firedAtMs: Long,
    val contextJson: String
)

/** Contract for schedule, geofence, and contextual proactive triggers. */
interface ContextTriggerPlugin : MadhuPlugin {
    val supportedTypes: Set<TriggerType>
    suspend fun register(spec: TriggerSpec): Result<Unit>
    suspend fun unregister(triggerId: String): Result<Unit>
    fun firedEvents(): Flow<TriggerFiredEvent>
}

data class SignalSample(
    val signalType: String,
    val value: Double,
    val metadataJson: String,
    val timestampMs: Long
)

data class AdaptationProposal(
    val parameterKey: String,
    val oldValue: String,
    val newValue: String,
    val rationale: String
)

/** Contract for Personalised Mode daily bounded tuning and full rollback. */
interface PersonalizerPlugin : MadhuPlugin {
    suspend fun recordSignal(signal: SignalSample)
    suspend fun runDailyTuning(nowMs: Long): List<AdaptationProposal>
    suspend fun revertAll(): Result<Unit>
}
