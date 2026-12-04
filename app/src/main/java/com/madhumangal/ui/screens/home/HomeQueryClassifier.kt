package com.madhumangal.ui.screens

import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher

internal val EXTRA_DISMISS_WORDS = setOf("शांत", "थैंक यू", "धन्यवाद", "थैंक्स")
internal val NOISE_ARTIFACTS = setOf("और", "बाद", "बात", "दो", "घोर", "था", "थी", "है", "or", "and")

internal fun isDismissalQuery(rawQuery: String, qLower: String): Boolean {
    return DynamicWakeWordMatcher.matchDismissal(rawQuery) != null ||
        qLower in EXTRA_DISMISS_WORDS ||
        qLower.startsWith("अलविदा") ||
        qLower.startsWith("bye") ||
        qLower.startsWith("बस करो")
}

internal fun isTimeQuery(qLower: String): Boolean {
    return qLower.contains("time") ||
        qLower.contains("टाइम") ||
        qLower.contains("कितने बजे") ||
        qLower.contains("के बजे") ||
        (qLower.contains("समय") && !qLower.contains("मौसम")) ||
        qLower.contains("वक्त")
}

internal fun isDateQuery(qLower: String): Boolean {
    return qLower.contains("date") ||
        qLower.contains("तारीख") ||
        qLower.contains("तिथि") ||
        qLower.contains("दिनांक") ||
        qLower.contains("डेट") ||
        qLower.contains("दैट") ||
        qLower.contains("दिन") ||
        qLower.contains("देन") ||
        qLower.contains("आज क्या") ||
        qLower.contains("आज के") ||
        qLower.contains("वार") ||
        qLower.contains("today") ||
        qLower.contains("day")
}

internal fun isBatteryQuery(qLower: String): Boolean {
    return qLower.contains("battery") || qLower.contains("बैटरी") || qLower.contains("चार्ज")
}
