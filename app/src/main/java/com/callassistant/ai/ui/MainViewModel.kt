package com.callassistant.ai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.callassistant.ai.CallAssistantApp
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallScreeningEvent
import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.data.model.PhoneContactEntry
import com.callassistant.ai.data.repository.PhoneDataRepository
import com.callassistant.ai.overlay.CallOverlayService
import com.callassistant.ai.overlay.CallOverlayStateHolder
import com.callassistant.ai.shizuku.ShizukuBridgeUiState
import com.callassistant.ai.telecom.Phase1ReadinessState
import com.callassistant.ai.voice.BridgeConnectionStatus
import com.callassistant.ai.voice.CarrierForwardingManager
import com.callassistant.voicecore.GeminiRotationSnapshot
import com.callassistant.ai.telecom.RoleAndPermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DialerTab(val title: String) {
    RECENTS("Recents"),
    CONTACTS("Contacts"),
    KEYPAD("Keypad")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CallAssistantApp
    private val repository = app.callEventRepository
    private val summaryRepository = app.callSummaryRepository
    private val blockedRepository = app.blockedNumbersRepository
    private val configRepository = app.assistantConfigRepository

    val callEvents: StateFlow<List<CallScreeningEvent>> = repository.events
    val summaryNotes: StateFlow<List<CallSummaryNote>> = summaryRepository.notes
    val blockedNumbers: StateFlow<List<String>> = blockedRepository.blockedNumbers
    val assistantConfig: StateFlow<AssistantConfig> = configRepository.config

    private val _actionMenuTarget = MutableStateFlow<ContactActionTarget?>(null)
    val actionMenuTarget: StateFlow<ContactActionTarget?> = _actionMenuTarget.asStateFlow()
    val bridgeStatus: StateFlow<BridgeConnectionStatus> = app.voiceAssistantEngine.bridgeClient.status
    val bridgeDetail: StateFlow<String> = app.voiceAssistantEngine.bridgeClient.lastStatusDetail
    val shizukuState: StateFlow<ShizukuBridgeUiState> = app.shizukuCallAudioManager.uiState

    private val _kokoroStatus = MutableStateFlow("Optional offline voice")
    val kokoroStatus: StateFlow<String> = _kokoroStatus.asStateFlow()

    private val _readinessState = MutableStateFlow(
        RoleAndPermissionManager.evaluateReadiness(application)
    )
    val readinessState: StateFlow<Phase1ReadinessState> = _readinessState.asStateFlow()

    private val _selectedTab = MutableStateFlow(DialerTab.RECENTS)
    val selectedTab: StateFlow<DialerTab> = _selectedTab.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _activeProfile = MutableStateFlow<ContactProfileTarget?>(null)
    val activeProfile: StateFlow<ContactProfileTarget?> = _activeProfile.asStateFlow()

    private val _activeCallDetail = MutableStateFlow<CallDetailTarget?>(null)
    val activeCallDetail: StateFlow<CallDetailTarget?> = _activeCallDetail.asStateFlow()

    private val _editorDraft = MutableStateFlow<ContactEditorDraft?>(null)
    val editorDraft: StateFlow<ContactEditorDraft?> = _editorDraft.asStateFlow()

    private val _callHistory = MutableStateFlow<List<CallHistoryEntry>>(emptyList())
    val callHistory: StateFlow<List<CallHistoryEntry>> = _callHistory.asStateFlow()

    private val _contacts = MutableStateFlow<List<PhoneContactEntry>>(emptyList())
    val contacts: StateFlow<List<PhoneContactEntry>> = _contacts.asStateFlow()

    private val _dialDigits = MutableStateFlow("")
    val dialDigits: StateFlow<String> = _dialDigits.asStateFlow()

    init {
        refreshPhoneData()
    }

    fun selectTab(tab: DialerTab) {
        _activeCallDetail.value = null
        _activeProfile.value = null
        _selectedTab.value = tab
    }

    fun openSettings() {
        _activeCallDetail.value = null
        _activeProfile.value = null
        _showSettings.value = true
    }

    fun closeSettings() {
        _showSettings.value = false
    }

    fun openProfileForContact(contact: PhoneContactEntry) {
        _activeCallDetail.value = null
        _activeProfile.value = ContactProfileTarget(
            contact = contact,
            phoneNumber = contact.phoneNumber,
            displayTitle = contact.displayName
        )
    }

    fun openProfileForNumber(phoneNumber: String, cachedName: String?) {
        _activeCallDetail.value = null
        val matched = PhoneDataRepository.findContactByNumber(_contacts.value, phoneNumber)
        _activeProfile.value = ContactProfileTarget(
            contact = matched,
            phoneNumber = matched?.phoneNumber ?: phoneNumber,
            displayTitle = matched?.displayName ?: cachedName ?: phoneNumber
        )
    }

    fun closeProfile() {
        _activeProfile.value = null
    }

    fun openCallDetail(target: CallDetailTarget) {
        _activeCallDetail.value = target
    }

    fun openCallDetailFromHistory(entry: CallHistoryEntry, matchedNote: com.callassistant.ai.data.model.CallSummaryNote?) {
        _activeCallDetail.value = CallDetailTarget(
            displayTitle = entry.cachedName ?: matchedNote?.displayCaller() ?: entry.number,
            phoneNumber = entry.number,
            callTypeLabel = entry.type.label,
            dateMillis = entry.dateMillis,
            durationSeconds = entry.durationSeconds,
            historyEntry = entry,
            summaryNote = matchedNote,
        )
    }

    fun closeCallDetail() {
        _activeCallDetail.value = null
    }

    fun openActionMenuForContact(contact: PhoneContactEntry) {
        _actionMenuTarget.value = ContactActionTarget(
            contact = contact,
            displayName = contact.displayName,
            phoneNumber = contact.phoneNumber
        )
    }

    fun openActionMenuForNumber(phoneNumber: String, cachedName: String?) {
        val matched = PhoneDataRepository.findContactByNumber(_contacts.value, phoneNumber)
        _actionMenuTarget.value = ContactActionTarget(
            contact = matched,
            displayName = matched?.displayName ?: cachedName ?: phoneNumber,
            phoneNumber = matched?.phoneNumber ?: phoneNumber
        )
    }

    fun closeActionMenu() {
        _actionMenuTarget.value = null
    }

    fun toggleBlockNumber(phoneNumber: String): Boolean {
        return blockedRepository.toggleBlock(phoneNumber)
    }

    fun deleteContact(contactId: Long, onComplete: (Result<Unit>) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                PhoneDataRepository.deleteContact(context, contactId)
            }
            if (result.isSuccess) {
                val refreshedContacts = withContext(Dispatchers.IO) {
                    PhoneDataRepository.loadContacts(context)
                }
                val refreshedHistory = withContext(Dispatchers.IO) {
                    PhoneDataRepository.loadCallHistory(context)
                }
                _contacts.value = refreshedContacts
                _callHistory.value = PhoneDataRepository.enrichHistoryWithContacts(refreshedHistory, refreshedContacts)
                _actionMenuTarget.value = null
                if (_activeProfile.value?.contact?.contactId == contactId) {
                    _activeProfile.value = null
                }
            }
            onComplete(result)
        }
    }

    fun toggleContactStarred(contactId: Long, nextStarred: Boolean, onComplete: (Result<Unit>) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                PhoneDataRepository.setContactStarred(context, contactId, nextStarred)
            }
            onComplete(result)
        }
    }

    fun openEditor(draft: ContactEditorDraft) {
        _editorDraft.value = draft
    }

    fun closeEditor() {
        _editorDraft.value = null
    }

    fun saveContact(
        draft: ContactEditorDraft,
        name: String,
        phone: String,
        photoBytes: ByteArray?,
        onComplete: (Result<Unit>) -> Unit
    ) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val existing = draft.existingContact
                if (existing != null) {
                    PhoneDataRepository.updateContact(
                        context = context,
                        contactId = existing.contactId,
                        dataRowId = existing.id,
                        newName = name,
                        newPhoneNumber = phone,
                        photoBytes = photoBytes
                    )
                } else {
                    PhoneDataRepository.createContact(
                        context = context,
                        name = name,
                        phoneNumber = phone,
                        photoBytes = photoBytes
                    )
                }
            }
            if (result.isSuccess) {
                val refreshedContacts = withContext(Dispatchers.IO) {
                    PhoneDataRepository.loadContacts(context)
                }
                val refreshedHistory = withContext(Dispatchers.IO) {
                    PhoneDataRepository.loadCallHistory(context)
                }
                val enrichedHistory = PhoneDataRepository.enrichHistoryWithContacts(
                    refreshedHistory,
                    refreshedContacts
                )
                _contacts.value = refreshedContacts
                _callHistory.value = enrichedHistory
                _editorDraft.value = null

                val trimmedName = name.trim()
                val trimmedPhone = phone.trim()

                // Refresh active profile immediately (matching by contactId or normalized phone)
                _activeProfile.value?.let { currentProfile ->
                    val existingId = draft.existingContact?.contactId
                    val updatedContact = (if (existingId != null) {
                        refreshedContacts.firstOrNull { it.contactId == existingId }
                    } else null)
                        ?: PhoneDataRepository.findContactByNumber(refreshedContacts, trimmedPhone)
                        ?: PhoneDataRepository.findContactByNumber(refreshedContacts, currentProfile.phoneNumber)

                    _activeProfile.value = if (updatedContact != null) {
                        ContactProfileTarget(
                            contact = updatedContact,
                            phoneNumber = updatedContact.phoneNumber,
                            displayTitle = updatedContact.displayName
                        )
                    } else {
                        currentProfile.copy(
                            phoneNumber = trimmedPhone,
                            displayTitle = trimmedName
                        )
                    }
                }
            }
            onComplete(result)
        }
    }

    fun refreshReadiness() {
        _readinessState.value = RoleAndPermissionManager.evaluateReadiness(getApplication())
        refreshPhoneData()
    }

    fun refreshPhoneData() {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val loadedContacts = PhoneDataRepository.loadContacts(context)
            val loadedHistory = PhoneDataRepository.loadCallHistory(context)
            _contacts.value = loadedContacts
            _callHistory.value = PhoneDataRepository.enrichHistoryWithContacts(loadedHistory, loadedContacts)
        }
    }

    fun appendDialChar(char: Char) {
        if (_dialDigits.value.length < 24) {
            _dialDigits.value += char
        }
    }

    fun setDialDigits(digits: String) {
        _dialDigits.value = digits
    }

    fun backspaceDialDigit() {
        val current = _dialDigits.value
        if (current.isNotEmpty()) {
            _dialDigits.value = current.dropLast(1)
        }
    }

    fun clearDialDigits() {
        _dialDigits.value = ""
    }

    fun setDialNumberAndOpenKeypad(number: String?) {
        val cleaned = number?.trim().orEmpty()
        if (cleaned.isNotEmpty()) {
            _dialDigits.value = cleaned
        }
        _showSettings.value = false
        _activeProfile.value = null
        _selectedTab.value = DialerTab.KEYPAD
    }

    fun clearCallHistory() {
        repository.clearEvents()
    }

    fun updateAssistantConfig(transform: (AssistantConfig) -> AssistantConfig) {
        val before = assistantConfig.value
        configRepository.updateConfig(transform)
        val after = configRepository.current()
        if (before.geminiVoiceName != after.geminiVoiceName ||
            before.greetingMessage != after.greetingMessage ||
            before.ownerName != after.ownerName ||
            before.speakGreetingOnAutoPickup != after.speakGreetingOnAutoPickup
        ) {
            app.voiceAssistantEngine.invalidateGreetingCacheAndPrewarm()
        }
    }

    fun deleteSummaryNote(id: String) {
        summaryRepository.deleteNote(id)
    }

    fun clearSummaryNotes() {
        summaryRepository.clearAll()
    }

    fun testVoipBridgeConnection() {
        app.voiceAssistantEngine.bridgeClient.testConnection(assistantConfig.value.voipBridgeWsUrl)
    }

    fun requestOrProbeShizuku() {
        app.shizukuCallAudioManager.requestPermissionOrBind()
    }

    fun refreshShizukuState() {
        app.shizukuCallAudioManager.refreshState()
    }

    fun currentGeminiRotation(): GeminiRotationSnapshot = app.geminiKeyRotator.currentSnapshot()

    fun resetGeminiCooldowns() {
        app.geminiKeyRotator.resetCooldowns()
    }

    fun checkKokoroHealth() {
        val url = assistantConfig.value.kokoroTtsUrl
        if (url.isBlank()) {
            _kokoroStatus.value = "Set Kokoro URL first (using Android TTS fallback)"
            return
        }
        _kokoroStatus.value = "Checking Kokoro..."
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.kokoroTtsClient.checkHealth(url)
            _kokoroStatus.value = if (ok) "Kokoro TTS Online & Ready" else "Kokoro Unreachable (Android TTS backup)"
        }
    }

    fun enableCarrierConditionalForwarding(): Boolean {
        val number = assistantConfig.value.aiForwardNumber
        val mmi = CarrierForwardingManager.buildConditionalNoAnswerMmi(
            forwardToNumber = number,
            ringSeconds = assistantConfig.value.normalizedDelaySeconds(),
        ) ?: return false
        CarrierForwardingManager.launchDialMmi(getApplication(), mmi)
        return true
    }

    fun disableCarrierForwarding() {
        CarrierForwardingManager.launchDialMmi(
            getApplication(),
            CarrierForwardingManager.buildClearAllForwardingMmi(),
        )
    }

    fun runVoiceAiSelfTest() {
        val context = getApplication<Application>()
        CallOverlayStateHolder.startCallSession(
            callerTitle = "Phase 3 AI Demo Caller",
            callerNumber = "+91 98765 00001",
            callStatusLabel = "Auto-Picked Up (${assistantConfig.value.normalizedDelaySeconds()}s)",
            isPreviewMode = true
        )
        CallOverlayStateHolder.handoverToAi()
        CallOverlayService.start(context)
        app.voiceAssistantEngine.onCallConnected(
            callerName = "Phase 3 AI Demo Caller",
            phoneNumber = "+91 98765 00001",
            wasAutoPickedUp = true
        )
        app.voiceAssistantEngine.startAiVoiceHandling(speakGreeting = true)
        viewModelScope.launch {
            kotlinx.coroutines.delay(1400L)
            app.voiceAssistantEngine.simulateCallerInputForTestOrPreview(
                "Urgent project delivery update kal subah 11 baje rakhni hai."
            )
        }
    }
}
