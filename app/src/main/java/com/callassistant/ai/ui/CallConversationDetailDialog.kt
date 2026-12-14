package com.callassistant.ai.ui

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.R
import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.ui.theme.LiquidGlassActionPill
import com.callassistant.ai.ui.theme.LiquidGlassCard
import com.callassistant.ai.ui.theme.LiquidGlassPill
import com.callassistant.ai.ui.theme.OneDialerAvatar
import com.callassistant.ai.ui.theme.OneDialerShapes
import com.callassistant.ai.ui.theme.OneUIGroupCard
import com.callassistant.ai.ui.theme.OneUIGroupItemData
import com.callassistant.ai.ui.theme.OneUISubpage
import com.callassistant.ai.ui.theme.RoundIconButton
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.litSolidCallSurface
import com.callassistant.ai.ui.theme.onePalette
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CallDetailTarget(
    val displayTitle: String,
    val phoneNumber: String,
    val callTypeLabel: String,
    val dateMillis: Long,
    val durationSeconds: Long,
    val historyEntry: CallHistoryEntry? = null,
    val summaryNote: CallSummaryNote? = null,
)

private enum class BubbleRole { CALLER, AI, WHISPER }

private data class ChatBubbleTurn(
    val role: BubbleRole,
    val text: String,
)

private fun parseTranscriptTurns(lines: List<String>): List<ChatBubbleTurn> =
    lines.mapNotNull { raw ->
        val trimmed = raw.trim()
        when {
            trimmed.startsWith("Caller:", ignoreCase = true) ->
                ChatBubbleTurn(BubbleRole.CALLER, trimmed.substringAfter(":").trim())

            trimmed.startsWith("AI:", ignoreCase = true) ->
                ChatBubbleTurn(BubbleRole.AI, trimmed.substringAfter(":").trim())

            trimmed.startsWith("Whisper:", ignoreCase = true) ->
                ChatBubbleTurn(BubbleRole.WHISPER, trimmed.substringAfter(":").trim())

            trimmed.isNotEmpty() ->
                ChatBubbleTurn(BubbleRole.AI, trimmed)

            else -> null
        }
    }.filter { it.text.isNotEmpty() }

/**
 * One Dialer Call Details & AI Transcript Replay (`OneUISubpage` + `OneUIGroupCard` style).
 */
@Composable
fun CallConversationDetailScreen(
    target: CallDetailTarget,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onOpenProfile: (String, String?) -> Unit,
    onDeleteNote: (String) -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
    val note = target.summaryNote
    val turns = remember(note?.transcript) {
        parseTranscriptTurns(note?.transcript.orEmpty())
    }
    val dateLabel = remember(target.dateMillis, note) {
        if (note != null) "${note.dateText} • ${note.timeText}" else dateFmt.format(Date(target.dateMillis))
    }

    OneUISubpage(
        title = target.displayTitle,
        onBack = onBack,
        trailingAction = {
            if (target.phoneNumber.isNotBlank()) {
                RoundIconButton(
                    onClick = { onOpenProfile(target.phoneNumber, target.displayTitle) },
                    contentDescription = "Profile",
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_info),
                        contentDescription = "Profile",
                        modifier = Modifier.size(21.dp),
                        colorFilter = ColorFilter.tint(palette.textPrimary),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .bouncyGlowClick(glowColor = palette.green, shape = CircleShape, onClick = { onCall(target.phoneNumber) })
                        .litSolidCallSurface(palette.green, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_call_answer),
                        contentDescription = "Call",
                        modifier = Modifier.size(22.dp),
                        colorFilter = ColorFilter.tint(Color.White),
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Caller Summary Card
            item {
                LiquidGlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OneDialerAvatar(
                                name = target.displayTitle,
                                isPrivate = target.phoneNumber.isBlank(),
                                size = 48.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.phoneNumber.ifBlank { "Private Number" },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = dateLabel,
                                    fontSize = 13.5.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidGlassPill(text = target.callTypeLabel, accentColor = palette.textSecondary)
                            LiquidGlassPill(text = "${target.durationSeconds}s", accentColor = palette.green)
                            if (note != null) {
                                LiquidGlassPill(
                                    text = if (note.wasAutoPickedUp) "AI Handled" else "AI Takeover",
                                    accentColor = palette.green,
                                )
                            }
                        }

                        if (note != null) {
                            Text(
                                text = note.conciseSummary,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                color = palette.textPrimary,
                            )
                            note.highlights.take(4).forEach { h ->
                                Text(
                                    text = "• $h",
                                    fontSize = 13.5.sp,
                                    color = palette.textSecondary,
                                )
                            }
                            note.actionReminders.take(3).forEach { r ->
                                Text(
                                    text = "Reminder: $r",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.green,
                                )
                            }
                        } else {
                            Text(
                                text = "Normal call log — AI Assistant did not handle this call.",
                                fontSize = 13.5.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }

            // Conversation Transcript Group
            item {
                Text(
                    text = "Call conversation (${turns.size})",
                    fontSize = 15.sp,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(start = 18.dp),
                )
            }

            if (turns.isEmpty()) {
                item {
                    OneUIGroupCard(
                        items = listOf(
                            OneUIGroupItemData(
                                title = if (note != null) "No spoken messages captured" else "No AI transcript",
                                subtitle = if (note != null) {
                                    "This AI call completed without recorded speech turns."
                                } else {
                                    "When AI handles a call, the caller and assistant bubbles appear here."
                                },
                            )
                        ),
                    )
                }
            } else {
                item {
                    LiquidGlassCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            turns.forEach { turn ->
                                ChatTranscriptBubble(
                                    turn = turn,
                                    callerLabel = target.displayTitle,
                                )
                            }
                        }
                    }
                }
            }

            // Two-Way Audio Recording Player
            item {
                Text(
                    text = "Call recording",
                    fontSize = 15.sp,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(start = 18.dp),
                )
            }

            item {
                CallRecordingPlayerCard(
                    recordingFilePath = note?.recordingFilePath.orEmpty(),
                    audioTransportUsed = note?.audioTransportUsed.orEmpty(),
                )
            }

            if (note != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        LiquidGlassActionPill(
                            text = "Delete AI log & recording",
                            onClick = {
                                onDeleteNote(note.id)
                                onBack()
                            },
                            accentColor = palette.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTranscriptBubble(
    turn: ChatBubbleTurn,
    callerLabel: String,
) {
    val palette = MaterialTheme.onePalette
    when (turn.role) {
        BubbleRole.CALLER -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = callerLabel,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(start = 6.dp, bottom = 3.dp),
                )
                Box(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .background(
                            color = palette.pill,
                            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                        )
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = turn.text,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        BubbleRole.AI -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = "AI Assistant",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.green,
                    modifier = Modifier.padding(end = 6.dp, bottom = 3.dp),
                )
                Box(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .background(
                            color = palette.green.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                        )
                        .border(
                            0.8.dp,
                            palette.green.copy(alpha = 0.45f),
                            RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                        )
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = turn.text,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        BubbleRole.WHISPER -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .background(palette.pill, OneDialerShapes.Round)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "Whisper: ${turn.text}",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                    )
                }
            }
        }
    }
}

@Composable
private fun CallRecordingPlayerCard(
    recordingFilePath: String,
    audioTransportUsed: String,
) {
    val palette = MaterialTheme.onePalette
    val file = remember(recordingFilePath) {
        recordingFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 44L }
    }

    if (file == null) {
        OneUIGroupCard(
            items = listOf(
                OneUIGroupItemData(
                    title = "No audio file saved",
                    subtitle = "Two-way recordings from AI-handled calls will appear here automatically.",
                )
            ),
        )
        return
    }

    var isPlaying by remember(file.absolutePath) { mutableStateOf(false) }
    var currentMs by remember(file.absolutePath) { mutableIntStateOf(0) }
    var durationMs by remember(file.absolutePath) { mutableIntStateOf(0) }
    var loadError by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    val playerHolder = remember(file.absolutePath) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(file.absolutePath) {
        val mp = MediaPlayer()
        runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            durationMs = mp.duration.coerceAtLeast(1)
            mp.setOnCompletionListener {
                isPlaying = false
                currentMs = 0
                runCatching { mp.seekTo(0) }
            }
            playerHolder.value = mp
        }.onFailure { err ->
            loadError = err.message ?: "Unable to load audio"
            runCatching { mp.release() }
        }
        onDispose {
            isPlaying = false
            playerHolder.value = null
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
    }

    LaunchedEffect(isPlaying, playerHolder.value) {
        while (isPlaying) {
            val mp = playerHolder.value ?: break
            currentMs = runCatching { mp.currentPosition }.getOrDefault(currentMs)
            delay(160L)
        }
    }

    LiquidGlassCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Two-way call recording",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = audioTransportUsed.ifBlank { "AI + Caller audio" },
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LiquidGlassActionPill(
                    text = if (isPlaying) "Pause" else "Play",
                    onClick = {
                        val mp = playerHolder.value ?: return@LiquidGlassActionPill
                        runCatching {
                            if (mp.isPlaying) {
                                mp.pause()
                                isPlaying = false
                            } else {
                                mp.start()
                                isPlaying = true
                            }
                        }
                    },
                    accentColor = palette.green,
                )
            }

            if (loadError != null) {
                Text(
                    text = "Audio load error: $loadError",
                    fontSize = 12.5.sp,
                    color = palette.error,
                )
            } else {
                val safeMax = durationMs.coerceAtLeast(1).toFloat()
                Slider(
                    value = currentMs.coerceIn(0, durationMs).toFloat(),
                    onValueChange = { pos ->
                        val targetMs = pos.toInt()
                        currentMs = targetMs
                        runCatching { playerHolder.value?.seekTo(targetMs) }
                    },
                    valueRange = 0f..safeMax,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.green,
                        activeTrackColor = palette.green,
                        inactiveTrackColor = palette.controls,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatMs(currentMs),
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = formatMs(durationMs),
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                    )
                }
            }
        }
    }
}

private fun formatMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%02d:%02d".format(mins, secs)
}
