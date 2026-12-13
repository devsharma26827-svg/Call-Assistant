package com.callassistant.ai.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.R
import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallHistoryType
import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.data.model.PhoneContactEntry
import com.callassistant.ai.data.repository.CallSummaryRepository
import com.callassistant.ai.data.repository.PhoneDataRepository
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassActionPill
import com.callassistant.ai.ui.theme.LiquidGlassCard
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.bouncyGlowCombinedClick
import com.callassistant.ai.ui.theme.LiquidGlassPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RowShape = RoundedCornerShape(20.dp)
private val RowBgColor = Color(0x18FFFFFF)
private val RowBorderColor = Color(0x26FFFFFF)

@Composable
fun RecentsTabContent(
    history: List<CallHistoryEntry>,
    summaryNotes: List<CallSummaryNote> = emptyList(),
    hasCallLogPermission: Boolean,
    onRequestPermissions: () -> Unit,
    onCallNumber: (String) -> Unit,
    onOpenCallDetail: (CallHistoryEntry, CallSummaryNote?) -> Unit = { _, _ -> },
    onOpenProfile: (CallHistoryEntry) -> Unit,
    onLongPressEntry: (CallHistoryEntry) -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var missedOnly by remember { mutableStateOf(false) }

    val filtered = remember(history, searchQuery, missedOnly) {
        PhoneDataRepository.filterCallHistory(history, searchQuery, missedOnly)
    }

    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
    val todayKey = remember { dateFormatter.format(Date()) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!hasCallLogPermission) {
            LiquidGlassCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                tintAlpha = 0.14f
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Allow Call History Access",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Grant Call Log permission so your real phone call history appears here immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    LiquidGlassActionPill(
                        text = "Allow Call History",
                        onClick = onRequestPermissions,
                        accentColor = GlassPalette.AccentGold
                    )
                }
            }
            return
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search recent calls or numbers..."
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipGlass(
                    text = "All",
                    selected = !missedOnly,
                    onClick = { missedOnly = false }
                )
                FilterChipGlass(
                    text = "Missed",
                    selected = missedOnly,
                    onClick = { missedOnly = true }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
            ) {
                LiquidGlassCard(tintAlpha = 0.08f) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "No matching call history" else "No recent calls found",
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 122.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filtered,
                    key = { it.id },
                    contentType = { "recent_row" }
                ) { entry ->
                    val dateStr = dateFormatter.format(Date(entry.dateMillis))
                    val timeLabel = if (dateStr == todayKey) {
                        timeFormatter.format(Date(entry.dateMillis))
                    } else {
                        dateStr
                    }
                    val matchedNote = remember(entry.id, summaryNotes) {
                        CallSummaryRepository.findMatchingNote(
                            phoneNumber = entry.number,
                            callStartMillis = entry.dateMillis,
                            durationSeconds = entry.durationSeconds,
                            notes = summaryNotes,
                        )
                    }
                    CallHistoryRow(
                        entry = entry,
                        matchedNote = matchedNote,
                        timeLabel = timeLabel,
                        onCall = { onCallNumber(entry.number) },
                        onOpenDetail = { onOpenCallDetail(entry, matchedNote) },
                        onOpenProfile = { onOpenProfile(entry) },
                        onLongPress = { onLongPressEntry(entry) }
                    )
                }
            }
        }
    }
}

@Composable
fun ContactsTabContent(
    contacts: List<PhoneContactEntry>,
    hasContactsPermission: Boolean,
    onRequestPermissions: () -> Unit,
    onCallNumber: (String) -> Unit,
    onOpenProfile: (PhoneContactEntry) -> Unit,
    onLongPressContact: (PhoneContactEntry) -> Unit = {},
    onNewContact: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(contacts, searchQuery) {
        PhoneDataRepository.filterContacts(contacts, searchQuery)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!hasContactsPermission) {
            LiquidGlassCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                tintAlpha = 0.14f
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Allow Contacts Access",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Grant Contacts permission to load, search, and edit all your saved & Google contacts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    LiquidGlassActionPill(
                        text = "Allow Contacts",
                        onClick = onRequestPermissions,
                        accentColor = GlassPalette.AccentGold
                    )
                }
            }
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                LiquidSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search ${contacts.size} contacts..."
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .bouncyGlowClick(
                        pressScale = 0.89f,
                        glowColor = GlassPalette.AccentGold,
                        shape = CircleShape,
                        onClick = onNewContact
                    )
                    .background(GlassPalette.AccentAmber.copy(alpha = 0.24f), CircleShape)
                    .border(1.dp, GlassPalette.AccentGold.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_add),
                    contentDescription = "New Contact",
                    modifier = Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(Color.White)
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
            ) {
                LiquidGlassCard(tintAlpha = 0.08f) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "No contacts match \"$searchQuery\"" else "No contacts found",
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 122.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filtered,
                    key = { "${it.id}_${it.phoneNumber}" },
                    contentType = { "contact_row" }
                ) { contact ->
                    ContactRow(
                        contact = contact,
                        onOpenProfile = { onOpenProfile(contact) },
                        onCall = { onCallNumber(contact.phoneNumber) },
                        onLongPress = { onLongPressContact(contact) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadTabContent(
    dialDigits: String,
    contacts: List<PhoneContactEntry>,
    onDigitClick: (Char) -> Unit,
    onSelectSuggestion: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onCallClick: (String) -> Unit,
    onSaveNewContact: (String) -> Unit
) {
    val matches = remember(contacts, dialDigits) {
        PhoneDataRepository.searchKeypadMatches(contacts, dialDigits, maxResults = 6)
    }
    val exactContact = remember(contacts, dialDigits) {
        if (dialDigits.isBlank()) null else PhoneDataRepository.findContactByNumber(contacts, dialDigits)
    }

    val keyRows = remember {
        listOf(
            listOf('1', '2', '3'),
            listOf('4', '5', '6'),
            listOf('7', '8', '9'),
            listOf('*', '0', '#')
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(bottom = 92.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Bounded top search area: scrolls smoothly without ever shifting or squishing the dialpad below
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            if (matches.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xD814101B))
                        .border(0.9.dp, GlassPalette.AccentGold.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    reverseLayout = true
                ) {
                    items(
                        items = matches,
                        key = { "${it.id}_${it.phoneNumber}" }
                    ) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyGlowClick(
                                    pressScale = 0.97f,
                                    glowColor = GlassPalette.AccentGold,
                                    shape = RoundedCornerShape(14.dp),
                                    onClick = { onSelectSuggestion(contact.phoneNumber) }
                                )
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = contact.phoneNumber,
                                    color = GlassPalette.AccentGoldSoft,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .bouncyGlowClick(
                                        pressScale = 0.88f,
                                        glowColor = GlassPalette.AccentEmerald,
                                        shape = CircleShape,
                                        onClick = { onCallClick(contact.phoneNumber) }
                                    )
                                    .background(GlassPalette.AccentEmeraldDeep.copy(alpha = 0.28f), CircleShape)
                                    .border(0.8.dp, GlassPalette.AccentEmeraldDeep.copy(alpha = 0.65f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_call_answer),
                                    contentDescription = "Call ${contact.displayName}",
                                    modifier = Modifier.size(14.dp),
                                    colorFilter = ColorFilter.tint(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean iOS-style Number Readout directly above keypad (zero bulky yellow pills)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (dialDigits.isNotEmpty()) {
                Text(
                    text = dialDigits,
                    fontSize = when {
                        dialDigits.length > 15 -> 23.sp
                        dialDigits.length > 11 -> 28.sp
                        else -> 33.sp
                    },
                    fontWeight = FontWeight.Normal,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    letterSpacing = 1.sp
                )
                if (exactContact != null) {
                    Text(
                        text = exactContact.displayName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = GlassPalette.AccentEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Locked-geometry iOS-proportioned Dialpad Grid (never moves or compresses)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            keyRows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEach { digit ->
                        DialerKeyOrb(
                            digit = digit,
                            onClick = { onDigitClick(digit) },
                            onLongClick = if (digit == '0') {
                                { onDigitClick('+') }
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            // Symmetric Bottom Row: [+ Save Contact]  [Call]  [Backspace]
            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(74.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (dialDigits.isNotEmpty() && exactContact == null) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .bouncyGlowClick(
                                    pressScale = 0.89f,
                                    glowColor = GlassPalette.AccentGold,
                                    shape = CircleShape,
                                    onClick = { onSaveNewContact(dialDigits) }
                                )
                                .background(Color.White.copy(alpha = 0.12f), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_add),
                                contentDescription = "Save Contact",
                                modifier = Modifier.size(22.dp),
                                colorFilter = ColorFilter.tint(Color.White)
                            )
                        }
                    }
                }

                val canCall = dialDigits.isNotBlank()
                Box(
                    modifier = Modifier.size(74.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .bouncyGlowClick(
                                enabled = canCall,
                                pressScale = 0.89f,
                                glowColor = GlassPalette.AccentEmerald,
                                glowAlphaMax = 0.54f,
                                shape = CircleShape,
                                onClick = { onCallClick(dialDigits) }
                            )
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        GlassPalette.AccentEmeraldDeep.copy(alpha = if (canCall) 0.94f else 0.32f),
                                        Color(0xFF16A34A).copy(alpha = if (canCall) 0.74f else 0.20f)
                                    )
                                ),
                                CircleShape
                            )
                            .border(
                                width = 1.4.dp,
                                color = Color.White.copy(alpha = if (canCall) 0.75f else 0.22f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_call_answer),
                            contentDescription = "Call",
                            modifier = Modifier.size(28.dp),
                            colorFilter = ColorFilter.tint(Color.White)
                        )
                    }
                }

                Box(
                    modifier = Modifier.size(74.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .bouncyGlowCombinedClick(
                                enabled = dialDigits.isNotEmpty(),
                                pressScale = 0.89f,
                                glowColor = GlassPalette.AccentGoldSoft,
                                shape = CircleShape,
                                onClick = onBackspace,
                                onLongClick = onClearAll
                            )
                            .background(Color.White.copy(alpha = if (dialDigits.isNotEmpty()) 0.14f else 0.05f), CircleShape)
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = if (dialDigits.isNotEmpty()) 0.35f else 0.12f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_backspace),
                            contentDescription = "Backspace",
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(
                                Color.White.copy(alpha = if (dialDigits.isNotEmpty()) 0.92f else 0.30f)
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialerKeyOrb(
    digit: Char,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?
) {
    Box(
        modifier = Modifier
            .size(74.dp)
            .bouncyGlowCombinedClick(
                pressScale = 0.89f,
                glowColor = GlassPalette.AccentGold,
                glowAlphaMax = 0.50f,
                shape = CircleShape,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .background(Color(0x26FFFFFF), CircleShape)
            .border(1.dp, Color(0x48FFFFFF), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = digit.toString(),
            fontSize = 30.sp,
            fontWeight = FontWeight.Normal,
            color = Color.White
        )
    }
}

@Composable
private fun CallHistoryRow(
    entry: CallHistoryEntry,
    matchedNote: CallSummaryNote?,
    timeLabel: String,
    onCall: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenProfile: () -> Unit,
    onLongPress: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val title = entry.cachedName ?: entry.number
    val typeColor = when (entry.type) {
        CallHistoryType.MISSED, CallHistoryType.REJECTED, CallHistoryType.BLOCKED -> GlassPalette.AccentCoral
        CallHistoryType.OUTGOING -> GlassPalette.AccentEmerald
        else -> GlassPalette.AccentGold
    }
    val typeIcon = when (entry.type) {
        CallHistoryType.OUTGOING -> R.drawable.ic_call_outgoing
        CallHistoryType.MISSED, CallHistoryType.REJECTED, CallHistoryType.BLOCKED -> R.drawable.ic_call_missed
        else -> R.drawable.ic_call_incoming
    }

    val subtitle = remember(entry) {
        buildString {
            append(entry.type.label)
            if (entry.durationSeconds > 0) {
                append(" (")
                append(formatDuration(entry.durationSeconds))
                append(")")
            }
            if (entry.cachedName != null) {
                append(" • ")
                append(entry.number)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyGlowCombinedClick(
                pressScale = 0.97f,
                glowColor = GlassPalette.AccentGold,
                glowAlphaMax = 0.34f,
                shape = RowShape,
                onClick = onOpenDetail,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
            .background(RowBgColor, RowShape)
            .border(0.9.dp, RowBorderColor, RowShape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(typeColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = typeIcon),
                contentDescription = entry.type.label,
                modifier = Modifier.size(17.dp),
                colorFilter = ColorFilter.tint(typeColor)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (entry.type == CallHistoryType.MISSED) Color(0xFFFCA5A5) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (matchedNote != null) {
                    val hasAudio = matchedNote.recordingFilePath.isNotBlank()
                    Box(
                        modifier = Modifier
                            .background(GlassPalette.AccentAmber.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                            .border(0.7.dp, GlassPalette.AccentGold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (hasAudio) "AI • Audio" else "AI Chat",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.AccentGoldSoft,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Text(
            text = timeLabel,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.55f),
            maxLines = 1
        )

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .size(30.dp)
                .bouncyGlowClick(
                    pressScale = 0.88f,
                    glowColor = GlassPalette.AccentEmerald,
                    shape = CircleShape,
                    onClick = onCall
                )
                .background(GlassPalette.AccentEmerald.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_call_answer),
                contentDescription = "Call",
                modifier = Modifier.size(15.dp),
                colorFilter = ColorFilter.tint(GlassPalette.AccentEmerald)
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .size(30.dp)
                .bouncyGlowClick(
                    pressScale = 0.88f,
                    glowColor = GlassPalette.AccentGold,
                    shape = CircleShape,
                    onClick = onOpenProfile
                )
                .background(Color.White.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_info),
                contentDescription = "Details",
                modifier = Modifier.size(17.dp),
                colorFilter = ColorFilter.tint(GlassPalette.AccentGold)
            )
        }
    }
}

@Composable
private fun ContactRow(
    contact: PhoneContactEntry,
    onOpenProfile: () -> Unit,
    onCall: () -> Unit,
    onLongPress: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val initials = remember(contact.displayName) { computeInitials(contact.displayName) }

    val photoBitmap by produceState<Bitmap?>(initialValue = null, key1 = contact.photoUri) {
        if (contact.photoUri != null) {
            value = withContext(Dispatchers.IO) {
                PhoneDataRepository.loadContactBitmap(context, contact.photoUri)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyGlowCombinedClick(
                pressScale = 0.97f,
                glowColor = GlassPalette.AccentGold,
                glowAlphaMax = 0.34f,
                shape = RowShape,
                onClick = onOpenProfile,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
            .background(RowBgColor, RowShape)
            .border(0.9.dp, RowBorderColor, RowShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(GlassPalette.AccentAmber.copy(alpha = 0.22f))
                .border(1.dp, GlassPalette.AccentGold.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (photoBitmap != null) {
                Image(
                    bitmap = photoBitmap!!.asImageBitmap(),
                    contentDescription = contact.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials,
                    color = GlassPalette.AccentGoldSoft,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.displayName,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (contact.accountHint != null) {
                    "${contact.phoneNumber} • ${contact.accountHint}"
                } else {
                    contact.phoneNumber
                },
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .size(36.dp)
                .bouncyGlowClick(
                    pressScale = 0.88f,
                    glowColor = GlassPalette.AccentEmerald,
                    shape = CircleShape,
                    onClick = onCall
                )
                .background(GlassPalette.AccentEmeraldDeep.copy(alpha = 0.25f), CircleShape)
                .border(0.9.dp, GlassPalette.AccentEmeraldDeep.copy(alpha = 0.60f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_call_answer),
                contentDescription = "Call ${contact.displayName}",
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(Color.White)
            )
        }
    }
}

@Composable
private fun LiquidSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.11f))
            .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(999.dp))
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = Color.White.copy(alpha = 0.48f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(GlassPalette.AccentGold),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun FilterChipGlass(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) GlassPalette.AccentAmber.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f)
    val borderColor = if (selected) GlassPalette.AccentGold else Color.White.copy(alpha = 0.22f)
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .bouncyGlowClick(
                pressScale = 0.92f,
                glowColor = GlassPalette.AccentGold,
                shape = shape,
                onClick = onClick
            )
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

private fun formatDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
