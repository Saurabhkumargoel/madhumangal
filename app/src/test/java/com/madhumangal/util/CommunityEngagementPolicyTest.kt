package com.madhumangal.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CommunityEngagementPolicyTest {

    private val dayMs = CommunityEngagementPolicy.DAY_MS
    private val installMs = 1_000_000_000L

    private fun baseSnapshot(
        completedSessions: Int = 0,
        feedbackDismissedPermanently: Boolean = false,
        feedbackShownAtMs: Long = 0L,
        feedbackCooldownUntilMs: Long = 0L,
        supportDismissedPermanently: Boolean = false,
        supportShownAtMs: Long = 0L
    ) = EngagementSnapshot(
        firstInstallMs = installMs,
        completedSessions = completedSessions,
        feedbackDismissedPermanently = feedbackDismissedPermanently,
        feedbackShownAtMs = feedbackShownAtMs,
        feedbackCooldownUntilMs = feedbackCooldownUntilMs,
        supportDismissedPermanently = supportDismissedPermanently,
        supportShownAtMs = supportShownAtMs
    )

    @Test
    fun `never shows during onboarding or active voice`() {
        val snap = baseSnapshot(completedSessions = 20)
        val now = installMs + 20 * dayMs
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(snap, now, isOnboardingActive = true, isVoiceOrRecordingActive = false)
        )
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(snap, now, isOnboardingActive = false, isVoiceOrRecordingActive = true)
        )
    }

    @Test
    fun `feedback prompt requires 3 days and 5 sessions`() {
        val tooEarly = installMs + 2 * dayMs
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(baseSnapshot(completedSessions = 5), tooEarly, false, false)
        )

        val enoughDays = installMs + 3 * dayMs
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(baseSnapshot(completedSessions = 4), enoughDays, false, false)
        )

        assertEquals(
            EngagementPromptType.FEEDBACK,
            CommunityEngagementPolicy.evaluatePrompt(baseSnapshot(completedSessions = 5), enoughDays, false, false)
        )
    }

    @Test
    fun `feedback respects permanent dismiss and 30 day cooldown`() {
        val now = installMs + 10 * dayMs
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(
                baseSnapshot(completedSessions = 10, feedbackDismissedPermanently = true),
                now,
                false,
                false
            )
        )
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(
                baseSnapshot(completedSessions = 10, feedbackCooldownUntilMs = now + dayMs),
                now,
                false,
                false
            )
        )
    }

    @Test
    fun `support prompt requires 14 days 15 sessions and 30 day gap after feedback`() {
        val feedbackShownAt = installMs + 3 * dayMs
        val day15 = installMs + 15 * dayMs
        // Within 30 days of feedback -> NONE
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(
                baseSnapshot(
                    completedSessions = 20,
                    feedbackDismissedPermanently = true,
                    feedbackShownAtMs = feedbackShownAt
                ),
                day15,
                false,
                false
            )
        )

        // 30 days after feedback -> SUPPORT
        val day34 = feedbackShownAt + 30 * dayMs
        assertEquals(
            EngagementPromptType.SUPPORT,
            CommunityEngagementPolicy.evaluatePrompt(
                baseSnapshot(
                    completedSessions = 20,
                    feedbackDismissedPermanently = true,
                    feedbackShownAtMs = feedbackShownAt
                ),
                day34,
                false,
                false
            )
        )

        // Permanent dismiss blocks support
        assertEquals(
            EngagementPromptType.NONE,
            CommunityEngagementPolicy.evaluatePrompt(
                baseSnapshot(
                    completedSessions = 20,
                    feedbackDismissedPermanently = true,
                    feedbackShownAtMs = feedbackShownAt,
                    supportDismissedPermanently = true
                ),
                day34,
                false,
                false
            )
        )
    }
}
