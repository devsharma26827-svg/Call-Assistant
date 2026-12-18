package com.callassistant.ai.telecom

enum class ManagedCallState {
    NEW,
    RINGING,
    DIALING,
    CONNECTING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED,
    OTHER,
    ;

    val isLive: Boolean
        get() = this != DISCONNECTED && this != DISCONNECTING

    val isOngoingNonRinging: Boolean
        get() = this == ACTIVE || this == HOLDING || this == DIALING || this == CONNECTING
}

data class ManagedCallSnapshot(
    val key: Int,
    val state: ManagedCallState,
)

data class AnswerCallPlan(
    val callKeyToHold: Int?,
    val callKeyToAnswer: Int,
)

data class CallRemovalPlan(
    val shouldEndSession: Boolean,
    val callKeyToAutoResume: Int?,
    val nextDisplayCallKey: Int?,
)

/**
 * Pure call-waiting & hold/auto-resume coordinator for AssistantInCallService.
 * Guarantees incoming call waiting never auto-answers over an existing call,
 * answering a waiting call puts the active call on hold, and disconnecting the
 * foreground call automatically resumes the held call.
 */
object CallWaitingPolicy {

    fun shouldArmAutoPickup(
        incomingCallKey: Int,
        trackedCalls: List<ManagedCallSnapshot>,
    ): Boolean {
        return trackedCalls.none { other ->
            other.key != incomingCallKey &&
                (other.state.isOngoingNonRinging || other.state == ManagedCallState.RINGING)
        }
    }

    fun hasOngoingCallExcluding(
        excludedCallKey: Int,
        trackedCalls: List<ManagedCallSnapshot>,
    ): Boolean {
        return trackedCalls.any { other ->
            other.key != excludedCallKey && other.state.isOngoingNonRinging
        }
    }

    fun computeAnswerPlan(
        targetRingingKey: Int,
        trackedCalls: List<ManagedCallSnapshot>,
    ): AnswerCallPlan {
        val activeToHold = trackedCalls.firstOrNull {
            it.key != targetRingingKey && it.state == ManagedCallState.ACTIVE
        }?.key
        return AnswerCallPlan(
            callKeyToHold = activeToHold,
            callKeyToAnswer = targetRingingKey,
        )
    }

    fun computeRemovalPlan(
        removedCallKey: Int,
        trackedCalls: List<ManagedCallSnapshot>,
    ): CallRemovalPlan {
        val remaining = trackedCalls.filter { it.key != removedCallKey && it.state.isLive }
        if (remaining.isEmpty()) {
            return CallRemovalPlan(
                shouldEndSession = true,
                callKeyToAutoResume = null,
                nextDisplayCallKey = null,
            )
        }
        val hasActive = remaining.any { it.state == ManagedCallState.ACTIVE }
        val heldToResume = if (!hasActive) {
            remaining.firstOrNull { it.state == ManagedCallState.HOLDING }?.key
        } else {
            null
        }
        return CallRemovalPlan(
            shouldEndSession = false,
            callKeyToAutoResume = heldToResume,
            nextDisplayCallKey = selectDisplayCallKey(remaining),
        )
    }

    fun selectDisplayCallKey(trackedCalls: List<ManagedCallSnapshot>): Int? {
        val live = trackedCalls.filter { it.state.isLive }
        if (live.isEmpty()) return null
        return live.lastOrNull { it.state == ManagedCallState.RINGING }?.key
            ?: live.lastOrNull { it.state == ManagedCallState.ACTIVE }?.key
            ?: live.lastOrNull {
                it.state == ManagedCallState.DIALING || it.state == ManagedCallState.CONNECTING
            }?.key
            ?: live.lastOrNull { it.state == ManagedCallState.HOLDING }?.key
            ?: live.last().key
    }
}
