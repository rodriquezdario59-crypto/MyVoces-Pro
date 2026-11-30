package com.neuraltts.studio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavUtils {

    private data class PcmData(
        val pcmBytes: ByteArray,
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int
    )

    /**
     * Parses RIFF/WAV bytes to extract raw PCM audio cleanly (ignoring header & trailing metadata),
     * or falls back to raw 24kHz 16-bit mono PCM if no RIFF header is present.
     */
    private fun extractPcm(bytes: ByteArray): PcmData {
        if (bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
        ) {
            var sampleRate = 24000
            var channels = 1
            var bitsPerSample = 16
            var pcm = ByteArray(0)

            var offset = 12
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

            while (offset + 8 <= bytes.size) {
                val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
                val chunkSize = buf.getInt(offset + 4)
                val dataStart = offset + 8
                val safeSize = chunkSize.coerceAtLeast(0).coerceAtMost(bytes.size - dataStart)

                if (chunkId == "fmt " && safeSize >= 16) {
                    channels = buf.getShort(dataStart + 2).toInt() and 0xFFFF
                    sampleRate = buf.getInt(dataStart + 4)
                    bitsPerSample = buf.getShort(dataStart + 14).toInt() and 0xFFFF
                } else if (chunkId == "data") {
                    pcm = bytes.copyOfRange(dataStart, dataStart + safeSize)
                }

                // RIFF chunks are word-aligned (even byte boundary)
                val paddedSize = safeSize + (safeSize and 1)
                offset = dataStart + paddedSize
                if (chunkSize < 0) break
            }

            if (pcm.isNotEmpty()) {
                return PcmData(pcm, sampleRate, channels, bitsPerSample)
            }
        }

        // Fallback: raw 24kHz 16-bit mono PCM
        return PcmData(bytes, 24000, 1, 16)
    }

    /**
     * Concatenates multiple synthesized audio chunks into one clean RIFF WAV file.
     */
    fun mergeChunksToWav(audioChunks: List<ByteArray>): ByteArray {
        require(audioChunks.isNotEmpty()) { "No audio chunks to merge." }

        val parsed = audioChunks.map { extractPcm(it) }
        val sampleRate = parsed.first().sampleRate
        val channels = parsed.first().channels
        val bitsPerSample = parsed.first().bitsPerSample

        val pcmOut = ByteArrayOutputStream()
        for (chunk in parsed) {
            pcmOut.write(chunk.pcmBytes)
        }
        val allPcm = pcmOut.toByteArray()
        val dataSize = allPcm.size
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        return ByteArrayOutputStream(44 + dataSize).apply {
            write(header)
            write(allPcm)
        }.toByteArray()
    }

    /**
     * Saves the WAV byte array to the device's public Downloads folder.
     */
    fun saveWavToDownloads(context: Context, wavBytes: ByteArray, fileName: String): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore entry")

            resolver.openOutputStream(uri)?.use { it.write(wavBytes) }
                ?: throw IllegalStateException("Could not open output stream")

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { it.write(wavBytes) }
            outFile.absolutePath
        }
    }
}