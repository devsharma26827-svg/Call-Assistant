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
}
