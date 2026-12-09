package com.madhumangal.ui.screens

import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.permissions.PermissionQuickStateEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstLaunchWizardReducerTest {

    @Test
    fun `initial state defaults to PERMISSIONS step with English app and Hindi bot`() {
        val state = FirstLaunchWizardReducer.initial(initialIsHindi = false)
        assertEquals(FirstLaunchStep.PERMISSIONS, state.step)
        assertEquals("en", state.appLanguage)
        assertEquals("hi", state.botLanguage)
    }

    @Test
    fun `2-page transitions require compulsory permissions to advance and allow Back`() {
        val missingMic = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = false,
            isDefaultAssistant = true,
            hasNotifications = true,
            hasOverlay = true,
            isBatteryUnrestricted = true
        )
        val initial = FirstLaunchWizardReducer.initial()
        val blocked = FirstLaunchWizardReducer.goToSettings(initial, missingMic)
        assertEquals(FirstLaunchStep.PERMISSIONS, blocked.step)
        assertFalse(FirstLaunchWizardReducer.canContinueToSettings(missingMic))
        assertFalse(FirstLaunchWizardReducer.canSkip(initial, missingMic))

        val micGranted = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = true,
            isDefaultAssistant = false,
            hasNotifications = false,
            hasOverlay = false,
            isBatteryUnrestricted = false
        )
        val settingsPage = FirstLaunchWizardReducer.goToSettings(initial, micGranted)
        assertEquals(FirstLaunchStep.SETTINGS, settingsPage.step)
        assertTrue(FirstLaunchWizardReducer.canContinueToSettings(micGranted))
        assertTrue(FirstLaunchWizardReducer.canSkip(initial, micGranted))

        val backToPermissions = FirstLaunchWizardReducer.goBackToPermissions(settingsPage)
        assertEquals(FirstLaunchStep.PERMISSIONS, backToPermissions.step)
    }

    @Test
    fun `buildCompletion always selects Google SpeechRecognizer with zero Vosk or telemetry prompts`() {
        val state = FirstLaunchWizardReducer.selectBotLanguage(
            FirstLaunchWizardReducer.selectAppLanguage(FirstLaunchWizardReducer.initial(), "en"),
            "hi"
        )
        val completion = FirstLaunchWizardReducer.buildCompletion(state)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, completion.selectedSttModel)
        assertEquals("en", completion.appLanguage)
        assertEquals("hi", completion.aiLanguage)
        assertEquals("hi-IN", completion.speechLanguage)
    }
}
