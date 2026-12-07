package com.madhumangal.intent

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Opt-in privacy-scrubbed pattern exporter and community pack loader.
 * Scrubs phone numbers, dates, and names into placeholders before exporting
 * 8-bit quantized intent pack blobs.
 */
object IntentPackManager {

    private val PHONE_REGEX = Regex("(\\+?\\d[\\d\\s\\-()]{6,}\\d)")
    private val DATE_NUMERIC_REGEX = Regex("\\b\\d{1,4}[-/]\\d{1,2}([-/]\\d{1,4})?\\b")
    private val DATE_TEXT_REGEX = Regex(
        "\\b(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+\\d{1,2}(?:st|nd|rd|th)?(?:,?\\s*\\d{2,4})?\\b",
        RegexOption.IGNORE_CASE
    )
    private val NAME_CONTEXT_REGEX = Regex(
        "\\b(call|message|text|email|with|for|to)\\s+([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?)\\b"
    )

    fun scrubPii(text: String): String {
        var scrubbed = text
        scrubbed = PHONE_REGEX.replace(scrubbed, "<PHONE>")
        scrubbed = DATE_NUMERIC_REGEX.replace(scrubbed, "<DATE>")
        scrubbed = DATE_TEXT_REGEX.replace(scrubbed, "<DATE>")
        scrubbed = NAME_CONTEXT_REGEX.replace(scrubbed) { match ->
            "${match.groupValues[1]} <NAME>"
        }
        return scrubbed.trim()
    }

    fun exportOptInPack(
        patterns: List<Pair<String, IntentTarget>>,
        router: IntentEmbeddingRouter,
        optInEnabled: Boolean
    ): String? {
        if (!optInEnabled) return null
        val items = JSONArray()
        for ((phrase, target) in patterns) {
            if (target == IntentTarget.LLM_FALLBACK) continue
            val scrubbed = scrubPii(phrase)
            if (scrubbed.isBlank()) continue
            val vec = router.embed(scrubbed.lowercase())
            val quantized = JSONArray()
            for (v in vec) {
                quantized.put((v * 127f).roundToInt().coerceIn(-127, 127))
            }
            items.put(
                JSONObject().apply {
                    put("phrase", scrubbed)
                    put("target", target.name)
                    put("qvec", quantized)
                }
            )
        }
        return JSONObject().apply {
            put("version", 1)
            put("dim", IntentEmbeddingRouter.EMBEDDING_DIM)
            put("patterns", items)
        }.toString()
    }

    fun loadCommunityPack(jsonBlob: String, router: IntentEmbeddingRouter): Int {
        val root = runCatching { JSONObject(jsonBlob) }.getOrNull() ?: return 0
        val patterns = root.optJSONArray("patterns") ?: return 0
        var loaded = 0
        for (i in 0 until patterns.length()) {
            val obj = patterns.optJSONObject(i) ?: continue
            val phrase = obj.optString("phrase", "").trim()
            val targetName = obj.optString("target", "").trim()
            val target = runCatching { IntentTarget.valueOf(targetName) }.getOrNull() ?: continue
            if (phrase.isNotEmpty() && target != IntentTarget.LLM_FALLBACK) {
                router.registerPattern(phrase, target)
                loaded++
            }
        }
        return loaded
    }
}
