package com.callassistant.voicecore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TelephonyPcmConverterTest {
    @Test
    fun `converts 16khz mono wav into 48khz stereo pcm cleanly`() {
        val mono16kPcm = ByteArray(320) // 160 samples = 10ms @ 16kHz
        val bb = ByteBuffer.wrap(mono16kPcm).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 160) {
            bb.putShort((i * 100).toShort())
        }
        val wav = DeepgramSttClient.buildWavBytes(mono16kPcm, sampleRate = 16000)

        val pcm48kStereo = TelephonyPcmConverter.wavBytesTo48kStereoPcm(wav)
        assertNotNull(pcm48kStereo)
        // 10ms @ 48kHz = 480 frames; Stereo 16-bit = 4 bytes/frame -> 1920 bytes
        assertEquals(1920, pcm48kStereo!!.size)
    }

    @Test
    fun `returns null cleanly for invalid non-wav input`() {
        assertNull(TelephonyPcmConverter.wavBytesTo48kStereoPcm(byteArrayOf(1, 2, 3, 4)))
    }
}
