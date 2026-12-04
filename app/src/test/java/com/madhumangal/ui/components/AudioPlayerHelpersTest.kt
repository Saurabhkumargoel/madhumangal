package com.madhumangal.ui.components

import com.madhumangal.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPlayerHelpersTest {

    @Test
    fun `sttShortNameFor maps known models and defaults to Vosk`() {
        assertEquals("Vosk (Hi)", sttShortNameFor(UserPreferences.STT_MODEL_VOSK_HINDI))
        assertEquals("Vosk (L)", sttShortNameFor(UserPreferences.STT_MODEL_VOSK_HINDI_LARGE))
        assertEquals("Sherpa (Zip)", sttShortNameFor(UserPreferences.STT_MODEL_SHERPA_ONNX_HINDI))
        assertEquals("Vosk (En)", sttShortNameFor(UserPreferences.STT_MODEL_VOSK_EN_IN))
        assertEquals("Gemini", sttShortNameFor(UserPreferences.STT_MODEL_CLOUD_GEMINI))
        assertEquals("Whisper (B)", sttShortNameFor(UserPreferences.STT_MODEL_WHISPER_BASE))
        assertEquals("Whisper (L)", sttShortNameFor(UserPreferences.STT_MODEL_WHISPER_LARGE))
        assertEquals("Whisper (T)", sttShortNameFor(UserPreferences.STT_MODEL_WHISPER_TINY))
        assertEquals("Indic", sttShortNameFor(UserPreferences.STT_MODEL_INDIC_CONFORMER))
        assertEquals("Google", sttShortNameFor(UserPreferences.STT_MODEL_GOOGLE_SPEECH))
        assertEquals("Vosk", sttShortNameFor("unknown_stt"))
    }

    @Test
    fun `aiShortNameFor maps known models and defaults to AI`() {
        assertEquals("Tiny AI", aiShortNameFor(UserPreferences.AI_MODEL_LOCAL_TINY))
        assertEquals("Gemma 3 1B", aiShortNameFor(UserPreferences.AI_MODEL_LOCAL_GEMMA_3_1B))
        assertEquals("Gemma 3 4B", aiShortNameFor(UserPreferences.AI_MODEL_LOCAL_GEMMA_3_4B))
        assertEquals("Gemma 3 12B", aiShortNameFor(UserPreferences.AI_MODEL_LOCAL_GEMMA_3_12B))
        assertEquals("Gemini", aiShortNameFor(UserPreferences.AI_MODEL_CLOUD_GEMINI))
        assertEquals("Gemma 2B", aiShortNameFor(UserPreferences.AI_MODEL_LOCAL_GEMMA))
        assertEquals("Llama 1B", aiShortNameFor(UserPreferences.AI_MODEL_LOCAL_LLAMA))
        assertEquals("GPT-4o", aiShortNameFor(UserPreferences.AI_MODEL_CLOUD_OPENAI))
        assertEquals("AI", aiShortNameFor("unknown_ai"))
    }

    @Test
    fun `isPlaceholderTranscript identifies placeholders and real speech`() {
        assertTrue(isPlaceholderTranscript("[Audio chunk_1.wav]"))
        assertTrue(isPlaceholderTranscript("Voice speech recorded in slice"))
        assertTrue(isPlaceholderTranscript("Captured Hindi/Hinglish speech from mic"))
        assertTrue(isPlaceholderTranscript("Audio chunk recorded at 10:00"))
        assertTrue(isPlaceholderTranscript("Audio slice ready for STT"))
        assertTrue(isPlaceholderTranscript("[Pending: Vosk]"))
        assertFalse(isPlaceholderTranscript("Buy milk and eggs tomorrow morning"))
        assertFalse(isPlaceholderTranscript(""))
    }

    @Test
    fun `formatDurationMmSs formats positive and negative durations cleanly`() {
        assertEquals("00:00", formatDurationMmSs(-5))
        assertEquals("00:00", formatDurationMmSs(0))
        assertEquals("00:45", formatDurationMmSs(45))
        assertEquals("02:05", formatDurationMmSs(125))
    }

    @Test
    fun `generateWaveformPeaks is deterministic and bounded`() {
        val first = generateWaveformPeaks(id = 42L, filePath = "/tmp/chunk_42.wav")
        val second = generateWaveformPeaks(id = 42L, filePath = "/tmp/chunk_42.wav")
        assertEquals(36, first.size)
        assertTrue(first.contentEquals(second))
        assertTrue(first.all { it in 0.20f..1.0f })
    }
}
