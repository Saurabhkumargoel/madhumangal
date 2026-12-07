package com.madhumangal.plugins.stt.vosk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VoiceCorrectionLoggerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `skips logging when opt-in is disabled`() {
        val logger = VoiceCorrectionLogger(tempFolder.newFolder("corrections")) { 1234L }
        logger.setOptInEnabled(false)

        val logged = logger.logCorrection(
            audioClipPath = "/data/user/0/app/files/clip1.wav",
            originalTranscript = "kal milte hai",
            correctedTranscript = "kal milte hain"
        )
        assertFalse(logged)
        assertTrue(logger.readEntries().isEmpty())
    }

    @Test
    fun `persists and reads correction entries when opt-in is enabled`() {
        val logger = VoiceCorrectionLogger(tempFolder.newFolder("corrections")) { 5678L }
        logger.setOptInEnabled(true)

        val logged = logger.logCorrection(
            audioClipPath = "/data/user/0/app/files/clip2.wav",
            originalTranscript = "alarm set karo",
            correctedTranscript = "alarm 7 baje set karo",
            languageTag = "hi-en"
        )
        assertTrue(logged)

        val entries = logger.readEntries()
        assertEquals(1, entries.size)
        assertEquals(5678L, entries[0].timestampMs)
        assertEquals("alarm 7 baje set karo", entries[0].correctedTranscript)
        assertEquals("hi-en", entries[0].languageTag)

        assertTrue(logger.clearDataset())
        assertTrue(logger.readEntries().isEmpty())
    }
}
