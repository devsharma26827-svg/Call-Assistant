package com.callassistant.ai.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callassistant.ai.R
import com.callassistant.ai.data.model.AiAudioMode
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.CallScreeningEvent
import com.callassistant.ai.data.model.LlmProviderPreference
import com.callassistant.ai.shizuku.ShizukuBridgeUiState
import com.callassistant.ai.shizuku.ShizukuReadyState
import com.callassistant.ai.telecom.PermissionStatusItem
import com.callassistant.ai.telecom.Phase1ReadinessState
import com.callassistant.ai.ui.theme.GlassPalette
import com.callassistant.ai.ui.theme.LiquidGlassActionPill
import com.callassistant.ai.ui.theme.LiquidGlassCard
import com.callassistant.ai.ui.theme.LiquidGlassPill
import com.callassistant.ai.ui.theme.bouncyGlowClick
import com.callassistant.ai.ui.theme.smokeGlassSurface
import com.callassistant.ai.voice.BridgeConnectionStatus
import com.callassistant.voicecore.GeminiRotationSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    readiness: Phase1ReadinessState,
    events: List<CallScreeningEvent>,
    assistantConfig: AssistantConfig,
    bridgeStatus: BridgeConnectionStatus = BridgeConnectionStatus.DISCONNECTED,
    bridgeDetail: String = "",
    shizukuState: ShizukuBridgeUiState = ShizukuBridgeUiState(),
    geminiRotation: GeminiRotationSnapshot = GeminiRotationSnapshot(),
    kokoroStatus: String = "Optional offline voice",
    onBack: () -> Unit,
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
    onRefreshStatus: () -> Unit,
    onClearEvents: () -> Unit
) {
    var showApiControlCenter by remember { mutableStateOf(false) }

    BackHandler(enabled = showApiControlCenter) {
        showApiControlCenter = false
    }

    AnimatedContent(
        targetState = showApiControlCenter,
        transitionSpec = {
            fadeIn(tween(200, easing = FastOutSlowInEasing))
                .togetherWith(fadeOut(tween(150, easing = FastOutSlowInEasing)))
        },
        label = "settings_api_control_switch"
    ) { inApiControl ->
        if (inApiControl) {
            ApiControlCenterScreen(
                config = assistantConfig,
                rotation = geminiRotation,
                bridgeStatus = bridgeStatus,
                bridgeDetail = bridgeDetail,
                kokoroStatus = kokoroStatus,
                onBack = { showApiControlCenter = false },
                onUpdateConfig = onUpdateConfig,
                onResetGeminiCooldowns = onResetGeminiCooldowns,
                onTestVoipBridge = onTestVoipBridge,
                onCheckKokoroHealth = onCheckKokoroHealth
            )
            return@AnimatedContent
        }

    Column(modifier = Modifier.fillMaxSize()) {
        // Liquid Glass Settings Header
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 26.dp,
            tintAlpha = 0.14f,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .bouncyGlowClick(
                                pressScale = 0.89f,
                                glowColor = Color.White,
                                shape = CircleShape,
                                onClick = onBack
                            )
                            .smokeGlassSurface(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_back),
                            contentDescription = "Back to Dialer",
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(GlassPalette.TextWhite)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assistant Settings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = GlassPalette.TextWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Roles, Permissions & Call Logs",
                            style = MaterialTheme.typography.labelSmall,
                            color = GlassPalette.TextAsh,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                LiquidGlassActionPill(
                    text = "Refresh",
                    onClick = onRefreshStatus,
                    accentColor = GlassPalette.CharcoalPillActive
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ApiControlLauncherCard(
                    config = assistantConfig,
                    onOpenApiControl = { showApiControlCenter = true }
                )
            }

            item {
                ReadinessSummaryCard(readiness = readiness)
            }

            item {
                SystemRolesCard(
                    readiness = readiness,
                    onRequestScreeningRole = onRequestScreeningRole,
                    onRequestDialerRole = onRequestDialerRole
                )
            }

            item {
                PermissionsAndSafeguardsCard(
                    readiness = readiness,
                    onRequestMissingPermissions = onRequestMissingPermissions,
                    onOpenOverlaySettings = onOpenOverlaySettings,
                    onRequestBatteryExemption = onRequestBatteryExemption
                )
            }

            item {
                LiquidGlassCard(tintAlpha = 0.12f) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "3. Phase 2: Floating Call Overlay",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Test the draggable Liquid Glass floating overlay with Live Text Box and animated Take from AI / Handover to AI toggle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LiquidGlassActionPill(
                            text = if (readiness.hasOverlayPermission) {
                                "Launch Floating Overlay Preview"
                            } else {
                                "Grant Overlay Permission First"
                            },
                            onClick = if (readiness.hasOverlayPermission) onPreviewOverlay else onOpenOverlaySettings,
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = GlassPalette.CallGreen
                        )
                    }
                }
            }

            item {
                Phase3VoiceConfigCard(
                    config = assistantConfig,
                    onUpdateConfig = onUpdateConfig,
                    onOpenApiControl = { showApiControlCenter = true },
                    onRunVoiceAiSelfTest = onRunVoiceAiSelfTest
                )
            }

            item {
                Phase4VoipBridgeCard(
                    config = assistantConfig,
                    bridgeStatus = bridgeStatus,
                    bridgeDetail = bridgeDetail,
                    shizukuState = shizukuState,
                    onUpdateConfig = onUpdateConfig,
                    onTestVoipBridge = onTestVoipBridge,
                    onGrantOrProbeShizuku = onGrantOrProbeShizuku,
                    onEnableCarrierForwarding = onEnableCarrierForwarding,
                    onDisableCarrierForwarding = onDisableCarrierForwarding
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Screening Detection Log (${events.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    if (events.isNotEmpty()) {
                        LiquidGlassActionPill(
                            text = "Clear",
                            onClick = onClearEvents,
                            accentColor = Color(0xFFFCA5A5)
                        )
                    }
                }
            }

            if (events.isEmpty()) {
                item {
                    LiquidGlassCard(tintAlpha = 0.08f) {
                        Text(
                            text = "No screening events recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                }
            } else {
                items(events, key = { it.id }) { event ->
                    ScreeningEventCard(event = event)
                }
            }
        }
    }
    }
}

@Composable
private fun ApiControlLauncherCard(
    config: AssistantConfig,
    onOpenApiControl: () -> Unit
) {
    val geminiCount = config.activeGeminiKeys().size
    LiquidGlassCard(tintAlpha = 0.14f) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "API & Voice Stack Control",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                LiquidGlassPill(
                    text = "Module Active",
                    accentColor = GlassPalette.AccentEmerald
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Configure 3-Key Gemini rotation, Groq backup, Deepgram STT ($200 free), LiveKit WebRTC, and Kokoro offline TTS.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassPill(
                    text = "Gemini: $geminiCount/3",
                    accentColor = if (geminiCount > 0) GlassPalette.AccentGold else GlassPalette.AccentGoldSoft
                )
                LiquidGlassPill(
                    text = "Groq: ${if (config.groqApiKey.isNotBlank()) "Set" else "Off"}",
                    accentColor = if (config.groqApiKey.isNotBlank()) GlassPalette.AccentEmerald else Color.White.copy(alpha = 0.5f)
                )
                LiquidGlassPill(
                    text = "Deepgram: ${if (config.deepgramApiKey.isNotBlank()) "Set" else "Off"}",
                    accentColor = if (config.deepgramApiKey.isNotBlank()) GlassPalette.AccentGold else Color.White.copy(alpha = 0.5f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            LiquidGlassActionPill(
                text = "Open API & Keys Control Center",
                onClick = onOpenApiControl,
                modifier = Modifier.fillMaxWidth(),
                accentColor = GlassPalette.AccentGold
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
    onCheckKokoroHealth: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = GlassPalette.AccentGold,
        unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White.copy(alpha = 0.92f),
        focusedLabelColor = GlassPalette.AccentGold,
        unfocusedLabelColor = Color.White.copy(alpha = 0.62f),
        cursorColor = GlassPalette.AccentGold
    )
    var revealKeys by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 26.dp,
            tintAlpha = 0.14f,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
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
                            contentDescription = "Back to Settings",
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(Color.White)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "API & Voice Control",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "3-Key Gemini • Groq • Deepgram • LiveKit • Kokoro",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                LiquidGlassActionPill(
                    text = if (revealKeys) "Mask" else "Show",
                    onClick = { revealKeys = !revealKeys },
                    accentColor = GlassPalette.AccentGold
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LiquidGlassCard(tintAlpha = 0.14f) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "1. Gemini 3-Key Rotation",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            LiquidGlassPill(
                                text = rotation.activeProviderLabel,
                                accentColor = GlassPalette.AccentEmerald
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Automatic failover: Key #1 -> Key #2 -> Key #3 -> Groq -> Offline (${rotation.lastEvent}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        val visual = if (revealKeys) androidx.compose.ui.text.input.VisualTransformation.None
                        else PasswordVisualTransformation()

                        OutlinedTextField(
                            value = config.geminiApiKey,
                            onValueChange = { v -> onUpdateConfig { it.copy(geminiApiKey = v) } },
                            label = { Text("Gemini API Key #1 (Primary)") },
                            visualTransformation = visual,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = config.geminiApiKey2,
                            onValueChange = { v -> onUpdateConfig { it.copy(geminiApiKey2 = v) } },
                            label = { Text("Gemini API Key #2 (Backup on 429 Limit)") },
                            visualTransformation = visual,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = config.geminiApiKey3,
                            onValueChange = { v -> onUpdateConfig { it.copy(geminiApiKey3 = v) } },
                            label = { Text("Gemini API Key #3 (3rd Backup)") },
                            visualTransformation = visual,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Gemini Live Voice Persona",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Aoede", "Cleo", "Kore", "Puck", "Charon").forEach { voice ->
                                val selected = config.geminiVoiceName.equals(voice, ignoreCase = true)
                                LiquidGlassActionPill(
                                    text = voice,
                                    onClick = { onUpdateConfig { it.copy(geminiVoiceName = voice) } },
                                    modifier = Modifier.weight(1f),
                                    accentColor = if (selected) GlassPalette.AccentGold else Color.White.copy(alpha = 0.45f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        LiquidGlassActionPill(
                            text = "Reset Gemini Key Cooldowns",
                            onClick = onResetGeminiCooldowns,
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = GlassPalette.AccentGoldSoft
                        )
                    }
                }
            }

            item {
                val visual = if (revealKeys) androidx.compose.ui.text.input.VisualTransformation.None
                else PasswordVisualTransformation()
                LiquidGlassCard(tintAlpha = 0.13f) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "2. Groq Fallback + Deepgram Caller STT",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "If all 3 Gemini keys hit quota limits, replies auto-shift to Groq. Deepgram converts caller speech with $200 free tier.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = config.groqApiKey,
                            onValueChange = { v -> onUpdateConfig { it.copy(groqApiKey = v) } },
                            label = { Text("Groq Fallback API Key (Free Tier)") },
                            visualTransformation = visual,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = config.deepgramApiKey,
                            onValueChange = { v -> onUpdateConfig { it.copy(deepgramApiKey = v) } },
                            label = { Text("Deepgram STT API Key ($200 Free Credit)") },
                            visualTransformation = visual,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                    }
                }
            }

            item {
                LiquidGlassCard(tintAlpha = 0.13f) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "3. LiveKit & Kokoro Offline TTS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            LiquidGlassPill(
                                text = bridgeStatus.label,
                                accentColor = if (bridgeStatus == BridgeConnectionStatus.CONNECTED) GlassPalette.AccentEmerald else GlassPalette.AccentGoldSoft
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = config.livekitUrl,
                            onValueChange = { v -> onUpdateConfig { it.copy(livekitUrl = v) } },
                            label = { Text("LiveKit URL (wss://your-app.livekit.cloud)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = config.voipBridgeWsUrl,
                            onValueChange = { v -> onUpdateConfig { it.copy(voipBridgeWsUrl = v) } },
                            label = { Text("Agent Bridge WebSocket URL (ws://...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                        if (bridgeDetail.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = bridgeDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LiquidGlassActionPill(
                            text = "Test LiveKit / Bridge Connection",
                            onClick = onTestVoipBridge,
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = GlassPalette.AccentGold
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = config.kokoroTtsUrl,
                            onValueChange = { v -> onUpdateConfig { it.copy(kokoroTtsUrl = v) } },
                            label = { Text("Kokoro-82M Offline TTS URL (http://...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Status: $kokoroStatus",
                            style = MaterialTheme.typography.labelSmall,
                            color = GlassPalette.AccentGoldSoft
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LiquidGlassActionPill(
                            text = "Check Kokoro Offline TTS",
                            onClick = onCheckKokoroHealth,
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = GlassPalette.AccentEmerald
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessSummaryCard(readiness: Phase1ReadinessState) {
    val progress = readiness.completedStepsCount.toFloat() / readiness.totalStepsCount.toFloat()
    val statusText = when {
        readiness.isFullPhase1Complete && readiness.isIgnoringBatteryOptimizations ->
            "Phase 1 Complete (5/5) — Ready to Screen Calls"
        readiness.isFullPhase1Complete ->
            "Phase 1 Complete (4/5) • Tap 'Exempt' on Battery Optimization below for 5/5"
        readiness.isCallDetectionReady ->
            "Call Screening Active (Dialer Role Optional)"
        else ->
            "Setup Required — Grant Roles & Permissions"
    }
    val badgeColor = when {
        readiness.isFullPhase1Complete -> GlassPalette.PhoneGreen
        readiness.isCallDetectionReady -> GlassPalette.SectionMist
        else -> GlassPalette.AlertCoral
    }

    LiquidGlassCard(tintAlpha = 0.14f) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "System Readiness",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                LiquidGlassPill(
                    text = "${readiness.completedStepsCount}/${readiness.totalStepsCount}",
                    accentColor = badgeColor
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = badgeColor,
                    trackColor = Color.Transparent
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = badgeColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SystemRolesCard(
    readiness: Phase1ReadinessState,
    onRequestScreeningRole: () -> Unit,
    onRequestDialerRole: () -> Unit
) {
    LiquidGlassCard(tintAlpha = 0.12f) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "1. Android Official System Roles",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Allows CallScreeningService and InCallService to handle calls cleanly on Android 15.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f)
            )
            Spacer(modifier = Modifier.height(14.dp))

            SettingsActionRow(
                title = "Caller ID & Spam (ROLE_CALL_SCREENING)",
                subtitle = if (readiness.isCallScreeningRoleAvailable) {
                    "Enables background CallScreeningService on incoming calls"
                } else {
                    "Role unavailable on this device profile"
                },
                isGranted = readiness.hasCallScreeningRole,
                enabled = readiness.isCallScreeningRoleAvailable && !readiness.hasCallScreeningRole,
                buttonLabel = if (readiness.hasCallScreeningRole) "Active" else "Set Default",
                onClick = onRequestScreeningRole
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = Color.White.copy(alpha = 0.12f)
            )

            SettingsActionRow(
                title = "Default Phone App (ROLE_DIALER)",
                subtitle = if (readiness.isDialerRoleAvailable) {
                    "Unlocks InCallService & Liquid Glass call screen"
                } else {
                    "Role unavailable on this device profile"
                },
                isGranted = readiness.hasDialerRole,
                enabled = readiness.isDialerRoleAvailable && !readiness.hasDialerRole,
                buttonLabel = if (readiness.hasDialerRole) "Active" else "Set Default",
                onClick = onRequestDialerRole
            )
        }
    }
}

@Composable
private fun PermissionsAndSafeguardsCard(
    readiness: Phase1ReadinessState,
    onRequestMissingPermissions: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestBatteryExemption: () -> Unit
) {
    LiquidGlassCard(tintAlpha = 0.12f) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "2. Permissions & Android 15 Limits",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(10.dp))

            readiness.permissions.forEach { item ->
                PermissionItemRow(item)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (readiness.missingRuntimePermissions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                LiquidGlassActionPill(
                    text = "Grant ${readiness.missingRuntimePermissions.size} Missing Permission(s)",
                    onClick = onRequestMissingPermissions,
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = GlassPalette.CallGreen
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = Color.White.copy(alpha = 0.12f)
            )

            SettingsActionRow(
                title = "Display Over Other Apps",
                subtitle = "SYSTEM_ALERT_WINDOW for Phase 2 live call overlay",
                isGranted = readiness.hasOverlayPermission,
                enabled = !readiness.hasOverlayPermission,
                buttonLabel = if (readiness.hasOverlayPermission) "Granted" else "Allow",
                onClick = onOpenOverlaySettings
            )

            Spacer(modifier = Modifier.height(10.dp))

            SettingsActionRow(
                title = "Ignore Battery Optimizations",
                subtitle = "Prevents Android 15 from killing call detection & 7s timer",
                isGranted = readiness.isIgnoringBatteryOptimizations,
                enabled = !readiness.isIgnoringBatteryOptimizations,
                buttonLabel = "Exempt",
                onClick = onRequestBatteryExemption
            )
        }
    }
}

@Composable
private fun PermissionItemRow(item: PermissionStatusItem) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (item.isRequiredForPhase1) "${item.label} *" else item.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        LiquidGlassPill(
            text = if (item.isGranted) "Granted" else "Pending",
            accentColor = if (item.isGranted) GlassPalette.PhoneGreen else GlassPalette.AlertCoral
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    enabled: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (isGranted) {
            LiquidGlassPill(text = buttonLabel, accentColor = GlassPalette.PhoneGreen)
        } else {
            LiquidGlassActionPill(
                text = buttonLabel,
                onClick = onClick,
                enabled = enabled,
                accentColor = GlassPalette.CallGreen
            )
        }
    }
}

@Composable
private fun ScreeningEventCard(event: CallScreeningEvent) {
    val formatter = remember {
        SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault())
    }
    val formattedTime = remember(event.timestampMillis) {
        formatter.format(Date(event.timestampMillis))
    }

    LiquidGlassCard(tintAlpha = 0.11f, contentPadding = PaddingValues(15.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = event.contactName?.let { "$it • ${event.phoneNumber}" } ?: event.phoneNumber,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                LiquidGlassPill(text = event.direction.name, accentColor = Color(0xFFFBBF24))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Time: $formattedTime | Presentation: ${event.presentationLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Text(
                text = "Verification: ${event.verificationStatus} | Action: ${event.screeningAction}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            LiquidGlassPill(text = event.securityStatus, accentColor = Color(0xFF34D399))
        }
    }
}

@Composable
private fun Phase3VoiceConfigCard(
    config: AssistantConfig,
    onUpdateConfig: ((AssistantConfig) -> AssistantConfig) -> Unit,
    onOpenApiControl: () -> Unit,
    onRunVoiceAiSelfTest: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = GlassPalette.AccentGold,
        unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White.copy(alpha = 0.92f),
        focusedLabelColor = GlassPalette.AccentGold,
        unfocusedLabelColor = Color.White.copy(alpha = 0.62f),
        cursorColor = GlassPalette.AccentGold
    )

    LiquidGlassCard(tintAlpha = 0.14f) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "4. Phase 3: 7s Auto-Pickup & Voice AI",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Automatically answers ALL incoming calls (contacts & unknown) if unanswered for ${config.normalizedDelaySeconds()}s and connects live Voice AI + Notes.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "All-Caller Auto-Pickup",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = if (config.autoPickupEnabled) {
                            "Active • Picks up after ${config.normalizedDelaySeconds()} seconds"
                        } else {
                            "Paused • Manual answer only"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (config.autoPickupEnabled) GlassPalette.AccentEmerald else Color.White.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = config.autoPickupEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateConfig { it.copy(autoPickupEnabled = enabled) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GlassPalette.CallGreen,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                        uncheckedTrackColor = GlassPalette.CharcoalPill
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Timer Delay: ${config.normalizedDelaySeconds()}s",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassActionPill(
                        text = "-1s",
                        onClick = {
                            onUpdateConfig {
                                it.copy(autoPickupDelaySeconds = (it.normalizedDelaySeconds() - 1).coerceAtLeast(3))
                            }
                        },
                        accentColor = GlassPalette.AccentGoldSoft
                    )
                    LiquidGlassActionPill(
                        text = "+1s",
                        onClick = {
                            onUpdateConfig {
                                it.copy(autoPickupDelaySeconds = (it.normalizedDelaySeconds() + 1).coerceAtMost(14))
                            }
                        },
                        accentColor = GlassPalette.AccentGold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Voice AI Engine (with Offline Fallback)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.9f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        accentColor = if (selected) GlassPalette.CallGreen else GlassPalette.CharcoalPill
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = config.ownerName,
                onValueChange = { value -> onUpdateConfig { it.copy(ownerName = value) } },
                label = { Text("Your Name / Title (e.g. Dev Sir, Boss)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = fieldColors
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Gemini AI Voice (${config.geminiVoiceName})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Aoede", "Cleo", "Kore", "Puck").forEach { voice ->
                    val selected = config.geminiVoiceName.equals(voice, ignoreCase = true)
                    LiquidGlassActionPill(
                        text = voice,
                        onClick = { onUpdateConfig { it.copy(geminiVoiceName = voice) } },
                        modifier = Modifier.weight(1f),
                        accentColor = if (selected) GlassPalette.CallGreen else GlassPalette.CharcoalPill
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Speak Pre-Greeting on Pickup",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Text(
                        text = if (config.speakGreetingOnAutoPickup) {
                            "Speaks intro immediately when call connects"
                        } else {
                            "Off • Waits for caller's 'Hello' first, then responds"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
                Switch(
                    checked = config.speakGreetingOnAutoPickup,
                    onCheckedChange = { enabled ->
                        onUpdateConfig { it.copy(speakGreetingOnAutoPickup = enabled) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GlassPalette.CallGreen,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                        uncheckedTrackColor = GlassPalette.CharcoalPill
                    )
                )
            }

            if (config.speakGreetingOnAutoPickup) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = config.greetingMessage,
                    onValueChange = { value -> onUpdateConfig { it.copy(greetingMessage = value) } },
                    label = { Text("Auto-Pickup AI Greeting") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 3,
                    colors = fieldColors
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeCount = config.activeGeminiKeys().size
                Text(
                    text = if (activeCount > 0 || config.groqApiKey.isNotBlank()) {
                        "Gemini Keys: $activeCount/3 • Groq: ${if (config.groqApiKey.isNotBlank()) "Ready" else "Off"}"
                    } else {
                        "Cloud Keys: Unset (Offline AI active)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassActionPill(
                    text = "Manage APIs",
                    onClick = onOpenApiControl,
                    accentColor = GlassPalette.AccentGoldSoft
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            LiquidGlassActionPill(
                text = "Test Phase 3 AI Voice & Summary",
                onClick = onRunVoiceAiSelfTest,
                modifier = Modifier.fillMaxWidth(),
                accentColor = GlassPalette.AccentEmerald
            )
        }
    }
}

@Composable
private fun Phase4VoipBridgeCard(
    config: AssistantConfig,
    bridgeStatus: BridgeConnectionStatus,
    bridgeDetail: String,
    shizukuState: ShizukuBridgeUiState,
    onUpdateConfig: ((AssistantConfig) -> AssistantConfig) -> Unit,
    onTestVoipBridge: () -> Unit,
    onGrantOrProbeShizuku: () -> Unit,
    onEnableCarrierForwarding: () -> Unit,
    onDisableCarrierForwarding: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = GlassPalette.AccentGold,
        unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White.copy(alpha = 0.92f),
        focusedLabelColor = GlassPalette.AccentGold,
        unfocusedLabelColor = Color.White.copy(alpha = 0.62f),
        cursorColor = GlassPalette.AccentGold
    )

    LiquidGlassCard(tintAlpha = 0.14f) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "5. Phase 4: VoIP Bridge, Quiet Audio & Spam/Reminders",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Stop surprise loudspeaker noise in public! Choose Private Earpiece or connect a Carrier CCF + VoIP Bridge for true silent two-way caller audio.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "AI Call Audio Output Mode",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(8.dp))

            AiAudioMode.entries.forEach { mode ->
                val selected = config.aiAudioMode == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .bouncyGlowClick(
                            pressScale = 0.96f,
                            glowColor = GlassPalette.AccentGold,
                            glowAlphaMax = 0.32f,
                            shape = RoundedCornerShape(14.dp),
                            onClick = { onUpdateConfig { it.copy(aiAudioMode = mode) } }
                        )
                        .background(
                            if (selected) GlassPalette.AccentGold.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f),
                            RoundedCornerShape(14.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) GlassPalette.AccentGold else Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    LiquidGlassPill(
                        text = if (selected) "Selected" else "Use",
                        accentColor = if (selected) GlassPalette.AccentGold else Color.White.copy(alpha = 0.4f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Shizuku Direct Telephony (UID 2000)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                LiquidGlassPill(
                    text = shizukuState.readyState.label,
                    accentColor = when (shizukuState.readyState) {
                        ShizukuReadyState.READY_UID_2000 -> GlassPalette.AccentEmerald
                        ShizukuReadyState.PERMISSION_REQUIRED -> GlassPalette.AccentGold
                        else -> GlassPalette.AccentGoldSoft
                    }
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = shizukuState.probeDetail,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.68f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            LiquidGlassActionPill(
                text = when (shizukuState.readyState) {
                    ShizukuReadyState.NOT_INSTALLED -> "Install Free Shizuku (Play Store)"
                    ShizukuReadyState.NOT_RUNNING -> "Open Shizuku (Start Wireless Debug)"
                    ShizukuReadyState.PERMISSION_REQUIRED -> "Grant Shizuku Telephony Access"
                    ShizukuReadyState.READY_UID_2000 -> "Re-Probe Telephony Tx (UID 2000)"
                },
                onClick = onGrantOrProbeShizuku,
                modifier = Modifier.fillMaxWidth(),
                accentColor = if (shizukuState.readyState == ShizukuReadyState.READY_UID_2000) {
                    GlassPalette.AccentEmerald
                } else {
                    GlassPalette.AccentGold
                }
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VoIP / SIP Bridge Sync",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                LiquidGlassPill(
                    text = bridgeStatus.label,
                    accentColor = when (bridgeStatus) {
                        BridgeConnectionStatus.CONNECTED -> GlassPalette.AccentEmerald
                        BridgeConnectionStatus.CONNECTING -> GlassPalette.AccentGold
                        BridgeConnectionStatus.ERROR -> GlassPalette.AccentRed
                        BridgeConnectionStatus.DISCONNECTED -> GlassPalette.AccentGoldSoft
                    }
                )
            }
            if (bridgeDetail.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = bridgeDetail,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = config.voipBridgeWsUrl,
                onValueChange = { value -> onUpdateConfig { it.copy(voipBridgeWsUrl = value) } },
                label = { Text("VoIP Bridge WebSocket URL (ws:// or wss://)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(8.dp))
            LiquidGlassActionPill(
                text = "Test VoIP Bridge Connection",
                onClick = onTestVoipBridge,
                modifier = Modifier.fillMaxWidth(),
                accentColor = GlassPalette.AccentGold
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = config.aiForwardNumber,
                onValueChange = { value -> onUpdateConfig { it.copy(aiForwardNumber = value) } },
                label = { Text("Carrier CCF AI Number (for *61* Forwarding)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassActionPill(
                    text = "Setup *61* CCF",
                    onClick = onEnableCarrierForwarding,
                    modifier = Modifier.weight(1f),
                    accentColor = GlassPalette.AccentEmerald
                )
                LiquidGlassActionPill(
                    text = "Clear ##002#",
                    onClick = onDisableCarrierForwarding,
                    modifier = Modifier.weight(1f),
                    accentColor = Color(0xFFFCA5A5)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Silence AI Voice on My Phone",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Stops AI voice & echo in your ear; shows text only until Take Over Call",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
                Switch(
                    checked = config.muteAiOnOwnerPhone,
                    onCheckedChange = { enabled -> onUpdateConfig { it.copy(muteAiOnOwnerPhone = enabled) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GlassPalette.CallGreen,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                        uncheckedTrackColor = GlassPalette.CharcoalPill
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto Spam / Fraud Guard",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassPalette.TextWhite
                )
                Switch(
                    checked = config.autoSpamGuardEnabled,
                    onCheckedChange = { enabled -> onUpdateConfig { it.copy(autoSpamGuardEnabled = enabled) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GlassPalette.CallGreen,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                        uncheckedTrackColor = GlassPalette.CharcoalPill
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Extract Call Action Reminders",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassPalette.TextWhite
                )
                Switch(
                    checked = config.autoExtractReminders,
                    onCheckedChange = { enabled -> onUpdateConfig { it.copy(autoExtractReminders = enabled) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GlassPalette.CallGreen,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                        uncheckedTrackColor = GlassPalette.CharcoalPill
                    )
                )
            }
        }
    }
}
