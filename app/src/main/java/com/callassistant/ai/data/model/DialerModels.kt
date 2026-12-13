package com.callassistant.ai.data.model

enum class CallHistoryType(val label: String) {
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
    REJECTED("Declined"),
    BLOCKED("Blocked"),
    UNKNOWN("Call")
}

data class CallHistoryEntry(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val type: CallHistoryType,
    val dateMillis: Long,
    val durationSeconds: Long
)

data class PhoneContactEntry(
    val id: Long,
    val contactId: Long,
    val lookupKey: String?,
    val displayName: String,
    val phoneNumber: String,
    val normalizedDigits: String,
    val photoUri: String?,
    val accountHint: String?
)
