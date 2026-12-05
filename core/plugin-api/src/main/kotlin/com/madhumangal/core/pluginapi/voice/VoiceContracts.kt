package com.madhumangal.core.pluginapi.voice

import com.madhumangal.core.pluginapi.MadhuPlugin

/** Runtime voice & STT configuration supplied dynamically from user preferences. */
interface VoiceRuntimeConfigProvider {
    suspend fun currentBotName(): String
    suspend fun currentWakeAliases(): Set<String>
    suspend fun currentNoiseGateDb(): Int
    suspend fun currentModelsDirectoryPath(): String
    suspend fun selectedSttPluginId(): String
    suspend fun selectedLanguageTag(): String
}

/** Input frame evaluated by VoiceInterrupterPlugin to decide wake/follow-up/dismiss actions. */
data class VoiceEvaluationInput(
    val transcript: String,
    val timestampMs: Long,
    val inputDb: Int,
    val isTtsSpeaking: Boolean,
    val lastTtsEndedMs: Long
)

/** Outcome from evaluating an incoming transcript against dynamic wake rules and follow-up state. */
sealed interface VoiceEvaluationResult {
    data object Ignored : VoiceEvaluationResult
    data class Dismissed(val matchedPhrase: String) : VoiceEvaluationResult
    data class AcceptedQuery(
        val queryText: String,
        val triggeredByWakeWord: Boolean,
        val matchedWakeToken: String? = null,
        val speakerRenamedTo: String? = null
    ) : VoiceEvaluationResult
}

/** Contract for dynamic wake-word, conversational follow-up window, and anti-echo gating. */
interface VoiceInterrupterPlugin : MadhuPlugin {
    val isFollowUpWindowActive: Boolean
    val remainingWindowSeconds: Int
    suspend fun evaluateUtterance(input: VoiceEvaluationInput): VoiceEvaluationResult
    fun onTtsStarted(nowMs: Long)
    fun onTtsCompleted(nowMs: Long)
    fun tickFollowUpWindow(nowMs: Long, elapsedStepSeconds: Int = 1): Int
    fun resetWindow()
}
