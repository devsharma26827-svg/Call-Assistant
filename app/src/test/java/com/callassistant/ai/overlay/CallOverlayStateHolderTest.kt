package com.callassistant.ai.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallOverlayStateHolderTest {

    @Before
    fun reset() {
        CallOverlayStateHolder.endSession()
    }

    @Test
    fun `startCallSession activates overlay and initializes transcript`() {
        CallOverlayStateHolder.startCallSession(
            callerTitle = "Kushagar Bhai",
            callerNumber = "+918852029831",
            callStatusLabel = "Incoming Call"
        )

        val state = CallOverlayStateHolder.state.value
        assertTrue(state.isOverlayActive)
        assertTrue(state.isExpanded)
        assertEquals("Kushagar Bhai", state.callerTitle)
        assertEquals(HandoverMode.USER_ACTIVE, state.handoverMode)
        assertEquals(1, state.transcriptLines.size)
    }

    @Test
    fun `handoverToAi and takeFromAi switch handover mode and append transcript entries`() {
        CallOverlayStateHolder.startCallSession("Tester", "1234567890", "Connected", isPreviewMode = true)

        CallOverlayStateHolder.handoverToAi()
        var state = CallOverlayStateHolder.state.value
        assertEquals(HandoverMode.AI_HANDLING, state.handoverMode)
        assertEquals("Handover to AI clicked", state.lastActionMessage)
        assertEquals(2, state.transcriptLines.size)

        CallOverlayStateHolder.takeFromAi()
        state = CallOverlayStateHolder.state.value
        assertEquals(HandoverMode.USER_ACTIVE, state.handoverMode)
        assertEquals("Take from AI clicked", state.lastActionMessage)
        assertEquals(3, state.transcriptLines.size)

        assertEquals(HandoverMode.AI_HANDLING, CallOverlayStateHolder.toggleHandover())
        assertEquals(HandoverMode.USER_ACTIVE, CallOverlayStateHolder.toggleHandover())
    }

    @Test
    fun `toggleExpanded and endSession update visibility cleanly`() {
        CallOverlayStateHolder.startCallSession("Caller", "9876543210", "Ringing")
        CallOverlayStateHolder.toggleExpanded()
        assertFalse(CallOverlayStateHolder.state.value.isExpanded)

        CallOverlayStateHolder.endSession()
        assertFalse(CallOverlayStateHolder.state.value.isOverlayActive)
    }
}
