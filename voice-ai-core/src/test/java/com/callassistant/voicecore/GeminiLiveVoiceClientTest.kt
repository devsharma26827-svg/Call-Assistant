package com.callassistant.voicecore

import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveVoiceClientTest {
    @Test
    fun `builds valid BidiGenerateContent setup payload with voice and barge-in VAD`() {
        val jsonStr = GeminiLiveVoiceClient.buildSetupJson(
            modelName = "models/gemini-2.5-flash-native-audio-preview-12-2025",
            voiceName = "cleo",
            systemInstructions = "Be respectful",
        )
        val setup = JSONObject(jsonStr).getJSONObject("setup")
        assertEquals("models/gemini-2.5-flash-native-audio-preview-12-2025", setup.getString("model"))
        val voiceName = setup.getJSONObject("generationConfig")
            .getJSONObject("speechConfig")
            .getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig")
            .getString("voiceName")
        assertEquals("Aoede", voiceName)
        assertEquals(
            "START_OF_ACTIVITY_INTERRUPTS",
            setup.getJSONObject("realtimeInputConfig").getString("activityHandling"),
        )
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))
    }

    @Test
    fun `parses serverContent audio 24kHz chunk into 48kHz stereo plus interrupted event`() {
        val mono24k = ByteArray(480) { idx -> if (idx % 2 == 0) 0x20 else 0x08 }
        val encoded = Base64.getEncoder().encodeToString(mono24k)
        val msg = """
            {
              "serverContent": {
                "interrupted": true,
                "inputTranscription": {"text": "Hello?"},
                "outputTranscription": {"text": "Ji namaste"},
                "modelTurn": {
                  "parts": [
                    {"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": "$encoded"}}
                  ]
                },
                "turnComplete": true
              }
            }
        """.trimIndent()

        val events = GeminiLiveVoiceClient.parseServerMessage(msg)
        assertTrue(events.contains(GeminiLiveVoiceClient.LiveServerEvent.Interrupted))
        assertTrue(events.contains(GeminiLiveVoiceClient.LiveServerEvent.TurnComplete))
        assertTrue(events.any { it is GeminiLiveVoiceClient.LiveServerEvent.InputTranscriptDelta && it.text == "Hello?" })
        assertTrue(events.any { it is GeminiLiveVoiceClient.LiveServerEvent.OutputTranscriptDelta && it.text == "Ji namaste" })
        val audioEvent = events.filterIsInstance<GeminiLiveVoiceClient.LiveServerEvent.AudioChunk>().first()
        // 24kHz mono (480 bytes = 240 frames) -> 48kHz stereo (~480 frames * 4 bytes = 1920 bytes)
        assertEquals(1920, audioEvent.pcm48kStereo.size)
    }
}
