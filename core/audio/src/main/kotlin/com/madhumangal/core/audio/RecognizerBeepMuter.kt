package com.madhumangal.core.audio

import android.content.Context
import android.media.AudioManager
import android.os.Handler

interface AudioStreamController {
    fun isStreamMute(streamType: Int): Boolean
    fun getStreamVolume(streamType: Int): Int
    fun adjustStreamMute(streamType: Int, direction: Int)
    fun setStreamVolume(streamType: Int, volume: Int)
}

class AndroidAudioStreamController(context: Context) : AudioStreamController {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    override fun isStreamMute(streamType: Int): Boolean =
        runCatching { audioManager?.isStreamMute(streamType) ?: false }.getOrDefault(false)

    override fun getStreamVolume(streamType: Int): Int =
        runCatching { audioManager?.getStreamVolume(streamType) ?: 0 }.getOrDefault(0)

    override fun adjustStreamMute(streamType: Int, direction: Int) {
        audioManager?.adjustStreamVolume(streamType, direction, 0)
    }

    override fun setStreamVolume(streamType: Int, volume: Int) {
        audioManager?.setStreamVolume(streamType, volume, 0)
    }
}

/**
 * Safely mutes Android [SpeechRecognizer] start/stop chime streams after the initial start
 * while guaranteeing volume restoration on `try/finally`, errors, and service teardown.
 */
class RecognizerBeepMuter(
    private val streamController: AudioStreamController,
    private val scheduleDelayed: (Long, Runnable) -> Unit = { _, _ -> },
    private val cancelScheduled: (Runnable) -> Unit = {}
) {
    private data class StreamSnapshot(
        val streamType: Int,
        val wasAlreadyMuted: Boolean,
        val originalVolume: Int
    )

    private val lock = Any()
    @Volatile private var hasCompletedFirstStart = false
    @Volatile private var isMutedByUs = false
    private var snapshots: List<StreamSnapshot> = emptyList()
    private val pendingRestoreTask = Runnable { restoreNow() }

    val isCurrentlyMuted: Boolean
        get() = isMutedByUs

    val hasStartedOnce: Boolean
        get() = hasCompletedFirstStart

    fun resetSession() {
        restoreNow()
        synchronized(lock) {
            hasCompletedFirstStart = false
        }
    }

    fun <T> runStartSignal(muteEnabled: Boolean, block: () -> T): T {
        val shouldMuteThisStart: Boolean
        synchronized(lock) {
            if (!muteEnabled) {
                hasCompletedFirstStart = true
                shouldMuteThisStart = false
            } else if (!hasCompletedFirstStart) {
                hasCompletedFirstStart = true
                shouldMuteThisStart = false
            } else {
                shouldMuteThisStart = true
            }
        }
        if (!muteEnabled) {
            restoreNow()
            return block()
        }
        if (!shouldMuteThisStart) {
            return block()
        }
        return executeWithStreamMute(watchdogDelayMs = START_RESTORE_WATCHDOG_MS, restoreInFinallyImmediately = false, block = block)
    }

    fun <T> runStopSignal(
        muteEnabled: Boolean,
        restoreImmediatelyInFinally: Boolean = false,
        block: () -> T
    ): T {
        val shouldMuteStop = synchronized(lock) { muteEnabled && hasCompletedFirstStart }
        if (!shouldMuteStop) {
            if (restoreImmediatelyInFinally) restoreNow()
            return block()
        }
        return executeWithStreamMute(
            watchdogDelayMs = STOP_RESTORE_DELAY_MS,
            restoreInFinallyImmediately = restoreImmediatelyInFinally,
            block = block
        )
    }

    fun onRecognizerReady() {
        if (!isMutedByUs) return
        cancelScheduled(pendingRestoreTask)
        scheduleDelayed(READY_TAIL_RESTORE_MS, pendingRestoreTask)
    }

    fun onRecognizerError() {
        restoreNow()
    }

    private fun <T> executeWithStreamMute(
        watchdogDelayMs: Long,
        restoreInFinallyImmediately: Boolean,
        block: () -> T
    ): T {
        muteStreamsLocked()
        var threw = false
        return try {
            block()
        } catch (t: Throwable) {
            threw = true
            throw t
        } finally {
            if (threw || restoreInFinallyImmediately) {
                restoreNow()
            } else {
                cancelScheduled(pendingRestoreTask)
                scheduleDelayed(watchdogDelayMs, pendingRestoreTask)
            }
        }
    }

    private fun muteStreamsLocked() {
        synchronized(lock) {
            cancelScheduled(pendingRestoreTask)
            if (isMutedByUs) return
            val captured = mutableListOf<StreamSnapshot>()
            for (stream in TARGET_STREAMS) {
                val alreadyMuted = streamController.isStreamMute(stream)
                val vol = streamController.getStreamVolume(stream)
                captured += StreamSnapshot(stream, alreadyMuted || vol <= 0, vol)
                if (!alreadyMuted && vol > 0) {
                    runCatching { streamController.adjustStreamMute(stream, AudioManager.ADJUST_MUTE) }
                }
            }
            snapshots = captured
            isMutedByUs = true
        }
    }

    fun restoreNow() {
        synchronized(lock) {
            cancelScheduled(pendingRestoreTask)
            val toRestore = snapshots
            try {
                for (snap in toRestore) {
                    if (!snap.wasAlreadyMuted) {
                        runCatching { streamController.adjustStreamMute(snap.streamType, AudioManager.ADJUST_UNMUTE) }
                        val currentVol = streamController.getStreamVolume(snap.streamType)
                        if (snap.originalVolume > 0 && currentVol <= 0) {
                            runCatching { streamController.setStreamVolume(snap.streamType, snap.originalVolume) }
                        }
                    }
                }
            } finally {
                snapshots = emptyList()
                isMutedByUs = false
            }
        }
    }

    companion object {
        const val START_RESTORE_WATCHDOG_MS = 700L
        const val READY_TAIL_RESTORE_MS = 120L
        const val STOP_RESTORE_DELAY_MS = 250L

        val TARGET_STREAMS = intArrayOf(
            AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_SYSTEM
        )

        fun forMainHandler(context: Context, mainHandler: Handler): RecognizerBeepMuter =
            RecognizerBeepMuter(
                streamController = AndroidAudioStreamController(context),
                scheduleDelayed = { delayMs, task -> mainHandler.postDelayed(task, delayMs) },
                cancelScheduled = { task -> mainHandler.removeCallbacks(task) }
            )
    }
}
