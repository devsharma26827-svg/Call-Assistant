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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.callassistant.ai.ui.theme.CallTypeArrowGlyph
import com.callassistant.ai.ui.theme.FloatingMenuAnchor
import com.callassistant.ai.ui.theme.FloatingMenuItemData
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassActionPill
import com.callassistant.ai.ui.theme.LiquidGlassPill
import com.callassistant.ai.ui.theme.MoreDotsGlyph
import com.callassistant.ai.ui.theme.OneDialerAvatar
import com.callassistant.ai.ui.theme.OneDialerConfirmDialog
import com.callassistant.ai.ui.theme.OneDialerShapes
import com.callassistant.ai.ui.theme.OneUIBottomVignette
import com.callassistant.ai.ui.theme.OneUIFloatingMenuPopup
import com.callassistant.ai.ui.theme.OneUIGroupCard
import com.callassistant.ai.ui.theme.OneUIGroupItemData
import com.callassistant.ai.ui.theme.OneUIStatusBarScrim
import com.callassistant.ai.ui.theme.RoundIconButton
import com.callassistant.ai.ui.theme.SquircleCornerShape
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.callFrostSurface
import com.callassistant.ai.ui.theme.floatingMenuAnchor
import com.callassistant.ai.ui.theme.litSolidCallSurface
import com.callassistant.ai.ui.theme.onePalette
import com.callassistant.ai.ui.theme.smokeGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContactProfileTarget(
    val contact: PhoneContactEntry?,
    val phoneNumber: String,
    val displayTitle: String,
)

data class ContactEditorDraft(
    val existingContact: PhoneContactEntry?,
    val initialName: String,
    val initialPhone: String,
)

data class ContactActionTarget(
    val contact: PhoneContactEntry?,
    val displayName: String,
    val phoneNumber: String,
)

private data class ProfileCallTimelineRow(
    val key: String,
    val label: String,
    val type: CallHistoryType?,
    val dateMillis: Long,
    val durationSeconds: Long,
    val historyEntry: CallHistoryEntry?,
    val summaryNote: CallSummaryNote?,
)

/**
 * One Dialer Contact Details Screen (`ContactDetailsScreen`):
 * Round glass Back / Favourite / Edit / More buttons over a big 112dp avatar and 30sp name,
 * glass `DetailsActionTile` row (Call, Message, Keypad, Block), `OneUIGroupCard` for number & storage,
 * and `OneUIGroupCard` for call history + AI transcripts.
 */
@Composable
fun ContactProfileScreen(
    target: ContactProfileTarget,
    allHistory: List<CallHistoryEntry>,
    summaryNotes: List<CallSummaryNote> = emptyList(),
    isBlocked: Boolean = false,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onEditInKeypad: (String) -> Unit,
    onOpenEditor: (ContactEditorDraft) -> Unit,
    onOpenCallDetail: (CallDetailTarget) -> Unit = {},
    onToggleFavorite: (contactId: Long, nextStarred: Boolean) -> Unit = { _, _ -> },
    onToggleBlock: (String) -> Unit = {},
    onDeleteContact: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val palette = MaterialTheme.onePalette
    val contact = target.contact
    val targetDigits = remember(target.phoneNumber) {
        PhoneDataRepository.normalizeDigits(target.phoneNumber)
    }

    var isStarred by remember(contact?.contactId) { mutableStateOf(false) }
    LaunchedEffect(contact?.contactId) {
        if (contact != null) {
            isStarred = withContext(Dispatchers.IO) {
                PhoneDataRepository.isContactStarred(context, contact.contactId)
            }
        }
    }

    var moreOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val moreAnchor = remember { FloatingMenuAnchor() }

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
            ProfileCallTimelineRow(
                key = "log_${entry.id}",
                label = entry.type.label,
                type = entry.type,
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
                    type = null,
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.page),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 76.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Centered Big 112dp Avatar + 30sp Name + Action Tiles (ColorOS 17 ContactDetailsScreen)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                onOpenEditor(
                                    ContactEditorDraft(
                                        existingContact = contact,
                                        initialName = contact?.displayName ?: "",
                                        initialPhone = target.phoneNumber,
                                    )
                                )
                            },
                    ) {
                        OneDialerAvatar(
                            name = target.displayTitle,
                            photoBitmap = photoBitmap,
                            size = 112.dp,
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = target.displayTitle,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(26.dp))

                    // ColorOS 17 DetailsActionTiles row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DetailsActionTile(
                            label = "Call",
                            modifier = Modifier.weight(1f),
                            onClick = { onCall(target.phoneNumber) },
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_call_answer),
                                contentDescription = "Call",
                                modifier = Modifier.size(22.dp),
                                colorFilter = ColorFilter.tint(palette.textPrimary),
                            )
                        }
                        DetailsActionTile(
                            label = "Message",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(target.phoneNumber)}"))
                                    )
                                }
                            },
                        ) {
                            Canvas(modifier = Modifier.size(22.dp)) {
                                val c = palette.textPrimary
                                val sw = 1.9.dp.toPx()
                                drawRoundRect(c, Offset(size.width * 0.10f, size.height * 0.18f), androidx.compose.ui.geometry.Size(size.width * 0.80f, size.height * 0.56f), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx()), style = Stroke(sw))
                                drawLine(c, Offset(size.width * 0.28f, size.height * 0.40f), Offset(size.width * 0.72f, size.height * 0.40f), strokeWidth = sw, cap = StrokeCap.Round)
                                drawLine(c, Offset(size.width * 0.28f, size.height * 0.54f), Offset(size.width * 0.56f, size.height * 0.54f), strokeWidth = sw, cap = StrokeCap.Round)
                            }
                        }
                        DetailsActionTile(
                            label = "Keypad",
                            modifier = Modifier.weight(1f),
                            onClick = { onEditInKeypad(target.phoneNumber) },
                        ) {
                            com.callassistant.ai.ui.theme.DialPadDotsGlyph(
                                color = palette.textPrimary,
                                size = 22.dp,
                            )
                        }
                    }
                }
            }

            // Phone Number & Contact Info Group Card
            item {
                val items = buildList {
                    add(
                        OneUIGroupItemData(
                            title = target.phoneNumber,
                            subtitle = contact?.accountHint?.let { "$it · Mobile" } ?: "Mobile",
                            onClick = { onCall(target.phoneNumber) },
                            trailing = {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val cm = context.getSystemService(ClipboardManager::class.java)
                                            cm?.setPrimaryClip(ClipData.newPlainText("Number", target.phoneNumber))
                                            Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Copy",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.accentText,
                                    )
                                }
                            },
                        )
                    )
                    if (isBlocked) {
                        add(
                            OneUIGroupItemData(
                                title = "Blocked",
                                subtitle = "Incoming calls from this number are rejected",
                                subtitleColor = palette.error,
                                value = "Unblock",
                                onClick = { onToggleBlock(target.phoneNumber) },
                            )
                        )
                    }
                }
                OneUIGroupCard(items = items)
            }

            // Recent Calls & AI Transcripts Group Card
            item {
                if (timelineRows.isEmpty()) {
                    OneUIGroupCard(
                        headerTitle = "Call history",
                        items = listOf(
                            OneUIGroupItemData(
                                title = "No recent calls",
                                subtitle = "Calls with this contact will appear here",
                            )
                        ),
                    )
                } else {
                    OneUIGroupCard(
                        headerTitle = "Call history (${timelineRows.size})",
                        items = timelineRows.map { row ->
                            val hasAudio = row.summaryNote?.recordingFilePath?.isNotBlank() == true
                            val arrowKind = when (row.type) {
                                CallHistoryType.OUTGOING -> 1
                                CallHistoryType.BLOCKED, CallHistoryType.REJECTED -> 3
                                else -> 0
                            }
                            val arrowColor = if (row.type == CallHistoryType.MISSED) palette.error else palette.textSecondary
                            OneUIGroupItemData(
                                title = row.label,
                                subtitle = buildString {
                                    append(dateFormatter.format(Date(row.dateMillis)))
                                    if (row.summaryNote?.conciseSummary?.isNotBlank() == true) {
                                        append(" · ")
                                        append(row.summaryNote.conciseSummary)
                                    }
                                },
                                leading = {
                                    CallTypeArrowGlyph(kind = arrowKind, color = arrowColor, size = 16.dp)
                                },
                                value = buildString {
                                    if (row.summaryNote != null) {
                                        append(if (hasAudio) "AI • Audio · " else "AI · ")
                                    }
                                    append(if (row.durationSeconds > 0) "${row.durationSeconds}s" else "—")
                                },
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
                                },
                            )
                        },
                    )
                }
            }
        }

        // Top Progressive Header Blur + Round Glass Buttons (Back | Star | Edit | More)
        OneUIStatusBarScrim(
            modifier = Modifier.align(Alignment.TopCenter),
            extraHeight = 82.dp,
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(onClick = onBack, contentDescription = "Back") {
                Image(
                    painter = painterResource(id = R.drawable.ic_back),
                    contentDescription = "Back",
                    modifier = Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(palette.textPrimary),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (contact != null) {
                    RoundIconButton(
                        onClick = {
                            val next = !isStarred
                            isStarred = next
                            onToggleFavorite(contact.contactId, next)
                        },
                        contentDescription = if (isStarred) "Remove favourite" else "Add favourite",
                    ) {
                        Canvas(modifier = Modifier.size(22.dp)) {
                            val starColor = if (isStarred) palette.yellow else palette.textPrimary
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val outer = size.minDimension * 0.44f
                            val inner = outer * 0.45f
                            val p = androidx.compose.ui.graphics.Path()
                            for (i in 0 until 10) {
                                val r = if (i % 2 == 0) outer else inner
                                val angle = Math.toRadians((i * 36 - 90).toDouble())
                                val x = (cx + r * kotlin.math.cos(angle)).toFloat()
                                val y = (cy + r * kotlin.math.sin(angle)).toFloat()
                                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                            }
                            p.close()
                            if (isStarred) {
                                drawPath(p, color = starColor)
                            } else {
                                drawPath(p, color = starColor, style = Stroke(width = 1.8.dp.toPx()))
                            }
                        }
                    }
                }

                RoundIconButton(
                    onClick = {
                        onOpenEditor(
                            ContactEditorDraft(
                                existingContact = contact,
                                initialName = contact?.displayName ?: "",
                                initialPhone = target.phoneNumber,
                            )
                        )
                    },
                    contentDescription = if (contact != null) "Edit" else "Save contact",
                ) {
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val c = palette.textPrimary
                        val sw = 1.9.dp.toPx()
                        drawLine(c, Offset(size.width * 0.20f, size.height * 0.80f), Offset(size.width * 0.78f, size.height * 0.22f), strokeWidth = sw, cap = StrokeCap.Round)
                        drawLine(c, Offset(size.width * 0.65f, size.height * 0.18f), Offset(size.width * 0.84f, size.height * 0.37f), strokeWidth = sw, cap = StrokeCap.Round)
                    }
                }

                RoundIconButton(
                    onClick = { moreOpen = true },
                    contentDescription = "More",
                    modifier = Modifier.floatingMenuAnchor(moreAnchor),
                ) {
                    MoreDotsGlyph(color = palette.textPrimary, size = 21.dp)
                }
            }
        }

        OneUIFloatingMenuPopup(
            expanded = moreOpen,
            anchor = moreAnchor,
            widthDp = 232f,
            items = buildList {
                add(
                    FloatingMenuItemData(
                        label = "Share",
                        onClick = {
                            runCatching {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "${target.displayTitle}: ${target.phoneNumber}")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Contact"))
                            }
                        },
                    )
                )
                add(
                    FloatingMenuItemData(
                        label = if (isBlocked) "Unblock contact" else "Block contact",
                        destructive = !isBlocked,
                        onClick = { onToggleBlock(target.phoneNumber) },
                    )
                )
                if (contact != null) {
                    add(
                        FloatingMenuItemData(
                            label = "Delete",
                            destructive = true,
                            onClick = { confirmDelete = true },
                        )
                    )
                }
            },
            onDismiss = { moreOpen = false },
        )

        if (confirmDelete && contact != null) {
            OneDialerConfirmDialog(
                title = "Delete ${target.displayTitle}?",
                message = "This contact will be permanently deleted.",
                confirmLabel = "Delete",
                destructive = true,
                onDismiss = { confirmDelete = false },
                onConfirm = {
                    confirmDelete = false
                    onDeleteContact(contact.contactId)
                },
            )
        }
    }
}

@Composable
private fun DetailsActionTile(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    Column(
        modifier = modifier
            .height(74.dp)
            .bouncyGlowClick(shape = OneDialerShapes.Inner, onClick = onClick)
            .callFrostSurface(OneDialerShapes.Inner),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary,
            maxLines = 1,
        )
    }
}

/**
 * One Dialer Contact Editor (`ContactEditorScreen` style):
 * Full-screen ColorOS 17 subpage with centered avatar picker, flat `OneUIGroupCard` fields,
 * and floating `Cancel | Save` glass pill (`OneUIFloatingCancelSavePill`) at the bottom!
 */
@Composable
fun ContactEditorDialog(
    draft: ContactEditorDraft,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, photoBytes: ByteArray?) -> Unit,
) {
    val context = LocalContext.current
    val palette = MaterialTheme.onePalette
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
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            selectedPhotoBytes = PhoneDataRepository.decodeAndCompressPhoto(context, uri)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.page),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 76.dp, bottom = 110.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Photo Avatar Picker
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(palette.card)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "Contact photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            OneDialerAvatar(
                                name = name.ifBlank { "+" },
                                size = 104.dp,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (previewBitmap != null) "Change photo" else "Add photo",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.accentText,
                        modifier = Modifier.clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    )
                }

                // ColorOS 17 Flat Group Card for Name & Number
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(OneDialerShapes.Card)
                        .background(palette.card, OneDialerShapes.Card),
                ) {
                    EditorFieldRow(
                        label = "Name",
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "Enter name",
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        thickness = 0.8.dp,
                        color = palette.divider,
                    )
                    EditorFieldRow(
                        label = "Phone",
                        value = phone,
                        onValueChange = { phone = it },
                        placeholder = "Enter phone number",
                    )
                }
            }

            OneUIStatusBarScrim(
                modifier = Modifier.align(Alignment.TopCenter),
                extraHeight = 82.dp,
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(onClick = onDismiss, contentDescription = "Back") {
                    Image(
                        painter = painterResource(id = R.drawable.ic_back),
                        contentDescription = "Back",
                        modifier = Modifier.size(22.dp),
                        colorFilter = ColorFilter.tint(palette.textPrimary),
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = if (draft.existingContact != null) "Edit contact" else "New contact",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = palette.textPrimary,
                )
            }

            OneUIBottomVignette(modifier = Modifier.align(Alignment.BottomCenter))

            // One Dialer Floating Cancel | Save Pill
            val canSave = name.isNotBlank() && phone.isNotBlank()
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .height(58.dp)
                    .callFrostSurface(OneDialerShapes.Round)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(44.dp)
                        .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(44.dp)
                        .bouncyGlowClick(
                            enabled = canSave,
                            glowColor = palette.green,
                            shape = OneDialerShapes.Round,
                            onClick = { onSave(name, phone, selectedPhotoBytes) },
                        )
                        .then(
                            if (canSave) {
                                Modifier.litSolidCallSurface(palette.green, OneDialerShapes.Round)
                            } else {
                                Modifier.background(palette.pill, OneDialerShapes.Round)
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Save",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canSave) Color.White else palette.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
) {
    val palette = MaterialTheme.onePalette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 15.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 17.sp,
                    color = palette.textTertiary,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Normal,
                ),
                cursorBrush = SolidColor(palette.green),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * One Dialer bottom-anchored Contact Quick Action Card (`CosCard` style).
 */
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
    onDeleteContact: (Long) -> Unit,
) {
    val context = LocalContext.current
    val palette = MaterialTheme.onePalette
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

    val dialogShape = SquircleCornerShape(30.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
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
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .smokeGlassSurface(shape = dialogShape, modal = true)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OneDialerAvatar(
                        name = target.displayName,
                        photoBitmap = photoBitmap,
                        size = 50.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.displayName,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = target.phoneNumber,
                            color = palette.textSecondary,
                            fontSize = 14.sp,
                        )
                    }
                    if (isBlocked) {
                        LiquidGlassPill(text = "Blocked", accentColor = palette.error)
                    }
                }

                OneUIGroupCard(
                    items = buildList {
                        add(
                            OneUIGroupItemData(
                                title = "Call",
                                value = target.phoneNumber,
                                onClick = {
                                    onDismiss()
                                    onCall(target.phoneNumber)
                                },
                            )
                        )
                        add(
                            OneUIGroupItemData(
                                title = "Send message",
                                onClick = {
                                    onDismiss()
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(target.phoneNumber)}"))
                                        )
                                    }
                                },
                            )
                        )
                        add(
                            OneUIGroupItemData(
                                title = "View details",
                                value = if (matchingCalls.isNotEmpty()) "${matchingCalls.size}" else null,
                                onClick = {
                                    onDismiss()
                                    onOpenProfile()
                                },
                            )
                        )
                        add(
                            OneUIGroupItemData(
                                title = if (contact != null) "Edit contact" else "Add to contacts",
                                onClick = {
                                    onDismiss()
                                    onOpenEdit()
                                },
                            )
                        )
                        add(
                            OneUIGroupItemData(
                                title = "Edit number before call",
                                onClick = {
                                    onDismiss()
                                    onEditBeforeCall(target.phoneNumber)
                                },
                            )
                        )
                        add(
                            OneUIGroupItemData(
                                title = "Copy number",
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(ClipData.newPlainText("Phone Number", target.phoneNumber))
                                    Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                },
                            )
                        )
                        if (contact != null) {
                            add(
                                OneUIGroupItemData(
                                    title = if (isStarred) "Remove from favourites" else "Add to favourites",
                                    onClick = {
                                        val next = !isStarred
                                        isStarred = next
                                        onToggleFavorite(contact.contactId, next)
                                    },
                                )
                            )
                        }
                        add(
                            OneUIGroupItemData(
                                title = if (isBlocked) "Unblock" else "Block",
                                subtitleColor = if (isBlocked) palette.green else palette.error,
                                onClick = {
                                    onToggleBlock(target.phoneNumber)
                                    onDismiss()
                                },
                            )
                        )
                        if (contact != null) {
                            add(
                                OneUIGroupItemData(
                                    title = if (confirmDelete) "Tap again to confirm delete" else "Delete contact",
                                    onClick = {
                                        if (!confirmDelete) {
                                            confirmDelete = true
                                        } else {
                                            onDeleteContact(contact.contactId)
                                        }
                                    },
                                )
                            )
                        }
                    },
                )

                LiquidGlassActionPill(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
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
