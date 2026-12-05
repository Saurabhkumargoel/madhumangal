package com.madhumangal.core.pluginapi.mode

import com.madhumangal.core.pluginapi.MadhuPlugin

/** Three mutually exclusive primary operating modes of Madhumangal v2.0. */
enum class OperatingMode {
    INTERRUPT,
    REPLY,
    RECORD
}

/** Explicitly user-registered reminder or category trigger allowed to notify in REPLY mode. */
data class RegisteredReminderTrigger(
    val id: String,
    val keywordOrCategory: String,
    val isInterruptAllowed: Boolean = false
)

/** Live operating mode and personalization configuration read without restarting services. */
interface ModeRuntimeConfigProvider {
    suspend fun currentOperatingMode(): OperatingMode
    suspend fun isPersonalizedModeEnabled(): Boolean
    suspend fun registeredReminderTriggers(): List<RegisteredReminderTrigger>
    suspend fun interruptionConfidenceThreshold(): Float = 0.80f
    suspend fun interruptionCooldownMs(): Long = 600_000L
}

data class ModeEvaluationContext(
    val utteranceText: String,
    val speakerLabel: String,
    val timestampMs: Long,
    val botDisplayName: String,
    val wakeAliases: Set<String>,
    val isTtsSpeaking: Boolean,
    val lastTtsEndedMs: Long,
    val conflictConfidence: Float = 0f,
    val conflictTopicKey: String? = null,
    val lastTopicInterruptedMs: Long? = null,
    val hasExplicitTriggerMatch: Boolean = false
)

sealed interface ModeDecision {
    data object RecordOnly : ModeDecision
    data class ExtractSilently(val deferToBatchWindow: Boolean) : ModeDecision
    data class SpeakReply(val reason: String, val openFollowUpWindowMs: Long = 15_000L) : ModeDecision
    data class InterruptLive(val topicKey: String, val confidence: Float) : ModeDecision
}

/** Contract implemented per operating mode to keep interruption logic decoupled from core. */
interface ModePolicy : MadhuPlugin {
    val mode: OperatingMode
    suspend fun evaluate(context: ModeEvaluationContext): ModeDecision
}
