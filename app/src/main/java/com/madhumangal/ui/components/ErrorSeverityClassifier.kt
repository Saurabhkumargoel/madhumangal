package com.madhumangal.ui.components

import androidx.compose.ui.graphics.Color

enum class BannerSeverity {
    ERROR,
    WARNING,
    SUCCESS,
    NEUTRAL
}

/**
 * Classifies status/banner/log messages into semantic severities so failure states
 * always render in Error Red (`#EF4444`) and never inherit green/success styling.
 */
object ErrorSeverityClassifier {

    val ErrorRed = Color(0xFFEF4444)
    val ErrorSurfaceTint = Color(0xFFEF4444).copy(alpha = 0.14f)
    val WarningAmber = Color(0xFFF59E0B)
    val SuccessGreen = Color(0xFF10B981)

    private val ERROR_TOKENS = listOf(
        "[error]",
        "failed",
        "error",
        "denied",
        "eacces",
        "not downloaded",
        "not installed",
        "missing",
        "unavailable",
        "blocked",
        "contention",
        "❌"
    )

    private val WARNING_TOKENS = listOf(
        "warning",
        "paused",
        "degraded",
        "⚠️"
    )

    private val SUCCESS_TOKENS = listOf(
        "passed",
        "downloaded",
        "ready",
        "saved",
        "installed",
        "complete",
        "✅"
    )

    fun classify(
        text: String,
        explicitError: Boolean = false,
        explicitSuccess: Boolean = false
    ): BannerSeverity {
        if (explicitError) return BannerSeverity.ERROR
        val normalized = text.trim().lowercase()
        if (normalized.isNotEmpty() && ERROR_TOKENS.any { normalized.contains(it) }) {
            return BannerSeverity.ERROR
        }
        if (normalized.isNotEmpty() && WARNING_TOKENS.any { normalized.contains(it) }) {
            return BannerSeverity.WARNING
        }
        if (explicitSuccess) return BannerSeverity.SUCCESS
        if (normalized.isNotEmpty() && SUCCESS_TOKENS.any { normalized.contains(it) }) {
            return BannerSeverity.SUCCESS
        }
        return BannerSeverity.NEUTRAL
    }

    fun isError(text: String): Boolean = classify(text) == BannerSeverity.ERROR
}
