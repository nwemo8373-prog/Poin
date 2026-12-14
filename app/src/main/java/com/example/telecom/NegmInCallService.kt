package com.example.telecom

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallScreeningService
import android.telecom.InCallService
import android.util.Log
import com.example.callerid.PhoneNumberNormalizer
import com.example.data.local.NegmDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
    val connectedAtMillis: Long? = null,
    val spamWarning: String? = null
)

object CallStateHolder {
    private val _activeCallUi = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCallUi: StateFlow<ActiveCallUiState?> = _activeCallUi.asStateFlow()

    var currentCall: Call? = null
    var inCallService: NegmInCallService? = null

    fun updateFromCall(call: Call?, audioState: CallAudioState?, spamWarning: String? = _activeCallUi.value?.spamWarning) {
        currentCall = call
        if (call == null) {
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

        // Check local caller cache / blacklist for spam warning banner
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
