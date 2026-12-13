package com.example.core.ai

data class NormalizedInput(
    val rawText: String,
    val normalizedText: String,
    val detectedLanguage: String, // "en", "hi", "hinglish"
    val wasNormalized: Boolean,
)

/**
 * Normalizes Hindi (Devanagari) and Romanized Hinglish voice transcripts into clean
 * English intent strings before passing them to the English-focused Nemotron reasoning model.
 */
object HindiHinglishNormalizer {

    private val devanagariRegex = Regex("""[\u0900-\u097F]""")

    private val devanagariLexicon: List<Pair<Regex, String>> = listOf(
        Regex("यूट्यूब") to "YouTube",
        Regex("व्हाट्सएप|व्हाट्सऐप") to "WhatsApp",
        Regex("सेटिंग्स|सेटिंग") to "Settings",
        Regex("क्रोम") to "Chrome",
        Regex("कैमरा") to "Camera",
        Regex("फ्लैशलाइट|टॉर्च") to "flashlight",
        Regex("बैटरी") to "battery",
        Regex("वॉल्यूम|आवाज़|आवाज") to "volume",
        Regex("ब्राइटनेस|रोशनी") to "brightness",
        Regex("वाईफाई|वाई-फाई") to "Wi-Fi",
        Regex("ब्लूटूथ") to "Bluetooth",
        Regex("स्क्रीन") to "screen",
        Regex("नोटिफिकेशन|सूचनाएं") to "notifications",
        Regex("संदेश|मैसेज") to "message",
        Regex("कॉल|फोन") to "call",
        Regex("गाना|संगीत|म्यूजिक") to "music",
        Regex("समय|टाइम|वक्त") to "time",
        Regex("होम|घर") to "home",
        Regex("खोलो|खोलें|चलाओ|शुरू करो|चालू करो|ऑन करो") to "open/turn on",
        Regex("बंद करो|रोको|ऑफ करो") to "turn off/stop",
        Regex("कितनी है|कितना है|क्या है|बताओ|दिखाओ") to "check/tell",
        Regex("बढ़ाओ|ज्यादा करो") to "increase",
        Regex("कम करो|घटाओ") to "decrease",
        Regex("भेजो") to "send",
        Regex("पढ़ो|सुनाओ") to "read",
        Regex("अलार्म") to "alarm",
        Regex("टाइमर") to "timer",
        Regex("सुबह") to "morning",
        Regex("मीटिंग|कैलेंडर") to "calendar",
        Regex("ईमेल|मेल") to "email",
        Regex("टास्क|काम") to "task",
        Regex("ब्रीफिंग") to "briefing",
        Regex("मौसम") to "weather",
        Regex("रास्ता|नेविगेट|दिशा") to "navigate",
        Regex("खोजो|सर्च") to "search",
    )

    private val hinglishIndicators = setOf(
        "kholo", "khol", "chalu", "band", "karo", "kar", "kardo", "batao", "bata",
        "kitna", "kitni", "bhejo", "bhej", "sunao", "padho", "dikhao", "badhao",
        "kam", "ghatao", "lagao", "samay", "gaana", "rok", "roko", "aage", "peeche",
        "mera", "meri", "mujhe", "kya", "hua", "hai", "pe", "par", "ko", "aur",
        "jalao", "bujhao", "chala", "chalao", "wapas", "jao", "dekho",
        "alarm", "timer", "subah", "kal", "aaj", "baje", "likho", "jodo",
        "mausam", "weather", "rasta", "dhundo", "search",
    )

    private val directIntentPatterns: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("""^(.+?)\s+(?:kholo|khol\s*do|open\s+karo|chalu\s+karo|start\s+karo)$""", RegexOption.IGNORE_CASE) to { m ->
            val target = cleanTarget(m.groupValues[1])
            when {
                target.contains("flashlight", true) || target.contains("torch", true) ->
                    "Turn on the flashlight."
                else -> "Open $target."
            }
        },
        Regex("""^(?:open|launch)\s+(.+?)\s+karo$""", RegexOption.IGNORE_CASE) to { m ->
            "Open ${cleanTarget(m.groupValues[1])}."
        },
        Regex("""^(?:dnd|do\s+not\s+disturb)\s+(?:on\s+karo|chalu\s+karo|lagao)$""", RegexOption.IGNORE_CASE) to {
            "Turn on Do Not Disturb mode."
        },
        Regex("""^(?:dnd|do\s+not\s+disturb)\s+(?:off\s+karo|band\s+karo|hatao)$""", RegexOption.IGNORE_CASE) to {
            "Turn off Do Not Disturb mode."
        },
        Regex("""^(.+?)\s+(?:on\s+karo|on\s+kardo|jalao|chalu\s+kar\s*do)$""", RegexOption.IGNORE_CASE) to { m ->
            val target = cleanTarget(m.groupValues[1])
            "Turn on $target."
        },
        Regex("""^(.+?)\s+(?:off\s+karo|off\s+kardo|band\s+karo|band\s+kardo|bujhao)$""", RegexOption.IGNORE_CASE) to { m ->
            val target = cleanTarget(m.groupValues[1])
            "Turn off $target."
        },
        Regex("""^(?:meri\s+|mera\s+)?battery\s+(?:kitni|kya|percentage|status).*$""", RegexOption.IGNORE_CASE) to {
            "What is my current battery percentage and charging status?"
        },
        Regex("""^(?:abhi\s+)?(?:kya\s+)?(?:time|samay)\s+(?:hua\s+hai|hai|batao).*$""", RegexOption.IGNORE_CASE) to {
            "What is the current time and date?"
        },
        Regex("""^(?:volume|awaz|aawaz)\s+(?:badhao|zyada\s+karo|increase\s+karo|up)$""", RegexOption.IGNORE_CASE) to {
            "Increase the media volume."
        },
        Regex("""^(?:volume|awaz|aawaz)\s+(?:kam\s+karo|ghatao|decrease\s+karo|down)$""", RegexOption.IGNORE_CASE) to {
            "Decrease the media volume."
        },
        Regex("""^(?:volume|awaz|aawaz)\s+(\d{1,3})\s*(?:percent|%)?\s*(?:karo|kar\s*do|set\s*karo)?$""", RegexOption.IGNORE_CASE) to { m ->
            "Set media volume to ${m.groupValues[1]} percent."
        },
        Regex("""^(?:gaana|music|song)\s+(?:rok|roko|band\s+karo|pause\s+karo)$""", RegexOption.IGNORE_CASE) to {
            "Pause media playback."
        },
        Regex("""^(?:gaana|music|song)\s+(?:chalao|play\s+karo|resume\s+karo|shuru\s+karo)$""", RegexOption.IGNORE_CASE) to {
            "Resume or play media playback."
        },
        Regex("""^(?:next|agla)\s+(?:gaana|song|track)(?:\s+chalao|\s+lagao)?$""", RegexOption.IGNORE_CASE) to {
            "Skip to the next media track."
        },
        Regex("""^(?:previous|pichla)\s+(?:gaana|song|track)(?:\s+chalao|\s+lagao)?$""", RegexOption.IGNORE_CASE) to {
            "Go to the previous media track."
        },
        Regex("""^(?:home\s+(?:screen\s+)?(?:pe\s+)?jao|ghar\s+jao|wapas\s+home)$""", RegexOption.IGNORE_CASE) to {
            "Return to the Android home screen."
        },
        Regex("""^(?:mere\s+)?notifications?\s+(?:padho|sunao|batao|check\s+karo).*$""", RegexOption.IGNORE_CASE) to {
            "Read my recent notifications."
        },
        Regex("""^screen\s+(?:pe|par)\s+kya\s+hai.*$""", RegexOption.IGNORE_CASE) to {
            "Inspect the current screen and tell me what is visible."
        },
        Regex("""^(.+?)\s+ko\s+call\s+(?:karo|lagao)$""", RegexOption.IGNORE_CASE) to { m ->
            "Call ${cleanTarget(m.groupValues[1])}."
        },
        Regex("""^(.+?)\s+ko\s+(?:whatsapp\s+(?:pe|par)\s+)?(?:message|msg)\s+bhejo(?:\s+ki)?\s+(.+)$""", RegexOption.IGNORE_CASE) to { m ->
            val contact = cleanTarget(m.groupValues[1])
            val body = m.groupValues[2].trim()
            val viaWhatsapp = m.value.contains("whatsapp", ignoreCase = true)
            if (viaWhatsapp) {
                "Prepare a WhatsApp message to $contact saying: $body"
            } else {
                "Compose a message to $contact saying: $body"
            }
        },
        Regex("""^(?:subah\s+|kal\s+)?(\d{1,2})(?::(\d{2}))?\s*(?:am|pm|baje)?\s*(?:ka\s+)?alarm\s+(?:lagao|set\s*karo).*$""", RegexOption.IGNORE_CASE) to { m ->
            val hr = m.groupValues[1]
            val min = m.groupValues[2].ifBlank { "00" }
            val hasPm = m.value.contains("pm", true) || m.value.contains("shaam", true)
            val suffix = if (hasPm) " PM" else " AM"
            "Set an alarm for $hr:$min$suffix."
        },
        Regex("""^(\d{1,3})\s*(?:minute|min|minutes|second|sec|seconds|hour|hours|ghante)\s*(?:ka\s+)?timer\s+(?:lagao|set\s*karo|chalu\s*karo).*$""", RegexOption.IGNORE_CASE) to { m ->
            val amount = m.groupValues[1]
            val unit = when {
                m.value.contains("hour", true) || m.value.contains("ghante", true) -> "hours"
                m.value.contains("sec", true) -> "seconds"
                else -> "minutes"
            }
            "Start a timer for $amount $unit."
        },
        Regex("""^(?:meri\s+|aaj\s+ki\s+)?(?:morning\s+|subah\s+ki\s+)?briefing\s+(?:sunao|batao|do|chalao).*$""", RegexOption.IGNORE_CASE) to {
            "Give me my morning briefing."
        },
        Regex("""^(?:aaj\s+(?:ka|ki)\s+)?(?:schedule|calendar|meetings?)\s+(?:batao|dikhao|kya\s+hai|check\s+karo).*$""", RegexOption.IGNORE_CASE) to {
            "Show my upcoming Google Calendar events."
        },
        Regex("""^(?:mere\s+)?unread\s+(?:emails?|mails?)\s+(?:padho|batao|check\s+karo).*$""", RegexOption.IGNORE_CASE) to {
            "Read my recent unread Gmail emails."
        },
        Regex("""^(?:mere\s+)?tasks?\s+(?:batao|dikhao|kya\s+hain).*$""", RegexOption.IGNORE_CASE) to {
            "List my open Google Tasks."
        },
        Regex("""^(.+?)\s+(?:routine|workflow)\s+(?:chalao|run\s*karo|start\s*karo)$""", RegexOption.IGNORE_CASE) to { m ->
            "Run routine ${cleanTarget(m.groupValues[1])}."
        },
        Regex("""^(?:(.+?)\s+(?:ka|ki|mein|me)\s+)?(?:mausam|weather)\s+(?:kaisa\s+hai|batao|check\s+karo|kya\s+hai).*$""", RegexOption.IGNORE_CASE) to { m ->
            val city = cleanTarget(m.groupValues[1]).ifBlank { "current city" }
            "Get the live weather forecast and air quality for $city."
        },
        Regex("""^(.+?)\s+(?:ka\s+rasta\s+dikhao|pe\s+navigate\s+karo|maps\s+(?:pe|par)\s+le\s+chalo)$""", RegexOption.IGNORE_CASE) to { m ->
            "Navigate in Maps to ${cleanTarget(m.groupValues[1])}."
        },
        Regex("""^(.+?)\s+(?:ke\s+baare\s+mein\s+)?(?:search|dhundo|khojo)(?:\s+karo)?$""", RegexOption.IGNORE_CASE) to { m ->
            "Search the web for ${cleanTarget(m.groupValues[1])}."
        },
    )

    fun normalize(rawInput: String): NormalizedInput {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return NormalizedInput(rawText = "", normalizedText = "", detectedLanguage = "en", wasNormalized = false)
        }

        val hasDevanagari = devanagariRegex.containsMatchIn(trimmed)
        var working = trimmed

        if (hasDevanagari) {
            for ((regex, replacement) in devanagariLexicon) {
                working = regex.replace(working, replacement)
            }
        }

        // Strip leading wake words if captured in the same utterance
        working = working
            .replace(Regex("""^(?:maxxen|maxen|maxon|hello\s+ai)[,\s:]+""", RegexOption.IGNORE_CASE), "")
            .trim()

        val tokens = working.lowercase().split(Regex("""\s+""")).map { it.trim(',', '.', '?', '!') }
        val isHinglish = !hasDevanagari && tokens.any { it in hinglishIndicators }

        for ((pattern, builder) in directIntentPatterns) {
            val match = pattern.matchEntire(working)
            if (match != null) {
                val normalized = builder(match)
                val lang = when {
                    hasDevanagari -> "hi"
                    isHinglish -> "hinglish"
                    else -> "en"
                }
                return NormalizedInput(
                    rawText = trimmed,
                    normalizedText = normalized,
                    detectedLanguage = lang,
                    wasNormalized = !normalized.equals(trimmed, ignoreCase = true),
                )
            }
        }

        // Word-level Hinglish cleanup fallback
        val normalizedWords = if (hasDevanagari || isHinglish) {
            translateFragments(working)
        } else {
            working
        }

        val lang = when {
            hasDevanagari -> "hi"
            isHinglish -> "hinglish"
            else -> "en"
        }

        return NormalizedInput(
            rawText = trimmed,
            normalizedText = normalizedWords,
            detectedLanguage = lang,
            wasNormalized = hasDevanagari || isHinglish,
        )
    }

    private fun cleanTarget(raw: String): String {
        return raw.trim()
            .replace(Regex("""^(?:please|zara|mera|meri|mere)\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun translateFragments(input: String): String {
        var text = input
        val replacements = listOf(
            Regex("""\bkholo\b|\bkhol\s*do\b""", RegexOption.IGNORE_CASE) to "open",
            Regex("""\bband\s*karo\b""", RegexOption.IGNORE_CASE) to "turn off",
            Regex("""\bchalu\s*karo\b|\bon\s*karo\b""", RegexOption.IGNORE_CASE) to "turn on",
            Regex("""\bkitni\s*hai\b|\bkitna\s*hai\b""", RegexOption.IGNORE_CASE) to "what is",
            Regex("""\bbatao\b""", RegexOption.IGNORE_CASE) to "tell me",
            Regex("""\bpadho\b|\bsunao\b""", RegexOption.IGNORE_CASE) to "read",
            Regex("""\bbhejo\b""", RegexOption.IGNORE_CASE) to "send",
            Regex("""\bbadhao\b""", RegexOption.IGNORE_CASE) to "increase",
            Regex("""\bkam\s*karo\b""", RegexOption.IGNORE_CASE) to "decrease",
        )
        for ((regex, rep) in replacements) {
            text = regex.replace(text, rep)
        }
        return text.replace(Regex("""\s+"""), " ").trim()
    }
}
