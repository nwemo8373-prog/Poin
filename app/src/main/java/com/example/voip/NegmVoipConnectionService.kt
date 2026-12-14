package com.example.voip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class NegmVoipConnection(private val peerLabel: String) : Connection() {
    init {
        connectionProperties = PROPERTY_SELF_MANAGED
        audioModeIsVoip = true
        setCallerDisplayName(peerLabel, TelecomManager.PRESENTATION_ALLOWED)
    }

    override fun onAnswer() {
        setActive()
    }

    override fun onReject() {
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
        destroy()
    }

    override fun onDisconnect() {
        setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
        destroy()
    }

    override fun onAbort() {
        setDisconnected(DisconnectCause(DisconnectCause.CANCELED))
        destroy()
    }
}

class NegmVoipConnectionService : ConnectionService() {
    override fun onCreateOutgoingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        val peer = request?.address?.schemeSpecificPart ?: "NEGM VoIP"
        return NegmVoipConnection(peer).apply {
            setDialing()
            setActive()
        }
    }

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        val peer = request?.address?.schemeSpecificPart ?: "NEGM VoIP"
        return NegmVoipConnection(peer).apply {
            setRinging()
        }
    }

    companion object {
        private const val ACCOUNT_ID = "negm_connect_voip_account"

        fun registerVoipPhoneAccount(context: Context): PhoneAccountHandle? {
            return try {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                    ?: return null
                val handle = PhoneAccountHandle(
                    ComponentName(context, NegmVoipConnectionService::class.java),
                    ACCOUNT_ID
                )
                val account = PhoneAccount.builder(handle, "NEGM CONNECT VoIP")
                    .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                    .build()
                telecom.registerPhoneAccount(account)
                handle
            } catch (e: Exception) {
                Log.w("NegmVoipConn", "Unable to register self-managed VoIP account", e)
                null
            }
        }

        fun notifyOutgoingVoipToTelecom(context: Context, peerId: String) {
            try {
                val handle = registerVoipPhoneAccount(context) ?: return
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                    ?: return
                val extras = Bundle().apply {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
                telecom.placeCall(Uri.fromParts("sip", peerId, null), extras)
            } catch (e: SecurityException) {
                Log.w("NegmVoipConn", "Self-managed call registration skipped", e)
            } catch (e: Exception) {
                Log.w("NegmVoipConn", "Self-managed call error", e)
            }
        }
    }
}

class VoipCallForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val peerName = intent?.getStringExtra(EXTRA_PEER_NAME) ?: "NEGM VoIP"
        val voiceEffect = intent?.getStringExtra(EXTRA_VOICE_FX) ?: "NONE"
        val notification = buildNotification(peerName, voiceEffect)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    private fun buildNotification(peerName: String, voiceEffect: String): Notification {
        ensureChannel(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val fxText = if (voiceEffect == "NONE") "HD Audio" else "Voice FX: $voiceEffect"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("NEGM VoIP • $peerName")
            .setContentText(fxText)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingOpen)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "negm_voip_calls"
        private const val NOTIFICATION_ID = 4401
        const val ACTION_STOP = "com.example.voip.STOP_SERVICE"
        const val EXTRA_PEER_NAME = "peer_name"
        const val EXTRA_VOICE_FX = "voice_fx"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            "NEGM VoIP Calls",
                            NotificationManager.IMPORTANCE_HIGH
                        )
                    )
                }
            }
        }

        fun start(context: Context, peerName: String, voiceEffect: String) {
            try {
                val intent = Intent(context, VoipCallForegroundService::class.java).apply {
                    putExtra(EXTRA_PEER_NAME, peerName)
                    putExtra(EXTRA_VOICE_FX, voiceEffect)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w("VoipFgService", "Foreground service start skipped", e)
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, VoipCallForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
