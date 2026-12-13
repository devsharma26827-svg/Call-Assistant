package com.callassistant.voicecore

/**
 * Decoupled contracts for the standalone Voice AI & Multi-Key Rotation module.
 */
data class GeminiKeySlot(
    val slotNumber: Int,
    val apiKey: String,
    val isInCooldown: Boolean = false,
)

data class GeminiRotationSnapshot(
    val configuredKeyCount: Int = 0,
    val activeSlotNumber: Int? = null,
    val exhaustedSlots: Set<Int> = emptySet(),
    val activeProviderLabel: String = "Offline Assistant",
    val lastEvent: String = "Ready",
)

data class GeminiGenerateResult(
    val text: String?,
    val slotUsed: Int? = null,
    val allKeysExhausted: Boolean = false,
)

data class VoiceStackConfig(
    val geminiApiKeys: List<String> = emptyList(),
    val groqApiKey: String = "",
    val deepgramApiKey: String = "",
    val livekitUrl: String = "",
    val kokoroTtsUrl: String = "",
    val geminiVoiceName: String = "Aoede",
)
