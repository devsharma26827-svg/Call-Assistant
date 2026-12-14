package com.callassistant.ai.voice

import android.util.Log
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.overlay.CallOverlayStateHolder
import com.callassistant.ai.overlay.TranscriptSpeaker
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

enum class BridgeConnectionStatus(val label: String) {
    DISCONNECTED("Not connected"),
    CONNECTING("Connecting..."),
    CONNECTED("Bridge Connected (Silent Audio Ready)"),
    ERROR("Bridge unreachable"),
}

/**
 * Phase 4 real-time WebSocket client for carrier/VoIP bridge sync:
 * - Receives live PSTN caller STT and AI TTS transcripts from the cloud/SIP server
 * - Sends Whisper instructions, Handover/Takeover commands, and custom greeting config
 * - Allows true two-way PSTN caller audio without blaring speakerphone on Android 15
 */
class VoipBridgeClient(
    private val onRemoteTurn: ((speaker: TranscriptSpeaker, text: String) -> Unit)? = null,
    private val onConnectionFailure: ((reason: String) -> Unit)? = null,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private val _status = MutableStateFlow(BridgeConnectionStatus.DISCONNECTED)
    val status: StateFlow<BridgeConnectionStatus> = _status.asStateFlow()

    private val _lastStatusDetail = MutableStateFlow("")
    val lastStatusDetail: StateFlow<String> = _lastStatusDetail.asStateFlow()

    fun isConnected(): Boolean = _status.value == BridgeConnectionStatus.CONNECTED

    fun connect(
        wsUrl: String,
        callerName: String,
        phoneNumber: String,
        greeting: String,
        config: AssistantConfig? = null,
    ) {
        val cleanUrl = wsUrl.trim()
        if (cleanUrl.isBlank()) {
            _status.value = BridgeConnectionStatus.DISCONNECTED
            _lastStatusDetail.value = "Set a ws:// or wss:// VoIP / LiveKit bridge URL in API Control"
            return
        }
        disconnect()
        val normalizedUrl = when {
            cleanUrl.startsWith("https://") -> cleanUrl.replaceFirst("https://", "wss://")
            cleanUrl.startsWith("http://") -> cleanUrl.replaceFirst("http://", "ws://")
            else -> cleanUrl
        }
        _status.value = BridgeConnectionStatus.CONNECTING
        val request = runCatching { Request.Builder().url(normalizedUrl).build() }.getOrElse { err ->
            _status.value = BridgeConnectionStatus.ERROR
            _lastStatusDetail.value = err.message ?: "Invalid bridge URL"
            return
        }

        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _status.value = BridgeConnectionStatus.CONNECTED
                    _lastStatusDetail.value = "Live bridge connected ($normalizedUrl)"
                    Log.i(TAG, "[VOIP_BRIDGE_OPEN] url=$normalizedUrl")
                    val json = JSONObject().apply {
                        put("type", "SESSION_START")
                        put("callerName", callerName)
                        put("phoneNumber", phoneNumber)
                        put("greeting", greeting)
                        if (config != null) {
                            put("geminiKeys", JSONArray(config.activeGeminiKeys()))
                            put("groqApiKey", config.groqApiKey.trim())
                            put("deepgramApiKey", config.deepgramApiKey.trim())
                            put("livekitUrl", config.livekitUrl.trim())
                            put("livekitApiKey", config.livekitApiKey.trim())
                            put("livekitApiSecret", config.livekitApiSecret.trim())
                            put("kokoroTtsUrl", config.kokoroTtsUrl.trim())
                            put("geminiVoiceName", config.geminiVoiceName.trim())
                        }
                    }
                    webSocket.send(json.toString())
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingFrame(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val reason = t.message ?: "Connection failed"
                    _status.value = BridgeConnectionStatus.ERROR
                    _lastStatusDetail.value = reason
                    Log.w(TAG, "[VOIP_BRIDGE_ERR] $reason")
                    onConnectionFailure?.invoke(reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _status.value = BridgeConnectionStatus.DISCONNECTED
                    _lastStatusDetail.value = reason.ifBlank { "Closed ($code)" }
                }
            },
        )
    }

    fun sendWhisper(instruction: String) {
        sendControlEvent("WHISPER", mapOf("instruction" to instruction.trim()))
    }

    fun sendHandoverMode(mode: String) {
        sendControlEvent("HANDOVER", mapOf("mode" to mode))
    }

    fun testConnection(wsUrl: String) {
        connect(
            wsUrl = wsUrl,
            callerName = "Connection Probe",
            phoneNumber = "0000",
            greeting = "Health check",
        )
    }

    fun disconnect() {
        runCatching { webSocket?.close(1000, "Session ended") }
        webSocket = null
        _status.value = BridgeConnectionStatus.DISCONNECTED
    }

    private fun sendControlEvent(type: String, payload: Map<String, String>) {
        val ws = webSocket ?: return
        val json = JSONObject().apply {
            put("type", type)
            payload.forEach { (k, v) -> put(k, v) }
        }
        ws.send(json.toString())
    }

    private fun handleIncomingFrame(raw: String) {
        runCatching {
            val json = JSONObject(raw)
            when (json.optString("type").uppercase()) {
                "TRANSCRIPT", "CALLER_SPEECH" -> {
                    val speaker = when (json.optString("speaker").uppercase()) {
                        "AI" -> TranscriptSpeaker.AI
                        "SYSTEM" -> TranscriptSpeaker.SYSTEM
                        else -> TranscriptSpeaker.CALLER
                    }
                    val text = json.optString("text").trim()
                    if (text.isNotEmpty()) {
                        CallOverlayStateHolder.appendTranscript(speaker, text)
                        onRemoteTurn?.invoke(speaker, text)
                    }
                }

                "AI_SPEAK" -> {
                    val text = json.optString("text").trim()
                    if (text.isNotEmpty()) {
                        CallOverlayStateHolder.appendTranscript(TranscriptSpeaker.AI, text)
                        onRemoteTurn?.invoke(TranscriptSpeaker.AI, text)
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "CallAssistantBridge"
    }
}
