package com.callassistant.ai.voice

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import com.callassistant.voicecore.Pcm48kResampler
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * In-memory Android [MediaExtractor] + [MediaCodec] decoder converting Edge Neural MP3 bytes
 * into clickless 48kHz Stereo PCM16 ready for Shizuku Telephony uplink playback.
 */
object AndroidAudioDecoder {
    fun decodeAudioBytesTo48kStereoPcm(encodedBytes: ByteArray): ByteArray? {
        if (encodedBytes.isEmpty()) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return runCatching {
            val dataSource = object : MediaDataSource() {
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (position >= encodedBytes.size) return -1
                    val avail = (encodedBytes.size - position.toInt()).coerceAtMost(size)
                    System.arraycopy(encodedBytes, position.toInt(), buffer, offset, avail)
                    return avail
                }

                override fun getSize(): Long = encodedBytes.size.toLong()

                override fun close() = Unit
            }
            extractor.setDataSource(dataSource)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val selectedFormat = format ?: return@runCatching null
            extractor.selectTrack(trackIndex)
            val mime = selectedFormat.getString(MediaFormat.KEY_MIME) ?: return@runCatching null
            var sampleRate = selectedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = selectedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(selectedFormat, null, null, 0)
                start()
            }
            val pcmOut = ByteArrayOutputStream(96 * 1024)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec!!.dequeueInputBuffer(0L)
                    if (inIdx >= 0) {
                        val inBuf = codec!!.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec!!.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec!!.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                while (true) {
                    val outIdx = codec!!.dequeueOutputBuffer(info, if (inputDone) 1000L else 0L)
                    when {
                        outIdx >= 0 -> {
                            val outBuf = codec!!.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val chunk = ByteArray(info.size)
                                outBuf.get(chunk)
                                pcmOut.write(chunk)
                            }
                            codec!!.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                                break
                            }
                        }

                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec!!.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }

                        else -> break
                    }
                }
            }
            val raw = pcmOut.toByteArray()
            if (raw.size < 2) return@runCatching null
            val shorts = ShortArray(raw.size / 2)
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
            Pcm48kResampler.to48kStereoPcm(shorts, sampleRate, channels)
        }.also {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }.getOrNull()
    }
}
