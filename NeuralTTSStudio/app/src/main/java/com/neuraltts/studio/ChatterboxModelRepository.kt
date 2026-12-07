package com.neuraltts.studio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Descarga explícita de los artefactos Android de Chatterbox.
 * Los pesos permanecen fuera del APK y dentro del almacenamiento privado.
 * No descarga ni ejecuta nada hasta que el usuario pulse Instalar.
 */
class ChatterboxModelRepository(context: Context) {
    private val root = File(context.filesDir, "chatterbox").apply { mkdirs() }
    private val models = File(root, "models").apply { mkdirs() }
    private val assets = File(root, "assets").apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    data class Artifact(val name: String, val url: String, val destination: File, val model: Boolean)

    private val artifacts: List<Artifact> = buildList {
        listOf(
            "t3_cond_speech_emb.pte", "t3_cond_enc.pte", "t3_prefill.pte",
            "t3_decode.pte", "s3gen_encoder.pte", "cfm_step.pte", "hifigan.pte"
        ).forEach { name ->
            add(Artifact(name, "https://huggingface.co/acul3/chatterbox-executorch/resolve/main/$name", File(models, name), true))
        }
        listOf(
            "grapheme_mtl_merged_expanded_v1.json", "cond_speech_tokens.bin",
            "emotion_adv.bin", "prompt_mel.bin", "prompt_token_len.bin",
            "prompt_tokens.bin", "speaker_emb.bin", "xvector.bin"
        ).forEach { name ->
            add(Artifact(name, "https://raw.githubusercontent.com/acul3/chatterbox-tts-android/main/app/src/main/assets/$name", File(assets, name), false))
        }
    }

    fun isInstalled(): Boolean = artifacts.all { it.destination.exists() && it.destination.length() > 0L }
    fun installedBytes(): Long = artifacts.sumOf { if (it.destination.exists()) it.destination.length() else 0L }
    fun totalArtifacts(): Int = artifacts.size
    fun downloadedArtifacts(): Int = artifacts.count { it.destination.exists() && it.destination.length() > 0L }
    fun modelDirectory(): File = models
    fun assetDirectory(): File = assets

    suspend fun install(onProgress: (Int, Int, String, Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        val coroutineContext = currentCoroutineContext()
        var completed = 0
        for (artifact in artifacts) {
            coroutineContext.ensureActive()
            if (artifact.destination.exists() && artifact.destination.length() > 0L) {
                completed++
                onProgress(completed, artifacts.size, "Verificado localmente: ${artifact.name}", 1L, 1L)
                continue
            }
            val request = Request.Builder().url(artifact.url).get().build()
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Descarga ${artifact.name}: HTTP ${response.code}" }
                val body = response.body ?: error("Respuesta vacía: ${artifact.name}")
                val expected = body.contentLength()
                val temp = File(artifact.destination.parentFile, artifact.destination.name + ".part")
                try {
                    body.byteStream().use { input ->
                        FileOutputStream(temp).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var count: Int
                            var read = 0L
                            while (input.read(buffer).also { count = it } != -1) {
                                coroutineContext.ensureActive()
                                output.write(buffer, 0, count)
                                read += count
                                onProgress(completed, artifacts.size, "Descargando ${artifact.name}", read, expected)
                            }
                            output.fd.sync()
                        }
                    }
                    check(temp.length() > 0L) { "Archivo descargado vacío: ${artifact.name}" }
                    if (expected > 0L) check(temp.length() == expected) { "Descarga incompleta: ${artifact.name}" }
                    if (artifact.destination.exists()) artifact.destination.delete()
                    check(temp.renameTo(artifact.destination)) { "No se pudo instalar ${artifact.name}" }
                } catch (e: Exception) {
                    temp.delete()
                    throw e
                }
            }
            completed++
            onProgress(completed, artifacts.size, "Instalado: ${artifact.name}", 1L, 1L)
        }
        check(isInstalled()) { "Faltan archivos del modelo Chatterbox." }
    }

    fun deleteAll(): Boolean = root.deleteRecursively()
}
