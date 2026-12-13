package com.callassistant.ai.telecom

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.callassistant.ai.CallAssistantApp
import com.callassistant.ai.MainActivity
import com.callassistant.ai.R
import com.callassistant.ai.data.model.CallDirection

class AssistantCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val rawNumber = callDetails.handle?.schemeSpecificPart
        val resolvedContactName = ContactLookupHelper.lookupDisplayName(this, rawNumber)

        val event = CallDetailsExtractor.fromCallDetails(
            callDetails = callDetails,
            resolvedContactName = resolvedContactName
        )

        Log.i(
            TAG,
            "[CALL_ALERT] Incoming call screening triggered | " +
                "direction=${event.direction} | " +
                "number=${event.phoneNumber} | " +
                "callerName=${event.contactName ?: "Unknown"} | " +
                "presentation=${event.presentationLabel} | " +
                "verification=${event.verificationStatus} | " +
                "securityStatus=${event.securityStatus}"
        )

        val app = application as? CallAssistantApp
        val isBlockedCaller = app?.blockedNumbersRepository?.isBlocked(event.phoneNumber) == true
        val recordedEvent = if (isBlockedCaller) {
            event.copy(screeningAction = "Blocked by User")
        } else {
            event
        }
        app?.callEventRepository?.recordEvent(recordedEvent)

        val holdsDialerRole = getSystemService(RoleManager::class.java)
            ?.isRoleHeld(RoleManager.ROLE_DIALER) == true

        if (!isBlockedCaller && event.direction == CallDirection.INCOMING && !holdsDialerRole) {
            postCallAlertNotification(
                phoneNumber = event.phoneNumber,
                callerName = event.contactName
            )
        }

        val response = if (isBlockedCaller) {
            Log.i(TAG, "[CALL_BLOCKED] Disallowing & rejecting blocked caller=${event.phoneNumber}")
            CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(true)
                .build()
        } else {
            CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build()
        }

        respondToCall(callDetails, response)
    }

    private fun postCallAlertNotification(phoneNumber: String, callerName: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayTitle = callerName?.let { "$it ($phoneNumber)" } ?: phoneNumber
        val notification = NotificationCompat.Builder(this, CallAssistantApp.CHANNEL_CALL_SCREENING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Call Detected (Phase 1 Monitor)")
            .setContentText("Incoming: $displayTitle")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val TAG = "CallAssistantScreening"
        private const val NOTIFICATION_ID = 2001
    }
}
