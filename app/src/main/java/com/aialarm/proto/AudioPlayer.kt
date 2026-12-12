package com.aialarm.proto

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/** Plays speech on the ALARM stream so it is heard even when media volume is zero. */
class AudioPlayer(private val context: Context) {

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.setLanguage(Locale("en", "IN"))
                tts?.setAudioAttributes(attrs)
            }
        }
    }

    /** 0.0–1.0 share of the alarm stream's max volume. Rises as the user keeps sleeping. */
    fun setLoudness(fraction: Float) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val target = (max * fraction.coerceIn(0.3f, 1f)).toInt().coerceAtLeast(1)
        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, target, 0) }
    }

    suspend fun play(line: VoiceLibrary.Line) {
        val f = line.file
        if (f != null && f.exists()) playFile(f) else speakOffline(line.text)
    }

    suspend fun playFile(file: File) {
        stop()
        suspendCancellableCoroutine { cont ->
            val mp = MediaPlayer()
            player = mp
            try {
                mp.setAudioAttributes(attrs)
                mp.setDataSource(file.absolutePath)
                mp.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
                mp.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resume(Unit); true }
                mp.prepare()
                mp.start()
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(Unit)
            }
            cont.invokeOnCancellation { runCatching { mp.stop() } }
        }
        stop()
    }

    /** Phone's built-in voice: robotic, but works offline and costs nothing. */
    suspend fun speakOffline(text: String) {
        if (text.isBlank()) return
        // Give the engine a moment to initialise on first use.
        withTimeoutOrNull(3000) { while (!ttsReady) delay(100) }
        val engine = tts
        if (!ttsReady || engine == null) {
            ringBurst(4000)
            return
        }
        withTimeoutOrNull(20_000) {
            suspendCancellableCoroutine { cont ->
                val id = "u" + System.nanoTime()
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { if (cont.isActive) cont.resume(Unit) }
                })
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
                cont.invokeOnCancellation { engine.stop() }
            }
        }
    }

    /** A classic alarm tone for a few seconds — used when the user is completely silent. */
    suspend fun ringBurst(ms: Long) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ring = RingtoneManager.getRingtone(context, uri) ?: return
        ring.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        ring.play()
        try { delay(ms) } finally { ring.stop() }
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        tts?.stop()
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
