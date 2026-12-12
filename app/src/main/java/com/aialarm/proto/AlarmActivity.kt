package com.aialarm.proto

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The talking alarm. Shown over the lock screen. Runs one wake-up "session":
 * speak → listen → decide (snooze / awake check / argue / escalate) → repeat.
 */
class AlarmActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: Job? = null

    private lateinit var prefs: Prefs
    private lateinit var library: VoiceLibrary
    private lateinit var audio: AudioPlayer
    private lateinit var listener: Listener
    private lateinit var sarvam: SarvamClient

    private lateinit var aiText: TextView
    private lateinit var heardText: TextView
    private lateinit var statusText: TextView
    private lateinit var snoozeBtn: Button

    private val history = ArrayList<Pair<String, String>>() // (role, content) for the LLM
    private var liveRepliesLeft = MAX_LIVE_REPLIES
    private var loudness = 0.6f
    private var lastSaid: String? = null
    private var busy = false // true while handling a button press

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        prefs = Prefs(this)
        library = VoiceLibrary(this, prefs)
        audio = AudioPlayer(this)
        listener = Listener(this) { prefs.sttLanguage }
        sarvam = SarvamClient(prefs)

        buildUi()
        AlarmScheduler.clearNotification(this) // stops the notification's ringtone; we take over

        val isSnoozeReturn = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)
        session = scope.launch { runSession(isSnoozeReturn) }
    }

    // ------------------------------------------------------------------ session logic

    private suspend fun runSession(snoozeReturn: Boolean, resumed: Boolean = false) {
        audio.setLoudness(loudness)
        if (!resumed) {
            val opener = when {
                snoozeReturn -> library.pick(Cat.BACK)
                else -> library.takeTomorrowGreeting() ?: library.pick(Cat.GREETING)
            }
            say(opener)
        }

        var escalating = prefs.snoozeCount >= MAX_SNOOZES
        var silentStreak = 0
        var cycle = 0

        while (true) {
            cycle++
            val heard = hear()
            when (Intents.classify(heard)) {
                Heard.SNOOZE -> {
                    if (handleSnooze()) return
                    escalating = true
                }
                Heard.AWAKE -> if (awakeCheck()) return
                Heard.OTHER -> {
                    silentStreak = 0
                    reply(heard.orEmpty())
                }
                Heard.SILENT -> {
                    silentStreak++
                    louder()
                    if (silentStreak >= 2) {
                        audio.ringBurst(5_000)
                        silentStreak = 0
                    }
                    say(library.pick(if (cycle % 3 == 0) Cat.SING else Cat.ESCALATE, lastSaid))
                }
            }
            if (escalating && cycle % 2 == 0) louder()
            if (cycle > 40) { // safety net: someone is very asleep, or the mic is broken
                while (true) audio.ringBurst(10_000)
            }
        }
    }

    /** Returns true if the alarm was snoozed (screen closes). */
    private suspend fun handleSnooze(): Boolean {
        return when (prefs.snoozeCount) {
            0 -> { snoozeNow(Cat.SNOOZE_OK_1); true }
            1 -> { snoozeNow(Cat.SNOOZE_OK_2); true }
            else -> {
                snoozeBtn.isEnabled = false
                snoozeBtn.text = "No more snoozes"
                louder()
                say(library.pick(Cat.REFUSE, lastSaid))
                false
            }
        }
    }

    private suspend fun snoozeNow(cat: Cat) {
        prefs.snoozeCount = prefs.snoozeCount + 1
        say(library.pick(cat))
        AlarmScheduler.scheduleSnooze(this)
        finish()
    }

    /** Asks what day it is. Returns true if the user passed and the alarm is done. */
    private suspend fun awakeCheck(): Boolean {
        say(library.pick(Cat.AWAKE_CHECK))
        val answer = if (canListen()) hear() else ""
        if (canListen() && !Intents.saysToday(answer)) {
            louder()
            say(library.pick(Cat.WRONG_DAY))
            return false
        }
        finishMorning()
        return true
    }

    private suspend fun finishMorning() {
        say(library.pick(Cat.AWAKE_ACK))
        prefs.snoozeCount = 0
        prefs.addMorning()
        statusText.text = "Have a great day! Preparing tomorrow's greeting…"
        // Write and voice tomorrow's fresh greeting now, while the phone is awake and online.
        withTimeoutOrNull(20_000) {
            runCatching { prepareTomorrow() }.onFailure { prefs.lastError = "Tomorrow line: ${it.message}" }
        }
        finish()
    }

    private suspend fun prepareTomorrow() {
        if (prefs.apiKey.isBlank()) return
        val prompt = """
            Write tomorrow morning's wake-up greeting for ${library.fill("{name}")}. Tomorrow is ${Intents.tomorrowName()}.
            ${styleInstruction()}
            One or two short sentences, at most 22 words. Playful, different from a generic "good morning".
            Do not mention a specific clock time. Output only the line itself.
        """.trimIndent()
        val line = sarvam.chat(listOf("user" to prompt), maxTokens = 100)
        if (line.length in 5..220) library.saveTomorrowGreeting(line)
    }

    /** Answers an excuse or random remark. Uses the LLM a few times per morning, then canned lines. */
    private suspend fun reply(heard: String) {
        val canUseLive = prefs.apiKey.isNotBlank() && liveRepliesLeft > 0
        if (canUseLive) {
            val result = withTimeoutOrNull(9_000) {
                runCatching {
                    history.add("user" to heard)
                    val text = sarvam.chat(listOf("system" to systemPrompt()) + history.takeLast(6))
                    val audioBytes = sarvam.speak(text)
                    val f = java.io.File(cacheDir, "live.wav").apply { writeBytes(audioBytes) }
                    VoiceLibrary.Line(text, f)
                }.onFailure { prefs.lastError = "Live reply: ${it.message}" }.getOrNull()
            }
            if (result != null) {
                liveRepliesLeft--
                prefs.addLiveReply()
                say(result)
                return
            }
        }
        say(library.pick(Cat.EXCUSE, lastSaid))
    }

    private fun systemPrompt(): String {
        val snoozes = prefs.snoozeCount
        val mood = when {
            snoozes >= MAX_SNOOZES -> "Snoozes are used up. Be firm, cheeky and relentless, but never mean."
            snoozes == 1 -> "They've already snoozed once. Be teasing and a bit impatient."
            else -> "First wake-up. Be warm, funny and energetic."
        }
        return """
            You are a talking alarm clock waking up ${library.fill("{name}")}. It is ${
                SimpleDateFormat("EEEE h:mm a", Locale.ENGLISH).format(Date())
            }.
            $mood Snoozes used: $snoozes of $MAX_SNOOZES. Never grant a snooze yourself.
            ${styleInstruction()}
            Reply in one or two short spoken sentences, at most 25 words. No emojis, no lists, no stage directions.
            Respond to what they said, then push them to get out of bed. Use gender-neutral wording.
        """.trimIndent()
    }

    private fun styleInstruction(): String = when (prefs.langMode) {
        LangMode.TANGLISH -> "Speak casual Chennai-style Tanglish: Tamil words written in Tamil script, mixed naturally with English words written in English."
        LangMode.HINGLISH -> "Speak casual Hinglish: Hindi words written in Devanagari, mixed naturally with English words written in English."
        LangMode.ENGLISH -> "Speak casual, friendly Indian English."
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun say(line: VoiceLibrary.Line) {
        aiText.text = line.text
        lastSaid = line.text
        if (line.text.isNotBlank()) history.add("assistant" to line.text)
        audio.play(line)
    }

    private suspend fun hear(): String? {
        if (!canListen()) {
            delay(4_000) // no mic: give the buttons a chance, then keep nagging
            return ""
        }
        heardText.text = "🎤 Listening…"
        val text = listener.listen()
        heardText.text = if (text.isNullOrBlank()) "(silence)" else "You: $text"
        return text
    }

    private fun canListen(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            listener.available

    private fun louder() {
        loudness = (loudness + 0.1f).coerceAtMost(1f)
        audio.setLoudness(loudness)
        updateStatus()
    }

    /** Button presses interrupt whatever is being said or heard. */
    private fun interrupt(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        session?.cancel()
        audio.stop()
        listener.cancel()
        session = scope.launch {
            try {
                action()
            } finally {
                busy = false
            }
            if (!isFinishing) runSession(snoozeReturn = true, resumed = true)
        }
    }

    // ------------------------------------------------------------------ UI

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#101820"))
            setPadding(48, 120, 48, 64)
        }
        val clock = TextView(this).apply {
            text = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
            textSize = 64f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        aiText = TextView(this).apply {
            textSize = 24f
            setTextColor(Color.parseColor("#FFD166"))
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 24)
        }
        heardText = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.parseColor("#9FB3C8"))
            gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#9FB3C8"))
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 48)
        }
        snoozeBtn = Button(this).apply {
            text = "Snooze 5 min"
            textSize = 20f
            setOnClickListener { interrupt { handleSnooze() } }
        }
        val awakeBtn = Button(this).apply {
            text = "I'm awake"
            textSize = 20f
            setOnClickListener { interrupt { awakeCheck() } }
        }
        val emergency = TextView(this).apply {
            text = "Hold here for 3 seconds to force-stop"
            textSize = 12f
            setTextColor(Color.parseColor("#5C6B7A"))
            gravity = Gravity.CENTER
            setPadding(0, 64, 0, 0)
            setOnLongClickListener {
                scope.launch {
                    delay(2_500)
                    prefs.snoozeCount = 0
                    finish()
                }
                true
            }
        }
        listOf(clock, aiText, heardText, statusText, snoozeBtn, awakeBtn, emergency).forEach {
            root.addView(it, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = 12 })
        }
        setContentView(root)
        if (prefs.snoozeCount >= MAX_SNOOZES) {
            snoozeBtn.isEnabled = false
            snoozeBtn.text = "No more snoozes"
        }
        updateStatus()
    }

    private fun updateStatus() {
        statusText.text = "Snoozes used: ${prefs.snoozeCount}/$MAX_SNOOZES   •   Volume ${(loudness * 100).toInt()}%"
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Back does nothing during an alarm — that's the point.
    }

    override fun onDestroy() {
        scope.cancel()
        listener.cancel()
        audio.release()
        super.onDestroy()
    }

    companion object {
        const val MAX_SNOOZES = 2
        const val MAX_LIVE_REPLIES = 4 // cost cap: live AI replies per morning
    }
}
