package com.madhumangal.feedback

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.madhumangal.BuildConfig
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class FeedbackCategory(val label: String, val labelHi: String) {
    FEATURE("Feature Idea", "फ़ीचर सुझाव"),
    BUG("Bug Report", "बग रिपोर्ट"),
    PLUGIN("Plugin Request", "प्लगइन अनुरोध"),
}

sealed interface FeedbackLaunchResult {
    data object Launched : FeedbackLaunchResult
    data object ClipboardFallback : FeedbackLaunchResult
    data object NoHandlerFound : FeedbackLaunchResult
    data object EmptyMessage : FeedbackLaunchResult
}

/**
 * Zero-permission mailto: and external handoff trigger using the single BuildConfig.FEEDBACK_EMAIL
 * configuration variable and optional non-PII device diagnostics.
 */
object FeedbackEmailTrigger {

    const val TELEGRAM_COMMUNITY_URL = "https://t.me/fossrevive"
    const val GITHUB_NEW_ISSUE_URL = "https://github.com/Saurabhkumargoel/madhumangal/issues/new"

    fun formatNonPiiDeviceInfo(
        appId: String = BuildConfig.APPLICATION_ID,
        versionName: String = BuildConfig.VERSION_NAME,
        versionCode: Int = BuildConfig.VERSION_CODE,
        sdkInt: Int = Build.VERSION.SDK_INT,
        manufacturer: String? = Build.MANUFACTURER,
        model: String? = Build.MODEL,
    ): String = buildString {
        val deviceLabel = "${manufacturer.orEmpty().trim()} ${model.orEmpty().trim()}".trim()
            .ifEmpty { "Unknown" }
        appendLine("--- Non-PII Diagnostics ---")
        appendLine("App: $appId v$versionName ($versionCode)")
        appendLine("Android API: $sdkInt")
        append("Device: $deviceLabel")
    }

    fun buildFormattedBody(
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
        deviceInfoProvider: () -> String = { formatNonPiiDeviceInfo() },
    ): String {
        val clean = message.trim()
        return buildString {
            appendLine("[${category.label}]")
            append(clean)
            if (includeDeviceInfo) {
                appendLine()
                appendLine()
                append(deviceInfoProvider())
            }
        }
    }

    internal fun encodeQueryComponent(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun buildMailtoUriString(
        recipient: String = BuildConfig.FEEDBACK_EMAIL,
        subject: String,
        body: String,
    ): String {
        val cleanRecipient = recipient.trim()
        val atIndex = cleanRecipient.indexOf('@')
        require(
            atIndex > 0 &&
                atIndex < cleanRecipient.lastIndex &&
                cleanRecipient.indexOf('@', atIndex + 1) == -1
        ) {
            "Invalid feedback recipient email"
        }
        val localPart = encodeQueryComponent(cleanRecipient.substring(0, atIndex))
        val domainPart = encodeQueryComponent(cleanRecipient.substring(atIndex + 1))
        val encodedSubject = encodeQueryComponent(subject)
        val encodedBody = encodeQueryComponent(body)
        return "mailto:$localPart@$domainPart?subject=$encodedSubject&body=$encodedBody"
    }

    fun buildGitHubIssueUrl(
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
        baseIssueUrl: String = GITHUB_NEW_ISSUE_URL,
        versionName: String = BuildConfig.VERSION_NAME,
        deviceInfoProvider: () -> String = { formatNonPiiDeviceInfo() },
    ): String {
        val title = "[${category.label}] (v$versionName)"
        val body = buildFormattedBody(category, message, includeDeviceInfo, deviceInfoProvider)
        return "$baseIssueUrl?title=${encodeQueryComponent(title)}&body=${encodeQueryComponent(body)}"
    }

    fun buildEmailIntent(
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
        recipient: String = BuildConfig.FEEDBACK_EMAIL,
    ): Intent {
        val subject = "[Madhumangal] ${category.label} (v${BuildConfig.VERSION_NAME})"
        val body = buildFormattedBody(category, message, includeDeviceInfo)
        val mailtoUri = Uri.parse(buildMailtoUriString(recipient, subject, body))
        return Intent(Intent.ACTION_SENDTO, mailtoUri)
    }

    fun launchEmail(
        context: Context,
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
        recipient: String = BuildConfig.FEEDBACK_EMAIL,
    ): FeedbackLaunchResult {
        if (message.isBlank()) return FeedbackLaunchResult.EmptyMessage
        val intent = buildEmailIntent(category, message, includeDeviceInfo, recipient).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return when (launchExternal(context, intent)) {
            FeedbackLaunchResult.Launched -> FeedbackLaunchResult.Launched
            else -> {
                val subject = "[Madhumangal] ${category.label} (v${BuildConfig.VERSION_NAME})"
                val body = buildFormattedBody(category, message, includeDeviceInfo)
                val fallbackText = "To: ${recipient.trim()}\nSubject: $subject\n\n$body"
                if (copyText(context, "Madhumangal Feedback", fallbackText)) {
                    FeedbackLaunchResult.ClipboardFallback
                } else {
                    FeedbackLaunchResult.NoHandlerFound
                }
            }
        }
    }

    fun launchTelegramCommunity(
        context: Context,
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
    ): FeedbackLaunchResult {
        if (message.isNotBlank()) {
            copySuggestionDraft(context, category, message, includeDeviceInfo)
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_COMMUNITY_URL))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchExternal(context, intent)
    }

    fun launchGitHubIssue(
        context: Context,
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
    ): FeedbackLaunchResult {
        if (message.isBlank()) return FeedbackLaunchResult.EmptyMessage
        val url = buildGitHubIssueUrl(category, message, includeDeviceInfo)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchExternal(context, intent)
    }

    fun copySuggestionDraft(
        context: Context,
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
    ): Boolean {
        if (message.isBlank()) return false
        val body = buildFormattedBody(category, message, includeDeviceInfo)
        return copyText(context, "Madhumangal Feedback", body)
    }

    private fun copyText(context: Context, label: String, text: String): Boolean {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        return true
    }

    private fun launchExternal(context: Context, intent: Intent): FeedbackLaunchResult {
        return try {
            context.startActivity(intent)
            FeedbackLaunchResult.Launched
        } catch (_: ActivityNotFoundException) {
            FeedbackLaunchResult.NoHandlerFound
        } catch (_: SecurityException) {
            FeedbackLaunchResult.NoHandlerFound
        }
    }
}
