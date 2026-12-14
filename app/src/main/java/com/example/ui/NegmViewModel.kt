package com.example.ui

import android.app.Application
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiProviderMode
import com.example.ai.AiResultState
import com.example.ai.NegmAiRepository
import com.example.callerid.CallerIdEngine
import com.example.callerid.CallerLookupResult
import com.example.callerid.PhoneNumberNormalizer
import com.example.core.FirebaseSafe
import com.example.core.NegmCryptoEngine
import com.example.core.NegmSettings
import com.example.core.UserPreferences
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.CallNoteOrRecordingEntity
import com.example.data.local.ContactMetaOverrideEntity
import com.example.data.local.NegmDatabase
import com.example.data.local.VoipHistoryEntity
import com.example.data.model.CallerDirectoryEntry
import com.example.data.model.ChatMessageDoc
import com.example.data.model.ChatRoomDoc
import com.example.data.model.UserDevice
import com.example.data.model.VoipCallSessionDoc
import com.example.data.repository.CloudRepository
import com.example.telecom.DeviceCallLogItem
import com.example.telecom.DeviceContactItem
import com.example.telecom.DeviceContactsAndLogsReader
import com.example.telecom.DtmfTonePlayer
import com.example.telecom.GmailContactRecord
import com.example.telecom.GoogleContactsSyncManager
import com.example.telecom.SimAccountInfo
import com.example.telecom.SyncedAccountInfo
import com.example.telecom.TelecomHelper
import com.example.voip.NegmVoiceDspEngine
import com.example.voip.NegmVoipConnectionService
import com.example.voip.SignalingClient
import com.example.voip.VoiceChangerConfig
import com.example.voip.VoiceEffectMode
import com.example.voip.VoipCallForegroundService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class VoipActiveState(
    val active: Boolean = false,
    val sessionId: String = "",
    val peerId: String = "",
    val callType: String = "AUDIO", // AUDIO, VIDEO, GROUP
    val isMuted: Boolean = false,
    val isSpeaker: Boolean = false,
    val isBluetooth: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isScreenSharing: Boolean = false,
    val videoQuality: String = "720P",
    val durationSeconds: Long = 0L
)

class NegmViewModel(
    application: Application,
    val currentUserId: String
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = UserPreferences(appContext)
    private val db = NegmDatabase.getInstance(appContext)
    private val dao = db.negmDao()
    val cloudRepository = CloudRepository(appContext, dao)
    private val callerIdEngine = CallerIdEngine(dao, cloudRepository)
    private val aiRepository = NegmAiRepository(appContext)
    val voiceDspEngine = NegmVoiceDspEngine(appContext)
    val signalingClient = SignalingClient()
    private val dtmfPlayer = DtmfTonePlayer()

    val settings: StateFlow<NegmSettings> = prefs.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = NegmSettings()
    )

    val blockedNumbers: StateFlow<List<BlockedNumberEntity>> = cloudRepository.observeBlockedNumbers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val directoryEntries: StateFlow<List<CallerDirectoryEntry>> = cloudRepository.observeDirectoryEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val voipHistory: StateFlow<List<VoipHistoryEntity>> = cloudRepository.observeVoipHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val chats: StateFlow<List<ChatRoomDoc>> = cloudRepository.observeChats(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val incomingVoipSessions: StateFlow<List<VoipCallSessionDoc>> =
        cloudRepository.observeIncomingVoipCalls(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val connectedDevices: StateFlow<List<UserDevice>> = cloudRepository.observeDevices(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val callNotesAndRecordings: StateFlow<List<CallNoteOrRecordingEntity>> =
        dao.observeAllCallNotesAndRecordings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeChatMessages: StateFlow<List<ChatMessageDoc>> = _selectedChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) flowOf(emptyList())
            else cloudRepository.observeChatMessages(chatId, currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Telecom / Dialer State
    private val _isDefaultDialer = MutableStateFlow(false)
    val isDefaultDialer: StateFlow<Boolean> = _isDefaultDialer.asStateFlow()

    private val _isCallScreeningHeld = MutableStateFlow(false)
    val isCallScreeningHeld: StateFlow<Boolean> = _isCallScreeningHeld.asStateFlow()

    private val _simAccounts = MutableStateFlow<List<SimAccountInfo>>(emptyList())
    val simAccounts: StateFlow<List<SimAccountInfo>> = _simAccounts.asStateFlow()

    private val _selectedSimIndex = MutableStateFlow(0)
    val selectedSimIndex: StateFlow<Int> = _selectedSimIndex.asStateFlow()

    private val _rawContacts = MutableStateFlow<List<DeviceContactItem>>(emptyList())
    private val contactOverrides = dao.observeContactOverrides()

    val contacts: StateFlow<List<DeviceContactItem>> = combine(_rawContacts, contactOverrides) { raw, overrides ->
        val map = overrides.associateBy { it.normalizedNumber }
        raw.map { c ->
            val ov = map[c.normalizedNumber]
            if (ov != null) {
                c.copy(
                    photoUri = ov.customPhotoUri?.takeIf { it.isNotBlank() } ?: c.photoUri,
                    note = ov.extraNotes.takeIf { it.isNotBlank() } ?: c.note,
                    availabilityStatus = ov.availabilityStatus ?: c.availabilityStatus
                )
            } else {
                c
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _googleAccounts = MutableStateFlow<List<SyncedAccountInfo>>(emptyList())
    val googleAccounts: StateFlow<List<SyncedAccountInfo>> = _googleAccounts.asStateFlow()

    private val _gmailContacts = MutableStateFlow<List<GmailContactRecord>>(emptyList())
    val gmailContacts: StateFlow<List<GmailContactRecord>> = _gmailContacts.asStateFlow()

    private val _isSyncingGmail = MutableStateFlow(false)
    val isSyncingGmail: StateFlow<Boolean> = _isSyncingGmail.asStateFlow()

    private val _callLogs = MutableStateFlow<List<DeviceCallLogItem>>(emptyList())
    val callLogs: StateFlow<List<DeviceCallLogItem>> = _callLogs.asStateFlow()

    private val _dialInput = MutableStateFlow("")
    val dialInput: StateFlow<String> = _dialInput.asStateFlow()

    // Caller ID State
    private val _lookupResult = MutableStateFlow<CallerLookupResult?>(null)
    val lookupResult: StateFlow<CallerLookupResult?> = _lookupResult.asStateFlow()

    private val _isLookingUp = MutableStateFlow(false)
    val isLookingUp: StateFlow<Boolean> = _isLookingUp.asStateFlow()

    // VoIP State
    private val _voipState = MutableStateFlow(VoipActiveState())
    val voipState: StateFlow<VoipActiveState> = _voipState.asStateFlow()

    val voiceConfig: StateFlow<VoiceChangerConfig> = voiceDspEngine.config
    val isVoiceMonitorActive: StateFlow<Boolean> = voiceDspEngine.isMonitorActive
    val audioLevel: StateFlow<Float> = voiceDspEngine.audioLevel
    val activeAudioEffects: StateFlow<List<String>> = voiceDspEngine.activeAudioEffects

    // AI State
    private val _aiState = MutableStateFlow<AiResultState>(AiResultState.Idle)
    val aiState: StateFlow<AiResultState> = _aiState.asStateFlow()

    private val _aiProviderMode = MutableStateFlow(AiProviderMode.FIREBASE_AI_LOGIC)
    val aiProviderMode: StateFlow<AiProviderMode> = _aiProviderMode.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var voipTimerJob: Job? = null
    private var aiJob: Job? = null
    private var audioRecorder: MediaRecorder? = null
    private var recordedVoiceFile: File? = null

    init {
        refreshTelecomEnvironment()
        syncUserProfile()
    }

    fun syncUserProfile() {
        val authUser = FirebaseSafe.getAuthOrNull(appContext)?.currentUser ?: return
        viewModelScope.launch {
            val s = settings.value
            cloudRepository.ensureUserProfileAndDevice(
                displayName = s.userDisplayName.ifBlank { authUser.displayName ?: "NEGM User" },
                email = authUser.email,
                languageCode = s.languageCode,
                darkMode = s.darkMode,
                aiConsent = s.aiSummaryConsent,
                contactConsent = s.contactSyncConsent
            )
        }
    }

    fun refreshTelecomEnvironment() {
        _isDefaultDialer.value = TelecomHelper.isDefaultDialer(appContext)
        _isCallScreeningHeld.value = TelecomHelper.isCallScreeningHeld(appContext)
        _simAccounts.value = TelecomHelper.getAvailableSimAccounts(appContext)
        viewModelScope.launch {
            _rawContacts.value = DeviceContactsAndLogsReader.readContacts(appContext)
            _googleAccounts.value = DeviceContactsAndLogsReader.listGoogleAccounts(appContext)
            _callLogs.value = DeviceContactsAndLogsReader.readCallLog(appContext)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    // --- Contacts Full CRUD, Photo Sources & Gmail Contacts ---
    fun createDeviceContact(
        displayName: String,
        phoneNumber: String,
        email: String?,
        organization: String?,
        note: String?,
        selectedPhotoUri: Uri?,
        targetGoogleAccount: SyncedAccountInfo?
    ) {
        if (displayName.isBlank() || phoneNumber.isBlank()) {
            _statusBanner.value = "Name and phone number are required."
            return
        }
        viewModelScope.launch {
            val normalized = PhoneNumberNormalizer.normalize(phoneNumber)
            val savedPhotoUri = if (selectedPhotoUri != null) {
                DeviceContactsAndLogsReader.copyPhotoToDurableStorage(appContext, selectedPhotoUri, "contact_${normalized.takeLast(6)}")
            } else null

            val res = DeviceContactsAndLogsReader.createContact(
                context = appContext,
                displayName = displayName,
                phoneNumber = phoneNumber,
                email = email,
                organization = organization,
                note = note,
                photoUri = savedPhotoUri,
                accountName = targetGoogleAccount?.accountName,
                accountType = targetGoogleAccount?.accountType
            )
            if (savedPhotoUri != null || !note.isNullOrBlank()) {
                dao.upsertContactOverride(
                    ContactMetaOverrideEntity(
                        normalizedNumber = normalized,
                        customPhotoUri = savedPhotoUri,
                        extraNotes = note.orEmpty(),
                        gmailSynced = targetGoogleAccount != null
                    )
                )
            }
            if (res.isSuccess) {
                _statusBanner.value = "Contact saved: $displayName"
                refreshTelecomEnvironment()
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Grant Write Contacts permission to save contacts."
            }
        }
    }

    fun updateDeviceContact(
        contact: DeviceContactItem,
        displayName: String,
        phoneNumber: String,
        email: String?,
        organization: String?,
        note: String?,
        newPhotoUri: Uri?
    ) {
        viewModelScope.launch {
            val normalized = PhoneNumberNormalizer.normalize(phoneNumber.ifBlank { contact.phoneNumber })
            val durableUri = if (newPhotoUri != null) {
                DeviceContactsAndLogsReader.copyPhotoToDurableStorage(appContext, newPhotoUri, "contact_${contact.id}")
            } else contact.photoUri

            val res = DeviceContactsAndLogsReader.updateContact(
                context = appContext,
                contactId = contact.id,
                rawContactId = contact.rawContactId,
                displayName = displayName.ifBlank { contact.displayName },
                phoneNumber = phoneNumber.ifBlank { contact.phoneNumber },
                email = email,
                organization = organization,
                note = note,
                newPhotoUri = durableUri
            )
            dao.upsertContactOverride(
                ContactMetaOverrideEntity(
                    normalizedNumber = normalized,
                    customPhotoUri = durableUri,
                    extraNotes = note.orEmpty(),
                    availabilityStatus = contact.availabilityStatus,
                    gmailSynced = contact.isGoogleSynced
                )
            )
            _statusBanner.value = if (res.isSuccess) {
                refreshTelecomEnvironment()
                "Contact updated"
            } else {
                "Updated local profile metadata (grant Write Contacts for system sync)"
            }
        }
    }

    fun toggleContactStarred(contact: DeviceContactItem) {
        viewModelScope.launch {
            val ok = DeviceContactsAndLogsReader.setContactStarred(appContext, contact.id, !contact.starred)
            if (ok) {
                refreshTelecomEnvironment()
            } else {
                _statusBanner.value = "Grant Write Contacts permission to update Favorites."
            }
        }
    }

    fun deleteDeviceContact(contact: DeviceContactItem) {
        viewModelScope.launch {
            val ok = DeviceContactsAndLogsReader.deleteContact(appContext, contact.id)
            if (ok) {
                _statusBanner.value = "Deleted ${contact.displayName}"
                refreshTelecomEnvironment()
            } else {
                _statusBanner.value = "Grant Write Contacts permission to delete contacts."
            }
        }
    }

    fun fetchGmailContacts(accessToken: String) {
        viewModelScope.launch {
            _isSyncingGmail.value = true
            val res = GoogleContactsSyncManager.fetchPeopleConnections(accessToken)
            _isSyncingGmail.value = false
            res.onSuccess { list ->
                _gmailContacts.value = list
                _statusBanner.value = "Loaded ${list.size} numbers from Gmail Contacts"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to fetch Gmail Contacts"
            }
        }
    }

    fun importGmailContactsToPhone(records: List<GmailContactRecord>, targetAccount: SyncedAccountInfo?) {
        if (records.isEmpty()) return
        viewModelScope.launch {
            var imported = 0
            val existing = _rawContacts.value.map { PhoneNumberNormalizer.tailMatchKey(it.normalizedNumber) }.toSet()
            records.forEach { rec ->
                if (PhoneNumberNormalizer.tailMatchKey(rec.normalizedNumber) !in existing) {
                    val r = DeviceContactsAndLogsReader.createContact(
                        context = appContext,
                        displayName = rec.displayName,
                        phoneNumber = rec.phoneNumber,
                        email = rec.email,
                        organization = rec.organization,
                        note = "Synced from Gmail Contacts",
                        photoUri = null,
                        accountName = targetAccount?.accountName,
                        accountType = targetAccount?.accountType
                    )
                    if (r.isSuccess) imported++
                }
            }
            _statusBanner.value = "Imported $imported new Gmail numbers to Contacts"
            refreshTelecomEnvironment()
        }
    }

    fun saveCallNoteOrReminder(
        phoneNumber: String,
        displayName: String?,
        entryType: String,
        contentText: String,
        reminderAtMillis: Long? = null
    ) {
        val normalized = PhoneNumberNormalizer.normalize(phoneNumber)
        if (normalized.isEmpty() || contentText.isBlank()) return
        viewModelScope.launch {
            dao.upsertCallNoteOrRecording(
                CallNoteOrRecordingEntity(
                    id = UUID.randomUUID().toString(),
                    normalizedNumber = normalized,
                    displayName = displayName,
                    entryType = entryType,
                    contentText = contentText.trim(),
                    reminderAtMillis = reminderAtMillis
                )
            )
            _statusBanner.value = "Saved $entryType for ${displayName ?: phoneNumber}"
        }
    }

    fun deleteCallNoteOrRecording(id: String) {
        viewModelScope.launch { dao.deleteCallNoteOrRecording(id) }
    }

    // --- Dialer ---
    fun appendDialDigit(digit: Char) {
        dtmfPlayer.playDigit(digit)
        _dialInput.value += digit
    }

    fun backspaceDialDigit() {
        if (_dialInput.value.isNotEmpty()) {
            _dialInput.value = _dialInput.value.dropLast(1)
        }
    }

    fun setDialInput(value: String) {
        _dialInput.value = value
    }

    fun selectSimIndex(index: Int) {
        _selectedSimIndex.value = index
    }

    fun placeCellularCall(number: String = _dialInput.value) {
        val target = number.trim()
        if (target.isEmpty()) return
        val simHandle = _simAccounts.value.getOrNull(_selectedSimIndex.value)?.handle
        val launched = TelecomHelper.placePhoneCall(appContext, target, simHandle)
        if (!launched) {
            _statusBanner.value = "Unable to start phone call on this device."
        }
    }

    fun triggerSpeedDial(slot: Int) {
        val s = settings.value
        val number = when (slot) {
            1 -> s.speedDial1
            2 -> s.speedDial2
            3 -> s.speedDial3
            else -> ""
        }
        if (number.isNotBlank()) {
            placeCellularCall(number)
        } else {
            _statusBanner.value = "Speed dial #$slot is empty. Assign it in Settings."
        }
    }

    // --- Caller ID & Blocking ---
    fun lookupNumber(rawNumber: String) {
        if (rawNumber.isBlank()) return
        viewModelScope.launch {
            _isLookingUp.value = true
            val normalized = PhoneNumberNormalizer.normalize(rawNumber)
            val contactMatch = contacts.value.firstOrNull {
                PhoneNumberNormalizer.tailMatchKey(it.normalizedNumber) ==
                    PhoneNumberNormalizer.tailMatchKey(normalized)
            }?.displayName
            _lookupResult.value = callerIdEngine.lookup(rawNumber, contactMatch)
            _isLookingUp.value = false
        }
    }

    fun blockOrWhitelistNumber(phoneNumber: String, listType: String, reason: String) {
        val normalized = PhoneNumberNormalizer.normalize(phoneNumber)
        if (normalized.isEmpty()) return
        viewModelScope.launch {
            cloudRepository.setNumberListRule(phoneNumber, normalized, listType, reason)
            TelecomHelper.syncSystemBlockedNumber(appContext, phoneNumber, listType == "BLACKLIST")
            _statusBanner.value = if (listType == "BLACKLIST") "Blocked $phoneNumber" else "Added $phoneNumber to Whitelist"
            lookupNumber(phoneNumber)
        }
    }

    fun removeBlockedRule(normalizedNumber: String) {
        viewModelScope.launch {
            cloudRepository.removeBlockedNumber(normalizedNumber)
            TelecomHelper.syncSystemBlockedNumber(appContext, normalizedNumber, false)
        }
    }

    fun submitSpamReport(phoneNumber: String, category: String, notes: String) {
        val normalized = PhoneNumberNormalizer.normalize(phoneNumber)
        if (normalized.isEmpty()) return
        viewModelScope.launch {
            val res = cloudRepository.submitSpamReport(phoneNumber, normalized, category, notes)
            _statusBanner.value = if (res.isSuccess) {
                "Report submitted for $phoneNumber ($category)"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to submit report"
            }
            lookupNumber(phoneNumber)
        }
    }

    // --- VoIP & Voice Changer ---
    fun startVoipCall(peerId: String, callType: String) {
        val target = peerId.trim().ifBlank { "room_negm_demo" }
        val fx = voiceConfig.value.mode.wireName
        val quality = _voipState.value.videoQuality
        signalingClient.connect(settings.value.signalingServerUrl, currentUserId)
        NegmVoipConnectionService.notifyOutgoingVoipToTelecom(appContext, target)
        VoipCallForegroundService.start(appContext, target, fx)
        voiceDspEngine.start(enableLocalPlayback = false)

        viewModelScope.launch {
            val sessionId = cloudRepository.createVoipSession(
                calleeUid = target,
                callType = callType,
                sdpOffer = "v=0\r\no=- 1 1 IN IP4 127.0.0.1\r\ns=NEGM_CONNECT\r\n",
                voiceEffect = fx,
                videoQuality = quality
            ).getOrDefault("local_${System.currentTimeMillis()}")

            signalingClient.sendSignal("offer", sessionId, "callType=$callType;fx=$fx")
            _voipState.value = _voipState.value.copy(
                active = true,
                sessionId = sessionId,
                peerId = target,
                callType = callType,
                durationSeconds = 0L
            )
            voipTimerJob?.cancel()
            voipTimerJob = viewModelScope.launch {
                while (_voipState.value.active) {
                    delay(1000)
                    _voipState.value = _voipState.value.copy(
                        durationSeconds = _voipState.value.durationSeconds + 1L
                    )
                }
            }
        }
    }

    fun endVoipCall() {
        val state = _voipState.value
        if (!state.active) return
        voipTimerJob?.cancel()
        voiceDspEngine.stop()
        VoipCallForegroundService.stop(appContext)
        signalingClient.sendSignal("bye", state.sessionId, "ended")

        viewModelScope.launch {
            cloudRepository.updateVoipSession(
                callId = state.sessionId,
                status = "ENDED",
                voiceEffect = voiceConfig.value.mode.wireName,
                videoQuality = state.videoQuality
            )
            cloudRepository.recordVoipHistory(
                VoipHistoryEntity(
                    id = state.sessionId,
                    peerId = state.peerId,
                    callType = state.callType,
                    direction = "OUTGOING",
                    voiceEffect = voiceConfig.value.mode.wireName,
                    durationSeconds = state.durationSeconds
                )
            )
        }
        _voipState.value = VoipActiveState(videoQuality = state.videoQuality)
    }

    fun setVoiceEffect(mode: VoiceEffectMode) {
        voiceDspEngine.setMode(mode)
        val active = _voipState.value
        if (active.active) {
            VoipCallForegroundService.start(appContext, active.peerId, mode.wireName)
            viewModelScope.launch {
                cloudRepository.updateVoipSession(
                    callId = active.sessionId,
                    status = "ACTIVE",
                    voiceEffect = mode.wireName,
                    videoQuality = active.videoQuality
                )
            }
        }
    }

    fun toggleVoipMute() { _voipState.value = _voipState.value.copy(isMuted = !_voipState.value.isMuted) }
    fun toggleVoipSpeaker() { _voipState.value = _voipState.value.copy(isSpeaker = !_voipState.value.isSpeaker) }
    fun toggleVoipBluetooth() { _voipState.value = _voipState.value.copy(isBluetooth = !_voipState.value.isBluetooth) }
    fun switchVoipCamera() { _voipState.value = _voipState.value.copy(isFrontCamera = !_voipState.value.isFrontCamera) }
    fun setVideoQuality(quality: String) { _voipState.value = _voipState.value.copy(videoQuality = quality) }
    fun setScreenSharing(active: Boolean) { _voipState.value = _voipState.value.copy(isScreenSharing = active) }

    // --- Encrypted Messenger ---
    fun selectChat(chatId: String?) { _selectedChatId.value = chatId }

    fun openOrCreateDirectChat(title: String, phoneOrUid: String, onReady: () -> Unit) {
        viewModelScope.launch {
            val normalized = PhoneNumberNormalizer.normalize(phoneOrUid).ifBlank { phoneOrUid.trim() }
            val existing = chats.value.firstOrNull {
                it.title.equals(title, ignoreCase = true) || normalized in it.memberUids
            }
            if (existing != null) {
                _selectedChatId.value = existing.id
                onReady()
            } else {
                val res = cloudRepository.createChatRoom(title, false, listOf(normalized))
                res.onSuccess { newId ->
                    _selectedChatId.value = newId
                    onReady()
                }.onFailure {
                    _statusBanner.value = it.localizedMessage
                }
            }
        }
    }

    fun createChat(title: String, isGroup: Boolean, participantUid: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val extra = participantUid.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val res = cloudRepository.createChatRoom(title.trim(), isGroup, extra)
            res.onSuccess { newId -> _selectedChatId.value = newId }
            res.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun sendMessage(
        chat: ChatRoomDoc,
        plaintext: String,
        messageType: String = "TEXT",
        replyToId: String? = null,
        replyPreview: String? = null,
        attachmentName: String? = null
    ) {
        if (plaintext.isBlank()) return
        val members = chat.memberUids.ifEmpty { listOf(currentUserId) }
        val encrypted = NegmCryptoEngine.encrypt(plaintext, chat.id, members)
        viewModelScope.launch {
            cloudRepository.sendEncryptedMessage(
                chatId = chat.id,
                memberUids = members,
                messageType = messageType,
                ciphertext = encrypted.ciphertextBase64,
                iv = encrypted.ivBase64,
                replyToId = replyToId,
                replyPreview = replyPreview,
                attachmentName = attachmentName
            )
        }
    }

    fun togglePinChat(chat: ChatRoomDoc) {
        viewModelScope.launch { cloudRepository.togglePinChat(chat.id, chat.pinnedBy, currentUserId) }
    }

    fun decryptMessage(chat: ChatRoomDoc, msg: ChatMessageDoc): String {
        val members = msg.memberUids.ifEmpty { chat.memberUids.ifEmpty { listOf(currentUserId) } }
        return NegmCryptoEngine.decrypt(msg.ciphertext, msg.iv, chat.id, members)
    }

    fun startVoiceNoteRecording(): Boolean {
        return try {
            val file = File(appContext.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(16000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            audioRecorder = recorder
            recordedVoiceFile = file
            true
        } catch (e: Exception) {
            _statusBanner.value = "Microphone recording failed: ${e.localizedMessage}"
            false
        }
    }

    fun stopAndSendVoiceNote(chat: ChatRoomDoc) {
        val file = recordedVoiceFile
        try { audioRecorder?.stop() } catch (_: Exception) {}
        finally {
            try { audioRecorder?.release() } catch (_: Exception) {}
            audioRecorder = null
        }
        if (file != null && file.exists()) {
            val bytes = file.readBytes()
            val snippet = if (bytes.size > 4096) Base64.encodeToString(bytes.copyOf(4096), Base64.NO_WRAP) else Base64.encodeToString(bytes, Base64.NO_WRAP)
            sendMessage(
                chat = chat,
                plaintext = "Voice note (${bytes.size / 1024} KB) • audio_preview_b64:$snippet",
                messageType = "VOICE",
                attachmentName = file.name
            )
        }
    }

    // --- NEGM AI Assistant ---
    fun runAiTask(prompt: String, taskLabel: String) {
        if (prompt.isBlank()) return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            aiRepository.streamPrompt(prompt, taskLabel).collect { state -> _aiState.value = state }
        }
    }

    fun transcribeLastRecordedVoiceNote() {
        val file = recordedVoiceFile
        if (file == null || !file.exists()) {
            _aiState.value = AiResultState.Error("Record a voice note in Messenger first to transcribe it with Gemini.")
            return
        }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            aiRepository.transcribeAudio(file.readBytes()).collect { state -> _aiState.value = state }
        }
    }

    fun setAiProviderMode(mode: AiProviderMode) { _aiProviderMode.value = mode }

    // --- Settings Updaters ---
    fun setDarkMode(enabled: Boolean) { viewModelScope.launch { prefs.setDarkMode(enabled); syncUserProfile() } }
    fun setLanguage(code: String) { viewModelScope.launch { prefs.setLanguage(code); syncUserProfile() } }
    fun setHapticFeedback(enabled: Boolean) { viewModelScope.launch { prefs.setHapticFeedback(enabled) } }
    fun setCompactCards(enabled: Boolean) { viewModelScope.launch { prefs.setCompactCards(enabled) } }

    fun updateUserProfile(name: String, status: String, photoUri: Uri?) {
        viewModelScope.launch {
            prefs.setUserProfileDetails(name, status)
            if (photoUri != null) {
                val durable = DeviceContactsAndLogsReader.copyPhotoToDurableStorage(appContext, photoUri, "self_profile")
                if (durable != null) prefs.setUserPhotoUri(durable)
            }
            syncUserProfile()
            _statusBanner.value = "Account profile saved"
        }
    }

    fun setAiConsent(enabled: Boolean) { viewModelScope.launch { prefs.setAiConsent(enabled); syncUserProfile() } }
    fun setContactSyncConsent(enabled: Boolean) { viewModelScope.launch { prefs.setContactSyncConsent(enabled); syncUserProfile() } }
    fun setAutoScreenSpam(enabled: Boolean) { viewModelScope.launch { prefs.setAutoScreenSpam(enabled) } }
    fun setAppLockEnabled(enabled: Boolean) { viewModelScope.launch { prefs.setAppLockEnabled(enabled) } }
    fun setShareAvailability(enabled: Boolean) { viewModelScope.launch { prefs.setShareAvailability(enabled) } }
    fun setHideCallerId(enabled: Boolean) { viewModelScope.launch { prefs.setHideCallerId(enabled) } }

    fun setNotificationSettings(missed: Boolean, spam: Boolean, vibrate: Boolean, msgSound: Boolean) {
        viewModelScope.launch { prefs.setNotificationSettings(missed, spam, vibrate, msgSound) }
    }

    fun setCallSettings(autoSpeaker: Boolean, flashOnRing: Boolean, quickReply: String) {
        viewModelScope.launch { prefs.setCallSettings(autoSpeaker, flashOnRing, quickReply) }
    }

    fun setVideoSettings(quality: String, mirrorFront: Boolean, hdBandwidth: Boolean) {
        viewModelScope.launch {
            prefs.setVideoSettings(quality, mirrorFront, hdBandwidth)
            _voipState.value = _voipState.value.copy(videoQuality = quality)
        }
    }

    fun setVoiceStudioDefaults(effect: String, noiseReduction: Boolean, voiceEnhancement: Boolean) {
        viewModelScope.launch {
            prefs.setVoiceStudioDefaults(effect, noiseReduction, voiceEnhancement)
            VoiceEffectMode.entries.firstOrNull { it.name == effect }?.let { voiceDspEngine.setMode(it) }
            voiceDspEngine.setNoiseReduction(noiseReduction)
            voiceDspEngine.setVoiceEnhancement(voiceEnhancement)
        }
    }

    fun setCallerIdSettings(screenUnknown: Boolean, suspiciousBanner: Boolean, autoBlockTop: Boolean) {
        viewModelScope.launch { prefs.setCallerIdSettings(screenUnknown, suspiciousBanner, autoBlockTop) }
    }

    fun setAiAutoPhishing(enabled: Boolean) { viewModelScope.launch { prefs.setAiAutoPhishing(enabled) } }
    fun setSignalingUrl(url: String) { viewModelScope.launch { prefs.setSignalingServerUrl(url) } }
    fun setSpeedDial(slot: Int, number: String) { viewModelScope.launch { prefs.setSpeedDial(slot, number) } }

    fun clearLocalCaches() {
        viewModelScope.launch {
            dao.clearLocalChats()
            dao.clearLocalMessages()
            dao.clearVoipHistory()
            _statusBanner.value = "Cleared local message & VoIP caches."
        }
    }

    fun revokeAllDevices() {
        viewModelScope.launch {
            val res = cloudRepository.revokeAllOtherDevices(currentUserId)
            _statusBanner.value = if (res.isSuccess) "All connected sessions marked revoked." else "Unable to revoke sessions."
        }
    }

    fun deleteAccountAndData(onDone: () -> Unit) {
        viewModelScope.launch {
            cloudRepository.deleteAccountAndData(currentUserId)
            onDone()
        }
    }

    override fun onCleared() {
        super.onCleared()
        dtmfPlayer.release()
        voiceDspEngine.stop()
        signalingClient.disconnect()
    }
}
