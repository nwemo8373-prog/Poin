package com.example.voip

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class SignalingStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING
}

data class IceServerConfig(
    val stunUrl: String = "stun:stun.l.google.com:19302",
    val turnUrl: String? = null
)

class SignalingClient {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val _status = MutableStateFlow(SignalingStatus.DISCONNECTED)
    val status: StateFlow<SignalingStatus> = _status.asStateFlow()

    private val _lastSignalLog = MutableStateFlow("")
    val lastSignalLog: StateFlow<String> = _lastSignalLog.asStateFlow()

    private var webSocket: WebSocket? = null
    private var currentUrl: String = ""
    private var currentUserId: String = ""
    private var shouldReconnect = false
    private var reconnectAttempt = 0

    val iceServers = listOf(
        IceServerConfig("stun:stun.l.google.com:19302"),
        IceServerConfig("stun:stun1.l.google.com:19302")
    )

    fun connect(serverUrl: String, userId: String) {
        if (serverUrl.isBlank() || serverUrl.contains("example.com")) {
            // Firestore signaling remains active even when custom WS server is not deployed yet
            _status.value = SignalingStatus.DISCONNECTED
            _lastSignalLog.value = "Using Firestore VoIP Signaling (configure custom WS URL in Settings for dedicated Node server)"
            return
        }
        currentUrl = serverUrl
        currentUserId = userId
        shouldReconnect = true
        openSocket()
    }

    private fun openSocket() {
        webSocket?.cancel()
        _status.value = if (reconnectAttempt > 0) SignalingStatus.RECONNECTING else SignalingStatus.CONNECTING
        val request = Request.Builder().url(currentUrl).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                _status.value = SignalingStatus.CONNECTED
                val hello = JSONObject().apply {
                    put("type", "register")
                    put("userId", currentUserId)
                }
                webSocket.send(hello.toString())
                _lastSignalLog.value = "Connected to WebSocket signaling"
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                _lastSignalLog.value = text.take(180)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                _status.value = SignalingStatus.DISCONNECTED
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Signaling socket failed: ${t.message}")
                _status.value = SignalingStatus.DISCONNECTED
                _lastSignalLog.value = "WS unavailable: ${t.localizedMessage ?: "offline"}"
                if (shouldReconnect && reconnectAttempt < 3) {
                    reconnectAttempt++
                    scope.launch {
                        delay(2000L * reconnectAttempt)
                        if (shouldReconnect) openSocket()
                    }
                }
            }
        })
    }

    fun sendSignal(type: String, roomId: String, payload: String) {
        val json = JSONObject().apply {
            put("type", type)
            put("roomId", roomId)
            put("sender", currentUserId)
            put("payload", payload)
        }
        webSocket?.send(json.toString())
    }

    fun disconnect() {
        shouldReconnect = false
        webSocket?.close(1000, "Client closed")
        webSocket = null
        _status.value = SignalingStatus.DISCONNECTED
    }

    companion object {
        private const val TAG = "SignalingClient"
    }
}
