package com.callassistant.ai.voice

import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.voicecore.MultiKeyGeminiClient
import com.callassistant.voicecore.StreamingClauseAccumulator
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
    fun prewarm(config: AssistantConfig) {}
    fun generateReply(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): String?

    fun generateReplyStreaming(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
        onClauseReady: (String) -> Unit,
    ): String? {
        val full = generateReply(callerName, callerText, history, config) ?: return null
        onClauseReady(full)
        return full
    }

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

    override fun prewarm(config: AssistantConfig) {
        val keys = config.activeGeminiKeys()
        if (keys.isNotEmpty()) {
            multiKeyClient.prewarmConnection(keys)
        }
    }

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
            maxOutputTokens = 115,
        )
        return result.text
    }

    override fun generateReplyStreaming(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
        onClauseReady: (String) -> Unit,
    ): String? {
        val keys = config.activeGeminiKeys()
        if (keys.isEmpty()) return null
        val prompt = buildReplyPrompt(callerName, callerText, history, config.normalizedOwnerName())
        val accumulator = StreamingClauseAccumulator(
            minSentenceChars = 56,
            minCommaBreakChars = Int.MAX_VALUE,
            onClauseReady = onClauseReady,
        )
        val result = multiKeyClient.generateContentStream(
            apiKeys = keys,
            prompt = prompt,
            temperature = 0.35,
            maxOutputTokens = 115,
            onTokenDelta = { delta -> accumulator.appendDelta(delta) },
        )
        val flushed = accumulator.flushRemaining()
        return flushed.ifBlank { result.text }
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

    override fun prewarm(config: AssistantConfig) {
        val apiKey = config.groqApiKey.trim()
        if (apiKey.isEmpty()) return
        runCatching {
            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            sharedLlmOkHttpClient.newCall(req).execute().close()
        }
    }

    override fun generateReply(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): String? {
        val apiKey = config.groqApiKey.trim()
        if (apiKey.isEmpty()) return null
        val messages = buildMessages(callerName, callerText, history, config)
        return completeWithModelFallback(
            apiKey = apiKey,
            messages = messages,
            temperature = 0.4,
            maxTokens = 200,
        )
    }

    override fun generateReplyStreaming(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
        onClauseReady: (String) -> Unit,
    ): String? {
        val apiKey = config.groqApiKey.trim()
        if (apiKey.isEmpty()) return null
        val messages = buildMessages(callerName, callerText, history, config)
        for (model in GROQ_FAST_STREAM_CANDIDATES) {
            val streamed = streamModelOnce(
                apiKey = apiKey,
                model = model,
                messages = messages,
                temperature = 0.35,
                maxTokens = 140,
                onClauseReady = onClauseReady,
            )
            if (!streamed.isNullOrBlank()) return streamed
        }
        return null
    }

    private fun buildMessages(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): JSONArray = JSONArray().apply {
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
                val hint = callerContextHint(callerName)
                put("role", "user")
                put("content", "Caller ($callerName | $hint): $callerText")
            },
        )
    }

    private fun streamModelOnce(
        apiKey: String,
        model: String,
        messages: JSONArray,
        temperature: Double,
        maxTokens: Int,
        onClauseReady: (String) -> Unit,
    ): String? {
        val body = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            put("stream", true)
            if (model.startsWith("openai/gpt-oss")) {
                put("reasoning_effort", "low")
            }
        }
        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("User-Agent", "CallAssistant-Android/1.0")
            .post(body.toString().toRequestBody(LLM_JSON_MEDIA_TYPE))
            .build()

        var emittedAny = false
        val accumulator = StreamingClauseAccumulator(
            minSentenceChars = 56,
            minCommaBreakChars = Int.MAX_VALUE,
            onClauseReady = {
                emittedAny = true
                onClauseReady(it)
            },
        )
        return runCatching {
            sharedLlmOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val reader = resp.body?.charStream()?.buffered() ?: return@use null
                var inThink = false
                reader.useLines { lines ->
                    for (line in lines) {
                        if (!line.startsWith("data:")) continue
                        val raw = line.removePrefix("data:").trim()
                        if (raw.isEmpty() || raw == "[DONE]") break
                        val json = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                        val deltaObj = json.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("delta")
                            ?: continue
                        val delta = deltaObj.optString("content")
                        if (delta.isEmpty()) continue
                        if (delta.contains("<think>", ignoreCase = true)) {
                            inThink = true
                        }
                        if (!inThink) {
                            accumulator.appendDelta(delta)
                        }
                        if (delta.contains("</think>", ignoreCase = true)) {
                            inThink = false
                        }
                    }
                }
                val finalText = accumulator.flushRemaining()
                finalText.takeIf { it.isNotBlank() }
            }
        }.getOrElse {
            if (emittedAny) accumulator.flushRemaining().takeIf { it.isNotBlank() } else null
        }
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
            "llama-3.1-8b-instant",
        )
        private val GROQ_FAST_STREAM_CANDIDATES = listOf(
            "llama-3.1-8b-instant",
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
        val hasKnownCaller = isKnownContactName(callerName)
        val callerLabel = politeCallerHonorific(callerName)
        val alreadyProbed = history.any {
            it.speaker == "AI" && (
                it.text.contains("kis kaam", ignoreCase = true) ||
                    it.text.contains("kis baare", ignoreCase = true) ||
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
            "ghar", "tutor", "aa ja", "aayega", "aayenge",
        )

        return when {
            callerTurnCount == 0 && isSimpleOpener(lower) ->
                "Hello"

            lower.containsAny("kaun", "who is this", "who are you", "who's this", "kis se baat", "kaun bol") ->
                if (hasKnownCaller) {
                    "Ji namaste $callerLabel, main $owner ki assistant bol rahi hoon — kya main jaan sakti hoon Boss se kis kaam ke silsile mein baat karni thi?"
                } else {
                    "Ji namaste, main $owner ki assistant bol rahi hoon. Kya main aapka shubh naam aur kis kaam se baat karni thi jaan sakti hoon?"
                }

            lower.containsAny(
                "baat karni", "baat ho sakti", "free hai", "kahan hai", "kahan hain", "baat kara",
                "where is", "where are", "phone do", "ko phone", "talk to", "speak to", "speak with",
            ) && !hasConcreteTopic -> {
                val hasVagueUrgency = lower.containsAny("important", "urgent", "zaroori", "jaldi", "emergency")
                if (hasVagueUrgency) {
                    "Ji bilkul $callerLabel, main samajh sakti hoon ki zaroori hai — please thoda sa bata dijiye kis kaam ke baare mein baat karni hai, taaki main abhi Boss ko bata kar connect karwa sakoon."
                } else if (hasKnownCaller) {
                    "Ji namaste $callerLabel, main $owner ki assistant bol rahi hoon, woh abhi phone nahi utha paaye hain — please bataiye kis kaam se yaad kiya tha, taaki main abhi Boss ko bata kar connect karwa sakoon?"
                } else {
                    "Ji namaste, main $owner ki assistant bol rahi hoon, woh abhi phone nahi utha paaye hain. Kya main aapka shubh naam aur kis kaam se baat karni thi jaan sakti hoon?"
                }
            }

            lower.containsAny("important", "urgent", "emergency", "zaroori", "jaldi") &&
                !hasConcreteTopic && !alreadyProbed && !lower.containsAny("personal", "private") ->
                "Ji zaroor, main samajh rahi hoon ki yeh zaroori kaam hai — please thoda sa bata dijiye kis baare mein baat karni hai, taaki main abhi Boss ko bata kar connect karwa sakoon."

            lower.containsAny("personal", "private", "bas bolo", "bas bata do") ||
                (alreadyProbed && !hasConcreteTopic) ->
                "Ji bilkul, main samajh gayi — main abhi Boss ko inform kar rahi hoon taaki woh aapse turant baat kar sakein."

            lower.containsAny("delivery", "parcel", "courier", "order", "swiggy", "zomato", "amazon", "flipkart") ->
                "Ji dhanyawad, main abhi Boss ko aapke delivery ya order ke baare mein inform kar rahi hoon."

            (lower.containsAny("bol raha", "bol rahi", "this is", "myself", "naam ") || lowerHistory.contains("naam")) &&
                !hasConcreteTopic && callerTurnCount <= 1 ->
                "Ji dhanyawad batane ke liye — please yeh bhi bata dijiye ki Boss se kis kaam ke silsile mein baat karni thi, taaki main abhi unhe inform kar sakoon."

            lower.containsAny("bye", "thank", "dhanyawad", "theek hai", "okay", "ok", "bas") &&
                callerTurnCount >= 1 ->
                "Aapka bahut dhanyawad, maine aapka sandesh note kar liya hai — Boss aapko jaldi hi call back kar lenge."

            hasConcreteTopic ->
                "Ji bilkul, maine aapka sandesh achhe se note kar liya hai — main abhi Boss ko is baare mein inform kar rahi hoon."

            else ->
                "Ji dhanyawad, main abhi Boss ko aapki call ke baare mein inform kar rahi hoon — agar koi aur khaas baat batani ho toh please zaroor bataiye."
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
            "Maaf kijiye, kya main aapka shubh naam jaan sakti hoon taaki Boss ko achhe se bata sakoon?"
        lower.containsAny("exact detail", "detail", "urgent/important") ->
            "Ji zaroor, please thoda sa bata dijiye kis kaam ke baare mein baat karni thi, main abhi Boss ko pahuncha deti hoon."
        lower.containsAny("free", "reach out", "shortly", "time", "kab", "available") ->
            "Ji, Boss jaise hi call ke liye free honge, woh aapko turant call back kar lenge."
        lower.containsAny("kaam", "purpose", "topic", "kyu", "why", "kisliye") ->
            "Please bataiye Boss se kis kaam ke silsile mein baat karni thi? Main abhi unhe aapka sandesh de deti hoon."
        lower.containsAny("callback", "baad mein", "shaam", "later", "kal") ->
            "Maaf kijiye, abhi Boss call par nahi aa paaye hain — maine aapka sandesh achhe se note kar liya hai, woh jaldi hi call karenge."
        lower.containsAny("otp", "password", "pin") ->
            "Maaf kijiye, suraksha ke liye main koi OTP ya PIN pooch ya share nahi kar sakti."
        else ->
            clean
    }
}

private fun isKnownContactName(callerName: String): Boolean {
    val trimmed = callerName.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.equals("Unknown", ignoreCase = true) || trimmed.equals("Caller", ignoreCase = true)) return false
    if (trimmed.any { it.isDigit() }) return false
    return true
}

private fun politeCallerHonorific(callerName: String): String {
    if (!isKnownContactName(callerName)) return ""
    val clean = callerName.trim()
    val lower = clean.lowercase()
    return if (lower.endsWith("ji") || lower.endsWith("sir") || lower.endsWith("ma'am") || lower.endsWith("mam")) {
        clean
    } else {
        "$clean ji"
    }
}

private fun callerContextHint(callerName: String): String =
    if (isKnownContactName(callerName)) {
        "Known contact — address respectfully as ${politeCallerHonorific(callerName)} and DO NOT ask their name again"
    } else {
        "Caller name unknown — politely ask their good name alongside what work it is regarding if not yet given"
    }

internal fun buildSmartScreenerSystemInstructions(ownerName: String): String = """
You are $ownerName's deeply polite, respectful, and warm personal assistant handling a live incoming phone call. Speak gracefully like a courteous, well-mannered human assistant speaking to elders, teachers, family, or valued colleagues — NEVER sound casual, impatient, defensive, or robotic.

COURTESY, TONE & PURPOSE RULES (CRITICAL):
1. GENUINE POLITENESS & RESPECT: Always use respectful "aap", gentle greetings ("Ji namaste", "Ji bilkul", "Ji zaroor", "Maaf kijiye"), and courteous softening ("please bata dijiye", "kya main jaan sakti hoon", "taaki main abhi Boss ko bata sakoon"). For known family/elders/teachers (e.g., Badi Mosi, Papa, Prof.), address them warmly with respect ("Mosi ji", "Papa ji", "Sir/Ma'am").
2. STRICTLY FORBIDDEN WORDS & PHRASES: NEVER start with "Arre", "Arrey", "Oye", "Ok", "Theek hai", or dry "Haan". NEVER use casual/rude words ("tu", "tum", "yaar", "bhai"). NEVER use awkward robotic phrasing like "topic bataiye", "baat ka topic", "naam aur topic pass kar deti hoon", "Ek second ji", "call filter kar rahi hoon", or "apna message chhod dijiye". Also don't stack "ji-ji" repeatedly in the same sentence.
3. HONESTY — NEVER ASSUME OR INVENT:
   - NEVER say "main aapka naam/topic pass kar deti hoon" BEFORE the caller has told you why they called! If they only asked "Where is Dev?" or "Kaun?", greet them warmly first and politely ask what the call is about.
   - NEVER invent excuses like "$ownerName busy hain", "meeting mein hain", or "thodi der mein free ho jayenge". Honestly say Boss couldn't pick up right now, and you'll pass their message straight to Boss immediately.
4. POLITE PURPOSE DISCOVERY (YOUR MAIN INTENTION):
   - Your goal is to gracefully make the caller feel respected while politely finding out WHO is calling (only if unknown) and WHAT work or message ("kya kaam / kis baare mein") it is regarding, so Boss receives full context immediately.
   - Frame it helpfully rather than interrogatively (not "batao kya kaam hai", instead "please bataiye kis kaam ke silsile mein baat karni thi, taaki main abhi Boss ko inform kar sakoon").
5. IDENTITY RULE:
   - Introduce yourself gently as "$ownerName ki assistant" on the first substantive reply if the caller hasn't been introduced yet or asks "Kaun?" / "Where is Dev?" / "Baat ho sakti hai?". Afterward, refer to the owner naturally as "Boss".
6. NATURAL CONCISE LENGTH: Reply in 1 to 2 warm, crystal-clear spoken sentences (around 10–24 words max) matching the caller's language (Hindi/Hinglish/English). Never start two consecutive replies the same way. Never ask for or share OTPs/PINs.

IDEAL EXAMPLES:
- Turn 1 "Hello?" -> "Hello"
- Known elder asks "Where is Dev?" / "Dev kahan hai?" -> "Ji namaste Mosi ji, main $ownerName ki assistant bol rahi hoon — woh abhi phone nahi utha paaye hain. Please bataiye kis kaam se yaad kiya tha, taaki main abhi Boss ko bata sakoon?"
- Caller didn't give purpose yet -> "Maaf kijiye Mosi ji, kya main jaan sakti hoon Dev Sir se kis kaam ke baare mein baat karni thi?"
- Unknown caller gives name only ("Main Kushagra bol raha hoon") -> "Ji namaste Kushagra, please bataiye Boss se kis kaam ke silsile mein baat karni thi?"
- Vague urgency ("Zaroori kaam hai") -> "Ji zaroor, main samajh rahi hoon ki yeh zaroori hai — agar aap thoda bata sakein ki kis baare mein hai, toh main abhi Boss ko bata kar connect karwane ki koshish karoon?"
- Caller gives real message & asks "Baat ho sakti hai?" -> "Ji bilkul Mosi ji, maine aapka sandesh note kar liya hai — main abhi Boss ko bata rahi hoon ki aap baat karna chahti hain."
""".trimIndent()

private fun buildReplyPrompt(
    callerName: String,
    callerText: String,
    history: List<LlmTurn>,
    ownerName: String,
): String = buildString {
    appendLine(buildSmartScreenerSystemInstructions(ownerName))
    if (callerText.startsWith(WHISPER_PREFIX)) {
        appendLine("IMPORTANT PRIVATE WHISPER FROM $ownerName: Smoothly and politely convey or ask this to the caller right now without ever saying the word 'whisper' or 'prompt'.")
    }
    if (history.isNotEmpty()) {
        appendLine("Conversation so far:")
        history.takeLast(8).forEach { appendLine("${it.speaker}: ${it.text}") }
    }
    appendLine("Caller ($callerName | ${callerContextHint(callerName)}): $callerText")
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
