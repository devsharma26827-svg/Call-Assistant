package com.callassistant.ai.voice

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Builds standard GSM Conditional Call Forwarding MMI dialer intents so incoming
 * no-answer calls route at the carrier level to an AI VoIP/SIP number (Equal AI pattern).
 */
object CarrierForwardingManager {
    fun buildConditionalNoAnswerMmi(forwardToNumber: String, ringSeconds: Int = 5): String? {
        val cleaned = forwardToNumber.trim().replace(" ", "")
        if (cleaned.isEmpty()) return null
        val normalizedSeconds = when {
            ringSeconds <= 5 -> 5
            ringSeconds <= 10 -> 10
            else -> 15
        }
        return "**61*$cleaned*11*$normalizedSeconds#"
    }

    fun buildClearAllForwardingMmi(): String = "##002#"

    fun launchDialMmi(context: Context, mmiCode: String) {
        // Encode '#' as %23 so Android tel: URI parser never drops trailing MMI characters.
        val encoded = Uri.encode(mmiCode)
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
