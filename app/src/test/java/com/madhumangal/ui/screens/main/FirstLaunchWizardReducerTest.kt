package com.madhumangal.ui.screens

import com.madhumangal.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class FirstLaunchWizardReducerTest {

    @Test
    fun `initial state defaults to single clean SETUP step with English app and Hindi bot`() {
        val state = FirstLaunchWizardReducer.initial(initialIsHindi = false)
        assertEquals(FirstLaunchStep.SETUP, state.step)
        assertEquals("en", state.appLanguage)
        assertEquals("hi", state.botLanguage)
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
