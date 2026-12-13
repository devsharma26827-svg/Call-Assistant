package com.callassistant.ai.telecom

import android.telecom.Call
import android.telecom.Connection
import android.telecom.TelecomManager
import com.callassistant.ai.data.model.CallDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallDetailsExtractorTest {

    @Test
    fun `buildEvent preserves valid phone number and contact name`() {
        val event = CallDetailsExtractor.buildEvent(
            rawNumber = "+919876543210",
            resolvedName = "Rahul Sharma",
            direction = CallDirection.INCOMING,
            presentationLabel = "Allowed",
            verificationStatus = "Verified (STIR/SHAKEN)",
            timestampMillis = 1700000000000L,
            id = "test-1"
        )

        assertEquals("+919876543210", event.phoneNumber)
        assertEquals("Rahul Sharma", event.contactName)
        assertEquals(CallDirection.INCOMING, event.direction)
        assertEquals("OK — No Security Error", event.securityStatus)
    }

    @Test
    fun `buildEvent maps restricted null number to human readable label`() {
        val event = CallDetailsExtractor.buildEvent(
            rawNumber = null,
            resolvedName = "  ",
            direction = CallDirection.INCOMING,
            presentationLabel = "Restricted",
            verificationStatus = "Not Verified",
            timestampMillis = 1700000000000L,
            id = "test-2"
        )

        assertEquals("Private / Restricted Number", event.phoneNumber)
        assertNull(event.contactName)
    }

    @Test
    fun `mapDirection and mapPresentation and mapVerificationStatus handle Telecom constants`() {
        assertEquals(CallDirection.INCOMING, CallDetailsExtractor.mapDirection(Call.Details.DIRECTION_INCOMING))
        assertEquals(CallDirection.OUTGOING, CallDetailsExtractor.mapDirection(Call.Details.DIRECTION_OUTGOING))
        assertEquals("Allowed", CallDetailsExtractor.mapPresentation(TelecomManager.PRESENTATION_ALLOWED))
        assertEquals("Restricted", CallDetailsExtractor.mapPresentation(TelecomManager.PRESENTATION_RESTRICTED))
        assertEquals(
            "Verified (STIR/SHAKEN)",
            CallDetailsExtractor.mapVerificationStatus(Connection.VERIFICATION_STATUS_PASSED)
        )
        assertEquals(
            "Verification Failed",
            CallDetailsExtractor.mapVerificationStatus(Connection.VERIFICATION_STATUS_FAILED)
        )
    }
}
