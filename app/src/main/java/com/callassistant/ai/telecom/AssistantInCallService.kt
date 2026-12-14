package com.callassistant.ai.telecom

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.callassistant.ai.CallAssistantApp
import com.callassistant.ai.IncomingCallActivity
import com.callassistant.ai.R
import com.callassistant.ai.data.model.AiAudioMode
import com.callassistant.ai.overlay.CallOverlayService
import com.callassistant.ai.overlay.CallOverlayStateHolder
import com.callassistant.ai.overlay.TranscriptSpeaker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioRouteKind(val label: String) {
    EARPIECE("Earpiece"),
    SPEAKER("Speaker"),
    BLUETOOTH("Bluetooth"),
    WIRED("Headset")
}

data class ActiveCallUiState(
    val callerName: String?,
    val phoneNumber: String,
    val state: Int,
    val statusLabel: String,
    val connectedAtMillis: Long? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isOnHold: Boolean = false,
    val canHold: Boolean = false,
    val hasBluetoothRoute: Boolean = false,
    val isBluetoothActive: Boolean = false,
    val activeAudioRoute: AudioRouteKind = AudioRouteKind.EARPIECE,
    val autoPickupSecondsRemaining: Int? = null
) {
    val callerDisplay: String
        get() = if (callerName != null) "$callerName ($phoneNumber)" else phoneNumber
}

class AssistantInCallService : InCallService() {

    private var connectedTimestampMillis: Long? = null
    private var currentMuted: Boolean = false
    private var currentSpeakerOn: Boolean = false
    private var currentAudioRoute: AudioRouteKind = AudioRouteKind.EARPIECE
    private var availableEndpointsApi34: List<CallEndpoint> = emptyList()
    private var currentEndpointApi34: CallEndpoint? = null
    private val autoPickupHandler = Handler(Looper.getMainLooper())
    private var autoPickupCountdownRunnable: Runnable? = null
    private var autoPickupRemainingSec: Int? = null
    private var autoPickedUpThisCall: Boolean = false

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            val number = call.details?.handle?.schemeSpecificPart ?: "Unknown"
            Log.i(TAG, "Call state changed: number=$number state=${stateName(state)}")

            if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
                cancelAutoPickupTimer()
                val durationSeconds = connectedTimestampMillis?.let { startedAt ->
                    ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
                }
                (application as? CallAssistantApp)?.voiceAssistantEngine
                    ?.finishSessionAndSaveNote(explicitDurationSeconds = durationSeconds)
                cancelIncomingCallNotification()
                CallOverlayStateHolder.endSession()
                CallOverlayService.stop(this@AssistantInCallService)
                if (currentCall === call) {
                    resetSessionState()
                    currentCall = null
                    _activeCallUiState.value = null
                }
            } else {
                if (state != Call.STATE_RINGING) {
                    cancelAutoPickupTimer()
                }
                val (name, phone) = resolveCallerInfo(call)
                val isNewActiveConnection = state == Call.STATE_ACTIVE && connectedTimestampMillis == null
                if (isNewActiveConnection) {
                    connectedTimestampMillis = System.currentTimeMillis()
                    CallOverlayStateHolder.appendTranscript(
                        TranscriptSpeaker.SYSTEM,
                        "Call connected."
                    )
                }
                syncLiveAudioState()
                publishState(call, state)
                CallOverlayStateHolder.updateCallStatus(
                    callStatusLabel = when (state) {
                        Call.STATE_ACTIVE -> "Connected"
                        Call.STATE_HOLDING -> "On Hold"
                        Call.STATE_RINGING -> "Incoming Call"
                        else -> stateName(state)
                    },
                    callerTitle = name ?: phone
                )
                if (isNewActiveConnection) {
                    CallOverlayService.start(this@AssistantInCallService)
                    val app = application as? CallAssistantApp
                    val voiceEngine = app?.voiceAssistantEngine
                    voiceEngine?.onCallConnected(
                        callerName = name ?: phone,
                        phoneNumber = phone,
                        wasAutoPickedUp = autoPickedUpThisCall
                    )
                    if (autoPickedUpThisCall) {
                        val effectiveMode = app?.assistantConfigRepository?.current()?.effectiveAudioMode()
                            ?: AiAudioMode.PRIVATE_EARPIECE
                        CallOverlayStateHolder.handoverToAi()
                        applyAiHandoverAudioRouting(enableAi = true, audioMode = effectiveMode)
                        voiceEngine?.startAiVoiceHandling(speakGreeting = true)
                    }
                }
                if (state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING) {
                    postSilentStatusNotification(
                        display = if (name != null) "$name ($phone)" else phone,
                        isRinging = false
                    )
                }
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            super.onDetailsChanged(call, details)
            if (currentCall === call) {
                publishState(call, details.state)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeServiceInstance = this
    }

    override fun onDestroy() {
        if (activeServiceInstance === this) {
            activeServiceInstance = null
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? {
        Log.i(TAG, "AssistantInCallService bound by Telecom framework")
        // Never return null; returning null revokes ROLE_DIALER eligibility.
        return super.onBind(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        resetSessionState()
        currentCall = call
        connectedTimestampMillis = if (call.details?.state == Call.STATE_ACTIVE) {
            System.currentTimeMillis()
        } else {
            null
        }
        call.registerCallback(callCallback)

        syncLiveAudioState()

        val number = call.details?.handle?.schemeSpecificPart ?: "Unknown"
        val state = call.details?.state ?: Call.STATE_NEW
        Log.i(TAG, "onCallAdded: number=$number state=${stateName(state)}")

        val (name, phone) = resolveCallerInfo(call)
        val display = if (name != null) "$name ($phone)" else phone
        publishState(call, state)

        CallOverlayStateHolder.startCallSession(
            callerTitle = name ?: phone,
            callerNumber = phone,
            callStatusLabel = when (state) {
                Call.STATE_RINGING -> "Incoming Call"
                Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling..."
                Call.STATE_ACTIVE -> "Connected"
                else -> stateName(state)
            },
            isPreviewMode = false
        )
        CallOverlayService.start(this)

        val launched = launchCallScreen()
        if (state == Call.STATE_RINGING) {
            if (launched) {
                postSilentStatusNotification(display, isRinging = true)
            } else {
                postFallbackRingingNotification(display)
            }
            (application as? CallAssistantApp)?.voiceAssistantEngine?.prewarmTts()
            armAllCallerAutoPickup(call, display)
        } else if (state == Call.STATE_DIALING || state == Call.STATE_CONNECTING || state == Call.STATE_ACTIVE) {
            postSilentStatusNotification(display, isRinging = false)
            if (state == Call.STATE_ACTIVE) {
                (application as? CallAssistantApp)?.voiceAssistantEngine?.onCallConnected(
                    callerName = name ?: phone,
                    phoneNumber = phone,
                    wasAutoPickedUp = false
                )
            }
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        cancelAutoPickupTimer()
        val durationSeconds = connectedTimestampMillis?.let { startedAt ->
            ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
        }
        (application as? CallAssistantApp)?.voiceAssistantEngine
            ?.finishSessionAndSaveNote(explicitDurationSeconds = durationSeconds)
        cancelIncomingCallNotification()
        CallOverlayStateHolder.endSession()
        CallOverlayService.stop(this)
        if (currentCall === call) {
            resetSessionState()
            currentCall = null
            _activeCallUiState.value = null
        }
        val number = call.details?.handle?.schemeSpecificPart ?: "Unknown"
        Log.i(TAG, "onCallRemoved: number=$number")
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        currentMuted = isMuted
        _activeCallUiState.value = _activeCallUiState.value?.copy(isMuted = isMuted)
    }

    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            currentEndpointApi34 = callEndpoint
            currentAudioRoute = mapEndpointType(callEndpoint.endpointType)
            currentSpeakerOn = callEndpoint.endpointType == CallEndpoint.TYPE_SPEAKER
            _activeCallUiState.value = _activeCallUiState.value?.copy(
                isSpeakerOn = currentSpeakerOn,
                isBluetoothActive = callEndpoint.endpointType == CallEndpoint.TYPE_BLUETOOTH,
                activeAudioRoute = currentAudioRoute
            )
            Log.i(TAG, "CallEndpoint changed: ${callEndpoint.endpointName} (type=${callEndpoint.endpointType})")
        }
    }

    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            availableEndpointsApi34 = availableEndpoints
            val hasBt = availableEndpoints.any { it.endpointType == CallEndpoint.TYPE_BLUETOOTH }
            _activeCallUiState.value = _activeCallUiState.value?.copy(hasBluetoothRoute = hasBt)
            Log.d(TAG, "Available endpoints: ${availableEndpoints.map { it.endpointName }} (hasBt=$hasBt)")
        }
    }

    @Deprecated("Handled via onCallEndpointChanged on Android 14+")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && audioState != null) {
            currentMuted = audioState.isMuted
            currentSpeakerOn = audioState.route == CallAudioState.ROUTE_SPEAKER
            currentAudioRoute = when (audioState.route) {
                CallAudioState.ROUTE_SPEAKER -> AudioRouteKind.SPEAKER
                CallAudioState.ROUTE_BLUETOOTH -> AudioRouteKind.BLUETOOTH
                CallAudioState.ROUTE_WIRED_HEADSET -> AudioRouteKind.WIRED
                else -> AudioRouteKind.EARPIECE
            }
            val hasBt = (audioState.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH) != 0
            _activeCallUiState.value = _activeCallUiState.value?.copy(
                isMuted = currentMuted,
                isSpeakerOn = currentSpeakerOn,
                isBluetoothActive = currentAudioRoute == AudioRouteKind.BLUETOOTH,
                activeAudioRoute = currentAudioRoute,
                hasBluetoothRoute = hasBt
            )
            Log.d(TAG, "Legacy CallAudioState changed: route=${audioState.route}")
        }
    }

    private fun resetSessionState() {
        cancelAutoPickupTimer()
        connectedTimestampMillis = null
        autoPickedUpThisCall = false
        currentMuted = false
        currentSpeakerOn = false
        currentAudioRoute = AudioRouteKind.EARPIECE
        currentEndpointApi34 = null
    }

    private fun armAllCallerAutoPickup(call: Call, display: String) {
        cancelAutoPickupTimer()
        val config = (application as? CallAssistantApp)?.assistantConfigRepository?.current() ?: return
        if (!config.autoPickupEnabled) return

        val effectiveMode = config.effectiveAudioMode()
        if (effectiveMode == AiAudioMode.SILENT_VOIP_BRIDGE || effectiveMode == AiAudioMode.PRIVATE_EARPIECE) {
            // Never locally answer GSM calls onto phone speaker in Silent Cloud / Private modes:
            // When *61* CCF is set, carrier forwards silently after ringing; without CCF, warn instead of loudspeaker noise.
            val overlayNote = if (config.aiForwardNumber.isNotBlank()) {
                "Silent Cloud Bridge ready — carrier *61* will forward to LiveKit AI after ${config.normalizedDelaySeconds()}s (0 phone sound)."
            } else {
                "Silent mode active (0 meeting noise). Enable Shizuku Direct Call or add +91 CCF in Settings."
            }
            CallOverlayStateHolder.appendTranscript(TranscriptSpeaker.SYSTEM, overlayNote)
            Log.i(TAG, "[SILENT_CLOUD_MODE] Skipping local SIM call.answer() (mode=${effectiveMode.name}, ccfSet=${config.aiForwardNumber.isNotBlank()})")
            return
        }

        val totalSeconds = config.normalizedDelaySeconds()
        autoPickupRemainingSec = totalSeconds
        updateCountdownUi(totalSeconds)
        Log.i(TAG, "[AUTO_PICKUP_TIMER] Armed ${totalSeconds}s all-caller auto-pickup for $display")

        val tick = object : Runnable {
            override fun run() {
                val activeCall = currentCall
                if (activeCall !== call || activeCall.details?.state != Call.STATE_RINGING) {
                    cancelAutoPickupTimer()
                    return
                }
                val currentSec = autoPickupRemainingSec ?: 0
                if (currentSec <= 1) {
                    autoPickupRemainingSec = null
                    updateCountdownUi(null)
                    autoPickedUpThisCall = true
                    Log.i(TAG, "[AUTO_PICKUP_TRIGGER] ${totalSeconds}s elapsed with no user pickup -> answering & handing over to AI")
                    CallOverlayStateHolder.appendTranscript(
                        TranscriptSpeaker.SYSTEM,
                        "Auto-picked up after ${totalSeconds}s — AI Voice Assistant active."
                    )
                    call.answer(VideoProfile.STATE_AUDIO_ONLY)
                } else {
                    val nextSec = currentSec - 1
                    autoPickupRemainingSec = nextSec
                    updateCountdownUi(nextSec)
                    autoPickupHandler.postDelayed(this, 1000L)
                }
            }
        }
        autoPickupCountdownRunnable = tick
        autoPickupHandler.postDelayed(tick, 1000L)
    }

    private fun cancelAutoPickupTimer() {
        autoPickupCountdownRunnable?.let { autoPickupHandler.removeCallbacks(it) }
        autoPickupCountdownRunnable = null
        autoPickupRemainingSec = null
        updateCountdownUi(null)
    }

    private fun updateCountdownUi(seconds: Int?) {
        _activeCallUiState.value = _activeCallUiState.value?.copy(autoPickupSecondsRemaining = seconds)
        CallOverlayStateHolder.updateAutoPickupCountdown(seconds)
    }

    private fun syncLiveAudioState() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val ep = currentCallEndpoint ?: currentEndpointApi34
            if (ep != null) {
                currentEndpointApi34 = ep
                currentAudioRoute = mapEndpointType(ep.endpointType)
                currentSpeakerOn = ep.endpointType == CallEndpoint.TYPE_SPEAKER
            }
        } else {
            @Suppress("DEPRECATION")
            val legacy = callAudioState
            if (legacy != null) {
                currentMuted = legacy.isMuted
                currentSpeakerOn = legacy.route == CallAudioState.ROUTE_SPEAKER
                currentAudioRoute = when (legacy.route) {
                    CallAudioState.ROUTE_SPEAKER -> AudioRouteKind.SPEAKER
                    CallAudioState.ROUTE_BLUETOOTH -> AudioRouteKind.BLUETOOTH
                    CallAudioState.ROUTE_WIRED_HEADSET -> AudioRouteKind.WIRED
                    else -> AudioRouteKind.EARPIECE
                }
            }
        }
    }

    private fun resolveCallerInfo(call: Call): Pair<String?, String> {
        val number = call.details?.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: "Unknown"
        val contactName = ContactLookupHelper.lookupDisplayName(this, number)
        val callerDisplayName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
        return (contactName ?: callerDisplayName) to number
    }

    private fun publishState(call: Call, state: Int) {
        val (callerName, phoneNumber) = resolveCallerInfo(call)
        val details = call.details
        val canHold = details != null && (
            details.can(Call.Details.CAPABILITY_HOLD) ||
                details.can(Call.Details.CAPABILITY_SUPPORT_HOLD)
            )
        val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            availableEndpointsApi34.any { it.endpointType == CallEndpoint.TYPE_BLUETOOTH }
        } else {
            @Suppress("DEPRECATION")
            ((callAudioState?.supportedRouteMask ?: 0) and CallAudioState.ROUTE_BLUETOOTH) != 0
        }

        _activeCallUiState.value = ActiveCallUiState(
            callerName = callerName,
            phoneNumber = phoneNumber,
            state = state,
            statusLabel = when (state) {
                Call.STATE_RINGING -> "Incoming Call"
                Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling..."
                Call.STATE_ACTIVE -> "Connected"
                Call.STATE_HOLDING -> "On Hold"
                else -> stateName(state)
            },
            connectedAtMillis = connectedTimestampMillis,
            isMuted = currentMuted,
            isSpeakerOn = currentSpeakerOn,
            isOnHold = state == Call.STATE_HOLDING,
            canHold = canHold,
            hasBluetoothRoute = hasBt,
            isBluetoothActive = currentAudioRoute == AudioRouteKind.BLUETOOTH,
            activeAudioRoute = currentAudioRoute,
            autoPickupSecondsRemaining = if (state == Call.STATE_RINGING) autoPickupRemainingSec else null
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun mapEndpointType(type: Int): AudioRouteKind = when (type) {
        CallEndpoint.TYPE_SPEAKER -> AudioRouteKind.SPEAKER
        CallEndpoint.TYPE_BLUETOOTH -> AudioRouteKind.BLUETOOTH
        CallEndpoint.TYPE_WIRED_HEADSET -> AudioRouteKind.WIRED
        else -> AudioRouteKind.EARPIECE
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun switchToEndpointType(targetType: Int) {
        val endpoint = availableEndpointsApi34.firstOrNull { it.endpointType == targetType }
        if (endpoint == null) {
            Log.w(TAG, "Endpoint type=$targetType not in availableEndpoints=${availableEndpointsApi34.map { it.endpointType }}")
            // Fallback to legacy audio route if endpoints list has not arrived yet
            @Suppress("DEPRECATION")
            setAudioRoute(
                if (targetType == CallEndpoint.TYPE_SPEAKER) CallAudioState.ROUTE_SPEAKER
                else CallAudioState.ROUTE_WIRED_OR_EARPIECE
            )
            return
        }

        requestCallEndpointChange(
            endpoint,
            mainExecutor,
            object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) {
                    currentEndpointApi34 = endpoint
                    currentAudioRoute = mapEndpointType(endpoint.endpointType)
                    currentSpeakerOn = endpoint.endpointType == CallEndpoint.TYPE_SPEAKER
                    _activeCallUiState.value = _activeCallUiState.value?.copy(
                        isSpeakerOn = currentSpeakerOn,
                        isBluetoothActive = endpoint.endpointType == CallEndpoint.TYPE_BLUETOOTH,
                        activeAudioRoute = currentAudioRoute
                    )
                    Log.i(TAG, "Switched CallEndpoint to ${endpoint.endpointName}")
                }

                override fun onError(error: CallEndpointException) {
                    Log.w(TAG, "CallEndpoint switch failed: ${error.message}")
                }
            }
        )
    }

    private fun launchCallScreen(): Boolean {
        return runCatching {
            val intent = Intent(this, IncomingCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            startActivity(intent)
            true
        }.getOrElse { error ->
            Log.w(TAG, "Could not launch IncomingCallActivity directly: ${error.message}")
            false
        }
    }

    private fun postSilentStatusNotification(display: String, isRinging: Boolean) {
        if (!hasNotificationPermission()) return

        val callUiIntent = createCallUiPendingIntent()
        val builder = NotificationCompat.Builder(this, CallAssistantApp.CHANNEL_IN_CALL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (isRinging) "Incoming Call" else "Ongoing Call")
            .setContentText("$display • Tap to return to call")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(callUiIntent)

        getSystemService(NotificationManager::class.java)?.notify(INCOMING_CALL_NOTIF_ID, builder.build())
    }

    private fun postFallbackRingingNotification(display: String) {
        if (!hasNotificationPermission()) return

        val callUiIntent = createCallUiPendingIntent()
        val answerIntent = PendingIntent.getBroadcast(
            this,
            3002,
            Intent(this, CallActionReceiver::class.java).apply {
                action = CallActionReceiver.ACTION_ANSWER_CALL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val declineIntent = PendingIntent.getBroadcast(
            this,
            3003,
            Intent(this, CallActionReceiver::class.java).apply {
                action = CallActionReceiver.ACTION_DECLINE_CALL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CallAssistantApp.CHANNEL_IN_CALL_FALLBACK)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Incoming Call")
            .setContentText(display)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(callUiIntent)
            .setFullScreenIntent(callUiIntent, true)
            .addAction(0, "Answer", answerIntent)
            .addAction(0, "Decline", declineIntent)

        getSystemService(NotificationManager::class.java)?.notify(INCOMING_CALL_NOTIF_ID, builder.build())
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createCallUiPendingIntent(): PendingIntent {
        return PendingIntent.getActivity(
            this,
            3001,
            Intent(this, IncomingCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelIncomingCallNotification() {
        getSystemService(NotificationManager::class.java)?.cancel(INCOMING_CALL_NOTIF_ID)
    }

    private fun stateName(state: Int): String = when (state) {
        Call.STATE_NEW -> "NEW"
        Call.STATE_RINGING -> "RINGING"
        Call.STATE_DIALING -> "DIALING"
        Call.STATE_ACTIVE -> "ACTIVE"
        Call.STATE_HOLDING -> "HOLDING"
        Call.STATE_DISCONNECTING -> "DISCONNECTING"
        Call.STATE_DISCONNECTED -> "DISCONNECTED"
        Call.STATE_CONNECTING -> "CONNECTING"
        else -> "STATE_$state"
    }

    companion object {
        const val TAG = "CallAssistantInCall"
        private const val INCOMING_CALL_NOTIF_ID = 2002

        @Volatile
        private var currentCall: Call? = null

        @Volatile
        private var activeServiceInstance: AssistantInCallService? = null

        private val _activeCallUiState = MutableStateFlow<ActiveCallUiState?>(null)
        val activeCallUiState: StateFlow<ActiveCallUiState?> = _activeCallUiState.asStateFlow()

        fun answerCurrentCall() {
            activeServiceInstance?.cancelAutoPickupTimer()
            activeServiceInstance?.autoPickedUpThisCall = false
            currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
        }

        fun hasActiveCall(): Boolean = currentCall != null

        fun setMuteMode(muted: Boolean) {
            val service = activeServiceInstance ?: return
            service.setMuted(muted)
            service.currentMuted = muted
            _activeCallUiState.value = _activeCallUiState.value?.copy(isMuted = muted)
        }

        fun applyAiHandoverAudioRouting(enableAi: Boolean, audioMode: AiAudioMode) {
            if (!hasActiveCall()) return
            if (enableAi) {
                when (audioMode) {
                    AiAudioMode.SHIZUKU_TELEPHONY -> {
                        // Phone stays completely silent (speaker OFF, mic muted); Shizuku injects AI via Telephony Tx.
                        setSpeakerMode(false)
                        setMuteMode(true)
                    }

                    AiAudioMode.SILENT_VOIP_BRIDGE -> {
                        // Phone stays completely silent; VoIP bridge speaks directly on PSTN leg.
                        setSpeakerMode(false)
                        setMuteMode(true)
                    }

                    AiAudioMode.PRIVATE_EARPIECE -> {
                        // Never trigger loudspeaker or mic loopback/echo in owner phone while AI handles call.
                        setSpeakerMode(false)
                        setMuteMode(true)
                    }

                    AiAudioMode.SPEAKER_DEMO -> {
                        setSpeakerMode(true)
                        setMuteMode(false)
                    }
                }
            } else {
                // Take from AI -> immediate private earpiece/headset + active user mic!
                setSpeakerMode(false)
                setMuteMode(false)
            }
            Log.i(TAG, "[HANDOVER_AUDIO] enableAi=$enableAi mode=${audioMode.name}")
        }

        fun setSpeakerMode(enableSpeaker: Boolean) {
            val service = activeServiceInstance ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val targetType = if (enableSpeaker) {
                    CallEndpoint.TYPE_SPEAKER
                } else {
                    service.availableEndpointsApi34.firstOrNull {
                        it.endpointType == CallEndpoint.TYPE_WIRED_HEADSET
                    }?.endpointType ?: CallEndpoint.TYPE_EARPIECE
                }
                service.switchToEndpointType(targetType)
            } else {
                @Suppress("DEPRECATION")
                service.setAudioRoute(
                    if (enableSpeaker) CallAudioState.ROUTE_SPEAKER
                    else CallAudioState.ROUTE_WIRED_OR_EARPIECE
                )
            }
        }

        fun rejectOrDisconnectCurrentCall() {
            activeServiceInstance?.cancelAutoPickupTimer()
            val call = currentCall ?: return
            if (call.details?.state == Call.STATE_RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        }

        fun toggleMute() {
            val service = activeServiceInstance ?: return
            val nextMuted = !(_activeCallUiState.value?.isMuted ?: false)
            service.setMuted(nextMuted)
            service.currentMuted = nextMuted
            _activeCallUiState.value = _activeCallUiState.value?.copy(isMuted = nextMuted)
        }

        fun toggleSpeaker() {
            val service = activeServiceInstance ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val liveEndpointType = service.currentCallEndpoint?.endpointType
                    ?: service.currentEndpointApi34?.endpointType
                val currentlySpeaker = liveEndpointType == CallEndpoint.TYPE_SPEAKER
                val turnOnSpeaker = !currentlySpeaker
                val targetType = if (turnOnSpeaker) {
                    CallEndpoint.TYPE_SPEAKER
                } else {
                    service.availableEndpointsApi34.firstOrNull {
                        it.endpointType == CallEndpoint.TYPE_WIRED_HEADSET
                    }?.endpointType ?: CallEndpoint.TYPE_EARPIECE
                }
                service.switchToEndpointType(targetType)
            } else {
                @Suppress("DEPRECATION")
                val currentlySpeaker = service.callAudioState?.route == CallAudioState.ROUTE_SPEAKER
                val turnOnSpeaker = !currentlySpeaker
                @Suppress("DEPRECATION")
                service.setAudioRoute(
                    if (turnOnSpeaker) CallAudioState.ROUTE_SPEAKER
                    else CallAudioState.ROUTE_WIRED_OR_EARPIECE
                )
            }
        }

        fun toggleBluetooth() {
            val service = activeServiceInstance ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val liveEndpointType = service.currentCallEndpoint?.endpointType
                    ?: service.currentEndpointApi34?.endpointType
                val currentlyBt = liveEndpointType == CallEndpoint.TYPE_BLUETOOTH
                val targetType = if (!currentlyBt) {
                    CallEndpoint.TYPE_BLUETOOTH
                } else {
                    service.availableEndpointsApi34.firstOrNull {
                        it.endpointType == CallEndpoint.TYPE_WIRED_HEADSET
                    }?.endpointType ?: CallEndpoint.TYPE_EARPIECE
                }
                service.switchToEndpointType(targetType)
            } else {
                @Suppress("DEPRECATION")
                val currentlyBt = service.callAudioState?.route == CallAudioState.ROUTE_BLUETOOTH
                @Suppress("DEPRECATION")
                service.setAudioRoute(
                    if (!currentlyBt) CallAudioState.ROUTE_BLUETOOTH
                    else CallAudioState.ROUTE_WIRED_OR_EARPIECE
                )
            }
        }

        fun toggleHold() {
            val call = currentCall ?: return
            if (call.details?.state == Call.STATE_HOLDING) {
                call.unhold()
            } else {
                call.hold()
            }
        }

        fun sendDtmfTone(digit: Char) {
            val call = currentCall ?: return
            call.playDtmfTone(digit)
            call.stopDtmfTone()
        }
    }
}
