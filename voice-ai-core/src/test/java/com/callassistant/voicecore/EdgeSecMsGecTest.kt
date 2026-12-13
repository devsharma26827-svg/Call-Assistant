package com.callassistant.voicecore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeSecMsGecTest {
    @Test
    fun `generateSecMsGecV2 matches edge_tts Python v2 vector bit-for-bit`() {
        val actual = EdgeSecMsGec.generateSecMsGecV2(1700000000.0)
        assertEquals(
            "2CD23A2CA0B2595A-F3C846C370E05F9CC83ACC5F995C5F5D87A4D0F14CE8936A0F902E64099E38A2",
            actual,
        )
    }

    @Test
    fun `pickIndianVoice chooses SwaraNeural for Hinglish and Neerja for pure English`() {
        val client = EdgeNeuralTtsClient()
        assertEquals("hi-IN-SwaraNeural", client.pickIndianVoice("Haan ji namaste! Main bol rahi hoon.").first)
        assertEquals("en-IN-NeerjaExpressiveNeural", client.pickIndianVoice("Please hold a moment, I can pass on your message.").first)
    }

    @Test
    fun `Pcm48kResampler upsamples 24kHz mono to 48kHz stereo`() {
        val mono24k = ShortArray(2400) { 1000 }
        val pcm48k = Pcm48kResampler.to48kStereoPcm(mono24k, sampleRate = 24000, channels = 1)
        assertEquals(4800 * 4, pcm48k.size)
        assertTrue(pcm48k.isNotEmpty())
    }
}
