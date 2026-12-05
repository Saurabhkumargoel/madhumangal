package com.madhumangal.plugins.telemetry

import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.WeekFields
import java.util.UUID

/**
 * Pure-Kotlin strict PII sanitizer and 7-day rotating ephemeral session ID manager.
 * Strips file paths, URIs, emails, phone numbers, bearer/API tokens, and transcript snippets.
 */
object TelemetryPiiScrubber {

    const val ROTATION_WINDOW_MS: Long = 7L * 24L * 60L * 60L * 1000L
    private const val DEFAULT_MAX_TEXT_LEN = 512
    private const val DEFAULT_MAX_STACK_LEN = 1500

    private val RE_WINDOWS_PATH = Regex("""[A-Za-z]:\\[^\s"',;\)\]]+""")
    private val RE_UNIX_PATH = Regex(
        """(?<![:\w])/(?:storage|sdcard|mnt|data|system|vendor|proc|tmp|var|home|Users|emulated)/[^\s"',;\)\]]*"""
    )
    private val RE_SCHEME_URI = Regex("""(?i)\b(?:content|file)://[^\s"',;\)\]]+""")
    private val RE_EMAIL = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val RE_BEARER = Regex("""(?i)\bBearer\s+[A-Za-z0-9\-._~+/]+=*""")
    private val RE_GOOGLE_KEY = Regex("""\bAIza[0-9A-Za-z\-_]{20,}\b""")
    private val RE_HF_TOKEN = Regex("""\bhf_[A-Za-z0-9]{16,}\b""")
    private val RE_OPENAI_TOKEN = Regex("""\bsk-[A-Za-z0-9\-_]{16,}\b""")
    private val RE_GITHUB_TOKEN = Regex("""\b(?:gh[pousr]_[A-Za-z0-9]{16,}|github_pat_[A-Za-z0-9_]{20,})\b""")
    private val RE_KEY_ASSIGNMENT = Regex(
        """(?i)\b(token|api_?key|authorization|secret|password)\s*([:=])\s*("[^"]*"|'[^']*'|[^\s,;\}\]]+)"""
    )
    private val RE_PHONE = Regex(
        """(?<!\d)(?:\+\d{1,3}[\s.\-]?)?(?:\(?\d{3,5}\)?[\s.\-]\d{3,5}[\s.\-]\d{4}|\+91[\s\-]?\d{10}|(?<![\d.:])\d{10,13}(?!\d))"""
    )
    private val RE_TRANSCRIPT_FIELD = Regex(
        """(?i)\b(transcript|utterance|spoken_?text|recognized_?text|prompt|user_?query|audio_?text)\s*([:=])\s*("[^"]*"|'[^']*'|[^\n;\}\]]+)"""
    )

    /** Returns an active ephemeral UUID, rotating cleanly whenever the 7-day epoch expiry elapses. */
    fun getOrRotateEphemeralId(
        store: TelemetryPreferenceStore,
        nowMs: Long = System.currentTimeMillis(),
        uuidProvider: () -> String = { UUID.randomUUID().toString() }
    ): EphemeralSessionId {
        val current = store.readEphemeralId()
        if (current != null && nowMs < current.expiresAtMs) {
            return current
        }
        val rotated = EphemeralSessionId(
            id = uuidProvider(),
            expiresAtMs = nowMs + ROTATION_WINDOW_MS
        )
        store.writeEphemeralId(rotated)
        return rotated
    }

    fun sanitizeText(raw: String, maxLength: Int = DEFAULT_MAX_TEXT_LEN): String {
        if (raw.isEmpty()) return ""
        var out = raw
        out = RE_TRANSCRIPT_FIELD.replace(out) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}[REDACTED_TRANSCRIPT]"
        }
        out = RE_BEARER.replace(out, "Bearer [REDACTED_TOKEN]")
        out = RE_GOOGLE_KEY.replace(out, "[REDACTED_KEY]")
        out = RE_HF_TOKEN.replace(out, "[REDACTED_TOKEN]")
        out = RE_OPENAI_TOKEN.replace(out, "[REDACTED_TOKEN]")
        out = RE_GITHUB_TOKEN.replace(out, "[REDACTED_TOKEN]")
        out = RE_KEY_ASSIGNMENT.replace(out) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}[REDACTED_TOKEN]"
        }
        out = RE_SCHEME_URI.replace(out, "[REDACTED_URI]")
        out = RE_WINDOWS_PATH.replace(out, "[REDACTED_PATH]")
        out = RE_UNIX_PATH.replace(out, "[REDACTED_PATH]")
        out = RE_EMAIL.replace(out, "[REDACTED_EMAIL]")
        out = RE_PHONE.replace(out, "[REDACTED_PHONE]")
        return if (out.length > maxLength) out.take(maxLength) + "…" else out
    }

    fun sanitizeStackTrace(throwable: Throwable, maxLength: Int = DEFAULT_MAX_STACK_LEN): String {
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        return sanitizeText(writer.toString(), maxLength = maxLength)
    }

    fun sanitizeFields(fields: Map<String, String>): Map<String, String> =
        fields.mapValues { (_, value) -> sanitizeText(value) }

    fun isoWeekBucket(timestampMs: Long): String {
        val date = Instant.ofEpochMilli(timestampMs).atZone(ZoneOffset.UTC).toLocalDate()
        val weekFields = WeekFields.ISO
        val weekYear = date.get(weekFields.weekBasedYear())
        val weekNum = date.get(weekFields.weekOfWeekBasedYear())
        return "%04d-W%02d".format(weekYear, weekNum)
    }
}
