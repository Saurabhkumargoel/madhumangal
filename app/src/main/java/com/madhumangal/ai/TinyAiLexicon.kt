package com.madhumangal.ai

import com.madhumangal.data.NoteTask
import java.util.Locale

internal object TinyAiLexicon {

    val SHOPPING_ITEMS_MAP = mapOf(
        "आलू" to TinyAiProcessor.ItemSpec("आलू", "Potato"), "aalu" to TinyAiProcessor.ItemSpec("आलू", "Potato"), "aloo" to TinyAiProcessor.ItemSpec("आलू", "Potato"),
        "टमाटर" to TinyAiProcessor.ItemSpec("टमाटर", "Tomato"), "tamatar" to TinyAiProcessor.ItemSpec("टमाटर", "Tomato"), "tomato" to TinyAiProcessor.ItemSpec("टमाटर", "Tomato"),
        "भिंडी" to TinyAiProcessor.ItemSpec("भिंडी", "Okra"), "bhindi" to TinyAiProcessor.ItemSpec("भिंडी", "Okra"), "okra" to TinyAiProcessor.ItemSpec("भिंडी", "Okra"),
        "करेला" to TinyAiProcessor.ItemSpec("करेला", "Bitter Gourd"), "karela" to TinyAiProcessor.ItemSpec("करेला", "Bitter Gourd"),
        "बैंगन" to TinyAiProcessor.ItemSpec("बैंगन", "Eggplant"), "baingan" to TinyAiProcessor.ItemSpec("बैंगन", "Eggplant"), "eggplant" to TinyAiProcessor.ItemSpec("बैंगन", "Eggplant"),
        "प्याज" to TinyAiProcessor.ItemSpec("प्याज", "Onion"), "pyaz" to TinyAiProcessor.ItemSpec("प्याज", "Onion"), "onion" to TinyAiProcessor.ItemSpec("प्याज", "Onion"),
        "अदरक" to TinyAiProcessor.ItemSpec("अदरक", "Ginger"), "adrak" to TinyAiProcessor.ItemSpec("अदरक", "Ginger"), "ginger" to TinyAiProcessor.ItemSpec("अदरक", "Ginger"),
        "लहसुन" to TinyAiProcessor.ItemSpec("लहसुन", "Garlic"), "lahsun" to TinyAiProcessor.ItemSpec("लहसुन", "Garlic"), "garlic" to TinyAiProcessor.ItemSpec("लहसुन", "Garlic"),
        "मिर्च" to TinyAiProcessor.ItemSpec("मिर्च", "Chilli"), "mirchi" to TinyAiProcessor.ItemSpec("मिर्च", "Chilli"), "chilli" to TinyAiProcessor.ItemSpec("मिर्च", "Chilli"),
        "धनिया" to TinyAiProcessor.ItemSpec("धनिया", "Coriander"), "dhaniya" to TinyAiProcessor.ItemSpec("धनिया", "Coriander"),
        "गोभी" to TinyAiProcessor.ItemSpec("गोभी", "Cauliflower"), "gobhi" to TinyAiProcessor.ItemSpec("गोभी", "Cauliflower"),
        "मटर" to TinyAiProcessor.ItemSpec("मटर", "Peas"), "matar" to TinyAiProcessor.ItemSpec("मटर", "Peas"), "peas" to TinyAiProcessor.ItemSpec("मटर", "Peas"),
        "पालक" to TinyAiProcessor.ItemSpec("पालक", "Spinach"), "palak" to TinyAiProcessor.ItemSpec("पालक", "Spinach"), "spinach" to TinyAiProcessor.ItemSpec("पालक", "Spinach"),
        "गाजर" to TinyAiProcessor.ItemSpec("गाजर", "Carrot"), "gajar" to TinyAiProcessor.ItemSpec("गाजर", "Carrot"), "carrot" to TinyAiProcessor.ItemSpec("गाजर", "Carrot"),
        "खीरा" to TinyAiProcessor.ItemSpec("खीरा", "Cucumber"), "kheera" to TinyAiProcessor.ItemSpec("खीरा", "Cucumber"), "cucumber" to TinyAiProcessor.ItemSpec("खीरा", "Cucumber"),
        "दूध" to TinyAiProcessor.ItemSpec("दूध", "Milk"), "doodh" to TinyAiProcessor.ItemSpec("दूध", "Milk"), "milk" to TinyAiProcessor.ItemSpec("दूध", "Milk"),
        "दही" to TinyAiProcessor.ItemSpec("दही", "Curd"), "dahi" to TinyAiProcessor.ItemSpec("दही", "Curd"),
        "मक्खन" to TinyAiProcessor.ItemSpec("मक्खन", "Butter"), "butter" to TinyAiProcessor.ItemSpec("मक्खन", "Butter"),
        "पनीर" to TinyAiProcessor.ItemSpec("पनीर", "Paneer"), "paneer" to TinyAiProcessor.ItemSpec("पनीर", "Paneer"),
        "ब्रेड" to TinyAiProcessor.ItemSpec("ब्रेड", "Bread"), "bread" to TinyAiProcessor.ItemSpec("ब्रेड", "Bread"),
        "अंडे" to TinyAiProcessor.ItemSpec("अंडे", "Eggs"), "anda" to TinyAiProcessor.ItemSpec("अंडे", "Eggs"), "eggs" to TinyAiProcessor.ItemSpec("अंडे", "Eggs"),
        "दाल" to TinyAiProcessor.ItemSpec("दाल", "Lentils"), "daal" to TinyAiProcessor.ItemSpec("दाल", "Lentils"), "dal" to TinyAiProcessor.ItemSpec("दाल", "Lentils"),
        "चावल" to TinyAiProcessor.ItemSpec("चावल", "Rice"), "chawal" to TinyAiProcessor.ItemSpec("चावल", "Rice"), "rice" to TinyAiProcessor.ItemSpec("चावल", "Rice"),
        "चीनी" to TinyAiProcessor.ItemSpec("चीनी", "Sugar"), "cheeni" to TinyAiProcessor.ItemSpec("चीनी", "Sugar"), "sugar" to TinyAiProcessor.ItemSpec("चीनी", "Sugar"),
        "नमक" to TinyAiProcessor.ItemSpec("नमक", "Salt"), "namak" to TinyAiProcessor.ItemSpec("नमक", "Salt"), "salt" to TinyAiProcessor.ItemSpec("नमक", "Salt"),
        "तेल" to TinyAiProcessor.ItemSpec("तेल", "Cooking Oil"), "tel" to TinyAiProcessor.ItemSpec("तेल", "Cooking Oil"), "oil" to TinyAiProcessor.ItemSpec("तेल", "Cooking Oil"),
        "मसाला" to TinyAiProcessor.ItemSpec("मसाला", "Spices"), "masala" to TinyAiProcessor.ItemSpec("मसाला", "Spices"),
        "चाय" to TinyAiProcessor.ItemSpec("चाय", "Tea"), "chai" to TinyAiProcessor.ItemSpec("चाय", "Tea"), "tea" to TinyAiProcessor.ItemSpec("चाय", "Tea"),
        "कॉफ़ी" to TinyAiProcessor.ItemSpec("कॉफ़ी", "Coffee"), "coffee" to TinyAiProcessor.ItemSpec("कॉफ़ी", "Coffee"),
        "फल" to TinyAiProcessor.ItemSpec("फल", "Fruits"), "fruit" to TinyAiProcessor.ItemSpec("फल", "Fruits"), "fruits" to TinyAiProcessor.ItemSpec("फल", "Fruits"),
        "आम" to TinyAiProcessor.ItemSpec("आम", "Mango"), "aam" to TinyAiProcessor.ItemSpec("आम", "Mango"), "mango" to TinyAiProcessor.ItemSpec("आम", "Mango"),
        "सेब" to TinyAiProcessor.ItemSpec("सेब", "Apple"), "seb" to TinyAiProcessor.ItemSpec("सेब", "Apple"), "apple" to TinyAiProcessor.ItemSpec("सेब", "Apple"),
        "केला" to TinyAiProcessor.ItemSpec("केला", "Banana"), "kela" to TinyAiProcessor.ItemSpec("केला", "Banana"), "banana" to TinyAiProcessor.ItemSpec("केला", "Banana"),
        "अंगूर" to TinyAiProcessor.ItemSpec("अंगूर", "Grapes"), "angoor" to TinyAiProcessor.ItemSpec("अंगूर", "Grapes"), "grapes" to TinyAiProcessor.ItemSpec("अंगूर", "Grapes"),
        "संतरा" to TinyAiProcessor.ItemSpec("संतरा", "Orange"), "santra" to TinyAiProcessor.ItemSpec("संतरा", "Orange"), "orange" to TinyAiProcessor.ItemSpec("संतरा", "Orange"),
        "पपीता" to TinyAiProcessor.ItemSpec("पपीता", "Papaya"), "papita" to TinyAiProcessor.ItemSpec("पपीता", "Papaya"), "papaya" to TinyAiProcessor.ItemSpec("पपीता", "Papaya"),
        "अमरूद" to TinyAiProcessor.ItemSpec("अमरूद", "Guava"), "amrood" to TinyAiProcessor.ItemSpec("अमरूद", "Guava"), "guava" to TinyAiProcessor.ItemSpec("अमरूद", "Guava"),
        "तरबूज" to TinyAiProcessor.ItemSpec("तरबूज", "Watermelon"), "tarbooz" to TinyAiProcessor.ItemSpec("तरबूज", "Watermelon"), "watermelon" to TinyAiProcessor.ItemSpec("तरबूज", "Watermelon"),
        "अनार" to TinyAiProcessor.ItemSpec("अनार", "Pomegranate"), "anaar" to TinyAiProcessor.ItemSpec("अनार", "Pomegranate"), "pomegranate" to TinyAiProcessor.ItemSpec("अनार", "Pomegranate")
    )

    val ATTRIBUTES_MAP = mapOf(
        "हरा" to TinyAiProcessor.ItemSpec("हरा", "Green"), "हरे" to TinyAiProcessor.ItemSpec("हरे", "Green"), "हरी" to TinyAiProcessor.ItemSpec("हरी", "Green"),
        "hare" to TinyAiProcessor.ItemSpec("हरे", "Green"), "hara" to TinyAiProcessor.ItemSpec("हरा", "Green"), "green" to TinyAiProcessor.ItemSpec("हरा", "Green"),
        "लाल" to TinyAiProcessor.ItemSpec("लाल", "Red"), "laal" to TinyAiProcessor.ItemSpec("लाल", "Red"), "lal" to TinyAiProcessor.ItemSpec("लाल", "Red"), "red" to TinyAiProcessor.ItemSpec("लाल", "Red"),
        "पीला" to TinyAiProcessor.ItemSpec("पीला", "Yellow"), "पीले" to TinyAiProcessor.ItemSpec("पीले", "Yellow"), "peela" to TinyAiProcessor.ItemSpec("पीला", "Yellow"), "yellow" to TinyAiProcessor.ItemSpec("पीला", "Yellow"),
        "सफेद" to TinyAiProcessor.ItemSpec("सफेद", "White"), "safed" to TinyAiProcessor.ItemSpec("सफेद", "White"), "white" to TinyAiProcessor.ItemSpec("सफेद", "White"),
        "काला" to TinyAiProcessor.ItemSpec("काला", "Black"), "काले" to TinyAiProcessor.ItemSpec("काले", "Black"), "kala" to TinyAiProcessor.ItemSpec("काला", "Black"), "black" to TinyAiProcessor.ItemSpec("काला", "Black"),
        "कच्चा" to TinyAiProcessor.ItemSpec("कच्चा", "Raw"), "कच्चे" to TinyAiProcessor.ItemSpec("कच्चे", "Raw"), "kaccha" to TinyAiProcessor.ItemSpec("कच्चा", "Raw"), "raw" to TinyAiProcessor.ItemSpec("कच्चा", "Raw"),
        "पक्का" to TinyAiProcessor.ItemSpec("पक्का", "Ripe"), "पक्के" to TinyAiProcessor.ItemSpec("पक्के", "Ripe"), "pakka" to TinyAiProcessor.ItemSpec("पक्का", "Ripe"), "ripe" to TinyAiProcessor.ItemSpec("पक्का", "Ripe"),
        "ताजा" to TinyAiProcessor.ItemSpec("ताजा", "Fresh"), "ताजे" to TinyAiProcessor.ItemSpec("ताजे", "Fresh"), "taza" to TinyAiProcessor.ItemSpec("ताजा", "Fresh"), "fresh" to TinyAiProcessor.ItemSpec("ताजा", "Fresh"),
        "छोटा" to TinyAiProcessor.ItemSpec("छोटा", "Small"), "छोटे" to TinyAiProcessor.ItemSpec("छोटे", "Small"), "chota" to TinyAiProcessor.ItemSpec("छोटा", "Small"), "small" to TinyAiProcessor.ItemSpec("छोटा", "Small"),
        "बड़ा" to TinyAiProcessor.ItemSpec("बड़ा", "Large"), "बड़े" to TinyAiProcessor.ItemSpec("बड़े", "Large"), "bada" to TinyAiProcessor.ItemSpec("बड़ा", "Large"), "large" to TinyAiProcessor.ItemSpec("बड़ा", "Large")
    )

    val ACTION_KEYWORDS = listOf(
        "karna hai", "karne hai", "karo", "bhoolna mat", "yaad rakhna", "chahiye",
        "buy", "call", "send", "fix", "clean", "meeting", "submit", "pay", "order", "book",
        "doodh", "khareedna", "baat karna", "email", "reminder", "todo", "to-do",
        "bhejna", "dekhna hai", "milna", "jana hai", "mangwana", "transfer", "note",
        "सब्जी", "खरीदना", "लाना", "देना", "फोन", "कॉल", "भेजना", "जाना", "मिलना"
    )

    fun resolveItemName(spec: TinyAiProcessor.ItemSpec, aiLanguage: String, isDevanagari: Boolean): String =
        when (aiLanguage) {
            "hi" -> spec.hi
            "en" -> spec.en
            else -> if (isDevanagari) spec.hi else spec.en
        }

    fun rephraseAsCleanTitle(raw: String, group: String): String {
        var clean = raw.trim()
        val prefixes = listOf("kaun kaun se", "kaun se", "kya kya", "ye hai", "ye ye", "list banao", "mujhe chahiye", "humko chahiye", "ek kaam karo")
        var lower = clean.lowercase(Locale.ROOT)
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                clean = clean.substring(prefix.length).trim()
                lower = clean.lowercase(Locale.ROOT)
            }
        }
        val cap = clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        return when (group) {
            "Shopping" -> if (!clean.startsWith("Buy", ignoreCase = true) && !clean.startsWith("Khareedna", ignoreCase = true)) "Buy: $cap" else cap
            "Personal" -> if (clean.contains("call") || clean.contains("कॉल") || clean.contains("फोन")) "Call: $cap" else cap
            "Work" -> if (!clean.startsWith("Task:", ignoreCase = true)) "Work: $cap" else cap
            "Urgent" -> "⚠️ Urgent: $cap"
            else -> cap
        }.take(80)
    }

    fun categorizeText(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        val shoppingTerms = listOf("buy", "khareedna", "खरीदना", "sabzi", "सब्जी", "vegetable", "vegetables", "groceries", "kirana", "किराना", "rashan", "राशन", "doodh", "दूध", "bread", "market", "dukaan", "store", "order", "mangwana", "दवा", "medicine")
        val workTerms = listOf("work", "office", "ऑफिस", "project", "प्रोजेक्ट", "meeting", "मीटिंग", "report", "email", "ईमेल", "code", "bug", "client", "क्लाइंट", "boss", "salary", "invoice", "deadline", "task", "टास्क", "kam", "kaam", "काम")
        val personalTerms = listOf("call", "कॉल", "phone", "फोन", "mummy", "मम्मी", "papa", "पापा", "home", "ghar", "घर", "family", "फैमिली", "friend", "दोस्त", "birthday", "बर्थडे", "doctor", "डॉक्टर", "gym", "जिम", "walk", "वॉक")
        val urgentTerms = listOf("urgent", "turant", "तुरंत", "asap", "emergency", "इमरजेंसी", "jaldi", "जल्दी", "pay bill", "bill", "बिल")

        return when {
            shoppingTerms.any { lower.contains(it) } || SHOPPING_ITEMS_MAP.keys.any { lower.contains(it) } -> "Shopping"
            workTerms.any { lower.contains(it) } -> "Work"
            personalTerms.any { lower.contains(it) } -> "Personal"
            urgentTerms.any { lower.contains(it) } -> "Urgent"
            else -> "Ideas"
        }
    }

    fun determinePriority(text: String): Int {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            listOf("urgent", "turant", "asap", "important", "today", "aaj", "emergency", "तुरंत", "जल्दी").any { lower.contains(it) } -> NoteTask.PRIORITY_HIGH
            listOf("later", "baad me", "someday", "maybe", "फुर्सत").any { lower.contains(it) } -> NoteTask.PRIORITY_LOW
            else -> NoteTask.PRIORITY_MEDIUM
        }
    }

    fun isQuickWin(text: String): Boolean {
        val lower = text.lowercase(Locale.ROOT)
        return listOf("call", "phone", "कॉल", "message", "buy", "doodh", "milk", "wish", "remind", "quick", "send", "sabzi", "सब्जी")
            .any { lower.contains(it) } || SHOPPING_ITEMS_MAP.keys.any { lower.contains(it) }
    }
}
