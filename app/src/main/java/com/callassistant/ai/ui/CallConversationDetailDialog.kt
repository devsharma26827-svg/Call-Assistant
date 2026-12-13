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
import androidx.compose.ui.graphics.Brush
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
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassActionPill
import com.callassistant.ai.ui.theme.LiquidGlassCard
import com.callassistant.ai.ui.theme.LiquidGlassPill
import com.callassistant.ai.ui.theme.bouncyGlowClick
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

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

@Composable
fun CallConversationDetailScreen(
    target: CallDetailTarget,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onOpenProfile: (String, String?) -> Unit,
    onDeleteNote: (String) -> Unit,
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
    val note = target.summaryNote
    val turns = remember(note?.transcript) {
        parseTranscriptTurns(note?.transcript.orEmpty())
    }
    val dateLabel = remember(target.dateMillis, note) {
        if (note != null) "${note.dateText} • ${note.timeText}" else dateFmt.format(Date(target.dateMillis))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .bouncyGlowClick(
                            pressScale = 0.89f,
                            glowColor = GlassPalette.AccentGold,
                            shape = CircleShape,
                            onClick = onBack,
                        )
                        .background(Color.White.copy(alpha = 0.14f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_back),
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(Color.White),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = target.phoneNumber.ifBlank { "Private Number" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (target.phoneNumber.isNotBlank()) {
                    LiquidGlassActionPill(
                        text = "Profile",
                        onClick = { onOpenProfile(target.phoneNumber, target.displayTitle) },
                        accentColor = GlassPalette.AccentGoldSoft,
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .bouncyGlowClick(
                                pressScale = 0.88f,
                                glowColor = GlassPalette.AccentEmerald,
                                shape = CircleShape,
                                onClick = { onCall(target.phoneNumber) },
                            )
                            .background(GlassPalette.AccentEmerald.copy(alpha = 0.22f), CircleShape)
                            .border(1.dp, GlassPalette.AccentEmerald.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_call_answer),
                            contentDescription = "Call Back",
                            modifier = Modifier.size(18.dp),
                            colorFilter = ColorFilter.tint(GlassPalette.AccentEmerald),
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                LiquidGlassCard(tintAlpha = 0.13f, contentPadding = PaddingValues(15.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiquidGlassPill(
                                text = target.callTypeLabel,
                                accentColor = GlassPalette.AccentGold,
                            )
                            LiquidGlassPill(
                                text = "${target.durationSeconds}s",
                                accentColor = GlassPalette.AccentEmerald,
                            )
                            if (note != null) {
                                LiquidGlassPill(
                                    text = if (note.wasAutoPickedUp) "AI Handled" else "AI Takeover",
                                    accentColor = GlassPalette.AccentAmber,
                                )
                            }
                        }
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        if (note != null) {
                            Text(
                                text = note.conciseSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.94f),
                            )
                            if (note.highlights.isNotEmpty()) {
                                note.highlights.take(4).forEach { h ->
                                    Text(
                                        text = "• $h",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GlassPalette.AccentGoldSoft,
                                    )
                                }
                            }
                            if (note.actionReminders.isNotEmpty()) {
                                note.actionReminders.take(3).forEach { r ->
                                    Text(
                                        text = "Reminder: $r",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = GlassPalette.AccentEmerald,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Normal call log — AI Assistant ne is call par conversation handle nahi ki.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f),
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Call Conversation (${turns.size} messages)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }

            if (turns.isEmpty()) {
                item {
                    LiquidGlassCard(tintAlpha = 0.08f, contentPadding = PaddingValues(14.dp)) {
                        Text(
                            text = if (note != null) {
                                "Is AI call par koi spoken messages capture nahi hue."
                            } else {
                                "Jab AI call handle karega, caller aur aapki assistant ki poori chat yahan message bubbles ki tarah dikhegi."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                        )
                    }
                }
            } else {
                item {
                    LiquidGlassCard(tintAlpha = 0.09f, contentPadding = PaddingValues(14.dp)) {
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

            item {
                Text(
                    text = "Call Voice Recording",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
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
                            text = "Delete AI Log & Recording",
                            onClick = {
                                onDeleteNote(note.id)
                                onBack()
                            },
                            accentColor = GlassPalette.AccentCoral,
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
    when (turn.role) {
        BubbleRole.CALLER -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = callerLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 6.dp, bottom = 3.dp),
                )
                Box(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .background(
                            color = Color.White.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                        )
                        .border(
                            0.8.dp,
                            Color.White.copy(alpha = 0.24f),
                            RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                        )
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = turn.text,
                        color = Color.White,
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
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = GlassPalette.AccentGoldSoft,
                    modifier = Modifier.padding(end = 6.dp, bottom = 3.dp),
                )
                Box(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    GlassPalette.AccentAmber.copy(alpha = 0.30f),
                                    GlassPalette.AccentGold.copy(alpha = 0.20f),
                                ),
                            ),
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                        )
                        .border(
                            0.9.dp,
                            GlassPalette.AccentGold.copy(alpha = 0.50f),
                            RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                        )
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = turn.text,
                        color = Color.White,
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
                        .background(GlassPalette.AccentAmber.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                        .border(0.7.dp, GlassPalette.AccentAmber.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "Whisper: ${turn.text}",
                        color = GlassPalette.AccentGoldSoft,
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
    val file = remember(recordingFilePath) {
        recordingFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 44L }
    }

    if (file == null) {
        LiquidGlassCard(tintAlpha = 0.09f, contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "No Audio File Saved",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = "Har naye AI-handled call ki two-way voice recording (Caller + AI Assistant) automatically yahan save hogi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f),
                )
            }
        }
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

    LiquidGlassCard(tintAlpha = 0.14f, contentPadding = PaddingValues(15.dp)) {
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
                        text = "Two-Way Call Recording (AI + Caller)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = audioTransportUsed.ifBlank { "Clear Speech Boost Enabled" },
                        style = MaterialTheme.typography.labelSmall,
                        color = GlassPalette.AccentGoldSoft,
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
                    accentColor = if (isPlaying) GlassPalette.AccentEmerald else GlassPalette.AccentGold,
                )
            }

            if (loadError != null) {
                Text(
                    text = "Audio load error: $loadError",
                    style = MaterialTheme.typography.labelSmall,
                    color = GlassPalette.AccentCoral,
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
                        thumbColor = GlassPalette.AccentGold,
                        activeTrackColor = GlassPalette.AccentGold,
                        inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatMs(currentMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Text(
                        text = formatMs(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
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
