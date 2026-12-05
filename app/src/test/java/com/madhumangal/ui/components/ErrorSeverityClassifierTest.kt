package com.madhumangal.ui.components

import androidx.compose.ui.graphics.Color
import com.madhumangal.ui.theme.AppThemeColors
import com.madhumangal.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorSeverityClassifierTest {

    @Test(timeout = 15_000)
    fun `failure and EACCES messages always classify as ERROR never SUCCESS`() {
        val errorSamples = listOf(
            "Failed downloading model vosk_hindi | EACCES (Permission denied)",
            "Offline Vosk model not installed — tap to download",
            "Vosk Hindi Small is not downloaded",
            "ERROR: Google Speech ERROR_AUDIO",
            "Transcription missing audio file",
            "[ERROR] Offline STT failed"
        )
        for (sample in errorSamples) {
            assertEquals("Expected ERROR for: $sample", BannerSeverity.ERROR, ErrorSeverityClassifier.classify(sample))
            assertTrue(ErrorSeverityClassifier.isError(sample))
        }
    }

    @Test(timeout = 15_000)
    fun `verified completion messages classify as SUCCESS`() {
        val successSamples = listOf(
            "PASSED",
            "Downloaded & Ready (45 MB)",
            "Saved transcription",
            "✅ Vosk Hindi installed!"
        )
        for (sample in successSamples) {
            assertEquals("Expected SUCCESS for: $sample", BannerSeverity.SUCCESS, ErrorSeverityClassifier.classify(sample))
            assertFalse(ErrorSeverityClassifier.isError(sample))
        }
    }

    @Test(timeout = 15_000)
    fun `AppThemeColors activeRed stays red across GradientBlack Light and MidnightBlue themes`() {
        val themes = listOf("GRADIENT_BLACK", "LIGHT", "MIDNIGHT_BLUE", "EMERALD_FOREST")
        for (themeId in themes) {
            val (scheme, border) = AppThemes.getColorScheme(themeId, isSystemDark = themeId != "LIGHT", customJson = "")
            AppThemeColors.updateFromScheme(scheme, themeId, border)
            val redChannel = AppThemeColors.activeRed.red
            val greenChannel = AppThemeColors.activeRed.green
            assertTrue(
                "Theme $themeId activeRed must have dominant red channel (red=$redChannel, green=$greenChannel)",
                redChannel > 0.7f && greenChannel < 0.4f
            )
            assertFalse(
                "Theme $themeId activeRed must never equal emerald green",
                AppThemeColors.activeRed == Color(0xFF10B981)
            )
        }
    }
}
