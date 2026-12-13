package com.callassistant.ai.data.model

enum class CallDirection {
    INCOMING,
    OUTGOING,
    UNKNOWN
}

data class CallScreeningEvent(
    val id: String,
    val phoneNumber: String,
    val contactName: String?,
    val direction: CallDirection,
    val presentationLabel: String,
    val verificationStatus: String,
    val screeningAction: String,
    val securityStatus: String,
    val timestampMillis: Long
)
