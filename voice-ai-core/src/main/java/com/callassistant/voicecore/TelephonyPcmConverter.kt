package com.callassistant.voicecore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Pure Kotlin WAV decoder & linear resampler that converts synthesized TTS WAV
 * (from Android TextToSpeech.synthesizeToFile or Kokoro) into 48kHz Stereo 16-bit PCM
 * required by MediaTek's `incall_music_uplink` (`Telephony Tx`) mixPort.
 */
object TelephonyPcmConverter {
    data class DecodedWav(
        val sampleRate: Int,
        val channels: Int,
        val samples: ShortArray,
    )

    fun parsePcm16Wav(wavBytes: ByteArray): DecodedWav? {
        if (wavBytes.size < 44) return null
        val riff = String(wavBytes, 0, 4, Charsets.US_ASCII)
        val wave = String(wavBytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null

        val buf = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var sampleRate = 0
        var channels = 0
        var bitsPerSample = 0
        var audioFormat = 0
        var dataOffset = -1
        var dataSize = 0

        while (offset + 8 <= wavBytes.size) {
            val chunkId = String(wavBytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(offset + 4).coerceAtLeast(0)
            val bodyStart = offset + 8
            if (bodyStart + chunkSize > wavBytes.size) {
                if (chunkId == "data") {
                    dataOffset = bodyStart
                    dataSize = (wavBytes.size - bodyStart).coerceAtLeast(0)
                }
                break
            }
            when (chunkId) {
                "fmt " -> if (chunkSize >= 16) {
                    audioFormat = buf.getShort(bodyStart).toInt() and 0xFFFF
                    channels = buf.getShort(bodyStart + 2).toInt() and 0xFFFF
                    sampleRate = buf.getInt(bodyStart + 4)
                    bitsPerSample = buf.getShort(bodyStart + 14).toInt() and 0xFFFF
                }

                "data" -> {
                    dataOffset = bodyStart
                    dataSize = chunkSize
                    break
                }
            }
            offset = bodyStart + chunkSize + (chunkSize and 1)
        }

        if (audioFormat != 1 || bitsPerSample != 16 || channels !in 1..2 || sampleRate <= 0 || dataOffset < 0) {
            return null
        }

        val sampleCount = (dataSize / 2).coerceAtMost((wavBytes.size - dataOffset) / 2)
        if (sampleCount <= 0) return null
        val shorts = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            shorts[i] = buf.getShort(dataOffset + i * 2)
        }
        return DecodedWav(sampleRate = sampleRate, channels = channels, samples = shorts)
    }

    fun wavBytesTo48kStereoPcm(wavBytes: ByteArray): ByteArray? {
        val decoded = parsePcm16Wav(wavBytes) ?: return null
        val monoSrc = if (decoded.channels == 1) {
            decoded.samples
        } else {
            val frames = decoded.samples.size / 2
            ShortArray(frames) { idx ->
                val l = decoded.samples[idx * 2].toInt()
                val r = decoded.samples[idx * 2 + 1].toInt()
                ((l + r) / 2).toShort()
            }
        }
        if (monoSrc.isEmpty()) return null

        val targetRate = 48000
        val outFrames = if (decoded.sampleRate == targetRate) {
            monoSrc.size
        } else {
            ((monoSrc.size.toDouble() * targetRate) / decoded.sampleRate.toDouble()).roundToInt().coerceAtLeast(1)
        }
        val outBytes = ByteArray(outFrames * 4)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until outFrames) {
            val sample = if (decoded.sampleRate == targetRate) {
                monoSrc[i]
            } else {
                val srcPos = i.toDouble() * decoded.sampleRate.toDouble() / targetRate.toDouble()
                val idx0 = srcPos.toInt().coerceIn(0, monoSrc.lastIndex)
                val idx1 = (idx0 + 1).coerceAtMost(monoSrc.lastIndex)
                val frac = srcPos - idx0
                val interp = monoSrc[idx0] * (1.0 - frac) + monoSrc[idx1] * frac
                interp.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            outBuf.putShort(sample)
            outBuf.putShort(sample)
        }
        return outBytes
    }
}
