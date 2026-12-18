package com.callassistant.voicecore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiTtsClientTest {
    @Test
    fun `payload uses AUDIO modality and prioritizes lite model for Cleo with Gemini Aoede fallback`() {
        val client = GeminiTtsClient()
        val payload = JSONObject(client.buildPayloadJson("Namaste Dev Sir", "Cleo"))
        val genCfg = payload.getJSONObject("generationConfig")
        assertEquals("AUDIO", genCfg.getJSONArray("responseModalities").getString(0))
        val voice = genCfg.getJSONObject("speechConfig")
            .getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig")
            .getString("voiceName")
        assertEquals("Cleo", voice)
        assertEquals(
            listOf("gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts"),
            client.candidateModelsForVoice("Cleo"),
        )
        assertEquals(
            listOf(
                "gemini-3.8-flash-lite-tts" to "Cleo",
                "gemini-3.8-flash-tts" to "Cleo",
                "gemini-3.1-flash-tts-preview" to "Aoede",
                "gemini-2.5-flash-preview-tts" to "Aoede",
            ),
            client.candidateAttemptsForVoice("Cleo"),
        )
    }

    @Test
    fun `rotates to Key 2 on HTTP 429 without poisoning other models and converts 24kHz L16 to 48kHz stereo`() {
        val okJson = sampleAudioResponseJson(2400)

        val client = GeminiTtsClient { _, apiKey, _ ->
            if (apiKey == "k1") GeminiHttpOutcome(429, "{}")
            else GeminiHttpOutcome(200, okJson)
        }
        val pcm48k = client.synthesize48kStereoPcm(listOf("k1", "k2"), "Hello", "Cleo")
        assertNotNull(pcm48k)
        assertEquals(4800 * 4, pcm48k!!.size)
        assertTrue(pcm48k.isNotEmpty())
        assertEquals("gemini-3.8-flash-lite-tts", client.lastModelUsed)
        assertEquals("Cleo", client.lastVoiceUsed)
    }

    @Test
    fun `per-model 429 on 3_8 models falls back to Aoede on 3_1 preview instead of dropping Gemini voice`() {
        val okJson = sampleAudioResponseJson(1200)
        val seenAttempts = mutableListOf<Pair<String, String>>()

        val client = GeminiTtsClient { model, apiKey, payloadJson ->
            val v = JSONObject(payloadJson)
                .getJSONObject("generationConfig")
                .getJSONObject("speechConfig")
                .getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig")
                .getString("voiceName")
            seenAttempts += model to v
            if (model.startsWith("gemini-3.8")) GeminiHttpOutcome(429, "{}")
            else GeminiHttpOutcome(200, okJson)
        }
        val pcm48k = client.synthesize48kStereoPcm(listOf("k1", "k2"), "Namaste", "Cleo")
        assertNotNull(pcm48k)
        assertEquals("gemini-3.1-flash-tts-preview", client.lastModelUsed)
        assertEquals("Aoede", client.lastVoiceUsed)
        assertTrue(seenAttempts.any { it == ("gemini-3.8-flash-lite-tts" to "Cleo") })
        assertTrue(seenAttempts.any { it == ("gemini-3.8-flash-tts" to "Cleo") })
        assertTrue(seenAttempts.any { it == ("gemini-3.1-flash-tts-preview" to "Aoede") })
    }

    @Test
    fun `round-robin TTS tries 1 to 2 to 3 to 4 and wraps back to 1 when recovered`() {
        var now = 1_000L
        val rotator = GeminiKeyRotator(cooldownMillis = 10_000L, timeProvider = { now })
        val okJson = sampleAudioResponseJson(600)
        var blockedKey = "none"
        val triedKeys = mutableListOf<String>()
        val client = GeminiTtsClient(
            rotator = rotator,
            cooldownMillis = 10_000L,
            timeProvider = { now },
        ) { _, apiKey, _ ->
            triedKeys += apiKey
            if (apiKey == blockedKey) GeminiHttpOutcome(429, "{}") else GeminiHttpOutcome(200, okJson)
        }
        val keys = listOf("k1", "k2", "k3", "k4")

        assertNotNull(client.synthesize48kStereoPcm(keys, "hi", "Aoede"))
        assertEquals(1, client.rotator.currentSnapshot().activeSlotNumber)

        blockedKey = "k1"
        assertNotNull(client.synthesize48kStereoPcm(keys, "hi", "Aoede"))
        assertEquals(2, client.rotator.currentSnapshot().activeSlotNumber)

        blockedKey = "k2"
        assertNotNull(client.synthesize48kStereoPcm(keys, "hi", "Aoede"))
        assertEquals(3, client.rotator.currentSnapshot().activeSlotNumber)

        blockedKey = "k3"
        assertNotNull(client.synthesize48kStereoPcm(keys, "hi", "Aoede"))
        assertEquals(4, client.rotator.currentSnapshot().activeSlotNumber)

        now += 15_000L
        blockedKey = "k4"
        assertNotNull(client.synthesize48kStereoPcm(keys, "hi", "Aoede"))
        assertEquals(1, client.rotator.currentSnapshot().activeSlotNumber)
    }

    private fun sampleAudioResponseJson(sampleCount: Int): String {
        val raw24k = ByteArray(sampleCount * 2)
        val bb = ByteBuffer.wrap(raw24k).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) bb.putShort(2500)
        val b64 = Base64.getEncoder().encodeToString(raw24k)
        return JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", "audio/l16; rate=24000; channels=1")
                                    .put("data", b64),
                            ),
                        ),
                    ),
                ),
            ),
        ).toString()
    }
}
