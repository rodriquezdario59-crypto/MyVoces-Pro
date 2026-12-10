package com.neuraltts.studio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object AzureSpeechClient {
    private const val MAX_CHUNK_CHARS = 2500

    fun splitText(text: String): List<String> {
        val sentences = text.trim().split(Regex("(?<=[.!?\\n])\\s+"))
        val result = mutableListOf<String>()
        val current = StringBuilder()
        for (sentence in sentences) {
            val candidate = if (current.isEmpty()) sentence else "${current} $sentence"
            if (candidate.length > MAX_CHUNK_CHARS && current.isNotEmpty()) {
                result += current.toString()
                current.clear()
            }
            if (sentence.length > MAX_CHUNK_CHARS) {
                sentence.chunked(MAX_CHUNK_CHARS).forEach { part ->
                    if (current.isNotEmpty()) {
                        result += current.toString()
                        current.clear()
                    }
                    result += part
                }
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) result += current.toString()
        return result.filter { it.isNotBlank() }
    }

    suspend fun synthesize(
        subscriptionKey: String,
        region: String,
        text: String,
        voiceName: String,
        onProgress: (Int, Int) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        require(subscriptionKey.isNotBlank()) { "Azure Speech key is missing." }
        require(region.matches(Regex("[a-z0-9-]+"))) { "Invalid Azure region." }
        val chunks = splitText(text)
        require(chunks.isNotEmpty()) { "Text cannot be empty." }
        val audio = chunks.mapIndexed { index, chunk ->
            onProgress(index + 1, chunks.size)
            synthesizeChunk(subscriptionKey, region, chunk, voiceName)
        }
        WavUtils.mergeChunksToWav(audio)
    }

    private fun synthesizeChunk(key: String, region: String, text: String, voice: String): ByteArray {
        val endpoint = URL("https://$region.tts.speech.microsoft.com/cognitiveservices/v1")
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30000
            readTimeout = 120000
            doOutput = true
            setRequestProperty("Ocp-Apim-Subscription-Key", key.trim())
            setRequestProperty("Content-Type", "application/ssml+xml")
            setRequestProperty("X-Microsoft-OutputFormat", "riff-24khz-16bit-mono-pcm")
            setRequestProperty("User-Agent", "MyVoces-Pro-Android")
        }
        val escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val ssml = """<speak version="1.0" xml:lang="es-ES"><voice name="$voice">$escaped</voice></speak>"""
        connection.outputStream.use { it.write(ssml.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        if (code !in 200..299) {
            val error = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            throw IllegalStateException("Azure Speech error ($code): $error")
        }
        return connection.inputStream.use { it.readBytes() }.also { connection.disconnect() }
    }

    fun spanishVoice(gender: String): String =
        if (gender.lowercase(Locale.ROOT) == "male") "es-ES-AlvaroNeural" else "es-ES-ElviraNeural"
}
