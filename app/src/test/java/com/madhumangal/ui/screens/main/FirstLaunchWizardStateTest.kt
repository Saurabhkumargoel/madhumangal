package com.madhumangal.ui.screens

import com.madhumangal.data.SettingsMode
import com.madhumangal.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstLaunchWizardStateTest {

    @Test(timeout = 15_000)
    fun `fresh install defaults to Smart Mode with 2-tab navigation and Madhumangal wake name`() {
        val prefs = UserPreferences()
        assertEquals(SettingsMode.SMART, prefs.settingsMode)
        assertEquals(listOf(MainTab.HOME, MainTab.SETTINGS), resolveVisibleTabs(prefs))

        val initial = FirstLaunchWizardReducer.initial(initialIsHindi = false)
        assertEquals(FirstLaunchStep.LANGUAGE_AND_NAME, initial.step)
        assertEquals("Madhumangal", initial.assistantName)
        assertEquals("REPLY", initial.operatingMode)
        assertFalse(initial.useOfflineVosk)
        assertFalse(initial.skippedOfflineDownload)
    }

    @Test(timeout = 15_000)
    fun `wizard step transitions advance and rewind across all 4 steps`() {
        val step1 = FirstLaunchWizardReducer.initial()
        assertEquals(FirstLaunchStep.LANGUAGE_AND_NAME, step1.step)
        assertEquals(FirstLaunchStep.LANGUAGE_AND_NAME, FirstLaunchWizardReducer.goBack(step1).step)

        val step2 = FirstLaunchWizardReducer.goNext(step1)
        assertEquals(FirstLaunchStep.OFFLINE_MODEL, step2.step)
        assertEquals(FirstLaunchStep.LANGUAGE_AND_NAME, FirstLaunchWizardReducer.goBack(step2).step)

        val step3 = FirstLaunchWizardReducer.goNext(step2)
        assertEquals(FirstLaunchStep.READY_AND_MODE, step3.step)
        assertEquals(FirstLaunchStep.OFFLINE_MODEL, FirstLaunchWizardReducer.goBack(step3).step)

        val step4 = FirstLaunchWizardReducer.goNext(step3)
        assertEquals(FirstLaunchStep.COMMUNITY_BHIKSHA, step4.step)
        assertEquals(FirstLaunchStep.COMMUNITY_BHIKSHA, FirstLaunchWizardReducer.goNext(step4).step)
        assertEquals(FirstLaunchStep.READY_AND_MODE, FirstLaunchWizardReducer.goBack(step4).step)
    }

    @Test(timeout = 15_000)
    fun `skip download selects System STT and advances to Step 3 immediately`() {
        var state = FirstLaunchWizardReducer.initial()
        state = FirstLaunchWizardReducer.selectLanguage(state, "hinglish")
        state = FirstLaunchWizardReducer.updateAssistantName(state, "   ")
        state = FirstLaunchWizardReducer.goNext(state)
        state = FirstLaunchWizardReducer.markOfflineModelRequested(state)

        state = FirstLaunchWizardReducer.skipOfflineModelAndAdvance(state)
        assertEquals(FirstLaunchStep.READY_AND_MODE, state.step)
        assertTrue(state.skippedOfflineDownload)
        assertFalse(state.useOfflineVosk)

        val completion = FirstLaunchWizardReducer.buildCompletion(state, isOfflineModelReady = false)
        assertEquals("en", completion.appLanguage)
        assertEquals("hinglish", completion.aiLanguage)
        assertEquals("hi-IN", completion.speechLanguage)
        assertEquals("Madhumangal", completion.assistantName)
        assertEquals(SettingsMode.SMART, completion.settingsMode)
        assertEquals(UserPreferences.STT_MODEL_GOOGLE_SPEECH, completion.selectedSttModel)
    }

    @Test(timeout = 15_000)
    fun `offline Vosk path selects language-specific Vosk model and never Sherpa`() {
        var enState = FirstLaunchWizardReducer.initial()
        enState = FirstLaunchWizardReducer.selectLanguage(enState, "en")
        enState = FirstLaunchWizardReducer.updateAssistantName(enState, "  Jarvis  ")
        enState = FirstLaunchWizardReducer.goNext(enState)
        enState = FirstLaunchWizardReducer.markOfflineModelRequested(enState)
        enState = FirstLaunchWizardReducer.goNext(enState)
        enState = FirstLaunchWizardReducer.selectOperatingMode(enState, "interrupt")

        val enCompletion = FirstLaunchWizardReducer.buildCompletion(enState, isOfflineModelReady = true)
        assertEquals("en", enCompletion.appLanguage)
        assertEquals("en-IN", enCompletion.speechLanguage)
        assertEquals("Jarvis", enCompletion.assistantName)
        assertEquals("INTERRUPT", enCompletion.operatingMode)
        assertEquals(SettingsMode.SMART, enCompletion.settingsMode)
        assertEquals(UserPreferences.STT_MODEL_VOSK_EN_IN, enCompletion.selectedSttModel)
        assertFalse(enCompletion.selectedSttModel.contains("sherpa", ignoreCase = true))

        var hiState = FirstLaunchWizardReducer.selectLanguage(FirstLaunchWizardReducer.initial(), "hi")
        hiState = FirstLaunchWizardReducer.markOfflineModelRequested(hiState)
        hiState = FirstLaunchWizardReducer.selectOperatingMode(hiState, "record")
        val hiCompletion = FirstLaunchWizardReducer.buildCompletion(hiState, isOfflineModelReady = true)
        assertEquals("hi", hiCompletion.appLanguage)
        assertEquals("hi-IN", hiCompletion.speechLanguage)
        assertEquals("RECORD", hiCompletion.operatingMode)
        assertEquals(UserPreferences.STT_MODEL_VOSK_HINDI, hiCompletion.selectedSttModel)
    }

    @Test(timeout = 15_000)
    fun `invalid operating mode safely falls back to REPLY`() {
        val state = FirstLaunchWizardReducer.selectOperatingMode(
            FirstLaunchWizardReducer.initial(),
            "UNKNOWN_MODE"
        )
        assertEquals("REPLY", state.operatingMode)
    }
}
