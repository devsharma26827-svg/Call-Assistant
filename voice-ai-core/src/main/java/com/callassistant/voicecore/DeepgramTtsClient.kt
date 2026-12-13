package com.callassistant.voicecore

import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Fallback natural cloud TTS using Deepgram Aura-2 (`aura-2-andromeda-en`, 48kHz PCM WAV).
 */
class DeepgramTtsClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
) {
    fun synthesizeWav(
        apiKey: String,
        text: String,
        model: String = "aura-2-andromeda-en",
    ): ByteArray? {
        val cleanKey = apiKey.trim()
        val cleanText = text.trim()
        if (cleanKey.isEmpty() || cleanText.isEmpty()) return null

        val url = "https://api.deepgram.com/v1/speak?model=$model&encoding=linear16&sample_rate=48000"
        val bodyJson = JSONObject().put("text", cleanText).toString()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Token $cleanKey")
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.bytes()?.takeIf { it.size > 44 }
            }
        }.getOrNull()
    }
}
