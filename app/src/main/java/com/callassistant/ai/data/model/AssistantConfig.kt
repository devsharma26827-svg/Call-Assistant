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
        "Haan ji namaste! Dev Sir abhi busy hain, main unki assistant bol rahi hoon — bataiye kya kaam tha?",
    val preferredProvider: LlmProviderPreference = LlmProviderPreference.AUTO,
    val geminiApiKey: String = "",
    val geminiApiKey2: String = "",
    val geminiApiKey3: String = "",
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
     * Ordered non-blank Gemini API keys for automatic quota/rate-limit rotation (Key 1 -> Key 2 -> Key 3).
     */
    fun activeGeminiKeys(): List<String> =
        listOf(geminiApiKey, geminiApiKey2, geminiApiKey3)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun hasAnyGeminiKey(): Boolean = activeGeminiKeys().isNotEmpty()

    fun effectiveAudioMode(): AiAudioMode =
        if (aiAudioMode == AiAudioMode.SILENT_VOIP_BRIDGE && voipBridgeWsUrl.isBlank()) {
            AiAudioMode.PRIVATE_EARPIECE
        } else {
            aiAudioMode
        }
}
