package com.neuraltts.studio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object TaskAgiTtsClient {
    private const val ENDPOINT = "https://taskagi.net/api/hypervoice/v5/tts"

    suspend fun synthesize(
        apiKey: String,
        text: String,
        voice: String = "Jason",
        speed: Double = 1.0,
        emotion: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ByteArray = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "TaskAGI API key is missing." }
        require(text.isNotBlank()) { "Text cannot be empty." }
        require(text.length <= 8000) { "TaskAGI request is limited to 8,000 characters in this app." }
        onProgress(1, 1)
        val directedText = addEmotionDirection(text, emotion)
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30000
            readTimeout = 120000
            doOutput = true
            setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        val payload = JSONObject().apply {
            put("text", directedText)
            put("voice", voice)
            put("speed", speed)
            put("format", "mp3")
        }
        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw IllegalStateException("TaskAGI error ($code): $body")
        val audioUrl = JSONObject(body).optString("audio_url")
        require(audioUrl.startsWith("https://")) { "TaskAGI returned an invalid audio URL." }
        val audioConnection = (URL(audioUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30000
            readTimeout = 120000
        }
        val bytes = audioConnection.inputStream.use { it.readBytes() }
        audioConnection.disconnect()
        connection.disconnect()
        require(bytes.isNotEmpty()) { "TaskAGI returned an empty audio file." }
        bytes
    }

    private fun addEmotionDirection(text: String, emotion: String): String {
        val tag = when (emotion) {
            "Alegre" -> "happy"
            "Dramático" -> "surprised"
            "Susurro" -> "neutral"
            else -> "neutral"
        }
        val sentences = text.trim().split(Regex("(?<=[.!?])\\s+"))
        return sentences.filter { it.isNotBlank() }.joinToString(" ") { "[$tag] $it" }
    }
}
