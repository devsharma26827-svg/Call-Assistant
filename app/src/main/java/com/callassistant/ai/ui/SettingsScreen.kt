package com.callassistant.ai.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.data.model.AiAudioMode
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.CallScreeningEvent
import com.callassistant.ai.data.model.LlmProviderPreference
import com.callassistant.ai.shizuku.ShizukuBridgeUiState
import com.callassistant.ai.shizuku.ShizukuReadyState
import com.callassistant.ai.telecom.Phase1ReadinessState
import com.callassistant.ai.ui.theme.LiquidGlassActionPill
import com.callassistant.ai.ui.theme.LiquidGlassCard
import com.callassistant.ai.ui.theme.LiquidGlassPill
import com.callassistant.ai.ui.theme.OneDialerSearchOverlay
import com.callassistant.ai.ui.theme.OneDialerShapes
import com.callassistant.ai.ui.theme.OneDialerUiPrefs
import com.callassistant.ai.ui.theme.OneUIGroupCard
import com.callassistant.ai.ui.theme.OneUIGroupItemData
import com.callassistant.ai.ui.theme.OneUISubpage
import com.callassistant.ai.ui.theme.OneUISwitch
import com.callassistant.ai.ui.theme.RoundIconButton
import com.callassistant.ai.ui.theme.SearchMagnifierGlyph
import com.callassistant.ai.ui.theme.onePalette
import com.callassistant.ai.voice.BridgeConnectionStatus
import com.callassistant.voicecore.GeminiRotationSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsSubpage {
    MAIN,
    DISPLAY_EFFECTS,
    ANSWER_BUTTONS,
    DIALING_CALLS,
    BLOCKED_NUMBERS,
    VOICE_AI,
    SHIZUKU_AUDIO,
    ROLES_PERMISSIONS,
    API_CONTROL,
    SCREENING_LOG,
}

@Composable
fun SettingsScreen(
    readiness: Phase1ReadinessState,
    events: List<CallScreeningEvent>,
    assistantConfig: AssistantConfig,
    blockedNumbers: List<String> = emptyList(),
    bridgeStatus: BridgeConnectionStatus = BridgeConnectionStatus.DISCONNECTED,
    bridgeDetail: String = "",
    shizukuState: ShizukuBridgeUiState = ShizukuBridgeUiState(),
    geminiRotation: GeminiRotationSnapshot = GeminiRotationSnapshot(),
    kokoroStatus: String = "Optional offline voice",
    onBack: () -> Unit,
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
    onToggleBlockNumber: (String) -> Unit = {},
    onRefreshStatus: () -> Unit,
    onClearEvents: () -> Unit,
) {
    var activePage by remember { mutableStateOf(SettingsSubpage.MAIN) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(enabled = activePage != SettingsSubpage.MAIN || searchOpen) {
        when {
            searchOpen -> {
                searchOpen = false
                searchQuery = ""
            }
            activePage != SettingsSubpage.MAIN -> activePage = SettingsSubpage.MAIN
        }
    }

    AnimatedContent(
        targetState = activePage,
        transitionSpec = {
            fadeIn(tween(200, easing = FastOutSlowInEasing))
                .togetherWith(fadeOut(tween(150, easing = FastOutSlowInEasing)))
        },
        label = "settings_subpage_nav",
    ) { page ->
        when (page) {
            SettingsSubpage.MAIN -> MainSettingsPage(
                readiness = readiness,
                events = events,
                assistantConfig = assistantConfig,
                blockedNumbers = blockedNumbers,
                shizukuState = shizukuState,
                onBack = onBack,
                onOpenSearch = { searchOpen = true },
                onNavigate = { activePage = it },
                onRequestDialerRole = onRequestDialerRole,
                onRequestScreeningRole = onRequestScreeningRole,
                onRequestMissingPermissions = onRequestMissingPermissions,
            )

            SettingsSubpage.DISPLAY_EFFECTS -> DisplayEffectsSubpage(
                onBack = { activePage = SettingsSubpage.MAIN },
            )

            SettingsSubpage.ANSWER_BUTTONS -> AnswerButtonsSubpage(
                onBack = { activePage = SettingsSubpage.MAIN },
            )

            SettingsSubpage.DIALING_CALLS -> DialingCallsSubpage(
                onBack = { activePage = SettingsSubpage.MAIN },
            )

            SettingsSubpage.BLOCKED_NUMBERS -> BlockedNumbersSubpage(
                blockedNumbers = blockedNumbers,
                onToggleBlock = onToggleBlockNumber,
                onBack = { activePage = SettingsSubpage.MAIN },
            )

            SettingsSubpage.VOICE_AI -> VoiceAiSubpage(
                config = assistantConfig,
                onUpdateConfig = onUpdateConfig,
                onOpenApiControl = { activePage = SettingsSubpage.API_CONTROL },
                onRunVoiceAiSelfTest = onRunVoiceAiSelfTest,
                onBack = { activePage = SettingsSubpage.MAIN },
            )

            SettingsSubpage.SHIZUKU_AUDIO -> ShizukuAudioSubpage(
                config = assistantConfig,
                bridgeStatus = bridgeStatus,
                bridgeDetail = bridgeDetail,
                shizukuState = shizukuState,
                onUpdateConfig = onUpdateConfig,
                onTestVoipBridge = onTestVoipBridge,
                onGrantOrProbeShizuku = onGrantOrProbeShizuku,
                onEnableCarrierForwarding = onEnableCarrierForwarding,
                onDisableCarrierForwarding = onDisableCarrierForwarding,
                onBack = { activePage = SettingsSubpage.MAIN },
            )

            SettingsSubpage.ROLES_PERMISSIONS -> RolesPermissionsSubpage(
                readiness = readiness,
                onRequestScreeningRole = onRequestScreeningRole,
                onRequestDialerRole = onRequestDialerRole,
                onRequestMissingPermissions = onRequestMissingPermissions,
                onRequestBatteryExemption = onRequestBatteryExemption,
                onRefreshStatus = onRefreshStatus,
                onBack = { activePage = SettingsSubpage.MAIN },
            )

            SettingsSubpage.API_CONTROL -> ApiControlCenterScreen(
                config = assistantConfig,
                rotation = geminiRotation,
                bridgeStatus = bridgeStatus,
                bridgeDetail = bridgeDetail,
                kokoroStatus = kokoroStatus,
                onBack = { activePage = SettingsSubpage.MAIN },
                onUpdateConfig = onUpdateConfig,
                onResetGeminiCooldowns = onResetGeminiCooldowns,
                onTestVoipBridge = onTestVoipBridge,
                onCheckKokoroHealth = onCheckKokoroHealth,
            )

            SettingsSubpage.SCREENING_LOG -> ScreeningLogSubpage(
                events = events,
                onClearEvents = onClearEvents,
                onBack = { activePage = SettingsSubpage.MAIN },
            )
        }
    }

    val searchIndex = remember {
        listOf(
            Triple("Display & effects", "Theme, visual effects, edge glow", SettingsSubpage.DISPLAY_EFFECTS),
            Triple("Answer buttons", "2-button swipe or 1-button swipe", SettingsSubpage.ANSWER_BUTTONS),
            Triple("Dialing & calls", "Swipe to call, group calls, contact photos", SettingsSubpage.DIALING_CALLS),
            Triple("Blocked numbers", "Manage blocked callers", SettingsSubpage.BLOCKED_NUMBERS),
            Triple("Voice AI & 7s Auto-Pickup", "Gemini, Groq, greeting, delay timer", SettingsSubpage.VOICE_AI),
            Triple("API & Keys Control Center", "Gemini rotation, Deepgram, LiveKit, Kokoro", SettingsSubpage.API_CONTROL),
            Triple("Shizuku & Quiet Audio", "UID 2000 telephony, VoIP bridge, *61* CCF", SettingsSubpage.SHIZUKU_AUDIO),
            Triple("System Roles & Permissions", "Default dialer, screening role, battery", SettingsSubpage.ROLES_PERMISSIONS),
            Triple("Screening Detection Log", "Recent screening checks", SettingsSubpage.SCREENING_LOG),
        )
    }

    val matchingSettings = remember(searchQuery, searchIndex) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) searchIndex
        else searchIndex.filter { (t, s, _) -> t.lowercase().contains(q) || s.lowercase().contains(q) }
    }

    OneDialerSearchOverlay(
        visible = searchOpen,
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        hint = "Search settings",
        onDismiss = {
            searchOpen = false
            searchQuery = ""
        },
    ) {
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                OneUIGroupCard(
                    items = matchingSettings.map { (title, sub, dest) ->
                        OneUIGroupItemData(
                            title = title,
                            subtitle = sub,
                            onClick = {
                                searchOpen = false
                                searchQuery = ""
                                activePage = dest
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun MainSettingsPage(
    readiness: Phase1ReadinessState,
    events: List<CallScreeningEvent>,
    assistantConfig: AssistantConfig,
    blockedNumbers: List<String>,
    shizukuState: ShizukuBridgeUiState,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onNavigate: (SettingsSubpage) -> Unit,
    onRequestDialerRole: () -> Unit,
    onRequestScreeningRole: () -> Unit,
    onRequestMissingPermissions: () -> Unit,
) {
    val palette = MaterialTheme.onePalette

    val problems = buildList {
        if (!readiness.hasDialerRole && readiness.isDialerRoleAvailable) {
            add(
                OneUIGroupItemData(
                    title = "Not the default phone app",
                    subtitle = "Tap to set as default dialer for calls & glass call screen",
                    leading = { ProblemDot(palette.orange) },
                    onClick = onRequestDialerRole,
                )
            )
        }
        if (!readiness.hasCallScreeningRole && readiness.isCallScreeningRoleAvailable) {
            add(
                OneUIGroupItemData(
                    title = "Call screening paused",
                    subtitle = "Grant Caller ID & Spam role for background screening",
                    leading = { ProblemDot(palette.orange) },
                    onClick = onRequestScreeningRole,
                )
            )
        }
        if (readiness.missingRuntimePermissions.isNotEmpty()) {
            add(
                OneUIGroupItemData(
                    title = "${readiness.missingRuntimePermissions.size} permission(s) needed",
                    subtitle = "Phone, call log, contacts or microphone access",
                    leading = { ProblemDot(palette.error) },
                    onClick = onRequestMissingPermissions,
                )
            )
        }
    }

    val themeLabel = when (OneDialerUiPrefs.themeMode) {
        "light" -> "Light"
        "dark" -> "Dark"
        else -> "System"
    }
    val effectsLabel = when (OneDialerUiPrefs.visualEffects) {
        "reduced" -> "Reduced"
        "off" -> "Off"
        else -> "Full"
    }

    OneUISubpage(
        title = "Call settings",
        onBack = onBack,
        trailingAction = {
            RoundIconButton(onClick = onOpenSearch, contentDescription = "Search settings") {
                SearchMagnifierGlyph(color = palette.textPrimary, size = 21.dp)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (problems.isNotEmpty()) {
                item {
                    OneUIGroupCard(
                        headerTitle = "Needs attention",
                        items = problems,
                    )
                }
            }

            item {
                OneUIGroupCard(
                    items = listOf(
                        OneUIGroupItemData(
                            title = "Answer buttons",
                            subtitle = "Two swipe buttons or one swipe ball",
                            value = if (OneDialerUiPrefs.answerStyle == "one") "1 button" else "2 buttons",
                            onClick = { onNavigate(SettingsSubpage.ANSWER_BUTTONS) },
                        ),
                        OneUIGroupItemData(
                            title = "Dialing & call list",
                            subtitle = "Swipe to call, grouping, contact photos",
                            onClick = { onNavigate(SettingsSubpage.DIALING_CALLS) },
                        ),
                        OneUIGroupItemData(
                            title = "Blocked numbers",
                            subtitle = "Rejected before ringing",
                            value = blockedNumbers.size.toString(),
                            onClick = { onNavigate(SettingsSubpage.BLOCKED_NUMBERS) },
                        ),
                    ),
                )
            }

            item {
                OneUIGroupCard(
                    headerTitle = "Display & effects",
                    items = listOf(
                        OneUIGroupItemData(
                            title = "Theme",
                            value = themeLabel,
                            onClick = { onNavigate(SettingsSubpage.DISPLAY_EFFECTS) },
                        ),
                        OneUIGroupItemData(
                            title = "Reduce visual effects",
                            value = effectsLabel,
                            onClick = { onNavigate(SettingsSubpage.DISPLAY_EFFECTS) },
                        ),
                    ),
                )
            }

            item {
                val geminiCount = assistantConfig.activeGeminiKeys().size
                OneUIGroupCard(
                    headerTitle = "AI Call Assistant",
                    items = listOf(
                        OneUIGroupItemData(
                            title = "Voice AI & Auto-Pickup",
                            subtitle = "Automatic pickup, greeting & self-test",
                            value = if (assistantConfig.autoPickupEnabled) {
                                "On (${assistantConfig.normalizedDelaySeconds()}s)"
                            } else {
                                "Off"
                            },
                            onClick = { onNavigate(SettingsSubpage.VOICE_AI) },
                        ),
                        OneUIGroupItemData(
                            title = "API & Keys Control Center",
                            subtitle = "Unlimited Gemini rotation, Groq, Deepgram, LiveKit, Kokoro",
                            value = "$geminiCount Active",
                            onClick = { onNavigate(SettingsSubpage.API_CONTROL) },
                        ),
                        OneUIGroupItemData(
                            title = "Shizuku & Quiet Audio",
                            subtitle = "UID 2000 telephony TX/RX & carrier forwarding",
                            value = shizukuState.readyState.label,
                            onClick = { onNavigate(SettingsSubpage.SHIZUKU_AUDIO) },
                        ),
                        OneUIGroupItemData(
                            title = "Roles & Permissions",
                            subtitle = "System dialer, screening & battery exemption",
                            value = "${readiness.completedStepsCount}/${readiness.totalStepsCount}",
                            onClick = { onNavigate(SettingsSubpage.ROLES_PERMISSIONS) },
                        ),
                        OneUIGroupItemData(
                            title = "Screening Detection Log",
                            subtitle = "Incoming caller verification events",
                            value = events.size.toString(),
                            onClick = { onNavigate(SettingsSubpage.SCREENING_LOG) },
                        ),
                    ),
                )
            }
        }
    }
}

@Composable
private fun ProblemDot(color: Color) {
    Box(
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun DisplayEffectsSubpage(onBack: () -> Unit) {
    OneUISubpage(title = "Display & effects", onBack = onBack, scrollable = true) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            OneUIGroupCard(
                headerTitle = "Theme",
                items = listOf(
                    "dark" to "Dark",
                    "light" to "Light",
                    "system" to "Follow system",
                ).map { (key, label) ->
                    OneUIGroupItemData(
                        title = label,
                        trailing = { SelectionRadioDot(OneDialerUiPrefs.themeMode == key) },
                        onClick = { OneDialerUiPrefs.updateThemeMode(key) },
                    )
                },
            )

            OneUIGroupCard(
                headerTitle = "Reduce visual effects",
                items = listOf(
                    Triple("full", "Full", "Frosted ColorOS 17 call glass and glows"),
                    Triple("reduced", "Reduced", "Translucent smoke glass over flat surfaces"),
                    Triple("off", "Off", "Solid One UI fills with no blur"),
                ).map { (key, label, sub) ->
                    OneUIGroupItemData(
                        title = label,
                        subtitle = sub,
                        trailing = { SelectionRadioDot(OneDialerUiPrefs.visualEffects == key) },
                        onClick = { OneDialerUiPrefs.updateVisualEffects(key) },
                    )
                },
            )

            OneUIGroupCard(
                headerTitle = "Edge glow",
                items = listOf(
                    "soft" to "Soft (ColorOS 17 default)",
                    "classic" to "Classic",
                    "bold" to "Bold",
                ).map { (key, label) ->
                    OneUIGroupItemData(
                        title = label,
                        trailing = { SelectionRadioDot(OneDialerUiPrefs.glassStyle == key) },
                        onClick = { OneDialerUiPrefs.updateGlassStyle(key) },
                    )
                },
            )
        }
    }
}

@Composable
private fun AnswerButtonsSubpage(onBack: () -> Unit) {
    OneUISubpage(title = "Answer buttons", onBack = onBack, scrollable = true) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            OneUIGroupCard(
                headerTitle = "Incoming call style",
                items = listOf(
                    Triple("two", "Two buttons", "Decline on the left, Answer on the right"),
                    Triple("one", "One button", "Single center swipe ball"),
                ).map { (key, label, sub) ->
                    OneUIGroupItemData(
                        title = label,
                        subtitle = sub,
                        trailing = { SelectionRadioDot(OneDialerUiPrefs.answerStyle == key) },
                        onClick = { OneDialerUiPrefs.updateAnswerStyle(key) },
                    )
                },
            )

            if (OneDialerUiPrefs.answerStyle == "one") {
                OneUIGroupCard(
                    headerTitle = "One-button direction",
                    items = listOf(
                        OneUIGroupItemData(
                            title = "Swipe up to answer",
                            trailing = { SelectionRadioDot(OneDialerUiPrefs.answerDirection == "up") },
                            onClick = { OneDialerUiPrefs.updateAnswerDirection("up") },
                        ),
                        OneUIGroupItemData(
                            title = "Swipe down to answer",
                            trailing = { SelectionRadioDot(OneDialerUiPrefs.answerDirection == "down") },
                            onClick = { OneDialerUiPrefs.updateAnswerDirection("down") },
                        ),
                    ),
                )
            }
        }
    }
}

@Composable
private fun DialingCallsSubpage(onBack: () -> Unit) {
    OneUISubpage(title = "Dialing & call list", onBack = onBack, scrollable = true) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            OneUIGroupCard(
                headerTitle = "Calls & Contacts",
                items = listOf(
                    OneUIGroupItemData(
                        title = "Swipe to call or message",
                        subtitle = "Swipe right on a row to call, left to message",
                        trailing = {
                            OneUISwitch(
                                checked = OneDialerUiPrefs.swipeToCall,
                                onCheckedChange = { OneDialerUiPrefs.updateSwipeToCall(it) },
                            )
                        },
                        onClick = { OneDialerUiPrefs.updateSwipeToCall(!OneDialerUiPrefs.swipeToCall) },
                    ),
                    OneUIGroupItemData(
                        title = "Group by contact",
                        subtitle = "Combine same-day calls per caller",
                        trailing = {
                            OneUISwitch(
                                checked = OneDialerUiPrefs.groupByContact,
                                onCheckedChange = { OneDialerUiPrefs.updateGroupByContact(it) },
                            )
                        },
                        onClick = { OneDialerUiPrefs.updateGroupByContact(!OneDialerUiPrefs.groupByContact) },
                    ),
                    OneUIGroupItemData(
                        title = "Call button on rows",
                        subtitle = "Show quick green call button on recent rows",
                        trailing = {
                            OneUISwitch(
                                checked = OneDialerUiPrefs.rowCallButton,
                                onCheckedChange = { OneDialerUiPrefs.updateRowCallButton(it) },
                            )
                        },
                        onClick = { OneDialerUiPrefs.updateRowCallButton(!OneDialerUiPrefs.rowCallButton) },
                    ),
                    OneUIGroupItemData(
                        title = "Show contact photos",
                        trailing = {
                            OneUISwitch(
                                checked = OneDialerUiPrefs.showContactPhotos,
                                onCheckedChange = { OneDialerUiPrefs.updateShowContactPhotos(it) },
                            )
                        },
                        onClick = { OneDialerUiPrefs.updateShowContactPhotos(!OneDialerUiPrefs.showContactPhotos) },
                    ),
                    OneUIGroupItemData(
                        title = "Hide contact phone numbers",
                        subtitle = "Show call type instead of number for saved contacts",
                        trailing = {
                            OneUISwitch(
                                checked = OneDialerUiPrefs.hideContactNumbers,
                                onCheckedChange = { OneDialerUiPrefs.updateHideContactNumbers(it) },
                            )
                        },
                        onClick = { OneDialerUiPrefs.updateHideContactNumbers(!OneDialerUiPrefs.hideContactNumbers) },
                    ),
                    OneUIGroupItemData(
                        title = "Call screen button labels",
                        subtitle = "Show text labels under in-call buttons",
                        trailing = {
                            OneUISwitch(
                                checked = OneDialerUiPrefs.callButtonLabels,
                                onCheckedChange = { OneDialerUiPrefs.updateCallButtonLabels(it) },
                            )
                        },
                        onClick = { OneDialerUiPrefs.updateCallButtonLabels(!OneDialerUiPrefs.callButtonLabels) },
                    ),
                ),
            )
        }
    }
}

@Composable
private fun BlockedNumbersSubpage(
    blockedNumbers: List<String>,
    onToggleBlock: (String) -> Unit,
    onBack: () -> Unit,
) {
    OneUISubpage(title = "Blocked numbers", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (blockedNumbers.isEmpty()) {
                item {
                    OneUIGroupCard(
                        items = listOf(
                            OneUIGroupItemData(
                                title = "No blocked numbers",
                                subtitle = "Long-press a contact or call to block it",
                            )
                        ),
                    )
                }
            } else {
                item {
                    OneUIGroupCard(
                        headerTitle = "${blockedNumbers.size} blocked",
                        items = blockedNumbers.map { num ->
                            OneUIGroupItemData(
                                title = num,
                                value = "Unblock",
                                onClick = { onToggleBlock(num) },
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceAiSubpage(
    config: AssistantConfig,
    onUpdateConfig: ((AssistantConfig) -> AssistantConfig) -> Unit,
    onOpenApiControl: () -> Unit,
    onRunVoiceAiSelfTest: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val fieldColors = settingsFieldColors()

    OneUISubpage(title = "Voice AI & Auto-Pickup", onBack = onBack, scrollable = true) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            OneUIGroupCard(
                headerTitle = "Auto-pickup",
                items = listOf(
                    OneUIGroupItemData(
                        title = "All-caller auto-pickup",
                        subtitle = if (config.autoPickupEnabled) {
                            "Answers automatically after ${config.normalizedDelaySeconds()} seconds"
                        } else {
                            "Paused · Manual answer only"
                        },
                        trailing = {
                            OneUISwitch(
                                checked = config.autoPickupEnabled,
                                onCheckedChange = { enabled -> onUpdateConfig { it.copy(autoPickupEnabled = enabled) } },
                            )
                        },
                        onClick = { onUpdateConfig { it.copy(autoPickupEnabled = !it.autoPickupEnabled) } },
                    ),
                    OneUIGroupItemData(
                        title = "Pickup delay",
                        subtitle = "Rings normally before AI picks up",
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LiquidGlassActionPill(
                                    text = "-1s",
                                    onClick = {
                                        onUpdateConfig {
                                            it.copy(autoPickupDelaySeconds = (it.normalizedDelaySeconds() - 1).coerceAtLeast(3))
                                        }
                                    },
                                )
                                Text(
                                    text = "${config.normalizedDelaySeconds()}s",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                LiquidGlassActionPill(
                                    text = "+1s",
                                    onClick = {
                                        onUpdateConfig {
                                            it.copy(autoPickupDelaySeconds = (it.normalizedDelaySeconds() + 1).coerceAtMost(14))
                                        }
                                    },
                                    accentColor = palette.green,
                                )
                            }
                        },
                    ),
                    OneUIGroupItemData(
                        title = "Speak pre-greeting on pickup",
                        subtitle = if (config.speakGreetingOnAutoPickup) {
                            "Speaks intro immediately when call connects"
                        } else {
                            "Waits for caller's hello first"
                        },
                        trailing = {
                            OneUISwitch(
                                checked = config.speakGreetingOnAutoPickup,
                                onCheckedChange = { enabled ->
                                    onUpdateConfig { it.copy(speakGreetingOnAutoPickup = enabled) }
                                },
                            )
                        },
                        onClick = {
                            onUpdateConfig { it.copy(speakGreetingOnAutoPickup = !it.speakGreetingOnAutoPickup) }
                        },
                    ),
                ),
            )

            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "AI Persona & Engine",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LlmProviderPreference.entries.forEach { provider ->
                            val selected = config.preferredProvider == provider
                            val shortLabel = when (provider) {
                                LlmProviderPreference.AUTO -> "Auto"
                                LlmProviderPreference.GEMINI -> "Gemini"
                                LlmProviderPreference.GROQ -> "Groq"
                                LlmProviderPreference.OFFLINE -> "Offline"
                            }
                            LiquidGlassActionPill(
                                text = shortLabel,
                                onClick = { onUpdateConfig { it.copy(preferredProvider = provider) } },
                                modifier = Modifier.weight(1f),
                                accentColor = if (selected) palette.green else palette.pill,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = config.ownerName,
                        onValueChange = { value -> onUpdateConfig { it.copy(ownerName = value) } },
                        label = { Text("Your Name / Title") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = fieldColors,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("Aoede", "Cleo", "Kore", "Puck").forEach { voice ->
                            val selected = config.geminiVoiceName.equals(voice, ignoreCase = true)
                            LiquidGlassActionPill(
                                text = voice,
                                onClick = { onUpdateConfig { it.copy(geminiVoiceName = voice) } },
                                modifier = Modifier.weight(1f),
                                accentColor = if (selected) palette.green else palette.pill,
                            )
                        }
                    }

                    if (config.speakGreetingOnAutoPickup) {
                        OutlinedTextField(
                            value = config.greetingMessage,
                            onValueChange = { value -> onUpdateConfig { it.copy(greetingMessage = value) } },
                            label = { Text("Auto-Pickup AI Greeting") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            maxLines = 3,
                            colors = fieldColors,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiquidGlassActionPill(
                            text = "Manage APIs",
                            onClick = onOpenApiControl,
                            modifier = Modifier.weight(1f),
                        )
                        LiquidGlassActionPill(
                            text = "Test AI Voice",
                            onClick = onRunVoiceAiSelfTest,
                            modifier = Modifier.weight(1f),
                            accentColor = palette.green,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShizukuAudioSubpage(
    config: AssistantConfig,
    bridgeStatus: BridgeConnectionStatus,
    bridgeDetail: String,
    shizukuState: ShizukuBridgeUiState,
    onUpdateConfig: ((AssistantConfig) -> AssistantConfig) -> Unit,
    onTestVoipBridge: () -> Unit,
    onGrantOrProbeShizuku: () -> Unit,
    onEnableCarrierForwarding: () -> Unit,
    onDisableCarrierForwarding: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val fieldColors = settingsFieldColors()

    OneUISubpage(title = "Shizuku & Quiet Audio", onBack = onBack, scrollable = true) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            OneUIGroupCard(
                headerTitle = "AI call audio mode",
                items = AiAudioMode.entries.map { mode ->
                    OneUIGroupItemData(
                        title = mode.label,
                        subtitle = mode.subtitle,
                        trailing = { SelectionRadioDot(config.aiAudioMode == mode) },
                        onClick = { onUpdateConfig { it.copy(aiAudioMode = mode) } },
                    )
                },
            )

            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Shizuku Direct Telephony",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        LiquidGlassPill(
                            text = shizukuState.readyState.label,
                            accentColor = if (shizukuState.readyState == ShizukuReadyState.READY_UID_2000) {
                                palette.green
                            } else {
                                palette.orange
                            },
                        )
                    }
                    Text(
                        text = shizukuState.probeDetail,
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                    )
                    LiquidGlassActionPill(
                        text = when (shizukuState.readyState) {
                            ShizukuReadyState.NOT_INSTALLED -> "Install Shizuku"
                            ShizukuReadyState.NOT_RUNNING -> "Open Shizuku"
                            ShizukuReadyState.PERMISSION_REQUIRED -> "Grant Shizuku Access"
                            ShizukuReadyState.READY_UID_2000 -> "Re-Probe Telephony TX"
                        },
                        onClick = onGrantOrProbeShizuku,
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = palette.green,
                    )
                }
            }

            OneUIGroupCard(
                headerTitle = "Audio & Spam Guards",
                items = listOf(
                    OneUIGroupItemData(
                        title = "Silence AI voice on phone",
                        subtitle = "Mutes AI audio in earpiece until Take Over Call",
                        trailing = {
                            OneUISwitch(
                                checked = config.muteAiOnOwnerPhone,
                                onCheckedChange = { enabled -> onUpdateConfig { it.copy(muteAiOnOwnerPhone = enabled) } },
                            )
                        },
                        onClick = { onUpdateConfig { it.copy(muteAiOnOwnerPhone = !it.muteAiOnOwnerPhone) } },
                    ),
                    OneUIGroupItemData(
                        title = "Auto spam / fraud guard",
                        trailing = {
                            OneUISwitch(
                                checked = config.autoSpamGuardEnabled,
                                onCheckedChange = { enabled -> onUpdateConfig { it.copy(autoSpamGuardEnabled = enabled) } },
                            )
                        },
                        onClick = { onUpdateConfig { it.copy(autoSpamGuardEnabled = !it.autoSpamGuardEnabled) } },
                    ),
                    OneUIGroupItemData(
                        title = "Extract action reminders",
                        trailing = {
                            OneUISwitch(
                                checked = config.autoExtractReminders,
                                onCheckedChange = { enabled -> onUpdateConfig { it.copy(autoExtractReminders = enabled) } },
                            )
                        },
                        onClick = { onUpdateConfig { it.copy(autoExtractReminders = !it.autoExtractReminders) } },
                    ),
                ),
            )

            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "VoIP Bridge & Carrier CCF",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        LiquidGlassPill(
                            text = bridgeStatus.label,
                            accentColor = if (bridgeStatus == BridgeConnectionStatus.CONNECTED) palette.green else palette.textSecondary,
                        )
                    }
                    if (bridgeDetail.isNotBlank()) {
                        Text(text = bridgeDetail, fontSize = 12.5.sp, color = palette.textSecondary)
                    }
                    OutlinedTextField(
                        value = config.voipBridgeWsUrl,
                        onValueChange = { value -> onUpdateConfig { it.copy(voipBridgeWsUrl = value) } },
                        label = { Text("VoIP Bridge WebSocket URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    LiquidGlassActionPill(
                        text = "Test VoIP Bridge",
                        onClick = onTestVoipBridge,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = config.aiForwardNumber,
                        onValueChange = { value -> onUpdateConfig { it.copy(aiForwardNumber = value) } },
                        label = { Text("Carrier CCF AI Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiquidGlassActionPill(
                            text = "Setup *61* CCF",
                            onClick = onEnableCarrierForwarding,
                            modifier = Modifier.weight(1f),
                            accentColor = palette.green,
                        )
                        LiquidGlassActionPill(
                            text = "Clear ##002#",
                            onClick = onDisableCarrierForwarding,
                            modifier = Modifier.weight(1f),
                            accentColor = palette.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RolesPermissionsSubpage(
    readiness: Phase1ReadinessState,
    onRequestScreeningRole: () -> Unit,
    onRequestDialerRole: () -> Unit,
    onRequestMissingPermissions: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onRefreshStatus: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val progress = readiness.completedStepsCount.toFloat() / readiness.totalStepsCount.toFloat()

    OneUISubpage(
        title = "Roles & permissions",
        onBack = onBack,
        trailingAction = {
            LiquidGlassActionPill(text = "Refresh", onClick = onRefreshStatus)
        },
        scrollable = true,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "System Readiness",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        LiquidGlassPill(
                            text = "${readiness.completedStepsCount}/${readiness.totalStepsCount}",
                            accentColor = if (readiness.isFullPhase1Complete) palette.green else palette.orange,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(OneDialerShapes.Round),
                        color = if (readiness.isFullPhase1Complete) palette.green else palette.orange,
                        trackColor = palette.pill,
                    )
                }
            }

            OneUIGroupCard(
                headerTitle = "System roles",
                items = listOf(
                    OneUIGroupItemData(
                        title = "Default Phone App",
                        subtitle = "Required for call screen & telecom management",
                        value = if (readiness.hasDialerRole) "Active" else "Set",
                        onClick = if (!readiness.hasDialerRole && readiness.isDialerRoleAvailable) onRequestDialerRole else null,
                    ),
                    OneUIGroupItemData(
                        title = "Caller ID & Spam",
                        subtitle = "Enables background CallScreeningService",
                        value = if (readiness.hasCallScreeningRole) "Active" else "Set",
                        onClick = if (!readiness.hasCallScreeningRole && readiness.isCallScreeningRoleAvailable) onRequestScreeningRole else null,
                    ),
                    OneUIGroupItemData(
                        title = "Ignore battery optimizations",
                        subtitle = "Keeps call detection & 7s timer reliable",
                        value = if (readiness.isIgnoringBatteryOptimizations) "Exempt" else "Set",
                        onClick = if (!readiness.isIgnoringBatteryOptimizations) onRequestBatteryExemption else null,
                    ),
                ),
            )

            OneUIGroupCard(
                headerTitle = "Runtime permissions",
                items = readiness.permissions.map { item ->
                    OneUIGroupItemData(
                        title = item.label,
                        subtitle = item.description,
                        value = if (item.isGranted) "Granted" else "Pending",
                        onClick = if (!item.isGranted) onRequestMissingPermissions else null,
                    )
                },
            )
        }
    }
}

@Composable
private fun ApiControlCenterScreen(
    config: AssistantConfig,
    rotation: GeminiRotationSnapshot,
    bridgeStatus: BridgeConnectionStatus,
    bridgeDetail: String,
    kokoroStatus: String,
    onBack: () -> Unit,
    onUpdateConfig: ((AssistantConfig) -> AssistantConfig) -> Unit,
    onResetGeminiCooldowns: () -> Unit,
    onTestVoipBridge: () -> Unit,
    onCheckKokoroHealth: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val fieldColors = settingsFieldColors()
    var revealKeys by remember { mutableStateOf(false) }
    val visual = if (revealKeys) VisualTransformation.None else PasswordVisualTransformation()

    OneUISubpage(
        title = "API & Keys Control",
        onBack = onBack,
        trailingAction = {
            LiquidGlassActionPill(
                text = if (revealKeys) "Mask" else "Show",
                onClick = { revealKeys = !revealKeys },
            )
        },
        scrollable = true,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LiquidGlassCard {
                val slots = config.allGeminiSlots()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Gemini Key Rotation (${slots.size})",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        LiquidGlassPill(text = rotation.activeProviderLabel, accentColor = palette.green)
                    }
                    Text(
                        text = "Round-robin failover: Key #1 -> #2 -> ... -> #${slots.size} -> #1; Groq/Edge runs only if all keys fail (${rotation.lastEvent}).",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                    )
                    slots.forEachIndexed { idx, slotValue ->
                        OutlinedTextField(
                            value = slotValue,
                            onValueChange = { v -> onUpdateConfig { it.withGeminiSlotUpdated(idx, v) } },
                            label = { Text("Gemini API Key #${idx + 1}") },
                            visualTransformation = visual,
                            singleLine = true,
                            trailingIcon = if (idx >= 3) {
                                {
                                    TextButton(
                                        onClick = { onUpdateConfig { it.withRemovedExtraGeminiSlot(idx) } },
                                    ) {
                                        Text(
                                            text = "Remove",
                                            fontSize = 11.sp,
                                            color = palette.textSecondary,
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors,
                        )
                    }
                    LiquidGlassActionPill(
                        text = "+ Add API (Key #${slots.size + 1})",
                        onClick = { onUpdateConfig { it.withAddedGeminiSlot() } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LiquidGlassActionPill(
                        text = "Reset Gemini Key Cooldowns",
                        onClick = onResetGeminiCooldowns,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Groq Fallback & Deepgram STT",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    OutlinedTextField(
                        value = config.groqApiKey,
                        onValueChange = { v -> onUpdateConfig { it.copy(groqApiKey = v) } },
                        label = { Text("Groq Fallback API Key") },
                        visualTransformation = visual,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    OutlinedTextField(
                        value = config.deepgramApiKey,
                        onValueChange = { v -> onUpdateConfig { it.copy(deepgramApiKey = v) } },
                        label = { Text("Deepgram STT API Key") },
                        visualTransformation = visual,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                }
            }

            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "LiveKit & Kokoro Offline TTS",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        LiquidGlassPill(
                            text = bridgeStatus.label,
                            accentColor = if (bridgeStatus == BridgeConnectionStatus.CONNECTED) palette.green else palette.textSecondary,
                        )
                    }
                    OutlinedTextField(
                        value = config.livekitUrl,
                        onValueChange = { v -> onUpdateConfig { it.copy(livekitUrl = v) } },
                        label = { Text("LiveKit URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    OutlinedTextField(
                        value = config.livekitApiKey,
                        onValueChange = { v -> onUpdateConfig { it.copy(livekitApiKey = v) } },
                        label = { Text("LiveKit API Key") },
                        visualTransformation = visual,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    OutlinedTextField(
                        value = config.livekitApiSecret,
                        onValueChange = { v -> onUpdateConfig { it.copy(livekitApiSecret = v) } },
                        label = { Text("LiveKit API Secret") },
                        visualTransformation = visual,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    OutlinedTextField(
                        value = config.voipBridgeWsUrl,
                        onValueChange = { v -> onUpdateConfig { it.copy(voipBridgeWsUrl = v) } },
                        label = { Text("Agent Bridge WebSocket URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    if (bridgeDetail.isNotBlank()) {
                        Text(text = bridgeDetail, fontSize = 12.5.sp, color = palette.textSecondary)
                    }
                    LiquidGlassActionPill(
                        text = "Test LiveKit / Bridge",
                        onClick = onTestVoipBridge,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HorizontalDivider(color = palette.divider)
                    OutlinedTextField(
                        value = config.kokoroTtsUrl,
                        onValueChange = { v -> onUpdateConfig { it.copy(kokoroTtsUrl = v) } },
                        label = { Text("Kokoro-82M Offline TTS URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors,
                    )
                    Text(text = "Status: $kokoroStatus", fontSize = 12.5.sp, color = palette.textSecondary)
                    LiquidGlassActionPill(
                        text = "Check Kokoro Offline TTS",
                        onClick = onCheckKokoroHealth,
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = palette.green,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreeningLogSubpage(
    events: List<CallScreeningEvent>,
    onClearEvents: () -> Unit,
    onBack: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val formatter = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()) }

    OneUISubpage(
        title = "Screening log",
        onBack = onBack,
        trailingAction = {
            if (events.isNotEmpty()) {
                LiquidGlassActionPill(text = "Clear", onClick = onClearEvents, accentColor = palette.error)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (events.isEmpty()) {
                item {
                    OneUIGroupCard(
                        items = listOf(
                            OneUIGroupItemData(
                                title = "No screening events",
                                subtitle = "Incoming call verifications will appear here",
                            )
                        ),
                    )
                }
            } else {
                items(events, key = { it.id }) { event ->
                    LiquidGlassCard(contentPadding = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = event.contactName?.let { "$it • ${event.phoneNumber}" } ?: event.phoneNumber,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                LiquidGlassPill(text = event.direction.name, accentColor = palette.textSecondary)
                            }
                            Text(
                                text = "${formatter.format(Date(event.timestampMillis))} • ${event.presentationLabel}",
                                fontSize = 13.sp,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = "${event.verificationStatus} • ${event.screeningAction}",
                                fontSize = 13.sp,
                                color = palette.textSecondary,
                            )
                            LiquidGlassPill(text = event.securityStatus, accentColor = palette.green)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionRadioDot(selected: Boolean) {
    val palette = MaterialTheme.onePalette
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 6.dp else 1.5.dp,
                color = if (selected) palette.accent else palette.textTertiary,
                shape = CircleShape,
            ),
    )
}

@Composable
private fun settingsFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.onePalette.green,
    unfocusedBorderColor = MaterialTheme.onePalette.divider,
    focusedTextColor = MaterialTheme.onePalette.textPrimary,
    unfocusedTextColor = MaterialTheme.onePalette.textPrimary,
    focusedLabelColor = MaterialTheme.onePalette.green,
    unfocusedLabelColor = MaterialTheme.onePalette.textSecondary,
    cursorColor = MaterialTheme.onePalette.green,
)
