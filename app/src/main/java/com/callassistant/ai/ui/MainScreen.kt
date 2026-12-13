package com.callassistant.ai.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.R
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallScreeningEvent
import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.data.model.PhoneContactEntry
import com.callassistant.ai.data.repository.BlockedNumbersRepository
import com.callassistant.ai.shizuku.ShizukuBridgeUiState
import com.callassistant.ai.telecom.Phase1ReadinessState
import com.callassistant.ai.voice.BridgeConnectionStatus
import com.callassistant.voicecore.GeminiRotationSnapshot
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassBackdrop
import com.callassistant.ai.ui.theme.bouncyGlowClick

private val BottomFadeScrim = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color(0xD80A080D),
        Color(0xF50A080D)
    )
)

private val PillDockBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xEE1D1626),
        Color(0xF6110D17)
    )
)

private val PillDockBorder = Brush.linearGradient(
    colors = listOf(
        Color(0x88FFFFFF),
        Color(0x22FFFFFF),
        Color(0x55FBBF24)
    )
)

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
    onOpenOverlaySettings: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onPreviewOverlay: () -> Unit,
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
    onClearEvents: () -> Unit
) {
    val hasCallLogPerm = readiness.permissions.firstOrNull {
        it.permission == Manifest.permission.READ_CALL_LOG
    }?.isGranted == true
    val hasContactsPerm = readiness.permissions.firstOrNull {
        it.permission == Manifest.permission.READ_CONTACTS
    }?.isGranted == true

    BackHandler(enabled = actionMenuTarget != null || activeCallDetail != null || activeProfile != null || showSettings) {
        when {
            actionMenuTarget != null -> onCloseActionMenu()
            activeCallDetail != null -> onCloseCallDetail()
            activeProfile != null -> onCloseProfile()
            showSettings -> onCloseSettings()
        }
    }

    LiquidGlassBackdrop(animateOrbs = false) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val screenMode = when {
                showSettings -> 1
                activeCallDetail != null -> 3
                activeProfile != null -> 2
                else -> 0
            }

            AnimatedContent(
                targetState = screenMode,
                transitionSpec = {
                    fadeIn(tween(200, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(160, easing = FastOutSlowInEasing)))
                },
                label = "main_screen_mode"
            ) { mode ->
                when (mode) {
                    1 -> SettingsScreen(
                        readiness = readiness,
                        events = events,
                        assistantConfig = assistantConfig,
                        bridgeStatus = bridgeStatus,
                        bridgeDetail = bridgeDetail,
                        shizukuState = shizukuState,
                        geminiRotation = geminiRotation,
                        kokoroStatus = kokoroStatus,
                        onBack = onCloseSettings,
                        onRequestScreeningRole = onRequestScreeningRole,
                        onRequestDialerRole = onRequestDialerRole,
                        onRequestMissingPermissions = onRequestMissingPermissions,
                        onOpenOverlaySettings = onOpenOverlaySettings,
                        onRequestBatteryExemption = onRequestBatteryExemption,
                        onPreviewOverlay = onPreviewOverlay,
                        onUpdateConfig = onUpdateConfig,
                        onRunVoiceAiSelfTest = onRunVoiceAiSelfTest,
                        onTestVoipBridge = onTestVoipBridge,
                        onGrantOrProbeShizuku = onGrantOrProbeShizuku,
                        onResetGeminiCooldowns = onResetGeminiCooldowns,
                        onCheckKokoroHealth = onCheckKokoroHealth,
                        onEnableCarrierForwarding = onEnableCarrierForwarding,
                        onDisableCarrierForwarding = onDisableCarrierForwarding,
                        onRefreshStatus = onRefreshStatus,
                        onClearEvents = onClearEvents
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
                        ContactProfileScreen(
                            target = target,
                            allHistory = callHistory,
                            summaryNotes = summaryNotes,
                            onBack = onCloseProfile,
                            onCall = onCallNumber,
                            onEditInKeypad = onEditInKeypad,
                            onOpenEditor = onOpenEditor,
                            onOpenCallDetail = onOpenCallDetail,
                        )
                    }

                    else -> {
                        val tabs = DialerTab.entries
                        val pagerState = rememberPagerState(
                            initialPage = selectedTab.ordinal,
                            pageCount = { tabs.size }
                        )

                        LaunchedEffect(selectedTab) {
                            if (pagerState.currentPage != selectedTab.ordinal) {
                                pagerState.animateScrollToPage(
                                    page = selectedTab.ordinal,
                                    animationSpec = tween(
                                        durationMillis = 280,
                                        easing = FastOutSlowInEasing
                                    )
                                )
                            }
                        }

                        LaunchedEffect(pagerState) {
                            snapshotFlow { pagerState.settledPage }.collect { page ->
                                val settledTab = tabs[page]
                                if (settledTab != selectedTab) {
                                    onSelectTab(settledTab)
                                }
                            }
                        }

                        val activeVisibleTab = tabs[pagerState.currentPage]

                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                DialerTopBar(
                                    title = activeVisibleTab.title,
                                    needsSetupAttention = !readiness.isFullPhase1Complete,
                                    onOpenSettings = onOpenSettings
                                )

                                HorizontalPager(
                                    state = pagerState,
                                    beyondViewportPageCount = 2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) { page ->
                                    when (tabs[page]) {
                                        DialerTab.RECENTS -> RecentsTabContent(
                                            history = callHistory,
                                            summaryNotes = summaryNotes,
                                            hasCallLogPermission = hasCallLogPerm,
                                            onRequestPermissions = onRequestMissingPermissions,
                                            onCallNumber = onCallNumber,
                                            onOpenCallDetail = onOpenCallDetailFromHistory,
                                            onOpenProfile = { entry ->
                                                onOpenProfileForNumber(entry.number, entry.cachedName)
                                            },
                                            onLongPressEntry = { entry ->
                                                onOpenActionMenuForNumber(entry.number, entry.cachedName)
                                            }
                                        )
                                        DialerTab.CONTACTS -> ContactsTabContent(
                                            contacts = contacts,
                                            hasContactsPermission = hasContactsPerm,
                                            onRequestPermissions = onRequestMissingPermissions,
                                            onCallNumber = onCallNumber,
                                            onOpenProfile = onOpenProfileForContact,
                                            onLongPressContact = onOpenActionMenuForContact,
                                            onNewContact = {
                                                onOpenEditor(
                                                    ContactEditorDraft(
                                                        existingContact = null,
                                                        initialName = "",
                                                        initialPhone = ""
                                                    )
                                                )
                                            }
                                        )
                                        DialerTab.KEYPAD -> KeypadTabContent(
                                            dialDigits = dialDigits,
                                            contacts = contacts,
                                            onDigitClick = onDigitClick,
                                            onSelectSuggestion = onSelectSuggestion,
                                            onBackspace = onBackspace,
                                            onClearAll = onClearDialDigits,
                                            onCallClick = onCallNumber,
                                            onSaveNewContact = { typed ->
                                                onOpenEditor(
                                                    ContactEditorDraft(
                                                        existingContact = null,
                                                        initialName = "",
                                                        initialPhone = typed
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            // Soft dark gradient scrim behind dock so scrolling list text fades cleanly
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(114.dp)
                                    .background(BottomFadeScrim)
                            )

                            // Sleek iOS / ColorOS Smoked Pill Dock with fluid sliding indicator
                            val pageProgress = (
                                pagerState.currentPage + pagerState.currentPageOffsetFraction
                                ).coerceIn(0f, (tabs.size - 1).toFloat())

                            LiquidGlassBottomNavBar(
                                selectedTab = activeVisibleTab,
                                pageProgress = pageProgress,
                                onSelectTab = onSelectTab,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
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
                    }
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
                                initialPhone = actionMenuTarget.phoneNumber
                            )
                        )
                    },
                    onEditBeforeCall = onEditInKeypad,
                    onToggleFavorite = onToggleFavorite,
                    onToggleBlock = onToggleBlockNumber,
                    onDeleteContact = onDeleteContact
                )
            }
        }
    }
}

@Composable
private fun DialerTopBar(
    title: String,
    needsSetupAttention: Boolean,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Box(
            modifier = Modifier
                .size(42.dp)
                .bouncyGlowClick(
                    pressScale = 0.89f,
                    glowColor = GlassPalette.AccentGold,
                    shape = CircleShape,
                    onClick = onOpenSettings
                )
                .background(Color.White.copy(alpha = 0.14f), CircleShape)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.15f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_settings),
                contentDescription = "Settings",
                modifier = Modifier.size(21.dp),
                colorFilter = ColorFilter.tint(Color.White)
            )
            if (needsSetupAttention) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFBBF24))
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassBottomNavBar(
    selectedTab: DialerTab,
    pageProgress: Float,
    onSelectTab: (DialerTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(999.dp)
    val indicatorBrush = Brush.verticalGradient(
        colors = listOf(
            GlassPalette.AccentAmber.copy(alpha = 0.42f),
            GlassPalette.AccentCopper.copy(alpha = 0.28f)
        )
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(pillShape)
            .background(brush = PillDockBrush, shape = pillShape)
            .border(width = 1.1.dp, brush = PillDockBorder, shape = pillShape)
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        val tabWidth = maxWidth / 3f
        val indicatorOffsetX = tabWidth * pageProgress

        // Fluid sliding pill indicator driven continuously by pager offset
        Box(
            modifier = Modifier
                .offset(x = indicatorOffsetX)
                .width(tabWidth)
                .height(60.dp)
                .clip(pillShape)
                .background(indicatorBrush, pillShape)
                .border(0.9.dp, GlassPalette.AccentGold.copy(alpha = 0.48f), pillShape)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavTabItem(
                label = "Recents",
                iconRes = R.drawable.ic_recents,
                selected = selectedTab == DialerTab.RECENTS,
                onClick = { onSelectTab(DialerTab.RECENTS) },
                modifier = Modifier.weight(1f)
            )
            BottomNavTabItem(
                label = "Contacts",
                iconRes = R.drawable.ic_contacts,
                selected = selectedTab == DialerTab.CONTACTS,
                onClick = { onSelectTab(DialerTab.CONTACTS) },
                modifier = Modifier.weight(1f)
            )
            BottomNavTabItem(
                label = "Keypad",
                iconRes = R.drawable.ic_dialpad,
                selected = selectedTab == DialerTab.KEYPAD,
                onClick = { onSelectTab(DialerTab.KEYPAD) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BottomNavTabItem(
    label: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val itemShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .height(60.dp)
            .clip(itemShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                modifier = Modifier.size(21.dp),
                colorFilter = ColorFilter.tint(
                    if (selected) GlassPalette.AccentGoldSoft else Color.White.copy(alpha = 0.68f)
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
