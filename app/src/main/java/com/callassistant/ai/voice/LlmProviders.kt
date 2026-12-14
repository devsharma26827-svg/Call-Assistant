package com.callassistant.ai.voice

import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.voicecore.MultiKeyGeminiClient
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class LlmTurn(
    val speaker: String,
    val text: String,
)

interface LlmProviderClient {
    val name: String
    fun isConfigured(config: AssistantConfig): Boolean
    fun generateReply(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): String?

    fun summarizeCall(
        callerName: String,
        durationSeconds: Long,
        transcript: List<String>,
        config: AssistantConfig,
    ): Pair<String, List<String>>?
}

/**
 * Adapter bridging `:voice-ai-core`'s MultiKeyGeminiClient (3-key automatic 429 rotation)
 * into LlmRouter.
 */
class GeminiLlmClient(
    private val multiKeyClient: MultiKeyGeminiClient = MultiKeyGeminiClient(),
) : LlmProviderClient {
    override val name: String
        get() = multiKeyClient.rotator.currentSnapshot().activeSlotNumber?.let { "Gemini (Key #$it)" } ?: "Gemini"

    override fun isConfigured(config: AssistantConfig): Boolean = config.hasAnyGeminiKey()

    override fun generateReply(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): String? {
        val keys = config.activeGeminiKeys()
        if (keys.isEmpty()) return null
        val prompt = buildReplyPrompt(callerName, callerText, history, config.normalizedOwnerName())
        val result = multiKeyClient.generateContent(
            apiKeys = keys,
            prompt = prompt,
            temperature = 0.35,
            maxOutputTokens = 72,
        )
        return result.text
    }

    override fun summarizeCall(
        callerName: String,
        durationSeconds: Long,
        transcript: List<String>,
        config: AssistantConfig,
    ): Pair<String, List<String>>? {
        val keys = config.activeGeminiKeys()
        if (keys.isEmpty() || transcript.isEmpty()) return null
        val prompt = buildSummaryPrompt(callerName, durationSeconds, transcript)
        val result = multiKeyClient.generateContent(
            apiKeys = keys,
            prompt = prompt,
            temperature = 0.2,
            maxOutputTokens = 180,
        )
        val text = result.text ?: return null
        return parseSummaryText(text)
    }
}

/**
 * Groq OpenAI-compatible REST client with automatic model selection across active free-tier models
 * (qwen/qwen3.8-27b, openai/gpt-oss-20b, llama-3.1-8b-instant) for low-latency failover turns.
 */
class GroqLlmClient(
    private val timeoutMs: Int = 7000,
) : LlmProviderClient {
    override val name: String = "Groq"

    override fun isConfigured(config: AssistantConfig): Boolean = config.groqApiKey.isNotBlank()

    override fun generateReply(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): String? {
        val apiKey = config.groqApiKey.trim()
        if (apiKey.isEmpty()) return null
        val messages = JSONArray().apply {
            put(
                JSONObject().apply {
                    val owner = config.normalizedOwnerName()
                    put("role", "system")
                    put(
                        "content",
                        "You are a very polite, respectful, warm call assistant answering calls on behalf of $owner (college faculty, elders, or friends may call — ALWAYS speak with utmost respect using 'ji' and 'aap', NEVER say 'Arre', 'tu/tum', 'yaar', or blunt 'Nahi'). " +
                            "No pre-greeting was played at pickup: " +
                            "(1) If caller just says 'Hello'/'Hi'/'Haan' first, reply simply and politely 'Hello, haan ji?' (3-4 words). " +
                            "(2) If caller asks 'Kaun?' / 'Who is this?', say 'Namaste ji, main $owner ki assistant bol rahi hoon — batayein kya kaam hai?' " +
                            "(3) If caller asks to talk to $owner without stating why, politely say '$owner abhi thode busy hain ji — aap batayenge kya kaam hai? Main unhe pooch kar batati hoon.' " +
                            "(4) Once caller shares the reason/message, say warmly: 'Theek hai ji, main $owner ko bata deti hoon. Agar woh free honge toh aapka call pick kar lenge, warna main unhe aapka message de dungi.' " +
                            "Keep every reply to 1-2 short natural sentences, matching caller's Hinglish/English language, never asking OTPs.",
                    )
                },
            )
            history.takeLast(6).forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", if (turn.speaker == "AI") "assistant" else "user")
                        put("content", turn.text)
                    },
                )
            }
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", "Caller ($callerName): $callerText")
                },
            )
        }
        return completeWithModelFallback(
            apiKey = apiKey,
            messages = messages,
            temperature = 0.4,
            maxTokens = 250,
        )
    }

    override fun summarizeCall(
        callerName: String,
        durationSeconds: Long,
        transcript: List<String>,
        config: AssistantConfig,
    ): Pair<String, List<String>>? {
        val apiKey = config.groqApiKey.trim()
        if (apiKey.isEmpty() || transcript.isEmpty()) return null
        val messages = JSONArray().put(
            JSONObject().apply {
                put("role", "user")
                put("content", buildSummaryPrompt(callerName, durationSeconds, transcript))
            },
        )
        val text = completeWithModelFallback(
            apiKey = apiKey,
            messages = messages,
            temperature = 0.2,
            maxTokens = 320,
        ) ?: return null
        return parseSummaryText(text)
    }

    private fun completeWithModelFallback(
        apiKey: String,
        messages: JSONArray,
        temperature: Double,
        maxTokens: Int,
    ): String? {
        for (model in GROQ_MODEL_CANDIDATES) {
            val body = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("temperature", temperature)
                put("max_tokens", maxTokens)
                if (model.startsWith("openai/gpt-oss")) {
                    put("reasoning_effort", "low")
                }
            }
            val raw = postJson(
                urlString = "https://api.groq.com/openai/v1/chat/completions",
                body = body.toString(),
                headers = mapOf(
                    "Authorization" to "Bearer $apiKey",
                    "User-Agent" to "CallAssistant-Android/1.0",
                ),
                timeoutMs = timeoutMs,
            ) ?: continue
            val content = runCatching {
                val json = JSONObject(raw)
                json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.let(::stripReasoningTags)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }.getOrNull()
            if (!content.isNullOrBlank()) return content
        }
        return null
    }

    private fun stripReasoningTags(text: String): String =
        text.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "").trim()

    companion object {
        private val GROQ_MODEL_CANDIDATES = listOf(
            "openai/gpt-oss-20b",
            "qwen/qwen3.8-27b",
        )
    }
}

/**
 * Deterministic on-device fallback responder so Phase 3 always works smoothly even
 * with zero internet or no API keys configured.
 */
class OfflineFallbackResponder : LlmProviderClient {
    override val name: String = "Offline Assistant"

    override fun isConfigured(config: AssistantConfig): Boolean = true

    override fun generateReply(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): String {
        val lower = callerText.lowercase()
        val owner = config.normalizedOwnerName()
        if (callerText.startsWith(WHISPER_PREFIX)) {
            val instruction = callerText.removePrefix(WHISPER_PREFIX).trim()
            return buildOfflineWhisperQuestion(instruction, owner)
        }
        val callerTurnCount = history.count { it.speaker == "Caller" }
        return when {
            lower.containsAny("delivery", "parcel", "courier", "order", "swiggy", "zomato", "amazon", "flipkart") ->
                "Ji samajh gayi, aap delivery ke baare mein call kar rahe hain. Gate par rakh dijiye ya details bata dein, main $owner ko turant note de dungi."

            lower.containsAny("urgent", "emergency", "zaroori", "jaldi", "important", "abhi baat") ->
                "Samajh gayi yeh urgent hai! Main $owner ko abhi screen par alert de rahi hoon taaki woh turant call le sakein."

            lower.containsAny("meeting", "office", "client", "project", "interview", "kal") ->
                "Bilkul, $owner abhi thode busy hain. Aap timing aur kaam bata dein taaki main unko exact message de sakoon."

            lower.containsAny("kaun", "who is this", "who are you", "who's this", "kis se baat", "kaun bol") ->
                "Namaste ji, main $owner ki assistant bol rahi hoon — batayein aapko kya kaam hai?"

            lower.trim().replace(Regex("[^a-z ]"), "") in setOf("hello", "hi", "hey", "haan", "han", "hanji", "hlo") && callerTurnCount <= 1 ->
                "Hello, haan ji?"

            lower.containsAny("hello", "hi", "hey") && callerTurnCount == 0 && lower.length <= 18 ->
                "Hello, haan ji?"

            lower.containsAny("baat karni", "baat ho sakti", "free hai", "kahan hai", "kahan hain", "baat kara") &&
                !lower.containsAny("urgent", "delivery", "meeting", "college", "class", "exam", "project", "assignment", "message", "regarding", "liye") ->
                "Ji, $owner abhi thode busy hain — kya aap batayenge kya kaam tha? Main unhe pooch kar batati hoon."

            lower.containsAny("bye", "thank", "dhanyawad", "theek hai", "okay", "ok", "bas") ->
                "Dhanyawad ji! Main $owner ko aapka message zaroor de dungi."

            else ->
                "Theek hai ji, main $owner ko bata deti hoon. Agar woh free honge toh aapka call pick kar lenge, warna main unhe aapka message zaroor de dungi."
        }
    }

    override fun summarizeCall(
        callerName: String,
        durationSeconds: Long,
        transcript: List<String>,
        config: AssistantConfig,
    ): Pair<String, List<String>> {
        val callerLines = transcript
            .filter { it.startsWith("Caller:", ignoreCase = true) }
            .map { it.substringAfter(":").trim() }
            .filter { it.isNotBlank() }

        val highlights = mutableListOf<String>()
        val combined = callerLines.joinToString(" ").lowercase()
        if (combined.containsAny("urgent", "zaroori", "emergency", "jaldi")) highlights += "Urgent / priority callback"
        if (combined.containsAny("delivery", "parcel", "order", "courier", "swiggy", "zomato")) highlights += "Delivery / order update"
        if (combined.containsAny("meeting", "office", "project", "client", "schedule")) highlights += "Work / schedule topic"
        if (callerLines.isNotEmpty()) {
            highlights += "Caller spoke ${callerLines.size} turn(s)"
        }
        highlights += "Call duration: ${durationSeconds}s"

        val concise = when {
            callerLines.isEmpty() ->
                "$callerName se auto-picked call (${durationSeconds}s) — caller ne voice message record nahi karwaya."
            callerLines.size == 1 ->
                "$callerName (${durationSeconds}s): ${callerLines.first().take(160)}"
            else ->
                "$callerName (${durationSeconds}s): ${callerLines.joinToString(" | ").take(200)}"
        }
        return concise to highlights.distinct()
    }
}

private fun buildOfflineWhisperQuestion(instruction: String, ownerName: String): String {
    val clean = instruction.trim().trimEnd('.', '?', '!')
    val lower = clean.lowercase()
    return when {
        lower.containsAny("free", "time", "kab", "available") ->
            "Ek sawaal poochna tha — $ownerName se baat karne ke liye aap kis time free honge?"
        lower.containsAny("kaam", "purpose", "kyu", "why", "kisliye") ->
            "Kya aap thoda bata sakte hain ki kis kaam se call kiya hai, taaki main $ownerName ko bata sakoon?"
        lower.containsAny("callback", "baad mein", "shaam", "later", "kal") ->
            "$ownerName abhi busy hain — kya aapko thodi der baad call back karwayein?"
        lower.containsAny("otp", "password", "pin") ->
            "Maaf kijiye, main security ke liye OTP ya PIN share ya ask nahi kar sakti."
        else ->
            "Ek chhota update lena tha — $clean, kya aap $ownerName ke liye bata sakte hain?"
    }
}

private fun buildReplyPrompt(
    callerName: String,
    callerText: String,
    history: List<LlmTurn>,
    ownerName: String,
): String = buildString {
    appendLine("You are a very polite, respectful, warm executive call assistant managing a phone call on behalf of $ownerName (college professors/faculty, elders, family, or colleagues may call).")
    appendLine("Tone rules (CRITICAL): ALWAYS speak respectfully using 'ji' and 'aap'. NEVER be blunt or casual — NEVER start with flat 'Nahi...' and NEVER use 'Arre', 'yaar', 'tu', 'tum', or 'bro'.")
    appendLine("Conversation flow:")
    appendLine("1. No automatic intro was spoken at pickup. If history is empty and caller only says Hello/Hi/Haan, reply very briefly and politely: 'Hello, haan ji?' (3-4 words).")
    appendLine("2. If caller asks 'Kaun?' / 'Who is this?' / 'Kaun baat kar raha hai?', reply politely: 'Namaste ji, main $ownerName ki assistant bol rahi hoon — batayein aapko kya kaam hai?'")
    appendLine("3. If caller asks to speak with $ownerName without explaining why yet, reply politely: 'Ji, $ownerName abhi thode busy hain — kya aap batayenge kya kaam tha? Main unhe pooch kar batati hoon.'")
    appendLine("4. Once caller shares their work or message, reply warmly: 'Theek hai ji, main $ownerName ko bata deti hoon. Agar woh free honge toh aapka call pick kar lenge, warna main unhe aapka message zaroor de dungi.'")
    appendLine("Keep responses concise (1-2 short natural sentences), match caller's Hinglish/English language, and never say 'woh' without respect or reveal private details.")
    if (callerText.startsWith(WHISPER_PREFIX)) {
        appendLine("IMPORTANT: The phone owner typed a private live Whisper instruction for you. Smoothly ask or convey this to the caller without saying the word 'whisper'.")
    }
    if (history.isNotEmpty()) {
        appendLine("Conversation so far:")
        history.takeLast(6).forEach { appendLine("${it.speaker}: ${it.text}") }
    }
    appendLine("Input ($callerName): $callerText")
    append("AI:")
}

const val WHISPER_PREFIX = "[WHISPER_FROM_OWNER]"

private fun buildSummaryPrompt(
    callerName: String,
    durationSeconds: Long,
    transcript: List<String>,
): String = buildString {
    appendLine("Summarize this phone call in concise Hinglish/English in 1-2 crisp sentences, followed by up to 3 bullet highlights starting with '- '.")
    appendLine("Caller: $callerName | Duration: ${durationSeconds}s")
    appendLine("Transcript:")
    transcript.forEach { appendLine(it) }
}

private fun parseSummaryText(raw: String): Pair<String, List<String>> {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
    val bullets = lines.filter { it.startsWith("-") || it.startsWith("*") }
        .map { it.trimStart('-', '*', ' ').trim() }
        .filter { it.isNotBlank() }
    val summaryLines = lines.filterNot { it.startsWith("-") || it.startsWith("*") }
    val concise = summaryLines.joinToString(" ").ifBlank { raw.take(180) }
    return concise to bullets.take(4)
}

private fun String.containsAny(vararg keywords: String): Boolean = keywords.any { contains(it) }

private val sharedLlmOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 3, TimeUnit.MINUTES))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()
}

private val LLM_JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

private fun postJson(
    urlString: String,
    body: String,
    headers: Map<String, String>,
    timeoutMs: Int,
): String? {
    return runCatching {
        val client = if (timeoutMs == 7000) {
            sharedLlmOkHttpClient
        } else {
            sharedLlmOkHttpClient.newBuilder()
                .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .build()
        }
        val builder = Request.Builder()
            .url(urlString)
            .addHeader("User-Agent", "CallAssistant-Android/1.0")
            .post(body.toRequestBody(LLM_JSON_MEDIA_TYPE))
        headers.forEach { (k, v) -> builder.addHeader(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
        }
    }.getOrNull()
}
