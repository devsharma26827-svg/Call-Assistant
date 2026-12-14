package com.callassistant.ai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import com.callassistant.ai.R
import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallHistoryType
import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.data.model.PhoneContactEntry
import com.callassistant.ai.data.repository.CallSummaryRepository
import com.callassistant.ai.data.repository.PhoneDataRepository
import com.callassistant.ai.ui.theme.CallTypeArrowGlyph
import com.callassistant.ai.ui.theme.DialPadDotsGlyph
import com.callassistant.ai.ui.theme.FloatingMenuAnchor
import com.callassistant.ai.ui.theme.FloatingMenuItemData
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassActionPill
import com.callassistant.ai.ui.theme.LiquidGlassCard
import com.callassistant.ai.ui.theme.MoreDotsGlyph
import com.callassistant.ai.ui.theme.OneDialerAvatar
import com.callassistant.ai.ui.theme.OneDialerFilterTabs
import com.callassistant.ai.ui.theme.OneDialerSearchOverlay
import com.callassistant.ai.ui.theme.OneDialerSelectMark
import com.callassistant.ai.ui.theme.OneDialerShapes
import com.callassistant.ai.ui.theme.OneDialerSwipeActionRow
import com.callassistant.ai.ui.theme.OneDialerUiPrefs
import com.callassistant.ai.ui.theme.OneUIFloatingMenuPopup
import com.callassistant.ai.ui.theme.OneUIStatusBarScrim
import com.callassistant.ai.ui.theme.RoundIconButton
import com.callassistant.ai.ui.theme.SearchMagnifierGlyph
import com.callassistant.ai.ui.theme.SquircleCornerShape
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.bouncyGlowCombinedClick
import com.callassistant.ai.ui.theme.callFrostSurface
import com.callassistant.ai.ui.theme.floatingMenuAnchor
import com.callassistant.ai.ui.theme.litSolidCallSurface
import com.callassistant.ai.ui.theme.onePalette
import com.callassistant.ai.ui.theme.rubberBandPull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class CallGroupRowModel(
    val id: Long,
    val latest: CallHistoryEntry,
    val count: Int,
    val allEntries: List<CallHistoryEntry>,
    val matchedNote: CallSummaryNote?,
)

private fun buildCallGroups(
    history: List<CallHistoryEntry>,
    summaryNotes: List<CallSummaryNote>,
    missedOnly: Boolean,
    groupByContact: Boolean,
): List<CallGroupRowModel> {
    val filtered = if (missedOnly) {
        history.filter { it.type == CallHistoryType.MISSED }
    } else {
        history
    }
    if (filtered.isEmpty()) return emptyList()

    val cal = Calendar.getInstance()
    fun dayKey(millis: Long): Int {
        cal.timeInMillis = millis
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    fun callerKey(e: CallHistoryEntry): String {
        val norm = PhoneDataRepository.normalizeDigits(e.number)
        return norm.ifEmpty { e.number }
    }

    val groups = mutableListOf<MutableList<CallHistoryEntry>>()
    if (groupByContact) {
        val byDayAndCaller = LinkedHashMap<String, MutableList<CallHistoryEntry>>()
        for (entry in filtered) {
            val k = "${dayKey(entry.dateMillis)}_${callerKey(entry)}"
            val bucket = byDayAndCaller.getOrPut(k) { mutableListOf() }
            bucket.add(entry)
        }
        groups.addAll(byDayAndCaller.values)
    } else {
        for (entry in filtered) {
            val prev = groups.lastOrNull()?.lastOrNull()
            if (prev != null &&
                dayKey(prev.dateMillis) == dayKey(entry.dateMillis) &&
                callerKey(prev) == callerKey(entry) &&
                prev.type == entry.type
            ) {
                groups.last().add(entry)
            } else {
                groups.add(mutableListOf(entry))
            }
        }
    }

    return groups.map { list ->
        val latest = list.first()
        val note = CallSummaryRepository.findMatchingNote(
            phoneNumber = latest.number,
            callStartMillis = latest.dateMillis,
            durationSeconds = latest.durationSeconds,
            notes = summaryNotes,
        )
        CallGroupRowModel(
            id = latest.id,
            latest = latest,
            count = list.size,
            allEntries = list,
            matchedNote = note,
        )
    }
}

/**
 * One Dialer Calls Tab (`RecentsScreen`):
 * Shifting big "Calls" title, morphing glass header (`All | Missed` <-> `Cancel`, `Search` + `⋮` <-> `Select all`),
 * grouped call rows with ColorOS 17 avatars, swipe-to-call/SMS, and multi-select mode.
 */
@Composable
fun RecentsTabContent(
    history: List<CallHistoryEntry>,
    contacts: List<PhoneContactEntry> = emptyList(),
    summaryNotes: List<CallSummaryNote> = emptyList(),
    hasCallLogPermission: Boolean,
    dialDigits: String = "",
    keypadOpen: Boolean = false,
    selectedCallIds: Set<Long>? = null,
    onUpdateSelectedIds: (Set<Long>?) -> Unit = {},
    onCollapseKeypad: () -> Unit = {},
    onPasteToKeypad: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRequestPermissions: () -> Unit,
    onCallNumber: (String) -> Unit,
    onOpenCallDetail: (CallHistoryEntry, CallSummaryNote?) -> Unit = { _, _ -> },
    onOpenProfile: (CallHistoryEntry) -> Unit,
    onLongPressEntry: (CallHistoryEntry) -> Unit = {},
) {
    val context = LocalContext.current
    val palette = MaterialTheme.onePalette
    val haptic = LocalHapticFeedback.current

    var missedOnly by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    val menuAnchor = remember { FloatingMenuAnchor() }
    val listState = rememberLazyListState()

    val selecting = selectedCallIds != null
    val typing = dialDigits.isNotEmpty()

    val groups = remember(history, summaryNotes, missedOnly, OneDialerUiPrefs.groupByContact) {
        buildCallGroups(
            history = history,
            summaryNotes = summaryNotes,
            missedOnly = missedOnly,
            groupByContact = OneDialerUiPrefs.groupByContact,
        )
    }

    // Collapse keypad sheet when user drags the Calls list
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && keypadOpen) {
                onCollapseKeypad()
            }
        }
    }

    // ColorOS 17 TitleCollapse progress (0..1)
    val collapseProgress by remember {
        derivedStateOf {
            val idx = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset.toFloat()
            val scrolled = if (idx == 0) offset else 300f
            val x = ((scrolled - 20f) / 190f).coerceIn(0f, 1f)
            1f - (1f - x) * (1f - x)
        }
    }

    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
    val todayKey = remember { dateFormatter.format(Date()) }

    val contentAlpha by animateFloatAsState(
        targetValue = if (typing) 0f else 1f,
        animationSpec = tween(220),
        label = "recents_typing_fade",
    )

    BackHandler(enabled = selecting || searchOpen) {
        when {
            searchOpen -> {
                searchOpen = false
                searchQuery = ""
            }
            selecting -> onUpdateSelectedIds(null)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(contentAlpha)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!hasCallLogPermission) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(horizontal = 32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Allow Call History Access",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Grant Call Log permission so your real phone call history appears here immediately.",
                            fontSize = 14.sp,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        LiquidGlassActionPill(
                            text = "Set",
                            onClick = onRequestPermissions,
                            accentColor = palette.green,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                        contentPadding = PaddingValues(
                            top = 60.dp,
                            bottom = if (keypadOpen) 420.dp else 124.dp,
                        ),
                    ) {
                        item(key = "calls_big_title_spacer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                            )
                        }

                        if (groups.isEmpty()) {
                            item(key = "calls_empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 32.dp, vertical = 60.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = if (missedOnly) "No missed calls" else "No recent calls",
                                        fontSize = 16.sp,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = groups,
                                key = { _, g -> g.id },
                                contentType = { _, _ -> "call_group_row" },
                            ) { index, group ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 80.dp),
                                        thickness = 0.8.dp,
                                        color = palette.divider,
                                    )
                                }
                                val entry = group.latest
                                val dateStr = dateFormatter.format(Date(entry.dateMillis))
                                val whenLabel = if (dateStr == todayKey) {
                                    timeFormatter.format(Date(entry.dateMillis))
                                } else {
                                    dateStr
                                }
                                val isRowSelected = selectedCallIds?.let { sel ->
                                    group.allEntries.any { it.id in sel }
                                } ?: false

                                OneDialerSwipeActionRow(
                                    enabled = OneDialerUiPrefs.swipeToCall && !selecting && entry.number.isNotBlank(),
                                    onCall = { onCallNumber(entry.number) },
                                    onMessage = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(entry.number)}"))
                                            )
                                        }
                                    },
                                ) {
                                    OneDialerCallRow(
                                        group = group,
                                        whenLabel = whenLabel,
                                        selecting = selecting,
                                        selected = isRowSelected,
                                        onTap = {
                                            if (selecting) {
                                                val current = selectedCallIds!!.toMutableSet()
                                                val ids = group.allEntries.map { it.id }
                                                if (ids.any { it in current }) {
                                                    current.removeAll(ids.toSet())
                                                } else {
                                                    current.addAll(ids)
                                                }
                                                onUpdateSelectedIds(current)
                                            } else {
                                                onOpenCallDetail(entry, group.matchedNote)
                                            }
                                        },
                                        onInfo = { onOpenProfile(entry) },
                                        onCall = if (OneDialerUiPrefs.rowCallButton) {
                                            { onCallNumber(entry.number) }
                                        } else {
                                            null
                                        },
                                        onLongPress = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (!selecting) {
                                                onUpdateSelectedIds(group.allEntries.map { it.id }.toSet())
                                            } else {
                                                onLongPressEntry(entry)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Shifting Big Title ("Calls" -> docks in header on scroll)
                if (!typing && hasCallLogPermission) {
                    val selectedRowCount = if (selecting) {
                        groups.count { g -> g.allEntries.any { it.id in (selectedCallIds ?: emptySet()) } }
                    } else {
                        0
                    }
                    val titleText = if (selecting) {
                        if (selectedRowCount == 0) "Select items" else "$selectedRowCount selected"
                    } else {
                        "Calls"
                    }
                    ShiftingBigTitle(
                        text = titleText,
                        collapseProgress = collapseProgress,
                        hidden = selecting,
                    )
                }

                // Top Progressive Scrim + Morphing Calls Header
                OneUIStatusBarScrim(
                    modifier = Modifier.align(Alignment.TopCenter),
                    extraHeight = (88 + (1f - collapseProgress) * 26).dp,
                )

                if (!typing) {
                    val allRowIds = remember(groups) { groups.flatMap { g -> g.allEntries.map { it.id } }.toSet() }
                    val allSelected = selecting && allRowIds.isNotEmpty() && selectedCallIds?.containsAll(allRowIds) == true
                    val selectedRowCount = if (selecting) {
                        groups.count { g -> g.allEntries.any { it.id in (selectedCallIds ?: emptySet()) } }
                    } else {
                        0
                    }

                    CallsHeaderControls(
                        selecting = selecting,
                        selectionTitle = if (selectedRowCount == 0) "Select items" else "$selectedRowCount selected",
                        collapseProgress = collapseProgress,
                        missedOnly = missedOnly,
                        allSelected = allSelected,
                        onFilterChange = { missedOnly = it == 1 },
                        onSearch = { searchOpen = true },
                        onOpenMenu = { menuOpen = true },
                        onCancelSelection = { onUpdateSelectedIds(null) },
                        onToggleSelectAll = {
                            onUpdateSelectedIds(if (allSelected) emptySet() else allRowIds)
                        },
                        menuAnchor = menuAnchor,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 8.dp),
                    )
                }
            }
        }

        // Anchored Floating Menu (⋮)
        OneUIFloatingMenuPopup(
            expanded = menuOpen,
            anchor = menuAnchor,
            widthDp = 248f,
            items = listOf(
                FloatingMenuItemData(
                    label = "Paste",
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        val digits = clip.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                        if (digits.length >= 3) {
                            onPasteToKeypad(digits)
                        } else {
                            Toast.makeText(context, "No phone number in clipboard", Toast.LENGTH_SHORT).show()
                        }
                    },
                ),
                FloatingMenuItemData(
                    label = if (OneDialerUiPrefs.groupByContact) "Don't group by contact" else "Group by contact",
                    selected = OneDialerUiPrefs.groupByContact,
                    onClick = { OneDialerUiPrefs.updateGroupByContact(!OneDialerUiPrefs.groupByContact) },
                ),
                FloatingMenuItemData(
                    label = "Select",
                    onClick = { onUpdateSelectedIds(emptySet()) },
                ),
                FloatingMenuItemData(
                    label = "Settings",
                    onClick = onOpenSettings,
                ),
            ),
            onDismiss = { menuOpen = false },
        )

        // Full-Screen Glass Search Overlay
        val searchResultsHistory = remember(history, searchQuery) {
            if (searchQuery.isBlank()) emptyList()
            else PhoneDataRepository.filterCallHistory(history, searchQuery, missedOnly = false).take(20)
        }
        val searchResultsContacts = remember(contacts, searchQuery) {
            if (searchQuery.isBlank()) emptyList()
            else PhoneDataRepository.filterContacts(contacts, searchQuery).take(20)
        }

        OneDialerSearchOverlay(
            visible = searchOpen,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            hint = "Search calls & contacts",
            onDismiss = {
                searchOpen = false
                searchQuery = ""
            },
        ) {
            if (searchQuery.isBlank()) {
                item {
                    Text(
                        text = "Type a name or number to search",
                        fontSize = 14.sp,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    )
                }
            } else {
                if (searchResultsContacts.isNotEmpty()) {
                    item {
                        Text(
                            text = "Contacts",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    items(searchResultsContacts, key = { "sc_${it.id}_${it.phoneNumber}" }) { c ->
                        OneDialerContactListRow(
                            contact = c,
                            selecting = false,
                            selected = false,
                            showDivider = true,
                            subtitle = c.phoneNumber,
                            onTap = {
                                searchOpen = false
                                searchQuery = ""
                                onCallNumber(c.phoneNumber)
                            },
                            onLongPress = {},
                        )
                    }
                }
                if (searchResultsHistory.isNotEmpty()) {
                    item {
                        Text(
                            text = "Call history",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    items(searchResultsHistory, key = { "sh_${it.id}" }) { entry ->
                        val note = CallSummaryRepository.findMatchingNote(
                            phoneNumber = entry.number,
                            callStartMillis = entry.dateMillis,
                            durationSeconds = entry.durationSeconds,
                            notes = summaryNotes,
                        )
                        val group = CallGroupRowModel(entry.id, entry, 1, listOf(entry), note)
                        OneDialerCallRow(
                            group = group,
                            whenLabel = dateFormatter.format(Date(entry.dateMillis)),
                            selecting = false,
                            selected = false,
                            onTap = {
                                searchOpen = false
                                searchQuery = ""
                                onOpenCallDetail(entry, note)
                            },
                            onInfo = {
                                searchOpen = false
                                onOpenProfile(entry)
                            },
                            onCall = null,
                            onLongPress = {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShiftingBigTitle(
    text: String,
    collapseProgress: Float,
    hidden: Boolean,
) {
    val palette = MaterialTheme.onePalette
    val p = collapseProgress.coerceIn(0f, 1f)
    val scale = 1f + (0.766f - 1f) * p
    val alpha = if (hidden) (1f - p * 2f).coerceIn(0f, 1f) else 1f
    if (alpha <= 0.01f) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 62.dp)
            .graphicsLayer {
                translationY = -44.dp.toPx() * p
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                this.alpha = alpha
            }
    ) {
        Text(
            text = text,
            fontSize = 37.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            color = palette.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun CallsHeaderControls(
    selecting: Boolean,
    selectionTitle: String,
    collapseProgress: Float,
    missedOnly: Boolean,
    allSelected: Boolean,
    onFilterChange: (Int) -> Unit,
    onSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    onCancelSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    menuAnchor: FloatingMenuAnchor,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette
    val selProgress by animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "calls_header_morph",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
    ) {
        // Centered "N selected" in selection mode
        if (selProgress > 0.25f) {
            val shown = ((selProgress - 0.25f) / 0.75f).coerceIn(0f, 1f) * (collapseProgress.coerceIn(0.35f, 1f))
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = selectionTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = palette.textPrimary.copy(alpha = shown),
                    maxLines = 1,
                )
            }
        }

        // Normal <-> Selecting morphing row
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (!selecting) {
                Spacer(modifier = Modifier.width(48.dp))
                OneDialerFilterTabs(
                    labels = listOf("All", "Missed"),
                    selectedIndex = if (missedOnly) 1 else 0,
                    onSelect = onFilterChange,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIconButton(onClick = onSearch, contentDescription = "Search") {
                        SearchMagnifierGlyph(color = palette.textPrimary, size = 21.dp)
                    }
                    RoundIconButton(
                        onClick = onOpenMenu,
                        contentDescription = "More options",
                        modifier = Modifier.floatingMenuAnchor(menuAnchor),
                    ) {
                        MoreDotsGlyph(color = palette.textPrimary, size = 21.dp)
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onCancelSelection)
                        .callFrostSurface(OneDialerShapes.Round)
                        .padding(horizontal = 18.dp),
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
                        .height(48.dp)
                        .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onToggleSelectAll)
                        .callFrostSurface(OneDialerShapes.Round)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (allSelected) "Deselect all" else "Select all",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OneDialerCallRow(
    group: CallGroupRowModel,
    whenLabel: String,
    selecting: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    onInfo: () -> Unit,
    onCall: (() -> Unit)?,
    onLongPress: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val context = LocalContext.current
    val entry = group.latest
    val name = entry.cachedName?.takeIf { it.isNotBlank() } ?: entry.number
    val isPrivate = entry.number.equals("Unknown", ignoreCase = true) || entry.number.isBlank()
    val isMissed = entry.type == CallHistoryType.MISSED

    val arrowKind = when (entry.type) {
        CallHistoryType.OUTGOING -> 1
        CallHistoryType.BLOCKED, CallHistoryType.REJECTED -> 3
        else -> 0
    }
    val arrowColor = if (isMissed) palette.error else palette.textSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) palette.card else Color.Transparent)
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .padding(start = 20.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneDialerAvatar(
            name = name,
            isPrivate = isPrivate,
            size = 46.dp,
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (group.count > 1) "$name (${group.count})" else name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.2).sp,
                    color = if (isMissed) palette.error else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (group.matchedNote != null) {
                    val hasAudio = group.matchedNote.recordingFilePath.isNotBlank()
                    Box(
                        modifier = Modifier
                            .clip(OneDialerShapes.Round)
                            .background(palette.green.copy(alpha = 0.20f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (hasAudio) "AI • Audio" else "AI",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.green,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                CallTypeArrowGlyph(kind = arrowKind, color = arrowColor, size = 14.dp)
                Spacer(modifier = Modifier.width(6.dp))
                val subText = when {
                    entry.cachedName == null || OneDialerUiPrefs.hideContactNumbers -> entry.type.label
                    else -> entry.number
                }
                Text(
                    text = subText,
                    fontSize = 14.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val summarySnippet = group.matchedNote?.conciseSummary?.takeIf { it.isNotBlank() }
            if (summarySnippet != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summarySnippet,
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = whenLabel,
            fontSize = 13.5.sp,
            color = palette.textSecondary,
            maxLines = 1,
        )

        if (!selecting) {
            if (onCall != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .bouncyGlowClick(
                            pressScale = 0.86f,
                            maxPull = 6.dp,
                            glowColor = palette.green,
                            shape = CircleShape,
                            onClick = { onCall() },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_call_answer),
                        contentDescription = "Call",
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(palette.green),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .bouncyGlowClick(
                        pressScale = 0.86f,
                        maxPull = 6.dp,
                        shape = CircleShape,
                        onClick = { onInfo() },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_info),
                    contentDescription = "Details",
                    modifier = Modifier.size(21.dp),
                    colorFilter = ColorFilter.tint(palette.textSecondary),
                )
            }
        } else {
            OneDialerSelectMark(
                selecting = true,
                selected = selected,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}

/**
 * One Dialer Frosted Keypad Sheet (`KeypadScreen`):
 * Overlaid on the Calls tab above the floating nav bar!
 * - Empty digits: area above the sheet is transparent & pass-through so Calls takes taps.
 * - Typed digits: top 112dp number band + T9 contact/recent matches (matched chars highlighted in CallGreen)
 *   + New Contact / Add to existing / Send SMS rows.
 * - Sheet rises on ColorOS spring with bottom-anchored swell, drops on handle tap/drag, hide key, or Back.
 */
@Composable
fun OneDialerKeypadSheet(
    open: Boolean,
    dialDigits: String,
    contacts: List<PhoneContactEntry>,
    history: List<CallHistoryEntry>,
    backdropLayer: GraphicsLayer? = null,
    onDigitClick: (Char) -> Unit,
    onSelectSuggestion: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onCallClick: (String) -> Unit,
    onSaveNewContact: (String) -> Unit,
    onHideKeypad: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val typing = dialDigits.isNotEmpty()

    BackHandler(enabled = open) {
        onHideKeypad()
    }

    val exactContact = remember(contacts, dialDigits) {
        if (dialDigits.isBlank()) null else PhoneDataRepository.findContactByNumber(contacts, dialDigits)
    }

    val t9Matches = remember(contacts, dialDigits) {
        if (dialDigits.isEmpty()) emptyList()
        else if (dialDigits.length == 1) {
            contacts.filter {
                it.normalizedDigits.startsWith(dialDigits) ||
                    PhoneDataRepository.nameToT9Digits(it.displayName).startsWith(dialDigits)
            }.take(12)
        } else {
            PhoneDataRepository.searchKeypadMatches(contacts, dialDigits, maxResults = 20)
        }
    }

    val recentMatches = remember(history, contacts, dialDigits) {
        if (dialDigits.isEmpty()) emptyList()
        else {
            val d = dialDigits.filter { it.isDigit() }
            if (d.isEmpty()) emptyList()
            else {
                val seen = HashSet<String>()
                history.filter { entry ->
                    val norm = PhoneDataRepository.normalizeDigits(entry.number)
                    entry.number.isNotBlank() &&
                        !entry.number.equals("Unknown", ignoreCase = true) &&
                        PhoneDataRepository.findContactByNumber(contacts, entry.number) == null &&
                        (entry.number.contains(d) || norm.contains(d)) &&
                        seen.add(norm.ifEmpty { entry.number })
                }.take(8)
            }
        }
    }

    val slideProgress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = if (open) {
            spring(dampingRatio = 0.77f, stiffness = 370f)
        } else {
            tween(durationMillis = 240, easing = FastOutSlowInEasing)
        },
        label = "keypad_sheet_slide",
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxH = maxHeight
        val clearance = 78.dp
        val keyHeight = ((maxH - clearance) * 0.078f).coerceIn(46.dp, 58.dp)
        val sheetCorner = keyHeight / 2f + 26.dp
        val sheetShape = SquircleCornerShape(topStart = sheetCorner, topEnd = sheetCorner, bottomEnd = 0.dp, bottomStart = 0.dp)
        val t9BackdropLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            rememberGraphicsLayer()
        } else {
            null
        }

        // When typing, top number display + T9 results occupy the space above the sheet
        AnimatedVisibility(
            visible = typing,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (t9BackdropLayer != null && open) {
                            t9BackdropLayer.record {
                                drawRect(color = palette.page)
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(t9BackdropLayer)
                        } else {
                            drawContent()
                        }
                    }
                    .statusBarsPadding()
            ) {
                // Top 112dp Typed Number Band (replaces Calls header while typing)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = dialDigits,
                        fontSize = when {
                            dialDigits.length > 16 -> 24.sp
                            dialDigits.length > 12 -> 30.sp
                            dialDigits.length > 9 -> 34.sp
                            else -> 40.sp
                        },
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.5.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    if (exactContact != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = exactContact.displayName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.green,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // T9 Results + Save/SMS Rows
                val resultsScroll = rememberLazyListState()
                LaunchedEffect(resultsScroll) {
                    snapshotFlow { resultsScroll.isScrollInProgress }.collect { scrolling ->
                        if (scrolling && open) onHideKeypad()
                    }
                }

                val unsaved = t9Matches.isEmpty()
                LazyColumn(
                    state = resultsScroll,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = if (open) (keyHeight * 5 + 146.dp) else 104.dp,
                    ),
                ) {
                    if (unsaved) {
                        item(key = "t9_new_contact") {
                            KeypadSaveActionRow(
                                label = "New contact",
                                onClick = { onSaveNewContact(dialDigits) },
                            ) {
                                Canvas(modifier = Modifier.size(22.dp)) {
                                    val c = palette.textPrimary
                                    val sw = 1.9.dp.toPx()
                                    drawCircle(c, radius = 4.5.dp.toPx(), center = Offset(size.width * 0.44f, size.height * 0.34f), style = Stroke(sw))
                                    drawArc(c, 190f, 160f, false, topLeft = Offset(size.width * 0.14f, size.height * 0.54f), size = androidx.compose.ui.geometry.Size(size.width * 0.60f, size.height * 0.42f), style = Stroke(sw, cap = StrokeCap.Round))
                                    drawLine(c, Offset(size.width * 0.78f, size.height * 0.36f), Offset(size.width * 0.96f, size.height * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width * 0.87f, size.height * 0.27f), Offset(size.width * 0.87f, size.height * 0.45f), strokeWidth = sw, cap = StrokeCap.Round)
                                }
                            }
                        }
                        item(key = "t9_send_sms") {
                            KeypadSaveActionRow(
                                label = "Send message",
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(dialDigits)}"))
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
                        }
                    }

                    itemsIndexed(t9Matches, key = { _, c -> "t9c_${c.id}_${c.phoneNumber}" }) { i, contact ->
                        if (i > 0 || unsaved) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 76.dp),
                                thickness = 0.8.dp,
                                color = palette.divider,
                            )
                        }
                        T9ContactMatchRow(
                            contact = contact,
                            query = dialDigits,
                            onTap = { onSelectSuggestion(contact.phoneNumber) },
                            onCall = { onCallClick(contact.phoneNumber) },
                        )
                    }

                    if (recentMatches.isNotEmpty()) {
                        item(key = "t9_recents_hdr") {
                            Text(
                                text = "Call logs",
                                fontSize = 14.sp,
                                color = palette.textSecondary,
                                modifier = Modifier.padding(start = 76.dp, top = 16.dp, bottom = 4.dp),
                            )
                        }
                        itemsIndexed(recentMatches, key = { _, r -> "t9r_${r.id}" }) { i, entry ->
                            if (i > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 76.dp),
                                    thickness = 0.8.dp,
                                    color = palette.divider,
                                )
                            }
                            T9RecentMatchRow(
                                entry = entry,
                                query = dialDigits,
                                onTap = { onSelectSuggestion(entry.number) },
                                onCall = { onCallClick(entry.number) },
                            )
                        }
                    }
                }
            }
        }

        // Frosted Keypad Bottom Sheet (slides out of bottom, clears floating nav bar)
        if (slideProgress > 0.01f || open) {
            val activeBackdrop = if (typing) t9BackdropLayer else backdropLayer
            val hasLiveBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                activeBackdrop != null &&
                OneDialerUiPrefs.isFullEffects
            val sheetBackdropBrush = if (palette.isLight) {
                Brush.verticalGradient(
                    0.00f to palette.page.copy(alpha = if (hasLiveBlur) 0.84f else 0.93f),
                    1.00f to palette.page.copy(alpha = 0.98f),
                )
            } else {
                val topAlpha = if (!OneDialerUiPrefs.isFullEffects) 1f else if (hasLiveBlur) 0.56f else 0.90f
                val midAlpha = if (!OneDialerUiPrefs.isFullEffects) 1f else if (hasLiveBlur) 0.76f else 0.95f
                val botAlpha = if (!OneDialerUiPrefs.isFullEffects) 1f else if (hasLiveBlur) 0.90f else 0.98f
                Brush.verticalGradient(
                    0.00f to Color(0xFF050507).copy(alpha = topAlpha),
                    0.34f to Color(0xFF020203).copy(alpha = midAlpha),
                    0.76f to Color.Black.copy(alpha = botAlpha),
                    1.00f to Color.Black.copy(alpha = if (!OneDialerUiPrefs.isFullEffects) 1f else 0.97f),
                )
            }

            val keys = remember {
                listOf(
                    listOf("1" to "VM", "2" to "ABC", "3" to "DEF"),
                    listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                    listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                    listOf("*" to ",", "0" to "+", "#" to ";"),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = slideProgress.coerceIn(0f, 1.05f)
                        val ty = (1f - p.coerceAtMost(1f)) * (size.height + 40f)
                        translationY = ty
                        // Subtle ColorOS 17 upward swell at the end of the spring
                        val swell = if (p > 1f) 1f + (p - 1f) * 0.45f else 1f
                        scaleY = swell
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    }
                    .clip(sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                // Live smooth blur of the underlying rows + rich frosted black backdrop
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .let { m ->
                            if (hasLiveBlur) {
                                m.blur(26.dp, BlurredEdgeTreatment.Rectangle)
                            } else {
                                m
                            }
                        }
                        .drawBehind {
                            val layer = activeBackdrop
                            if (hasLiveBlur && layer != null && layer.size.width > 0 && layer.size.height > 0) {
                                val p = slideProgress.coerceIn(0f, 1f)
                                val ty = (1f - p) * (size.height + 40f)
                                val sheetTopInParent = (layer.size.height - size.height) + ty
                                clipRect {
                                    translate(top = -sheetTopInParent) {
                                        drawLayer(layer)
                                    }
                                }
                            }
                        },
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(sheetBackdropBrush)
                        .drawBehind {
                            val topStroke = 0.9.dp.toPx()
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    0.06f to Color.Transparent,
                                    0.30f to (if (palette.isLight) Color(0x28000000) else Color.White.copy(alpha = 0.16f)),
                                    0.70f to (if (palette.isLight) Color(0x28000000) else Color.White.copy(alpha = 0.16f)),
                                    0.94f to Color.Transparent,
                                ),
                                start = Offset(0f, topStroke),
                                end = Offset(size.width, topStroke),
                                strokeWidth = topStroke,
                            )
                        },
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    // Drag Handle (tap or drag down to hide keypad)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount > 14f) onHideKeypad()
                                }
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onHideKeypad,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(OneDialerShapes.Round)
                                .background(palette.textSecondary.copy(alpha = 0.5f))
                        )
                    }

                    // 4x3 Stadium Key Grid (28dp side margins, 10dp gap)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        keys.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { (digit, letters) ->
                                    KeypadDigitPill(
                                        digit = digit,
                                        letters = letters,
                                        height = keyHeight,
                                        modifier = Modifier.weight(1f),
                                        onDown = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDigitClick(digit[0])
                                        },
                                        onLongPress = when (digit) {
                                            "0" -> {
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onBackspace()
                                                    onDigitClick('+')
                                                }
                                            }
                                            "*" -> {
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onBackspace()
                                                    onDigitClick(',')
                                                }
                                            }
                                            "#" -> {
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onBackspace()
                                                    onDigitClick(';')
                                                }
                                            }
                                            else -> null
                                        },
                                    )
                                }
                            }
                        }

                        // Bottom Row: [Hide Keypad]  [Lit Green Call Pill]  [Backspace]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(keyHeight)
                                    .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onHideKeypad)
                                    .callFrostSurface(OneDialerShapes.Round),
                                contentAlignment = Alignment.Center,
                            ) {
                                DialPadDotsGlyph(color = palette.textPrimary, size = 26.dp)
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(keyHeight)
                                    .bouncyGlowClick(
                                        glowColor = palette.green,
                                        glowAlphaMax = 0.40f,
                                        shape = OneDialerShapes.Round,
                                        onClick = {
                                            if (dialDigits.isNotBlank()) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onCallClick(dialDigits)
                                            } else if (history.isNotEmpty()) {
                                                // Like One Dialer / Samsung: empty Call tap fills last dialled number
                                                val last = history.firstOrNull { !it.number.equals("Unknown", ignoreCase = true) }?.number
                                                if (!last.isNullOrBlank()) onSelectSuggestion(last)
                                            }
                                        },
                                    )
                                    .litSolidCallSurface(
                                        baseColor = palette.green,
                                        shape = OneDialerShapes.Round,
                                        enabled = true,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_call_answer),
                                    contentDescription = "Call",
                                    modifier = Modifier.size(28.dp),
                                    colorFilter = ColorFilter.tint(Color.White),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(keyHeight)
                                    .bouncyGlowCombinedClick(
                                        enabled = dialDigits.isNotEmpty(),
                                        shape = OneDialerShapes.Round,
                                        onClick = onBackspace,
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onClearAll()
                                        },
                                    )
                                    .callFrostSurface(OneDialerShapes.Round),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_backspace),
                                    contentDescription = "Delete",
                                    modifier = Modifier.size(24.dp),
                                    colorFilter = ColorFilter.tint(
                                        if (dialDigits.isNotEmpty()) palette.textPrimary else palette.textTertiary
                                    ),
                                )
                            }
                        }
                    }

                    // Clearance for the floating navigation bar below the keypad sheet
                    Spacer(modifier = Modifier.height(86.dp))
                }
            }
        }
    }
}

@Composable
private fun KeypadDigitPill(
    digit: String,
    letters: String,
    height: Dp,
    modifier: Modifier = Modifier,
    onDown: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val palette = MaterialTheme.onePalette
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxPullPx = with(density) { 10.dp.toPx() }
    val scaleAnim = remember { Animatable(1f) }
    val pullX = remember { Animatable(0f) }
    val pullY = remember { Animatable(0f) }
    val glowAnim = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .height(height)
            .pointerInput(digit, maxPullPx, onLongPress != null) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    onDown()
                    scope.launch {
                        scaleAnim.animateTo(0.91f, spring(dampingRatio = 0.68f, stiffness = 480f))
                    }
                    scope.launch {
                        glowAnim.animateTo(0.34f, tween(60))
                    }
                    var longPressTriggered = false
                    val longPressJob = if (onLongPress != null) {
                        scope.launch {
                            delay(viewConfiguration.longPressTimeoutMillis)
                            longPressTriggered = true
                            onLongPress()
                        }
                    } else {
                        null
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        val dx = change.position.x - startPos.x
                        val dy = change.position.y - startPos.y
                        val dist = hypot(dx, dy)
                        if (!longPressTriggered && dist > viewConfiguration.touchSlop) {
                            longPressJob?.cancel()
                        }
                        val rx = rubberBandPull(dx, maxPullPx)
                        val ry = rubberBandPull(dy, maxPullPx)
                        scope.launch {
                            pullX.snapTo(rx)
                            pullY.snapTo(ry)
                            if (maxPullPx > 0f) {
                                val stretch = ((dist / (maxPullPx * 3.5f)).coerceIn(0f, 1f)) * 0.06f
                                scaleAnim.snapTo((0.91f + stretch).coerceAtMost(1.02f))
                            }
                        }
                    }
                    longPressJob?.cancel()
                    scope.launch {
                        pullX.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 360f))
                    }
                    scope.launch {
                        pullY.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 360f))
                    }
                    scope.launch {
                        scaleAnim.animateTo(1f, spring(dampingRatio = 0.46f, stiffness = 340f))
                    }
                    scope.launch {
                        glowAnim.animateTo(0f, tween(220))
                    }
                }
            }
            .graphicsLayer {
                translationX = pullX.value
                translationY = pullY.value
                val s = scaleAnim.value
                scaleX = s
                scaleY = s
            }
            .clip(OneDialerShapes.Round)
            .callFrostSurface(OneDialerShapes.Round)
            .drawBehind {
                val a = glowAnim.value
                if (a > 0.01f && OneDialerUiPrefs.isFullEffects) {
                    drawRect(Color.White.copy(alpha = a * 0.45f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = digit,
                fontSize = if (digit == "*") 32.sp else 29.sp,
                lineHeight = 31.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
            )
            if (letters == "VM") {
                // Voicemail glyph (two small circles connected at bottom)
                Canvas(
                    modifier = Modifier
                        .offset(y = (-2).dp)
                        .size(16.dp, 10.dp),
                ) {
                    val c = palette.textSecondary
                    val sw = 1.4.dp.toPx()
                    val r = 3.2.dp.toPx()
                    val cy = size.height * 0.45f
                    drawCircle(c, radius = r, center = Offset(r + 1f, cy), style = Stroke(sw))
                    drawCircle(c, radius = r, center = Offset(size.width - r - 1f, cy), style = Stroke(sw))
                    drawLine(c, Offset(r + 1f, cy + r), Offset(size.width - r - 1f, cy + r), strokeWidth = sw)
                }
            } else if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    fontSize = 11.5.sp,
                    lineHeight = 13.sp,
                    color = palette.textSecondary,
                    modifier = Modifier.offset(y = (-2).dp),
                )
            }
        }
    }
}

@Composable
private fun KeypadSaveActionRow(
    label: String,
    onClick: () -> Unit,
    leadingIcon: @Composable () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(42.dp),
            contentAlignment = Alignment.Center,
        ) {
            leadingIcon()
        }
        Spacer(modifier = Modifier.width(14.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .height(60.dp)
                .padding(end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            com.callassistant.ai.ui.theme.ChevronRightGlyph(color = palette.textSecondary)
        }
    }
}

@Composable
private fun T9ContactMatchRow(
    contact: PhoneContactEntry,
    query: String,
    onTap: () -> Unit,
    onCall: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val digitsOnly = query.filter { it.isDigit() }
    val numIdx = if (digitsOnly.isNotEmpty()) contact.phoneNumber.indexOf(digitsOnly) else -1
    val annotatedNumber = remember(contact.phoneNumber, digitsOnly, palette.accentText) {
        buildAnnotatedString {
            if (numIdx >= 0) {
                append(contact.phoneNumber.substring(0, numIdx))
                withStyle(SpanStyle(color = palette.accentText, fontWeight = FontWeight.Bold)) {
                    append(contact.phoneNumber.substring(numIdx, numIdx + digitsOnly.length))
                }
                append(contact.phoneNumber.substring(numIdx + digitsOnly.length))
            } else {
                append(contact.phoneNumber)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneDialerAvatar(name = contact.displayName, size = 42.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.displayName,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = annotatedNumber,
                fontSize = 14.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .bouncyGlowClick(glowColor = palette.green, shape = CircleShape, onClick = onCall)
                .litSolidCallSurface(palette.green, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_call_answer),
                contentDescription = "Call ${contact.displayName}",
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }
    }
}

@Composable
private fun T9RecentMatchRow(
    entry: CallHistoryEntry,
    query: String,
    onTap: () -> Unit,
    onCall: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val digitsOnly = query.filter { it.isDigit() }
    val numIdx = if (digitsOnly.isNotEmpty()) entry.number.indexOf(digitsOnly) else -1
    val annotatedNumber = remember(entry.number, digitsOnly, palette.accentText) {
        buildAnnotatedString {
            if (numIdx >= 0) {
                append(entry.number.substring(0, numIdx))
                withStyle(SpanStyle(color = palette.accentText, fontWeight = FontWeight.Bold)) {
                    append(entry.number.substring(numIdx, numIdx + digitsOnly.length))
                }
                append(entry.number.substring(numIdx + digitsOnly.length))
            } else {
                append(entry.number)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneDialerAvatar(name = entry.cachedName ?: "", isPrivate = entry.cachedName == null, size = 42.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = annotatedNumber,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = entry.type.label,
                fontSize = 14.sp,
                color = palette.textSecondary,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .bouncyGlowClick(glowColor = palette.green, shape = CircleShape, onClick = onCall)
                .litSolidCallSurface(palette.green, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_call_answer),
                contentDescription = "Call ${entry.number}",
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }
    }
}

/**
 * One Dialer Contacts Tab (`ContactsScreen`):
 * Shifting big "Contacts" title + count subtitle, morphing Search/Menu header,
 * A–Z sectioned rows (`75.dp` pitch) with photos & initials, swipe-to-call/SMS,
 * and right-edge A–Z `FastScroller` with floating `CallGreen` letter bubble!
 */
@Composable
fun ContactsTabContent(
    contacts: List<PhoneContactEntry>,
    hasContactsPermission: Boolean,
    selectedContactIds: Set<Long>? = null,
    onUpdateSelectedContactIds: (Set<Long>?) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRequestPermissions: () -> Unit,
    onCallNumber: (String) -> Unit,
    onOpenProfile: (PhoneContactEntry) -> Unit,
    onLongPressContact: (PhoneContactEntry) -> Unit = {},
    onNewContact: () -> Unit,
) {
    val context = LocalContext.current
    val palette = MaterialTheme.onePalette
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    val menuAnchor = remember { FloatingMenuAnchor() }
    val selecting = selectedContactIds != null

    val sectioned = remember(contacts) {
        val grouped = LinkedHashMap<String, MutableList<PhoneContactEntry>>()
        for (c in contacts.sortedBy { it.displayName.lowercase() }) {
            val ch = c.displayName.trim().firstOrNull()?.uppercaseChar()
            val key = if (ch != null && ch in 'A'..'Z') ch.toString() else "#"
            grouped.getOrPut(key) { mutableListOf() }.add(c)
        }
        val keys = grouped.keys.sortedWith(compareBy({ it == "#" }, { it }))
        keys.map { it to grouped[it]!!.toList() }
    }

    // Build flat list index map for FastScroller jumpTo
    val sectionListIndices = remember(sectioned) {
        val map = LinkedHashMap<String, Int>()
        var idx = 1 // 0 = big title spacer
        for ((letter, list) in sectioned) {
            map[letter] = idx
            idx += 1 + list.size
        }
        map
    }

    val currentLetter by remember(sectionListIndices) {
        derivedStateOf {
            val firstIdx = listState.firstVisibleItemIndex
            var active = sectionListIndices.keys.firstOrNull()
            for ((letter, startIdx) in sectionListIndices) {
                if (startIdx <= firstIdx + 1) active = letter
            }
            active
        }
    }

    val collapseProgress by remember {
        derivedStateOf {
            val idx = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset.toFloat()
            val scrolled = if (idx == 0) offset else 300f
            val x = ((scrolled - 20f) / 190f).coerceIn(0f, 1f)
            1f - (1f - x) * (1f - x)
        }
    }

    BackHandler(enabled = selecting || searchOpen) {
        when {
            searchOpen -> {
                searchOpen = false
                searchQuery = ""
            }
            selecting -> onUpdateSelectedContactIds(null)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!hasContactsPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Allow Contacts Access",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Grant Contacts permission to load, search, and edit all your saved & Google contacts.",
                    fontSize = 14.sp,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                LiquidGlassActionPill(
                    text = "Set",
                    onClick = onRequestPermissions,
                    accentColor = palette.green,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentPadding = PaddingValues(top = 60.dp, bottom = 124.dp),
            ) {
                item(key = "contacts_title_spacer") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = "${contacts.size} contacts",
                            fontSize = 15.sp,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }

                if (sectioned.isEmpty()) {
                    item(key = "contacts_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 60.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No contacts found",
                                fontSize = 16.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }
                } else {
                    for ((letter, list) in sectioned) {
                        item(key = "hdr_$letter") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .padding(start = 22.dp, bottom = 4.dp),
                                contentAlignment = Alignment.BottomStart,
                            ) {
                                Text(
                                    text = letter,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        itemsIndexed(
                            items = list,
                            key = { _, c -> "${c.id}_${c.phoneNumber}" },
                            contentType = { _, _ -> "contact_row" },
                        ) { idx, contact ->
                            val isSelected = selectedContactIds?.contains(contact.contactId) == true
                            OneDialerSwipeActionRow(
                                enabled = OneDialerUiPrefs.swipeToCall && !selecting,
                                onCall = { onCallNumber(contact.phoneNumber) },
                                onMessage = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(contact.phoneNumber)}"))
                                        )
                                    }
                                },
                            ) {
                                OneDialerContactListRow(
                                    contact = contact,
                                    selecting = selecting,
                                    selected = isSelected,
                                    showDivider = idx < list.lastIndex,
                                    onTap = {
                                        if (selecting) {
                                            val next = selectedContactIds!!.toMutableSet()
                                            if (contact.contactId in next) next.remove(contact.contactId) else next.add(contact.contactId)
                                            onUpdateSelectedContactIds(next)
                                        } else {
                                            onOpenProfile(contact)
                                        }
                                    },
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (!selecting) {
                                            onUpdateSelectedContactIds(setOf(contact.contactId))
                                        } else {
                                            onLongPressContact(contact)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Right-edge A–Z FastScroller
            if (sectioned.isNotEmpty() && !selecting) {
                ContactsFastScroller(
                    letters = sectioned.map { it.first },
                    currentLetter = currentLetter,
                    onJumpTo = { letter ->
                        val targetIdx = sectionListIndices[letter] ?: return@ContactsFastScroller
                        scope.launch {
                            listState.scrollToItem(targetIdx)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .statusBarsPadding()
                        .padding(top = 80.dp, bottom = 100.dp),
                )
            }

            val selectedCount = selectedContactIds?.size ?: 0
            ShiftingBigTitle(
                text = if (selecting) (if (selectedCount == 0) "Select items" else "$selectedCount selected") else "Contacts",
                collapseProgress = collapseProgress,
                hidden = selecting,
            )

            OneUIStatusBarScrim(
                modifier = Modifier.align(Alignment.TopCenter),
                extraHeight = (80 + (1f - collapseProgress) * 18).dp,
            )

            val allIds = remember(contacts) { contacts.map { it.contactId }.toSet() }
            val allSelected = selecting && allIds.isNotEmpty() && selectedContactIds?.containsAll(allIds) == true

            ContactsHeaderControls(
                selecting = selecting,
                selectionTitle = if (selectedCount == 0) "Select items" else "$selectedCount selected",
                collapseProgress = collapseProgress,
                allSelected = allSelected,
                onSearch = { searchOpen = true },
                onOpenMenu = { menuOpen = true },
                onCancelSelection = { onUpdateSelectedContactIds(null) },
                onToggleSelectAll = {
                    onUpdateSelectedContactIds(if (allSelected) emptySet() else allIds)
                },
                menuAnchor = menuAnchor,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp),
            )
        }

        // Anchored Floating Menu (⋮)
        OneUIFloatingMenuPopup(
            expanded = menuOpen,
            anchor = menuAnchor,
            widthDp = 236f,
            items = listOf(
                FloatingMenuItemData(
                    label = "Select",
                    onClick = { onUpdateSelectedContactIds(emptySet()) },
                ),
                FloatingMenuItemData(
                    label = "New contact",
                    onClick = onNewContact,
                ),
                FloatingMenuItemData(
                    label = "Settings",
                    onClick = onOpenSettings,
                ),
            ),
            onDismiss = { menuOpen = false },
        )

        // Search Overlay
        val searchMatches = remember(contacts, searchQuery) {
            if (searchQuery.isBlank()) emptyList()
            else PhoneDataRepository.filterContacts(contacts, searchQuery)
        }

        OneDialerSearchOverlay(
            visible = searchOpen,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            hint = "Search ${contacts.size} contacts",
            onDismiss = {
                searchOpen = false
                searchQuery = ""
            },
        ) {
            items(searchMatches, key = { "cs_${it.id}_${it.phoneNumber}" }) { c ->
                OneDialerContactListRow(
                    contact = c,
                    selecting = false,
                    selected = false,
                    showDivider = true,
                    subtitle = c.phoneNumber,
                    onTap = {
                        searchOpen = false
                        searchQuery = ""
                        onOpenProfile(c)
                    },
                    onLongPress = { onLongPressContact(c) },
                )
            }
        }
    }
}

@Composable
private fun ContactsHeaderControls(
    selecting: Boolean,
    selectionTitle: String,
    collapseProgress: Float,
    allSelected: Boolean,
    onSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    onCancelSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    menuAnchor: FloatingMenuAnchor,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
    ) {
        if (selecting) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = selectionTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = palette.textPrimary.copy(alpha = collapseProgress.coerceIn(0.35f, 1f)),
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (selecting) Arrangement.SpaceBetween else Arrangement.End,
        ) {
            if (!selecting) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIconButton(onClick = onSearch, contentDescription = "Search") {
                        SearchMagnifierGlyph(color = palette.textPrimary, size = 21.dp)
                    }
                    RoundIconButton(
                        onClick = onOpenMenu,
                        contentDescription = "More options",
                        modifier = Modifier.floatingMenuAnchor(menuAnchor),
                    ) {
                        MoreDotsGlyph(color = palette.textPrimary, size = 21.dp)
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onCancelSelection)
                        .callFrostSurface(OneDialerShapes.Round)
                        .padding(horizontal = 18.dp),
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
                        .height(48.dp)
                        .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onToggleSelectAll)
                        .callFrostSurface(OneDialerShapes.Round)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (allSelected) "Deselect all" else "Select all",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OneDialerContactListRow(
    contact: PhoneContactEntry,
    selecting: Boolean,
    selected: Boolean,
    showDivider: Boolean,
    subtitle: String? = null,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    val palette = MaterialTheme.onePalette

    val photoBitmap by produceState<Bitmap?>(initialValue = null, key1 = contact.photoUri) {
        if (contact.photoUri != null && OneDialerUiPrefs.showContactPhotos) {
            value = withContext(Dispatchers.IO) {
                PhoneDataRepository.loadContactBitmap(context, contact.photoUri)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(75.dp)
            .background(if (selected) palette.card else Color.Transparent)
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneDialerAvatar(
            name = contact.displayName,
            photoBitmap = photoBitmap,
            size = 42.dp,
        )

        Spacer(modifier = Modifier.width(14.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(end = 36.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contact.displayName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.2).sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            fontSize = 14.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OneDialerSelectMark(selecting = selecting, selected = selected)
            }

            if (showDivider) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    thickness = 0.8.dp,
                    color = palette.divider,
                )
            }
        }
    }
}

/**
 * ColorOS 17 Right-Edge A–Z FastScroller (`FastScroller`):
 * Active letter in green, dragging shows an 80dp CallGreen circle bubble beside the finger!
 */
@Composable
private fun ContactsFastScroller(
    letters: List<String>,
    currentLetter: String?,
    onJumpTo: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette
    val haptic = LocalHapticFeedback.current
    var dragLetter by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(144.dp),
    ) {
        val density = LocalDensity.current
        val maxH = with(density) { maxHeight.toPx() }
        val cellPx = (maxH / letters.size.coerceAtLeast(1)).coerceAtMost(with(density) { 22.dp.toPx() })
        val columnPx = cellPx * letters.size
        val topPx = (maxH - columnPx) / 2f

        fun pickAt(localY: Float) {
            if (letters.isEmpty() || columnPx <= 0f) return
            val i = (localY / columnPx * letters.size).toInt().coerceIn(0, letters.lastIndex)
            val l = letters[i]
            if (l != dragLetter) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onJumpTo(l)
            }
            dragLetter = l
            dragY = localY
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, topPx.roundToInt()) }
                .width(28.dp)
                .height(with(density) { columnPx.toDp() })
                .pointerInput(letters) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pickAt(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                            pickAt(change.position.y)
                        }
                        dragLetter = null
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val cellDp = with(density) { cellPx.toDp() }
            val fontSizeSp = with(density) { (cellPx * 0.62f).coerceIn(18f, 36f).toSp() }
            letters.forEach { letter ->
                val isActive = letter == (dragLetter ?: currentLetter)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cellDp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = letter,
                        fontSize = fontSizeSp.value.coerceIn(7f, 12.5f).sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActive) palette.accentText else palette.textSecondary,
                    )
                }
            }
        }

        if (dragLetter != null) {
            val bubbleSizePx = with(density) { 80.dp.toPx() }
            val bubbleTop = (topPx + dragY - bubbleSizePx / 2f).coerceIn(0f, (maxH - bubbleSizePx).coerceAtLeast(0f))
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(-with(density) { 56.dp.toPx() }.roundToInt(), bubbleTop.roundToInt()) }
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = dragLetter!!,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                )
            }
        }
    }
}
