package com.callassistant.voicecore

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject

/**
 * Pure JVM/Android Deepgram Nova-3 Multi-Language (Hinglish/Hindi/English) client
 * supporting both low-latency real-time WebSocket streaming and REST WAV fallback.
 */
class DeepgramSttClient(
    private val timeoutSeconds: Long = 10L,
    private val transport: ((apiKey: String, wavBytes: ByteArray) -> String?)? = null,
) {
    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    /**
     * Real-time Deepgram Nova-3 WebSocket stream that receives 16kHz mono PCM16 frames
     * during caller speech so final transcript resolves in ~200-400ms after VAD hangover.
     */
    inner class LiveStream internal constructor(apiKey: String) {
        private val lock = Any()
        private val finalSegments = mutableListOf<String>()
        private var latestInterim: String = ""
        private val isOpen = AtomicBoolean(false)
        private val failed = AtomicBoolean(false)
        private val finalizeRequested = AtomicBoolean(false)
        @Volatile
        private var speechFinalSeen = false
        private val openLatch = CountDownLatch(1)
        @Volatile
        private var finalLatch = CountDownLatch(1)
        @Volatile
        private var onPartialTranscript: ((String) -> Unit)? = null
        private val pendingAudio = ArrayDeque<ByteArray>(32)

        private val webSocket: WebSocket = client.newWebSocket(
            Request.Builder()
                .url(
                    "wss://api.deepgram.com/v1/listen" +
                        "?model=nova-3&language=multi&smart_format=true" +
                        "&encoding=linear16&sample_rate=16000&channels=1" +
                        "&interim_results=true&endpointing=240&vad_events=true",
                )
                .addHeader("Authorization", "Token ${apiKey.trim()}")
                .build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    isOpen.set(true)
                    openLatch.countDown()
                    synchronized(lock) {
                        while (pendingAudio.isNotEmpty() && !failed.get()) {
                            val chunk = pendingAudio.removeFirst()
                            webSocket.send(chunk.toByteString())
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val parsed = runCatching { JSONObject(text) }.getOrNull() ?: return
                    val type = parsed.optString("type")
                    if (type == "Results") {
                        val transcript = parsed.optJSONObject("channel")
                            ?.optJSONArray("alternatives")
                            ?.optJSONObject(0)
                            ?.optString("transcript")
                            ?.trim()
                            .orEmpty()
                        val isFinal = parsed.optBoolean("is_final", false)
                        val speechFinal = parsed.optBoolean("speech_final", false)
                        val fromFinalize = parsed.optBoolean("from_finalize", false)
                        if (speechFinal) {
                            speechFinalSeen = true
                        }
                        var liveDisplay: String? = null
                        synchronized(lock) {
                            if (isFinal) {
                                if (transcript.isNotEmpty()) {
                                    finalSegments.add(transcript)
                                }
                                latestInterim = ""
                            } else if (transcript.isNotEmpty()) {
                                latestInterim = transcript
                            }
                            liveDisplay = buildString {
                                if (finalSegments.isNotEmpty()) append(finalSegments.joinToString(" "))
                                if (latestInterim.isNotEmpty()) {
                                    if (isNotEmpty()) append(' ')
                                    append(latestInterim)
                                }
                            }.trim().takeIf { it.isNotEmpty() }
                        }
                        liveDisplay?.let { partial ->
                            onPartialTranscript?.invoke(partial)
                        }
                        if (finalizeRequested.get() && (fromFinalize || speechFinal || isFinal)) {
                            finalLatch.countDown()
                        }
                    } else if ((type == "Metadata" || type == "UtteranceEnd") && finalizeRequested.get()) {
                        finalLatch.countDown()
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    failed.set(true)
                    openLatch.countDown()
                    finalLatch.countDown()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    finalLatch.countDown()
                }
            },
        )

        fun isHealthy(): Boolean = !failed.get()

        fun hasSpeechFinal(): Boolean = speechFinalSeen

        fun setOnPartialTranscript(listener: ((String) -> Unit)?) {
            onPartialTranscript = listener
        }

        fun sendKeepAlive() {
            if (isOpen.get() && !failed.get()) {
                runCatching { webSocket.send("""{"type":"KeepAlive"}""") }
            }
        }

        fun sendPcmChunk(pcmBytes: ByteArray) {
            if (pcmBytes.isEmpty() || failed.get() || finalizeRequested.get()) return
            if (isOpen.get()) {
                webSocket.send(pcmBytes.toByteString())
            } else {
                synchronized(lock) {
                    if (isOpen.get()) {
                        webSocket.send(pcmBytes.toByteString())
                    } else if (pendingAudio.size < 64) {
                        pendingAudio.addLast(pcmBytes)
                    }
                }
            }
        }

        fun finalizeTurnAndGetTranscript(timeoutMs: Long = 900L): String? {
            if (failed.get()) return null
            if (!isOpen.get()) {
                runCatching { openLatch.await(450L, TimeUnit.MILLISECONDS) }
            }
            if (!isOpen.get() || failed.get()) return null

            val alreadyFinalized = synchronized(lock) {
                speechFinalSeen && finalSegments.isNotEmpty() && latestInterim.isBlank()
            }
            finalizeRequested.set(true)
            runCatching {
                webSocket.send("""{"type":"Finalize"}""")
            }
            val waitMs = if (alreadyFinalized) timeoutMs.coerceAtMost(80L) else timeoutMs
            runCatching { finalLatch.await(waitMs, TimeUnit.MILLISECONDS) }
            val result = synchronized(lock) {
                val combined = finalSegments.joinToString(" ").trim()
                val resolved = combined.ifBlank { latestInterim.trim() }
                finalSegments.clear()
                latestInterim = ""
                speechFinalSeen = false
                finalLatch = CountDownLatch(1)
                finalizeRequested.set(false)
                resolved
            }
            return result.takeIf { it.isNotBlank() }
        }

        fun finalizeAndGetTranscript(timeoutMs: Long = 1600L): String? {
            val result = finalizeTurnAndGetTranscript(timeoutMs)
            close()
            return result
        }

        fun close() {
            failed.set(true)
            runCatching {
                webSocket.send("""{"type":"CloseStream"}""")
                webSocket.close(1000, "done")
            }
        }
    }

    fun openLiveStream(apiKey: String): LiveStream? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || transport != null) return null
        return runCatching { LiveStream(cleanKey) }.getOrNull()
    }

    fun transcribePcm16kMono(apiKey: String, pcmBytes: ByteArray): String? {
        if (apiKey.isBlank() || pcmBytes.size < 3200) return null
        val wavBytes = buildWavBytes(pcmBytes, sampleRate = 16000)
        return transcribeWav(apiKey, wavBytes)
    }

    fun transcribeWav(apiKey: String, wavBytes: ByteArray): String? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || wavBytes.size <= 44) return null

        val rawJson = transport?.invoke(cleanKey, wavBytes) ?: executeHttp(cleanKey, wavBytes) ?: return null
        return parseTranscript(rawJson)
    }

    private fun executeHttp(apiKey: String, wavBytes: ByteArray): String? {
        val req = Request.Builder()
            .url("https://api.deepgram.com/v1/listen?model=nova-3&language=multi&smart_format=true")
            .addHeader("Authorization", "Token $apiKey")
            .post(wavBytes.toRequestBody("audio/wav".toMediaType()))
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        }.getOrNull()
    }

    companion object {
        fun parseTranscript(rawJson: String): String? = runCatching {
            val root = JSONObject(rawJson)
            root.optJSONObject("results")
                ?.optJSONArray("channels")
                ?.optJSONObject(0)
                ?.optJSONArray("alternatives")
                ?.optJSONObject(0)
                ?.optString("transcript")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()

        fun buildWavBytes(
            pcmBytes: ByteArray,
            sampleRate: Int = 16000,
            channels: Int = 1,
            bitsPerSample: Int = 16,
        ): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val totalDataLen = pcmBytes.size
            val chunkSize = 36 + totalDataLen

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(chunkSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // Subchunk1Size for PCM
                putShort(1.toShort()) // AudioFormat = 1 (PCM)
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort(blockAlign.toShort())
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen)
            }.array()

            return ByteArrayOutputStream(44 + totalDataLen).apply {
                write(header)
                write(pcmBytes)
            }.toByteArray()
        }
    }
}
