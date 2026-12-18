package com.callassistant.ai.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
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
import com.callassistant.ai.ui.theme.OneDialerShapes
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.callFrostSurface
import com.callassistant.ai.ui.theme.litSolidCallSurface

@Composable
fun LiveAiTranscriptAndControlsPanel(
    state: CallOverlayState,
    transcriptBoxHeightDp: Int = 156,
    onToggleHandover: () -> Unit,
    onSendWhisper: (String) -> Unit,
    onMarkRelevant: () -> Unit = {},
    onMarkIrrelevant: () -> Unit = {},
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
                .clip(OneDialerShapes.Inner)
                .background(Color(0x99000000), OneDialerShapes.Inner)
                .border(0.75.dp, Color(0x20FFFFFF), OneDialerShapes.Inner)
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
            onMarkRelevant = onMarkRelevant,
            onMarkIrrelevant = onMarkIrrelevant,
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
    onMarkRelevant: () -> Unit,
    onMarkIrrelevant: () -> Unit,
    onFocusChanged: (Boolean) -> Unit
) {
    var whisperText by remember { mutableStateOf("") }
    var isInputFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val probeChips = remember {
        listOf(
            "Naam puchho" to "Politely and warmly ask the caller's good name first.",
            "Kaam puchho" to "Politely ask what specific work or message the call is regarding, with warm courtesy.",
            "Detail puchho" to "Gracefully and respectfully ask for the exact detail behind the urgent/important work.",
            "Kab free hain?" to "Politely reassure them that Boss will reach out shortly as soon as free.",
        )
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

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        // Primary Call Screening Decision Chips: Relevant (Connect + Handover) vs Irrelevant (Polite Wrap-Up)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .bouncyGlowClick(
                        pressScale = 0.94f,
                        maxPull = 6.dp,
                        glowColor = GlassPalette.PhoneGreen,
                        shape = RoundedCornerShape(999.dp),
                        onClick = {
                            isInputFocused = false
                            focusManager.clearFocus()
                            onFocusChanged(false)
                            onMarkRelevant()
                        },
                    )
                    .background(GlassPalette.CallGreen.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                    .border(0.9.dp, GlassPalette.PhoneGreen.copy(alpha = 0.58f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(GlassPalette.PhoneGreen),
                    )
                    Text(
                        text = "Relevant",
                        color = Color(0xFFA7F3D0),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .bouncyGlowClick(
                        pressScale = 0.94f,
                        maxPull = 6.dp,
                        glowColor = GlassPalette.AlertCoral,
                        shape = RoundedCornerShape(999.dp),
                        onClick = {
                            isInputFocused = false
                            focusManager.clearFocus()
                            onFocusChanged(false)
                            onMarkIrrelevant()
                        },
                    )
                    .background(GlassPalette.DeclineRed.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                    .border(0.9.dp, GlassPalette.AlertCoral.copy(alpha = 0.42f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(GlassPalette.AlertCoral),
                    )
                    Text(
                        text = "Irrelevant",
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        // Quick Whisper / Context Discovery Chips
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(probeChips, key = { it.first }) { (label, promptHint) ->
                Box(
                    modifier = Modifier
                        .bouncyGlowClick(
                            pressScale = 0.94f,
                            maxPull = 5.dp,
                            shape = RoundedCornerShape(999.dp),
                            onClick = { submitWhisper(promptHint) },
                        )
                        .background(GlassPalette.CharcoalPill, RoundedCornerShape(999.dp))
                        .border(0.75.dp, Color(0x28FFFFFF), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = GlassPalette.TextWhite,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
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
    val pillShape = OneDialerShapes.Round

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
            .then(
                if (isAiActive) {
                    Modifier.litSolidCallSurface(GlassPalette.CallGreen, pillShape)
                } else {
                    Modifier.callFrostSurface(pillShape, forCallScreen = true)
                }
            )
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
