package com.callassistant.voicecore

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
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
    private val timeoutMs: Int = 8000,
    private val transport: ((apiKey: String, payloadJson: String) -> GeminiHttpOutcome)? = null,
) {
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

        val body = JSONObject().apply {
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

        var conn: HttpURLConnection? = null
        return runCatching {
            val endpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn!!.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payloadJson)
                writer.flush()
            }
            val code = conn!!.responseCode
            val stream = if (code in 200..299) conn!!.inputStream else conn!!.errorStream
            val text = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
            }
            GeminiHttpOutcome(statusCode = code, body = text)
        }.getOrElse {
            GeminiHttpOutcome(statusCode = -1, body = null)
        }.also {
            conn?.disconnect()
        }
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
