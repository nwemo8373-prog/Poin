package com.example.telecom

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallScreeningService
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.util.Log
import com.example.callerid.PhoneNumberNormalizer
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.CallNoteOrRecordingEntity
import com.example.data.local.NegmDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class ActiveCallPhase {
    RINGING,
    DIALING,
    ACTIVE,
    HOLDING,
    ENDED
}

data class ActiveCallUiState(
    val phoneNumber: String,
    val callerName: String?,
    val photoUri: Uri? = null,
    val phase: ActiveCallPhase,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isBluetoothOn: Boolean = false,
    val isRecordingNote: Boolean = false,
    val isRingerSilenced: Boolean = false,
    val connectedAtMillis: Long? = null,
    val spamWarning: String? = null
)

object CallStateHolder {
    private val _activeCallUi = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCallUi: StateFlow<ActiveCallUiState?> = _activeCallUi.asStateFlow()

    var currentCall: Call? = null
    var inCallService: NegmInCallService? = null

    private var activeRecorder: MediaRecorder? = null
    private var activeRecordingFile: File? = null
    private var isRecordingFlag = false
    private var ringerSilencedFlag = false

    fun updateFromCall(
        call: Call?,
        audioState: CallAudioState?,
        spamWarning: String? = _activeCallUi.value?.spamWarning
    ) {
        currentCall = call
        if (call == null) {
            stopNoteRecordingInternal(null)
            ringerSilencedFlag = false
            _activeCallUi.value = null
            return
        }
        val details = call.details
        val number = details?.handle?.schemeSpecificPart ?: "Unknown"
        val displayName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            details?.contactDisplayName?.takeIf { it.isNotBlank() }
                ?: details?.callerDisplayName?.takeIf { it.isNotBlank() }
        } else {
            details?.callerDisplayName?.takeIf { it.isNotBlank() }
        }
        val stateCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            details?.state ?: @Suppress("DEPRECATION") call.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
        val phase = when (stateCode) {
            Call.STATE_RINGING -> ActiveCallPhase.RINGING
            Call.STATE_DIALING, Call.STATE_CONNECTING -> ActiveCallPhase.DIALING
            Call.STATE_ACTIVE -> ActiveCallPhase.ACTIVE
            Call.STATE_HOLDING -> ActiveCallPhase.HOLDING
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> ActiveCallPhase.ENDED
            else -> ActiveCallPhase.DIALING
        }
        val connectTime = details?.connectTimeMillis?.takeIf { it > 0L }
            ?: if (phase == ActiveCallPhase.ACTIVE) (_activeCallUi.value?.connectedAtMillis ?: System.currentTimeMillis()) else null

        val route = audioState?.route ?: CallAudioState.ROUTE_EARPIECE
        _activeCallUi.value = ActiveCallUiState(
            phoneNumber = number,
            callerName = displayName,
            photoUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) details?.contactPhotoUri else null,
            phase = phase,
            isMuted = audioState?.isMuted == true,
            isSpeakerOn = (route and CallAudioState.ROUTE_SPEAKER) != 0,
            isBluetoothOn = (route and CallAudioState.ROUTE_BLUETOOTH) != 0,
            isRecordingNote = isRecordingFlag,
            isRingerSilenced = ringerSilencedFlag,
            connectedAtMillis = connectTime,
            spamWarning = spamWarning
        )
    }

    fun answer() {
        currentCall?.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectOrDisconnect() {
        val call = currentCall ?: return
        val stateCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details?.state ?: @Suppress("DEPRECATION") call.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
        if (stateCode == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call.disconnect()
        }
    }

    fun rejectWithQuickReply(message: String) {
        val call = currentCall ?: return
        try {
            call.reject(true, message)
        } catch (_: Exception) {
            call.reject(false, null)
        }
    }

    fun silenceRinger(context: Context) {
        ringerSilencedFlag = true
        try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            @Suppress("DEPRECATION")
            tm?.silenceRinger()
        } catch (_: Exception) {
        }
        _activeCallUi.value = _activeCallUi.value?.copy(isRingerSilenced = true)
    }

    fun toggleHold() {
        val call = currentCall ?: return
        if (_activeCallUi.value?.phase == ActiveCallPhase.HOLDING) {
            call.unhold()
        } else {
            call.hold()
        }
    }

    fun toggleMute() {
        val muted = !(_activeCallUi.value?.isMuted == true)
        inCallService?.setMuted(muted)
    }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val speakerOn = !(_activeCallUi.value?.isSpeakerOn == true)
        val route = if (speakerOn) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE
        inCallService?.setAudioRoute(route)
    }

    @Suppress("DEPRECATION")
    fun toggleBluetooth() {
        val btOn = !(_activeCallUi.value?.isBluetoothOn == true)
        val route = if (btOn) CallAudioState.ROUTE_BLUETOOTH else CallAudioState.ROUTE_WIRED_OR_EARPIECE
        inCallService?.setAudioRoute(route)
    }

    fun sendDtmf(digit: Char) {
        currentCall?.playDtmfTone(digit)
        currentCall?.stopDtmfTone()
    }

    fun toggleMicRecordingNote(context: Context): Boolean {
        if (isRecordingFlag) {
            stopNoteRecordingInternal(context)
            return false
        }
        return try {
            val dir = File(context.filesDir, "call_recordings").apply { mkdirs() }
            val file = File(dir, "call_note_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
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
            activeRecorder = recorder
            activeRecordingFile = file
            isRecordingFlag = true
            _activeCallUi.value = _activeCallUi.value?.copy(isRecordingNote = true)
            true
        } catch (e: Exception) {
            Log.e("NegmInCall", "Mic note recording failed", e)
            isRecordingFlag = false
            false
        }
    }

    private fun stopNoteRecordingInternal(context: Context?) {
        val file = activeRecordingFile
        try {
            activeRecorder?.stop()
        } catch (_: Exception) {
        } finally {
            try { activeRecorder?.release() } catch (_: Exception) {}
            activeRecorder = null
            activeRecordingFile = null
            isRecordingFlag = false
            _activeCallUi.value = _activeCallUi.value?.copy(isRecordingNote = false)
        }

        if (context != null && file != null && file.exists()) {
            val ui = _activeCallUi.value
            val normalized = PhoneNumberNormalizer.normalize(ui?.phoneNumber.orEmpty()).ifBlank { "unknown" }
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                NegmDatabase.getInstance(context.applicationContext).negmDao().upsertCallNoteOrRecording(
                    CallNoteOrRecordingEntity(
                        id = UUID.randomUUID().toString(),
                        normalizedNumber = normalized,
                        displayName = ui?.callerName,
                        entryType = "RECORDING",
                        contentText = "Audio Memo (${file.length() / 1024} KB)",
                        filePath = file.absolutePath
                    )
                )
            }
        }
    }

    fun blockAndRejectCaller(context: Context) {
        val ui = _activeCallUi.value ?: return
        val normalized = PhoneNumberNormalizer.normalize(ui.phoneNumber)
        if (normalized.isNotEmpty()) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                NegmDatabase.getInstance(context.applicationContext).negmDao().upsertBlockedNumber(
                    BlockedNumberEntity(
                        normalizedNumber = normalized,
                        phoneNumber = ui.phoneNumber,
                        listType = "BLACKLIST",
                        reason = "Blocked during incoming ring"
                    )
                )
                TelecomHelper.syncSystemBlockedNumber(context.applicationContext, ui.phoneNumber, true)
            }
        }
        rejectOrDisconnect()
    }
}

class NegmInCallService : InCallService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            @Suppress("DEPRECATION")
            CallStateHolder.updateFromCall(call, callAudioState)
            if (state == Call.STATE_DISCONNECTED) {
                CallStateHolder.updateFromCall(null, null, null)
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            @Suppress("DEPRECATION")
            CallStateHolder.updateFromCall(call, callAudioState)
        }
    }

    override fun onCreate() {
        super.onCreate()
        CallStateHolder.inCallService = this
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        call.registerCallback(callCallback)
        @Suppress("DEPRECATION")
        CallStateHolder.updateFromCall(call, callAudioState, null)

        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        val normalized = PhoneNumberNormalizer.normalize(number)
        if (normalized.isNotEmpty()) {
            serviceScope.launch {
                val dao = NegmDatabase.getInstance(applicationContext).negmDao()
                val cached = dao.findCachedCaller(normalized)
                val blocked = dao.findBlockedNumber(normalized)
                val warning = when {
                    blocked?.listType == "BLACKLIST" -> "Blacklisted Number (${blocked.reason})"
                    cached != null && cached.trustScore < 35 ->
                        "Suspected ${cached.category} (${cached.spamReportCount} reports)"
                    else -> null
                }
                if (warning != null && CallStateHolder.currentCall == call) {
                    @Suppress("DEPRECATION")
                    CallStateHolder.updateFromCall(call, callAudioState, warning)
                }
            }
        }

        val intent = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        if (CallStateHolder.currentCall == call) {
            CallStateHolder.updateFromCall(null, null, null)
        }
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        CallStateHolder.updateFromCall(CallStateHolder.currentCall, audioState)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (CallStateHolder.inCallService == this) {
            CallStateHolder.inCallService = null
        }
    }
}

class NegmCallScreeningService : CallScreeningService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        val rawNumber = callDetails.handle?.schemeSpecificPart.orEmpty()
        val normalized = PhoneNumberNormalizer.normalize(rawNumber)
        scope.launch {
            try {
                val dao = NegmDatabase.getInstance(applicationContext).negmDao()
                val blocked = if (normalized.isNotEmpty()) dao.findBlockedNumber(normalized) else null
                val cached = if (normalized.isNotEmpty()) dao.findCachedCaller(normalized) else null

                val shouldBlock = blocked?.listType == "BLACKLIST" ||
                    (blocked?.listType != "WHITELIST" && cached != null && cached.trustScore <= 15 && cached.spamReportCount >= 5)

                val response = if (shouldBlock) {
                    CallResponse.Builder()
                        .setDisallowCall(true)
                        .setRejectCall(true)
                        .setSkipNotification(true)
                        .setSkipCallLog(false)
                        .build()
                } else {
                    CallResponse.Builder()
                        .setDisallowCall(false)
                        .setRejectCall(false)
                        .build()
                }
                respondToCall(callDetails, response)
            } catch (e: Exception) {
                Log.e("NegmScreening", "Error screening call", e)
                respondToCall(callDetails, CallResponse.Builder().build())
            }
        }
    }
}
