package com.aialarm.proto

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal Sarvam AI client: Bulbul v4 Flash text-to-speech and Sarvam-105B chat.
 * Docs: https://docs.sarvam.ai  (auth header: api-subscription-key)
 */
class SarvamClient(private val prefs: Prefs) {

    class ApiException(msg: String) : Exception(msg)

    private val base = "https://api.sarvam.ai"

    /** Returns WAV audio bytes for [text]. Max ~2,500 chars per request. */
    suspend fun speak(text: String): ByteArray = withContext(Dispatchers.IO) {
        val clipped = text.take(500)
        val body = JSONObject()
            .put("text", clipped)
            .put("model", "bulbul:v4-flash")
            .put("speaker", prefs.speaker)
            .put("pace", 1.05)
            .put("enable_preprocessing", true)

        // The docs show both field names across versions; try the current one, then the older one.
        var result = runCatching {
            post("/text-to-speech", JSONObject(body.toString()).put("language_code", prefs.ttsLanguage))
        }
        if (result.isFailure) {
            result = runCatching {
                post("/text-to-speech", JSONObject(body.toString()).put("target_language_code", prefs.ttsLanguage))
            }
        }
        val json = result.getOrThrow()
        val audios = json.optJSONArray("audios") ?: throw ApiException("No audio in response")
        prefs.addTtsChars(clipped.length)
        Base64.decode(audios.getString(0), Base64.DEFAULT)
    }

    /** One chat turn. [messages] are (role, content) pairs. Returns the reply text. */
    suspend fun chat(messages: List<Pair<String, String>>, maxTokens: Int = 120): String =
        withContext(Dispatchers.IO) {
            val arr = JSONArray()
            messages.forEach { (role, content) ->
                arr.put(JSONObject().put("role", role).put("content", content))
            }
            val body = JSONObject()
                .put("model", "sarvam-105b-conversations")
                .put("messages", arr)
                .put("temperature", 0.9)
                .put("max_tokens", maxTokens)
            val json = post("/v1/chat/completions", body)
            json.optJSONObject("usage")?.let { prefs.addLlmTokens(it.optInt("total_tokens", 0)) }
            val raw = json.getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content", "")
            cleanReply(raw)
        }

    private fun cleanReply(raw: String): String =
        raw.replace(Regex("(?s)<think>.*?</think>"), "")
            .replace("*", "")
            .replace(Regex("^\"|\"$"), "")
            .trim()

    private fun post(path: String, body: JSONObject): JSONObject {
        val key = prefs.apiKey
        if (key.isBlank()) throw ApiException("No Sarvam API key set")
        val conn = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("api-subscription-key", key)
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw ApiException("HTTP $code: ${text.take(300)}")
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}
