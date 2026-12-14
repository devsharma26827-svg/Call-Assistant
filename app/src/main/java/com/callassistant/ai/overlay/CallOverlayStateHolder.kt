package com.callassistant.ai.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class HandoverMode(val label: String) {
    USER_ACTIVE("You are handling call"),
    AI_HANDLING("AI Assistant active")
}

enum class TranscriptSpeaker {
    CALLER,
    AI,
    SYSTEM
}

data class TranscriptMessage(
    val id: String = UUID.randomUUID().toString(),
    val speaker: TranscriptSpeaker,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class CallOverlayState(
    val isOverlayActive: Boolean = false,
    val isExpanded: Boolean = true,
    val isPreviewMode: Boolean = false,
    val isCallActivityInForeground: Boolean = false,
    val callerTitle: String = "Unknown",
    val callerNumber: String = "",
    val callStatusLabel: String = "Incoming Call",
    val handoverMode: HandoverMode = HandoverMode.USER_ACTIVE,
    val transcriptLines: List<TranscriptMessage> = emptyList(),
    val lastActionMessage: String = "",
    val autoPickupCountdownSec: Int? = null
)

object CallOverlayStateHolder {

    private val _state = MutableStateFlow(CallOverlayState())
    val state: StateFlow<CallOverlayState> = _state.asStateFlow()

    fun startCallSession(
        callerTitle: String,
        callerNumber: String,
        callStatusLabel: String,
        isPreviewMode: Boolean = false
    ) {
        val introText = if (isPreviewMode) {
            "Phase 2 Overlay Preview ready. Test 'Handover to AI' and 'Take from AI' buttons below."
        } else {
            "Call detected ($callerTitle). Ready for live AI handover controls."
        }

        val currentFg = _state.value.isCallActivityInForeground
        _state.value = CallOverlayState(
            isOverlayActive = true,
            isExpanded = true,
            isPreviewMode = isPreviewMode,
            isCallActivityInForeground = currentFg,
            callerTitle = callerTitle,
            callerNumber = callerNumber,
            callStatusLabel = callStatusLabel,
            handoverMode = HandoverMode.USER_ACTIVE,
            transcriptLines = listOf(
                TranscriptMessage(
                    speaker = TranscriptSpeaker.SYSTEM,
                    text = introText
                )
            ),
            lastActionMessage = "",
            autoPickupCountdownSec = null
        )
    }

    fun updateAutoPickupCountdown(secondsRemaining: Int?) {
        val current = _state.value
        if (!current.isOverlayActive) return
        _state.value = current.copy(autoPickupCountdownSec = secondsRemaining)
    }

    fun updateCallStatus(callStatusLabel: String, callerTitle: String? = null) {
        val current = _state.value
        if (!current.isOverlayActive) return
        _state.value = current.copy(
            callStatusLabel = callStatusLabel,
            callerTitle = callerTitle ?: current.callerTitle
        )
    }

    fun toggleHandover(): HandoverMode {
        val current = _state.value
        return if (current.handoverMode == HandoverMode.AI_HANDLING) {
            takeFromAi()
            HandoverMode.USER_ACTIVE
        } else {
            handoverToAi()
            HandoverMode.AI_HANDLING
        }
    }

    fun takeFromAi() {
        val current = _state.value
        val msg = "Taken over by you — mic & audio returned to user."
        _state.value = current.copy(
            handoverMode = HandoverMode.USER_ACTIVE,
            transcriptLines = (current.transcriptLines + TranscriptMessage(
                speaker = TranscriptSpeaker.SYSTEM,
                text = msg
            )).takeLast(50),
            lastActionMessage = "Take from AI clicked"
        )
    }

    fun handoverToAi() {
        val current = _state.value
        val aiMsg = if (current.isPreviewMode) {
            "Hello ji, main Dev Sir ki assistant bol rahi hoon — batayein kis baare mein baat karni thi?"
        } else {
            "Handed over to AI Assistant — live transcript channel armed."
        }
        _state.value = current.copy(
            handoverMode = HandoverMode.AI_HANDLING,
            transcriptLines = (current.transcriptLines + TranscriptMessage(
                speaker = if (current.isPreviewMode) TranscriptSpeaker.AI else TranscriptSpeaker.SYSTEM,
                text = aiMsg
            )).takeLast(50),
            lastActionMessage = "Handover to AI clicked"
        )
    }

    fun ensureAiHandling() {
        val current = _state.value
        if (current.handoverMode != HandoverMode.AI_HANDLING) {
            _state.value = current.copy(handoverMode = HandoverMode.AI_HANDLING)
        }
    }

    fun appendTranscript(speaker: TranscriptSpeaker, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val current = _state.value
        _state.value = current.copy(
            transcriptLines = (current.transcriptLines + TranscriptMessage(
                speaker = speaker,
                text = trimmed
            )).takeLast(50)
        )
    }

    fun setCallActivityForeground(inForeground: Boolean) {
        val current = _state.value
        if (current.isCallActivityInForeground != inForeground) {
            _state.value = current.copy(isCallActivityInForeground = inForeground)
        }
    }

    fun toggleExpanded() {
        val current = _state.value
        _state.value = current.copy(isExpanded = !current.isExpanded)
    }

    fun endSession() {
        _state.value = CallOverlayState(isOverlayActive = false, isCallActivityInForeground = false)
    }
}
