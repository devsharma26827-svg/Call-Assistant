package com.callassistant.voicecore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gemini Multimodal Live API (`BidiGenerateContent`) persistent bidirectional WebSocket client
 * inside `:voice-ai-core`. Streams 16kHz caller PCM up and receives 24kHz native AI speech
 * (resampled to 48kHz stereo PCM16 for MediaTek FastMixer) with native server-side VAD & barge-in.
 */
class GeminiLiveVoiceClient(
    private val rotator: GeminiKeyRotator = GeminiKeyRotator(cooldownMillis = 15_000L),
) {
    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    sealed interface LiveServerEvent {
        data object SetupComplete : LiveServerEvent
        data object Interrupted : LiveServerEvent
        data object TurnComplete : LiveServerEvent
        data class InputTranscriptDelta(val text: String) : LiveServerEvent
        data class OutputTranscriptDelta(val text: String) : LiveServerEvent
        data class AudioChunk(val pcm48kStereo: ByteArray, val rawPcm24kMono: ByteArray) : LiveServerEvent
    }

    interface SessionCallbacks {
        fun onReady(model: String, slotNumber: Int) {}
        fun onAiAudioChunk(pcm48kStereo: ByteArray) {}
        fun onInputTranscript(textDelta: String) {}
        fun onOutputTranscript(textDelta: String) {}
        fun onInterrupted() {}
        fun onTurnComplete() {}
        fun onSessionFailed(reason: String) {}
    }

    inner class LiveSession internal constructor(
        private val apiKey: String,
        private val slotNumber: Int,
        private val modelName: String,
        private val voiceName: String,
        private val systemInstructions: String,
        private val nonBlankKeyCount: Int,
        private val callbacks: SessionCallbacks,
    ) {
        private val readyLatch = CountDownLatch(1)
        private val open = AtomicBoolean(false)
        private val setupDone = AtomicBoolean(false)
        private val closed = AtomicBoolean(false)
        private val failed = AtomicBoolean(false)
        @Volatile
        var failureReason: String? = null
            private set

        private val webSocket: WebSocket = client.newWebSocket(
            Request.Builder()
                .url(
                    "wss://generativelanguage.googleapis.com/ws/" +
                        "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent" +
                        "?key=${apiKey.trim()}",
                )
                .build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    open.set(true)
                    val setupJson = buildSetupJson(
                        modelName = modelName,
                        voiceName = voiceName,
                        systemInstructions = systemInstructions,
                    )
                    webSocket.send(setupJson)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingJson(text)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    handleIncomingJson(bytes.utf8())
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val code = response?.code ?: -1
                    markFailed("ws_failure_${code}_${t.message ?: "err"}", isQuota = (code == 429 || code == 403))
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    if (!setupDone.get() && !closed.get()) {
                        markFailed("ws_closing_${code}_$reason", isQuota = (code == 1008 || reason.contains("quota", true)))
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (!closed.get()) {
                        markFailed("ws_closed_${code}_$reason", isQuota = (code == 1008 || reason.contains("quota", true)))
                    }
                }
            },
        )

        private fun handleIncomingJson(rawText: String) {
            val events = parseServerMessage(rawText)
            for (ev in events) {
                when (ev) {
                    LiveServerEvent.SetupComplete -> {
                        if (setupDone.compareAndSet(false, true)) {
                            rotator.markSuccess(slotNumber, nonBlankKeyCount)
                            readyLatch.countDown()
                            callbacks.onReady(modelName, slotNumber)
                        }
                    }

                    LiveServerEvent.Interrupted -> callbacks.onInterrupted()
                    LiveServerEvent.TurnComplete -> callbacks.onTurnComplete()
                    is LiveServerEvent.InputTranscriptDelta -> callbacks.onInputTranscript(ev.text)
                    is LiveServerEvent.OutputTranscriptDelta -> callbacks.onOutputTranscript(ev.text)
                    is LiveServerEvent.AudioChunk -> callbacks.onAiAudioChunk(ev.pcm48kStereo)
                }
            }
        }

        private fun markFailed(reason: String, isQuota: Boolean) {
            if (closed.get() || failed.getAndSet(true)) return
            failureReason = reason
            if (isQuota) {
                rotator.markKeyRateLimited(slotNumber, reason)
            }
            readyLatch.countDown()
            callbacks.onSessionFailed(reason)
        }

        fun awaitSetup(timeoutMs: Long = 2200L): Boolean {
            if (setupDone.get()) return true
            if (failed.get() || closed.get()) return false
            runCatching { readyLatch.await(timeoutMs, TimeUnit.MILLISECONDS) }
            return setupDone.get() && !failed.get() && !closed.get()
        }

        fun isActive(): Boolean = setupDone.get() && !failed.get() && !closed.get()

        fun sendCallerPcm16k(pcm16kMono: ByteArray): Boolean {
            if (pcm16kMono.isEmpty() || !isActive()) return false
            val encoded = Base64.getEncoder().encodeToString(pcm16kMono)
            val json = JSONObject().put(
                "realtimeInput",
                JSONObject().put(
                    "audio",
                    JSONObject()
                        .put("mimeType", "audio/pcm;rate=16000")
                        .put("data", encoded),
                ),
            ).toString()
            return webSocket.send(json)
        }

        fun sendClientTextTurn(text: String, role: String = "user"): Boolean {
            val clean = text.trim()
            if (clean.isEmpty() || !isActive()) return false
            val json = JSONObject().put(
                "clientContent",
                JSONObject()
                    .put(
                        "turns",
                        JSONArray().put(
                            JSONObject()
                                .put("role", role)
                                .put("parts", JSONArray().put(JSONObject().put("text", clean))),
                        ),
                    )
                    .put("turnComplete", true),
            ).toString()
            return webSocket.send(json)
        }

        fun close() {
            if (closed.getAndSet(true)) return
            readyLatch.countDown()
            runCatching { webSocket.close(1000, "call_ended") }
        }
    }

    /**
     * Opens and waits briefly (`setupTimeoutMs`) for the first healthy Live WebSocket across
     * rotated keys and supported Live model names, returning `null` if unavailable so caller
     * stays safely on the Streaming Cascaded pipeline.
     */
    fun connectAndAwaitReady(
        apiKeys: List<String>,
        voiceName: String,
        systemInstructions: String,
        callbacks: SessionCallbacks,
        setupTimeoutMs: Long = 1800L,
    ): LiveSession? {
        val candidates = rotator.orderedCandidateSlots(apiKeys)
        val nonBlankCount = apiKeys.count { it.isNotBlank() }
        if (candidates.isEmpty() || nonBlankCount == 0) return null

        val mappedVoice = normalizeVoiceName(voiceName)
        for (slot in candidates) {
            for (model in LIVE_MODEL_CANDIDATES) {
                val session = LiveSession(
                    apiKey = slot.apiKey,
                    slotNumber = slot.slotNumber,
                    modelName = model,
                    voiceName = mappedVoice,
                    systemInstructions = systemInstructions,
                    nonBlankKeyCount = nonBlankCount,
                    callbacks = callbacks,
                )
                if (session.awaitSetup(timeoutMs = setupTimeoutMs)) {
                    return session
                }
                session.close()
            }
        }
        return null
    }

    companion object {
        val LIVE_MODEL_CANDIDATES = listOf(
            "models/gemini-2.5-flash-native-audio-preview-12-2025",
            "models/gemini-2.5-flash-native-audio-preview-09-2025",
            "models/gemini-2.0-flash-live-001",
        )

        fun normalizeVoiceName(voiceName: String): String {
            val clean = voiceName.trim()
            return if (clean.isEmpty() || clean.equals("Cleo", ignoreCase = true)) "Aoede" else clean
        }

        fun buildSetupJson(
            modelName: String,
            voiceName: String,
            systemInstructions: String,
        ): String {
            val mappedVoice = normalizeVoiceName(voiceName)
            val prebuiltVoice = JSONObject().put("voiceName", mappedVoice)
            val voiceConfig = JSONObject().put("prebuiltVoiceConfig", prebuiltVoice)
            val speechConfig = JSONObject().put("voiceConfig", voiceConfig)
            val genConfig = JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", speechConfig)
            val sysInst = JSONObject().put(
                "parts",
                JSONArray().put(JSONObject().put("text", systemInstructions)),
            )
            val vadConfig = JSONObject()
                .put("disabled", false)
                .put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                .put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                .put("prefixPaddingMs", 120)
                .put("silenceDurationMs", 280)
            val realtimeConfig = JSONObject()
                .put("automaticActivityDetection", vadConfig)
                .put("activityHandling", "START_OF_ACTIVITY_INTERRUPTS")
            val setupObj = JSONObject()
                .put("model", modelName)
                .put("generationConfig", genConfig)
                .put("systemInstruction", sysInst)
                .put("inputAudioTranscription", JSONObject())
                .put("outputAudioTranscription", JSONObject())
                .put("realtimeInputConfig", realtimeConfig)
            return JSONObject().put("setup", setupObj).toString()
        }

        fun parseServerMessage(rawJson: String): List<LiveServerEvent> {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<LiveServerEvent>()
            if (root.has("setupComplete")) {
                out.add(LiveServerEvent.SetupComplete)
            }
            val serverContent = root.optJSONObject("serverContent") ?: return out

            if (serverContent.optBoolean("interrupted", false)) {
                out.add(LiveServerEvent.Interrupted)
            }

            serverContent.optJSONObject("inputTranscription")
                ?.optString("text")
                ?.takeIf { it.isNotEmpty() }
                ?.let { out.add(LiveServerEvent.InputTranscriptDelta(it)) }

            serverContent.optJSONObject("outputTranscription")
                ?.optString("text")
                ?.takeIf { it.isNotEmpty() }
                ?.let { out.add(LiveServerEvent.OutputTranscriptDelta(it)) }

            val parts = serverContent.optJSONObject("modelTurn")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                    val b64 = inlineData.optString("data")
                    if (b64.isBlank()) continue
                    val mime = inlineData.optString("mimeType").ifBlank { "audio/pcm;rate=24000" }
                    val rawPcm = runCatching { Base64.getDecoder().decode(b64) }.getOrNull() ?: continue
                    if (rawPcm.size < 2) continue
                    val sampleRate = Regex("""rate=(\d+)""").find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
                    val channels = Regex("""channels=(\d+)""").find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
                    val shorts = ShortArray(rawPcm.size / 2)
                    ByteBuffer.wrap(rawPcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                    val pcm48k = Pcm48kResampler.to48kStereoPcm(
                        samples = shorts,
                        sampleRate = sampleRate,
                        channels = channels,
                        applyFadeEdges = false,
                    )
                    if (pcm48k.isNotEmpty()) {
                        out.add(LiveServerEvent.AudioChunk(pcm48kStereo = pcm48k, rawPcm24kMono = rawPcm))
                    }
                }
            }

            if (serverContent.optBoolean("turnComplete", false)) {
                out.add(LiveServerEvent.TurnComplete)
            }
            return out
        }
    }
}
