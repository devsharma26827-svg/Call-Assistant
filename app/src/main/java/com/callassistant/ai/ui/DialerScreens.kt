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
import com.callassistant.ai.ui.theme.callFrostSurface
import com.callassistant.ai.ui.theme.litSolidCallSurface
import com.callassistant.ai.ui.theme.smokeGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RowShape = RoundedCornerShape(24.dp)
private val RowBgColor = GlassPalette.CharcoalCard
private val RowBorderColor = Color(0x16FFFFFF)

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
                        glowColor = Color.White,
                        shape = CircleShape,
                        onClick = onNewContact
                    )
                    .smokeGlassSurface(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_add),
                    contentDescription = "New Contact",
                    modifier = Modifier.size(21.dp),
                    colorFilter = ColorFilter.tint(GlassPalette.TextWhite)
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
        // Bounded top T9 search area inside One Dialer Charcoal card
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
                        .clip(RoundedCornerShape(24.dp))
                        .background(GlassPalette.CharcoalCard)
                        .border(0.8.dp, Color(0x20FFFFFF), RoundedCornerShape(24.dp)),
                    contentPadding = PaddingValues(vertical = 6.dp),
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
                                    glowColor = Color.White,
                                    shape = RoundedCornerShape(16.dp),
                                    onClick = { onSelectSuggestion(contact.phoneNumber) }
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    color = GlassPalette.TextWhite,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = contact.phoneNumber,
                                    color = GlassPalette.TextAsh,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .bouncyGlowClick(
                                        pressScale = 0.88f,
                                        glowColor = GlassPalette.CallGreen,
                                        shape = CircleShape,
                                        onClick = { onCallClick(contact.phoneNumber) }
                                    )
                                    .litSolidCallSurface(GlassPalette.CallGreen, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_call_answer),
                                    contentDescription = "Call ${contact.displayName}",
                                    modifier = Modifier.size(15.dp),
                                    colorFilter = ColorFilter.tint(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean One Dialer Number Readout above keypad
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (dialDigits.isNotEmpty()) {
                Text(
                    text = dialDigits,
                    fontSize = when {
                        dialDigits.length > 15 -> 24.sp
                        dialDigits.length > 11 -> 29.sp
                        else -> 34.sp
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = GlassPalette.TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    letterSpacing = 0.5.sp
                )
                if (exactContact != null) {
                    Text(
                        text = exactContact.displayName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = GlassPalette.PhoneGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // ColorOS 17 / One Dialer Pill Key Grid (frosted milky keys + single lit Call button)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            keyRows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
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

            // Symmetric Bottom Row: [+ Save Contact]  [Lit Green Call Pill]  [Backspace]
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(62.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (dialDigits.isNotEmpty() && exactContact == null) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .bouncyGlowClick(
                                    pressScale = 0.89f,
                                    glowColor = Color.White,
                                    shape = CircleShape,
                                    onClick = { onSaveNewContact(dialDigits) }
                                )
                                .callFrostSurface(CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_add),
                                contentDescription = "Save Contact",
                                modifier = Modifier.size(21.dp),
                                colorFilter = ColorFilter.tint(GlassPalette.TextWhite)
                            )
                        }
                    }
                }

                val canCall = dialDigits.isNotBlank()
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(62.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(58.dp)
                            .bouncyGlowClick(
                                enabled = canCall,
                                pressScale = 0.89f,
                                glowColor = GlassPalette.CallGreen,
                                glowAlphaMax = 0.45f,
                                shape = RoundedCornerShape(999.dp),
                                onClick = { onCallClick(dialDigits) }
                            )
                            .litSolidCallSurface(
                                baseColor = GlassPalette.CallGreen,
                                shape = RoundedCornerShape(999.dp),
                                enabled = canCall
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_call_answer),
                            contentDescription = "Call",
                            modifier = Modifier.size(26.dp),
                            colorFilter = ColorFilter.tint(Color.White)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(62.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .bouncyGlowCombinedClick(
                                enabled = dialDigits.isNotEmpty(),
                                pressScale = 0.89f,
                                glowColor = Color.White,
                                shape = CircleShape,
                                onClick = onBackspace,
                                onLongClick = onClearAll
                            )
                            .callFrostSurface(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_backspace),
                            contentDescription = "Backspace",
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(
                                GlassPalette.TextWhite.copy(alpha = if (dialDigits.isNotEmpty()) 0.92f else 0.32f)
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
    val pillShape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .width(88.dp)
            .height(62.dp)
            .bouncyGlowCombinedClick(
                pressScale = 0.90f,
                glowColor = Color.White,
                glowAlphaMax = 0.34f,
                shape = pillShape,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .callFrostSurface(pillShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = digit.toString(),
            fontSize = 29.sp,
            fontWeight = FontWeight.Normal,
            color = GlassPalette.TextWhite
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
        CallHistoryType.MISSED, CallHistoryType.REJECTED, CallHistoryType.BLOCKED -> GlassPalette.DeclineRed
        CallHistoryType.OUTGOING -> GlassPalette.PhoneGreen
        else -> GlassPalette.SectionMist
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
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (entry.type == CallHistoryType.MISSED) GlassPalette.DeclineRed else GlassPalette.TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (matchedNote != null) {
                    val hasAudio = matchedNote.recordingFilePath.isNotBlank()
                    Box(
                        modifier = Modifier
                            .background(GlassPalette.CallGreen.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                            .border(0.7.dp, GlassPalette.PhoneGreen.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (hasAudio) "AI • Audio" else "AI Chat",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF86EFAC),
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = GlassPalette.TextAsh,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Text(
            text = timeLabel,
            fontSize = 11.5.sp,
            color = GlassPalette.TextAsh,
            maxLines = 1
        )

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .size(32.dp)
                .bouncyGlowClick(
                    pressScale = 0.88f,
                    glowColor = GlassPalette.CallGreen,
                    shape = CircleShape,
                    onClick = onCall
                )
                .background(GlassPalette.CallGreen.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_call_answer),
                contentDescription = "Call",
                modifier = Modifier.size(15.dp),
                colorFilter = ColorFilter.tint(GlassPalette.PhoneGreen)
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .size(32.dp)
                .bouncyGlowClick(
                    pressScale = 0.88f,
                    glowColor = Color.White,
                    shape = CircleShape,
                    onClick = onOpenProfile
                )
                .background(GlassPalette.CharcoalPill, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_info),
                contentDescription = "Details",
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(GlassPalette.SectionMist)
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
                .background(GlassPalette.CharcoalPill)
                .border(0.8.dp, Color(0x28FFFFFF), CircleShape),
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
                    color = GlassPalette.TextWhite,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.displayName,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = GlassPalette.TextWhite,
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
                fontSize = 13.sp,
                color = GlassPalette.TextAsh,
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
                    glowColor = GlassPalette.CallGreen,
                    shape = CircleShape,
                    onClick = onCall
                )
                .litSolidCallSurface(GlassPalette.CallGreen, CircleShape),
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
            .smokeGlassSurface(RoundedCornerShape(34.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = GlassPalette.TextAsh,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = GlassPalette.TextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal
            ),
            cursorBrush = SolidColor(GlassPalette.CallGreen),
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
    val bg = if (selected) GlassPalette.CharcoalPillActive else GlassPalette.SmokeGlass
    val borderColor = if (selected) Color(0x3EFFFFFF) else Color(0x1CFFFFFF)
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .bouncyGlowClick(
                pressScale = 0.92f,
                glowColor = Color.White,
                shape = shape,
                onClick = onClick
            )
            .background(bg, shape)
            .border(0.9.dp, borderColor, shape)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) GlassPalette.TextWhite else GlassPalette.SectionMist
        )
    }
}

private fun formatDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
