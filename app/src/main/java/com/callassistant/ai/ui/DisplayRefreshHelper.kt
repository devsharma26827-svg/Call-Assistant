package com.callassistant.ai.ui

import android.app.Activity
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.View

/**
 * Unlocks the display's maximum supported refresh rate (e.g. 120Hz on TECNO KM8)
 * and opts out of Android 15 Adaptive Refresh Rate throttling so Compose scrolling
 * and animations run smoothly at 120 FPS.
 */
object DisplayRefreshHelper {
    private const val TAG = "CallAssistantDisplay"

    fun enableHighRefreshRate(activity: Activity) {
        runCatching {
            val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager?.defaultDisplay
            }
            val currentMode = display?.mode
            val supported = display?.supportedModes.orEmpty()
            val bestMode = if (currentMode != null && supported.isNotEmpty()) {
                supported
                    .filter {
                        it.physicalWidth == currentMode.physicalWidth &&
                            it.physicalHeight == currentMode.physicalHeight
                    }
                    .maxByOrNull { it.refreshRate }
                    ?: supported.maxByOrNull { it.refreshRate }
            } else {
                supported.maxByOrNull { it.refreshRate }
            }

            val window = activity.window ?: return@runCatching
            if (bestMode != null) {
                val attrs = window.attributes
                attrs.preferredDisplayModeId = bestMode.modeId
                attrs.preferredRefreshRate = bestMode.refreshRate
                window.attributes = attrs
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setFrameRatePowerSavingsBalanced(false)
                val targetFps = bestMode?.refreshRate ?: View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                window.decorView.requestedFrameRate = targetFps
            }

            Log.d(
                TAG,
                "[DISPLAY_120HZ] activeMode=${bestMode?.modeId} fps=${bestMode?.refreshRate} cur=${currentMode?.refreshRate}",
            )
        }
    }
}
