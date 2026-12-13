package com.callassistant.voicecore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepgramSttClientTest {
    @Test
    fun `builds valid 16khz mono wav header and parses nova-3 transcript`() {
        val pcm = ByteArray(4000) { 1 }
        val wav = DeepgramSttClient.buildWavBytes(pcm, sampleRate = 16000)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
        val dataSize = ByteBuffer.wrap(wav, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(4000, dataSize)

        val fakeResponse = """
            {"results":{"channels":[{"alternatives":[{"transcript":"Bhai parcel gate par rakh do"}]}]}}
        """.trimIndent()
        val client = DeepgramSttClient { _, _ -> fakeResponse }
        val text = client.transcribePcm16kMono("dg-test-key", pcm)
        assertEquals("Bhai parcel gate par rakh do", text)
    }

    @Test
    fun `returns null cleanly when transcript empty or key blank`() {
        val client = DeepgramSttClient { _, _ -> """{"results":{"channels":[{"alternatives":[{"transcript":"  "}]}]}}""" }
        assertNull(client.transcribePcm16kMono("", ByteArray(4000)))
        assertNull(client.transcribePcm16kMono("dg-test-key", ByteArray(4000)))
    }
}
