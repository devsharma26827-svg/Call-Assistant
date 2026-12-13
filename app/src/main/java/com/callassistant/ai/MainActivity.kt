package com.callassistant.ai

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.callassistant.ai.overlay.CallOverlayService
import com.callassistant.ai.overlay.CallOverlayStateHolder
import com.callassistant.ai.shizuku.ShizukuReadyState
import com.callassistant.ai.telecom.RoleAndPermissionManager
import com.callassistant.ai.ui.ContactEditorDraft
import com.callassistant.ai.ui.MainScreen
import com.callassistant.ai.ui.MainViewModel
import com.callassistant.ai.ui.theme.CallAssistantTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.refreshReadiness()
        if (result.resultCode == RESULT_OK) {
            Toast.makeText(this, "System role granted", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Role request cancelled or denied", Toast.LENGTH_SHORT).show()
        }
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshReadiness()
    }

    private val writeContactsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshReadiness()
        if (!granted) {
            Toast.makeText(this, "Write Contacts permission is needed to save/edit", Toast.LENGTH_SHORT).show()
        }
    }

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshReadiness()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        handleDialIntent(intent)

        setContent {
            CallAssistantTheme {
                val selectedTab by viewModel.selectedTab.collectAsState()
                val showSettings by viewModel.showSettings.collectAsState()
                val activeProfile by viewModel.activeProfile.collectAsState()
                val activeCallDetail by viewModel.activeCallDetail.collectAsState()
                val editorDraft by viewModel.editorDraft.collectAsState()
                val actionMenuTarget by viewModel.actionMenuTarget.collectAsState()
                val blockedNumbers by viewModel.blockedNumbers.collectAsState()
                val readiness by viewModel.readinessState.collectAsState()
                val events by viewModel.callEvents.collectAsState()
                val assistantConfig by viewModel.assistantConfig.collectAsState()
                val summaryNotes by viewModel.summaryNotes.collectAsState()
                val bridgeStatus by viewModel.bridgeStatus.collectAsState()
                val bridgeDetail by viewModel.bridgeDetail.collectAsState()
                val shizukuState by viewModel.shizukuState.collectAsState()
                val kokoroStatus by viewModel.kokoroStatus.collectAsState()
                val geminiRotation = viewModel.currentGeminiRotation()
                val callHistory by viewModel.callHistory.collectAsState()
                val contacts by viewModel.contacts.collectAsState()
                val dialDigits by viewModel.dialDigits.collectAsState()

                MainScreen(
                    selectedTab = selectedTab,
                    showSettings = showSettings,
                    activeProfile = activeProfile,
                    activeCallDetail = activeCallDetail,
                    editorDraft = editorDraft,
                    actionMenuTarget = actionMenuTarget,
                    blockedNumbers = blockedNumbers,
                    readiness = readiness,
                    events = events,
                    assistantConfig = assistantConfig,
                    summaryNotes = summaryNotes,
                    bridgeStatus = bridgeStatus,
                    bridgeDetail = bridgeDetail,
                    shizukuState = shizukuState,
                    geminiRotation = geminiRotation,
                    kokoroStatus = kokoroStatus,
                    callHistory = callHistory,
                    contacts = contacts,
                    dialDigits = dialDigits,
                    onSelectTab = { viewModel.selectTab(it) },
                    onOpenSettings = { viewModel.openSettings() },
                    onCloseSettings = { viewModel.closeSettings() },
                    onOpenProfileForContact = { viewModel.openProfileForContact(it) },
                    onOpenProfileForNumber = { number, cachedName ->
                        viewModel.openProfileForNumber(number, cachedName)
                    },
                    onCloseProfile = { viewModel.closeProfile() },
                    onOpenCallDetail = { viewModel.openCallDetail(it) },
                    onOpenCallDetailFromHistory = { entry, matchedNote ->
                        viewModel.openCallDetailFromHistory(entry, matchedNote)
                    },
                    onCloseCallDetail = { viewModel.closeCallDetail() },
                    onOpenEditor = { draft -> openContactEditorSafely(draft) },
                    onCloseEditor = { viewModel.closeEditor() },
                    onOpenActionMenuForContact = { contact -> viewModel.openActionMenuForContact(contact) },
                    onOpenActionMenuForNumber = { number, name ->
                        viewModel.openActionMenuForNumber(number, name)
                    },
                    onCloseActionMenu = { viewModel.closeActionMenu() },
                    onToggleBlockNumber = { number ->
                        val nowBlocked = viewModel.toggleBlockNumber(number)
                        Toast.makeText(
                            this,
                            if (nowBlocked) "Caller blocked ($number)" else "Caller unblocked",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onDeleteContact = { contactId ->
                        viewModel.deleteContact(contactId) { result ->
                            if (result.isSuccess) {
                                Toast.makeText(this, "Contact deleted", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(
                                    this,
                                    "Delete failed: ${result.exceptionOrNull()?.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    onToggleFavorite = { contactId, nextStarred ->
                        viewModel.toggleContactStarred(contactId, nextStarred) { result ->
                            if (result.isSuccess) {
                                Toast.makeText(
                                    this,
                                    if (nextStarred) "Added to Favorites" else "Removed from Favorites",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    onSaveContact = { draft, name, phone, photoBytes ->
                        viewModel.saveContact(draft, name, phone, photoBytes) { result ->
                            if (result.isSuccess) {
                                Toast.makeText(this, "Contact saved", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(
                                    this,
                                    "Save failed: ${result.exceptionOrNull()?.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    onDigitClick = { viewModel.appendDialChar(it) },
                    onSelectSuggestion = { suggested -> viewModel.setDialDigits(suggested) },
                    onBackspace = { viewModel.backspaceDialDigit() },
                    onClearDialDigits = { viewModel.clearDialDigits() },
                    onCallNumber = { number -> placeOutgoingCall(number) },
                    onEditInKeypad = { number -> viewModel.setDialNumberAndOpenKeypad(number) },
                    onRequestScreeningRole = { requestRole(RoleManager.ROLE_CALL_SCREENING) },
                    onRequestDialerRole = { requestRole(RoleManager.ROLE_DIALER) },
                    onRequestMissingPermissions = { requestMissingRuntimePermissions() },
                    onOpenOverlaySettings = {
                        settingsLauncher.launch(
                            RoleAndPermissionManager.createOverlaySettingsIntent(this)
                        )
                    },
                    onRequestBatteryExemption = {
                        runCatching {
                            settingsLauncher.launch(
                                RoleAndPermissionManager.createBatteryOptimizationIntent(this)
                            )
                        }.onFailure {
                            Toast.makeText(
                                this,
                                "Open Battery settings manually to allow unrestricted background execution",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onPreviewOverlay = {
                        CallOverlayStateHolder.startCallSession(
                            callerTitle = "Test Caller (Phase 2)",
                            callerNumber = "+91 98765 43210",
                            callStatusLabel = "Overlay Preview",
                            isPreviewMode = true
                        )
                        CallOverlayService.start(this)
                    },
                    onUpdateConfig = { transform -> viewModel.updateAssistantConfig(transform) },
                    onRunVoiceAiSelfTest = { viewModel.runVoiceAiSelfTest() },
                    onTestVoipBridge = { viewModel.testVoipBridgeConnection() },
                    onGrantOrProbeShizuku = {
                        viewModel.requestOrProbeShizuku()
                        if (shizukuState.readyState == ShizukuReadyState.NOT_INSTALLED) {
                            runCatching {
                                startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"),
                                    ),
                                )
                            }
                        } else if (shizukuState.readyState == ShizukuReadyState.NOT_RUNNING) {
                            packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let {
                                startActivity(it)
                            }
                        }
                    },
                    onResetGeminiCooldowns = {
                        viewModel.resetGeminiCooldowns()
                        Toast.makeText(this, "Gemini key cooldowns reset", Toast.LENGTH_SHORT).show()
                    },
                    onCheckKokoroHealth = { viewModel.checkKokoroHealth() },
                    onEnableCarrierForwarding = {
                        if (!viewModel.enableCarrierConditionalForwarding()) {
                            Toast.makeText(this, "Enter AI Forwarding Number first", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDisableCarrierForwarding = { viewModel.disableCarrierForwarding() },
                    onDeleteSummaryNote = { id -> viewModel.deleteSummaryNote(id) },
                    onClearSummaryNotes = { viewModel.clearSummaryNotes() },
                    onRefreshStatus = {
                        viewModel.refreshReadiness()
                        viewModel.refreshShizukuState()
                    },
                    onClearEvents = { viewModel.clearCallHistory() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDialIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshReadiness()
    }

    private fun openContactEditorSafely(draft: ContactEditorDraft) {
        val hasWrite = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasWrite) {
            writeContactsLauncher.launch(Manifest.permission.WRITE_CONTACTS)
            return
        }
        viewModel.openEditor(draft)
    }

    private fun handleDialIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_DIAL || action == Intent.ACTION_VIEW) {
            val data = intent.data
            if (data != null && data.scheme == "tel") {
                viewModel.setDialNumberAndOpenKeypad(data.schemeSpecificPart)
            } else if (action == Intent.ACTION_DIAL) {
                viewModel.setDialNumberAndOpenKeypad("")
            }
        }
    }

    private fun placeOutgoingCall(rawNumber: String) {
        val number = rawNumber.trim()
        if (number.isEmpty()) return

        val hasCallPhone = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCallPhone) {
            requestMissingRuntimePermissions()
            Toast.makeText(this, "Please grant Phone Call permission first", Toast.LENGTH_SHORT).show()
            return
        }

        runCatching {
            val telecomManager = getSystemService(TelecomManager::class.java)
            val uri = Uri.fromParts("tel", number, null)
            telecomManager?.placeCall(uri, Bundle())
        }.onFailure { error ->
            Toast.makeText(
                this,
                "Could not place call: ${error.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun requestRole(roleName: String) {
        val intent = RoleAndPermissionManager.createRoleRequestIntent(this, roleName)
        if (intent != null) {
            roleLauncher.launch(intent)
        } else {
            viewModel.refreshReadiness()
            Toast.makeText(this, "Role already active or unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestMissingRuntimePermissions() {
        val missing = viewModel.readinessState.value.missingRuntimePermissions
        if (missing.isNotEmpty()) {
            permissionsLauncher.launch(missing.toTypedArray())
        }
    }
}
