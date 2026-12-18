package com.callassistant.voicecore

import java.util.concurrent.ConcurrentHashMap

/**
 * Manages 1..N Gemini API keys with circular round-robin failover & cooldown tracking:
 * Key #1 -> Key #2 -> ... -> Key #N -> Key #1; signals fallback only when all keys are exhausted.
 */
class GeminiKeyRotator(
    private val cooldownMillis: Long = 60_000L,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val cooldownUntilMap = ConcurrentHashMap<Int, Long>()

    @Volatile
    private var preferredStartSlot: Int = 1

    @Volatile
    private var lastKnownSlotCount: Int = 3

    @Volatile
    private var lastSnapshot = GeminiRotationSnapshot()

    fun currentSnapshot(): GeminiRotationSnapshot = lastSnapshot

    fun orderedCandidateSlots(keys: List<String>): List<GeminiKeySlot> {
        val now = timeProvider()
        val nonBlank = keys.mapIndexedNotNull { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) null else idx + 1 to trimmed
        }
        if (nonBlank.isEmpty()) return emptyList()
        lastKnownSlotCount = nonBlank.size

        val startIdx = nonBlank.indexOfFirst { it.first >= preferredStartSlot }
            .let { if (it < 0) 0 else it }

        val ready = mutableListOf<GeminiKeySlot>()
        for (offset in nonBlank.indices) {
            val (slotNumber, key) = nonBlank[(startIdx + offset) % nonBlank.size]
            val until = cooldownUntilMap[slotNumber] ?: 0L
            if (now >= until) {
                cooldownUntilMap.remove(slotNumber)
                ready += GeminiKeySlot(slotNumber = slotNumber, apiKey = key, isInCooldown = false)
            }
        }

        // Only return ready keys in circular order; when all N keys are cooling, return empty so fallback runs.
        return ready
    }

    fun markKeyRateLimited(slotNumber: Int, reason: String = "Rate limit hit (HTTP 429)") {
        val until = timeProvider() + cooldownMillis
        cooldownUntilMap[slotNumber] = until
        val total = maxOf(lastKnownSlotCount, slotNumber).coerceAtLeast(1)
        val nextSlot = (slotNumber % total) + 1
        preferredStartSlot = nextSlot
        lastSnapshot = lastSnapshot.copy(
            exhaustedSlots = cooldownUntilMap.keys.toSet(),
            lastEvent = "Gemini Key #$slotNumber $reason -> rotating to Key #$nextSlot",
        )
    }

    fun markSuccess(slotNumber: Int, totalKeys: Int) {
        if (totalKeys > 0) lastKnownSlotCount = totalKeys
        preferredStartSlot = slotNumber
        lastSnapshot = GeminiRotationSnapshot(
            configuredKeyCount = totalKeys,
            activeSlotNumber = slotNumber,
            exhaustedSlots = cooldownUntilMap.keys.toSet(),
            activeProviderLabel = "Gemini (Key #$slotNumber)",
            lastEvent = "Active on Gemini Key #$slotNumber",
        )
    }

    fun markAllGeminiExhausted(totalKeys: Int, fallbackProvider: String = "Groq") {
        if (totalKeys > 0) lastKnownSlotCount = totalKeys
        preferredStartSlot = 1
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
        preferredStartSlot = 1
        lastSnapshot = GeminiRotationSnapshot(
            configuredKeyCount = lastSnapshot.configuredKeyCount,
            activeSlotNumber = if (lastSnapshot.configuredKeyCount > 0) 1 else null,
            exhaustedSlots = emptySet(),
            activeProviderLabel = "Ready",
            lastEvent = "Key cooldowns reset",
        )
    }
}
