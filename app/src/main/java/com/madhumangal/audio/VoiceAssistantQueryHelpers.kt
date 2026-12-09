package com.madhumangal.audio

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.madhumangal.assist.ScreenScanAction
import com.madhumangal.assist.ScreenScanIntent
import com.madhumangal.assist.ScreenScanIntentDetector
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.data.UserPreferences
import com.madhumangal.plugins.voiceinterrupter.DynamicWakeWordMatcher
import com.madhumangal.util.ReminderHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object VoiceAssistantQueryHelpers {

    val NOISE_ARTIFACTS = setOf(
        ".", ",", "?", "!", "uh", "um", "hmm", "the", "a",
        "और", "बाद", "बात", "दो", "घोर", "था", "थी", "है", "or", "and"
    )
    private val EXTRA_DISMISS_WORDS = setOf("शांत", "थैंक यू", "धन्यवाद", "थैंक्स")
    private val DISMISSAL_PHRASES = setOf(
        "thank you", "thanks", "thanks a lot", "thank u", "bye", "goodbye", "good bye",
        "okay bye", "ok bye", "that's all", "nothing else", "no thanks", "nevermind", "never mind"
    )

    fun isDismissalQuery(raw: String, lower: String): Boolean =
        DynamicWakeWordMatcher.matchDismissal(raw) != null ||
            lower in DISMISSAL_PHRASES ||
            lower in EXTRA_DISMISS_WORDS ||
            lower.startsWith("अलविदा") ||
            lower.startsWith("bye") ||
            lower.startsWith("बस करो") ||
            raw.contains("धन्यवाद") ||
            raw.contains("शुक्रिया") ||
            raw.contains("बाय") ||
            lower.contains("shukriya") ||
            lower.contains("dhanyawad") ||
            lower.contains("bas itna hi")

    fun isTimeQuery(lower: String): Boolean =
        lower.contains("time") ||
            lower.contains("टाइम") ||
            lower.contains("kya baja") ||
            lower.contains("kitne baje") ||
            lower.contains("कितने बजे") ||
            lower.contains("के बजे") ||
            (lower.contains("समय") && !lower.contains("मौसम")) ||
            lower.contains("वक्त")

    fun isDateQuery(lower: String): Boolean =
        lower.contains("date") ||
            lower.contains("today") ||
            lower.contains("day") ||
            lower.contains("tareekh") ||
            lower.contains("tarikh") ||
            lower.contains("तारीख") ||
            lower.contains("तिथि") ||
            lower.contains("दिनांक") ||
            lower.contains("डेट") ||
            lower.contains("दैट") ||
            lower.contains("दिन") ||
            lower.contains("देन") ||
            lower.contains("आज क्या") ||
            lower.contains("आज के") ||
            lower.contains("वार")

    fun isBatteryQuery(lower: String): Boolean =
        lower.contains("battery") || lower.contains("बैटरी") || lower.contains("चार्ज")

    fun isDirectUtilityQuery(raw: String): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        return isTimeQuery(lower) ||
            isDateQuery(lower) ||
            ReminderHelper.isReminderQuery(raw) ||
            isBatteryQuery(lower)
    }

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

    val DEFAULT_WAKE_ALIASES = setOf("madhu", "मधु", "madhumangal", "मधुमंगल")

    fun isBotHindi(prefs: UserPreferences): Boolean =
        prefs.aiLanguage.equals("hi", ignoreCase = true) ||
            (prefs.aiLanguage.equals("auto", ignoreCase = true) && prefs.appLanguage.equals("hi", ignoreCase = true))

    fun buildWakeAliases(prefs: UserPreferences, botName: String): Set<String> = buildSet {
        addAll(DEFAULT_WAKE_ALIASES)
        addAll(prefs.customWakeAliases)
        add("$botName bot")
        add("$botName बॉट")
    }

    fun buildListeningAck(prefs: UserPreferences): String = when (prefs.wakeGreetingMode) {
        UserPreferences.GREETING_MODE_STANDARD ->
            if (isBotHindi(prefs)) "हाँ, मैं सुन रहा हूँ! क्या पूछना चाहते हैं?"
            else "Yes, I'm listening! What would you like to know?"
        UserPreferences.GREETING_MODE_CUSTOM ->
            prefs.customWakeGreeting.trim().ifBlank { "Kahiye" }
        else -> "Kahiye"
    }

    fun cleanTtsText(text: String): String =
        text.replace(Regex("[*•_#\\[\\]\\-]"), " ").trim()

    fun splitTtsSentences(cleanText: String): List<String> =
        cleanText.split(Regex("(?<=[.?!।\n])\\s+")).map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { listOf(cleanText) }

    fun detectScreenScanIntent(query: String, prefs: UserPreferences): ScreenScanIntent? {
        val botName = prefs.customBotName.trim().ifBlank { "Madhu" }
        val aliases = buildWakeAliases(prefs, botName)
        val detected = ScreenScanIntentDetector.detect(query, botName, aliases)
        return detected.takeIf { it.action != ScreenScanAction.NONE }
    }

    /**
     * Resolves deterministic local/utility voice queries synchronously; returns null if AI delegation is needed.
     */
    fun resolveLocalQueryReply(
        context: Context,
        query: String,
        prefs: UserPreferences,
        delegate: VoiceAssistantManager.AssistantDelegate?
    ): LocalQueryOutcome? {
        val qLower = query.lowercase(Locale.ROOT).trim()
        val isHindi = isBotHindi(prefs)
        if (isDismissalQuery(query, qLower)) {
            val farewell = if (isHindi) "धन्यवाद! जब भी जरूरत हो, बुला लीजिएगा।" else "You're welcome! Just call me if you need anything."
            return LocalQueryOutcome(reply = farewell, closeFollowUpWindow = true)
        }
        if (ReminderHelper.isReminderQuery(query)) {
            val parsed = ReminderHelper.parseReminder(query)
            delegate?.onCreateReminder(parsed.title, parsed.formattedTime)
            ReminderHelper.launchCalendarReminder(context, parsed, prefs.selectedCalendarApp)
            val answer = if (isHindi) "मैंने ${parsed.formattedTime} पर '${parsed.title}' के लिए कैलेंडर रिमाइंडर खोल दिया है।"
            else "I've opened the calendar reminder for '${parsed.title}' at ${parsed.formattedTime}."
            return LocalQueryOutcome(reply = answer)
        }
        val appTarget = VoiceAppLaunchHelper.parseAppLaunchTarget(query, prefs.customBotName)
        if (appTarget != null) {
            return LocalQueryOutcome(reply = VoiceAppLaunchHelper.executeAppLaunch(context, appTarget, isHindi))
        }
        return when {
            isTimeQuery(qLower) -> {
                val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                val reply = if (isHindi) "अभी $timeStr हो रहे हैं।" else "The current time is $timeStr."
                LocalQueryOutcome(reply = reply)
            }
            isDateQuery(qLower) -> {
                val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
                val reply = if (isHindi) "आज $dateStr है।" else "Today is $dateStr."
                LocalQueryOutcome(reply = reply)
            }
            isBatteryQuery(qLower) -> LocalQueryOutcome(reply = buildBatteryReply(context, isHindi))
            qLower.contains("stop listening") || qLower.contains("रिकॉर्डिंग बंद") -> {
                val reply = if (isHindi) "जी, सुनना बंद कर रहा हूँ।" else "Okay, stopping recording."
                if (AudioRecordingState.isRunning.value) delegate?.onToggleRecording()
                LocalQueryOutcome(reply = reply)
            }
            else -> null
        }
    }

    data class LocalQueryOutcome(
        val reply: String,
        val closeFollowUpWindow: Boolean = false
    )
}
