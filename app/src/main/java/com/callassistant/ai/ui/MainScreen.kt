package com.callassistant.ai.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.IncomingCallActivity
import com.callassistant.ai.R
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallScreeningEvent
import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.data.model.PhoneContactEntry
import com.callassistant.ai.data.repository.BlockedNumbersRepository
import com.callassistant.ai.shizuku.ShizukuBridgeUiState
import com.callassistant.ai.telecom.AssistantInCallService
import com.callassistant.ai.telecom.Phase1ReadinessState
import com.callassistant.ai.ui.theme.DialPadDotsGlyph
import com.callassistant.ai.ui.theme.LiquidGlassBackdrop
import com.callassistant.ai.ui.theme.OneDialerConfirmDialog
import com.callassistant.ai.ui.theme.OneDialerShapes
import com.callassistant.ai.ui.theme.OneUIBottomVignette
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.callFrostSurface
import com.callassistant.ai.ui.theme.litSolidCallSurface
import com.callassistant.ai.ui.theme.onePalette
import com.callassistant.ai.voice.BridgeConnectionStatus
import com.callassistant.voicecore.GeminiRotationSnapshot

@Composable
fun MainScreen(
    selectedTab: DialerTab,
    showSettings: Boolean,
    activeProfile: ContactProfileTarget?,
    activeCallDetail: CallDetailTarget? = null,
    editorDraft: ContactEditorDraft?,
    actionMenuTarget: ContactActionTarget? = null,
    blockedNumbers: List<String> = emptyList(),
    readiness: Phase1ReadinessState,
    events: List<CallScreeningEvent>,
    assistantConfig: AssistantConfig,
    summaryNotes: List<CallSummaryNote>,
    bridgeStatus: BridgeConnectionStatus = BridgeConnectionStatus.DISCONNECTED,
    bridgeDetail: String = "",
    shizukuState: ShizukuBridgeUiState = ShizukuBridgeUiState(),
    geminiRotation: GeminiRotationSnapshot = GeminiRotationSnapshot(),
    kokoroStatus: String = "Optional offline voice",
    callHistory: List<CallHistoryEntry>,
    contacts: List<PhoneContactEntry>,
    dialDigits: String,
    onSelectTab: (DialerTab) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onOpenProfileForContact: (PhoneContactEntry) -> Unit,
    onOpenProfileForNumber: (phoneNumber: String, cachedName: String?) -> Unit,
    onCloseProfile: () -> Unit,
    onOpenCallDetail: (CallDetailTarget) -> Unit = {},
    onOpenCallDetailFromHistory: (CallHistoryEntry, CallSummaryNote?) -> Unit = { _, _ -> },
    onCloseCallDetail: () -> Unit = {},
    onOpenEditor: (ContactEditorDraft) -> Unit,
    onCloseEditor: () -> Unit,
    onOpenActionMenuForContact: (PhoneContactEntry) -> Unit = {},
    onOpenActionMenuForNumber: (phoneNumber: String, cachedName: String?) -> Unit = { _, _ -> },
    onCloseActionMenu: () -> Unit = {},
    onToggleBlockNumber: (String) -> Unit = {},
    onDeleteContact: (Long) -> Unit = {},
    onToggleFavorite: (contactId: Long, nextStarred: Boolean) -> Unit = { _, _ -> },
    onSaveContact: (ContactEditorDraft, name: String, phone: String, photoBytes: ByteArray?) -> Unit,
    onDigitClick: (Char) -> Unit,
    onSelectSuggestion: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearDialDigits: () -> Unit,
    onCallNumber: (String) -> Unit,
    onEditInKeypad: (String) -> Unit,
    onRequestScreeningRole: () -> Unit,
    onRequestDialerRole: () -> Unit,
    onRequestMissingPermissions: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onUpdateConfig: ((AssistantConfig) -> AssistantConfig) -> Unit,
    onRunVoiceAiSelfTest: () -> Unit,
    onTestVoipBridge: () -> Unit = {},
    onGrantOrProbeShizuku: () -> Unit = {},
    onResetGeminiCooldowns: () -> Unit = {},
    onCheckKokoroHealth: () -> Unit = {},
    onEnableCarrierForwarding: () -> Unit = {},
    onDisableCarrierForwarding: () -> Unit = {},
    onDeleteSummaryNote: (String) -> Unit,
    onClearSummaryNotes: () -> Unit,
    onRefreshStatus: () -> Unit,
    onClearEvents: () -> Unit,
) {
    val context = LocalContext.current
    val palette = MaterialTheme.onePalette
    val haptic = LocalHapticFeedback.current

    val hasCallLogPerm = readiness.permissions.firstOrNull {
        it.permission == Manifest.permission.READ_CALL_LOG
    }?.isGranted == true
    val hasContactsPerm = readiness.permissions.firstOrNull {
        it.permission == Manifest.permission.READ_CONTACTS
    }?.isGranted == true

    // One Dialer uses 2 tabs (Calls = 0, Contacts = 1) with Keypad as a frosted bottom sheet over Calls
    var shellTab by rememberSaveable { mutableIntStateOf(if (selectedTab == DialerTab.CONTACTS) 1 else 0) }
    var keypadOpen by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            DialerTab.KEYPAD -> {
                shellTab = 0
                keypadOpen = true
                onSelectTab(DialerTab.RECENTS)
            }
            DialerTab.CONTACTS -> shellTab = 1
            DialerTab.RECENTS -> shellTab = 0
        }
    }

    var selectedCallIds by remember { mutableStateOf<Set<Long>?>(null) }
    var selectedContactIds by remember { mutableStateOf<Set<Long>?>(null) }
    var confirmBlockCalls by remember { mutableStateOf(false) }
    var confirmDeleteContacts by remember { mutableStateOf(false) }

    val ongoingCall by AssistantInCallService.activeCallUiState.collectAsState()

    BackHandler(enabled = actionMenuTarget != null || activeCallDetail != null || activeProfile != null || showSettings) {
        when {
            actionMenuTarget != null -> onCloseActionMenu()
            activeCallDetail != null -> onCloseCallDetail()
            activeProfile != null -> onCloseProfile()
            showSettings -> onCloseSettings()
        }
    }

    LiquidGlassBackdrop(animateOrbs = false) {
        Box(modifier = Modifier.fillMaxSize()) {
            val screenMode = when {
                showSettings -> 1
                activeCallDetail != null -> 3
                activeProfile != null -> 2
                else -> 0
            }

            AnimatedContent(
                targetState = screenMode,
                transitionSpec = {
                    fadeIn(tween(220, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(160, easing = FastOutSlowInEasing)))
                },
                label = "main_screen_mode",
            ) { mode ->
                when (mode) {
                    1 -> SettingsScreen(
                        readiness = readiness,
                        events = events,
                        assistantConfig = assistantConfig,
                        blockedNumbers = blockedNumbers,
                        bridgeStatus = bridgeStatus,
                        bridgeDetail = bridgeDetail,
                        shizukuState = shizukuState,
                        geminiRotation = geminiRotation,
                        kokoroStatus = kokoroStatus,
                        onBack = onCloseSettings,
                        onRequestScreeningRole = onRequestScreeningRole,
                        onRequestDialerRole = onRequestDialerRole,
                        onRequestMissingPermissions = onRequestMissingPermissions,
                        onRequestBatteryExemption = onRequestBatteryExemption,
                        onUpdateConfig = onUpdateConfig,
                        onRunVoiceAiSelfTest = onRunVoiceAiSelfTest,
                        onTestVoipBridge = onTestVoipBridge,
                        onGrantOrProbeShizuku = onGrantOrProbeShizuku,
                        onResetGeminiCooldowns = onResetGeminiCooldowns,
                        onCheckKokoroHealth = onCheckKokoroHealth,
                        onEnableCarrierForwarding = onEnableCarrierForwarding,
                        onDisableCarrierForwarding = onDisableCarrierForwarding,
                        onToggleBlockNumber = onToggleBlockNumber,
                        onRefreshStatus = onRefreshStatus,
                        onClearEvents = onClearEvents,
                    )

                    3 -> activeCallDetail?.let { detail ->
                        CallConversationDetailScreen(
                            target = detail,
                            onBack = onCloseCallDetail,
                            onCall = onCallNumber,
                            onOpenProfile = onOpenProfileForNumber,
                            onDeleteNote = onDeleteSummaryNote,
                        )
                    }

                    2 -> activeProfile?.let { target ->
                        val targetKey = BlockedNumbersRepository.normalizeKey(target.phoneNumber)
                        val isBlocked = targetKey != null && blockedNumbers.any {
                            BlockedNumbersRepository.normalizeKey(it) == targetKey
                        }
                        ContactProfileScreen(
                            target = target,
                            allHistory = callHistory,
                            summaryNotes = summaryNotes,
                            isBlocked = isBlocked,
                            onBack = onCloseProfile,
                            onCall = onCallNumber,
                            onEditInKeypad = onEditInKeypad,
                            onOpenEditor = onOpenEditor,
                            onOpenCallDetail = onOpenCallDetail,
                            onToggleFavorite = onToggleFavorite,
                            onToggleBlock = onToggleBlockNumber,
                            onDeleteContact = onDeleteContact,
                        )
                    }

                    else -> {
                        val isCallsSelecting = shellTab == 0 && selectedCallIds != null
                        val isContactsSelecting = shellTab == 1 && selectedContactIds != null
                        val isAnySelecting = isCallsSelecting || isContactsSelecting

                        Box(modifier = Modifier.fillMaxSize()) {
                            // Keep Calls & Contacts alive (IndexedStack equivalent)
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (shellTab == 0) {
                                    val callsPageBg = MaterialTheme.onePalette.page
                                    val callsBackdropLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        rememberGraphicsLayer()
                                    } else {
                                        null
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .drawWithContent {
                                                if (callsBackdropLayer != null && keypadOpen && dialDigits.isEmpty()) {
                                                    callsBackdropLayer.record {
                                                        drawRect(color = callsPageBg)
                                                        this@drawWithContent.drawContent()
                                                    }
                                                    drawLayer(callsBackdropLayer)
                                                } else {
                                                    drawContent()
                                                }
                                            }
                                    ) {
                                        RecentsTabContent(
                                            history = callHistory,
                                            contacts = contacts,
                                            summaryNotes = summaryNotes,
                                            hasCallLogPermission = hasCallLogPerm,
                                            dialDigits = dialDigits,
                                            keypadOpen = keypadOpen,
                                            selectedCallIds = selectedCallIds,
                                            onUpdateSelectedIds = { selectedCallIds = it },
                                            onCollapseKeypad = { keypadOpen = false },
                                            onPasteToKeypad = { pasted ->
                                                onSelectSuggestion(pasted)
                                                keypadOpen = true
                                            },
                                            onOpenSettings = onOpenSettings,
                                            onRequestPermissions = onRequestMissingPermissions,
                                            onCallNumber = onCallNumber,
                                            onOpenCallDetail = onOpenCallDetailFromHistory,
                                            onOpenProfile = { entry ->
                                                onOpenProfileForNumber(entry.number, entry.cachedName)
                                            },
                                            onLongPressEntry = { entry ->
                                                onOpenActionMenuForNumber(entry.number, entry.cachedName)
                                            },
                                        )
                                    }

                                    OneDialerKeypadSheet(
                                        open = keypadOpen,
                                        dialDigits = dialDigits,
                                        contacts = contacts,
                                        history = callHistory,
                                        backdropLayer = callsBackdropLayer,
                                        onDigitClick = onDigitClick,
                                        onSelectSuggestion = onSelectSuggestion,
                                        onBackspace = onBackspace,
                                        onClearAll = onClearDialDigits,
                                        onCallClick = { number ->
                                            onCallNumber(number)
                                            onClearDialDigits()
                                        },
                                        onSaveNewContact = { typed ->
                                            onOpenEditor(
                                                ContactEditorDraft(
                                                    existingContact = null,
                                                    initialName = "",
                                                    initialPhone = typed,
                                                )
                                            )
                                        },
                                        onHideKeypad = { keypadOpen = false },
                                    )
                                } else {
                                    ContactsTabContent(
                                        contacts = contacts,
                                        hasContactsPermission = hasContactsPerm,
                                        selectedContactIds = selectedContactIds,
                                        onUpdateSelectedContactIds = { selectedContactIds = it },
                                        onOpenSettings = onOpenSettings,
                                        onRequestPermissions = onRequestMissingPermissions,
                                        onCallNumber = onCallNumber,
                                        onOpenProfile = onOpenProfileForContact,
                                        onLongPressContact = onOpenActionMenuForContact,
                                        onNewContact = {
                                            onOpenEditor(
                                                ContactEditorDraft(
                                                    existingContact = null,
                                                    initialName = "",
                                                    initialPhone = "",
                                                )
                                            )
                                        },
                                    )
                                }
                            }

                            // Bottom gradient vignette behind the floating navigation bar
                            OneUIBottomVignette(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                height = 104.dp,
                            )

                            // One Dialer Floating Nav Bar + Leading Return-to-Call + Trailing Lit Green Action
                            OneDialerFloatingNavBar(
                                currentTab = shellTab,
                                onSelectTab = { idx ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    shellTab = idx
                                    onSelectTab(if (idx == 0) DialerTab.RECENTS else DialerTab.CONTACTS)
                                },
                                hasOngoingCall = ongoingCall != null,
                                onReturnToCall = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(context, IncomingCallActivity::class.java).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                                            }
                                        )
                                    }
                                },
                                showTrailingAction = !isAnySelecting && (shellTab == 1 || !keypadOpen),
                                trailingIsAdd = shellTab == 1,
                                onTrailingAction = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (shellTab == 1) {
                                        onOpenEditor(
                                            ContactEditorDraft(
                                                existingContact = null,
                                                initialName = "",
                                                initialPhone = "",
                                            )
                                        )
                                    } else {
                                        keypadOpen = true
                                    }
                                },
                                dockedMode = when {
                                    isCallsSelecting -> DockedSelectionMode.CALLS
                                    isContactsSelecting -> DockedSelectionMode.CONTACTS
                                    else -> null
                                },
                                dockedHasSelection = when {
                                    isCallsSelecting -> !selectedCallIds.isNullOrEmpty()
                                    isContactsSelecting -> !selectedContactIds.isNullOrEmpty()
                                    else -> false
                                },
                                onDockedPrimary = {
                                    if (isCallsSelecting) {
                                        confirmBlockCalls = true
                                    } else if (isContactsSelecting) {
                                        val picked = contacts.filter { it.contactId in (selectedContactIds ?: emptySet()) }
                                        if (picked.isNotEmpty()) {
                                            val text = picked.joinToString("\n") { "${it.displayName}: ${it.phoneNumber}" }
                                            runCatching {
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, text)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Share Contacts"))
                                            }
                                        }
                                        selectedContactIds = null
                                    }
                                },
                                onDockedDelete = {
                                    if (isCallsSelecting) {
                                        // Clear selection & call events log if any
                                        selectedCallIds = null
                                    } else if (isContactsSelecting) {
                                        confirmDeleteContacts = true
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 10.dp),
                            )
                        }
                    }
                }
            }

            if (editorDraft != null) {
                ContactEditorDialog(
                    draft = editorDraft,
                    onDismiss = onCloseEditor,
                    onSave = { name, phone, photoBytes ->
                        onSaveContact(editorDraft, name, phone, photoBytes)
                    },
                )
            }

            if (actionMenuTarget != null) {
                val targetKey = BlockedNumbersRepository.normalizeKey(actionMenuTarget.phoneNumber)
                val isBlocked = targetKey != null && blockedNumbers.any {
                    BlockedNumbersRepository.normalizeKey(it) == targetKey
                }
                ContactActionMenuDialog(
                    target = actionMenuTarget,
                    allHistory = callHistory,
                    isBlocked = isBlocked,
                    onDismiss = onCloseActionMenu,
                    onCall = onCallNumber,
                    onOpenProfile = {
                        val c = actionMenuTarget.contact
                        if (c != null) {
                            onOpenProfileForContact(c)
                        } else {
                            onOpenProfileForNumber(actionMenuTarget.phoneNumber, actionMenuTarget.displayName)
                        }
                    },
                    onOpenEdit = {
                        onOpenEditor(
                            ContactEditorDraft(
                                existingContact = actionMenuTarget.contact,
                                initialName = actionMenuTarget.contact?.displayName ?: "",
                                initialPhone = actionMenuTarget.phoneNumber,
                            )
                        )
                    },
                    onEditBeforeCall = onEditInKeypad,
                    onToggleFavorite = onToggleFavorite,
                    onToggleBlock = onToggleBlockNumber,
                    onDeleteContact = onDeleteContact,
                )
            }

            if (confirmBlockCalls) {
                val ids = selectedCallIds ?: emptySet()
                val numbers = callHistory.filter { it.id in ids }.map { it.number }.distinct()
                OneDialerConfirmDialog(
                    title = if (numbers.size == 1) "Block ${numbers.first()}?" else "Block ${numbers.size} numbers?",
                    message = "Blocked callers will be rejected before ringing.",
                    confirmLabel = "Block",
                    destructive = true,
                    onDismiss = { confirmBlockCalls = false },
                    onConfirm = {
                        numbers.forEach { n ->
                            val key = BlockedNumbersRepository.normalizeKey(n)
                            val already = key != null && blockedNumbers.any { BlockedNumbersRepository.normalizeKey(it) == key }
                            if (!already) onToggleBlockNumber(n)
                        }
                        confirmBlockCalls = false
                        selectedCallIds = null
                    },
                )
            }

            if (confirmDeleteContacts) {
                val ids = selectedContactIds ?: emptySet()
                OneDialerConfirmDialog(
                    title = "Delete ${ids.size} contact(s)?",
                    message = "This removes the selected contacts from your phonebook.",
                    confirmLabel = "Delete",
                    destructive = true,
                    onDismiss = { confirmDeleteContacts = false },
                    onConfirm = {
                        ids.forEach { id -> onDeleteContact(id) }
                        confirmDeleteContacts = false
                        selectedContactIds = null
                    },
                )
            }
        }
    }
}

private enum class DockedSelectionMode {
    CALLS,
    CONTACTS,
}

/**
 * One Dialer `OneUIFloatingNavBar`:
 * - Centered 58dp frosted `CallGlass` pill with 2 tabs (`Calls`, `Contacts`) — no active capsule,
 *   just white filled icon+label vs grey outline icon+label (cross-faded).
 * - Equal 68dp slots on left & right keep the pill dead-center.
 * - Trailing `LitButton` green circle pops out with ColorOS overshoot spring (Dialpad 10-dot on Calls, `+` on Contacts).
 * - Leading `LitButton` green circle pops out when a call is active (Return to call).
 * - Morphs cleanly into docked selection action bar (`Block` / `Delete` or `Share` / `Delete`) when selecting.
 */
@Composable
private fun OneDialerFloatingNavBar(
    currentTab: Int,
    onSelectTab: (Int) -> Unit,
    hasOngoingCall: Boolean,
    onReturnToCall: () -> Unit,
    showTrailingAction: Boolean,
    trailingIsAdd: Boolean,
    onTrailingAction: () -> Unit,
    dockedMode: DockedSelectionMode?,
    dockedHasSelection: Boolean,
    onDockedPrimary: () -> Unit,
    onDockedDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 16.dp),
    ) {
        // Leading Return-to-Call LitButton
        AnimatedVisibility(
            visible = hasOngoingCall && dockedMode == null,
            enter = fadeIn(tween(220)) +
                scaleIn(initialScale = 0.35f, animationSpec = spring(dampingRatio = 0.66f, stiffness = 320f)) +
                slideInHorizontally(initialOffsetX = { (it * 0.6f).toInt() }, animationSpec = spring(dampingRatio = 0.72f, stiffness = 300f)),
            exit = fadeOut(tween(180)) +
                scaleOut(targetScale = 0.35f, animationSpec = tween(180)),
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .bouncyGlowClick(glowColor = palette.green, shape = CircleShape, onClick = onReturnToCall)
                    .litSolidCallSurface(palette.green, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_call_answer),
                    contentDescription = "Return to call",
                    modifier = Modifier.size(26.dp),
                    colorFilter = ColorFilter.tint(Color.White),
                )
            }
        }

        // Trailing Dialpad / Add Contact LitButton
        AnimatedVisibility(
            visible = showTrailingAction,
            enter = fadeIn(tween(220)) +
                scaleIn(initialScale = 0.35f, animationSpec = spring(dampingRatio = 0.66f, stiffness = 320f)) +
                slideInHorizontally(initialOffsetX = { -(it * 0.6f).toInt() }, animationSpec = spring(dampingRatio = 0.72f, stiffness = 300f)),
            exit = fadeOut(tween(180)) +
                scaleOut(targetScale = 0.35f, animationSpec = tween(180)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .bouncyGlowClick(glowColor = palette.green, shape = CircleShape, onClick = onTrailingAction)
                    .litSolidCallSurface(palette.green, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = trailingIsAdd,
                    transitionSpec = {
                        fadeIn(tween(180)).togetherWith(fadeOut(tween(140)))
                    },
                    label = "trailing_fab_icon",
                ) { isAdd ->
                    if (isAdd) {
                        Canvas(modifier = Modifier.size(26.dp)) {
                            val sw = 2.6.dp.toPx()
                            drawLine(Color.White, Offset(size.width * 0.16f, size.height * 0.5f), Offset(size.width * 0.84f, size.height * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
                            drawLine(Color.White, Offset(size.width * 0.5f, size.height * 0.16f), Offset(size.width * 0.5f, size.height * 0.84f), strokeWidth = sw, cap = StrokeCap.Round)
                        }
                    } else {
                        DialPadDotsGlyph(color = Color.White, size = 28.dp)
                    }
                }
            }
        }

        // Centered Frosted CallGlass Pill (morphs between Tabs and Docked Selection Actions)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 68.dp),
        ) {
            Box(
                modifier = Modifier
                    .height(58.dp)
                    .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = {})
                    .callFrostSurface(OneDialerShapes.Round)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = dockedMode,
                    transitionSpec = {
                        fadeIn(tween(220, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(160, easing = FastOutSlowInEasing)))
                    },
                    label = "nav_bar_dock_morph",
                ) { dock ->
                    if (dock == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            NavPillTabItem(
                                label = "Calls",
                                selected = currentTab == 0,
                                iconKind = 0,
                                onClick = { onSelectTab(0) },
                            )
                            NavPillTabItem(
                                label = "Contacts",
                                selected = currentTab == 1,
                                iconKind = 1,
                                onClick = { onSelectTab(1) },
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DockedActionItem(
                                label = if (dock == DockedSelectionMode.CALLS) "Block" else "Share",
                                enabled = dockedHasSelection,
                                kind = if (dock == DockedSelectionMode.CALLS) 0 else 1,
                                onClick = onDockedPrimary,
                            )
                            DockedActionItem(
                                label = "Delete",
                                enabled = dockedHasSelection,
                                kind = 2,
                                onClick = onDockedDelete,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavPillTabItem(
    label: String,
    selected: Boolean,
    iconKind: Int, // 0 = Calls, 1 = Contacts
    onClick: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val color by animateColorAsState(
        targetValue = if (selected) palette.textPrimary else palette.textSecondary,
        animationSpec = tween(200),
        label = "nav_tab_color_$label",
    )

    Column(
        modifier = Modifier
            .width(86.dp)
            .fillMaxHeight()
            .bouncyGlowClick(
                pressScale = 0.90f,
                maxPull = 7.dp,
                glowAlphaMax = 0.16f,
                shape = OneDialerShapes.Round,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (iconKind == 0) {
            Image(
                painter = painterResource(id = R.drawable.ic_call_answer),
                contentDescription = label,
                modifier = Modifier.size(22.dp),
                colorFilter = ColorFilter.tint(color),
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_contacts),
                contentDescription = label,
                modifier = Modifier.size(22.dp),
                colorFilter = ColorFilter.tint(color),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Normal,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun DockedActionItem(
    label: String,
    enabled: Boolean,
    kind: Int, // 0 = block, 1 = share, 2 = delete
    onClick: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val color = if (enabled) palette.textPrimary else palette.textSecondary.copy(alpha = 0.35f)
    Column(
        modifier = Modifier
            .width(74.dp)
            .fillMaxHeight()
            .clip(OneDialerShapes.Round)
            .then(
                if (enabled) {
                    Modifier.bouncyGlowClick(
                        pressScale = 0.90f,
                        maxPull = 7.dp,
                        glowAlphaMax = 0.18f,
                        shape = OneDialerShapes.Round,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val sw = 1.8.dp.toPx()
            when (kind) {
                0 -> {
                    drawCircle(color, radius = size.minDimension * 0.38f, style = Stroke(sw))
                    drawLine(color, Offset(size.width * 0.24f, size.height * 0.76f), Offset(size.width * 0.76f, size.height * 0.24f), strokeWidth = sw, cap = StrokeCap.Round)
                }
                1 -> {
                    drawCircle(color, radius = 2.4.dp.toPx(), center = Offset(size.width * 0.72f, size.height * 0.22f))
                    drawCircle(color, radius = 2.4.dp.toPx(), center = Offset(size.width * 0.26f, size.height * 0.50f))
                    drawCircle(color, radius = 2.4.dp.toPx(), center = Offset(size.width * 0.72f, size.height * 0.78f))
                    drawLine(color, Offset(size.width * 0.26f, size.height * 0.50f), Offset(size.width * 0.72f, size.height * 0.22f), strokeWidth = sw)
                    drawLine(color, Offset(size.width * 0.26f, size.height * 0.50f), Offset(size.width * 0.72f, size.height * 0.78f), strokeWidth = sw)
                }
                else -> {
                    drawLine(color, Offset(size.width * 0.20f, size.height * 0.26f), Offset(size.width * 0.80f, size.height * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(color, Offset(size.width * 0.38f, size.height * 0.16f), Offset(size.width * 0.62f, size.height * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawRoundRect(color, topLeft = Offset(size.width * 0.26f, size.height * 0.28f), size = androidx.compose.ui.geometry.Size(size.width * 0.48f, size.height * 0.56f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()), style = Stroke(sw))
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
