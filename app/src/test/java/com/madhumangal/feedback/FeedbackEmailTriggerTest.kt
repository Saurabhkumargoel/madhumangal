package com.madhumangal.feedback

import com.madhumangal.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackEmailTriggerTest {

    @Test
    fun `buildMailtoUriString uses single BuildConfig FEEDBACK_EMAIL and preserves at-sign`() {
        assertTrue(BuildConfig.FEEDBACK_EMAIL.contains("@"))
        val uriString = FeedbackEmailTrigger.buildMailtoUriString(
            subject = "Bug Report",
            body = "Line 1\nLine 2",
        )
        assertTrue(
            "Expected mailto:${BuildConfig.FEEDBACK_EMAIL}? prefix, got: $uriString",
            uriString.startsWith("mailto:${BuildConfig.FEEDBACK_EMAIL}?"),
        )
        assertEquals(
            "mailto:${BuildConfig.FEEDBACK_EMAIL}?subject=Bug%20Report&body=Line%201%0ALine%202",
            uriString,
        )
        assertFalse(uriString.contains("+"))
    }

    @Test
    fun `buildMailtoUriString encodes special characters in local domain and query`() {
        val uriString = FeedbackEmailTrigger.buildMailtoUriString(
            recipient = "user+tag@example.org",
            subject = "Feature Idea: Whisper & Vosk",
            body = "Add 100% offline model?",
        )
        assertTrue(uriString.startsWith("mailto:user%2Btag@example.org?"))
        assertTrue(uriString.contains("subject=Feature%20Idea%3A%20Whisper%20%26%20Vosk"))
        assertTrue(uriString.contains("body=Add%20100%25%20offline%20model%3F"))
    }

    @Test
    fun `buildMailtoUriString rejects invalid email addresses`() {
        assertThrows(IllegalArgumentException::class.java) {
            FeedbackEmailTrigger.buildMailtoUriString("invalid-email", "Subj", "Body")
        }
        assertThrows(IllegalArgumentException::class.java) {
            FeedbackEmailTrigger.buildMailtoUriString("@example.com", "Subj", "Body")
        }
        assertThrows(IllegalArgumentException::class.java) {
            FeedbackEmailTrigger.buildMailtoUriString("a@b@c.com", "Subj", "Body")
        }
    }

    @Test
    fun `buildFormattedBody respects opt-in device info and excludes PII`() {
        val withoutInfo = FeedbackEmailTrigger.buildFormattedBody(
            category = FeedbackCategory.PLUGIN,
            message = "  Add Matrix bridge plugin.  ",
            includeDeviceInfo = false,
        )
        assertEquals("[Plugin Request]\nAdd Matrix bridge plugin.", withoutInfo)

        val withInfo = FeedbackEmailTrigger.buildFormattedBody(
            category = FeedbackCategory.FEATURE,
            message = "Support custom hotkeys.",
            includeDeviceInfo = true,
        )
        assertTrue(withInfo.contains("[Feature Idea]"))
        assertTrue(withInfo.contains(BuildConfig.APPLICATION_ID))
        assertTrue(withInfo.contains("Android API:"))
        assertFalse(withInfo.contains("IMEI", ignoreCase = true))
        assertFalse(withInfo.contains("android_id", ignoreCase = true))
    }

    @Test
    fun `buildGitHubIssueUrl pre-fills title and body with query encoding`() {
        val url = FeedbackEmailTrigger.buildGitHubIssueUrl(
            category = FeedbackCategory.BUG,
            message = "Audio stops on screen off",
            includeDeviceInfo = false,
        )
        assertTrue(url.startsWith("${FeedbackEmailTrigger.GITHUB_NEW_ISSUE_URL}?title="))
        assertTrue(url.contains("Bug%20Report"))
        assertTrue(url.contains("&body=%5BBug%20Report%5D%0AAudio%20stops%20on%20screen%20off"))
    }

    @Test
    fun `categories and telegram community url match specification`() {
        assertEquals(
            listOf("Feature Idea", "Bug Report", "Plugin Request"),
            FeedbackCategory.entries.map { it.label },
        )
        assertEquals("https://t.me/fossrevive", FeedbackEmailTrigger.TELEGRAM_COMMUNITY_URL)
    }
}
