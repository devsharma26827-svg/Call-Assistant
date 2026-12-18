package com.callassistant.ai.telecom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallWaitingPolicyTest {
    @Test
    fun `never arms 7s auto-pickup when another call is active or held`() {
        val activeCall = ManagedCallSnapshot(key = 101, state = ManagedCallState.ACTIVE)
        val waitingCall = ManagedCallSnapshot(key = 202, state = ManagedCallState.RINGING)

        assertFalse(CallWaitingPolicy.shouldArmAutoPickup(202, listOf(activeCall, waitingCall)))
        assertTrue(CallWaitingPolicy.hasOngoingCallExcluding(202, listOf(activeCall, waitingCall)))

        val heldCall = ManagedCallSnapshot(key = 101, state = ManagedCallState.HOLDING)
        assertFalse(CallWaitingPolicy.shouldArmAutoPickup(202, listOf(heldCall, waitingCall)))
    }

    @Test
    fun `arms auto-pickup normally when only the incoming ringing call exists`() {
        val singleRinging = ManagedCallSnapshot(key = 101, state = ManagedCallState.RINGING)
        assertTrue(CallWaitingPolicy.shouldArmAutoPickup(101, listOf(singleRinging)))
        assertFalse(CallWaitingPolicy.hasOngoingCallExcluding(101, listOf(singleRinging)))
    }

    @Test
    fun `answering incoming call holds active call first`() {
        val activeCall = ManagedCallSnapshot(key = 101, state = ManagedCallState.ACTIVE)
        val waitingCall = ManagedCallSnapshot(key = 202, state = ManagedCallState.RINGING)

        val plan = CallWaitingPolicy.computeAnswerPlan(202, listOf(activeCall, waitingCall))
        assertEquals(101, plan.callKeyToHold)
        assertEquals(202, plan.callKeyToAnswer)
    }

    @Test
    fun `ending second call automatically resumes held call instead of closing session`() {
        val heldFirst = ManagedCallSnapshot(key = 101, state = ManagedCallState.HOLDING)
        val activeSecond = ManagedCallSnapshot(key = 202, state = ManagedCallState.ACTIVE)

        val removalPlan = CallWaitingPolicy.computeRemovalPlan(202, listOf(heldFirst, activeSecond))
        assertFalse(removalPlan.shouldEndSession)
        assertEquals(101, removalPlan.callKeyToAutoResume)
        assertEquals(101, removalPlan.nextDisplayCallKey)
    }

    @Test
    fun `declining waiting call returns display to active call without ending session`() {
        val activeFirst = ManagedCallSnapshot(key = 101, state = ManagedCallState.ACTIVE)
        val ringingSecond = ManagedCallSnapshot(key = 202, state = ManagedCallState.RINGING)

        val removalPlan = CallWaitingPolicy.computeRemovalPlan(202, listOf(activeFirst, ringingSecond))
        assertFalse(removalPlan.shouldEndSession)
        assertNull(removalPlan.callKeyToAutoResume)
        assertEquals(101, removalPlan.nextDisplayCallKey)
    }

    @Test
    fun `ending final remaining call ends session cleanly`() {
        val activeOnly = ManagedCallSnapshot(key = 101, state = ManagedCallState.ACTIVE)

        val removalPlan = CallWaitingPolicy.computeRemovalPlan(101, listOf(activeOnly))
        assertTrue(removalPlan.shouldEndSession)
        assertNull(removalPlan.callKeyToAutoResume)
        assertNull(removalPlan.nextDisplayCallKey)
    }
}
