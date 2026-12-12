package com.aialarm.proto

import android.content.Context
import java.io.File

/** Voices the line library once and stores the audio on the phone. */
class VoiceLibrary(private val context: Context, private val prefs: Prefs) {

    private val dir: File get() = File(context.filesDir, "lines").apply { mkdirs() }

    /** A line ready to play: [file] is null when it hasn't been voiced (then [text] is read aloud on-device). */
    data class Line(val text: String, val file: File?)

    val isReady: Boolean
        get() = prefs.libraryFingerprint == prefs.currentFingerprint &&
            Cat.entries.all { cat -> fileFor(cat, 0).exists() }

    fun totalChars(): Int = Cat.entries.sumOf { cat ->
        Lines.get(prefs.langMode, cat).sumOf { fill(it).length }
    }

    /** Voices every line. Calls [onProgress] with (done, total). Throws on API failure. */
    suspend fun generate(onProgress: (Int, Int) -> Unit) {
        dir.listFiles()?.forEach { if (it.name != TOMORROW) it.delete() }
        val sarvam = SarvamClient(prefs)
        val jobs = Cat.entries.flatMap { cat ->
            Lines.get(prefs.langMode, cat).mapIndexed { i, text -> Triple(cat, i, text) }
        }
        jobs.forEachIndexed { n, (cat, i, text) ->
            onProgress(n, jobs.size)
            fileFor(cat, i).writeBytes(sarvam.speak(fill(text)))
        }
        prefs.libraryFingerprint = prefs.currentFingerprint
        onProgress(jobs.size, jobs.size)
    }

    fun pick(cat: Cat, avoid: String? = null): Line {
        val texts = Lines.get(prefs.langMode, cat)
        if (texts.isEmpty()) return Line("", null)
        val ready = isReady
        val indices = texts.indices.shuffled()
        val i = indices.firstOrNull { fill(texts[it]) != avoid } ?: indices.first()
        val file = fileFor(cat, i).takeIf { ready && it.exists() }
        return if (file != null) Line(fill(texts[i]), file)
        else Line(fill(Lines.offline(cat).randomOrNull() ?: texts[i]), null)
    }

    // ----- Tomorrow's fresh greeting (generated the day before, played offline) -----
    val tomorrowFile: File get() = File(dir, TOMORROW)

    fun takeTomorrowGreeting(): Line? {
        val f = tomorrowFile
        if (!f.exists() || f.length() < 1000) return null
        val text = prefs.tomorrowText
        // Move it aside so it plays once, then is replaced after today's wake-up.
        val played = File(dir, "today_greeting.wav")
        played.delete()
        f.renameTo(played)
        return Line(text, played)
    }

    suspend fun saveTomorrowGreeting(text: String) {
        tomorrowFile.writeBytes(SarvamClient(prefs).speak(text))
        prefs.tomorrowText = text
    }

    fun fill(text: String): String =
        text.replace("{name}", prefs.userName.ifBlank { "friend" })

    private fun fileFor(cat: Cat, i: Int) = File(dir, "${cat.name}_$i.wav")

    companion object {
        private const val TOMORROW = "tomorrow_greeting.wav"
    }
}
