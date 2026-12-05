package com.madhumangal.plugins.voiceinterrupter

import java.text.Normalizer
import java.util.Locale

/**
 * Extracts target speaker names from bilingual (English, Devanagari Hindi, Hinglish)
 * voice-naming commands after the dynamic `[customBotName]` wake prefix has been stripped.
 */
object VoiceSpeakerNamingParser {

    private val PATTERNS: List<Regex> = listOf(
        Regex(
            "^(?:that\\s+voice\\s+was|that\\s+speaker\\s+was|that\\s+was|that['’]s|this\\s+voice\\s+is|this\\s+is|voice\\s+was|speaker\\s+was|speaker\\s+is)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            "^(?:name|label|tag)\\s+(?:that|this|the\\s+last)\\s+(?:voice|speaker)\\s+(?:as\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            "^(?:वह|वो|यह|ये)\\s+(?:आवाज़|आवाज|स्पीकर)\\s+(.+?)\\s+(?:की\\s+थी|का\\s+था|की\\s+है|का\\s+है|थे)$"
        ),
        Regex(
            "^(?:वह|वो)\\s+(.+?)\\s+(?:था|थी|थे)$"
        ),
        Regex(
            "^(?:woh|wo|vo|yeh|ye)\\s+(?:awaz|aawaz|awaaz|voice|speaker)\\s+(.+?)\\s+(?:ki\\s+thi|ka\\s+tha|ki\\s+hai|ka\\s+hai|thi|tha)$",
            RegexOption.IGNORE_CASE
        )
    )

    private val BLOCKED_NAMES = setOf(
        "who", "what", "which", "someone", "anyone", "nobody", "unknown", "speaker",
        "कौन", "क्या", "किसका", "किसकी", "कोई", "kaun", "kya", "kiska", "kiski", "koi"
    )

    private val EDGE_PUNCTUATION = Regex("^[\\s,।.!?\"'\\-:;]+|[\\s,।.!?\"'\\-:;]+$")
    private val WHITESPACE = Regex("\\s+")
    private val LEADING_FILLER = Regex("^(?:named|called|as)\\s+", RegexOption.IGNORE_CASE)

    fun extractSpeakerName(strippedUtterance: String): String? {
        val normalized = Normalizer.normalize(strippedUtterance, Normalizer.Form.NFC)
            .replace(WHITESPACE, " ")
            .replace(EDGE_PUNCTUATION, "")
            .trim()
        if (normalized.isBlank()) return null

        for (pattern in PATTERNS) {
            val match = pattern.matchEntire(normalized) ?: continue
            val rawCandidate = match.groupValues.getOrNull(1).orEmpty()
                .replace(LEADING_FILLER, "")
                .replace(EDGE_PUNCTUATION, "")
                .replace(WHITESPACE, " ")
                .trim()
            val sanitized = sanitizeName(rawCandidate)
            if (sanitized != null) return sanitized
        }
        return null
    }

    private fun sanitizeName(candidate: String): String? {
        if (candidate.isBlank() || candidate.length > 40) return null
        if (candidate.all { it.isDigit() }) return null
        val lower = candidate.lowercase(Locale.ROOT)
        if (lower in BLOCKED_NAMES) return null

        val words = candidate.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 4) return null

        return words.joinToString(" ") { word ->
            if (word.all { it in 'a'..'z' }) {
                word.replaceFirstChar { ch -> ch.titlecase(Locale.ROOT) }
            } else {
                word
            }
        }
    }
}
