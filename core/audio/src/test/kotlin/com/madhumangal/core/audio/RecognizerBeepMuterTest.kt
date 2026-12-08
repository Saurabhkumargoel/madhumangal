package com.madhumangal.core.audio

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognizerBeepMuterTest {

    private class FakeAudioStreamController(
        initialVolumes: Map<Int, Int> = mapOf(
            AudioManager.STREAM_MUSIC to 8,
            AudioManager.STREAM_NOTIFICATION to 5,
            AudioManager.STREAM_SYSTEM to 4
        ),
        initialMuted: Set<Int> = emptySet(),
        private val throwOnStreams: Set<Int> = emptySet()
    ) : AudioStreamController {
        val volumes = initialVolumes.toMutableMap()
        val muted = initialMuted.toMutableSet()
        val muteCalls = mutableListOf<Pair<Int, Int>>()

        override fun isStreamMute(streamType: Int): Boolean = streamType in muted

        override fun getStreamVolume(streamType: Int): Int = volumes[streamType] ?: 0

        override fun adjustStreamMute(streamType: Int, direction: Int) {
            if (streamType in throwOnStreams) {
                throw SecurityException("Simulated DND restriction on stream $streamType")
            }
            muteCalls += streamType to direction
            if (direction == AudioManager.ADJUST_MUTE) {
                muted += streamType
            } else if (direction == AudioManager.ADJUST_UNMUTE) {
                muted -= streamType
            }
        }

        override fun setStreamVolume(streamType: Int, volume: Int) {
            volumes[streamType] = volume
            if (volume > 0) muted -= streamType
        }
    }

    @Test
    fun `first start is audible, subsequent starts mute and restore cleanly`() {
        val controller = FakeAudioStreamController()
        val scheduled = mutableListOf<Pair<Long, Runnable>>()
        val muter = RecognizerBeepMuter(
            streamController = controller,
            scheduleDelayed = { delay, r -> scheduled += delay to r },
            cancelScheduled = { r -> scheduled.removeAll { it.second === r } }
        )

        // First start when toggle enabled must NOT mute
        muter.runStartSignal(muteEnabled = true) {}
        assertFalse(muter.isCurrentlyMuted)
        assertTrue(controller.muteCalls.isEmpty())

        // Second start mutes streams, then onReadyForSpeech + delayed restore unmutes
        muter.runStartSignal(muteEnabled = true) {}
        assertTrue(muter.isCurrentlyMuted)
        assertTrue(AudioManager.STREAM_MUSIC in controller.muted)

        muter.onRecognizerReady()
        assertEquals(1, scheduled.size)
        scheduled.last().second.run()
        assertFalse(muter.isCurrentlyMuted)
        assertFalse(AudioManager.STREAM_MUSIC in controller.muted)
        assertEquals(8, controller.getStreamVolume(AudioManager.STREAM_MUSIC))
    }

    @Test
    fun `already muted user streams remain muted after restore`() {
        val controller = FakeAudioStreamController(
            initialVolumes = mapOf(
                AudioManager.STREAM_MUSIC to 7,
                AudioManager.STREAM_NOTIFICATION to 0,
                AudioManager.STREAM_SYSTEM to 3
            ),
            initialMuted = setOf(AudioManager.STREAM_NOTIFICATION)
        )
        val muter = RecognizerBeepMuter(controller)

        muter.runStartSignal(muteEnabled = true) {} // first start
        muter.runStartSignal(muteEnabled = true) {} // second start mutes MUSIC & SYSTEM only
        assertTrue(AudioManager.STREAM_MUSIC in controller.muted)
        assertTrue(AudioManager.STREAM_NOTIFICATION in controller.muted)

        muter.restoreNow()
        assertFalse(AudioManager.STREAM_MUSIC in controller.muted)
        assertFalse(AudioManager.STREAM_SYSTEM in controller.muted)
        assertTrue("User-muted stream must stay muted", AudioManager.STREAM_NOTIFICATION in controller.muted)
    }

    @Test
    fun `exception inside block and service teardown always restore audio via try-finally`() {
        val controller = FakeAudioStreamController(throwOnStreams = setOf(AudioManager.STREAM_NOTIFICATION))
        val muter = RecognizerBeepMuter(controller)

        muter.runStartSignal(muteEnabled = true) {} // first start

        var threw = false
        try {
            muter.runStartSignal(muteEnabled = true) {
                assertTrue(AudioManager.STREAM_MUSIC in controller.muted)
                throw IllegalStateException("Recognizer failed")
            }
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
        assertFalse("Volume must be restored immediately when startListening throws", muter.isCurrentlyMuted)
        assertFalse(AudioManager.STREAM_MUSIC in controller.muted)

        // Stop signal with restoreImmediatelyInFinally = true restores synchronously
        muter.runStopSignal(muteEnabled = true, restoreImmediatelyInFinally = true) {
            assertTrue(AudioManager.STREAM_MUSIC in controller.muted)
        }
        assertFalse(muter.isCurrentlyMuted)
        assertFalse(AudioManager.STREAM_MUSIC in controller.muted)
    }

    @Test
    fun `disabled toggle never mutes any start or stop signal`() {
        val controller = FakeAudioStreamController()
        val muter = RecognizerBeepMuter(controller)

        muter.runStartSignal(muteEnabled = false) {}
        muter.runStartSignal(muteEnabled = false) {}
        muter.runStopSignal(muteEnabled = false) {}
        assertFalse(muter.isCurrentlyMuted)
        assertTrue(controller.muteCalls.isEmpty())
    }
}
