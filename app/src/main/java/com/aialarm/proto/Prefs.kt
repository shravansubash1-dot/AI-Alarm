package com.aialarm.proto

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Language style the AI speaks in. Each has default voices and recognition settings. */
enum class LangMode(
    val label: String,
    val ttsLanguage: String,
    val sttLanguage: String,
    val maleSpeaker: String,
    val femaleSpeaker: String,
) {
    HINGLISH("Hinglish", "hi-IN", "en-IN", "shubh_enhi_companion", "ishita_enhi_companion"),
    TANGLISH("Tanglish", "ta-IN", "en-IN", "vijay_ta_narration", "simran_en_customer"),
    ENGLISH("Indian English", "en-IN", "en-IN", "shubh_enhi_companion", "simran_en_customer"),
}

class Prefs(context: Context) {
    private val p: SharedPreferences =
        context.getSharedPreferences("ai_alarm", Context.MODE_PRIVATE)

    var userName: String
        get() = p.getString("name", "") ?: ""
        set(v) = p.edit().putString("name", v.trim()).apply()

    var hour: Int
        get() = p.getInt("hour", 6)
        set(v) = p.edit().putInt("hour", v).apply()

    var minute: Int
        get() = p.getInt("minute", 30)
        set(v) = p.edit().putInt("minute", v).apply()

    var alarmEnabled: Boolean
        get() = p.getBoolean("enabled", false)
        set(v) = p.edit().putBoolean("enabled", v).apply()

    var female: Boolean
        get() = p.getBoolean("female", false)
        set(v) = p.edit().putBoolean("female", v).apply()

    var langMode: LangMode
        get() = runCatching { LangMode.valueOf(p.getString("lang", LangMode.TANGLISH.name)!!) }
            .getOrDefault(LangMode.TANGLISH)
        set(v) = p.edit().putString("lang", v.name).apply()

    var apiKey: String
        get() = p.getString("api_key", "") ?: ""
        set(v) = p.edit().putString("api_key", v.trim()).apply()

    /** Optional override so voices can be swapped without a new app build. */
    var speakerOverride: String
        get() = p.getString("speaker_override", "") ?: ""
        set(v) = p.edit().putString("speaker_override", v.trim()).apply()

    /** Optional override of the TTS language code, e.g. ta-IN to try Tamil voices. */
    var ttsLangOverride: String
        get() = p.getString("tts_lang_override", "") ?: ""
        set(v) = p.edit().putString("tts_lang_override", v.trim()).apply()

    /** Optional override of the speech-recognition language, e.g. ta-IN. */
    var sttLangOverride: String
        get() = p.getString("stt_lang_override", "") ?: ""
        set(v) = p.edit().putString("stt_lang_override", v.trim()).apply()

    val sttLanguage: String
        get() = sttLangOverride.ifBlank { langMode.sttLanguage }

    val speaker: String
        get() = speakerOverride.ifBlank {
            if (female) langMode.femaleSpeaker else langMode.maleSpeaker
        }

    val ttsLanguage: String
        get() = ttsLangOverride.ifBlank { langMode.ttsLanguage }

    // ----- Per-session state (one "morning") -----
    var snoozeCount: Int
        get() = p.getInt("snooze_count", 0)
        set(v) = p.edit().putInt("snooze_count", v).apply()

    /** Fingerprint of (name, voice, language) the library was generated for. */
    var libraryFingerprint: String
        get() = p.getString("lib_fp", "") ?: ""
        set(v) = p.edit().putString("lib_fp", v).apply()

    val currentFingerprint: String
        get() = "$userName|$speaker|$ttsLanguage|${langMode.name}|v1"

    var tomorrowText: String
        get() = p.getString("tomorrow_text", "") ?: ""
        set(v) = p.edit().putString("tomorrow_text", v).apply()

    /** Last error shown on the settings screen, to help debugging on the phone. */
    var lastError: String
        get() = p.getString("last_error", "") ?: ""
        set(v) = p.edit().putString("last_error", v.take(300)).apply()

    // ----- Cost tracking (per calendar month) -----
    private fun monthKey(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    fun addTtsChars(n: Int) = addCounter("tts_chars", n)
    fun addLlmTokens(n: Int) = addCounter("llm_tokens", n)
    fun addLiveReply() = addCounter("live_replies", 1)
    fun addMorning() = addCounter("mornings", 1)

    fun counter(name: String): Int = p.getInt("${monthKey()}_$name", 0)

    private fun addCounter(name: String, n: Int) {
        val k = "${monthKey()}_$name"
        p.edit().putInt(k, p.getInt(k, 0) + n).apply()
    }

    /** Rough ₹ estimate: Bulbul v4 Flash ₹2 per 1,000 chars; Sarvam-105B ≈ ₹25 per 1M tokens (upper bound). */
    fun estimatedRupeesThisMonth(): Double =
        counter("tts_chars") * 2.0 / 1000.0 + counter("llm_tokens") * 25.0 / 1_000_000.0
}
