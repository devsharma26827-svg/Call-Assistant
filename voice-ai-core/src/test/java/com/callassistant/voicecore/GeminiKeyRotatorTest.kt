package com.callassistant.voicecore

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiKeyRotatorTest {
    @Test
    fun `rotates from rate-limited key 1 to key 2 then key 3`() {
        var now = 1_000L
        val rotator = GeminiKeyRotator(cooldownMillis = 30_000L, timeProvider = { now })

        val attemptedKeys = mutableListOf<String>()
        var capturedPayload = ""
        val client = MultiKeyGeminiClient(rotator = rotator) { apiKey, payload ->
            attemptedKeys += apiKey
            capturedPayload = payload
            when (apiKey) {
                "key-1" -> GeminiHttpOutcome(429, """{"error":"quota exceeded"}""")
                "key-2" -> GeminiHttpOutcome(429, """{"error":"rate limit"}""")
                "key-3" -> GeminiHttpOutcome(200, fakeGeminiOk("Ji haan, Key 3 se reply aa gaya."))
                else -> GeminiHttpOutcome(500, null)
            }
        }

        val result = client.generateContent(
            apiKeys = listOf("key-1", "key-2", "key-3"),
            prompt = "Hello",
        )

        assertEquals(listOf("key-1", "key-2", "key-3"), attemptedKeys)
        assertEquals(0, JSONObject(capturedPayload).getJSONObject("generationConfig").getJSONObject("thinkingConfig").getInt("thinkingBudget"))
        assertEquals("Ji haan, Key 3 se reply aa gaya.", result.text)
        assertEquals(3, result.slotUsed)
        assertEquals("Gemini (Key #3)", rotator.currentSnapshot().activeProviderLabel)

        // Subsequent call skips cooling keys 1 and 2 and hits key 3 immediately
        attemptedKeys.clear()
        val next = client.generateContent(apiKeys = listOf("key-1", "key-2", "key-3"), prompt = "Next")
        assertEquals(listOf("key-3"), attemptedKeys)
        assertEquals(3, next.slotUsed)

        // Reset cooldown restores key 1
        rotator.resetCooldowns()
        assertTrue(rotator.orderedCandidateSlots(listOf("key-1", "key-2", "key-3")).first().slotNumber == 1)
    }

    @Test
    fun `signals exhaustion for groq fallback when all 3 gemini keys hit 429`() {
        val rotator = GeminiKeyRotator(cooldownMillis = 60_000L)
        val client = MultiKeyGeminiClient(rotator = rotator) { _, _ ->
            GeminiHttpOutcome(429, """{"error":"quota"}""")
        }

        val res = client.generateContent(listOf("k1", "k2", "k3"), "Test")
        assertNull(res.text)
        assertTrue(res.allKeysExhausted)
        assertEquals("Groq", rotator.currentSnapshot().activeProviderLabel)
    }

    private fun fakeGeminiOk(text: String): String =
        JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", text)),
                    ),
                ),
            ),
        ).toString()
}
