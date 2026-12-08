package com.neuraltts.studio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Uses Android TTS services already installed on the device. */
object InstalledTtsBridge {
    data class Engine(val packageName: String, val label: String)
    data class VoiceOption(val name: String, val label: String, val locale: String)

    suspend fun discover(context: Context): List<Engine> = withContext(Dispatchers.Main) {
        val tts = awaitTts(context.applicationContext, null)
        try { tts.engines.map { Engine(it.name, it.label ?: it.name) }.sortedBy { it.label.lowercase(Locale.ROOT) } }
        finally { tts.shutdown() }
    }

    suspend fun voices(context: Context, packageName: String): List<VoiceOption> = withContext(Dispatchers.Main) {
        val tts = awaitTts(context.applicationContext, packageName)
        try {
            val available = tts.voices.orEmpty().toList()
            // Some engines (including voice-pack based engines) expose their voices
            // with a non-Spanish or generic locale. Prefer Spanish, but do not hide
            // the engine's voices when its locale metadata is incomplete.
            val spanish = available.filter { it.locale.language.equals("es", true) }
            val visible = (spanish.ifEmpty { available })
                .sortedWith(compareBy<Voice>({ if (it.locale.language.equals("es", true)) 0 else 1 }, { it.locale.country }, { it.name }))
            visible.map { VoiceOption(it.name, it.name, it.locale.toLanguageTag()) }
        } finally { tts.shutdown() }
    }

    suspend fun synthesize(context: Context, packageName: String, voiceName: String?, text: String, outputFile: File, pitch: Float = 1.0f, speechRate: Float = 1.0f, onProgress: (Int, Int) -> Unit = { _, _ -> }): ByteArray = withContext(Dispatchers.IO) {
        val chunks = split(text, 2800)
        require(chunks.isNotEmpty()) { "El texto está vacío." }
        val parts = mutableListOf<ByteArray>()
        chunks.forEachIndexed { index, chunk ->
            onProgress(index + 1, chunks.size)
            val temp = File(outputFile.parentFile, "tts_" + UUID.randomUUID() + ".wav")
            try {
                synthesizeChunk(context.applicationContext, packageName, voiceName, chunk, temp, pitch, speechRate)
                require(temp.exists() && temp.length() > 44) { "El motor " + packageName + " no generó un WAV válido." }
                parts += temp.readBytes()
            } finally { temp.delete() }
        }
        if (parts.size == 1) parts.first() else WavUtils.mergeChunksToWav(parts)
    }

    private suspend fun synthesizeChunk(context: Context, packageName: String, voiceName: String?, text: String, target: File, pitch: Float, speechRate: Float) = withContext(Dispatchers.Main) {
        val tts = awaitTts(context, packageName)
        try {
            val available = tts.voices.orEmpty()
            // Honor the exact voice selected in the UI even if the engine reports
            // a generic locale; only fall back to Spanish/default when it vanished.
            val chosen = voiceName?.let { requested -> available.firstOrNull { it.name == requested } }
                ?: available.firstOrNull { it.locale.language.equals("es", true) }
            if (chosen != null) tts.voice = chosen else {
                val result = tts.setLanguage(Locale("es", "ES"))
                check(result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) { "El motor no tiene una voz española instalada." }
            }
            // Ajustes TTS estándar de Android: cada motor puede interpretarlos de forma distinta.
            tts.setPitch(pitch.coerceIn(0.5f, 2.0f))
            tts.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
            suspendCancellableCoroutine<Unit> { continuation ->
                val utteranceId = UUID.randomUUID().toString()
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) { if (id == utteranceId && continuation.isActive) continuation.resume(Unit) }
                    @Deprecated("Deprecated by Android")
                    override fun onError(id: String?) { if (id == utteranceId && continuation.isActive) continuation.resumeWithException(IllegalStateException("Error de síntesis TTS.")) }
                    override fun onError(id: String?, errorCode: Int) { if (id == utteranceId && continuation.isActive) continuation.resumeWithException(IllegalStateException("Error TTS (" + errorCode + ").")) }
                })
                val status = tts.synthesizeToFile(text, Bundle(), target, utteranceId)
                if (status != TextToSpeech.SUCCESS && continuation.isActive) continuation.resumeWithException(IllegalStateException("No se pudo iniciar la síntesis en " + packageName + "."))
                continuation.invokeOnCancellation { tts.stop() }
            }
        } finally { tts.shutdown() }
    }

    private suspend fun awaitTts(context: Context, packageName: String?): TextToSpeech = suspendCancellableCoroutine { continuation ->
        lateinit var holder: TextToSpeech
        holder = TextToSpeech(context, { status ->
            if (status == TextToSpeech.SUCCESS && continuation.isActive) continuation.resume(holder)
            else if (continuation.isActive) continuation.resumeWithException(IllegalStateException("No se pudo iniciar el motor TTS."))
        }, packageName)
        continuation.invokeOnCancellation { holder.shutdown() }
    }

    private fun split(text: String, maxChars: Int): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        for (word in text.trim().split(Regex("\\s+"))) {
            val candidate = if (current.isEmpty()) word else current.toString() + " " + word
            if (candidate.length > maxChars && current.isNotEmpty()) { result += current.toString(); current.clear(); current.append(word) }
            else { if (current.isNotEmpty()) current.append(" "); current.append(word) }
        }
        if (current.isNotEmpty()) result += current.toString()
        return result
    }
}