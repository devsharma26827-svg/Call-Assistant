package com.callassistant.ai.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.Connection
import android.telecom.TelecomManager
import com.callassistant.ai.data.model.CallDirection
import com.callassistant.ai.data.model.CallScreeningEvent
import java.util.UUID

object CallDetailsExtractor {

    fun fromCallDetails(
        callDetails: Call.Details,
        resolvedContactName: String?,
        timestampMillis: Long = System.currentTimeMillis()
    ): CallScreeningEvent {
        val rawNumber = callDetails.handle?.schemeSpecificPart
        val callerDisplayName = callDetails.callerDisplayName?.takeIf { it.isNotBlank() }
        val direction = mapDirection(callDetails.callDirection)
        val presentationLabel = mapPresentation(callDetails.handlePresentation)
        val verificationStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            mapVerificationStatus(callDetails.callerNumberVerificationStatus)
        } else {
            "Not Supported (< API 30)"
        }

        return buildEvent(
            rawNumber = rawNumber,
            resolvedName = resolvedContactName ?: callerDisplayName,
            direction = direction,
            presentationLabel = presentationLabel,
            verificationStatus = verificationStatus,
            timestampMillis = timestampMillis
        )
    }

    fun buildEvent(
        rawNumber: String?,
        resolvedName: String?,
        direction: CallDirection,
        presentationLabel: String,
        verificationStatus: String,
        timestampMillis: Long,
        id: String = UUID.randomUUID().toString()
    ): CallScreeningEvent {
        val displayNumber = rawNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: when (presentationLabel) {
                "Restricted" -> "Private / Restricted Number"
                "Payphone" -> "Payphone Number"
                else -> "Unknown Number"
            }

        return CallScreeningEvent(
            id = id,
            phoneNumber = displayNumber,
            contactName = resolvedName?.trim()?.takeIf { it.isNotEmpty() },
            direction = direction,
            presentationLabel = presentationLabel,
            verificationStatus = verificationStatus,
            screeningAction = "Allowed (Phase 1 Monitor)",
            securityStatus = "OK — No Security Error",
            timestampMillis = timestampMillis
        )
    }

    fun mapDirection(callDirection: Int): CallDirection = when (callDirection) {
        Call.Details.DIRECTION_INCOMING -> CallDirection.INCOMING
        Call.Details.DIRECTION_OUTGOING -> CallDirection.OUTGOING
        else -> CallDirection.UNKNOWN
    }

    fun mapPresentation(presentation: Int): String = when (presentation) {
        TelecomManager.PRESENTATION_ALLOWED -> "Allowed"
        TelecomManager.PRESENTATION_RESTRICTED -> "Restricted"
        TelecomManager.PRESENTATION_UNKNOWN -> "Unknown"
        TelecomManager.PRESENTATION_PAYPHONE -> "Payphone"
        TelecomManager.PRESENTATION_UNAVAILABLE -> "Unavailable"
        else -> "Other ($presentation)"
    }

    fun mapVerificationStatus(status: Int): String = when (status) {
        Connection.VERIFICATION_STATUS_PASSED -> "Verified (STIR/SHAKEN)"
        Connection.VERIFICATION_STATUS_FAILED -> "Verification Failed"
        Connection.VERIFICATION_STATUS_NOT_VERIFIED -> "Not Verified"
        else -> "Unknown ($status)"
    }
}
