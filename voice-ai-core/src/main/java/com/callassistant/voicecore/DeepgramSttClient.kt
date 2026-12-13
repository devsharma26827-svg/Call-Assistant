package com.callassistant.voicecore

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Pure JVM/Android Deepgram Nova-3 Multi-Language (Hinglish/Hindi/English) REST STT client.
 * Sends recorded 16kHz PCM WAV audio directly from our ROLE_DIALER process so external
 * SpeechRecognizer UID restrictions on Android 15 never silence caller speech capture.
 */
class DeepgramSttClient(
    private val timeoutSeconds: Long = 10L,
    private val transport: ((apiKey: String, wavBytes: ByteArray) -> String?)? = null,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .build()

    fun transcribePcm16kMono(apiKey: String, pcmBytes: ByteArray): String? {
        if (apiKey.isBlank() || pcmBytes.size < 3200) return null
        val wavBytes = buildWavBytes(pcmBytes, sampleRate = 16000)
        return transcribeWav(apiKey, wavBytes)
    }

    fun transcribeWav(apiKey: String, wavBytes: ByteArray): String? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || wavBytes.size <= 44) return null

        val rawJson = transport?.invoke(cleanKey, wavBytes) ?: executeHttp(cleanKey, wavBytes) ?: return null
        return parseTranscript(rawJson)
    }

    private fun executeHttp(apiKey: String, wavBytes: ByteArray): String? {
        val req = Request.Builder()
            .url("https://api.deepgram.com/v1/listen?model=nova-3&language=multi&smart_format=true")
            .addHeader("Authorization", "Token $apiKey")
            .post(wavBytes.toRequestBody("audio/wav".toMediaType()))
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        }.getOrNull()
    }

    companion object {
        fun parseTranscript(rawJson: String): String? = runCatching {
            val root = JSONObject(rawJson)
            root.optJSONObject("results")
                ?.optJSONArray("channels")
                ?.optJSONObject(0)
                ?.optJSONArray("alternatives")
                ?.optJSONObject(0)
                ?.optString("transcript")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()

        fun buildWavBytes(
            pcmBytes: ByteArray,
            sampleRate: Int = 16000,
            channels: Int = 1,
            bitsPerSample: Int = 16,
        ): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val totalDataLen = pcmBytes.size
            val chunkSize = 36 + totalDataLen

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(chunkSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // Subchunk1Size for PCM
                putShort(1.toShort()) // AudioFormat = 1 (PCM)
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort(blockAlign.toShort())
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen)
            }.array()

            return ByteArrayOutputStream(44 + totalDataLen).apply {
                write(header)
                write(pcmBytes)
            }.toByteArray()
        }
    }
}
