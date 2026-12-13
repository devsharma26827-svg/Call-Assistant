package com.callassistant.voicecore

import java.util.concurrent.ConcurrentHashMap

/**
 * Manages 1..3+ Gemini API keys with automatic cooldown & failover rotation:
 * Key #1 -> Key #2 -> Key #3 -> triggers caller fallback to Groq.
 */
class GeminiKeyRotator(
    private val cooldownMillis: Long = 60_000L,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val cooldownUntilMap = ConcurrentHashMap<Int, Long>()

    @Volatile
    private var lastSnapshot = GeminiRotationSnapshot()

    fun currentSnapshot(): GeminiRotationSnapshot = lastSnapshot

    fun orderedCandidateSlots(keys: List<String>): List<GeminiKeySlot> {
        val now = timeProvider()
        val nonBlank = keys.mapIndexedNotNull { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) null else idx + 1 to trimmed
        }

        val ready = mutableListOf<GeminiKeySlot>()
        val cooling = mutableListOf<GeminiKeySlot>()
        nonBlank.forEach { (slotNumber, key) ->
            val until = cooldownUntilMap[slotNumber] ?: 0L
            if (now >= until) {
                cooldownUntilMap.remove(slotNumber)
                ready += GeminiKeySlot(slotNumber = slotNumber, apiKey = key, isInCooldown = false)
            } else {
                cooling += GeminiKeySlot(slotNumber = slotNumber, apiKey = key, isInCooldown = true)
            }
        }

        // Only try ready keys first; if every key is cooling down, return empty so Groq takes over seamlessly.
        return ready
    }

    fun markKeyRateLimited(slotNumber: Int, reason: String = "Rate limit hit (HTTP 429)") {
        val until = timeProvider() + cooldownMillis
        cooldownUntilMap[slotNumber] = until
        lastSnapshot = lastSnapshot.copy(
            exhaustedSlots = cooldownUntilMap.keys.toSet(),
            lastEvent = "Gemini Key #$slotNumber $reason -> rotating",
        )
    }

    fun markSuccess(slotNumber: Int, totalKeys: Int) {
        lastSnapshot = GeminiRotationSnapshot(
            configuredKeyCount = totalKeys,
            activeSlotNumber = slotNumber,
            exhaustedSlots = cooldownUntilMap.keys.toSet(),
            activeProviderLabel = "Gemini (Key #$slotNumber)",
            lastEvent = "Active on Gemini Key #$slotNumber",
        )
    }

    fun markAllGeminiExhausted(totalKeys: Int, fallbackProvider: String = "Groq") {
        lastSnapshot = GeminiRotationSnapshot(
            configuredKeyCount = totalKeys,
            activeSlotNumber = null,
            exhaustedSlots = cooldownUntilMap.keys.toSet(),
            activeProviderLabel = fallbackProvider,
            lastEvent = "All Gemini keys (${totalKeys}) limited -> switched to $fallbackProvider",
        )
    }

    fun resetCooldowns() {
        cooldownUntilMap.clear()
        lastSnapshot = GeminiRotationSnapshot(
            configuredKeyCount = lastSnapshot.configuredKeyCount,
            activeSlotNumber = if (lastSnapshot.configuredKeyCount > 0) 1 else null,
            exhaustedSlots = emptySet(),
            activeProviderLabel = "Ready",
            lastEvent = "Key cooldowns reset",
        )
    }
}
