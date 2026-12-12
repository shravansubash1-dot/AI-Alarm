package com.aialarm.proto

import java.util.Calendar

enum class Heard { SILENT, SNOOZE, AWAKE, OTHER }

/**
 * Rule-based understanding of the two things that matter most (snooze / I'm awake).
 * Runs on the phone, so it's free and instant. Everything else goes to the LLM.
 */
object Intents {

    private val snooze = listOf(
        "snooze", "five more", "5 more", "5 minute", "five minute", "few more minutes", "more minutes",
        "let me sleep", "sleep more", "later", "not now", "one more minute", "two more minutes",
        // Tanglish (romanised and Tamil script)
        "innum konjam", "konjam neram", "anju nimisham", "aanju nimisham", "thoonganum", "thungaren",
        "இன்னும் கொஞ்சம்", "கொஞ்ச நேரம்", "அஞ்சு நிமிஷம்", "தூங்கணும்",
        // Hinglish (romanised and Devanagari)
        "thodi der", "paanch minute", "aur sone do", "sone do", "baad mein",
        "थोड़ी देर", "पांच मिनट", "पाँच मिनट", "सोने दो", "बाद में",
    )

    private val awake = listOf(
        "i'm up", "i am up", "im up", "i'm awake", "i am awake", "im awake", "awake", "getting up",
        "i got up", "okay i'm up", "stop", "i'm out of bed",
        "ezhundhuten", "ezhunthuten", "ezhundhutten", "ezhunden", "எழுந்துட்டேன்", "எழுந்தாச்சு",
        "uth gaya", "uth gayi", "uth gaye", "jaag gaya", "jaag gayi", "उठ गया", "उठ गई", "जाग गया", "जाग गई",
    )

    fun classify(raw: String?): Heard {
        val t = raw?.lowercase()?.trim().orEmpty()
        if (t.isEmpty()) return Heard.SILENT
        if (snooze.any { t.contains(it) }) return Heard.SNOOZE
        if (awake.any { t.contains(it) }) return Heard.AWAKE
        return Heard.OTHER
    }

    private val days: Map<Int, List<String>> = mapOf(
        Calendar.SUNDAY to listOf("sunday", "nyayiru", "gnayiru", "nayiru", "ஞாயிறு", "ravivar", "itwar", "itvar", "रविवार", "इतवार"),
        Calendar.MONDAY to listOf("monday", "thingal", "thinkal", "திங்கள்", "somvar", "सोमवार"),
        Calendar.TUESDAY to listOf("tuesday", "sevvai", "chevvai", "செவ்வாய்", "mangalvar", "mangalwar", "मंगलवार"),
        Calendar.WEDNESDAY to listOf("wednesday", "budhan", "puthan", "buthan", "புதன்", "budhvar", "budhwar", "बुधवार"),
        Calendar.THURSDAY to listOf("thursday", "viyazhan", "vyazhan", "viyalan", "வியாழன்", "guruvar", "guruwar", "veervar", "गुरुवार", "वीरवार"),
        Calendar.FRIDAY to listOf("friday", "velli", "வெள்ளி", "shukravar", "shukrawar", "शुक्रवार"),
        Calendar.SATURDAY to listOf("saturday", "sani", "shani", "சனி", "shanivar", "shaniwar", "शनिवार"),
    )

    /** True if [raw] names today's weekday in English, Tamil or Hindi. */
    fun saysToday(raw: String?): Boolean {
        val t = raw?.lowercase().orEmpty()
        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return days[today].orEmpty().any { t.contains(it) }
    }

    fun tomorrowName(): String {
        val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        return days[c.get(Calendar.DAY_OF_WEEK)]!!.first().replaceFirstChar { it.uppercase() }
    }
}
