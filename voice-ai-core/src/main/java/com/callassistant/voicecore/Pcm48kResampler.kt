package com.callassistant.voicecore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Converts arbitrary-rate mono/stereo PCM16 samples into clickless 48kHz Stereo PCM16
 * expected by the Shizuku Telephony uplink AudioTrack (`AudioFormat.CHANNEL_OUT_STEREO`, 48kHz).
 */
object Pcm48kResampler {
    fun to48kStereoPcm(
        samples: ShortArray,
        sampleRate: Int,
        channels: Int,
        applyFadeEdges: Boolean = true,
    ): ByteArray {
        if (samples.isEmpty() || sampleRate <= 0 || channels <= 0) return ByteArray(0)
        val frameCount = samples.size / channels
        if (frameCount <= 0) return ByteArray(0)

        // Fast integer path for 24kHz mono (Gemini TTS + Edge Neural) -> 48kHz stereo
        if (sampleRate == 24000 && channels == 1) {
            val outFrames = frameCount * 2
            val out = ByteArray(outFrames * 4)
            val fadeSamples = if (applyFadeEdges) min(240, outFrames / 4) else 0
            for (f in 0 until frameCount) {
                val s0 = samples[f].toInt()
                val s1 = if (f + 1 < frameCount) samples[f + 1].toInt() else s0
                val mid = (s0 + s1) shr 1
                writeStereoPair(out, f * 2, outFrames, fadeSamples, s0)
                writeStereoPair(out, f * 2 + 1, outFrames, fadeSamples, mid)
            }
            return out
        }

        val mono = FloatArray(frameCount)
        if (channels == 1) {
            for (i in 0 until frameCount) mono[i] = samples[i].toFloat()
        } else {
            for (i in 0 until frameCount) {
                var sum = 0f
                for (ch in 0 until channels) sum += samples[i * channels + ch].toFloat()
                mono[i] = sum / channels
            }
        }

        val outFrames = ((frameCount.toLong() * 48000L) / sampleRate).toInt().coerceAtLeast(1)
        val out = ByteArray(outFrames * 4)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        val fadeSamples = if (applyFadeEdges) min(240, outFrames / 4) else 0 // 5ms soft ramp eliminates click/pop on AudioTrack

        for (i in 0 until outFrames) {
            val raw = if (sampleRate == 48000 && i < frameCount) {
                mono[i]
            } else {
                val srcPos = (i.toDouble() * sampleRate) / 48000.0
                val idx0 = srcPos.toInt().coerceIn(0, frameCount - 1)
                val idx1 = (idx0 + 1).coerceAtMost(frameCount - 1)
                val frac = (srcPos - idx0).toFloat()
                mono[idx0] + (mono[idx1] - mono[idx0]) * frac
            }
            val env = when {
                fadeSamples > 0 && i < fadeSamples -> i.toFloat() / fadeSamples
                fadeSamples > 0 && i >= outFrames - fadeSamples -> (outFrames - 1 - i).toFloat() / fadeSamples
                else -> 1f
            }
            val s = (raw * env).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            bb.putShort(s)
            bb.putShort(s)
        }
        return out
    }

    private fun writeStereoPair(
        out: ByteArray,
        outFrameIdx: Int,
        totalOutFrames: Int,
        fadeSamples: Int,
        sampleInt: Int,
    ) {
        val scaled = if (fadeSamples > 0) {
            when {
                outFrameIdx < fadeSamples -> (sampleInt * outFrameIdx) / fadeSamples
                outFrameIdx >= totalOutFrames - fadeSamples -> (sampleInt * (totalOutFrames - 1 - outFrameIdx)) / fadeSamples
                else -> sampleInt
            }
        } else {
            sampleInt
        }.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        val lo = (scaled and 0xFF).toByte()
        val hi = ((scaled ushr 8) and 0xFF).toByte()
        val base = outFrameIdx * 4
        out[base] = lo
        out[base + 1] = hi
        out[base + 2] = lo
        out[base + 3] = hi
    }
}
