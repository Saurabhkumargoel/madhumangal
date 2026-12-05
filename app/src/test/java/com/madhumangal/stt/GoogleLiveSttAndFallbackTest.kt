package com.madhumangal.stt

import android.content.Context
import androidx.room.Room
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.LiveMicArbiter
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.core.audio.SttFallbackDecision
import com.madhumangal.core.audio.SttFallbackPolicy
import com.madhumangal.core.database.Migration5To6
import com.madhumangal.core.database.Migration6To7
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.data.AppDatabase
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleLiveSttAndFallbackTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        AudioRecordingState.reset()
        LiveTranscriptBus.reset()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addMigrations(Migration5To6.MIGRATION_5_6, Migration6To7.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        LiveTranscriptBus.reset()
        AudioRecordingState.reset()
        db.close()
    }

    @Test(timeout = 15_000)
    fun `LiveMicArbiter yields AudioRecord for google_speech live mode and retains it for vosk`() {
        val googleLive = LiveMicArbiter.resolve(
            selectedSttModel = UserPreferences.STT_MODEL_GOOGLE_SPEECH,
            liveTranscribeEnabled = true,
            operatingMode = "REPLY"
        )
        assertFalse(googleLive.shouldCaptureAudioRecord)
        assertTrue(googleLive.useExternalSpeechRecognizer)
        assertEquals("Google Voice • Live", googleLive.engineBadgeLabel)

        val voskLive = LiveMicArbiter.resolve(
            selectedSttModel = UserPreferences.STT_MODEL_VOSK_HINDI,
            liveTranscribeEnabled = true,
            operatingMode = "REPLY"
        )
        assertTrue(voskLive.shouldCaptureAudioRecord)
        assertFalse(voskLive.useExternalSpeechRecognizer)
        assertEquals("Vosk Offline • Live", voskLive.engineBadgeLabel)

        val recordArchivalOnly = LiveMicArbiter.resolve(
            selectedSttModel = UserPreferences.STT_MODEL_GOOGLE_SPEECH,
            liveTranscribeEnabled = false,
            operatingMode = "RECORD"
        )
        assertTrue(recordArchivalOnly.shouldCaptureAudioRecord)
        assertFalse(recordArchivalOnly.useExternalSpeechRecognizer)
    }

    @Test(timeout = 15_000)
    fun `SttFallbackPolicy prevents spurious Vosk missing error when google_speech selected`() {
        val noVosk = SttFallbackPolicy.resolve(
            selectedSttModel = UserPreferences.STT_MODEL_GOOGLE_SPEECH,
            hasAudioFile = true,
            isVoskInstalled = false,
            activeGoogleError = null
        )
        assertTrue(noVosk is SttFallbackDecision.GoogleNoMatch)
        val diag = (noVosk as SttFallbackDecision.GoogleNoMatch).diagnosticMessage
        assertFalse(diag.contains("is not downloaded", ignoreCase = true))
        assertTrue(diag.contains("Google Voice", ignoreCase = true))

        val withVosk = SttFallbackPolicy.resolve(
            selectedSttModel = UserPreferences.STT_MODEL_GOOGLE_SPEECH,
            hasAudioFile = true,
            isVoskInstalled = true,
            activeGoogleError = null
        )
        assertTrue(withVosk is SttFallbackDecision.UseOfflineVoskFallback)

        val voskSelectedMissing = SttFallbackPolicy.resolve(
            selectedSttModel = UserPreferences.STT_MODEL_VOSK_HINDI,
            hasAudioFile = true,
            isVoskInstalled = false
        )
        assertTrue(voskSelectedMissing is SttFallbackDecision.MissingOfflineModel)
    }

    @Test(timeout = 15_000)
    fun `LiveTranscriptBus accumulates partials and finals cleanly and resets on new session`() {
        LiveTranscriptBus.startSession("session_1", "Google Voice • Live")
        assertTrue(LiveTranscriptBus.state.value.isListening)
        assertEquals("Google Voice • Live", LiveTranscriptBus.state.value.engineBadge)

        LiveTranscriptBus.onPartial("hello")
        assertEquals("hello", LiveTranscriptBus.state.value.partialText)
        assertEquals("hello", LiveTranscriptBus.state.value.combinedText)

        LiveTranscriptBus.onFinal("hello world")
        assertEquals("hello world", LiveTranscriptBus.state.value.committedText)
        assertEquals("", LiveTranscriptBus.state.value.partialText)

        LiveTranscriptBus.onPartial("next sentence")
        assertEquals("hello world next sentence", LiveTranscriptBus.state.value.combinedText)

        LiveTranscriptBus.onError("Network hiccup")
        assertEquals("Network hiccup", LiveTranscriptBus.state.value.errorText)
        LiveTranscriptBus.onPartial("recovered")
        assertNull(LiveTranscriptBus.state.value.errorText)

        val finished = LiveTranscriptBus.finishSession(clearTranscript = false)
        assertEquals("hello world recovered", finished)
        assertFalse(LiveTranscriptBus.state.value.isListening)

        LiveTranscriptBus.startSession("session_2", "Vosk Offline • Live")
        assertEquals("", LiveTranscriptBus.state.value.combinedText)
        assertEquals("Vosk Offline • Live", LiveTranscriptBus.state.value.engineBadge)
    }

    @Test(timeout = 15_000)
    fun `google_speech live-only session persists transcript to Room without WAV chunk or Vosk error`() = runTest {
        PreferencesRepository(context).updateSttModel(UserPreferences.STT_MODEL_GOOGLE_SPEECH)

        val manager = TranscriptionManager(
            context = context,
            audioSegmentDao = db.audioSegmentDao(),
            transcriptionDao = db.transcriptionDao(),
            noteTaskDao = db.noteTaskDao(),
            pluginRegistryProvider = { PluginRegistry(emptySet()) },
            transcriptUtteranceDao = db.transcriptUtteranceDao(),
            speakerProfileDao = db.speakerProfileDao()
        )

        LiveSessionPersistenceHelper.persistFinalLiveSession(
            context = context,
            audioSegmentDao = db.audioSegmentDao(),
            transcriptionDao = db.transcriptionDao(),
            sessionId = "session_google_1",
            sessionTimestamp = "20261205_190500",
            startTimeMillis = 10_000L,
            endTimeMillis = 16_000L,
            liveTranscript = "Remind me tomorrow at 10 AM",
            selectedSttModel = UserPreferences.STT_MODEL_GOOGLE_SPEECH,
            activeGoogleError = null,
            existingSegmentId = null,
            processSegment = { segId, text -> manager.processSegmentForTest(segId, text) }
        )

        val rows = db.transcriptionDao().getAllTranscriptionsWithAudio().first()
        assertEquals(1, rows.size)
        assertEquals("Remind me tomorrow at 10 AM", rows.first().text)
        assertEquals(AudioSegment.STATUS_COMPLETED, rows.first().segmentStatus)
        assertNull(AudioRecordingState.liveSttError.value)
    }

    @Test(timeout = 15_000)
    fun `google_speech blank segment without Vosk never emits Vosk download error`() = runTest {
        PreferencesRepository(context).updateSttModel(UserPreferences.STT_MODEL_GOOGLE_SPEECH)
        val wavFile = File(tempFolder.root, "blank_google.wav").apply {
            writeBytes(ByteArray(1600) { 0x10 })
        }
        val segId = db.audioSegmentDao().insertSegment(
            AudioSegment(
                filePath = wavFile.absolutePath,
                startTimeMillis = 1000L,
                endTimeMillis = 5000L,
                durationSeconds = 4,
                status = AudioSegment.STATUS_PENDING,
                sessionId = "session_google_blank"
            )
        )
        val manager = TranscriptionManager(
            context = context,
            audioSegmentDao = db.audioSegmentDao(),
            transcriptionDao = db.transcriptionDao(),
            noteTaskDao = db.noteTaskDao(),
            pluginRegistryProvider = { PluginRegistry(emptySet()) },
            transcriptUtteranceDao = db.transcriptUtteranceDao(),
            speakerProfileDao = db.speakerProfileDao()
        )

        manager.processSegmentForTest(segId, liveTranscript = null)

        val rows = db.transcriptionDao().getAllTranscriptionsWithAudio().first()
        assertEquals(1, rows.size)
        assertFalse(rows.first().text.contains("is not downloaded", ignoreCase = true))
        assertTrue(rows.first().text.contains("Google Voice", ignoreCase = true))
    }
}
