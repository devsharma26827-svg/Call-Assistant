package com.callassistant.ai

import android.os.Bundle
import android.telecom.Call
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.overlay.CallOverlayStateHolder
import com.callassistant.ai.telecom.ActiveCallUiState
import com.callassistant.ai.telecom.AssistantInCallService
import com.callassistant.ai.ui.theme.CallAssistantTheme
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassBackdrop
import com.callassistant.ai.ui.theme.LiquidGlassCard
import com.callassistant.ai.ui.theme.LiquidGlassPill
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.callFrostSurface
import com.callassistant.ai.ui.theme.litSolidCallSurface
import com.callassistant.ai.ui.theme.smokeGlassSurface
import kotlinx.coroutines.delay

class IncomingCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        setContent {
            CallAssistantTheme {
                val callState by AssistantInCallService.activeCallUiState.collectAsState()

                LaunchedEffect(callState) {
                    if (callState == null) {
                        finish()
                    }
                }

                val currentState = callState
                val auroraTint = remember(currentState?.callerName, currentState?.phoneNumber) {
                    callerAuroraTint(currentState?.callerName ?: currentState?.phoneNumber.orEmpty())
                }

                if (currentState != null) {
                    LiquidIncomingCallContent(
                        callState = currentState,
                        auroraTint = auroraTint
                    )
                } else {
                    LiquidGlassBackdrop(intense = true, animateOrbs = false) {}
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CallOverlayStateHolder.setCallActivityForeground(true)
    }

    override fun onPause() {
        CallOverlayStateHolder.setCallActivityForeground(false)
        super.onPause()
    }
}

@Composable
private fun LiquidIncomingCallContent(
    callState: ActiveCallUiState,
    auroraTint: Color,
) {
    val isRinging = callState.state == Call.STATE_RINGING
    val isConnectedOrHold = callState.state == Call.STATE_ACTIVE || callState.state == Call.STATE_HOLDING

    var showKeypad by remember { mutableStateOf(false) }
    var dtmfBuffer by remember { mutableStateOf("") }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val cardScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "fluid_card_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "fluid_card_alpha"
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

    val statusBadgeText = when {
        callState.isOnHold -> "On Hold • %02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60)
        isConnectedOrHold -> "%02d:%02d • Connected".format(elapsedSeconds / 60, elapsedSeconds % 60)
        isRinging && callState.autoPickupSecondsRemaining != null ->
            "AI auto-pickup in ${callState.autoPickupSecondsRemaining}s"
        else -> callState.statusLabel
    }

    val primaryTitle = callState.callerName ?: callState.phoneNumber
    val secondarySubtitle = if (callState.callerName != null) callState.phoneNumber else "Mobile • Cellular"
    val initials = remember(primaryTitle) { extractInitials(primaryTitle) }

    LiquidGlassBackdrop(
        intense = true,
        animateOrbs = true,
        auroraTint = auroraTint,
        dimProgress = if (showKeypad && isConnectedOrHold) 1f else 0f
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Clean One Dialer / AI Calling Assistant Top Pill (separate from floating SYSTEM_ALERT_WINDOW)
            Box(
                modifier = Modifier
                    .padding(top = 42.dp)
                    .smokeGlassSurface(RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isConnectedOrHold -> GlassPalette.PhoneGreen
                                    callState.isOnHold -> GlassPalette.SectionMist
                                    else -> GlassPalette.TextWhite
                                }
                            )
                    )
                    Text(
                        text = "AI Calling Assistant • $statusBadgeText",
                        color = GlassPalette.TextWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Center Caller Info Frosted Glass Card OR In-Call DTMF Keypad
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = cardAlpha
                        },
                    cornerRadius = 30.dp,
                    tintColor = GlassPalette.CharcoalCard,
                    tintAlpha = 0.72f,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 26.dp)
                ) {
                    AnimatedContent(
                        targetState = showKeypad && isConnectedOrHold,
                        transitionSpec = {
                            (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.96f, animationSpec = tween(240, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = tween(180, easing = FastOutSlowInEasing))
                                )
                        },
                        label = "caller_keypad_smooth"
                    ) { keypadOpen ->
                        if (!keypadOpen) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                LiquidGlassAvatar(
                                    initials = initials,
                                    pulse = isRinging,
                                    auroraTint = auroraTint
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Text(
                                    text = primaryTitle,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GlassPalette.TextWhite,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = (-0.5).sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = secondarySubtitle,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = GlassPalette.SectionMist,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = primaryTitle,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GlassPalette.TextWhite,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = dtmfBuffer.ifEmpty { secondarySubtitle },
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GlassPalette.PhoneGreen,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                LiquidDtmfKeypad(
                                    onDigitPress = { digit ->
                                        dtmfBuffer = (dtmfBuffer + digit).takeLast(18)
                                        AssistantInCallService.sendDtmfTone(digit)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom ColorOS 17 Call Control Glass Card
            AnimatedContent(
                targetState = isRinging,
                transitionSpec = {
                    fadeIn(tween(240, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(180, easing = FastOutSlowInEasing)))
                },
                label = "call_dock_transition"
            ) { ringing ->
                if (ringing) {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        cornerRadius = 36.dp,
                        tintColor = GlassPalette.CharcoalCard,
                        tintAlpha = 0.78f,
                        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 22.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RefinedCallOrbButton(
                                label = "Decline",
                                iconRes = R.drawable.ic_call_decline,
                                tint = GlassPalette.DeclineRed,
                                pulse = false,
                                onClick = { AssistantInCallService.rejectOrDisconnectCurrentCall() }
                            )

                            RefinedCallOrbButton(
                                label = "Answer",
                                iconRes = R.drawable.ic_call_answer,
                                tint = GlassPalette.AnswerGreen,
                                pulse = true,
                                onClick = { AssistantInCallService.answerCurrentCall() }
                            )
                        }
                    }
                } else {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        cornerRadius = 34.dp,
                        tintColor = GlassPalette.CharcoalCard,
                        tintAlpha = 0.78f,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                DialerControlTile(
                                    label = if (callState.isMuted) "Unmute" else "Mute",
                                    iconRes = if (callState.isMuted) R.drawable.ic_mic_off else R.drawable.ic_mic_on,
                                    isActive = callState.isMuted,
                                    onClick = { AssistantInCallService.toggleMute() }
                                )
                                DialerControlTile(
                                    label = "Keypad",
                                    iconRes = R.drawable.ic_dialpad,
                                    isActive = showKeypad,
                                    onClick = { showKeypad = !showKeypad }
                                )
                                DialerControlTile(
                                    label = "Speaker",
                                    iconRes = R.drawable.ic_speaker,
                                    isActive = callState.isSpeakerOn,
                                    onClick = { AssistantInCallService.toggleSpeaker() }
                                )
                                DialerControlTile(
                                    label = if (callState.isOnHold) "Resume" else "Hold",
                                    iconRes = R.drawable.ic_hold,
                                    isActive = callState.isOnHold,
                                    enabled = callState.canHold || callState.isOnHold,
                                    onClick = { AssistantInCallService.toggleHold() }
                                )
                            }

                            if (callState.hasBluetoothRoute) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    DialerControlTile(
                                        label = if (callState.isBluetoothActive) "BT Active" else "Bluetooth",
                                        iconRes = R.drawable.ic_audio_route,
                                        isActive = callState.isBluetoothActive,
                                        onClick = { AssistantInCallService.toggleBluetooth() }
                                    )
                                }
                            }

                            // ColorOS 17 Tomato-Red End Call Stadium Pill
                            Box(
                                modifier = Modifier
                                    .width(156.dp)
                                    .height(58.dp)
                                    .bouncyGlowClick(
                                        pressScale = 0.90f,
                                        glowColor = GlassPalette.HangUpRed,
                                        glowAlphaMax = 0.42f,
                                        shape = RoundedCornerShape(999.dp),
                                        onClick = { AssistantInCallService.rejectOrDisconnectCurrentCall() }
                                    )
                                    .litSolidCallSurface(
                                        baseColor = GlassPalette.HangUpRed,
                                        shape = RoundedCornerShape(999.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_call_decline),
                                        contentDescription = "End Call",
                                        modifier = Modifier.size(24.dp),
                                        colorFilter = ColorFilter.tint(Color.White)
                                    )
                                    Text(
                                        text = "End",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassAvatar(
    initials: String,
    pulse: Boolean,
    auroraTint: Color
) {
    val transition = rememberInfiniteTransition(label = "avatar_fluid")
    val ring1Scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1_scale"
    )
    val ring1Alpha by transition.animateFloat(
        initialValue = 0.44f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1_alpha"
    )
    val ring2Scale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, delayMillis = 450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2_scale"
    )
    val ring2Alpha by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, delayMillis = 450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2_alpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(124.dp)
    ) {
        if (pulse) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .scale(ring1Scale)
                    .border(
                        width = 1.5.dp,
                        color = Color.White.copy(alpha = ring1Alpha),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .scale(ring2Scale)
                    .border(
                        width = 1.1.dp,
                        color = auroraTint.copy(alpha = ring2Alpha),
                        shape = CircleShape
                    )
            )
        }

        Box(
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f),
                            auroraTint.copy(alpha = 0.42f),
                            GlassPalette.CharcoalPill
                        ),
                        center = Offset(30f, 25f)
                    )
                )
                .border(
                    width = 1.2.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.65f),
                            Color.White.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.36f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                color = GlassPalette.TextWhite
            )
        }
    }
}

@Composable
private fun RefinedCallOrbButton(
    label: String,
    @DrawableRes iconRes: Int,
    tint: Color,
    pulse: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "orb_press_scale"
    )

    val transition = rememberInfiniteTransition(label = "orb_breathe")
    val breatheScale by if (pulse) {
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "breathe"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .scale(pressScale * breatheScale)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .litSolidCallSurface(baseColor = tint, shape = CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = label,
                    modifier = Modifier.size(30.dp),
                    colorFilter = ColorFilter.tint(Color.White)
                )
            }
        }

        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = GlassPalette.SectionMist
        )
    }
}

@Composable
private fun DialerControlTile(
    label: String,
    @DrawableRes iconRes: Int,
    isActive: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "tile_press"
    )

    val iconTint = when {
        !enabled -> GlassPalette.TextGraphite
        isActive -> Color(0xFF121212)
        else -> GlassPalette.TextWhite
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .scale(scale)
            .padding(horizontal = 4.dp)
    ) {
        val circleModifier = if (isActive) {
            Modifier
                .size(60.dp)
                .bouncyGlowClick(
                    enabled = enabled,
                    pressScale = 0.89f,
                    glowColor = Color.White,
                    glowAlphaMax = 0.35f,
                    shape = CircleShape,
                    onClick = onClick
                )
                .background(Color.White.copy(alpha = 0.92f), CircleShape)
                .border(1.dp, Color.White, CircleShape)
        } else {
            Modifier
                .size(60.dp)
                .bouncyGlowClick(
                    enabled = enabled,
                    pressScale = 0.89f,
                    glowColor = Color.White,
                    glowAlphaMax = 0.35f,
                    shape = CircleShape,
                    onClick = onClick
                )
                .callFrostSurface(CircleShape)
        }

        Box(
            modifier = circleModifier,
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                modifier = Modifier.size(23.dp),
                colorFilter = ColorFilter.tint(iconTint)
            )
        }

        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            color = if (enabled) GlassPalette.SectionMist else GlassPalette.TextGraphite
        )
    }
}

@Composable
private fun LiquidDtmfKeypad(onDigitPress: (Char) -> Unit) {
    val rows = remember {
        listOf(
            listOf('1', '2', '3'),
            listOf('4', '5', '6'),
            listOf('7', '8', '9'),
            listOf('*', '0', '#')
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEach { digit ->
                    val pillShape = RoundedCornerShape(999.dp)
                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .height(54.dp)
                            .bouncyGlowClick(
                                pressScale = 0.90f,
                                glowColor = Color.White,
                                shape = pillShape,
                                onClick = { onDigitPress(digit) }
                            )
                            .callFrostSurface(pillShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = digit.toString(),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Normal,
                            color = GlassPalette.TextWhite
                        )
                    }
                }
            }
        }
    }
}

private fun callerAuroraTint(seed: String): Color {
    val tones = listOf(
        Color(0xFF1F6B7A), // Teal aurora
        Color(0xFF28559A), // Deep cobalt aurora
        Color(0xFF4A428A), // Soft indigo-violet aurora
        Color(0xFF226F54), // Deep emerald aurora
        Color(0xFF3E5B78), // Cool slate aurora
    )
    val idx = (seed.hashCode() and 0x7FFFFFFF) % tones.size
    return tones[idx]
}

private fun extractInitials(display: String): String {
    val words = display.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> "${words.first().first()}${words.last().first()}".uppercase()
    }
}
