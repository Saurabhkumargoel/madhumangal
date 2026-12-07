package com.madhumangal.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstLaunchWizardReducerTest {

    @Test
    fun `initial state defaults shareCommunityPatterns to false`() {
        val state = FirstLaunchWizardReducer.initial(initialIsHindi = false)
        assertEquals(FirstLaunchStep.LANGUAGE_AND_NAME, state.step)
        assertFalse(state.shareCommunityPatterns)
    }

    @Test
    fun `wizard advances through all four steps including bhiksha`() {
        var state = FirstLaunchWizardReducer.initial()
        state = FirstLaunchWizardReducer.goNext(state)
        assertEquals(FirstLaunchStep.OFFLINE_MODEL, state.step)

        state = FirstLaunchWizardReducer.goNext(state)
        assertEquals(FirstLaunchStep.READY_AND_MODE, state.step)

        state = FirstLaunchWizardReducer.goNext(state)
        assertEquals(FirstLaunchStep.COMMUNITY_BHIKSHA, state.step)

        state = FirstLaunchWizardReducer.goBack(state)
        assertEquals(FirstLaunchStep.READY_AND_MODE, state.step)
    }

    @Test
    fun `buildCompletion preserves bhiksha opt-in flag`() {
        val state = FirstLaunchWizardReducer.setShareCommunityPatterns(
            FirstLaunchWizardReducer.initial(),
            enabled = true
        )
        val completion = FirstLaunchWizardReducer.buildCompletion(state, isOfflineModelReady = false)
        assertTrue(completion.shareCommunityPatterns)
    }
}
