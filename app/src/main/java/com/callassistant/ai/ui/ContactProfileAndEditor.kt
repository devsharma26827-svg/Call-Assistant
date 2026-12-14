package com.callassistant.ai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.callassistant.ai.ui.theme.LiquidGlassPill
import com.callassistant.ai.ui.theme.bouncyGlowClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContactProfileTarget(
    val contact: PhoneContactEntry?,
    val phoneNumber: String,
    val displayTitle: String
)

data class ContactEditorDraft(
    val existingContact: PhoneContactEntry?,
    val initialName: String,
    val initialPhone: String
)

data class ContactActionTarget(
    val contact: PhoneContactEntry?,
    val displayName: String,
    val phoneNumber: String
)

private data class ProfileCallTimelineRow(
    val key: String,
    val label: String,
    val accentColor: Color,
    val dateMillis: Long,
    val durationSeconds: Long,
    val historyEntry: CallHistoryEntry?,
    val summaryNote: CallSummaryNote?,
)

@Composable
fun ContactProfileScreen(
    target: ContactProfileTarget,
    allHistory: List<CallHistoryEntry>,
    summaryNotes: List<CallSummaryNote> = emptyList(),
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onEditInKeypad: (String) -> Unit,
    onOpenEditor: (ContactEditorDraft) -> Unit,
    onOpenCallDetail: (CallDetailTarget) -> Unit = {},
) {
    val context = LocalContext.current
    val contact = target.contact
    val targetDigits = remember(target.phoneNumber) {
        PhoneDataRepository.normalizeDigits(target.phoneNumber)
    }
    val timelineRows = remember(allHistory, summaryNotes, targetDigits, target.phoneNumber) {
        val matchingEntries = allHistory.filter { entry ->
            val entryDigits = PhoneDataRepository.normalizeDigits(entry.number)
            (targetDigits.isNotEmpty() && entryDigits == targetDigits) || entry.number == target.phoneNumber
        }
        val matchedNoteIds = mutableSetOf<String>()
        val entryRows = matchingEntries.map { entry ->
            val note = CallSummaryRepository.findMatchingNote(
                phoneNumber = entry.number,
                callStartMillis = entry.dateMillis,
                durationSeconds = entry.durationSeconds,
                notes = summaryNotes,
            )
            if (note != null) matchedNoteIds += note.id
            val color = when (entry.type) {
                CallHistoryType.MISSED, CallHistoryType.REJECTED, CallHistoryType.BLOCKED -> GlassPalette.AccentCoral
                CallHistoryType.OUTGOING -> GlassPalette.AccentEmerald
                else -> GlassPalette.AccentGold
            }
            ProfileCallTimelineRow(
                key = "log_${entry.id}",
                label = entry.type.label,
                accentColor = color,
                dateMillis = entry.dateMillis,
                durationSeconds = entry.durationSeconds,
                historyEntry = entry,
                summaryNote = note,
            )
        }
        val unmatchedAiRows = summaryNotes
            .filter { note ->
                if (note.id in matchedNoteIds) return@filter false
                val noteDigits = CallSummaryRepository.normalizePhoneDigits(note.phoneNumber)
                (targetDigits.isNotEmpty() && noteDigits == targetDigits) || note.phoneNumber == target.phoneNumber
            }
            .map { note ->
                ProfileCallTimelineRow(
                    key = "ai_${note.id}",
                    label = if (note.wasAutoPickedUp) "AI Auto-Pickup" else "AI Handover",
                    accentColor = GlassPalette.AccentGold,
                    dateMillis = note.timestampMillis,
                    durationSeconds = note.durationSeconds,
                    historyEntry = null,
                    summaryNote = note,
                )
            }
        (entryRows + unmatchedAiRows).sortedByDescending { it.dateMillis }
    }

    val photoBitmap by produceState<Bitmap?>(initialValue = null, key1 = contact?.photoUri) {
        value = withContext(Dispatchers.IO) {
            PhoneDataRepository.loadContactBitmap(context, contact?.photoUri)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .bouncyGlowClick(
                            pressScale = 0.89f,
                            glowColor = GlassPalette.AccentGold,
                            shape = CircleShape,
                            onClick = onBack
                        )
                        .background(Color.White.copy(alpha = 0.14f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_back),
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(Color.White)
                    )
                }
                Text(
                    text = if (contact != null) "Contact Profile" else "Caller Details",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            LiquidGlassActionPill(
                text = if (contact != null) "Edit / Photo" else "Save Contact",
                onClick = {
                    onOpenEditor(
                        ContactEditorDraft(
                            existingContact = contact,
                            initialName = contact?.displayName ?: "",
                            initialPhone = target.phoneNumber
                        )
                    )
                },
                accentColor = GlassPalette.AccentGold
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LiquidGlassCard(tintAlpha = 0.14f) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            GlassPalette.AccentAmber.copy(alpha = 0.34f),
                                            GlassPalette.AccentRose.copy(alpha = 0.26f)
                                        )
                                    )
                                )
                                .border(1.4.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                                .clickable {
                                    onOpenEditor(
                                        ContactEditorDraft(
                                            existingContact = contact,
                                            initialName = contact?.displayName ?: "",
                                            initialPhone = target.phoneNumber
                                        )
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (photoBitmap != null) {
                                Image(
                                    bitmap = photoBitmap!!.asImageBitmap(),
                                    contentDescription = target.displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = computeInitials(target.displayTitle),
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = target.displayTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = target.phoneNumber,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                        if (contact?.accountHint != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LiquidGlassPill(
                                text = "${contact.accountHint} Contact",
                                accentColor = Color(0xFF5EEAD4)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiquidGlassActionPill(
                                text = "Call Now",
                                onClick = { onCall(target.phoneNumber) },
                                modifier = Modifier.weight(1f),
                                accentColor = Color(0xFF22C55E)
                            )
                            LiquidGlassActionPill(
                                text = "Keypad",
                                onClick = { onEditInKeypad(target.phoneNumber) },
                                modifier = Modifier.weight(1f),
                                accentColor = GlassPalette.AccentGold
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Call History (${timelineRows.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }

            if (timelineRows.isEmpty()) {
                item {
                    LiquidGlassCard(tintAlpha = 0.08f) {
                        Text(
                            text = "No call history recorded with this number.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                }
            } else {
                items(timelineRows, key = { it.key }) { row ->
                    val rowShape = RoundedCornerShape(18.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyGlowClick(
                                pressScale = 0.97f,
                                glowColor = GlassPalette.AccentGold,
                                shape = rowShape,
                                onClick = {
                                    onOpenCallDetail(
                                        CallDetailTarget(
                                            displayTitle = target.displayTitle,
                                            phoneNumber = target.phoneNumber,
                                            callTypeLabel = row.label,
                                            dateMillis = row.dateMillis,
                                            durationSeconds = row.durationSeconds,
                                            historyEntry = row.historyEntry,
                                            summaryNote = row.summaryNote,
                                        )
                                    )
                                }
                            )
                            .background(Color.White.copy(alpha = 0.09f), rowShape)
                            .border(0.8.dp, Color.White.copy(alpha = 0.18f), rowShape)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = row.label,
                                    color = row.accentColor,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                if (row.summaryNote != null) {
                                    val hasAudio = row.summaryNote.recordingFilePath.isNotBlank()
                                    Box(
                                        modifier = Modifier
                                            .background(GlassPalette.AccentAmber.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                                            .border(0.7.dp, GlassPalette.AccentGold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = if (hasAudio) "AI Chat • Audio" else "AI Chat",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GlassPalette.AccentGoldSoft,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = dateFormatter.format(Date(row.dateMillis)),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp
                            )
                            row.summaryNote?.conciseSummary?.takeIf { it.isNotBlank() }?.let { summary ->
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = summary,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (row.durationSeconds > 0) "${row.durationSeconds}s" else "—",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ContactEditorDialog(
    draft: ContactEditorDraft,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, photoBytes: ByteArray?) -> Unit
) {
    val context = LocalContext.current
    var name by remember(draft) { mutableStateOf(draft.initialName) }
    var phone by remember(draft) { mutableStateOf(draft.initialPhone) }
    var selectedPhotoBytes by remember(draft) { mutableStateOf<ByteArray?>(null) }

    val existingBitmap by produceState<Bitmap?>(initialValue = null, key1 = draft.existingContact?.photoUri) {
        value = withContext(Dispatchers.IO) {
            PhoneDataRepository.loadContactBitmap(context, draft.existingContact?.photoUri)
        }
    }
    val previewBitmap = remember(selectedPhotoBytes, existingBitmap) {
        selectedPhotoBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: existingBitmap
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedPhotoBytes = PhoneDataRepository.decodeAndCompressPhoto(context, uri)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val modalShape = RoundedCornerShape(26.dp)
        val modalBg = remember {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xF51E1E1E),
                    Color(0xFC141416)
                )
            )
        }
        val modalBorder = remember {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0x4AFFFFFF),
                    Color(0x18FFFFFF),
                    Color(0x2EFFFFFF)
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(modalShape)
                .background(brush = modalBg, shape = modalShape)
                .border(width = 1.2.dp, brush = modalBorder, shape = modalShape)
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (draft.existingContact != null) "Edit Contact" else "New Contact",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.2.dp, GlassPalette.AccentGold.copy(alpha = 0.65f), CircleShape)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Contact photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = if (name.isNotBlank()) computeInitials(name) else "+",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.AccentGold
                        )
                    }
                }

                Text(
                    text = "Tap photo to ${if (previewBitmap != null) "change" else "add"} image",
                    fontSize = 12.sp,
                    color = GlassPalette.AccentGold,
                    modifier = Modifier.clickable {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )

                GlassInputField(
                    label = "Full Name",
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "Enter contact name"
                )

                GlassInputField(
                    label = "Phone Number",
                    value = phone,
                    onValueChange = { phone = it },
                    placeholder = "Enter phone number"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassActionPill(
                        text = "Cancel",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        accentColor = Color(0xFF94A3B8)
                    )
                    LiquidGlassActionPill(
                        text = "Save",
                        onClick = { onSave(name, phone, selectedPhotoBytes) },
                        enabled = name.isNotBlank() && phone.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        accentColor = Color(0xFF22C55E)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.72f)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = Color.White.copy(alpha = 0.40f),
                    fontSize = 14.sp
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
}

fun computeInitials(display: String): String {
    val parts = display.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}

@Composable
fun ContactActionMenuDialog(
    target: ContactActionTarget,
    allHistory: List<CallHistoryEntry>,
    isBlocked: Boolean,
    onDismiss: () -> Unit,
    onCall: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenEdit: () -> Unit,
    onEditBeforeCall: (String) -> Unit,
    onToggleFavorite: (contactId: Long, nextStarred: Boolean) -> Unit,
    onToggleBlock: (String) -> Unit,
    onDeleteContact: (Long) -> Unit
) {
    val context = LocalContext.current
    val contact = target.contact
    var confirmDelete by remember { mutableStateOf(false) }

    val targetDigits = remember(target.phoneNumber) {
        PhoneDataRepository.normalizeDigits(target.phoneNumber)
    }
    val matchingCalls = remember(allHistory, targetDigits, target.phoneNumber) {
        allHistory.filter { entry ->
            val entryDigits = PhoneDataRepository.normalizeDigits(entry.number)
            (targetDigits.isNotEmpty() && entryDigits == targetDigits) || entry.number == target.phoneNumber
        }
    }
    val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    val photoBitmap by produceState<Bitmap?>(initialValue = null, key1 = contact?.photoUri) {
        value = withContext(Dispatchers.IO) {
            PhoneDataRepository.loadContactBitmap(context, contact?.photoUri)
        }
    }
    var isStarred by remember(contact?.contactId) { mutableStateOf(false) }
    LaunchedEffect(contact?.contactId) {
        if (contact != null) {
            isStarred = withContext(Dispatchers.IO) {
                PhoneDataRepository.isContactStarred(context, contact.contactId)
            }
        }
    }

    val dialogShape = RoundedCornerShape(26.dp)
    val modalBg = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xF51E1E1E),
                Color(0xFC121214)
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .clip(dialogShape)
                .background(modalBg, dialogShape)
                .border(1.2.dp, Color.White.copy(alpha = 0.28f), dialogShape)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Quick Contact Information Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(GlassPalette.AccentAmber.copy(alpha = 0.24f))
                        .border(1.2.dp, GlassPalette.AccentGold.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (photoBitmap != null) {
                        Image(
                            bitmap = photoBitmap!!.asImageBitmap(),
                            contentDescription = target.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = computeInitials(target.displayName),
                            color = GlassPalette.AccentGoldSoft,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.displayName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = target.phoneNumber,
                        color = GlassPalette.AccentGoldSoft,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    val summaryLine = buildString {
                        if (contact?.accountHint != null) {
                            append(contact.accountHint)
                            append(" • ")
                        }
                        if (matchingCalls.isNotEmpty()) {
                            append("${matchingCalls.size} call(s) • Last: ")
                            append(dateFormatter.format(Date(matchingCalls.first().dateMillis)))
                        } else {
                            append("No recent calls")
                        }
                    }
                    Text(
                        text = summaryLine,
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isBlocked || isStarred) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isStarred) {
                        LiquidGlassPill(text = "Favorite", accentColor = GlassPalette.AccentGold)
                    }
                    if (isBlocked) {
                        LiquidGlassPill(text = "Blocked Caller", accentColor = GlassPalette.AccentRed)
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Full Standard Dialer Context Menu Actions
            ContactMenuActionRow(
                title = "Call",
                subtitle = target.phoneNumber,
                accentColor = GlassPalette.AccentEmeraldDeep,
                onClick = {
                    onDismiss()
                    onCall(target.phoneNumber)
                }
            )

            ContactMenuActionRow(
                title = "Send Message (SMS)",
                subtitle = "Open messaging app for ${target.displayName}",
                accentColor = GlassPalette.AccentGold,
                onClick = {
                    onDismiss()
                    runCatching {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(target.phoneNumber)}"))
                        context.startActivity(intent)
                    }
                }
            )

            ContactMenuActionRow(
                title = "View Full Profile & Call Log",
                subtitle = "${matchingCalls.size} logged call(s)",
                accentColor = GlassPalette.AccentGoldSoft,
                onClick = {
                    onDismiss()
                    onOpenProfile()
                }
            )

            ContactMenuActionRow(
                title = if (contact != null) "Edit Contact / Photo" else "Add to Contacts",
                subtitle = if (contact != null) "Rename, update number or set photo" else "Save this number to phonebook",
                accentColor = GlassPalette.AccentGold,
                onClick = {
                    onDismiss()
                    onOpenEdit()
                }
            )

            ContactMenuActionRow(
                title = "Edit Number Before Call",
                subtitle = "Load into Keypad to adjust digits or prefix",
                accentColor = Color.White,
                onClick = {
                    onDismiss()
                    onEditBeforeCall(target.phoneNumber)
                }
            )

            ContactMenuActionRow(
                title = "Copy Number",
                subtitle = target.phoneNumber,
                accentColor = Color.White,
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Phone Number", target.phoneNumber))
                    Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            )

            ContactMenuActionRow(
                title = "Share Contact",
                subtitle = "Send name & number via apps",
                accentColor = Color.White,
                onClick = {
                    onDismiss()
                    runCatching {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${target.displayName}: ${target.phoneNumber}")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Contact"))
                    }
                }
            )

            if (contact != null) {
                ContactMenuActionRow(
                    title = if (isStarred) "Remove from Favorites" else "Add to Favorites",
                    subtitle = if (isStarred) "Currently starred in contacts" else "Mark as favorite contact",
                    accentColor = GlassPalette.AccentGold,
                    onClick = {
                        val next = !isStarred
                        isStarred = next
                        onToggleFavorite(contact.contactId, next)
                    }
                )
            }

            ContactMenuActionRow(
                title = if (isBlocked) "Unblock Caller" else "Block / Reject Calls",
                subtitle = if (isBlocked) "Allow calls from this number again" else "Auto-reject incoming calls via Call Screening",
                accentColor = if (isBlocked) GlassPalette.AccentEmerald else GlassPalette.AccentRed,
                onClick = {
                    onToggleBlock(target.phoneNumber)
                    onDismiss()
                }
            )

            if (contact != null) {
                ContactMenuActionRow(
                    title = if (confirmDelete) "Tap Again to Confirm Delete" else "Delete Contact",
                    subtitle = if (confirmDelete) "Permanently removes ${target.displayName}" else "Remove from phone contacts",
                    accentColor = GlassPalette.AccentRed,
                    onClick = {
                        if (!confirmDelete) {
                            confirmDelete = true
                        } else {
                            onDeleteContact(contact.contactId)
                        }
                    }
                )
            }

            LiquidGlassActionPill(
                text = "Close",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                accentColor = Color.White.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun ContactMenuActionRow(
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(15.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyGlowClick(
                pressScale = 0.96f,
                glowColor = accentColor,
                glowAlphaMax = 0.34f,
                shape = shape,
                onClick = onClick
            )
            .background(Color.White.copy(alpha = 0.08f), shape)
            .border(0.8.dp, accentColor.copy(alpha = 0.32f), shape)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.85f))
        )
    }
}
