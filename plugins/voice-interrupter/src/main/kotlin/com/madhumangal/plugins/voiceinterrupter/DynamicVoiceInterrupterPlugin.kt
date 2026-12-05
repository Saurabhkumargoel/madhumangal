package com.madhumangal.plugins.voiceinterrupter

import com.madhumangal.core.kernel.DefaultEventBus
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.events.EventBus
import com.madhumangal.core.pluginapi.events.MadhuEvent
import com.madhumangal.core.pluginapi.stt.SpeakerIdentityOperations
import com.madhumangal.core.pluginapi.voice.VoiceEvaluationInput
import com.madhumangal.core.pluginapi.voice.VoiceEvaluationResult
import com.madhumangal.core.pluginapi.voice.VoiceInterrupterPlugin
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dynamic wake-word, 15-second TTS-paused follow-up window, and anti-echo voice interrupter.
 * Reads assistant wake names and aliases dynamically from [VoiceRuntimeConfigProvider].
 */
@Singleton
class DynamicVoiceInterrupterPlugin @Inject constructor(
    private val configProvider: VoiceRuntimeConfigProvider,
    private val eventBus: EventBus,
    private val speakerIdentityOps: Optional<SpeakerIdentityOperations>
) : VoiceInterrupterPlugin {

    constructor(
        configProvider: VoiceRuntimeConfigProvider,
        eventBus: EventBus = NoOpEventBus,
        speakerIdentityOperations: SpeakerIdentityOperations? = null
    ) : this(configProvider, eventBus, Optional.ofNullable(speakerIdentityOperations))

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Dynamic Voice Interrupter"
    override val category: PluginCategory = PluginCategory.VOICE_INTERRUPTER

    private val stateLock = Any()

    @Volatile private var _isFollowUpWindowActive: Boolean = false
    @Volatile private var _remainingWindowSeconds: Int = 0
    @Volatile private var isTtsSpeakingInternal: Boolean = false
    @Volatile private var lastTtsEndedMsInternal: Long = 0L
    @Volatile private var lastAcceptedNormalizedText: String = ""
    @Volatile private var lastAcceptedTimestampMs: Long = Long.MIN_VALUE

    override val isFollowUpWindowActive: Boolean
        get() = _isFollowUpWindowActive

    override val remainingWindowSeconds: Int
        get() = _remainingWindowSeconds

    override suspend fun healthCheck(): PluginHealth {
        val botName = configProvider.currentBotName().trim()
        return if (botName.isBlank()) {
            PluginHealth.Unavailable(
                reason = "Assistant wake name is blank",
                actionRequired = "Configure a custom assistant name in Settings"
            )
        } else {
            PluginHealth.Healthy
        }
    }

    override suspend fun evaluateUtterance(input: VoiceEvaluationInput): VoiceEvaluationResult {
        if (input.transcript.isBlank()) {
            return VoiceEvaluationResult.Ignored
        }

        val noiseGateDb = configProvider.currentNoiseGateDb()
        val effectiveLastTtsEnd = maxOf(input.lastTtsEndedMs, lastTtsEndedMsInternal)
        val ttsSpeakingNow = input.isTtsSpeaking || isTtsSpeakingInternal

        if (ttsSpeakingNow) {
            return VoiceEvaluationResult.Ignored
        }
        if (effectiveLastTtsEnd > 0L && (input.timestampMs - effectiveLastTtsEnd) < POST_TTS_GRACE_MS) {
            return VoiceEvaluationResult.Ignored
        }
        if (input.inputDb < noiseGateDb) {
            return VoiceEvaluationResult.Ignored
        }

        val normalizedForDedupe = DynamicWakeWordMatcher.normalizeForDedupe(input.transcript)
        if (normalizedForDedupe.isBlank()) {
            return VoiceEvaluationResult.Ignored
        }

        synchronized(stateLock) {
            if (lastAcceptedTimestampMs != Long.MIN_VALUE &&
                normalizedForDedupe == lastAcceptedNormalizedText &&
                (input.timestampMs - lastAcceptedTimestampMs) <= DEDUPE_WINDOW_MS
            ) {
                return VoiceEvaluationResult.Ignored
            }
        }

        val dismissal = DynamicWakeWordMatcher.matchDismissal(input.transcript)
        if (dismissal != null) {
            synchronized(stateLock) {
                _isFollowUpWindowActive = false
                _remainingWindowSeconds = 0
                lastAcceptedNormalizedText = normalizedForDedupe
                lastAcceptedTimestampMs = input.timestampMs
            }
            return VoiceEvaluationResult.Dismissed(dismissal.matchedPhrase)
        }

        val botName = configProvider.currentBotName().trim()
        val aliases = configProvider.currentWakeAliases()
        val wakeMatch = DynamicWakeWordMatcher.matchWakeWord(input.transcript, botName, aliases)
        if (wakeMatch != null) {
            synchronized(stateLock) {
                _isFollowUpWindowActive = true
                _remainingWindowSeconds = FOLLOW_UP_WINDOW_SECONDS
                lastAcceptedNormalizedText = normalizedForDedupe
                lastAcceptedTimestampMs = input.timestampMs
            }
            val renamedTo = maybeApplyVoiceSpeakerNaming(wakeMatch.strippedQuery)
            return VoiceEvaluationResult.AcceptedQuery(
                queryText = wakeMatch.strippedQuery,
                triggeredByWakeWord = true,
                matchedWakeToken = wakeMatch.matchedToken,
                speakerRenamedTo = renamedTo
            )
        }

        val followUpQuery = synchronized(stateLock) {
            if (_isFollowUpWindowActive && _remainingWindowSeconds > 0) {
                _remainingWindowSeconds = FOLLOW_UP_WINDOW_SECONDS
                lastAcceptedNormalizedText = normalizedForDedupe
                lastAcceptedTimestampMs = input.timestampMs
                DynamicWakeWordMatcher.normalizeUnicode(input.transcript)
            } else {
                null
            }
        }
        if (followUpQuery != null) {
            val renamedTo = maybeApplyVoiceSpeakerNaming(followUpQuery)
            return VoiceEvaluationResult.AcceptedQuery(
                queryText = followUpQuery,
                triggeredByWakeWord = false,
                matchedWakeToken = null,
                speakerRenamedTo = renamedTo
            )
        }

        return VoiceEvaluationResult.Ignored
    }

    private suspend fun maybeApplyVoiceSpeakerNaming(strippedQuery: String): String? {
        val candidateName = VoiceSpeakerNamingParser.extractSpeakerName(strippedQuery) ?: return null
        val ops = speakerIdentityOps.orElse(null) ?: return null
        val unknownSpeakerId = ops.findLastUnknownSpeakerId() ?: return null
        val result = ops.renameSpeaker(unknownSpeakerId, candidateName)
        return if (result.isSuccess) candidateName else null
    }

    override fun onTtsStarted(nowMs: Long) {
        synchronized(stateLock) {
            isTtsSpeakingInternal = true
        }
        publishTtsState(isSpeaking = true, timestampMs = nowMs)
    }

    override fun onTtsCompleted(nowMs: Long) {
        synchronized(stateLock) {
            isTtsSpeakingInternal = false
            lastTtsEndedMsInternal = nowMs
        }
        publishTtsState(isSpeaking = false, timestampMs = nowMs)
    }

    override fun tickFollowUpWindow(nowMs: Long, elapsedStepSeconds: Int): Int {
        synchronized(stateLock) {
            if (!_isFollowUpWindowActive) return 0
            if (isTtsSpeakingInternal) return _remainingWindowSeconds

            val step = elapsedStepSeconds.coerceAtLeast(0)
            _remainingWindowSeconds = (_remainingWindowSeconds - step).coerceAtLeast(0)
            if (_remainingWindowSeconds == 0) {
                _isFollowUpWindowActive = false
            }
            return _remainingWindowSeconds
        }
    }

    override fun resetWindow() {
        synchronized(stateLock) {
            _isFollowUpWindowActive = false
            _remainingWindowSeconds = 0
        }
    }

    private fun publishTtsState(isSpeaking: Boolean, timestampMs: Long) {
        if (eventBus is DefaultEventBus) {
            eventBus.tryPublish(
                MadhuEvent.TtsPlaybackState(
                    isSpeaking = isSpeaking,
                    timestampMs = timestampMs
                )
            )
        }
    }

    private object NoOpEventBus : EventBus {
        override val events: Flow<MadhuEvent> = emptyFlow()
        override suspend fun publish(event: MadhuEvent) = Unit
    }

    companion object {
        const val PLUGIN_ID = "dynamic_voice_interrupter"
        const val FOLLOW_UP_WINDOW_SECONDS = 15
        const val POST_TTS_GRACE_MS = 1200L
        const val DEDUPE_WINDOW_MS = 2500L
    }
}
