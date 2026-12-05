package com.madhumangal.plugins.voiceinterrupter

import java.text.Normalizer
import java.util.Locale
import java.util.regex.Pattern

/** Result of matching a dynamic wake name or alias inside an utterance. */
data class WakeMatch(
    val matchedToken: String,
    val strippedQuery: String
)

/** Result of matching a conversational dismissal phrase. */
data class DismissalMatch(
    val matchedPhrase: String
)

/**
 * Pure Unicode-safe wake word and dismissal matcher reading dynamic assistant names
 * and aliases without ASCII word-boundary anchors around Devanagari tokens.
 */
object DynamicWakeWordMatcher {

    val DISMISSAL_PHRASES: List<String> = listOf(
        "बाय",
        "बस करो",
        "बस",
        "चुप",
        "अलविदा",
        "bye",
        "stop",
        "quiet"
    )

    private const val BOUNDARY_PREFIX = "(?:^|[\\s,।.!?\\-]+)"
    private const val BOUNDARY_SUFFIX = "(?=$|[\\s,।.!?\\-])"
    private const val OPTIONAL_GREETING_PREFIX = "(?:(?:hey|hello|ok|हे)\\s+)?"
    private const val REGEX_FLAGS = Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE

    fun normalizeUnicode(text: String): String {
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
        return nfc.replace(WHITESPACE_REGEX, " ").trim()
    }

    fun normalizeForDedupe(text: String): String {
        val cleaned = normalizeUnicode(text)
            .replace(EDGE_PUNCTUATION_REGEX, "")
            .lowercase(Locale.ROOT)
        return cleaned.replace(WHITESPACE_REGEX, " ").trim()
    }

    /**
     * Matches [botName] or any configured [aliases] with Unicode-safe token boundaries,
     * returning [WakeMatch] with the wake token and optional greeting stripped from the query.
     */
    fun matchWakeWord(
        transcript: String,
        botName: String,
        aliases: Set<String>
    ): WakeMatch? {
        val normalizedInput = normalizeUnicode(transcript)
        if (normalizedInput.isBlank()) return null

        val candidates = buildList {
            if (botName.isNotBlank()) add(normalizeUnicode(botName))
            aliases.forEach { alias ->
                val clean = normalizeUnicode(alias)
                if (clean.isNotBlank()) add(clean)
            }
        }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedByDescending { it.length }

        for (token in candidates) {
            val pattern = Pattern.compile(
                "$BOUNDARY_PREFIX$OPTIONAL_GREETING_PREFIX(${Regex.escape(token)})$BOUNDARY_SUFFIX",
                REGEX_FLAGS
            ).toRegex()
            val match = pattern.find(normalizedInput) ?: continue
            val matchedToken = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: token
            val remaining = normalizedInput
                .removeRange(match.range)
                .replace(WHITESPACE_REGEX, " ")
                .trim()
                .replace(LEADING_EDGE_PUNCTUATION_REGEX, "")
                .replace(TRAILING_EDGE_PUNCTUATION_REGEX, "")
                .trim()
            return WakeMatch(
                matchedToken = matchedToken,
                strippedQuery = remaining
            )
        }
        return null
    }

    /**
     * Matches dismissal phrases (`बाय`, `बस`, `चुप`, `bye`, `stop`, etc.) using Unicode-safe boundaries.
     */
    fun matchDismissal(transcript: String): DismissalMatch? {
        val normalizedInput = normalizeUnicode(transcript)
        if (normalizedInput.isBlank()) return null

        for (phrase in DISMISSAL_PHRASES) {
            val pattern = Pattern.compile(
                "$BOUNDARY_PREFIX(${Regex.escape(phrase)})$BOUNDARY_SUFFIX",
                REGEX_FLAGS
            ).toRegex()
            val match = pattern.find(normalizedInput)
            if (match != null) {
                val matched = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: phrase
                return DismissalMatch(matchedPhrase = matched)
            }
        }
        return null
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val EDGE_PUNCTUATION_REGEX = Regex("[\\s,।.!?\\-]+")
    private val LEADING_EDGE_PUNCTUATION_REGEX = Regex("^[\\s,।.!?\\-]+")
    private val TRAILING_EDGE_PUNCTUATION_REGEX = Regex("[\\s,।.!?\\-]+$")
}
