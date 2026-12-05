package com.madhumangal.plugins.mode

import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.events.EventBus
import com.madhumangal.core.pluginapi.events.MadhuEvent
import com.madhumangal.core.pluginapi.mode.ModeDecision
import com.madhumangal.core.pluginapi.mode.ModeEvaluationContext
import com.madhumangal.core.pluginapi.mode.ModeRuntimeConfigProvider
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.core.pluginapi.mode.RegisteredReminderTrigger
import com.madhumangal.core.pluginapi.voice.VoiceEvaluationInput
import com.madhumangal.core.pluginapi.voice.VoiceEvaluationResult
import com.madhumangal.core.pluginapi.voice.VoiceInterrupterPlugin
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates the live operating mode (`INTERRUPT`, `REPLY`, `RECORD`) via [EventBus]
 * without requiring app restarts when switching modes.
 */
@Singleton
class ModeEngine @Inject constructor(
    private val pluginRegistry: PluginRegistry,
    private val eventBus: EventBus,
    private val liveConflictInterrupter: LiveConflictInterrupter,
    private val voiceConfigProvider: VoiceRuntimeConfigProvider,
    private val modeConfigProvider: ModeRuntimeConfigProvider,
    private val backgroundDispatcher: ModeBackgroundDispatcher
) {
    private val _activeMode = MutableStateFlow(OperatingMode.REPLY)
    val activeMode: StateFlow<OperatingMode> = _activeMode.asStateFlow()

    @Volatile private var isTtsSpeaking: Boolean = false
    @Volatile private var lastTtsEndedMs: Long = 0L
    private var observerJob: Job? = null

    fun startObservingEventBus(scope: CoroutineScope) {
        observerJob?.cancel()
        observerJob = scope.launch {
            eventBus.events.collect { event ->
                when (event) {
                    is MadhuEvent.TtsPlaybackState -> {
                        if (event.isSpeaking) {
                            isTtsSpeaking = true
                        } else {
                            isTtsSpeaking = false
                            lastTtsEndedMs = event.timestampMs
                        }
                    }

                    is MadhuEvent.ModeChanged -> {
                        _activeMode.value = event.current
                    }

                    is MadhuEvent.TranscriptCaptured -> {
                        if (event.isFinal) {
                            processUtterance(
                                text = event.text,
                                segmentId = event.segmentId,
                                speakerLabel = event.speakerLabel,
                                inputDb = 0,
                                timestampMs = event.timestampMs
                            )
                        }
                    }

                    else -> Unit
                }
            }
        }
    }

    suspend fun processUtterance(
        text: String,
        segmentId: Long,
        speakerLabel: String,
        inputDb: Int,
        timestampMs: Long
    ): ModeDecision {
        if (text.isBlank()) return ModeDecision.RecordOnly

        val mode = modeConfigProvider.currentOperatingMode()
        _activeMode.value = mode

        if (mode == OperatingMode.RECORD) {
            backgroundDispatcher.dispatchBackgroundWork(
                mode = OperatingMode.RECORD,
                utteranceText = text,
                segmentId = segmentId,
                speakerLabel = speakerLabel,
                timestampMs = timestampMs
            )
            return ModeDecision.ExtractSilently(deferToBatchWindow = true)
        }

        val botName = voiceConfigProvider.currentBotName()
        val aliases = voiceConfigProvider.currentWakeAliases()
        val triggers = modeConfigProvider.registeredReminderTriggers()
        val explicitTrigger = findAllowedTriggerMatch(text, triggers)

        val conflict = if (mode == OperatingMode.INTERRUPT) {
            liveConflictInterrupter.evaluateConflict(
                utteranceText = text,
                inputDb = inputDb,
                nowMs = timestampMs,
                isTtsSpeaking = isTtsSpeaking,
                lastTtsEndedMs = lastTtsEndedMs
            )
        } else {
            ConflictCheckResult(hasConflict = false)
        }

        val context = ModeEvaluationContext(
            utteranceText = text,
            speakerLabel = speakerLabel,
            timestampMs = timestampMs,
            botDisplayName = botName,
            wakeAliases = aliases,
            isTtsSpeaking = isTtsSpeaking,
            lastTtsEndedMs = lastTtsEndedMs,
            conflictConfidence = if (conflict.suppressedByGuardrail) 0f else conflict.confidence,
            conflictTopicKey = conflict.topicKey,
            lastTopicInterruptedMs = conflict.topicKey?.let { liveConflictInterrupter.lastInterruptedTimestamp(it) },
            hasExplicitTriggerMatch = explicitTrigger != null
        )

        val policy = pluginRegistry.modePolicies()[mode]
        val decision = policy?.evaluate(context) ?: ModeDecision.ExtractSilently(deferToBatchWindow = false)

        when (decision) {
            is ModeDecision.InterruptLive -> {
                liveConflictInterrupter.markInterrupted(decision.topicKey, timestampMs)
                eventBus.publish(
                    MadhuEvent.ConflictDetected(
                        topicKey = decision.topicKey,
                        confidence = decision.confidence,
                        summary = conflict.summary,
                        timestampMs = timestampMs
                    )
                )
                eventBus.publish(
                    MadhuEvent.ModeSpeechDirective(
                        text = conflict.summary,
                        topicKey = decision.topicKey,
                        isConflictAlert = true,
                        timestampMs = timestampMs
                    )
                )
            }

            is ModeDecision.SpeakReply -> {
                val interrupter = pluginRegistry.allPlugins().filterIsInstance<VoiceInterrupterPlugin>().firstOrNull()
                val voiceDecision = interrupter?.evaluateUtterance(
                    VoiceEvaluationInput(
                        transcript = text,
                        timestampMs = timestampMs,
                        inputDb = inputDb,
                        isTtsSpeaking = isTtsSpeaking,
                        lastTtsEndedMs = lastTtsEndedMs
                    )
                )
                val spokenText = when {
                    voiceDecision is VoiceEvaluationResult.AcceptedQuery -> voiceDecision.queryText
                    explicitTrigger != null -> "Trigger matched: ${explicitTrigger.keywordOrCategory}"
                    else -> text
                }
                if (voiceDecision !is VoiceEvaluationResult.Dismissed) {
                    eventBus.publish(
                        MadhuEvent.ModeSpeechDirective(
                            text = spokenText,
                            topicKey = decision.reason,
                            isConflictAlert = false,
                            timestampMs = timestampMs
                        )
                    )
                }
            }

            is ModeDecision.ExtractSilently, ModeDecision.RecordOnly -> Unit
        }

        backgroundDispatcher.dispatchBackgroundWork(
            mode = mode,
            utteranceText = text,
            segmentId = segmentId,
            speakerLabel = speakerLabel,
            timestampMs = timestampMs
        )
        return decision
    }

    private fun findAllowedTriggerMatch(
        text: String,
        triggers: List<RegisteredReminderTrigger>
    ): RegisteredReminderTrigger? {
        val lower = text.lowercase(Locale.ROOT)
        return triggers.firstOrNull { trig ->
            if (!trig.isInterruptAllowed) return@firstOrNull false
            val token = trig.keywordOrCategory.trim().lowercase(Locale.ROOT)
            if (token.isBlank()) return@firstOrNull false
            val escaped = Regex.escape(token)
            val pattern = Regex("(?:^|[\\s,।.!?\\-])$escaped(?=$|[\\s,।.!?\\-])")
            pattern.containsMatchIn(lower) ||
                DynamicWakeWordMatcher.matchWakeWord(text, token, emptySet()) != null
        }
    }
}
