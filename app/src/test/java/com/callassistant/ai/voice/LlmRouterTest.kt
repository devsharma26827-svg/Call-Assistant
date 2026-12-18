package com.callassistant.ai.voice

import com.callassistant.ai.data.model.AiAudioMode
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.LlmProviderPreference
import com.callassistant.voicecore.GeminiHttpOutcome
import com.callassistant.voicecore.MultiKeyGeminiClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmRouterTest {
    @Test
    fun `falls back to offline assistant when keys are blank`() {
        val router = LlmRouter()
        val config = AssistantConfig(
            preferredProvider = LlmProviderPreference.AUTO,
            geminiApiKey = "",
            groqApiKey = "",
        )
        val reply = router.generateReply(
            callerName = "Ravi",
            callerText = "Bhai delivery gate par rakhni hai urgent",
            history = emptyList(),
            config = config,
        )
        assertEquals("Offline Assistant", reply.providerName)
        assertTrue(reply.text.isNotBlank())
    }

    @Test
    fun `routes to groq when configured first and falls back cleanly on error`() {
        val failingGemini = object : LlmProviderClient {
            override val name = "Gemini"
            override fun isConfigured(config: AssistantConfig) = true
            override fun generateReply(
                callerName: String,
                callerText: String,
                history: List<LlmTurn>,
                config: AssistantConfig,
            ): String? = null

            override fun summarizeCall(
                callerName: String,
                durationSeconds: Long,
                transcript: List<String>,
                config: AssistantConfig,
            ): Pair<String, List<String>>? = null
        }
        val workingGroq = object : LlmProviderClient {
            override val name = "Groq"
            override fun isConfigured(config: AssistantConfig) = true
            override fun generateReply(
                callerName: String,
                callerText: String,
                history: List<LlmTurn>,
                config: AssistantConfig,
            ): String = "Ji bilkul, main message note kar rahi hoon."

            override fun summarizeCall(
                callerName: String,
                durationSeconds: Long,
                transcript: List<String>,
                config: AssistantConfig,
            ): Pair<String, List<String>> = "Caller requested callback." to listOf("Callback requested")
        }

        val router = LlmRouter(geminiClient = failingGemini, groqClient = workingGroq)
        val reply = router.generateReply(
            callerName = "Rohan",
            callerText = "Call me back",
            history = emptyList(),
            config = AssistantConfig(preferredProvider = LlmProviderPreference.AUTO),
        )
        assertEquals("Groq", reply.providerName)
        assertEquals("Ji bilkul, main message note kar rahi hoon.", reply.text)

        val summary = router.summarizeCall(
            callerName = "Rohan",
            durationSeconds = 37L,
            transcript = listOf("Caller: Call me back"),
            config = AssistantConfig(preferredProvider = LlmProviderPreference.AUTO),
        )
        assertEquals("Groq", summary.providerName)
        assertEquals("Caller requested callback.", summary.conciseSummary)
    }

    @Test
    fun `offline summary includes caller name and exact duration seconds`() {
        val router = LlmRouter()
        val summary = router.summarizeCall(
            callerName = "Neha",
            durationSeconds = 53L,
            transcript = listOf(
                "AI: Namaste! Batayein kya kaam tha?",
                "Caller: Kal subah 10 baje meeting urgent hai, boss ko bata dena.",
            ),
            config = AssistantConfig(preferredProvider = LlmProviderPreference.OFFLINE),
        )
        assertEquals("Offline Assistant", summary.providerName)
        assertTrue(summary.conciseSummary.contains("Neha"))
        assertTrue(summary.conciseSummary.contains("53s"))
        assertTrue(summary.highlights.any { it.contains("53s") })
        assertTrue(summary.actionReminders.isNotEmpty())
        assertEquals("Normal", summary.spamRiskLabel)
    }

    @Test
    fun `whisper instruction generates caller facing question and flags spam kyc calls`() {
        val router = LlmRouter()
        val reply = router.generateWhisperPromptReply(
            callerName = "Unknown",
            whisperInstruction = "Unse poocho kab free hain",
            history = emptyList(),
            config = AssistantConfig(preferredProvider = LlmProviderPreference.OFFLINE),
        )
        assertEquals("Offline Assistant", reply.providerName)
        assertTrue(reply.text.contains("free", ignoreCase = true))

        val spamSummary = router.summarizeCall(
            callerName = "Unknown",
            durationSeconds = 19L,
            transcript = listOf("Caller: Aapka KYC update karna hai, OTP batao."),
            config = AssistantConfig(preferredProvider = LlmProviderPreference.OFFLINE),
        )
        assertEquals("Likely Spam / Fraud", spamSummary.spamRiskLabel)
    }

    @Test
    fun `3 gemini keys rotate then auto failover to groq when all 3 hit 429`() {
        val multiGemini = MultiKeyGeminiClient { _, _ ->
            GeminiHttpOutcome(429, """{"error":"quota exceeded"}""")
        }
        val workingGroq = object : LlmProviderClient {
            override val name = "Groq"
            override fun isConfigured(config: AssistantConfig) = config.groqApiKey.isNotBlank()
            override fun generateReply(
                callerName: String,
                callerText: String,
                history: List<LlmTurn>,
                config: AssistantConfig,
            ): String = "Groq backup active — ji batayein?"

            override fun summarizeCall(
                callerName: String,
                durationSeconds: Long,
                transcript: List<String>,
                config: AssistantConfig,
            ): Pair<String, List<String>>? = null
        }

        val router = LlmRouter(
            geminiClient = GeminiLlmClient(multiKeyClient = multiGemini),
            groqClient = workingGroq,
        )
        val config = AssistantConfig(
            preferredProvider = LlmProviderPreference.AUTO,
            geminiApiKey = "gkey-1",
            geminiApiKey2 = "gkey-2",
            geminiApiKey3 = "gkey-3",
            groqApiKey = "groq-backup",
        )
        val reply = router.generateReply("Boss", "Hello", emptyList(), config)
        assertEquals("Groq", reply.providerName)
        assertEquals("Groq backup active — ji batayein?", reply.text)
    }

    @Test
    fun `gemini rotates seamlessly to key 2 without hitting groq`() {
        val multiGemini = MultiKeyGeminiClient { apiKey, _ ->
            if (apiKey == "gkey-1") {
                GeminiHttpOutcome(429, """{"error":"rate limit"}""")
            } else {
                val ok = JSONObject().put(
                    "candidates",
                    JSONArray().put(
                        JSONObject().put(
                            "content",
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Key 2 active reply"))),
                        ),
                    ),
                ).toString()
                GeminiHttpOutcome(200, ok)
            }
        }
        val router = LlmRouter(geminiClient = GeminiLlmClient(multiKeyClient = multiGemini))
        val config = AssistantConfig(
            preferredProvider = LlmProviderPreference.AUTO,
            geminiApiKey = "gkey-1",
            geminiApiKey2 = "gkey-2",
        )
        val reply = router.generateReply("Boss", "Namaste", emptyList(), config)
        assertEquals("Gemini (Key #2)", reply.providerName)
        assertEquals("Key 2 active reply", reply.text)
    }

    @Test
    fun `effectiveAudioMode keeps SILENT_VOIP_BRIDGE silent when bridge wsUrl is set`() {
        val wsOnlyConfig = AssistantConfig(
            aiAudioMode = AiAudioMode.SILENT_VOIP_BRIDGE,
            voipBridgeWsUrl = "ws://127.0.0.1:8787",
            aiForwardNumber = "",
        )
        assertEquals(AiAudioMode.SILENT_VOIP_BRIDGE, wsOnlyConfig.effectiveAudioMode())

        val noWsConfig = wsOnlyConfig.copy(voipBridgeWsUrl = "")
        assertEquals(AiAudioMode.PRIVATE_EARPIECE, noWsConfig.effectiveAudioMode())
    }

    @Test
    fun `default config waits for caller first and follows Smart Call Agent Flow rules across scenarios`() {
        val defaultCfg = AssistantConfig()
        assertEquals(false, defaultCfg.speakGreetingOnAutoPickup)

        val router = LlmRouter()
        val offlineCfg = defaultCfg.copy(preferredProvider = LlmProviderPreference.OFFLINE, ownerName = "Dev Sir")

        // 1. Initial "Hello" -> natural minimal "Hello" (never claims busy/meeting upfront)
        val helloReply = router.generateReply("Caller", "Hello", emptyList(), offlineCfg)
        assertEquals("Hello", helloReply.text)
        assertTrue(!helloReply.text.contains("busy", ignoreCase = true))

        // 2. "Dev kahan hai?" / "Kaun?" -> Positive Connect Framing + asks Name & Purpose
        val whoReply = router.generateReply(
            callerName = "Caller",
            callerText = "Dev kahan hai? Baat karwao",
            history = listOf(LlmTurn("Caller", "Hello"), LlmTurn("AI", helloReply.text)),
            config = offlineCfg,
        )
        assertTrue(whoReply.text.contains("Dev Sir", ignoreCase = true))
        assertTrue(whoReply.text.contains("assistant", ignoreCase = true))
        assertTrue(!whoReply.text.contains("busy", ignoreCase = true))
        assertTrue(!whoReply.text.contains("message chhod", ignoreCase = true))
        assertTrue(!whoReply.text.startsWith("Nahi", ignoreCase = true))

        // 3. Vague "important kaam hai" -> Smart Probing (asks specific topic/context, doesn't stop!)
        val vagueReply = router.generateReply(
            callerName = "Prof. Sharma",
            callerText = "Main Prof. Sharma bol raha hoon, ek important kaam hai Dev se",
            history = listOf(LlmTurn("Caller", "Hello"), LlmTurn("AI", "Hello")),
            config = offlineCfg,
        )
        assertTrue(vagueReply.text.contains("topic", ignoreCase = true) || vagueReply.text.contains("kaam", ignoreCase = true))
        assertTrue(vagueReply.text.contains("connect", ignoreCase = true))
        assertTrue(!vagueReply.text.contains("busy", ignoreCase = true))

        // 4. Concrete purpose ("assignment / viva / notes") -> confirms informing Dev Sir
        val purposeReply = router.generateReply(
            callerName = "Kushagra",
            callerText = "Kal ke practical exam aur notes ke baare mein baat karni thi",
            history = listOf(
                LlmTurn("Caller", "Hello"),
                LlmTurn("AI", helloReply.text),
                LlmTurn("Caller", "Kaun baat kar raha hai?"),
                LlmTurn("AI", whoReply.text),
            ),
            config = offlineCfg,
        )
        assertTrue(purposeReply.text.contains("Boss", ignoreCase = true) || purposeReply.text.contains("Dev Sir", ignoreCase = true))
        assertTrue(purposeReply.text.contains("inform", ignoreCase = true))
        assertTrue(!purposeReply.text.contains("busy", ignoreCase = true))

        // 5. Known family caller ("Badi Mosi") asking "Where is Dev?" -> respectful honorific, no "Arrey"/"topic"
        val familyReply = router.generateReply(
            callerName = "Badi Mosi",
            callerText = "Where is Dev?",
            history = listOf(LlmTurn("Caller", "Hello"), LlmTurn("AI", "Hello")),
            config = offlineCfg,
        )
        assertTrue(familyReply.text.contains("Badi Mosi ji", ignoreCase = true))
        assertTrue(familyReply.text.contains("kaam", ignoreCase = true))
        assertTrue(!familyReply.text.contains("Arrey", ignoreCase = true))
        assertTrue(!familyReply.text.contains("topic", ignoreCase = true))
        assertTrue(!familyReply.text.contains("busy", ignoreCase = true))

        // 6. Shared system instructions for Gemini & Groq enforce courtesy and forbid Arrey/busy/unasked pass
        val sysPrompt = buildSmartScreenerSystemInstructions("Dev Sir")
        assertTrue(sysPrompt.contains("Arrey"))
        assertTrue(sysPrompt.contains("kya kaam", ignoreCase = true))
        assertTrue(sysPrompt.contains("Boss"))
        assertTrue(sysPrompt.contains("Dev Sir ki assistant"))
    }
}
