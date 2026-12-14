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
    fun `default config waits for caller first and replies politely across Hello, Kaun, and purpose`() {
        val defaultCfg = AssistantConfig()
        assertEquals(false, defaultCfg.speakGreetingOnAutoPickup)

        val router = LlmRouter()
        val offlineCfg = defaultCfg.copy(preferredProvider = LlmProviderPreference.OFFLINE, ownerName = "Dev Sir")

        val helloReply = router.generateReply("Caller", "Hello", emptyList(), offlineCfg)
        assertEquals("Hello, haan ji?", helloReply.text)
        assertTrue(!helloReply.text.contains("busy", ignoreCase = true))

        val whoReply = router.generateReply(
            callerName = "Caller",
            callerText = "Kaun baat kar raha hai?",
            history = listOf(LlmTurn("Caller", "Hello"), LlmTurn("AI", helloReply.text)),
            config = offlineCfg,
        )
        assertTrue(whoReply.text.contains("Dev Sir", ignoreCase = true))
        assertTrue(whoReply.text.contains("assistant", ignoreCase = true))
        assertTrue(!whoReply.text.startsWith("Nahi", ignoreCase = true))

        val purposeReply = router.generateReply(
            callerName = "Caller",
            callerText = "College assignment submit ke baare mein baat karni hai",
            history = listOf(
                LlmTurn("Caller", "Hello"),
                LlmTurn("AI", helloReply.text),
                LlmTurn("Caller", "Kaun baat kar raha hai?"),
                LlmTurn("AI", whoReply.text),
            ),
            config = offlineCfg,
        )
        assertTrue(purposeReply.text.contains("free honge", ignoreCase = true))
        assertTrue(purposeReply.text.contains("message", ignoreCase = true))
    }
}
