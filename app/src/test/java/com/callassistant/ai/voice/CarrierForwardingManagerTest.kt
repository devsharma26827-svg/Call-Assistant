package com.callassistant.ai.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarrierForwardingManagerTest {
    @Test
    fun `builds normalized GSM conditional no-answer forwarding MMI`() {
        assertNull(CarrierForwardingManager.buildConditionalNoAnswerMmi("   ", 7))
        assertEquals(
            "**61*+919876543210*11*5#",
            CarrierForwardingManager.buildConditionalNoAnswerMmi("+91 98765 43210", 5),
        )
        assertEquals(
            "**61*9876543210*11*10#",
            CarrierForwardingManager.buildConditionalNoAnswerMmi("9876543210", 7),
        )
        assertEquals("##002#", CarrierForwardingManager.buildClearAllForwardingMmi())
    }
}
