package com.callassistant.ai.overlay

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.callassistant.ai.CallAssistantApp
import com.callassistant.ai.MainActivity
import com.callassistant.ai.R
import com.callassistant.ai.telecom.AssistantInCallService
import com.callassistant.ai.ui.theme.CallAssistantTheme
import kotlin.math.roundToInt

class CallOverlayService :
    Service(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_OVERLAY) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        startForegroundSafely()

        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW not granted; skipping floating overlay.")
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        attachOverlayIfNeeded()
        return START_NOT_STICKY
    }

    private fun startForegroundSafely() {
        val openIntent = PendingIntent.getActivity(
            this,
            4001,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CallAssistantApp.CHANNEL_IN_CALL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("AI Call Overlay Active")
            .setContentText("Floating call assistant controls active")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val fgsType = if (hasMic) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                }
                startForeground(
                    OVERLAY_NOTIF_ID,
                    notification,
                    fgsType
                )
            } else {
                startForeground(OVERLAY_NOTIF_ID, notification)
            }
        }.onFailure { error ->
            Log.w(TAG, "startForeground(PHONE_CALL) fallback: ${error.message}")
            runCatching { startForeground(OVERLAY_NOTIF_ID, notification) }
        }
    }

    private fun attachOverlayIfNeeded() {
        if (overlayView != null) return

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 110
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        layoutParams = params

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@CallOverlayService)
            setViewTreeViewModelStoreOwner(this@CallOverlayService)
            setViewTreeSavedStateRegistryOwner(this@CallOverlayService)

            setContent {
                CallAssistantTheme {
                    val state by CallOverlayStateHolder.state.collectAsState()
                    FloatingCallOverlayContent(
                        state = state,
                        onDrag = { dx, dy -> updateOverlayPosition(dx, dy) },
                        onToggleExpand = { CallOverlayStateHolder.toggleExpanded() },
                        onToggleHandover = {
                            val app = application as? CallAssistantApp
                            val newMode = CallOverlayStateHolder.toggleHandover()
                            val voiceEngine = app?.voiceAssistantEngine
                            val audioMode = app?.assistantConfigRepository?.current()?.effectiveAudioMode()
                            if (newMode == HandoverMode.AI_HANDLING) {
                                if (audioMode != null) {
                                    AssistantInCallService.applyAiHandoverAudioRouting(
                                        enableAi = true,
                                        audioMode = audioMode
                                    )
                                }
                                voiceEngine?.startAiVoiceHandling(speakGreeting = true)
                            } else {
                                voiceEngine?.pauseForHumanTakeover()
                                if (audioMode != null) {
                                    AssistantInCallService.applyAiHandoverAudioRouting(
                                        enableAi = false,
                                        audioMode = audioMode
                                    )
                                }
                            }
                            Log.i(TAG, "[OVERLAY_ACTION] Toggled handover -> ${newMode.name} mode=${audioMode?.name}")
                        },
                        onSendWhisper = { instruction ->
                            val voiceEngine = (application as? CallAssistantApp)?.voiceAssistantEngine
                            voiceEngine?.injectWhisperInstruction(instruction)
                            Log.i(TAG, "[OVERLAY_WHISPER] $instruction")
                        },
                        onWhisperFocusChanged = { focused ->
                            setOverlayFocusable(focused)
                        },
                        onDismiss = {
                            Log.i(TAG, "[OVERLAY_ACTION] Preview overlay closed")
                            val voiceEngine = (application as? CallAssistantApp)?.voiceAssistantEngine
                            if (state.isPreviewMode && state.handoverMode == HandoverMode.AI_HANDLING) {
                                voiceEngine?.finishSessionAndSaveNote(explicitDurationSeconds = null)
                            } else {
                                voiceEngine?.pauseForHumanTakeover()
                            }
                            setOverlayFocusable(false)
                            CallOverlayStateHolder.endSession()
                            stopSelfCleanly()
                        }
                    )
                }
            }
        }

        runCatching {
            windowManager?.addView(composeView, params)
            overlayView = composeView
            Log.i(TAG, "[OVERLAY_SHOW] Floating Liquid Glass call overlay attached")
        }.onFailure { error ->
            Log.e(TAG, "Failed to attach floating overlay: ${error.message}", error)
            stopSelfCleanly()
        }
    }

    private fun setOverlayFocusable(focusable: Boolean) {
        val params = layoutParams ?: return
        val view = overlayView ?: return
        val hasNotFocusable = (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0
        if (focusable && hasNotFocusable) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            runCatching { windowManager?.updateViewLayout(view, params) }
        } else if (!focusable && !hasNotFocusable) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { windowManager?.updateViewLayout(view, params) }
        }
    }

    private fun updateOverlayPosition(dx: Float, dy: Float) {
        val params = layoutParams ?: return
        val view = overlayView ?: return
        params.x += dx.roundToInt()
        params.y = (params.y + dy.roundToInt()).coerceAtLeast(40)
        runCatching { windowManager?.updateViewLayout(view, params) }
    }

    private fun stopSelfCleanly() {
        detachOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun detachOverlay() {
        overlayView?.let { view ->
            runCatching { windowManager?.removeViewImmediate(view) }
        }
        overlayView = null
        Log.i(TAG, "[OVERLAY_STOP] Floating call overlay removed")
    }

    override fun onDestroy() {
        detachOverlay()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val TAG = "CallAssistantOverlay"
        private const val OVERLAY_NOTIF_ID = 2005
        private const val ACTION_START_OVERLAY = "com.callassistant.ai.ACTION_START_OVERLAY"
        private const val ACTION_STOP_OVERLAY = "com.callassistant.ai.ACTION_STOP_OVERLAY"

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) {
                Log.w(TAG, "Overlay permission not granted yet; cannot show floating overlay")
                return
            }
            val intent = Intent(context, CallOverlayService::class.java).apply {
                action = ACTION_START_OVERLAY
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallOverlayService::class.java).apply {
                action = ACTION_STOP_OVERLAY
            }
            runCatching { context.startService(intent) }
        }
    }
}
