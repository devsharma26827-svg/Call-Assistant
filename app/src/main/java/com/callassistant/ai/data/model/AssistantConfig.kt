package com.callassistant.ai.data.model

enum class LlmProviderPreference(val label: String) {
    AUTO("Auto (Gemini -> Groq -> Offline)"),
    GEMINI("Gemini"),
    GROQ("Groq"),
    OFFLINE("Offline Only"),
    ;

    companion object {
        fun fromName(name: String?): LlmProviderPreference =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: AUTO
    }
}

enum class AiAudioMode(val label: String, val subtitle: String) {
    SHIZUKU_TELEPHONY(
        "Shizuku Direct Call (0 Speaker, No Forward)",
        "Rings 7s -> picks up on YOUR phone -> injects AI into Telephony Tx via Shizuku UID 2000 (0 meeting noise)"
    ),
    SILENT_VOIP_BRIDGE(
        "Silent Cloud Bridge (0 Phone Sound)",
        "0 speaker noise & 0 echo in meetings; AI talks to caller via LiveKit SIP + *61* CCF"
    ),
    PRIVATE_EARPIECE(
        "Private / Text Overlay Only",
        "Phone stays silent; live transcript & Whisper only unless you tap Take Over Call"
    ),
    SPEAKER_DEMO(
        "Desk Speaker Test (Audible)",
        "Audible loudspeaker test on desk only (not for meetings)"
    ),
    ;

    companion object {
        fun fromName(name: String?): AiAudioMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SHIZUKU_TELEPHONY
    }
}

/**
 * User-configurable Phase 3 & 4 settings for all-caller auto-pickup, greeting,
 * Multi-LLM routing, quiet audio transport, and Shizuku / VoIP bridge.
 */
data class AssistantConfig(
    val autoPickupEnabled: Boolean = true,
    val autoPickupDelaySeconds: Int = 7,
    val ownerName: String = "Dev Sir",
    val greetingMessage: String =
        "Ji namaste! Main Dev Sir ki assistant bol rahi hoon — please bataiye kis kaam ke silsile mein baat karni thi, taaki main unhe abhi bata sakoon?",
    val preferredProvider: LlmProviderPreference = LlmProviderPreference.AUTO,
    val geminiApiKey: String = "",
    val geminiApiKey2: String = "",
    val geminiApiKey3: String = "",
    val extraGeminiApiKeys: List<String> = emptyList(),
    val groqApiKey: String = "",
    val deepgramApiKey: String = "",
    val livekitUrl: String = "",
    val livekitApiKey: String = "",
    val livekitApiSecret: String = "",
    val kokoroTtsUrl: String = "",
    val geminiVoiceName: String = "Aoede",
    val speakGreetingOnAutoPickup: Boolean = false,
    val aiAudioMode: AiAudioMode = AiAudioMode.SHIZUKU_TELEPHONY,
    val muteAiOnOwnerPhone: Boolean = true,
    val voipBridgeWsUrl: String = "",
    val aiForwardNumber: String = "",
    val autoSpamGuardEnabled: Boolean = true,
    val autoExtractReminders: Boolean = true,
) {
    fun normalizedDelaySeconds(): Int = autoPickupDelaySeconds.coerceIn(3, 14)

    fun normalizedOwnerName(): String = ownerName.trim().ifEmpty { "Dev Sir" }

    /**
     * All configured Gemini slots in display order (#1, #2, #3, #4, ...).
     */
    fun allGeminiSlots(): List<String> =
        listOf(geminiApiKey, geminiApiKey2, geminiApiKey3) + extraGeminiApiKeys

    /**
     * Ordered non-blank Gemini API keys for automatic circular round-robin rotation
     * (Key 1 -> Key 2 -> Key 3 -> Key 4 ... -> Key 1).
     */
    fun activeGeminiKeys(): List<String> =
        allGeminiSlots()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun withGeminiSlotUpdated(index: Int, value: String): AssistantConfig = when (index) {
        0 -> copy(geminiApiKey = value)
        1 -> copy(geminiApiKey2 = value)
        2 -> copy(geminiApiKey3 = value)
        else -> {
            val extraIdx = index - 3
            if (extraIdx in extraGeminiApiKeys.indices) {
                copy(extraGeminiApiKeys = extraGeminiApiKeys.toMutableList().apply { set(extraIdx, value) })
            } else {
                this
            }
        }
    }

    fun withAddedGeminiSlot(): AssistantConfig =
        copy(extraGeminiApiKeys = extraGeminiApiKeys + "")

    fun withRemovedExtraGeminiSlot(index: Int): AssistantConfig {
        val extraIdx = index - 3
        if (extraIdx !in extraGeminiApiKeys.indices) return this
        return copy(extraGeminiApiKeys = extraGeminiApiKeys.toMutableList().apply { removeAt(extraIdx) })
    }

    fun hasAnyGeminiKey(): Boolean = activeGeminiKeys().isNotEmpty()

    fun effectiveAudioMode(): AiAudioMode =
        if (aiAudioMode == AiAudioMode.SILENT_VOIP_BRIDGE && voipBridgeWsUrl.isBlank()) {
            AiAudioMode.PRIVATE_EARPIECE
        } else {
            aiAudioMode
        }
}
