package com.madhumangal.plugins.mode

import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.mode.ModeDecision
import com.madhumangal.core.pluginapi.mode.ModeEvaluationContext
import com.madhumangal.core.pluginapi.mode.ModePolicy
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher
import javax.inject.Inject
import javax.inject.Singleton

/** Active autopilot policy: speaks live conflict alerts and direct replies unless in TTS grace/cooldown. */
@Singleton
class InterruptModePolicy @Inject constructor() : ModePolicy {
    override val pluginId: String = "mode_policy_interrupt"
    override val displayName: String = "Interrupt Mode Policy"
    override val category: PluginCategory = PluginCategory.MODE_POLICY
    override val mode: OperatingMode = OperatingMode.INTERRUPT

    override suspend fun healthCheck(): PluginHealth = PluginHealth.Healthy

    override suspend fun evaluate(context: ModeEvaluationContext): ModeDecision {
        if (isWithinEchoGrace(context)) {
            return ModeDecision.ExtractSilently(deferToBatchWindow = false)
        }
        val topicKey = context.conflictTopicKey
        val lastInterruptedMs = context.lastTopicInterruptedMs
        val cooldownActive = topicKey != null &&
            lastInterruptedMs != null &&
            (context.timestampMs - lastInterruptedMs) < COOLDOWN_MS

        if (topicKey != null && context.conflictConfidence >= MIN_CONFLICT_CONFIDENCE && !cooldownActive) {
            return ModeDecision.InterruptLive(topicKey = topicKey, confidence = context.conflictConfidence)
        }
        val wake = DynamicWakeWordMatcher.matchWakeWord(
            transcript = context.utteranceText,
            botName = context.botDisplayName,
            aliases = context.wakeAliases
        )
        if (wake != null || context.hasExplicitTriggerMatch) {
            return ModeDecision.SpeakReply(
                reason = if (wake != null) "wake:${wake.matchedToken}" else "registered_trigger"
            )
        }
        return ModeDecision.ExtractSilently(deferToBatchWindow = false)
    }

    private fun isWithinEchoGrace(context: ModeEvaluationContext): Boolean {
        if (context.isTtsSpeaking) return true
        return context.lastTtsEndedMs > 0L && (context.timestampMs - context.lastTtsEndedMs) < GRACE_MS
    }

    companion object {
        const val MIN_CONFLICT_CONFIDENCE = 0.80f
        const val COOLDOWN_MS = 600_000L
        const val GRACE_MS = 1200L
    }
}

/** Reactive assistant policy: 100% background intelligence silently; speaks ONLY on wake or allowed trigger. */
@Singleton
class ReplyModePolicy @Inject constructor() : ModePolicy {
    override val pluginId: String = "mode_policy_reply"
    override val displayName: String = "Reply Mode Policy"
    override val category: PluginCategory = PluginCategory.MODE_POLICY
    override val mode: OperatingMode = OperatingMode.REPLY

    override suspend fun healthCheck(): PluginHealth = PluginHealth.Healthy

    override suspend fun evaluate(context: ModeEvaluationContext): ModeDecision {
        if (context.isTtsSpeaking ||
            (context.lastTtsEndedMs > 0L && (context.timestampMs - context.lastTtsEndedMs) < InterruptModePolicy.GRACE_MS)
        ) {
            return ModeDecision.ExtractSilently(deferToBatchWindow = false)
        }
        val wake = DynamicWakeWordMatcher.matchWakeWord(
            transcript = context.utteranceText,
            botName = context.botDisplayName,
            aliases = context.wakeAliases
        )
        return if (wake != null || context.hasExplicitTriggerMatch) {
            ModeDecision.SpeakReply(
                reason = if (wake != null) "wake:${wake.matchedToken}" else "explicit_trigger"
            )
        } else {
            ModeDecision.ExtractSilently(deferToBatchWindow = false)
        }
    }
}

/** Low-power capture policy: archives and defers heavy LLM work to Wi-Fi + charging batch windows. */
@Singleton
class RecordModePolicy @Inject constructor() : ModePolicy {
    override val pluginId: String = "mode_policy_record"
    override val displayName: String = "Record Mode Policy"
    override val category: PluginCategory = PluginCategory.MODE_POLICY
    override val mode: OperatingMode = OperatingMode.RECORD

    override suspend fun healthCheck(): PluginHealth = PluginHealth.Healthy

    override suspend fun evaluate(context: ModeEvaluationContext): ModeDecision {
        return ModeDecision.ExtractSilently(deferToBatchWindow = true)
    }
}
