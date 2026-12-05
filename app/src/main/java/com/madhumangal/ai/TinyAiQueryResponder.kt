package com.madhumangal.ai

import com.madhumangal.data.NoteTask
import com.madhumangal.data.TranscriptionWithAudio
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal object TinyAiQueryResponder {

    suspend fun searchInternet(query: String): String? = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query.replace("?", "").trim(), "UTF-8")
            val conn = (URL("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 5000
                setRequestProperty("User-Agent", "Madhumangal/2.0")
            }
            if (conn.responseCode == 200) {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val abstract = json.optString("AbstractText", "")
                val heading = json.optString("Heading", "")
                if (abstract.isNotBlank()) return@withContext if (heading.isNotBlank()) "$heading: $abstract" else abstract
                val firstText = json.optJSONArray("RelatedTopics")?.optJSONObject(0)?.optString("Text", "").orEmpty()
                if (firstText.isNotBlank()) return@withContext firstText
            }
        } catch (_: Exception) {
        }
        null
    }

    fun answerGeneralAssistantQuery(
        query: String,
        allTasks: List<NoteTask>,
        allTranscripts: List<TranscriptionWithAudio> = emptyList(),
        systemPrompt: String = "",
        webSearchResult: String? = null,
        aiLanguage: String = "auto"
    ): Pair<String, List<String>> {
        val lower = query.lowercase(Locale.ROOT).trim()
        val isHindi = aiLanguage == "hi" || (aiLanguage == "auto" && listOf("क्या", "है", "था", "हो", "नाम", "दिन", "कल", "तुम").any { lower.contains(it) })

        if (listOf("नाम", "name", "who are you", "कॉल यू", "व्हाट इज योर", "तुम्हारा नाम").any { lower.contains(it) }) {
            val response = if (isHindi) "मैं मधुमंगल (Madhumangal) का आपका व्यक्तिगत वॉयस असिस्टेंट और टास्क ऑर्गनाइज़र हूँ।"
            else "I am your personal voice assistant and memory organizer in Madhumangal."
            return response to emptyList()
        }

        if (lower.contains("time") || lower.contains("टाइम") || lower.contains("कितने बजे") || (lower.contains("समय") && !lower.contains("मौसम")) || lower.contains("वक्त")) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
            return (if (isHindi) "अभी समय $timeStr हुआ है।" else "The current time is $timeStr.") to emptyList()
        }

        if (listOf("क्या क्या कर सकते", "क्या कर सकते", "what can you do", "capabilities", "features").any { lower.contains(it) } || (lower.contains("help") && !lower.contains("task"))) {
            val response = if (isHindi) {
                "मैं कई कार्य कर सकता हूँ:\n• निरंतर बैकग्राउंड वॉयस रिकॉर्डिंग\n• रीयल-टाइम ट्रांसक्रिप्शन\n• नोट्स और कार्यों का स्वचालित निष्कर्षण\n• समय, तारीख और बैटरी स्थिति बताना\n• इंटरनेट सर्च और आपके सवालों के जवाब देना।"
            } else {
                "Here is what I can do for you:\n• Continuous background audio recording\n• Real-time verbatim speech transcription\n• Automated task extraction and note structuring\n• Instant time, date, and device battery status\n• Web search and AI-assisted conversational answers."
            }
            return response to emptyList()
        }

        val dayReply = resolveRelativeDayReply(lower, isHindi)
        if (dayReply != null) return dayReply to emptyList()

        if (listOf("नमस्ते", "नमस्कार", "hello", "how are you", "कैसे हो", "कैसा है", "हाल चाल").any { lower.contains(it) } || lower.startsWith("hi") || lower.startsWith("hey")) {
            return (if (isHindi) "नमस्ते! मैं बहुत बढ़िया हूँ। आज मैं आपकी क्या मदद करूँ?" else "Hello! I'm doing great. How can I assist you today?") to emptyList()
        }
        if (listOf("शुक्रिया", "धन्यवाद", "thank").any { lower.contains(it) }) {
            return (if (isHindi) "आपका स्वागत है! यदि कुछ और पूछना हो तो बताइए।" else "You're very welcome! Let me know if you need anything else.") to emptyList()
        }
        if (!webSearchResult.isNullOrBlank()) {
            return (if (isHindi) "इंटरनेट खोज परिणाम:\n$webSearchResult" else "Web Search Result:\n$webSearchResult") to emptyList()
        }

        if (listOf("task", "काम", "कार्य", "list", "सूची", "market", "shopping", "bazar", "sabzi", "buy", "खरीद").any { lower.contains(it) }) {
            return answerTaskQuery(query, allTasks, allTranscripts, systemPrompt, webSearchResult, if (isHindi) "hi" else "en")
        }

        val fallback = if (isHindi) "मैं सुन रहा हूँ। आप मुझसे समय, तारीख, कार्य सूची या खरीदारी के सामान पूछ सकते हैं।"
        else "I'm listening! Ask me about the time, date, tasks, shopping lists, or configure LAN PC / Gemini in Settings."
        return fallback to emptyList()
    }

    private fun resolveRelativeDayReply(lower: String, isHindi: Boolean): String? {
        val isYesterday = lower.contains("कल क्या दिन था") || lower.contains("कल कौन सा दिन था") || lower.contains("yesterday") || (lower.contains("कल") && (lower.contains("था") || lower.contains("थी")))
        val isTomorrow = lower.contains("कल क्या दिन है") || lower.contains("कल कौन सा दिन है") || lower.contains("कल क्या दिन होगा") || lower.contains("tomorrow")
        val isToday = lower.contains("आज क्या दिन है") || lower.contains("आज कौन सा दिन है") || lower.contains("what day is today") ||
            (lower.contains("आज") && lower.contains("दिन") && !lower.contains("task")) || lower.contains("क्या दिन") || lower.contains("आज क्या है") || lower.contains("कौन सा दिन")

        if (!isYesterday && !isTomorrow && !isToday) return null
        val cal = Calendar.getInstance().apply {
            if (isYesterday) add(Calendar.DAY_OF_YEAR, -1) else if (isTomorrow) add(Calendar.DAY_OF_YEAR, 1)
        }
        val locale = if (isHindi) Locale("hi", "IN") else Locale.US
        val dayName = SimpleDateFormat("EEEE", locale).format(cal.time)
        val dateStr = SimpleDateFormat("d MMMM yyyy", locale).format(cal.time)
        return when {
            isYesterday -> if (isHindi) "कल $dayName ($dateStr) था।" else "Yesterday was $dayName ($dateStr)."
            isTomorrow -> if (isHindi) "कल $dayName ($dateStr) होगा।" else "Tomorrow will be $dayName ($dateStr)."
            else -> if (isHindi) "आज $dayName, $dateStr है।" else "Today is $dayName, $dateStr."
        }
    }

    fun answerTaskQuery(
        query: String,
        allTasks: List<NoteTask>,
        allTranscripts: List<TranscriptionWithAudio> = emptyList(),
        @Suppress("UNUSED_PARAMETER") systemPrompt: String = "",
        webSearchResult: String? = null,
        aiLanguage: String = "en"
    ): Pair<String, List<String>> {
        val lower = query.lowercase(Locale.ROOT)
        val pendingTasks = allTasks.filter { !it.isCompleted }
        val isHindi = aiLanguage == "hi"
        val webSuffix = if (!webSearchResult.isNullOrBlank()) (if (isHindi) "\n\nइंटरनेट खोज परिणाम:\n$webSearchResult" else "\n\nWeb Search:\n$webSearchResult") else ""

        if (listOf("market", "bazar", "bazaar", "shopping", "vegetable", "sabzi", "grocer", "kirana", "kya lena", "buy", "get", "store").any { lower.contains(it) }) {
            val shopping = pendingTasks.filter { t ->
                t.categoryGroup.equals("Shopping", true) || t.title.startsWith("Buy", true) || t.title.startsWith("खरीदें", true) ||
                    t.description.contains("shopping", true) || TinyAiLexicon.SHOPPING_ITEMS_MAP.keys.any { t.title.contains(it, true) }
            }
            val titles = shopping.map { it.title.removePrefix("Buy: ").removePrefix("Buy ").removePrefix("खरीदें: ").trim() }
            val text = if (shopping.isNotEmpty()) {
                (if (isHindi) "बाजार के लिए आपकी सूची के सामान:\n" else "Items from your list for the market:\n") +
                    shopping.joinToString("\n") { t -> "- ${t.title.removePrefix("Buy: ").removePrefix("Buy ").removePrefix("खरीदें: ").trim()}${if (t.dueTimeText.isNotBlank()) " (${t.dueTimeText})" else ""}" } +
                    "\n$webSuffix"
            } else {
                (if (isHindi) "आपकी सूची में कोई लंबित खरीदारी का सामान नहीं है।" else "You do not have any pending shopping or grocery items right now.") + webSuffix
            }
            return text to titles
        }

        if (listOf("urgent", "priority", "important", "jaldi", "emergency", "turant").any { lower.contains(it) }) {
            val urgent = pendingTasks.filter { it.priority == NoteTask.PRIORITY_HIGH || it.categoryGroup.equals("Urgent", true) }
            val text = if (urgent.isNotEmpty()) {
                (if (isHindi) "उच्च प्राथमिकता वाले जरूरी कार्य:\n" else "High-priority tasks requiring attention:\n") +
                    urgent.joinToString("\n") { "- ${it.title} [${it.categoryGroup}]" } + "\n$webSuffix"
            } else {
                (if (isHindi) "कोई जरूरी कार्य लंबित नहीं है।" else "No urgent or high-priority tasks pending.") + webSuffix
            }
            return text to urgent.map { it.title }
        }

        if (listOf("today", "aaj", "tonight", "upcoming", "tomorrow", "kal").any { lower.contains(it) }) {
            val due = pendingTasks.filter { it.dueTimeText.isNotBlank() }
            if (due.isNotEmpty()) {
                val text = (if (isHindi) "आगामी समय सीमा वाले कार्य:\n" else "Tasks scheduled for upcoming horizons:\n") +
                    due.joinToString("\n") { "- ${it.title} (${it.dueTimeText})" } + "\n$webSuffix"
                return text to due.map { it.title }
            }
        }

        val words = lower.split(Regex("\\s+")).filter { it.length > 2 && it !in listOf("what", "where", "which", "list", "tasks", "items", "show", "tell", "kya", "hai", "batao", "mere", "audio", "notes") }
        val matchingTasks = pendingTasks.filter { t -> words.any { t.title.contains(it, true) || t.description.contains(it, true) || t.categoryGroup.contains(it, true) } }
        val matchingTranscripts = if (words.isNotEmpty()) allTranscripts.filter { t -> val c = AppStorageManager.stripMetadataFromTranscript(t.text).lowercase(Locale.ROOT); words.any { c.contains(it) } }.take(3) else emptyList()

        if (matchingTasks.isNotEmpty() || matchingTranscripts.isNotEmpty()) {
            val text = buildString {
                if (matchingTasks.isNotEmpty()) {
                    append(if (isHindi) "आपके प्रश्न से मिलते-जुलते कार्य:\n" else "Tasks matching your query:\n")
                    matchingTasks.forEach { append("- ${it.title} (${it.categoryGroup})\n") }
                }
                if (matchingTranscripts.isNotEmpty()) {
                    if (matchingTasks.isNotEmpty()) append("\n")
                    append(if (isHindi) "संदर्भित ऑडियो प्रतिलेख (RAG):\n" else "Referenced Audio Transcripts:\n")
                    matchingTranscripts.forEach { t ->
                        val clean = AppStorageManager.stripMetadataFromTranscript(t.text)
                        append("- \"${clean.take(90)}${if (clean.length > 90) "..." else ""}\"\n")
                    }
                }
                append(webSuffix)
            }
            return text to matchingTasks.map { it.title }
        }

        val sample = pendingTasks.take(5).map { it.title }
        val summary = buildString {
            if (pendingTasks.isNotEmpty()) {
                append(if (isHindi) "वर्तमान में आपकी सूची में ${pendingTasks.size} सक्रिय कार्य हैं:\n" else "You currently have ${pendingTasks.size} active tasks across your lists:\n")
                pendingTasks.take(5).forEach { append("- ${it.title} [${it.categoryGroup}]\n") }
                if (pendingTasks.size > 5) append(if (isHindi) "...और ${pendingTasks.size - 5} अन्य।\n" else "...and ${pendingTasks.size - 5} more.\n")
            } else {
                append(if (isHindi) "कोई लंबित कार्य नहीं है।" else "You have no pending tasks.")
            }
            append(webSuffix)
        }
        return summary to sample
    }
}
