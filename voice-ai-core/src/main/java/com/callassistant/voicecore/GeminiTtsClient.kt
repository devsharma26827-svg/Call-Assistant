package com.callassistant.voicecore

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Multi-key rotating + SSE-streaming Gemini TTS client (`gemini-3.8-flash-lite-tts`,
 * `gemini-3.8-flash-tts`, `gemini-3.1-flash-tts-preview`, `gemini-2.5-flash-preview-tts`).
 *
 * Uses isolated per-(model, keySlot) cooldown tracking so a single model's RPM/RPD 429 never
 * poisons other Gemini TTS models or the LLM rotator, and streams 48kHz Stereo PCM16 chunks
 * as soon as the first SSE chunk arrives for sub-1s time-to-first-audio.
 */
class GeminiTtsClient(
    val rotator: GeminiKeyRotator = GeminiKeyRotator(cooldownMillis = 30_000L),
    private val timeoutMs: Int = 6_000,
    private val cooldownMillis: Long = 30_000L,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val transport: ((model: String, apiKey: String, payloadJson: String) -> GeminiHttpOutcome)? = null,
) {
    private val modelSlotCooldownUntil = ConcurrentHashMap<String, Long>()
    private val activeSlotNumber = AtomicInteger(1)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    var lastError: String? = null
        private set

    @Volatile
    var lastModelUsed: String? = null
        private set

    @Volatile
    var lastVoiceUsed: String? = null
        private set

    fun resetCooldowns() {
        modelSlotCooldownUntil.clear()
        activeSlotNumber.set(1)
        rotator.resetCooldowns()
    }

    fun prewarmConnection(apiKeys: List<String>) {
        val cleanKey = apiKeys.firstOrNull { it.isNotBlank() }?.trim() ?: return
        runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash-lite-tts")
                .addHeader("x-goog-api-key", cleanKey)
                .get()
                .build()
            httpClient.newCall(req).execute().close()
        }
    }

    fun synthesize48kStereoPcm(
        apiKeys: List<String>,
        text: String,
        voiceName: String = "Aoede",
    ): ByteArray? {
        val out = ByteArrayOutputStream(256 * 1024)
        val ok = synthesize48kStereoPcmStream(
            apiKeys = apiKeys,
            text = text,
            voiceName = voiceName,
            onPcm48kChunk = { chunk -> out.write(chunk) },
        )
        return if (ok && out.size() > 0) out.toByteArray() else null
    }

    /**
     * Streams synthesized 48kHz Stereo PCM16 chunks to [onPcm48kChunk] as SSE events arrive.
     * Returns true if at least one non-empty PCM chunk was delivered.
     */
    fun synthesize48kStereoPcmStream(
        apiKeys: List<String>,
        text: String,
        voiceName: String = "Aoede",
        onPcm48kChunk: (ByteArray) -> Unit,
    ): Boolean {
        lastError = null
        lastModelUsed = null
        lastVoiceUsed = null
        val clean = text.trim()
        if (clean.isEmpty()) return false

        val slots = apiKeys.mapIndexedNotNull { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) null else (idx + 1) to trimmed
        }
        if (slots.isEmpty()) {
            lastError = "no_gemini_keys"
            return false
        }

        val currentSlot = activeSlotNumber.get()
        val startOffset = slots.indexOfFirst { it.first >= currentSlot }
            .let { if (it < 0) 0 else it }
        val rotatedSlots = List(slots.size) { i -> slots[(startOffset + i) % slots.size] }

        val voice = voiceName.trim().ifEmpty { "Aoede" }
        val attempts = candidateAttemptsForVoice(voice)
        val payloadCache = HashMap<String, String>(2)
        val now = timeProvider()
        var attemptedAny = false
        for ((model, effectiveVoice) in attempts) {
            val payload = payloadCache.getOrPut(effectiveVoice) { buildPayloadJson(clean, effectiveVoice) }
            for ((slotNumber, apiKey) in rotatedSlots) {
                val cooldownKey = "$model#$slotNumber"
                val until = modelSlotCooldownUntil[cooldownKey] ?: 0L
                if (now < until) {
                    continue
                }
                modelSlotCooldownUntil.remove(cooldownKey)
                attemptedAny = true

                if (transport == null) {
                    val sseResult = streamSseAttempt(model, apiKey, payload, onPcm48kChunk)
                    when (sseResult) {
                        is SseAttemptResult.Success -> {
                            lastModelUsed = model
                            lastVoiceUsed = effectiveVoice
                            activeSlotNumber.set(slotNumber)
                            rotator.markSuccess(slotNumber, slots.size)
                            return true
                        }
                        is SseAttemptResult.RateLimit -> {
                            val cd = if (sseResult.isDailyExhausted) {
                                maxOf(cooldownMillis, 900_000L)
                            } else {
                                cooldownMillis
                            }
                            modelSlotCooldownUntil[cooldownKey] = timeProvider() + cd
                            val nextSlot = (slotNumber % slots.size) + 1
                            activeSlotNumber.set(nextSlot)
                            lastError = if (sseResult.isDailyExhausted) {
                                "daily_quota_429_${model}_slot_$slotNumber"
                            } else {
                                "http_${sseResult.code}_${model}_slot_$slotNumber"
                            }
                        }
                        is SseAttemptResult.BadVoice -> {
                            lastError = "http_400_${model}_$effectiveVoice"
                            break // This model doesn't support effectiveVoice on any key; move to next attempt.
                        }
                        is SseAttemptResult.Error -> {
                            if (sseResult.detail == "empty_sse_audio" || sseResult.detail == "sse_exception" || sseResult.detail == "empty_body") {
                                val restOutcome = executeRestRequest(model, apiKey, payload)
                                if (restOutcome.statusCode in 200..299 && !restOutcome.body.isNullOrBlank()) {
                                    val decoded = decodeAudioTo48kStereoPcm(restOutcome.body, applyFadeEdges = true)
                                    if (decoded != null && decoded.isNotEmpty()) {
                                        onPcm48kChunk(decoded)
                                        lastModelUsed = model
                                        lastVoiceUsed = effectiveVoice
                                        activeSlotNumber.set(slotNumber)
                                        rotator.markSuccess(slotNumber, slots.size)
                                        return true
                                    }
                                } else if (restOutcome.isRateLimitOrQuota) {
                                    modelSlotCooldownUntil[cooldownKey] = timeProvider() + cooldownMillis
                                    activeSlotNumber.set((slotNumber % slots.size) + 1)
                                    lastError = "http_${restOutcome.statusCode}_${model}_slot_$slotNumber"
                                } else {
                                    lastError = "http_${restOutcome.statusCode}_${model}_stream_rest"
                                }
                            } else {
                                if (sseResult.detail == "http_404") {
                                    modelSlotCooldownUntil[cooldownKey] = timeProvider() + cooldownMillis * 4
                                }
                                lastError = "${sseResult.detail}_${model}_slot_$slotNumber"
                            }
                        }
                    }
                } else {
                    val outcome = transport.invoke(model, apiKey, payload)
                    if (outcome.statusCode in 200..299 && !outcome.body.isNullOrBlank()) {
                        val decoded = decodeAudioTo48kStereoPcm(outcome.body, applyFadeEdges = true)
                        if (decoded != null && decoded.isNotEmpty()) {
                            onPcm48kChunk(decoded)
                            lastModelUsed = model
                            lastVoiceUsed = effectiveVoice
                            activeSlotNumber.set(slotNumber)
                            rotator.markSuccess(slotNumber, slots.size)
                            return true
                        }
                        lastError = "empty_audio_$model"
                    } else if (outcome.isRateLimitOrQuota) {
                        modelSlotCooldownUntil[cooldownKey] = timeProvider() + cooldownMillis
                        activeSlotNumber.set((slotNumber % slots.size) + 1)
                        lastError = "http_${outcome.statusCode}_${model}_slot_$slotNumber"
                    } else if (outcome.statusCode == 400) {
                        lastError = "http_400_$model"
                        break
                    } else {
                        lastError = "http_${outcome.statusCode}_$model"
                    }
                }
            }
        }

        if (!attemptedAny) {
            lastError = "all_tts_model_slots_cooling"
        }
        rotator.markAllGeminiExhausted(slots.size, fallbackProvider = "Edge Neural")
        return false
    }

    internal fun buildPayloadJson(text: String, voiceName: String): String =
        JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", text)),
                    ),
                ),
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", voiceName),
                            ),
                        ),
                    )
                },
            )
        }.toString()

    internal fun candidateModelsForVoice(voiceName: String): List<String> =
        if (voiceName.equals("Cleo", ignoreCase = true)) {
            listOf("gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts")
        } else {
            listOf(
                "gemini-3.1-flash-tts-preview",
                "gemini-2.5-flash-preview-tts",
                "gemini-3.8-flash-lite-tts",
                "gemini-3.8-flash-tts",
            )
        }

    internal fun candidateAttemptsForVoice(voiceName: String): List<Pair<String, String>> =
        if (voiceName.equals("Cleo", ignoreCase = true)) {
            listOf(
                "gemini-3.8-flash-lite-tts" to "Cleo",
                "gemini-3.8-flash-tts" to "Cleo",
                // Preserve realistic Gemini voice even if 3.8 models hit daily quota.
                "gemini-3.1-flash-tts-preview" to "Aoede",
                "gemini-2.5-flash-preview-tts" to "Aoede",
            )
        } else {
            candidateModelsForVoice(voiceName).map { it to voiceName }
        }

    internal fun decodeAudioTo48kStereoPcm(
        rawResponseJson: String,
        applyFadeEdges: Boolean = true,
    ): ByteArray? = runCatching {
        val json = JSONObject(rawResponseJson)
        val parts = json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return@runCatching null

        var b64Data: String? = null
        var mimeType = "audio/wav"
        for (i in 0 until parts.length()) {
            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
            val d = inline.optString("data").trim()
            if (d.isNotEmpty()) {
                b64Data = d
                mimeType = inline.optString("mimeType", mimeType)
                break
            }
        }
        decodeInlineAudioBase64(b64Data, mimeType, applyFadeEdges)
    }.getOrNull()

    private fun decodeInlineAudioBase64(
        b64Data: String?,
        mimeType: String,
        applyFadeEdges: Boolean,
    ): ByteArray? {
        val audioBytes = b64Data?.let { Base64.getDecoder().decode(it) } ?: return null
        if (audioBytes.size < 4) return null

        val hasRiffHeader = audioBytes.size >= 44 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        if (hasRiffHeader) {
            return TelephonyPcmConverter.wavBytesTo48kStereoPcm(audioBytes)
        }

        val sampleRate = Regex("""rate=(\d+)""").find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
        val channels = Regex("""channels=(\d+)""").find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
        val samples = ShortArray(audioBytes.size / 2)
        ByteBuffer.wrap(audioBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
        return Pcm48kResampler.to48kStereoPcm(samples, sampleRate, channels, applyFadeEdges = applyFadeEdges)
    }

    private sealed interface SseAttemptResult {
        data object Success : SseAttemptResult
        data class RateLimit(val code: Int, val isDailyExhausted: Boolean = false) : SseAttemptResult
        data object BadVoice : SseAttemptResult
        data class Error(val detail: String) : SseAttemptResult
    }

    private fun clientForModel(model: String): OkHttpClient =
        if (model == "gemini-2.5-flash-preview-tts") {
            // Cap slow 2.5 preview TTS at 3.2s so a stalled preview backend fails over rapidly.
            httpClient.newBuilder()
                .readTimeout(3_000L, TimeUnit.MILLISECONDS)
                .callTimeout(3_500L, TimeUnit.MILLISECONDS)
                .build()
        } else {
            httpClient
        }

    private fun streamSseAttempt(
        model: String,
        apiKey: String,
        payloadJson: String,
        onPcm48kChunk: (ByteArray) -> Unit,
    ): SseAttemptResult {
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse")
            .addHeader("x-goog-api-key", apiKey)
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return runCatching {
            clientForModel(model).newCall(req).execute().use { resp ->
                if (resp.code == 429 || resp.code == 403) {
                    val errBody = runCatching { resp.body?.string() }.getOrNull().orEmpty()
                    val isDaily = errBody.contains("PerDay", ignoreCase = true) ||
                        errBody.contains("FreeTier", ignoreCase = true) ||
                        errBody.contains("RESOURCE_EXHAUSTED", ignoreCase = true)
                    return@use SseAttemptResult.RateLimit(resp.code, isDailyExhausted = isDaily)
                }
                if (resp.code == 400) {
                    return@use SseAttemptResult.BadVoice
                }
                if (!resp.isSuccessful) {
                    return@use SseAttemptResult.Error("http_${resp.code}")
                }
                val source = resp.body?.source() ?: return@use SseAttemptResult.Error("empty_body")
                var emittedChunks = 0
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("data:")) continue
                    val jsonPayload = trimmed.removePrefix("data:").trim()
                    if (jsonPayload.isEmpty() || jsonPayload == "[DONE]") continue
                    val pcmChunk = decodeAudioTo48kStereoPcm(
                        rawResponseJson = jsonPayload,
                        applyFadeEdges = false,
                    )
                    if (pcmChunk != null && pcmChunk.isNotEmpty()) {
                        emittedChunks++
                        onPcm48kChunk(pcmChunk)
                    }
                }
                if (emittedChunks > 0) SseAttemptResult.Success else SseAttemptResult.Error("empty_sse_audio")
            }
        }.getOrElse { err ->
            SseAttemptResult.Error(err.message ?: "sse_exception")
        }
    }

    private fun executeRestRequest(model: String, apiKey: String, payloadJson: String): GeminiHttpOutcome {
        return runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            clientForModel(model).newCall(req).execute().use { resp ->
                GeminiHttpOutcome(
                    statusCode = resp.code,
                    body = resp.body?.string(),
                )
            }
        }.getOrElse {
            GeminiHttpOutcome(statusCode = -1, body = null)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()
    }
}
