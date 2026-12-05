package com.madhumangal.plugins.mode

import java.util.Calendar
import java.util.Locale

/** Extracted temporal availability or meeting claim from a finalized spoken utterance. */
data class ParsedTemporalClaim(
    val topicKey: String,
    val startMs: Long,
    val endMs: Long,
    val claimConfidence: Float,
    val rawText: String,
    val keywords: Set<String>
)

/**
 * Pure Kotlin analyzer identifying availability/commitment claims across English, Hindi, and Hinglish.
 */
object ClaimConflictAnalyzer {

    private val CLAIM_TRIGGERS = listOf(
        "i'm free", "i am free", "im free", "free tonight", "free today", "free tomorrow",
        "let's meet", "lets meet", "we can meet", "meet at", "meet tomorrow", "schedule",
        "available", "no plans", "khaali", "khali", "milte", "milenge", "baat karte",
        "खाली", "मिलते", "मिलेंगे", "फ़्री", "फ्री", "रखते हैं", "करते हैं"
    )

    private val TONIGHT_TOKENS = listOf("tonight", "aaj raat", "आज रात", "sham", "shaam", "शाम")
    private val TOMORROW_TOKENS = listOf("tomorrow", "kal", "कल")
    private val TIME_DIGIT_REGEX = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje|बजे|a\\.m\\.|p\\.m\\.)?")

    fun analyze(text: String, nowMs: Long): ParsedTemporalClaim? {
        val trimmed = text.trim()
        if (trimmed.length < 4) return null
        val lower = trimmed.lowercase(Locale.ROOT)

        val matchedTrigger = CLAIM_TRIGGERS.firstOrNull { lower.contains(it) }
        val hasTonight = TONIGHT_TOKENS.any { lower.contains(it) }
        val hasTomorrow = TOMORROW_TOKENS.any { containsToken(lower, it) }
        val timeMatch = TIME_DIGIT_REGEX.find(lower)

        if (matchedTrigger == null && timeMatch == null && !hasTonight) return null

        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        if (hasTomorrow) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val parsedHour: Int
        val parsedMinute: Int
        if (timeMatch != null) {
            var h = (timeMatch.groupValues[1].toIntOrNull() ?: 19).coerceIn(0, 23)
            val m = (timeMatch.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
            val suffix = timeMatch.groupValues[3]
            if ((suffix.startsWith("p") || hasTonight) && h in 1..11) {
                h += 12
            } else if (suffix.isBlank() && h in 1..7 && !lower.contains("morning") && !lower.contains("सुबह")) {
                h += 12
            }
            parsedHour = h
            parsedMinute = m
            cal.set(Calendar.HOUR_OF_DAY, parsedHour)
            cal.set(Calendar.MINUTE, parsedMinute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        } else if (hasTonight) {
            parsedHour = 19
            parsedMinute = 0
            cal.set(Calendar.HOUR_OF_DAY, 19)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        } else {
            parsedHour = cal.get(Calendar.HOUR_OF_DAY)
            parsedMinute = 0
        }

        val startMs = cal.timeInMillis
        val windowDurationMs = if (timeMatch != null) 60 * 60 * 1000L else 4 * 60 * 60 * 1000L
        val endMs = startMs + windowDurationMs

        val confidence = when {
            matchedTrigger != null && (timeMatch != null || hasTonight || hasTomorrow) -> 0.90f
            matchedTrigger != null -> 0.82f
            else -> 0.72f
        }

        val dayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        val slotKey = if (hasTonight && timeMatch == null) "tonight" else "$parsedHour:$parsedMinute"
        val topicKey = "claim_${dayKey}_$slotKey"

        val keywords = buildSet {
            if (hasTonight) addAll(TONIGHT_TOKENS)
            if (hasTomorrow) addAll(TOMORROW_TOKENS)
            if (timeMatch != null) add(timeMatch.groupValues[1])
            lower.split(Regex("\\s+"))
                .filter { it.length >= 4 }
                .take(6)
                .forEach { add(it) }
        }

        return ParsedTemporalClaim(
            topicKey = topicKey,
            startMs = startMs,
            endMs = endMs,
            claimConfidence = confidence,
            rawText = trimmed,
            keywords = keywords
        )
    }

    private fun containsToken(haystack: String, token: String): Boolean {
        val escaped = Regex.escape(token)
        val regex = Regex("(?:^|[\\s,।.!?\\-])$escaped(?=$|[\\s,।.!?\\-])")
        return regex.containsMatchIn(haystack)
    }
}
