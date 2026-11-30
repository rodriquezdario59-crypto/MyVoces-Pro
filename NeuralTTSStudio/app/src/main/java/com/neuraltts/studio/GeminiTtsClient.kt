package com.neuraltts.studio

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object GeminiTtsClient {

    private const val MODEL_ID = "gemini-3.8-flash-tts"
    private const val MAX_CHUNK_BYTES = 2800 // Safe margin under 4,000 UTF-8 byte per-request limit

    /**
     * Splits up to 8,000 characters on natural sentence/word boundaries so every chunk
     * fits safely within UTF-8 byte limits without cutting words in half.
     */
    fun splitTextIntoChunks(text: String): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()

        val sentences = clean.split(Regex("(?<=[.!?\\n])\\s+"))
        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        for (sentence in sentences) {
            if (sentence.toByteArray(Charsets.UTF_8).size > MAX_CHUNK_BYTES) {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current.clear()
                }
                // Fallback word-level split for extremely long run-on sentences
                val words = sentence.split(Regex("\\s+"))
                for (word in words) {
                    val candidate = if (current.isEmpty()) word else "$current $word"
                    if (candidate.toByteArray(Charsets.UTF_8).size > MAX_CHUNK_BYTES && current.isNotEmpty()) {
                        chunks.add(current.toString().trim())
                        current.clear()
                        current.append(word)
                    } else {
                        if (current.isNotEmpty()) current.append(" ")
                        current.append(word)
                    }
                }
            } else {
                val candidate = if (current.isEmpty()) sentence else "$current $sentence"
                if (candidate.toByteArray(Charsets.UTF_8).size > MAX_CHUNK_BYTES && current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current.clear()
                    current.append(sentence)
                } else {
                    if (current.isNotEmpty()) current.append(" ")
                    current.append(sentence)
                }
            }
        }
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    suspend fun synthesizeFullText(
        apiKey: String,
        text: String,
        voiceId: String,
        styleInstruction: String,
        onProgress: (currentChunk: Int, totalChunks: Int) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        val chunks = splitTextIntoChunks(text)
        require(chunks.isNotEmpty()) { "Text cannot be empty." }

        val audioParts = mutableListOf<ByteArray>()
        chunks.forEachIndexed { index, chunkText ->
            onProgress(index + 1, chunks.size)
            val audioBytes = synthesizeSingleChunk(apiKey, chunkText, voiceId, styleInstruction)
            audioParts.add(audioBytes)
        }

        WavUtils.mergeChunksToWav(audioParts)
    }

    private fun synthesizeSingleChunk(
        apiKey: String,
        text: String,
        voiceId: String,
        styleInstruction: String
    ): ByteArray {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_ID:generateContent"
        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey.trim())
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", text)
                            put("speechMetadata", JSONObject().apply {
                                put("style", styleInstruction)
                            })
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().apply { put("AUDIO") })
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voiceId)
                        })
                    })
                })
            })
        }

        conn.outputStream.use { os ->
            os.write(payload.toString().toByteArray(Charsets.UTF_8))
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val responseBody = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }

        if (code !in 200..299) {
            throw RuntimeException("API Error ($code): $responseBody")
        }

        val json = JSONObject(responseBody)
        val candidates = json.optJSONArray("candidates")
            ?: throw RuntimeException("No candidates returned: $responseBody")
        val parts = candidates.getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")

        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
            if (inlineData != null) {
                val b64 = inlineData.getString("data")
                return Base64.decode(b64, Base64.DEFAULT)
            }
        }

        throw RuntimeException("No audio inlineData returned in response.")
    }
}