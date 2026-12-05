package com.madhumangal.core.pluginapi.events

import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.mode.OperatingMode
import kotlinx.coroutines.flow.Flow

/** Typed domain events dispatched over the kernel EventBus. */
sealed interface MadhuEvent {
    val timestampMs: Long

    data class TranscriptCaptured(
        val segmentId: Long,
        val text: String,
        val speakerLabel: String,
        val isFinal: Boolean,
        override val timestampMs: Long
    ) : MadhuEvent

    data class ModeChanged(
        val previous: OperatingMode,
        val current: OperatingMode,
        override val timestampMs: Long
    ) : MadhuEvent

    data class ConflictDetected(
        val topicKey: String,
        val confidence: Float,
        val summary: String,
        override val timestampMs: Long
    ) : MadhuEvent

    data class ModeSpeechDirective(
        val text: String,
        val topicKey: String,
        val isConflictAlert: Boolean,
        override val timestampMs: Long
    ) : MadhuEvent

    data class LlmJobQueued(
        val jobId: Long,
        val preferredRoute: LlmRoute,
        override val timestampMs: Long
    ) : MadhuEvent

    data class BehaviorObserved(
        val signalType: String,
        val value: Double,
        override val timestampMs: Long
    ) : MadhuEvent

    data class TtsPlaybackState(
        val isSpeaking: Boolean,
        override val timestampMs: Long
    ) : MadhuEvent
}

/** Reactive asynchronous event bus connecting independent modules without coupling. */
interface EventBus {
    val events: Flow<MadhuEvent>
    suspend fun publish(event: MadhuEvent)
}
