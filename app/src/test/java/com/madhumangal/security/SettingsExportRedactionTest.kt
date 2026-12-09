package com.madhumangal.security

import com.madhumangal.data.UserPreferences
import com.madhumangal.util.SettingsExportHelper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsExportRedactionTest {

    @Test
    fun exportToJsonRedactsSecretsByDefault() {
        val prefs = UserPreferences(
            cloudApiKey = "AIzaSyTopSecretGeminiKey",
            huggingFaceToken = "hf_TopSecretToken",
            cloudModelName = "gemini-3.5-flash-lite",
            selectedLanguage = "hi-IN"
        )

        val exportedJson = SettingsExportHelper.exportToJson(prefs)
        val root = JSONObject(exportedJson)

        assertTrue(root.getBoolean("secretsStripped"))
        assertEquals("", root.getString("cloudApiKey"))
        assertEquals("", root.getString("huggingFaceToken"))
        assertFalse(exportedJson.contains("AIzaSyTopSecretGeminiKey"))
        assertFalse(exportedJson.contains("hf_TopSecretToken"))
        assertEquals("Madhumangal", root.getString("app"))
        assertEquals("hi-IN", root.getString("selectedLanguage"))
    }

    @Test
    fun exportToJsonIncludesSecretsOnlyWhenExplicitlyRequested() {
        val prefs = UserPreferences(
            cloudApiKey = "AIzaSyExplicitExportKey",
            huggingFaceToken = "hf_ExplicitExportToken"
        )

        val exportedJson = SettingsExportHelper.exportToJson(prefs, includeSecrets = true)
        val root = JSONObject(exportedJson)

        assertFalse(root.getBoolean("secretsStripped"))
        assertEquals("AIzaSyExplicitExportKey", root.getString("cloudApiKey"))
        assertEquals("hf_ExplicitExportToken", root.getString("huggingFaceToken"))
    }

    @Test
    fun importFromJsonNormalizesRetiredGeminiModelsToFlashLite() {
        val retiredOneFiveFlash = "gemini-1." + "5-flash"
        val retiredOneFivePro = "gemini-1." + "5-pro"
        val retiredTwoZero = "gemini-2." + "0-flash"

        for (retired in listOf(retiredOneFiveFlash, retiredOneFivePro, retiredTwoZero, "")) {
            val payload = JSONObject().apply {
                put("cloudModelName", retired)
                put("selectedLanguage", "en-IN")
            }.toString()

            val imported = SettingsExportHelper.importFromJson(payload)
            assertNotNull("Expected valid import for model '$retired'", imported)
            assertEquals(
                SettingsExportHelper.DEFAULT_CLOUD_MODEL,
                imported!!.cloudModelName
            )
            assertEquals("en-IN", imported.selectedLanguage)
        }

        val currentPayload = JSONObject().apply {
            put("cloudModelName", "gemini-3.5-flash")
        }.toString()
        val importedCurrent = SettingsExportHelper.importFromJson(currentPayload)
        assertEquals("gemini-3.5-flash", importedCurrent?.cloudModelName)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, importedCurrent?.selectedSttModel)
        assertEquals("hi", importedCurrent?.aiLanguage)
        assertTrue(importedCurrent?.allowBackgroundBotListening == true)
        assertFalse(importedCurrent?.muteRecognizerBeepsAfterFirstStart == true)
    }

    @Test
    fun exportAndImportRoundTripsMuteRecognizerBeepsToggle() {
        val prefs = UserPreferences(
            muteRecognizerBeepsAfterFirstStart = true,
            allowBackgroundBotListening = false
        )
        val json = SettingsExportHelper.exportToJson(prefs)
        val restored = SettingsExportHelper.importFromJson(json)
        assertNotNull(restored)
        assertTrue(restored!!.muteRecognizerBeepsAfterFirstStart)
        assertFalse(restored.allowBackgroundBotListening)
    }

    @Test
    fun exportAndImportRoundTripsOverlayAppearanceAndCaptureSpeakToggle() {
        val prefs = UserPreferences(
            autoSpeakOnScreenCapture = true,
            screenCaptureDefaultMode = UserPreferences.SCREEN_CAPTURE_MODE_MEDIA_PROJECTION,
            captureOverlayCenterColorHex = "#1E1B4B",
            captureOverlayBorderColorHex = "#10B981",
            captureOverlayOpacity = 0.65f
        )
        val json = SettingsExportHelper.exportToJson(prefs)
        val restored = SettingsExportHelper.importFromJson(json)
        assertNotNull(restored)
        assertTrue(restored!!.autoSpeakOnScreenCapture)
        assertEquals(UserPreferences.SCREEN_CAPTURE_MODE_MEDIA_PROJECTION, restored.screenCaptureDefaultMode)
        assertEquals("#1E1B4B", restored.captureOverlayCenterColorHex)
        assertEquals("#10B981", restored.captureOverlayBorderColorHex)
        assertEquals(0.65f, restored.captureOverlayOpacity, 0.001f)

        // Verify clamping to 0.0f..0.85f on import
        val overMaxJson = JSONObject(json).apply { put("captureOverlayOpacity", 0.99) }.toString()
        val clamped = SettingsExportHelper.importFromJson(overMaxJson)
        assertEquals(0.85f, clamped!!.captureOverlayOpacity, 0.001f)
    }
}
