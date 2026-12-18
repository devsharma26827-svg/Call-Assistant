package com.callassistant.voicecore

import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class GeminiHttpOutcome(
    val statusCode: Int,
    val body: String?,
) {
    val isRateLimitOrQuota: Boolean
        get() = statusCode == 429 || statusCode == 403
}

/**
 * Multi-key rotating Gemini REST client (gemini-2.5-flash) inside :voice-ai-core.
 * Automatically tries Key 1 -> Key 2 -> Key 3 on 429/quota before signaling Groq failover.
 */
class MultiKeyGeminiClient(
    val rotator: GeminiKeyRotator = GeminiKeyRotator(),
    private val timeoutMs: Int = 2500,
    private val transport: ((apiKey: String, payloadJson: String) -> GeminiHttpOutcome)? = null,
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
            .connectTimeout(1800, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .writeTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
    }
    fun prewarmConnection(apiKeys: List<String>) {
        val key = rotator.orderedCandidateSlots(apiKeys).firstOrNull()?.apiKey ?: return
        runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash")
                .addHeader("x-goog-api-key", key)
                .get()
                .build()
            httpClient.newCall(req).execute().close()
        }
    }

    fun generateContentStream(
        apiKeys: List<String>,
        prompt: String,
        temperature: Double = 0.35,
        maxOutputTokens: Int = 110,
        onTokenDelta: (String) -> Unit,
    ): GeminiGenerateResult {
        val candidates = rotator.orderedCandidateSlots(apiKeys)
        val nonBlankCount = apiKeys.count { it.isNotBlank() }
        if (nonBlankCount == 0) {
            return GeminiGenerateResult(text = null, allKeysExhausted = false)
        }
        if (candidates.isEmpty()) {
            rotator.markAllGeminiExhausted(nonBlankCount)
            return GeminiGenerateResult(text = null, allKeysExhausted = true)
        }

        val body = buildPayload(prompt, temperature, maxOutputTokens)
        for (slot in candidates) {
            var emittedAny = false
            val fullText = StringBuilder()
            val statusCode = executeStreamRequest(slot.apiKey, body) { delta ->
                emittedAny = true
                fullText.append(delta)
                onTokenDelta(delta)
            }
            if (statusCode in 200..299 && fullText.isNotEmpty()) {
                rotator.markSuccess(slot.slotNumber, nonBlankCount)
                return GeminiGenerateResult(text = fullText.toString().trim(), slotUsed = slot.slotNumber)
            }
            if (!emittedAny) {
                if (statusCode == 429 || statusCode == 403) {
                    rotator.markKeyRateLimited(slot.slotNumber, "SSE HTTP $statusCode")
                } else {
                    rotator.markKeyRateLimited(slot.slotNumber, "SSE Error HTTP $statusCode")
                }
            } else if (fullText.isNotEmpty()) {
                return GeminiGenerateResult(text = fullText.toString().trim(), slotUsed = slot.slotNumber)
            }
        }
        rotator.markAllGeminiExhausted(nonBlankCount)
        return GeminiGenerateResult(text = null, allKeysExhausted = true)
    }

    fun generateContent(
        apiKeys: List<String>,
        prompt: String,
        temperature: Double = 0.4,
        maxOutputTokens: Int = 120,
    ): GeminiGenerateResult {
        val candidates = rotator.orderedCandidateSlots(apiKeys)
        val nonBlankCount = apiKeys.count { it.isNotBlank() }
        if (nonBlankCount == 0) {
            return GeminiGenerateResult(text = null, allKeysExhausted = false)
        }
        if (candidates.isEmpty()) {
            rotator.markAllGeminiExhausted(nonBlankCount)
            return GeminiGenerateResult(text = null, allKeysExhausted = true)
        }

        val body = buildPayload(prompt, temperature, maxOutputTokens)

        for (slot in candidates) {
            val outcome = executeRequest(slot.apiKey, body)
            if (outcome.statusCode in 200..299 && !outcome.body.isNullOrBlank()) {
                val parsed = extractTextFromGeminiJson(outcome.body)
                if (!parsed.isNullOrBlank()) {
                    rotator.markSuccess(slot.slotNumber, nonBlankCount)
                    return GeminiGenerateResult(text = parsed, slotUsed = slot.slotNumber)
                }
            } else if (outcome.isRateLimitOrQuota) {
                rotator.markKeyRateLimited(slot.slotNumber, "HTTP ${outcome.statusCode}")
            } else {
                // Transient error on this slot; mark brief limit so next slot is tried right away.
                rotator.markKeyRateLimited(slot.slotNumber, "Error HTTP ${outcome.statusCode}")
            }
        }

        rotator.markAllGeminiExhausted(nonBlankCount)
        return GeminiGenerateResult(text = null, allKeysExhausted = true)
    }

    private fun executeRequest(apiKey: String, payloadJson: String): GeminiHttpOutcome {
        transport?.let { return it.invoke(apiKey, payloadJson) }

        return runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                GeminiHttpOutcome(
                    statusCode = resp.code,
                    body = resp.body?.string(),
                )
            }
        }.getOrElse {
            GeminiHttpOutcome(statusCode = -1, body = null)
        }
    }

    private fun buildPayload(
        prompt: String,
        temperature: Double,
        maxOutputTokens: Int,
    ): String = JSONObject().apply {
        put(
            "contents",
            JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", prompt)),
                ),
            ),
        )
        put(
            "generationConfig",
            JSONObject().apply {
                put("temperature", temperature)
                put("maxOutputTokens", maxOutputTokens)
                // Disable thinking tokens on Gemini 2.5 Flash for ultra-low-latency voice turns.
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            },
        )
    }.toString()

    private fun executeStreamRequest(
        apiKey: String,
        payloadJson: String,
        onDelta: (String) -> Unit,
    ): Int {
        return runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse")
                .addHeader("x-goog-api-key", apiKey)
                .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use resp.code
                val reader = resp.body?.charStream()?.buffered() ?: return@use resp.code
                reader.useLines { lines ->
                    for (line in lines) {
                        if (!line.startsWith("data:")) continue
                        val raw = line.removePrefix("data:").trim()
                        if (raw.isEmpty() || raw == "[DONE]") continue
                        val delta = extractTextFromGeminiJsonRaw(raw)
                        if (!delta.isNullOrEmpty()) {
                            onDelta(delta)
                        }
                    }
                }
                resp.code
            }
        }.getOrDefault(-1)
    }

    private fun extractTextFromGeminiJsonRaw(raw: String): String? = runCatching {
        val json = JSONObject(raw)
        val parts = json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return@runCatching null
        buildString {
            for (i in 0 until parts.length()) {
                append(parts.optJSONObject(i)?.optString("text").orEmpty())
            }
        }.takeIf { it.isNotEmpty() }
    }.getOrNull()

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()
    }

    private fun extractTextFromGeminiJson(raw: String): String? = runCatching {
        val json = JSONObject(raw)
        json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}
