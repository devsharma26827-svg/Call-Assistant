package com.callassistant.ai.voice

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Records full two-way AI + Caller audio during active AI call handling into a standard
 * 16kHz Mono PCM16 `.wav` file (`files/call_recordings/<sessionId>.wav`), boosting quiet
 * cellular downlink speech so the caller is always crystal-clear on playback.
 */
class CallAudioRecorder {
    private val lock = Any()
    private var outputFile: File? = null
    private var stream: BufferedOutputStream? = null
    private var dataBytesWritten: Int = 0
    private var isOpen: Boolean = false

    fun startIfNeeded(targetFile: File) {
        synchronized(lock) {
            if (isOpen) return
            targetFile.parentFile?.mkdirs()
            runCatching {
                val fos = BufferedOutputStream(FileOutputStream(targetFile), 32768)
                fos.write(ByteArray(44)) // Placeholder RIFF/WAV header patched on finish()
                outputFile = targetFile
                stream = fos
                dataBytesWritten = 0
                isOpen = true
            }
        }
    }

    /**
     * Appends 48kHz Stereo AI TTS PCM downsampled cleanly (3:1, Left channel) to 16kHz Mono.
     */
    fun writeAiPcm48kStereo(pcm48kStereo: ByteArray) {
        if (pcm48kStereo.size < 12) return
        val inFrames = pcm48kStereo.size / 12 // 3 frames * 4 bytes per frame (L16 + R16)
        if (inFrames <= 0) return
        val mono16k = ByteArray(inFrames * 2)
        for (i in 0 until inFrames) {
            val srcOffset = i * 12
            // Attenuate AI slightly (~0.82x) so AI and boosted caller match balanced loudness
            val raw = ((pcm48kStereo[srcOffset + 1].toInt() shl 8) or (pcm48kStereo[srcOffset].toInt() and 0xFF)).toShort().toInt()
            val balanced = ((raw * 82) / 100).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            mono16k[i * 2] = (balanced and 0xFF).toByte()
            mono16k[i * 2 + 1] = ((balanced ushr 8) and 0xFF).toByte()
        }
        writeRawMono16k(mono16k)
    }

    /**
     * Appends 16kHz Mono caller downlink PCM with adaptive speech clarity gain
     * so quiet cellular downlink voices (`rawPeak 1500..9500`) play back loud and clear.
     */
    fun writeCallerPcm16kMono(pcm16kMono: ByteArray) {
        val sampleCount = pcm16kMono.size / 2
        if (sampleCount <= 0) return
        var peak = 0
        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val lo = pcm16kMono[i * 2].toInt() and 0xFF
            val hi = pcm16kMono[i * 2 + 1].toInt()
            val s = ((hi shl 8) or lo).toShort().toInt()
            val a = abs(s)
            if (a > peak) peak = a
            sumSq += s.toDouble() * s.toDouble()
        }
        val rms = sqrt(sumSq / sampleCount)
        val gain = when {
            rms < 45.0 -> 0.45 // gently suppress silent hiss between turns
            peak > 0 -> (21000.0 / peak).coerceIn(1.2, 4.2)
            else -> 1.0
        }
        val boosted = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val lo = pcm16kMono[i * 2].toInt() and 0xFF
            val hi = pcm16kMono[i * 2 + 1].toInt()
            val raw = ((hi shl 8) or lo).toShort().toInt()
            val scaled = (raw * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            boosted[i * 2] = (scaled and 0xFF).toByte()
            boosted[i * 2 + 1] = ((scaled ushr 8) and 0xFF).toByte()
        }
        writeRawMono16k(boosted)
    }

    fun finish(): String? {
        synchronized(lock) {
            if (!isOpen) return null
            isOpen = false
            runCatching { stream?.flush() }
            runCatching { stream?.close() }
            stream = null

            val file = outputFile
            val dataLen = dataBytesWritten
            outputFile = null
            dataBytesWritten = 0

            if (file == null || !file.exists() || dataLen < 3200) {
                runCatching { file?.delete() }
                return null
            }

            return runCatching {
                patchWavHeader(file, dataLen)
                file.absolutePath
            }.getOrElse {
                runCatching { file.delete() }
                null
            }
        }
    }

    private fun writeRawMono16k(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        synchronized(lock) {
            val out = stream ?: return
            if (!isOpen) return
            runCatching {
                out.write(bytes)
                dataBytesWritten += bytes.size
            }
        }
    }

    private fun patchWavHeader(file: File, dataLen: Int) {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM fmt chunk size
        header.putShort(1) // PCM format
        header.putShort(1) // Mono
        header.putInt(16000) // Sample rate
        header.putInt(16000 * 2) // Byte rate
        header.putShort(2) // Block align
        header.putShort(16) // Bits per sample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataLen)

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header.array())
        }
    }
}
