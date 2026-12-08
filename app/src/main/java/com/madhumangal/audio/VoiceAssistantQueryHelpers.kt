package com.madhumangal.audio

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

internal object VoiceAssistantQueryHelpers {

    val NOISE_ARTIFACTS = setOf(".", ",", "?", "!", "uh", "um", "hmm", "the", "a")
    private val DISMISSAL_PHRASES = setOf(
        "thank you", "thanks", "thanks a lot", "thank u", "bye", "goodbye", "good bye",
        "okay bye", "ok bye", "that's all", "nothing else", "no thanks", "nevermind", "never mind"
    )

    fun isDismissalQuery(raw: String, lower: String): Boolean =
        lower in DISMISSAL_PHRASES || raw.contains("धन्यवाद") || raw.contains("शुक्रिया") || raw.contains("बाय") ||
            lower.contains("shukriya") || lower.contains("dhanyawad") || lower.contains("bas itna hi")

    fun isTimeQuery(lower: String): Boolean =
        lower.contains("time") || lower.contains("kya baja") || lower.contains("kitne baje") || lower.contains("समय")

    fun isDateQuery(lower: String): Boolean =
        lower.contains("date") || lower.contains("today") || lower.contains("tareekh") ||
            lower.contains("tarikh") || lower.contains("तारीख")

    fun isBatteryQuery(lower: String): Boolean = lower.contains("battery") || lower.contains("बैटरी")

    fun buildBatteryReply(context: Context, isHindi: Boolean): String {
        val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        return if (pct >= 0) {
            if (isHindi) "फोन की बैटरी $pct प्रतिशत है।" else "Your phone battery is at $pct percent."
        } else {
            if (isHindi) "बैटरी की जानकारी नहीं मिल पाई।" else "I couldn't check the battery level."
        }
    }
}
