package com.madhumangal.plugins.stt.vosk

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Represents a weighted hotword phrase for Sherpa-ONNX dynamic hotword biasing.
 */
data class WeightedHotword(
    val phrase: String,
    val weight: Float,
    val source: HotwordSource
)

/**
 * Origin category for a dynamically generated hotword.
 */
enum class HotwordSource {
    CONTACT,
    PLUGIN_NAME,
    MANUAL_CORRECTION
}

/**
 * Auto-builds weighted hotword phrases for Sherpa-ONNX dynamic hotword biasing
 * from user contacts, installed plugin names, and past manual transcript corrections.
 */
@Singleton
class HotwordManager @Inject constructor() {

    private val contacts = linkedSetOf<String>()
    private val pluginNames = linkedSetOf<String>()
    private val manualCorrections = linkedMapOf<String, Int>()

    @Synchronized
    fun updateContacts(names: Collection<String>) {
        contacts.clear()
        names.mapNotNull { normalizePhrase(it) }.forEach { contacts.add(it) }
    }

    @Synchronized
    fun updatePluginNames(names: Collection<String>) {
        pluginNames.clear()
        names.mapNotNull { normalizePhrase(it) }.forEach { pluginNames.add(it) }
    }

    @Synchronized
    fun recordManualCorrection(correctedPhrase: String) {
        val normalized = normalizePhrase(correctedPhrase) ?: return
        manualCorrections[normalized] = (manualCorrections[normalized] ?: 0) + 1
    }

    /**
     * Builds deduplicated weighted hotwords sorted by descending weight.
     */
    @Synchronized
    fun buildWeightedHotwords(maxEntries: Int = DEFAULT_MAX_ENTRIES): List<WeightedHotword> {
        if (maxEntries <= 0) return emptyList()

        val merged = linkedMapOf<String, WeightedHotword>()

        contacts.forEach { phrase ->
            merged[phrase.lowercase()] = WeightedHotword(
                phrase = phrase,
                weight = CONTACT_BASE_WEIGHT,
                source = HotwordSource.CONTACT
            )
        }

        pluginNames.forEach { phrase ->
            val key = phrase.lowercase()
            if (!merged.containsKey(key)) {
                merged[key] = WeightedHotword(
                    phrase = phrase,
                    weight = PLUGIN_BASE_WEIGHT,
                    source = HotwordSource.PLUGIN_NAME
                )
            }
        }

        manualCorrections.forEach { (phrase, count) ->
            val key = phrase.lowercase()
            val boostedWeight = (CORRECTION_BASE_WEIGHT + (count - 1) * CORRECTION_STEP_WEIGHT)
                .coerceAtMost(MAX_HOTWORD_WEIGHT)
            val existing = merged[key]
            if (existing == null || boostedWeight > existing.weight) {
                merged[key] = WeightedHotword(
                    phrase = phrase,
                    weight = boostedWeight,
                    source = HotwordSource.MANUAL_CORRECTION
                )
            }
        }

        return merged.values
            .sortedByDescending { it.weight }
            .take(maxEntries)
    }

    /**
     * Formats weighted hotwords into Sherpa-ONNX hotwords file format (`phrase :weight`).
     */
    fun formatForSherpaOnnx(maxEntries: Int = DEFAULT_MAX_ENTRIES): String {
        return buildWeightedHotwords(maxEntries)
            .joinToString(separator = "\n") { "${it.phrase} :${"%.2f".format(it.weight)}" }
    }

    @Synchronized
    fun clear() {
        contacts.clear()
        pluginNames.clear()
        manualCorrections.clear()
    }

    private fun normalizePhrase(raw: String): String? {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
        return collapsed.takeIf { it.length >= MIN_PHRASE_LENGTH }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 128
        const val MIN_PHRASE_LENGTH = 2
        const val CONTACT_BASE_WEIGHT = 2.0f
        const val PLUGIN_BASE_WEIGHT = 1.6f
        const val CORRECTION_BASE_WEIGHT = 2.5f
        const val CORRECTION_STEP_WEIGHT = 0.35f
        const val MAX_HOTWORD_WEIGHT = 4.0f
    }
}
