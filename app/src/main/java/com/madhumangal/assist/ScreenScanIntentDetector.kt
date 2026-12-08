package com.madhumangal.assist

import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher
import java.util.Locale

/**
 * Multilingual English, Hindi (Devanagari), and Hinglish intent detector for hands-free
 * voice-triggered screen scan & screen-read commands, plus concise TTS summary builder.
 */
object ScreenScanIntentDetector {

    private val READ_PHRASES = listOf(
        "read screen",
        "read the screen",
        "read my screen",
        "read this screen",
        "read on screen",
        "read screen text",
        "what is on my screen",
        "what's on my screen",
        "whats on my screen",
        "what is on the screen",
        "whats on the screen",
        "what is on screen",
        "whats on screen",
        "screenshot and read",
        "take screenshot and read",
        "capture and read screen",
        "capture screen and read",
        "screen padho",
        "screen pado",
        "screen parho",
        "screen padh ke batao",
        "screen padh kar sunao",
        "screen read karo",
        "meri screen padho",
        "screen pe kya hai",
        "screen par kya hai",
        "mere screen pe kya hai",
        "meri screen par kya hai",
        "screenshot leke padho",
        "screenshot lekar padho",
        "screenshot padho",
        "screenshot aur read",
        "स्क्रीन पढ़ो",
        "स्क्रीन पढ़ो",
        "स्क्रीन पढ़ कर बताओ",
        "स्क्रीन पढ़कर सुनाओ",
        "मेरी स्क्रीन पढ़ो",
        "यह स्क्रीन पढ़ो",
        "स्क्रीन पर क्या है",
        "मेरी स्क्रीन पर क्या है",
        "स्क्रीन पे क्या है",
        "स्क्रीनशॉट लो और पढ़ो",
        "स्क्रीनशॉट लेकर पढ़ो",
        "स्क्रीनशॉट पढ़ो"
    )

    private val SCAN_PHRASES = listOf(
        "scan screen",
        "scan the screen",
        "scan my screen",
        "scan this screen",
        "scan qr on screen",
        "scan qr code on screen",
        "read qr on screen",
        "scan barcode on screen",
        "find qr on screen",
        "check qr on screen",
        "capture screen",
        "screen capture",
        "ocr screen",
        "screen scan karo",
        "screen scan kar",
        "screen ko scan karo",
        "screen dekho",
        "screen ka qr scan karo",
        "screen qr scan karo",
        "qr scan karo screen pe",
        "screenshot scan karo",
        "स्क्रीन स्कैन करो",
        "स्क्रीन स्कैन कर",
        "स्क्रीन को स्कैन करो",
        "स्क्रीन देखो",
        "स्क्रीन का क्यूआर स्कैन करो",
        "स्क्रीन पर क्यूआर स्कैन करो",
        "स्क्रीनशॉट स्कैन करो"
    )

    private val READ_HINT_TOKENS = setOf(
        "read", "padho", "pado", "parho", "batao", "sunao", "kya",
        "पढ़ो", "पढ़ो", "बताओ", "सुनाओ", "क्या"
    )

    private val QR_HINT_TOKENS = setOf("qr", "barcode", "क्यूआर", "बारकोड")

    fun detect(
        query: String,
        botName: String = "",
        wakeAliases: Set<String> = emptySet()
    ): ScreenScanIntent {
        val stripped = stripOptionalWakePrefix(query, botName, wakeAliases)
        val normalized = DynamicWakeWordMatcher.normalizeUnicode(stripped)
            .lowercase(Locale.ROOT)
            .replace(APOSTROPHE_REGEX, "")
            .replace(PUNCTUATION_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (normalized.isEmpty()) {
            return ScreenScanIntent(ScreenScanAction.NONE, shouldSpeakSummary = false, prioritizeQr = false)
        }

        val prioritizeQr = QR_HINT_TOKENS.any { normalized.contains(it) }

        READ_PHRASES.firstOrNull { normalized == it || normalized.contains(it) }?.let { matched ->
            return ScreenScanIntent(
                action = ScreenScanAction.READ_AND_OVERLAY,
                shouldSpeakSummary = true,
                prioritizeQr = prioritizeQr,
                matchedPhrase = matched
            )
        }

        SCAN_PHRASES.firstOrNull { normalized == it || normalized.contains(it) }?.let { matched ->
            val alsoRead = READ_HINT_TOKENS.any { token -> normalized.contains(token) }
            return ScreenScanIntent(
                action = if (alsoRead) ScreenScanAction.READ_AND_OVERLAY else ScreenScanAction.SCAN_AND_OVERLAY,
                shouldSpeakSummary = alsoRead,
                prioritizeQr = prioritizeQr,
                matchedPhrase = matched
            )
        }

        if (hasFlexibleScreenCommand(normalized)) {
            val isRead = READ_HINT_TOKENS.any { normalized.contains(it) }
            return ScreenScanIntent(
                action = if (isRead) ScreenScanAction.READ_AND_OVERLAY else ScreenScanAction.SCAN_AND_OVERLAY,
                shouldSpeakSummary = isRead,
                prioritizeQr = prioritizeQr,
                matchedPhrase = normalized
            )
        }

        return ScreenScanIntent(ScreenScanAction.NONE, shouldSpeakSummary = false, prioritizeQr = false)
    }

    private fun stripOptionalWakePrefix(
        query: String,
        botName: String,
        wakeAliases: Set<String>
    ): String {
        val trimmed = DynamicWakeWordMatcher.normalizeUnicode(query)
        if (trimmed.isBlank()) return ""
        if (botName.isBlank() && wakeAliases.isEmpty()) return trimmed
        val wakeMatch = DynamicWakeWordMatcher.matchWakeWord(trimmed, botName, wakeAliases)
        return wakeMatch?.strippedQuery?.ifBlank { trimmed } ?: trimmed
    }

    private fun hasFlexibleScreenCommand(normalized: String): Boolean {
        val hasScreenWord = normalized.contains("screen") ||
            normalized.contains("screenshot") ||
            normalized.contains("स्क्रीन") ||
            normalized.contains("स्क्रीनशॉट")
        if (!hasScreenWord) return false
        val hasActionVerb = normalized.contains("scan") ||
            normalized.contains("read") ||
            normalized.contains("padho") ||
            normalized.contains("pado") ||
            normalized.contains("parho") ||
            normalized.contains("capture") ||
            normalized.contains("what is on") ||
            normalized.contains("whats on") ||
            normalized.contains("what's on") ||
            normalized.contains("kya hai") ||
            normalized.contains("पढ़ो") ||
            normalized.contains("पढ़ो") ||
            normalized.contains("स्कैन") ||
            normalized.contains("क्या है")
        return hasActionVerb
    }

    fun buildSpokenSummary(
        result: DualScreenScanResult,
        shouldSpeakDetails: Boolean,
        isHindi: Boolean,
        accessibilityEnabled: Boolean = true
    ): String {
        if (result.isEmpty) {
            return when {
                !accessibilityEnabled -> if (isHindi) {
                    "स्क्रीन पर कोई क्यूआर कोड नहीं मिला। स्क्रीन टेक्स्ट पढ़ने के लिए एक्सेसिबिलिटी में स्क्रीन रीडर चालू करें।"
                } else {
                    "No QR code found on screen. Enable the screen reader in Accessibility settings to read on-screen text."
                }
                isHindi -> "स्क्रीन पर कोई क्यूआर कोड या पढ़ने योग्य टेक्स्ट नहीं मिला।"
                else -> "No QR code or readable text found on screen."
            }
        }

        val qrCount = result.qrCodes.size
        val textCount = result.textBlocks.size
        if (!shouldSpeakDetails) {
            return if (isHindi) {
                buildString {
                    append("स्क्रीन स्कैन हो गई: ")
                    if (qrCount > 0) append("$qrCount क्यूआर कोड ")
                    if (qrCount > 0 && textCount > 0) append("और ")
                    if (textCount > 0) append("$textCount टेक्स्ट ब्लॉक ")
                    append("मिले।")
                    result.primaryQrPayload?.let { append(" क्यूआर: ${it.take(80)}") }
                }
            } else {
                buildString {
                    append("Scanned screen: ")
                    if (qrCount > 0) append("$qrCount QR code${if (qrCount > 1) "s" else ""}")
                    if (qrCount > 0 && textCount > 0) append(" and ")
                    if (textCount > 0) append("$textCount text block${if (textCount > 1) "s" else ""}")
                    append(".")
                    result.primaryQrPayload?.let { append(" QR: ${it.take(80)}") }
                }
            }
        }

        return buildString {
            if (qrCount > 0) {
                val qrSummary = result.qrCodes.take(2).joinToString("; ") { it.payload.take(100) }
                append(if (isHindi) "क्यूआर कोड मिला: $qrSummary. " else "QR code: $qrSummary. ")
            }
            if (textCount > 0) {
                val snippet = result.textBlocks
                    .asSequence()
                    .map { it.text.trim() }
                    .filter { it.isNotEmpty() }
                    .take(6)
                    .joinToString(". ")
                    .take(280)
                append(if (isHindi) "स्क्रीन टेक्स्ट: $snippet" else "On screen: $snippet")
            }
        }.trim()
    }

    private val APOSTROPHE_REGEX = Regex("['’]+")
    private val PUNCTUATION_REGEX = Regex("[,।.!?\\-–—\"]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
}
