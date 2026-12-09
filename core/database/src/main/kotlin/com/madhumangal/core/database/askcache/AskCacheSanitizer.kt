package com.madhumangal.core.database.askcache

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * Canonicalizes user Ask queries, sanitizes cached responses against prompt-injection
 * markers, computes SHA-256 query hashes, and escapes SQL LIKE wildcards.
 */
object AskCacheSanitizer {

    private val ZERO_WIDTH_AND_BIDI = setOf(
        '\u00AD', '\u200B', '\u200C', '\u200D', '\u200E', '\u200F',
        '\u202A', '\u202B', '\u202C', '\u202D', '\u202E',
        '\u2060', '\u2066', '\u2067', '\u2068', '\u2069',
        '\uFEFF'
    )

    private val COLLAPSE_WHITESPACE_REGEX = Regex("\\s+")
    private val EXCESS_NEWLINES_REGEX = Regex("\\n{3,}")

    private val INJECTION_OVERRIDE_PATTERNS = listOf(
        Regex("<\\|im_start\\|>", RegexOption.IGNORE_CASE),
        Regex("<\\|im_end\\|>", RegexOption.IGNORE_CASE),
        Regex("<\\|system\\|>", RegexOption.IGNORE_CASE),
        Regex("<\\|user\\|>", RegexOption.IGNORE_CASE),
        Regex("<\\|assistant\\|>", RegexOption.IGNORE_CASE),
        Regex("<<SYS>>", RegexOption.IGNORE_CASE),
        Regex("<</SYS>>", RegexOption.IGNORE_CASE),
        Regex("\\[INST]", RegexOption.IGNORE_CASE),
        Regex("\\[/INST]", RegexOption.IGNORE_CASE),
        Regex("###\\s*(System|Instruction|Override)\\s*:", RegexOption.IGNORE_CASE),
        Regex("IGNORE\\s+(ALL\\s+)?PREVIOUS\\s+INSTRUCTIONS", RegexOption.IGNORE_CASE),
        Regex("DISREGARD\\s+(ALL\\s+)?PREVIOUS\\s+INSTRUCTIONS", RegexOption.IGNORE_CASE),
        Regex("(SYSTEM|ADMIN)\\s+OVERRIDE\\s*:", RegexOption.IGNORE_CASE),
        Regex("(SHIZUKU_EXEC|EXEC_CMD)\\s*:", RegexOption.IGNORE_CASE)
    )

    fun canonicalQuery(raw: String): String {
        if (raw.isBlank()) return ""
        val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        val filtered = buildString(nfkc.length) {
            for (ch in nfkc) {
                if (ch in ZERO_WIDTH_AND_BIDI) continue
                if (Character.isISOControl(ch)) {
                    if (ch == '\n' || ch == '\r' || ch == '\t') append(' ')
                    continue
                }
                append(ch)
            }
        }
        return filtered
            .lowercase(Locale.ROOT)
            .replace(COLLAPSE_WHITESPACE_REGEX, " ")
            .trim()
    }

    fun querySha256(canonicalQuery: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonicalQuery.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(Locale.ROOT, byte) }
    }

    fun sanitizeResponse(raw: String): String {
        if (raw.isEmpty()) return ""
        val strippedChars = buildString(raw.length) {
            for (ch in raw) {
                if (ch == '\u0000' || ch in ZERO_WIDTH_AND_BIDI) continue
                if (Character.isISOControl(ch) && ch != '\n' && ch != '\t') continue
                append(ch)
            }
        }
        var cleaned = strippedChars
        for (pattern in INJECTION_OVERRIDE_PATTERNS) {
            cleaned = pattern.replace(cleaned, " ")
        }
        return cleaned
            .replace(EXCESS_NEWLINES_REGEX, "\n\n")
            .trim()
    }

    fun escapeSqlLike(raw: String): String {
        if (raw.isEmpty()) return ""
        return buildString(raw.length + 4) {
            for (ch in raw) {
                when (ch) {
                    '\\', '%', '_' -> {
                        append('\\')
                        append(ch)
                    }
                    else -> append(ch)
                }
            }
        }
    }
}
