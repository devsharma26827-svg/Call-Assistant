package com.callassistant.ai.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.R
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.bouncyGlowClick

@Composable
fun FloatingCallOverlayContent(
    state: CallOverlayState,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onToggleExpand: () -> Unit,
    onToggleHandover: () -> Unit,
    onSendWhisper: (String) -> Unit = {},
    onWhisperFocusChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val overlayBg = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xF01C1C1E),
                Color(0xF6121214)
            )
        )
    }
    val overlayBorder = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0x4AFFFFFF),
                Color(0x16FFFFFF),
                Color(0x2EFFFFFF)
            )
        )
    }

    AnimatedContent(
        targetState = state.isExpanded,
        transitionSpec = {
            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                .togetherWith(
                    fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 0.94f, animationSpec = tween(150))
                )
        },
        label = "overlay_expand_collapse"
    ) { expanded ->
        if (!expanded) {
            val pillShape = RoundedCornerShape(999.dp)
            val isAi = state.handoverMode == HandoverMode.AI_HANDLING
            Row(
                modifier = Modifier
                    .bouncyGlowClick(
                        pressScale = 0.94f,
                        glowColor = if (isAi) GlassPalette.AccentGold else GlassPalette.AccentEmerald,
                        shape = pillShape,
                        onClick = onToggleExpand
                    )
                    .background(overlayBg, pillShape)
                    .border(1.dp, overlayBorder, pillShape)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isAi) GlassPalette.PhoneGreen else GlassPalette.SectionMist)
                )
                Text(
                    text = state.callerTitle,
                    color = GlassPalette.TextWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(
                            if (isAi) GlassPalette.CallGreen.copy(alpha = 0.24f)
                            else GlassPalette.CharcoalPillActive
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = state.autoPickupCountdownSec?.let { "${it}s" }
                            ?: if (isAi) "AI Live" else "You",
                        color = if (isAi) Color(0xFF86EFAC) else GlassPalette.TextWhite,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                VectorChevronIcon(expand = true)
            }
        } else {
            val cardShape = RoundedCornerShape(28.dp)
            val isAi = state.handoverMode == HandoverMode.AI_HANDLING
            Column(
                modifier = Modifier
                    .width(332.dp)
                    .clip(cardShape)
                    .background(overlayBg, cardShape)
                    .border(1.dp, overlayBorder, cardShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Sleek Dynamic-Island Header (Drag Handle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount.x, dragAmount.y)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (isAi) GlassPalette.AccentGold else GlassPalette.AccentEmerald)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.callerTitle,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = state.autoPickupCountdownSec?.let { sec ->
                                "${state.callStatusLabel} • Auto AI in ${sec}s"
                            } ?: if (isAi) {
                                "${state.callStatusLabel} • AI Quiet"
                            } else {
                                "${state.callStatusLabel} • Mic Live"
                            }
                            Text(
                                text = subtitle,
                                color = if (isAi) GlassPalette.AccentGoldSoft else GlassPalette.AccentEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OverlayCircleControl(onClick = onToggleExpand) {
                            VectorChevronIcon(expand = false)
                        }
                        if (state.isPreviewMode) {
                            OverlayCircleControl(onClick = onDismiss) {
                                VectorCloseIcon()
                            }
                        }
                    }
                }

                // Shared Live Transcript, Whisper Composer, and Handover Toggle
                LiveAiTranscriptAndControlsPanel(
                    state = state,
                    transcriptBoxHeightDp = 142,
                    onToggleHandover = onToggleHandover,
                    onSendWhisper = onSendWhisper,
                    onWhisperFocusChanged = onWhisperFocusChanged
                )
            }
        }
    }
}

@Composable
fun LiveAiTranscriptAndControlsPanel(
    state: CallOverlayState,
    transcriptBoxHeightDp: Int = 156,
    onToggleHandover: () -> Unit,
    onSendWhisper: (String) -> Unit,
    onWhisperFocusChanged: (Boolean) -> Unit = {},
) {
    val isAi = state.handoverMode == HandoverMode.AI_HANDLING
    val listState = rememberLazyListState()
    LaunchedEffect(state.transcriptLines.size) {
        if (state.transcriptLines.isNotEmpty()) {
            listState.animateScrollToItem(state.transcriptLines.lastIndex)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(transcriptBoxHeightDp.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0x99000000))
                .border(0.75.dp, Color(0x20FFFFFF), RoundedCornerShape(18.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(state.transcriptLines, key = { it.id }) { msg ->
                    RefinedTranscriptBubble(msg)
                }
            }
        }

        RefinedWhisperComposer(
            onSendWhisper = onSendWhisper,
            onFocusChanged = onWhisperFocusChanged
        )

        RefinedHandoverPill(
            isAiActive = isAi,
            onToggle = onToggleHandover
        )
    }
}

@Composable
private fun RefinedWhisperComposer(
    onSendWhisper: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit
) {
    var whisperText by remember { mutableStateOf("") }
    var isInputFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val quickPrompts = remember {
        listOf("Kab free hain?", "Kaam puchho", "Baad me call")
    }

    fun submitWhisper(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        onSendWhisper(clean)
        whisperText = ""
        isInputFocused = false
        focusManager.clearFocus()
        onFocusChanged(false)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AnimatedVisibility(
            visible = isInputFocused,
            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickPrompts.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(GlassPalette.CharcoalPill)
                            .border(0.75.dp, Color(0x28FFFFFF), RoundedCornerShape(999.dp))
                            .clickable { submitWhisper(preset) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset,
                            color = GlassPalette.TextWhite,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val pillShape = RoundedCornerShape(999.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(pillShape)
                .background(Color(0xAA0A0A0C))
                .border(
                    width = 0.9.dp,
                    color = if (isInputFocused) Color(0x66FFFFFF) else Color(0x24FFFFFF),
                    shape = pillShape
                )
                .clickable {
                    if (!isInputFocused) {
                        isInputFocused = true
                        onFocusChanged(true)
                        runCatching { focusRequester.requestFocus() }
                    }
                }
                .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (whisperText.isEmpty()) {
                    Text(
                        text = "Type message for AI to ask...",
                        color = GlassPalette.TextAsh,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = whisperText,
                    onValueChange = { whisperText = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = GlassPalette.TextWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    cursorBrush = SolidColor(GlassPalette.PhoneGreen),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitWhisper(whisperText) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { state ->
                            isInputFocused = state.isFocused
                            onFocusChanged(state.isFocused)
                        }
                )
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        if (whisperText.isNotBlank()) GlassPalette.CallGreen else GlassPalette.CharcoalPill
                    )
                    .clickable(enabled = whisperText.isNotBlank()) {
                        submitWhisper(whisperText)
                    },
                contentAlignment = Alignment.Center
            ) {
                VectorSendArrowIcon(
                    tint = if (whisperText.isNotBlank()) Color.White else GlassPalette.TextAsh
                )
            }
        }
    }
}

@Composable
private fun RefinedHandoverPill(
    isAiActive: Boolean,
    onToggle: () -> Unit
) {
    val accentColor by animateColorAsState(
        targetValue = if (isAiActive) GlassPalette.PhoneGreen else Color.White,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "refined_toggle_accent"
    )
    val bgBrush = remember(isAiActive) {
        if (isAiActive) {
            Brush.horizontalGradient(listOf(Color(0xCC24B232), Color(0xBB169422)))
        } else {
            Brush.horizontalGradient(listOf(GlassPalette.CharcoalPillActive, GlassPalette.CharcoalPill))
        }
    }
    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .bouncyGlowClick(
                pressScale = 0.95f,
                glowColor = accentColor,
                glowAlphaMax = 0.36f,
                shape = pillShape,
                onClick = onToggle
            )
            .background(bgBrush, pillShape)
            .border(0.9.dp, Color(0x40FFFFFF), pillShape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isAiActive) Color.White else GlassPalette.PhoneGreen)
            )
            AnimatedContent(
                targetState = isAiActive,
                transitionSpec = {
                    fadeIn(tween(180)).togetherWith(fadeOut(tween(140)))
                },
                label = "refined_handover_label"
            ) { aiOn ->
                Column {
                    Text(
                        text = if (aiOn) "Take Over Call" else "Handover to AI",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = if (aiOn) "Unmute your mic & talk directly" else "Let AI handle & log silently",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(
                    id = if (isAiActive) R.drawable.ic_call_answer else R.drawable.ic_mic_on
                ),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                colorFilter = ColorFilter.tint(Color.White)
            )
        }
    }
}

@Composable
private fun RefinedTranscriptBubble(msg: TranscriptMessage) {
    when (msg.speaker) {
        TranscriptSpeaker.SYSTEM -> {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0x18FFFFFF))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = msg.text,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 10.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        TranscriptSpeaker.AI -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 250.dp)
                        .clip(RoundedCornerShape(14.dp, 4.dp, 14.dp, 14.dp))
                        .background(GlassPalette.CallGreen.copy(alpha = 0.22f))
                        .border(0.7.dp, GlassPalette.PhoneGreen.copy(alpha = 0.42f), RoundedCornerShape(14.dp, 4.dp, 14.dp, 14.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "AI",
                        color = Color(0xFF86EFAC),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = msg.text,
                        color = GlassPalette.TextWhite,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        TranscriptSpeaker.CALLER -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 250.dp)
                        .clip(RoundedCornerShape(4.dp, 14.dp, 14.dp, 14.dp))
                        .background(Color(0x1EFFFFFF))
                        .border(0.7.dp, Color(0x28FFFFFF), RoundedCornerShape(4.dp, 14.dp, 14.dp, 14.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "CALLER",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = msg.text,
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayCircleControl(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .bouncyGlowClick(
                pressScale = 0.88f,
                glowColor = GlassPalette.AccentGold,
                shape = CircleShape,
                onClick = onClick
            )
            .background(Color.White.copy(alpha = 0.10f), CircleShape)
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun VectorChevronIcon(expand: Boolean) {
    Canvas(modifier = Modifier.size(12.dp)) {
        val w = size.width
        val h = size.height
        val yPeak = if (expand) h * 0.68f else h * 0.32f
        val yEdge = if (expand) h * 0.32f else h * 0.68f
        drawLine(
            color = Color.White,
            start = Offset(w * 0.18f, yEdge),
            end = Offset(w * 0.5f, yPeak),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(w * 0.5f, yPeak),
            end = Offset(w * 0.82f, yEdge),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun VectorCloseIcon() {
    Canvas(modifier = Modifier.size(10.dp)) {
        drawLine(
            color = Color.White,
            start = Offset(1.5f, 1.5f),
            end = Offset(size.width - 1.5f, size.height - 1.5f),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(size.width - 1.5f, 1.5f),
            end = Offset(1.5f, size.height - 1.5f),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun VectorSendArrowIcon(tint: Color) {
    Canvas(modifier = Modifier.size(12.dp)) {
        val midX = size.width * 0.5f
        drawLine(
            color = tint,
            start = Offset(midX, size.height * 0.82f),
            end = Offset(midX, size.height * 0.18f),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.22f, size.height * 0.45f),
            end = Offset(midX, size.height * 0.18f),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.78f, size.height * 0.45f),
            end = Offset(midX, size.height * 0.18f),
            strokeWidth = 2.6f,
            cap = StrokeCap.Round
        )
    }
}
