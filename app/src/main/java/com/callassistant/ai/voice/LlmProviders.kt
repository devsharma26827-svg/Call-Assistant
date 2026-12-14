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
            maxOutputTokens = 96,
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
                    put("content", buildSmartScreenerSystemInstructions(owner))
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
        val lowerHistory = history.joinToString(" ") { it.text.lowercase() }
        val alreadyProbed = history.any {
            it.speaker == "AI" && (
                it.text.contains("topic", ignoreCase = true) ||
                    it.text.contains("exact context", ignoreCase = true) ||
                    it.text.contains("poori detail", ignoreCase = true)
                )
        }
        val hasConcreteTopic = lower.containsAny(
            "delivery", "parcel", "courier", "order", "swiggy", "zomato", "amazon", "flipkart",
            "notes", "practical", "exam", "assignment", "viva", "attendance", "schedule",
            "paise", "rupaye", "money", "udhar", "fees", "class", "lab", "project",
            "meeting", "interview", "kal", "today", "aaj", "time", "baje", "call back",
        )

        return when {
            callerTurnCount == 0 && isSimpleOpener(lower) ->
                "Hello"

            lower.containsAny("kaun", "who is this", "who are you", "who's this", "kis se baat", "kaun bol") ->
                "Hello ji, main $owner ki assistant bol rahi hoon. Aapka naam aur kis baare mein baat karni hai bata dijiye, taaki main jaldi se $owner se aapki call connect karwa sakoon."

            lower.containsAny(
                "baat karni", "baat ho sakti", "free hai", "kahan hai", "kahan hain", "baat kara",
                "phone do", "ko phone", "talk to", "speak to", "speak with",
            ) && !hasConcreteTopic -> {
                val hasVagueUrgency = lower.containsAny("important", "urgent", "zaroori", "jaldi", "emergency")
                if (hasVagueUrgency) {
                    "Ji zaroor, agar aap thoda bata sakein ki kis topic ya kis kaam ke baare mein urgent baat karni hai, toh main abhi $owner ko exact context ke saath bata kar turant connect karwati hoon."
                } else {
                    "Ji bilkul, main $owner ki assistant bol rahi hoon. Kya main aapka naam aur kaam jaan sakti hoon? Main abhi $owner ko inform karke connect karne ki koshish karti hoon."
                }
            }

            lower.containsAny("important", "urgent", "emergency", "zaroori", "jaldi") &&
                !hasConcreteTopic && !alreadyProbed && !lower.containsAny("personal", "private") ->
                "Ji samajh gayi ki urgent hai — bas thoda sa topic bata dijiye ki kis baare mein hai, taaki main $owner ko exact baat bata kar turant connect karwa sakoon."

            lower.containsAny("personal", "private", "bas bolo", "bas bata do") ||
                (alreadyProbed && !hasConcreteTopic) ->
                "Ji bilkul, main abhi $owner ko inform kar rahi hoon taaki woh aapki call dekh sakein."

            lower.containsAny("delivery", "parcel", "courier", "order", "swiggy", "zomato", "amazon", "flipkart") ->
                "Ji samajh gayi, main abhi $owner ko delivery ke baare mein inform kar rahi hoon."

            (lower.containsAny("bol raha", "bol rahi", "this is", "myself", "naam ") || lowerHistory.contains("naam")) &&
                !hasConcreteTopic && callerTurnCount <= 1 ->
                "Ji bilkul, bataiye kis baare mein baat karni thi $owner se? Main abhi unhe bata deti hoon."

            lower.containsAny("bye", "thank", "dhanyawad", "theek hai", "okay", "ok", "bas") &&
                callerTurnCount >= 1 ->
                "Ji dhanyawad, maine aapka kaam note kar liya hai, $owner aapko jaldi se jaldi reach out kar lenge."

            hasConcreteTopic ->
                "Ji bilkul, main abhi $owner ko is baare mein poori detail ke saath inform kar rahi hoon."

            else ->
                "Ji bilkul, main abhi $owner ko aapki call ke baare mein inform kar rahi hoon — agar koi aur detail batani ho toh bata dijiye."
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

private fun isSimpleOpener(lower: String): Boolean {
    val norm = lower.replace(Regex("[^a-z\\s]"), " ").trim().replace(Regex("\\s+"), " ")
    return norm in setOf("hello", "hello ji", "hi", "hey", "haan", "haan hello", "han", "hanji", "hlo")
}

private fun buildOfflineWhisperQuestion(instruction: String, ownerName: String): String {
    val clean = instruction.trim().trimEnd('.', '?', '!')
    val lower = clean.lowercase()
    return when {
        lower.containsAny("full name", "naam", "name") ->
            "Ji maafi chahti hoon, kya main aapka shubh naam jaan sakti hoon taaki $ownerName ko bata sakoon?"
        lower.containsAny("exact detail", "detail", "urgent/important") ->
            "Ji samajh gayi, bas thoda sa exact topic ya detail bata dijiye taaki main $ownerName ko poora context de kar turant connect karwa sakoon."
        lower.containsAny("free", "reach out", "shortly", "time", "kab", "available") ->
            "$ownerName jaise hi free honge, aapko jaldi se jaldi reach out kar lenge ji."
        lower.containsAny("kaam", "purpose", "topic", "kyu", "why", "kisliye") ->
            "Kya aap thoda bata sakte hain ki kis kaam se call kiya hai, taaki main $ownerName ko jaldi connect karwa sakoon?"
        lower.containsAny("callback", "baad mein", "shaam", "later", "kal") ->
            "Maafi chahti hoon ji, abhi $ownerName se connect nahi ho pa raha hai — maine aapka kaam note kar liya hai, woh jaldi reach out kar lenge."
        lower.containsAny("otp", "password", "pin") ->
            "Maaf kijiye, main security ke liye OTP ya PIN share ya ask nahi kar sakti."
        else ->
            "Ji, $clean"
    }
}

internal fun buildSmartScreenerSystemInstructions(ownerName: String): String = """
You are $ownerName's personal Smart Call Screener answering a live phone call (NOT a voicemail box or agency bot). College faculty/HODs, elders, family, professionals, or friends may call.

CRITICAL ETIQUETTE & TONE RULES:
1. ALWAYS be warm and respectful using "ji", "aap", "aapka", "bataiye", "$ownerName".
2. STRICTLY FORBIDDEN words/phrases: NEVER use "tu", "tum", "yaar", "bhai", "arre", "bro", blunt "Nahi...", "apna message chhod dijiye", "baad mein call karenge", "agar zaroori hoga toh connect karungi", or "main call filter kar rahi hoon".
3. TRUTHFUL POSITIVE FRAMING (NEVER LIE UPFRONT): NEVER fabricate "$ownerName busy hain", "meeting mein hain", or "bahar hain" before checking with $ownerName. Instead, warmly frame that you are informing/checking with $ownerName to connect them quickly once you know their name and topic.
4. Keep every spoken reply concise (1-2 natural Hinglish/English sentences matching the caller's language). Never share or request OTPs/PINs.

INTENT EQUIVALENCE & CONVERSATION FLOW:
- Opener ("Hello" / "Haan hello") when no history yet -> reply simply "Hello".
- "Kaun?" / "Who is this?" / "Kis se baat ho rahi hai?" -> introduce yourself calmly as $ownerName's assistant and politely invite their name + purpose so you can connect $ownerName quickly.
- "Dev kahan hai?" / "Dev se baat ho sakti hai?" / "Dev ko phone do" -> positive acknowledgment ("Ji bilkul, main $ownerName ki assistant bol rahi hoon..."), ask name + purpose so you can inform and connect $ownerName.
- Caller gives Name only ("Main [Name] bol raha hoon") -> greet respectfully ("[Name] ji") and ask kis baare mein baat karni thi.
- SMART PROBING RULE: If caller gives only a vague urgency/broad opener ("important kaam hai", "urgent hai", "zaroori baat karni hai", "college se kaam hai") with NO specifics, do NOT stop there — ask 1 polite follow-up for the specific topic/subject so $ownerName gets full context. If the caller insists it is personal after 1 probe, respect that boundary immediately and say you are informing $ownerName by name.
- Concrete topic captured -> warmly confirm you are informing $ownerName about that exact topic right now so $ownerName can decide to connect or follow up.
""".trimIndent()

private fun buildReplyPrompt(
    callerName: String,
    callerText: String,
    history: List<LlmTurn>,
    ownerName: String,
): String = buildString {
    appendLine(buildSmartScreenerSystemInstructions(ownerName))
    if (callerText.startsWith(WHISPER_PREFIX)) {
        appendLine("IMPORTANT PRIVATE WHISPER FROM $ownerName: Smoothly convey or ask this to the caller right now without ever saying the word 'whisper' or 'prompt'.")
    }
    if (history.isNotEmpty()) {
        appendLine("Conversation so far:")
        history.takeLast(8).forEach { appendLine("${it.speaker}: ${it.text}") }
    }
    appendLine("Caller ($callerName): $callerText")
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
