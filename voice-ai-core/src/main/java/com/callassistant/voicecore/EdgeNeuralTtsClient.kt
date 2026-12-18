package com.callassistant.voicecore

import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/**
 * Pure OkHttp WebSocket client for Microsoft Edge Neural TTS (`audio-24khz-48kbitrate-mono-mp3`).
 * Zero API key needed; synthesizes natural human Indian English & Hinglish speech.
 */
class EdgeNeuralTtsClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 2, TimeUnit.MINUTES))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build(),
) {
    /**
     * Synthesizes [text] into MP3 bytes using [hi-IN-SwaraNeural] for Hinglish/Hindi or
     * [en-IN-NeerjaExpressiveNeural] for pure English. Retries once on 403 clock-skew.
     */
    @Volatile
    var lastError: String? = null
        private set

    fun prewarmConnection() {
        runCatching {
            val req = Request.Builder()
                .url("https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1")
                .get()
                .build()
            httpClient.newCall(req).execute().close()
        }
    }

    fun synthesizeMp3(
        text: String,
        rate: String = "+4%",
        pitch: String = "+0Hz",
        timeoutMs: Long = 6000L,
    ): ByteArray? {
        lastError = null
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val (voice, lang) = pickIndianVoice(clean)

        val first = attemptStream(clean, voice, lang, rate, pitch, timeoutMs)
        if (first.audioBytes != null && first.audioBytes.isNotEmpty()) {
            return first.audioBytes
        }
        if (first.skewDeltaSeconds != null) {
            EdgeSecMsGec.adjustClockSkewSeconds(first.skewDeltaSeconds)
            val second = attemptStream(clean, voice, lang, rate, pitch, timeoutMs)
            if (second.audioBytes != null && second.audioBytes.isNotEmpty()) {
                return second.audioBytes
            }
        }
        return null
    }

    internal fun pickIndianVoice(text: String): Pair<String, String> {
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return "hi-IN-SwaraNeural" to "hi-IN"

        val words = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
        val hinglishHits = words.count { it in HINGLISH_MARKERS }
        return if (hinglishHits >= 1) {
            "hi-IN-SwaraNeural" to "hi-IN"
        } else {
            "en-IN-NeerjaExpressiveNeural" to "en-IN"
        }
    }

    private data class AttemptResult(
        val audioBytes: ByteArray?,
        val skewDeltaSeconds: Double?,
    )

    private fun attemptStream(
        text: String,
        voice: String,
        lang: String,
        rate: String,
        pitch: String,
        timeoutMs: Long,
    ): AttemptResult {
        val connId = UUID.randomUUID().toString().replace("-", "")
        val secMsGec = EdgeSecMsGec.generateSecMsGecV2()
        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=${EdgeSecMsGec.TRUSTED_CLIENT_TOKEN}" +
            "&ConnectionId=$connId" +
            "&Sec-MS-GEC=$secMsGec" +
            "&Sec-MS-GEC-Version=${EdgeSecMsGec.SEC_MS_GEC_VERSION}"

        val req = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/${EdgeSecMsGec.CHROMIUM_MAJOR_VERSION}.0.0.0 Safari/537.36 " +
                    "Edg/${EdgeSecMsGec.CHROMIUM_MAJOR_VERSION}.0.0.0",
            )
            .header("Cookie", "muid=${EdgeSecMsGec.generateMuid()};")
            .build()

        val latch = CountDownLatch(1)
        val audioOut = ByteArrayOutputStream(32 * 1024)
        var skewDelta: Double? = null
        var failed = false

        val ws = httpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val ts = edgeDateHeader()
                    val speechConfig =
                        "X-Timestamp:$ts\r\n" +
                            "Content-Type:application/json; charset=utf-8\r\n" +
                            "Path:speech.config\r\n\r\n" +
                            """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}""" +
                            "\r\n"
                    val reqId = UUID.randomUUID().toString().replace("-", "")
                    val escaped = escapeXml(text)
                    val ssml =
                        "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$lang'>" +
                            "<voice name='$voice'><prosody pitch='$pitch' rate='$rate' volume='+0%'>$escaped</prosody></voice></speak>"
                    val ssmlMsg =
                        "X-RequestId:$reqId\r\n" +
                            "Content-Type:application/ssml+xml\r\n" +
                            "X-Timestamp:$ts\r\n" +
                            "Path:ssml\r\n\r\n$ssml"
                    webSocket.send(speechConfig)
                    webSocket.send(ssmlMsg)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text.contains("Path:turn.end")) {
                        webSocket.close(1000, "done")
                        latch.countDown()
                    }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val raw = bytes.toByteArray()
                    if (raw.size < 2) return
                    val headerLen = ((raw[0].toInt() and 0xFF) shl 8) or (raw[1].toInt() and 0xFF)
                    val bodyStart = 2 + headerLen
                    if (bodyStart >= raw.size) return
                    val header = String(raw, 2, headerLen, Charsets.UTF_8)
                    if (header.contains("Path:audio") && header.contains("Content-Type:audio/mpeg")) {
                        synchronized(audioOut) {
                            audioOut.write(raw, bodyStart, raw.size - bodyStart)
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    failed = true
                    lastError = "code=${response?.code} err=${t.javaClass.simpleName}:${t.message}"
                    val dateHdr = response?.header("Date")
                    if (response?.code == 403 && !dateHdr.isNullOrBlank()) {
                        parseRfc1123EpochSeconds(dateHdr)?.let { serverSec ->
                            val localSec = System.currentTimeMillis() / 1000.0 + EdgeSecMsGec.clockSkewSeconds
                            skewDelta = serverSec - localSec
                        }
                    }
                    latch.countDown()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    latch.countDown()
                }
            },
        )

        val completed = latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        if (!completed) {
            lastError = "timeout_${timeoutMs}ms"
            ws.cancel()
        }
        val bytes = synchronized(audioOut) { audioOut.toByteArray() }
        if (bytes.isEmpty() && lastError == null) {
            lastError = "empty_audio_failed=$failed"
        }
        return AttemptResult(
            audioBytes = if (!failed && bytes.isNotEmpty()) bytes else if (bytes.size > 1024) bytes else null,
            skewDeltaSeconds = skewDelta,
        )
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun edgeDateHeader(): String {
        val fmt = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun parseRfc1123EpochSeconds(dateStr: String): Double? = runCatching {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("GMT")
        fmt.parse(dateStr)?.time?.div(1000.0)
    }.getOrNull()

    companion object {
        private val HINGLISH_MARKERS = setOf(
            "namaste", "haan", "ji", "abhi", "main", "unki", "bol", "rahi", "raha",
            "hoon", "hain", "bataiye", "kya", "kaam", "tha", "aap", "nahi", "kar",
            "baat", "bhai", "boss", "thode", "theek", "chahiye", "kab", "kyu", "kaise",
            "zaroori", "samajh", "sun", "baad", "mein", "karna", "paaya", "hoga",
            "maaf", "kijiye", "dijiye", "zaroor", "bilkul", "dhanyawad", "sandesh",
            "shubh", "naam", "silsile", "bata", "unhe", "sakoon", "taaki", "aapka",
            "aapki", "jaan", "sakti", "karni", "hogi", "liye", "baare", "kripya", "yaad",
        )
    }
}
