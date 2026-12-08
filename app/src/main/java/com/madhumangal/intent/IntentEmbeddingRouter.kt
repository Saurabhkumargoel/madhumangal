package com.madhumangal.intent

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

enum class IntentTarget {
    ALARM,
    CALENDAR,
    GEOFENCE,
    MODE_LISTEN,
    MODE_RECORD,
    MODE_REPLY,
    MODE_SCAN,
    WEBHOOK_AGENTIC_DB,
    WEBHOOK_LAN_BRIDGE,
    LLM_FALLBACK
}

data class WebhookConfig(
    val agenticDbUrl: String = "",
    val lanBridgeUrl: String = ""
)

data class IntentMatch(
    val target: IntentTarget,
    val confidence: Float,
    val cosineDistance: Float,
    val matchedPhrase: String,
    val webhookUrl: String? = null
)

/**
 * Local cached vector embeddings intent router using cosine-distance threshold matching.
 * Maps spoken commands to built-in plugins or configurable external webhooks before
 * falling back to the full LLM.
 */
class IntentEmbeddingRouter(
    private val thresholdDistance: Float = 0.35f,
    private var webhookConfig: WebhookConfig = WebhookConfig()
) {
    private val embeddingCache = ConcurrentHashMap<String, FloatArray>()
    private val prototypes = mutableListOf<Pair<String, IntentTarget>>()

    init {
        registerDefaultPrototypes()
    }

    fun updateWebhookConfig(config: WebhookConfig) {
        webhookConfig = config
    }

    fun registerPattern(phrase: String, target: IntentTarget) {
        val normalized = phrase.trim().lowercase()
        if (normalized.isEmpty() || target == IntentTarget.LLM_FALLBACK) return
        prototypes.add(normalized to target)
        embeddingCache.computeIfAbsent(normalized) { embed(it) }
    }

    fun route(spokenText: String): IntentMatch {
        val normalized = spokenText.trim().lowercase()
        if (normalized.isEmpty()) {
            return IntentMatch(IntentTarget.LLM_FALLBACK, 0f, 1f, "")
        }

        val queryVec = embeddingCache.computeIfAbsent(normalized) { embed(it) }
        var bestDistance = Float.MAX_VALUE
        var bestTarget = IntentTarget.LLM_FALLBACK
        var bestPhrase = ""

        for ((phrase, target) in prototypes) {
            val protoVec = embeddingCache.computeIfAbsent(phrase) { embed(it) }
            val distance = cosineDistance(queryVec, protoVec)
            if (distance < bestDistance) {
                bestDistance = distance
                bestTarget = target
                bestPhrase = phrase
            }
        }

        return if (bestDistance <= thresholdDistance) {
            IntentMatch(
                target = bestTarget,
                confidence = (1f - bestDistance).coerceIn(0f, 1f),
                cosineDistance = bestDistance,
                matchedPhrase = bestPhrase,
                webhookUrl = resolveWebhookUrl(bestTarget)
            )
        } else {
            IntentMatch(
                target = IntentTarget.LLM_FALLBACK,
                confidence = 0f,
                cosineDistance = bestDistance,
                matchedPhrase = ""
            )
        }
    }

    private fun resolveWebhookUrl(target: IntentTarget): String? = when (target) {
        IntentTarget.WEBHOOK_AGENTIC_DB -> webhookConfig.agenticDbUrl.takeIf { it.isNotBlank() }
        IntentTarget.WEBHOOK_LAN_BRIDGE -> webhookConfig.lanBridgeUrl.takeIf { it.isNotBlank() }
        else -> null
    }

    internal fun cosineDistance(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
        }
        return (1f - dot).coerceIn(0f, 2f)
    }

    internal fun embed(text: String): FloatArray {
        val vec = FloatArray(EMBEDDING_DIM)
        val tokens = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        for (token in tokens) {
            val wordIdx = (token.hashCode() and 0x7FFFFFFF) % EMBEDDING_DIM
            vec[wordIdx] += 2.0f
            val padded = "^$token$"
            for (i in 0..padded.length - 3) {
                val tri = padded.substring(i, i + 3)
                val triIdx = (tri.hashCode() and 0x7FFFFFFF) % EMBEDDING_DIM
                vec[triIdx] += 1.0f
            }
        }
        var normSq = 0f
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq)
        if (norm > 0f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    private fun registerDefaultPrototypes() {
        val defaults = listOf(
            "set an alarm" to IntentTarget.ALARM,
            "wake me up at" to IntentTarget.ALARM,
            "create alarm" to IntentTarget.ALARM,
            "delete alarm" to IntentTarget.ALARM,
            "add calendar event" to IntentTarget.CALENDAR,
            "schedule meeting" to IntentTarget.CALENDAR,
            "what is on my calendar" to IntentTarget.CALENDAR,
            "book appointment" to IntentTarget.CALENDAR,
            "remind me when i arrive" to IntentTarget.GEOFENCE,
            "set location reminder" to IntentTarget.GEOFENCE,
            "geofence alert at" to IntentTarget.GEOFENCE,
            "switch to listen mode" to IntentTarget.MODE_LISTEN,
            "start listening" to IntentTarget.MODE_LISTEN,
            "switch to record mode" to IntentTarget.MODE_RECORD,
            "start recording" to IntentTarget.MODE_RECORD,
            "switch to reply mode" to IntentTarget.MODE_REPLY,
            "auto reply mode" to IntentTarget.MODE_REPLY,
            "scan screen" to IntentTarget.MODE_SCAN,
            "scan qr code" to IntentTarget.MODE_SCAN,
            "read screen" to IntentTarget.MODE_SCAN,
            "what is on my screen" to IntentTarget.MODE_SCAN,
            "screen padho" to IntentTarget.MODE_SCAN,
            "screen scan karo" to IntentTarget.MODE_SCAN,
            "scan qr on screen" to IntentTarget.MODE_SCAN,
            "screenshot and read" to IntentTarget.MODE_SCAN,
            "स्क्रीन पढ़ो" to IntentTarget.MODE_SCAN,
            "स्क्रीन स्कैन करो" to IntentTarget.MODE_SCAN,
            "स्क्रीन पर क्या है" to IntentTarget.MODE_SCAN,
            "save to agentic db" to IntentTarget.WEBHOOK_AGENTIC_DB,
            "query agentic database" to IntentTarget.WEBHOOK_AGENTIC_DB,
            "send to lan bridge" to IntentTarget.WEBHOOK_LAN_BRIDGE,
            "run on pc" to IntentTarget.WEBHOOK_LAN_BRIDGE
        )
        defaults.forEach { (phrase, target) -> registerPattern(phrase, target) }
    }

    companion object {
        const val EMBEDDING_DIM = 128
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
