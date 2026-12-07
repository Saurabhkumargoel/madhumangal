package com.madhumangal.util

import android.content.Context
import android.content.SharedPreferences

enum class EngagementPromptType {
    NONE,
    FEEDBACK,
    SUPPORT
}

data class EngagementSnapshot(
    val firstInstallMs: Long,
    val completedSessions: Int,
    val feedbackDismissedPermanently: Boolean,
    val feedbackShownAtMs: Long,
    val feedbackCooldownUntilMs: Long,
    val supportDismissedPermanently: Boolean,
    val supportShownAtMs: Long
)

/**
 * Pure-JVM policy for non-intrusive FOSS feedback and support prompts.
 * Zero trackers, zero Play Billing, zero Play Review SDK.
 */
object CommunityEngagementPolicy {
    const val DAY_MS: Long = 24L * 60L * 60L * 1000L
    const val FEEDBACK_MIN_DAYS: Long = 3L
    const val FEEDBACK_MIN_SESSIONS: Int = 5
    const val COOLDOWN_DAYS: Long = 30L
    const val SUPPORT_MIN_DAYS: Long = 14L
    const val SUPPORT_MIN_SESSIONS: Int = 15
    const val SUPPORT_MIN_GAP_DAYS: Long = 30L

    fun evaluatePrompt(
        snapshot: EngagementSnapshot,
        nowMs: Long,
        isOnboardingActive: Boolean,
        isVoiceOrRecordingActive: Boolean
    ): EngagementPromptType {
        if (isOnboardingActive || isVoiceOrRecordingActive) {
            return EngagementPromptType.NONE
        }

        val installedDurationMs = (nowMs - snapshot.firstInstallMs).coerceAtLeast(0L)
        val canShowFeedback = !snapshot.feedbackDismissedPermanently &&
            snapshot.feedbackShownAtMs == 0L &&
            nowMs >= snapshot.feedbackCooldownUntilMs &&
            installedDurationMs >= FEEDBACK_MIN_DAYS * DAY_MS &&
            snapshot.completedSessions >= FEEDBACK_MIN_SESSIONS

        if (canShowFeedback) {
            return EngagementPromptType.FEEDBACK
        }

        val gapSinceFeedbackOk = snapshot.feedbackShownAtMs == 0L ||
            (nowMs - snapshot.feedbackShownAtMs) >= SUPPORT_MIN_GAP_DAYS * DAY_MS

        val canShowSupport = !snapshot.supportDismissedPermanently &&
            snapshot.supportShownAtMs == 0L &&
            installedDurationMs >= SUPPORT_MIN_DAYS * DAY_MS &&
            snapshot.completedSessions >= SUPPORT_MIN_SESSIONS &&
            gapSinceFeedbackOk

        if (canShowSupport) {
            return EngagementPromptType.SUPPORT
        }

        return EngagementPromptType.NONE
    }
}

/**
 * Local SharedPreferences-backed manager for FOSS community engagement milestones.
 */
class CommunityEngagementManager(
    context: Context,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        if (prefs.getLong(KEY_FIRST_INSTALL_MS, 0L) == 0L) {
            prefs.edit().putLong(KEY_FIRST_INSTALL_MS, clockMs()).apply()
        }
    }

    fun recordCompletedSession() {
        val current = prefs.getInt(KEY_COMPLETED_SESSIONS, 0)
        prefs.edit().putInt(KEY_COMPLETED_SESSIONS, current + 1).apply()
    }

    fun evaluatePrompt(
        isOnboardingActive: Boolean,
        isVoiceOrRecordingActive: Boolean
    ): EngagementPromptType {
        return CommunityEngagementPolicy.evaluatePrompt(
            snapshot = readSnapshot(),
            nowMs = clockMs(),
            isOnboardingActive = isOnboardingActive,
            isVoiceOrRecordingActive = isVoiceOrRecordingActive
        )
    }

    fun markFeedbackShown() {
        prefs.edit().putLong(KEY_FEEDBACK_SHOWN_AT_MS, clockMs()).apply()
    }

    fun deferFeedbackMaybeLater() {
        val until = clockMs() + CommunityEngagementPolicy.COOLDOWN_DAYS * CommunityEngagementPolicy.DAY_MS
        prefs.edit()
            .putLong(KEY_FEEDBACK_COOLDOWN_UNTIL_MS, until)
            .putLong(KEY_FEEDBACK_SHOWN_AT_MS, clockMs())
            .apply()
    }

    fun dismissFeedbackPermanently() {
        prefs.edit()
            .putBoolean(KEY_FEEDBACK_DISMISSED_PERMANENTLY, true)
            .putLong(KEY_FEEDBACK_SHOWN_AT_MS, clockMs())
            .apply()
    }

    fun markSupportShown() {
        prefs.edit().putLong(KEY_SUPPORT_SHOWN_AT_MS, clockMs()).apply()
    }

    fun dismissSupportPermanently() {
        prefs.edit()
            .putBoolean(KEY_SUPPORT_DISMISSED_PERMANENTLY, true)
            .putLong(KEY_SUPPORT_SHOWN_AT_MS, clockMs())
            .apply()
    }

    private fun readSnapshot(): EngagementSnapshot = EngagementSnapshot(
        firstInstallMs = prefs.getLong(KEY_FIRST_INSTALL_MS, clockMs()),
        completedSessions = prefs.getInt(KEY_COMPLETED_SESSIONS, 0),
        feedbackDismissedPermanently = prefs.getBoolean(KEY_FEEDBACK_DISMISSED_PERMANENTLY, false),
        feedbackShownAtMs = prefs.getLong(KEY_FEEDBACK_SHOWN_AT_MS, 0L),
        feedbackCooldownUntilMs = prefs.getLong(KEY_FEEDBACK_COOLDOWN_UNTIL_MS, 0L),
        supportDismissedPermanently = prefs.getBoolean(KEY_SUPPORT_DISMISSED_PERMANENTLY, false),
        supportShownAtMs = prefs.getLong(KEY_SUPPORT_SHOWN_AT_MS, 0L)
    )

    companion object {
        private const val PREFS_NAME = "madhumangal_community_engagement"
        private const val KEY_FIRST_INSTALL_MS = "first_install_ms"
        private const val KEY_COMPLETED_SESSIONS = "completed_sessions"
        private const val KEY_FEEDBACK_DISMISSED_PERMANENTLY = "feedback_dismissed_permanently"
        private const val KEY_FEEDBACK_SHOWN_AT_MS = "feedback_shown_at_ms"
        private const val KEY_FEEDBACK_COOLDOWN_UNTIL_MS = "feedback_cooldown_until_ms"
        private const val KEY_SUPPORT_DISMISSED_PERMANENTLY = "support_dismissed_permanently"
        private const val KEY_SUPPORT_SHOWN_AT_MS = "support_shown_at_ms"
    }
}
