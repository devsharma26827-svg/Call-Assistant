package com.callassistant.ai.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ANSWER_CALL -> {
                Log.i(TAG, "Notification action: Answer Call")
                AssistantInCallService.answerCurrentCall()
            }
            ACTION_DECLINE_CALL -> {
                Log.i(TAG, "Notification action: Decline/Disconnect Call")
                AssistantInCallService.rejectOrDisconnectCurrentCall()
            }
        }
    }

    companion object {
        private const val TAG = "CallAssistantInCall"
        const val ACTION_ANSWER_CALL = "com.callassistant.ai.ACTION_ANSWER_CALL"
        const val ACTION_DECLINE_CALL = "com.callassistant.ai.ACTION_DECLINE_CALL"
    }
}
