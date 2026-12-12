package com.aialarm.proto

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Settings screen: name, time, voice, language, API key, voice-line preparation, tests, cost meter. */
class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: Prefs
    private lateinit var library: VoiceLibrary

    private lateinit var nameIn: EditText
    private lateinit var timePicker: TimePicker
    private lateinit var femaleBtn: RadioButton
    private lateinit var langGroup: RadioGroup
    private lateinit var keyIn: EditText
    private lateinit var speakerIn: EditText
    private lateinit var ttsLangIn: EditText
    private lateinit var sttLangIn: EditText
    private lateinit var status: TextView
    private lateinit var prepareBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        library = VoiceLibrary(this, prefs)
        AlarmScheduler.ensureChannel(this)
        buildUi()
        askBasicPermissions()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun saveFields() {
        prefs.userName = nameIn.text.toString()
        prefs.hour = timePicker.hour
        prefs.minute = timePicker.minute
        prefs.female = femaleBtn.isChecked
        prefs.langMode = LangMode.entries[langGroup.indexOfChild(findViewById(langGroup.checkedRadioButtonId)).coerceAtLeast(0)]
        val key = keyIn.text.toString()
        if (key.isNotBlank()) prefs.apiKey = key
        prefs.speakerOverride = speakerIn.text.toString()
        prefs.ttsLangOverride = ttsLangIn.text.toString()
        prefs.sttLangOverride = sttLangIn.text.toString()
    }

    private fun setAlarm() {
        saveFields()
        prefs.alarmEnabled = true
        val at = AlarmScheduler.scheduleDaily(this)
        toast("Alarm set for " + SimpleDateFormat("EEE h:mm a", Locale.getDefault()).format(Date(at)))
        refreshStatus()
    }

    private fun turnOff() {
        prefs.alarmEnabled = false
        AlarmScheduler.cancelAll(this)
        toast("Alarm off")
        refreshStatus()
    }

    private fun prepareVoices() {
        saveFields()
        if (prefs.apiKey.isBlank()) { toast("Add your Sarvam API key first"); return }
        prepareBtn.isEnabled = false
        scope.launch {
            try {
                library.generate { done, total -> prepareBtn.text = "Preparing voice lines… $done/$total" }
                toast("Voice lines ready")
            } catch (e: Exception) {
                prefs.lastError = "Voice lines: ${e.message}"
                toast("Failed: ${e.message}")
            } finally {
                prepareBtn.isEnabled = true
                prepareBtn.text = "Prepare voice lines"
                refreshStatus()
            }
        }
    }

    private fun testIn10s() {
        saveFields()
        prefs.snoozeCount = 0
        AlarmScheduler.scheduleTest(this, 10)
        toast("Test alarm in 10 seconds — lock your phone now")
    }

    private fun refreshStatus() {
        val sb = StringBuilder()
        sb.append(if (prefs.alarmEnabled) "⏰ Alarm ON for %d:%02d daily\n".format(prefs.hour, prefs.minute) else "⏰ Alarm OFF\n")
        sb.append(if (library.isReady) "🔊 Voice lines ready (${prefs.speaker})\n" else "🔊 Voice lines NOT prepared — using the phone's robotic voice\n")
        sb.append(if (library.tomorrowFile.exists()) "✨ Tomorrow's fresh greeting is ready\n" else "")
        sb.append("🎤 Speech recognition: ${if (Listener(this) { "" }.available) "available" else "NOT available on this phone"}\n")
        if (Build.VERSION.SDK_INT >= 34) {
            val ok = getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            sb.append(if (ok) "📱 Lock-screen alarm: allowed\n" else "📱 Lock-screen alarm: BLOCKED — tap the button below\n")
        }
        val mornings = prefs.counter("mornings")
        val rupees = prefs.estimatedRupeesThisMonth()
        sb.append("\n💸 This month: ${prefs.counter("tts_chars")} voice characters, ")
        sb.append("${prefs.counter("llm_tokens")} AI tokens, ${prefs.counter("live_replies")} live replies\n")
        sb.append("   ≈ ₹%.2f total".format(rupees))
        if (mornings > 0) sb.append(" over $mornings mornings (≈ ₹%.2f per morning)".format(rupees / mornings))
        if (prefs.lastError.isNotBlank()) sb.append("\n\n⚠️ Last error: ${prefs.lastError}")
        status.text = sb.toString()
    }

    // ------------------------------------------------------------------ permissions

    private fun askBasicPermissions() {
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        val missing = wanted.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    private fun openFullScreenSetting() {
        if (Build.VERSION.SDK_INT >= 34) {
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            }.onFailure { openAppSettings() }
        } else toast("Not needed on this Android version")
    }

    private fun openBatterySetting() {
        runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            .onFailure { openAppSettings() }
        toast("Find 'AI Alarm' and set it to 'Don't optimise' / 'Unrestricted'")
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    // ------------------------------------------------------------------ UI

    private fun buildUi() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 80)
        }
        fun header(t: String) = col.addView(TextView(this).apply {
            text = t; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, 36, 0, 8)
        })
        fun note(t: String) = col.addView(TextView(this).apply {
            text = t; textSize = 13f; setTextColor(Color.GRAY)
        })
        fun field(hint: String, value: String, password: Boolean = false) = EditText(this).apply {
            this.hint = hint
            setText(value)
            if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            col.addView(this)
        }
        fun button(t: String, onClick: () -> Unit) = Button(this).apply {
            text = t; setOnClickListener { onClick() }; col.addView(this)
        }

        col.addView(TextView(this).apply {
            text = "AI Alarm — prototype"; textSize = 26f; typeface = Typeface.DEFAULT_BOLD
        })

        header("Your name")
        nameIn = field("What should the alarm call you?", prefs.userName)

        header("Wake-up time")
        timePicker = TimePicker(this).apply {
            setIs24HourView(false)
            hour = prefs.hour
            minute = prefs.minute
        }
        col.addView(timePicker)

        header("Voice")
        val genderGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val maleBtn = RadioButton(this).apply { text = "Male"; id = View.generateViewId() }
        femaleBtn = RadioButton(this).apply { text = "Female"; id = View.generateViewId() }
        genderGroup.addView(maleBtn); genderGroup.addView(femaleBtn)
        genderGroup.check(if (prefs.female) femaleBtn.id else maleBtn.id)
        col.addView(genderGroup)

        header("Language style")
        langGroup = RadioGroup(this)
        LangMode.entries.forEach { mode ->
            val rb = RadioButton(this).apply { text = mode.label; id = View.generateViewId() }
            langGroup.addView(rb)
            if (mode == prefs.langMode) langGroup.check(rb.id)
        }
        col.addView(langGroup)

        header("Sarvam API key")
        keyIn = field(if (prefs.apiKey.isBlank()) "Paste your key from sarvam.ai" else "Saved ✓ (paste to replace)", "", password = true)
        note("Stored only on this phone.")

        header("Setup")
        button("1. Save & set alarm") { setAlarm() }
        prepareBtn = button("2. Prepare voice lines") { prepareVoices() }
        note("Voices all ~25 lines once in your chosen voice (about ₹3–4 of your free credit). Redo it if you change name, voice or language.")
        button("3. Allow lock-screen alarm") { openFullScreenSetting() }
        button("4. Stop battery saver killing the alarm") { openBatterySetting() }
        note("On Xiaomi/Redmi/POCO, Vivo, Oppo, Realme also enable 'Autostart' for AI Alarm in the phone's own security/app settings.")

        header("Test")
        button("Test alarm in 10 seconds") { testIn10s() }
        button("Turn alarm off") { turnOff() }

        header("Status")
        status = TextView(this).apply { textSize = 14f }
        col.addView(status)

        header("Advanced (for trying other voices)")
        speakerIn = field("Speaker ID override, e.g. aravind_ta_ads", prefs.speakerOverride)
        ttsLangIn = field("Voice language override, e.g. ta-IN / en-IN / hi-IN", prefs.ttsLangOverride)
        sttLangIn = field("Listening language override, e.g. ta-IN / en-IN", prefs.sttLangOverride)
        note("Leave blank for defaults. Voice catalogue: docs.sarvam.ai → Text to Speech → Voices. After changing, tap 'Prepare voice lines' again.")
        button("Save advanced settings") { saveFields(); toast("Saved"); refreshStatus() }

        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
