package com.callassistant.ai.data.model

/**
 * Persisted Phase 3 & 4 concise call summary note capturing exact date, timestamp,
 * duration in seconds, caller identity, key highlights, reminders, spam assessment,
 * whisper instructions, and AI transcript.
 */
data class CallSummaryNote(
    val id: String,
    val callerName: String,
    val phoneNumber: String,
    val dateText: String,
    val timeText: String,
    val durationSeconds: Long,
    val timestampMillis: Long,
    val conciseSummary: String,
    val highlights: List<String> = emptyList(),
    val transcript: List<String> = emptyList(),
    val llmProviderUsed: String = "Offline Assistant",
    val wasAutoPickedUp: Boolean = true,
    val actionReminders: List<String> = emptyList(),
    val spamRiskLabel: String = "Normal",
    val audioTransportUsed: String = "Private (No Speaker)",
    val whisperInstructions: List<String> = emptyList(),
    val recordingFilePath: String = "",
) {
    fun displayCaller(): String =
        callerName.takeIf { it.isNotBlank() && it != phoneNumber } ?: phoneNumber.ifBlank { "Unknown Caller" }

    fun durationLabel(): String = "${durationSeconds}s"
}
