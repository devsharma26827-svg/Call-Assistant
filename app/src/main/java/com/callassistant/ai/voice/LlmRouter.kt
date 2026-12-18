package com.callassistant.ai.voice

import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.LlmProviderPreference

data class LlmReply(
    val text: String,
    val providerName: String,
)

data class CallSummaryDraft(
    val conciseSummary: String,
    val highlights: List<String>,
    val providerName: String,
    val actionReminders: List<String> = emptyList(),
    val spamRiskLabel: String = "Normal",
)

/**
 * Orchestrates Multi-LLM routing (Gemini -> Groq -> Offline Fallback) based on
 * user configuration, plus live Whisper prompt injection and Phase 4 reminders/spam tagging.
 */
class LlmRouter(
    private val geminiClient: LlmProviderClient = GeminiLlmClient(),
    private val groqClient: LlmProviderClient = GroqLlmClient(),
    private val offlineClient: LlmProviderClient = OfflineFallbackResponder(),
) {
    fun prewarmConnections(config: AssistantConfig) {
        val chain = orderedClients(config)
        for (client in chain) {
            if (client.isConfigured(config)) {
                runCatching { client.prewarm(config) }
            }
        }
    }

    fun generateReplyStreaming(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
        onClauseReady: (String) -> Unit,
    ): LlmReply {
        val chain = orderedClients(config)
        for (client in chain) {
            if (!client.isConfigured(config)) continue
            var emittedFromClient = false
            val streamedParts = StringBuilder()
            val reply = runCatching {
                client.generateReplyStreaming(callerName, callerText, history, config) { clause ->
                    if (clause.isNotBlank()) {
                        emittedFromClient = true
                        if (streamedParts.isNotEmpty()) streamedParts.append(' ')
                        streamedParts.append(clause)
                        onClauseReady(clause)
                    }
                }
            }.getOrNull()
            if (!reply.isNullOrBlank()) {
                return LlmReply(text = reply.trim(), providerName = client.name)
            }
            if (emittedFromClient && streamedParts.isNotEmpty()) {
                return LlmReply(text = streamedParts.toString().trim(), providerName = client.name)
            }
        }
        val fallback = offlineClient.generateReply(callerName, callerText, history, config)
            ?: "Ji samajh gayi, aapka message note kar liya hai."
        onClauseReady(fallback)
        return LlmReply(text = fallback, providerName = offlineClient.name)
    }

    fun generateWhisperPromptReplyStreaming(
        callerName: String,
        whisperInstruction: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
        onClauseReady: (String) -> Unit,
    ): LlmReply =
        generateReplyStreaming(
            callerName = callerName,
            callerText = "$WHISPER_PREFIX ${whisperInstruction.trim()}",
            history = history,
            config = config,
            onClauseReady = onClauseReady,
        )

    fun generateReply(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): LlmReply {
        val chain = orderedClients(config)
        for (client in chain) {
            if (!client.isConfigured(config)) continue
            val reply = runCatching {
                client.generateReply(callerName, callerText, history, config)
            }.getOrNull()
            if (!reply.isNullOrBlank()) {
                return LlmReply(text = reply.trim(), providerName = client.name)
            }
        }
        val fallback = offlineClient.generateReply(callerName, callerText, history, config)
            ?: "Ji samajh gayi, aapka message note kar liya hai."
        return LlmReply(text = fallback, providerName = offlineClient.name)
    }

    fun generateWhisperPromptReply(
        callerName: String,
        whisperInstruction: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
    ): LlmReply =
        generateReply(
            callerName = callerName,
            callerText = "$WHISPER_PREFIX ${whisperInstruction.trim()}",
            history = history,
            config = config,
        )

    fun summarizeCall(
        callerName: String,
        durationSeconds: Long,
        transcript: List<String>,
        config: AssistantConfig,
    ): CallSummaryDraft {
        val (reminders, spamRisk) = extractCallIntelligence(transcript, config)
        val chain = orderedClients(config)
        for (client in chain) {
            if (!client.isConfigured(config)) continue
            val result = runCatching {
                client.summarizeCall(callerName, durationSeconds, transcript, config)
            }.getOrNull()
            if (result != null && result.first.isNotBlank()) {
                return CallSummaryDraft(
                    conciseSummary = result.first,
                    highlights = result.second,
                    providerName = client.name,
                    actionReminders = reminders,
                    spamRiskLabel = spamRisk,
                )
            }
        }
        val fallback = offlineClient.summarizeCall(callerName, durationSeconds, transcript, config)
            ?: ("$callerName (${durationSeconds}s) call completed." to listOf("Duration: ${durationSeconds}s"))
        return CallSummaryDraft(
            conciseSummary = fallback.first,
            highlights = fallback.second,
            providerName = offlineClient.name,
            actionReminders = reminders,
            spamRiskLabel = spamRisk,
        )
    }

    private fun extractCallIntelligence(
        transcript: List<String>,
        config: AssistantConfig,
    ): Pair<List<String>, String> {
        val callerLines = transcript
            .filter { it.startsWith("Caller:", ignoreCase = true) }
            .map { it.substringAfter(":").trim() }
            .filter { it.isNotBlank() }
        val lower = callerLines.joinToString(" ").lowercase()

        val reminders = if (config.autoExtractReminders) {
            buildList {
                if (lower.contains("call back") || lower.contains("callback") || lower.contains("waapas call") || lower.contains("baat")) {
                    add("Callback follow-up")
                }
                if (lower.contains("kal") || lower.contains("tomorrow") || lower.contains("baje") || lower.contains("meeting")) {
                    val snippet = callerLines.firstOrNull {
                        it.lowercase().let { s -> s.contains("kal") || s.contains("tomorrow") || s.contains("baje") || s.contains("meeting") }
                    }?.take(72)
                    add("Schedule reminder: ${snippet ?: "Scheduled time mentioned"}")
                }
                if (lower.contains("delivery") || lower.contains("parcel") || lower.contains("courier") || lower.contains("order")) {
                    add("Check delivery / parcel")
                }
                if (lower.contains("urgent") || lower.contains("zaroori") || lower.contains("emergency")) {
                    add("High-priority callback needed")
                }
            }.distinct()
        } else {
            emptyList()
        }

        val spamRisk = if (config.autoSpamGuardEnabled) {
            when {
                lower.contains("otp") || lower.contains("kyc") || lower.contains("lottery") ||
                    lower.contains("prize") || lower.contains("cvv") || lower.contains("account block") ->
                    "Likely Spam / Fraud"
                lower.contains("loan") || lower.contains("credit card") || lower.contains("insurance") ||
                    lower.contains("offer") || lower.contains("discount") ->
                    "Promotional"
                else -> "Normal"
            }
        } else {
            "Normal"
        }

        return reminders to spamRisk
    }

    private fun orderedClients(config: AssistantConfig): List<LlmProviderClient> =
        when (config.preferredProvider) {
            LlmProviderPreference.AUTO -> listOf(geminiClient, groqClient, offlineClient)
            LlmProviderPreference.GEMINI -> listOf(geminiClient, groqClient, offlineClient)
            LlmProviderPreference.GROQ -> listOf(groqClient, geminiClient, offlineClient)
            LlmProviderPreference.OFFLINE -> listOf(offlineClient)
        }
}
