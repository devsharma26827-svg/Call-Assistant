package com.callassistant.ai

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.callassistant.ai.overlay.CallOverlayStateHolder
import com.callassistant.ai.overlay.HandoverMode
import com.callassistant.ai.overlay.LiveAiTranscriptAndControlsPanel
import com.callassistant.ai.telecom.ActiveCallUiState
import com.callassistant.ai.telecom.AssistantInCallService
import com.callassistant.ai.ui.theme.CallAssistantTheme
import com.callassistant.ai.ui.theme.DialPadDotsGlyph
import com.callassistant.ai.ui.theme.FloatingMenuAnchor
import com.callassistant.ai.ui.theme.FloatingMenuItemData
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassBackdrop
import com.callassistant.ai.ui.theme.OneDialerAvatarPalette
import com.callassistant.ai.ui.theme.OneDialerShapes
import com.callassistant.ai.ui.theme.OneDialerUiPrefs
import com.callassistant.ai.ui.theme.OneUIFloatingMenuPopup
import com.callassistant.ai.ui.theme.SquircleCornerShape
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.rubberBandPull
import com.callassistant.ai.ui.theme.callFrostSurface
import com.callassistant.ai.ui.theme.floatingMenuAnchor
import com.callassistant.ai.ui.theme.onePalette
import com.callassistant.ai.ui.theme.raisedCallBody
import com.callassistant.ai.ui.theme.smokeGlassSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class IncomingCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.callassistant.ai.ui.DisplayRefreshHelper.enableHighRefreshRate(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        setContent {
            // One Dialer's call screen is always dark over the caller aurora backdrop
            CallAssistantTheme(forceDark = true) {
                val callState by AssistantInCallService.activeCallUiState.collectAsState()

                LaunchedEffect(callState) {
                    if (callState == null) {
                        finish()
                    }
                }

                val currentState = callState
                val auroraTint = remember(currentState?.callerName, currentState?.phoneNumber) {
                    val seed = currentState?.callerName ?: currentState?.phoneNumber.orEmpty()
                    if (seed.isBlank()) Color(0xFF0492D8) else OneDialerAvatarPalette.colorFor(seed)
                }

                if (currentState != null) {
                    OneDialerInCallScreen(
                        callState = currentState,
                        auroraTint = auroraTint,
                    )
                } else {
                    LiquidGlassBackdrop(intense = true, animateOrbs = false) {}
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.callassistant.ai.ui.DisplayRefreshHelper.enableHighRefreshRate(this)
        CallOverlayStateHolder.setCallActivityForeground(true)
    }

    override fun onPause() {
        CallOverlayStateHolder.setCallActivityForeground(false)
        super.onPause()
    }
}

@Composable
private fun OneDialerInCallScreen(
    callState: ActiveCallUiState,
    auroraTint: Color,
) {
    val context = LocalContext.current
    val overlayState by CallOverlayStateHolder.state.collectAsState()
    val isRinging = callState.state == Call.STATE_RINGING
    val isConnectedOrHold = callState.state == Call.STATE_ACTIVE || callState.state == Call.STATE_HOLDING

    var showKeypad by remember { mutableStateOf(false) }
    var dtmfBuffer by remember { mutableStateOf("") }
    var showAiSheet by remember { mutableStateOf(false) }
    var showQuickReplies by remember { mutableStateOf(false) }

    BackHandler(enabled = showKeypad || showAiSheet) {
        when {
            showAiSheet -> showAiSheet = false
            showKeypad -> showKeypad = false
        }
    }

    val keypadProgress by animateFloatAsState(
        targetValue = if (showKeypad && !isRinging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 220f),
        label = "in_call_keypad_morph",
    )

    var elapsedSeconds by remember(callState.connectedAtMillis) { mutableLongStateOf(0L) }
    LaunchedEffect(isConnectedOrHold, callState.connectedAtMillis) {
        val connectedAt = callState.connectedAtMillis
        if (isConnectedOrHold && connectedAt != null) {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - connectedAt) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    var callingDots by remember { mutableIntStateOf(3) }
    LaunchedEffect(callState.state) {
        if (callState.state == Call.STATE_DIALING || callState.state == Call.STATE_CONNECTING) {
            while (true) {
                delay(400L)
                callingDots = (callingDots + 1) % 4
            }
        }
    }

    val primaryTitle = callState.callerName?.takeIf { it.isNotBlank() } ?: callState.phoneNumber
    val secondaryNumber = if (callState.callerName != null) callState.phoneNumber else ""
    val statusText = when {
        callState.isOnHold -> "On hold"
        isConnectedOrHold -> "%02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60)
        isRinging && callState.autoPickupSecondsRemaining != null ->
            "AI auto-pickup in ${callState.autoPickupSecondsRemaining}s"
        callState.state == Call.STATE_DIALING || callState.state == Call.STATE_CONNECTING ->
            "Calling" + ".".repeat(callingDots)
        else -> callState.statusLabel
    }

    val holdPulse = rememberInfiniteTransition(label = "hold_pulse")
    val holdAlpha by holdPulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "hold_alpha",
    )

    LiquidGlassBackdrop(
        intense = true,
        animateOrbs = true,
        auroraTint = auroraTint,
        dimProgress = keypadProgress,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(48.dp))

            // ColorOS 17 CallHeader (36sp Semibold Name / DTMF Digits, Number 90%, Status 60-90%)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val showDigitsInHeader = showKeypad && dtmfBuffer.isNotEmpty()
                Text(
                    text = if (showDigitsInHeader) dtmfBuffer else primaryTitle,
                    fontSize = 36.sp,
                    lineHeight = 41.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp,
                    color = Color.White.copy(alpha = if (callState.isOnHold) 0.55f else 1f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val subLine = if (showDigitsInHeader) primaryTitle else secondaryNumber
                if (subLine.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subLine,
                        fontSize = 16.sp,
                        color = Color.White.copy(alpha = 0.90f * (1f - keypadProgress * 0.3f)),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = statusText,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(
                        alpha = if (callState.isOnHold) holdAlpha else 0.85f
                    ),
                    textAlign = TextAlign.Center,
                )

                // Compact AI Assistant Pill (expandable for live Whisper & Transcript)
                if (!isRinging || callState.autoPickupSecondsRemaining != null) {
                    Spacer(modifier = Modifier.height(18.dp))
                    val isAiActive = overlayState.handoverMode == HandoverMode.AI_HANDLING
                    Box(
                        modifier = Modifier
                            .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = { showAiSheet = !showAiSheet })
                            .callFrostSurface(shape = OneDialerShapes.Round, forCallScreen = true)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isAiActive) GlassPalette.PhoneGreen else Color.White.copy(alpha = 0.7f)),
                            )
                            Text(
                                text = when {
                                    isAiActive -> "AI Handling • Tap for Whisper"
                                    isRinging && callState.autoPickupSecondsRemaining != null ->
                                        "Auto-AI in ${callState.autoPickupSecondsRemaining}s"
                                    else -> "AI Whisper & Notes"
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Expandable Live AI Transcript & Whisper Box
                AnimatedVisibility(
                    visible = showAiSheet && !isRinging,
                    enter = fadeIn(tween(200)) + expandVertically(),
                    exit = fadeOut(tween(150)) + shrinkVertically(),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 14.dp)
                            .fillMaxWidth()
                            .smokeGlassSurface(shape = SquircleCornerShape(24.dp), modal = true)
                            .padding(12.dp),
                    ) {
                        LiveAiTranscriptAndControlsPanel(
                            state = overlayState,
                            transcriptBoxHeightDp = 136,
                            onToggleHandover = {
                                val app = context.applicationContext as? CallAssistantApp
                                val newMode = CallOverlayStateHolder.toggleHandover()
                                val voiceEngine = app?.voiceAssistantEngine
                                val audioMode = app?.assistantConfigRepository?.current()?.effectiveAudioMode()
                                if (newMode == HandoverMode.AI_HANDLING) {
                                    if (audioMode != null) {
                                        AssistantInCallService.applyAiHandoverAudioRouting(enableAi = true, audioMode = audioMode)
                                    }
                                    voiceEngine?.startAiVoiceHandling(speakGreeting = true)
                                } else {
                                    voiceEngine?.pauseForHumanTakeover()
                                    if (audioMode != null) {
                                        AssistantInCallService.applyAiHandoverAudioRouting(enableAi = false, audioMode = audioMode)
                                    }
                                }
                            },
                            onSendWhisper = { text ->
                                val app = context.applicationContext as? CallAssistantApp
                                app?.voiceAssistantEngine?.injectWhisperInstruction(text)
                            },
                            onMarkRelevant = {
                                val app = context.applicationContext as? CallAssistantApp
                                app?.voiceAssistantEngine?.triggerRelevantConnect {
                                    val audioMode = app.assistantConfigRepository.current().effectiveAudioMode()
                                    AssistantInCallService.applyAiHandoverAudioRouting(enableAi = false, audioMode = audioMode)
                                }
                            },
                            onMarkIrrelevant = {
                                val app = context.applicationContext as? CallAssistantApp
                                val audioMode = app?.assistantConfigRepository?.current()?.effectiveAudioMode()
                                if (audioMode != null) {
                                    AssistantInCallService.applyAiHandoverAudioRouting(enableAi = true, audioMode = audioMode)
                                }
                                app?.voiceAssistantEngine?.triggerIrrelevantDecline()
                            },
                        )
                    }
                }
            }

            // Bottom Controls: Incoming Swipe Balls OR Connected CallControlPanel
            AnimatedContent(
                targetState = isRinging,
                transitionSpec = {
                    fadeIn(tween(320, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(240, easing = FastOutSlowInEasing)))
                },
                label = "call_incoming_connected_switch",
            ) { ringing ->
                if (ringing) {
                    OneDialerIncomingControls(
                        canDeclineWithSms = callState.phoneNumber.isNotBlank(),
                        onAnswer = { AssistantInCallService.answerCurrentCall() },
                        onDecline = { AssistantInCallService.rejectOrDisconnectCurrentCall() },
                        onDeclineWithSms = { showQuickReplies = true },
                    )
                } else {
                    OneDialerCallControlPanel(
                        callState = callState,
                        isAiHandling = overlayState.handoverMode == HandoverMode.AI_HANDLING,
                        keypadOpen = showKeypad,
                        keypadProgress = keypadProgress,
                        onToggleKeypad = { showKeypad = !showKeypad },
                        onDtmfDigit = { digit ->
                            dtmfBuffer = (dtmfBuffer + digit).takeLast(18)
                            AssistantInCallService.sendDtmfTone(digit)
                        },
                        onToggleAiHandover = {
                            val app = context.applicationContext as? CallAssistantApp
                            val newMode = CallOverlayStateHolder.toggleHandover()
                            val voiceEngine = app?.voiceAssistantEngine
                            val audioMode = app?.assistantConfigRepository?.current()?.effectiveAudioMode()
                            if (newMode == HandoverMode.AI_HANDLING) {
                                if (audioMode != null) {
                                    AssistantInCallService.applyAiHandoverAudioRouting(enableAi = true, audioMode = audioMode)
                                }
                                voiceEngine?.startAiVoiceHandling(speakGreeting = true)
                            } else {
                                voiceEngine?.pauseForHumanTakeover()
                                if (audioMode != null) {
                                    AssistantInCallService.applyAiHandoverAudioRouting(enableAi = false, audioMode = audioMode)
                                }
                            }
                        },
                        onOpenWhisper = { showAiSheet = !showAiSheet },
                        onEndCall = { AssistantInCallService.rejectOrDisconnectCurrentCall() },
                    )
                }
            }
        }

        if (showQuickReplies) {
            DeclineWithSmsDialog(
                phoneNumber = callState.phoneNumber,
                onDismiss = { showQuickReplies = false },
                onSendReply = { message ->
                    showQuickReplies = false
                    AssistantInCallService.rejectOrDisconnectCurrentCall()
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(callState.phoneNumber)}")).apply {
                                putExtra("sms_body", message)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                },
            )
        }
    }
}

/**
 * One Dialer Incoming Controls (`IncomingControls`):
 * - 2-Button Swipe Mode: Draggable Decline (left, #EB3B2F) & Answer (right, #00BD13) raised cushion balls
 *   with upward drifting dashes, 96dp vertical drag threshold, neighbor fade + 8dp blur, and "Decline with SMS" pill.
 * - 1-Button Swipe Mode: Single white centered ball (#F2F2F4) with green/red arcs that drags up/down to act!
 */
@Composable
private fun OneDialerIncomingControls(
    canDeclineWithSms: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onDeclineWithSms: () -> Unit,
) {
    val twoButton = OneDialerUiPrefs.answerStyle != "one"
    var activeDragTag by remember { mutableStateOf<String?>(null) }
    var activeDragArm by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (twoButton) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val declineFade = if (activeDragTag == "answer") activeDragArm else 0f
                Box(
                    modifier = Modifier
                        .alpha(1f - declineFade)
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && declineFade > 0.01f && OneDialerUiPrefs.isFullEffects) {
                                Modifier.blur((8f * declineFade).dp)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    SwipeUpBallControl(
                        label = "Decline",
                        ballColor = GlassPalette.DeclineRed,
                        iconRes = R.drawable.ic_call_decline,
                        dashDelayMs = 0,
                        onProgress = { armed ->
                            activeDragTag = if (armed > 0f) "decline" else null
                            activeDragArm = armed
                        },
                        onTrigger = onDecline,
                    )
                }

                val answerFade = if (activeDragTag == "decline") activeDragArm else 0f
                Box(
                    modifier = Modifier
                        .alpha(1f - answerFade)
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && answerFade > 0.01f && OneDialerUiPrefs.isFullEffects) {
                                Modifier.blur((8f * answerFade).dp)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    SwipeUpBallControl(
                        label = "Answer",
                        ballColor = GlassPalette.AnswerGreen,
                        iconRes = R.drawable.ic_call_answer,
                        dashDelayMs = 350,
                        onProgress = { armed ->
                            activeDragTag = if (armed > 0f) "answer" else null
                            activeDragArm = armed
                        },
                        onTrigger = onAnswer,
                    )
                }
            }
        } else {
            val upAnswers = OneDialerUiPrefs.answerDirection != "down"
            OneButtonSwipeControl(
                upAnswers = upAnswers,
                onProgress = { armed ->
                    activeDragTag = if (armed > 0f) "one" else null
                    activeDragArm = armed
                },
                onAnswer = onAnswer,
                onDecline = onDecline,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (canDeclineWithSms) {
            val pillAlpha = if (activeDragTag != null) (1f - activeDragArm).coerceIn(0f, 1f) else 1f
            Box(
                modifier = Modifier
                    .alpha(pillAlpha)
                    .height(38.dp)
                    .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onDeclineWithSms)
                    .callFrostSurface(shape = OneDialerShapes.Round, forCallScreen = true)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Decline with SMS",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun SwipeUpBallControl(
    label: String,
    ballColor: Color,
    iconRes: Int,
    dashDelayMs: Int,
    onProgress: (Float) -> Unit,
    onTrigger: () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(density) { 96.dp.toPx() }
    val maxTravelPx = with(density) { 148.dp.toPx() }
    val downSlopPx = with(density) { 16.dp.toPx() }

    val offsetY = remember { Animatable(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var crossedThreshold by remember { mutableStateOf(false) }

    val touchScale by animateFloatAsState(
        targetValue = if (isHolding) 1.115f else 1f,
        animationSpec = tween(120),
        label = "ball_hold_scale",
    )

    val dashTransition = rememberInfiniteTransition(label = "dash_$label")
    val dashPhase by dashTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, delayMillis = dashDelayMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "dash_phase",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Upward drifting chevron/dash cue when idle
        Box(
            modifier = Modifier
                .height(26.dp)
                .alpha(if (isHolding) 0f else (1f - dashPhase) * 0.72f),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .offset(y = (-18f * dashPhase).dp)
                    .width(20.dp)
                    .height(3.dp)
                    .clip(OneDialerShapes.Round)
                    .background(Color.White.copy(alpha = 0.75f)),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .offset { IntOffset(0, offsetY.value.roundToInt()) }
                .size(72.dp)
                .scale(touchScale)
                .raisedCallBody(baseColor = ballColor, shape = CircleShape)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isHolding = true
                        crossedThreshold = false
                        var totalDy = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            val dy = change.position.y - change.previousPosition.y
                            totalDy += dy
                            val clampedY = totalDy.coerceIn(-maxTravelPx, downSlopPx)
                            val armed = ((-clampedY) / thresholdPx).coerceIn(0f, 1f)
                            if (armed >= 1f && !crossedThreshold) {
                                crossedThreshold = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (armed < 1f) {
                                crossedThreshold = false
                            }
                            onProgress(armed)
                            scope.launch { offsetY.snapTo(clampedY) }
                            change.consume()
                        }
                        isHolding = false
                        val triggered = (-offsetY.value) >= thresholdPx
                        onProgress(0f)
                        if (triggered) {
                            onTrigger()
                        }
                        scope.launch {
                            offsetY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 380f))
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                modifier = Modifier.size(30.dp),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = label,
            fontSize = 13.sp,
            color = Color.White.copy(alpha = if (isHolding) 0.4f else 0.72f),
        )
    }
}

@Composable
private fun OneButtonSwipeControl(
    upAnswers: Boolean,
    onProgress: (Float) -> Unit,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val thresholdPx = with(density) { 80.dp.toPx() }
    val maxTravelPx = with(density) { 120.dp.toPx() }
    val offsetY = remember { Animatable(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var armedDir by remember { mutableIntStateOf(0) } // -1 up, +1 down

    val touchScale by animateFloatAsState(
        targetValue = if (isHolding) 1.08f else 1f,
        animationSpec = tween(120),
        label = "one_btn_scale",
    )

    val dy = offsetY.value
    val p = (abs(dy) / thresholdPx).coerceIn(0f, 1f)
    val draggingUp = dy < 0f
    val targetIsAnswer = if (draggingUp) upAnswers else !upAnswers
    val targetColor = if (targetIsAnswer) GlassPalette.AnswerGreen else GlassPalette.DeclineRed
    val ballColor = if (abs(dy) < 4f) {
        Color(0xFFF2F2F4)
    } else {
        Color(
            red = 0.95f + (targetColor.red - 0.95f) * p,
            green = 0.95f + (targetColor.green - 0.95f) * p,
            blue = 0.96f + (targetColor.blue - 0.96f) * p,
            alpha = 1f,
        )
    }
    val iconColor = if (p > 0.45f) Color.White else Color(0xFF2C2C2E)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (upAnswers) "Swipe up to answer" else "Swipe down to answer",
            fontSize = 13.sp,
            color = Color.White.copy(alpha = (1f - p) * 0.72f),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .offset { IntOffset(0, offsetY.value.roundToInt()) }
                .size(72.dp)
                .scale(touchScale)
                .raisedCallBody(baseColor = ballColor, shape = CircleShape)
                .pointerInput(upAnswers) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isHolding = true
                        armedDir = 0
                        var totalDy = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            totalDy += (change.position.y - change.previousPosition.y)
                            val clamped = totalDy.coerceIn(-maxTravelPx, maxTravelPx)
                            val arm = (abs(clamped) / thresholdPx).coerceIn(0f, 1f)
                            val dir = if (arm >= 1f) (if (clamped < 0f) -1 else 1) else 0
                            if (dir != 0 && armedDir == 0) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            armedDir = dir
                            onProgress(arm)
                            scope.launch { offsetY.snapTo(clamped) }
                            change.consume()
                        }
                        isHolding = false
                        val y = offsetY.value
                        onProgress(0f)
                        if (abs(y) >= thresholdPx) {
                            val isUp = y < 0f
                            if ((isUp && upAnswers) || (!isUp && !upAnswers)) onAnswer() else onDecline()
                        }
                        scope.launch {
                            offsetY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 380f))
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(
                    id = if (abs(dy) >= 4f && !targetIsAnswer) R.drawable.ic_call_decline else R.drawable.ic_call_answer
                ),
                contentDescription = "Answer or Decline",
                modifier = Modifier.size(30.dp),
                colorFilter = ColorFilter.tint(iconColor),
            )
        }
    }
}

/**
 * One Dialer `CallControlPanel`:
 * - Fixed Bottom Row: [Speaker]  [Tomato-Red Cushion End Pill #DB382C]  [Dial pad (10 dots)]
 * - Reversible Upper Panel: 4 CallAction circles (Mute, Hold, AI Mode, More) <-> 4x3 squircle stadium DTMF keys!
 */
@Composable
private fun OneDialerCallControlPanel(
    callState: ActiveCallUiState,
    isAiHandling: Boolean,
    keypadOpen: Boolean,
    keypadProgress: Float,
    onToggleKeypad: () -> Unit,
    onDtmfDigit: (Char) -> Unit,
    onToggleAiHandover: () -> Unit,
    onOpenWhisper: () -> Unit,
    onEndCall: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var moreOpen by remember { mutableStateOf(false) }
    var ending by remember(callState.phoneNumber, callState.state, callState.isOnHold) { mutableStateOf(false) }
    LaunchedEffect(ending) {
        if (ending) {
            kotlinx.coroutines.delay(1500L)
            ending = false
        }
    }
    val moreAnchor = remember { FloatingMenuAnchor() }

    val panelHeight by animateDpAsState(
        targetValue = if (keypadOpen) 292.dp else 112.dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 220f),
        label = "call_upper_panel_h",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Upper Panel: 4 Action Circles <-> 4x3 DTMF Keypad
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight),
            contentAlignment = Alignment.BottomCenter,
        ) {
            // Action Row (fades & shrinks out cleanly as keypad opens)
            if (keypadProgress < 0.95f) {
                val actionScale = 1f - 0.5f * (keypadProgress * 1.4f).coerceIn(0f, 1f)
                val actionAlpha = (1f - keypadProgress * 2.2f).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .graphicsLayer {
                            scaleX = actionScale
                            scaleY = actionScale
                            alpha = actionAlpha
                        },
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top,
                ) {
                    CallActionCircle(
                        label = "Mute",
                        active = callState.isMuted,
                        onClick = { AssistantInCallService.toggleMute() },
                    ) { iconColor ->
                        Image(
                            painter = painterResource(id = R.drawable.ic_mic_off),
                            contentDescription = "Mute",
                            modifier = Modifier.size(28.dp),
                            colorFilter = ColorFilter.tint(iconColor),
                        )
                    }

                    CallActionCircle(
                        label = if (callState.isOnHold) "Resume" else "Hold",
                        active = callState.isOnHold,
                        enabled = callState.canHold || callState.isOnHold,
                        onClick = { AssistantInCallService.toggleHold() },
                    ) { iconColor ->
                        Image(
                            painter = painterResource(id = R.drawable.ic_hold),
                            contentDescription = "Hold",
                            modifier = Modifier.size(28.dp),
                            colorFilter = ColorFilter.tint(iconColor),
                        )
                    }

                    CallActionCircle(
                        label = if (isAiHandling) "Take Over" else "AI Mode",
                        active = isAiHandling,
                        onClick = onToggleAiHandover,
                    ) { iconColor ->
                        // AI Spark / Voice waves glyph
                        Canvas(modifier = Modifier.size(26.dp)) {
                            val sw = 2.dp.toPx()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            drawCircle(iconColor, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
                            drawCircle(iconColor, radius = 8.5.dp.toPx(), center = Offset(cx, cy), style = Stroke(sw))
                            drawLine(iconColor, Offset(cx, 2.dp.toPx()), Offset(cx, 4.dp.toPx()), strokeWidth = sw, cap = StrokeCap.Round)
                            drawLine(iconColor, Offset(cx, size.height - 4.dp.toPx()), Offset(cx, size.height - 2.dp.toPx()), strokeWidth = sw, cap = StrokeCap.Round)
                        }
                    }

                    CallActionCircle(
                        label = "More",
                        active = false,
                        modifier = Modifier.floatingMenuAnchor(moreAnchor),
                        onClick = { moreOpen = true },
                    ) { iconColor ->
                        com.callassistant.ai.ui.theme.MoreDotsGlyph(color = iconColor, size = 26.dp)
                    }
                }
            }

            // DTMF Keypad Grid (slides & cascades up from bottom row)
            if (keypadProgress > 0.05f) {
                val rows = remember {
                    listOf(
                        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                        listOf("*" to "", "0" to "+", "#" to ""),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .graphicsLayer {
                            alpha = ((keypadProgress - 0.12f) / 0.88f).coerceIn(0f, 1f)
                            translationY = (1f - keypadProgress) * 90f
                        },
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { (digit, letters) ->
                                InCallDtmfKey(
                                    digit = digit,
                                    letters = letters,
                                    modifier = Modifier.weight(1f),
                                    onPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onDtmfDigit(digit[0])
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Fixed Bottom Row: [Speaker]  [End Pill]  [Dial pad]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier.width(92.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                CallActionCircle(
                    label = if (callState.isBluetoothActive) "Bluetooth" else "Speaker",
                    active = callState.isSpeakerOn || callState.isBluetoothActive,
                    onClick = {
                        if (callState.hasBluetoothRoute && !callState.isBluetoothActive) {
                            AssistantInCallService.toggleBluetooth()
                        } else {
                            AssistantInCallService.toggleSpeaker()
                        }
                    },
                ) { iconColor ->
                    Image(
                        painter = painterResource(
                            id = if (callState.isBluetoothActive) R.drawable.ic_audio_route else R.drawable.ic_speaker
                        ),
                        contentDescription = "Speaker",
                        modifier = Modifier.size(28.dp),
                        colorFilter = ColorFilter.tint(iconColor),
                    )
                }
            }

            // Center Tomato-Red Cushion End Pill (90% of circle height = 62dp; draws into circle on end)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val targetWidth = if (ending) 62.dp else (maxWidth * 0.875f)
                        val animatedWidth by animateDpAsState(
                            targetValue = targetWidth,
                            animationSpec = tween(280, easing = FastOutSlowInEasing),
                            label = "end_pill_width",
                        )
                        Box(
                            modifier = Modifier
                                .width(animatedWidth)
                                .height(62.dp)
                                .alpha(if (ending) 0.55f else 1f)
                                .bouncyGlowClick(
                                    enabled = !ending,
                                    glowColor = GlassPalette.HangUpRed,
                                    shape = OneDialerShapes.Round,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        ending = true
                                        onEndCall()
                                    },
                                )
                                .raisedCallBody(
                                    baseColor = GlassPalette.HangUpRed,
                                    shape = OneDialerShapes.Round,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_call_decline),
                                contentDescription = "End call",
                                modifier = Modifier.size(30.dp),
                                colorFilter = ColorFilter.tint(Color.White),
                            )
                        }
                    }
                    if (OneDialerUiPrefs.callButtonLabels) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "End",
                            fontSize = 12.sp,
                            color = Color(0x8AFFFFFF),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier.width(92.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                CallActionCircle(
                    label = "Dial pad",
                    active = keypadOpen,
                    onClick = onToggleKeypad,
                ) { iconColor ->
                    DialPadDotsGlyph(color = iconColor, size = 28.dp)
                }
            }
        }
    }

    OneUIFloatingMenuPopup(
        expanded = moreOpen,
        anchor = moreAnchor,
        widthDp = 240f,
        items = buildList {
            add(
                FloatingMenuItemData(
                    label = "AI Whisper & Transcript",
                    onClick = onOpenWhisper,
                )
            )
            if (callState.hasBluetoothRoute) {
                add(
                    FloatingMenuItemData(
                        label = if (callState.isBluetoothActive) "Switch to Phone" else "Use Bluetooth",
                        selected = callState.isBluetoothActive,
                        onClick = { AssistantInCallService.toggleBluetooth() },
                    )
                )
            }
            add(
                FloatingMenuItemData(
                    label = if (callState.isSpeakerOn) "Turn Speaker off" else "Turn Speaker on",
                    selected = callState.isSpeakerOn,
                    onClick = { AssistantInCallService.toggleSpeaker() },
                )
            )
        },
        onDismiss = { moreOpen = false },
    )
}

@Composable
private fun CallActionCircle(
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    iconContent: @Composable (Color) -> Unit,
) {
    val activeFillScale by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (active) {
            spring(dampingRatio = 0.62f, stiffness = 320f)
        } else {
            tween(200, easing = FastOutSlowInEasing)
        },
        label = "call_action_active_scale",
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            active -> Color(0xE6000000)
            enabled -> Color.White
            else -> Color(0x4DFFFFFF)
        },
        animationSpec = tween(180),
        label = "call_action_icon_color",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .bouncyGlowClick(
                    enabled = enabled,
                    shape = CircleShape,
                    onClick = onClick,
                )
                .callFrostSurface(shape = CircleShape, forCallScreen = true),
            contentAlignment = Alignment.Center,
        ) {
            if (activeFillScale > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(activeFillScale)
                        .clip(CircleShape)
                        .background(Color(0xFFF2F2F4)),
                )
            }
            iconContent(iconColor)
        }
        if (OneDialerUiPrefs.callButtonLabels) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = if (enabled) Color(0x8AFFFFFF) else Color(0x4DFFFFFF),
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun InCallDtmfKey(
    digit: String,
    letters: String,
    modifier: Modifier = Modifier,
    onPress: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val maxPullPx = with(density) { 10.dp.toPx() }
    val scaleAnim = remember { Animatable(1f) }
    val pullX = remember { Animatable(0f) }
    val pullY = remember { Animatable(0f) }
    Box(
        modifier = modifier
            .height(56.dp)
            .pointerInput(digit, maxPullPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    onPress()
                    scope.launch { scaleAnim.animateTo(0.91f, spring(dampingRatio = 0.68f, stiffness = 480f)) }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val rx = rubberBandPull(dx, maxPullPx)
                        val ry = rubberBandPull(dy, maxPullPx)
                        scope.launch {
                            pullX.snapTo(rx)
                            pullY.snapTo(ry)
                        }
                    }
                    scope.launch { pullX.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 360f)) }
                    scope.launch { pullY.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 360f)) }
                    scope.launch { scaleAnim.animateTo(1f, spring(dampingRatio = 0.46f, stiffness = 340f)) }
                }
            }
            .graphicsLayer {
                translationX = pullX.value
                translationY = pullY.value
                val s = scaleAnim.value
                scaleX = s
                scaleY = s
            }
            .callFrostSurface(shape = SquircleCornerShape(28.dp), forCallScreen = true),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = digit,
                fontSize = if (digit == "*") 28.sp else 25.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    fontSize = 10.5.sp,
                    color = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.offset(y = (-2).dp),
                )
            }
        }
    }
}

@Composable
private fun DeclineWithSmsDialog(
    phoneNumber: String,
    onDismiss: () -> Unit,
    onSendReply: (String) -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val replies = remember {
        listOf(
            "Can't talk right now. What's up?",
            "I'll call you right back.",
            "In a meeting — will call later.",
            "Please text me instead.",
        )
    }
    val shape = SquircleCornerShape(34.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .smokeGlassSurface(shape = shape, modal = true)
                    .padding(20.dp),
            ) {
                Text(
                    text = "Decline with SMS",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                replies.forEachIndexed { i, msg ->
                    Text(
                        text = msg,
                        fontSize = 16.sp,
                        color = palette.textPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSendReply(msg) }
                            .padding(vertical = 14.dp, horizontal = 6.dp),
                    )
                    if (i < replies.lastIndex) {
                        HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onDismiss)
                        .callFrostSurface(OneDialerShapes.Round, forCallScreen = true),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                }
            }
        }
    }
}
