package com.madhumangal.ui.screens

import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.permissions.AppPermissionId
import com.madhumangal.ui.permissions.PermissionQuickStateEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstLaunchWizardStateTest {

    @Test(timeout = 15_000)
    fun `fresh install defaults to Smart Mode, English app, Hindi bot, Google STT, and always-active listening`() {
        val prefs = UserPreferences()
        assertEquals(SettingsMode.SMART, prefs.settingsMode)
        assertEquals(listOf(MainTab.HOME, MainTab.SETTINGS), resolveVisibleTabs(prefs))
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, prefs.selectedSttModel)
        assertEquals("en", prefs.appLanguage)
        assertEquals("hi", prefs.aiLanguage)
        assertEquals("Madhu", prefs.customBotName)
        assertTrue(prefs.allowBackgroundBotListening)
        assertFalse(prefs.muteRecognizerBeepsAfterFirstStart)

        val initial = FirstLaunchWizardReducer.initial(initialIsHindi = false)
        assertEquals(FirstLaunchStep.SETUP, initial.step)
        assertEquals("en", initial.appLanguage)
        assertEquals("hi", initial.botLanguage)
        assertEquals("Madhu", initial.assistantName)
        assertEquals("REPLY", initial.operatingMode)
    }

    @Test(timeout = 15_000)
    fun `clean setup has single step with zero Vosk download or telemetry steps`() {
        assertEquals(1, FirstLaunchStep.entries.size)
        assertEquals(FirstLaunchStep.SETUP, FirstLaunchStep.entries.single())

        val completion = FirstLaunchWizardReducer.buildCompletion(FirstLaunchWizardReducer.initial())
        assertEquals("en", completion.appLanguage)
        assertEquals("hi", completion.aiLanguage)
        assertEquals("hi-IN", completion.speechLanguage)
        assertEquals("Madhu", completion.assistantName)
        assertEquals(SettingsMode.SMART, completion.settingsMode)
        assertEquals("REPLY", completion.operatingMode)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, completion.selectedSttModel)
    }

    @Test(timeout = 15_000)
    fun `changing App Language and Bot Language independently updates completion cleanly`() {
        var state = FirstLaunchWizardReducer.initial()
        state = FirstLaunchWizardReducer.selectAppLanguage(state, "hi")
        state = FirstLaunchWizardReducer.selectBotLanguage(state, "en")
        state = FirstLaunchWizardReducer.updateAssistantName(state, "  Jarvis  ")
        state = FirstLaunchWizardReducer.selectOperatingMode(state, "interrupt")

        val completion = FirstLaunchWizardReducer.buildCompletion(state)
        assertEquals("hi", completion.appLanguage)
        assertEquals("en", completion.aiLanguage)
        assertEquals("en-IN", completion.speechLanguage)
        assertEquals("Jarvis", completion.assistantName)
        assertEquals("INTERRUPT", completion.operatingMode)
        assertEquals(SettingsMode.SMART, completion.settingsMode)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, completion.selectedSttModel)
        assertFalse(completion.selectedSttModel.contains("vosk", ignoreCase = true))
        assertFalse(completion.selectedSttModel.contains("sherpa", ignoreCase = true))
    }

    @Test(timeout = 15_000)
    fun `blank wake name and invalid operating mode fall back safely`() {
        var state = FirstLaunchWizardReducer.initial()
        state = FirstLaunchWizardReducer.updateAssistantName(state, "   ")
        state = FirstLaunchWizardReducer.selectOperatingMode(state, "UNKNOWN_MODE")
        state = FirstLaunchWizardReducer.selectAppLanguage(state, "xx")
        state = FirstLaunchWizardReducer.selectBotLanguage(state, "zz")

        val completion = FirstLaunchWizardReducer.buildCompletion(state)
        assertEquals("Madhu", completion.assistantName)
        assertEquals("REPLY", completion.operatingMode)
        assertEquals("en", completion.appLanguage)
        assertEquals("hi", completion.aiLanguage)
    }

    @Test(timeout = 15_000)
    fun `optional and ungranted permissions never block Proceed or Skip`() {
        val allUngranted = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = false,
            isDefaultAssistant = false,
            hasNotifications = false,
            hasOverlay = false,
            isBatteryUnrestricted = false,
            hasCalendar = false,
            isAccessibilityEnabled = false
        )
        var state = FirstLaunchWizardReducer.initial()
        // Deselect every permission including Microphone
        state = FirstLaunchWizardReducer.setPermissionSelected(state, AppPermissionId.MICROPHONE, false)
        assertTrue(state.selectedPermissions.isEmpty())
        assertTrue(FirstLaunchWizardReducer.canProceed(state, allUngranted))
        assertTrue(FirstLaunchWizardReducer.canSkip(state))

        val skipCompletion = FirstLaunchWizardReducer.buildSkipCompletion(state)
        assertEquals("en", skipCompletion.appLanguage)
        assertEquals("hi", skipCompletion.aiLanguage)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, skipCompletion.selectedSttModel)
        assertEquals(SettingsMode.SMART, skipCompletion.settingsMode)
    }

    @Test(timeout = 15_000)
    fun `permissionsToRequestOnProceed returns only selected and ungranted permissions`() {
        val quickState = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = true,
            isDefaultAssistant = false,
            hasNotifications = false,
            hasOverlay = true,
            isBatteryUnrestricted = false
        )
        var state = FirstLaunchWizardReducer.initial()
        state = FirstLaunchWizardReducer.togglePermissionSelection(state, AppPermissionId.DEFAULT_ASSISTANT)
        state = FirstLaunchWizardReducer.togglePermissionSelection(state, AppPermissionId.NOTIFICATIONS)
        state = FirstLaunchWizardReducer.togglePermissionSelection(state, AppPermissionId.OVERLAY)

        val toRequest = FirstLaunchWizardReducer.permissionsToRequestOnProceed(state, quickState)
        // MICROPHONE and OVERLAY are already granted, so only DEFAULT_ASSISTANT and NOTIFICATIONS remain
        assertEquals(
            setOf(AppPermissionId.DEFAULT_ASSISTANT, AppPermissionId.NOTIFICATIONS),
            toRequest
        )
    }
}
