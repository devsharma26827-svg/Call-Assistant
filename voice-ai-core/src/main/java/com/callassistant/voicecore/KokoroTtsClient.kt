package com.callassistant.voicecore

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Free open-source Kokoro-82M TTS client for natural offline/self-hosted speech.
 * Speaks via an OpenAI-compatible Kokoro endpoint (e.g. Kokoro-FastAPI `/v1/audio/speech`)
 * and automatically returns false if unconfigured/unreachable so caller falls back to Android TTS.
 */
class KokoroTtsClient(
    private val timeoutSeconds: Long = 5L,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(1200L, TimeUnit.MILLISECONDS)
        .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .build()

    fun isConfigured(kokoroBaseUrl: String): Boolean = kokoroBaseUrl.trim().isNotEmpty()

    fun synthesizeWav(
        kokoroBaseUrl: String,
        text: String,
        voice: String = "af_bella",
    ): ByteArray? {
        val base = kokoroBaseUrl.trim().trimEnd('/')
        if (base.isEmpty() || text.isBlank()) return null

        val endpoint = if (base.endsWith("/audio/speech")) base else "$base/v1/audio/speech"
        val json = JSONObject().apply {
            put("model", "kokoro")
            put("input", text)
            put("voice", voice.ifBlank { "af_bella" })
            put("response_format", "wav")
        }.toString()

        val req = runCatching {
            Request.Builder()
                .url(endpoint)
                .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
        }.getOrNull() ?: return null

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.bytes()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    fun checkHealth(kokoroBaseUrl: String): Boolean {
        val base = kokoroBaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return false
        val healthUrl = if (base.endsWith("/audio/speech")) {
            base.substringBefore("/v1/audio/speech") + "/health"
        } else {
            "$base/health"
        }
        val req = runCatching { Request.Builder().url(healthUrl).get().build() }.getOrNull() ?: return false
        return runCatching {
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    fun playWav(
        context: Context,
        wavBytes: ByteArray,
        useMediaStream: Boolean,
        onComplete: () -> Unit,
    ): Boolean {
        return runCatching {
            val tmpFile = File.createTempFile("kokoro_tts_", ".wav", context.cacheDir)
            tmpFile.writeBytes(wavBytes)
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(
                        if (useMediaStream) AudioAttributes.USAGE_MEDIA
                        else AudioAttributes.USAGE_VOICE_COMMUNICATION,
                    )
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            player.setDataSource(tmpFile.absolutePath)
            player.setOnCompletionListener { mp ->
                runCatching { mp.release() }
                runCatching { tmpFile.delete() }
                onComplete()
            }
            player.setOnErrorListener { mp, _, _ ->
                runCatching { mp.release() }
                runCatching { tmpFile.delete() }
                onComplete()
                true
            }
            player.prepare()
            player.start()
            true
        }.getOrDefault(false)
    }
}
