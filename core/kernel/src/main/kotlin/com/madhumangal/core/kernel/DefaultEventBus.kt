package com.madhumangal.core.kernel

import com.madhumangal.core.pluginapi.events.EventBus
import com.madhumangal.core.pluginapi.events.MadhuEvent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Buffered SharedFlow EventBus that decouples audio, memory, mode, and UI observers. */
@Singleton
class DefaultEventBus @Inject constructor() : EventBus {
    private val _events = MutableSharedFlow<MadhuEvent>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override val events: Flow<MadhuEvent> = _events.asSharedFlow()

    override suspend fun publish(event: MadhuEvent) {
        _events.emit(event)
    }

    /** Non-suspending best-effort emission for real-time callback threads. */
    fun tryPublish(event: MadhuEvent): Boolean = _events.tryEmit(event)
}
