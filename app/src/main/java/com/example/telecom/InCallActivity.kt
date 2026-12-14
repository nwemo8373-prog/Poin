package com.example.telecom

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.callerid.PhoneNumberNormalizer
import com.example.core.NegmSettings
import com.example.core.UserPreferences
import com.example.data.local.CallNoteOrRecordingEntity
import com.example.data.local.NegmDatabase
import com.example.ui.components.NegmContactAvatar
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.MetallicGoldDim
import com.example.ui.theme.NegmConnectTheme
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs = remember { UserPreferences(applicationContext) }
            val settings by prefs.settingsFlow.collectAsStateWithLifecycle(initialValue = NegmSettings())
            NegmConnectTheme(darkTheme = true, isArabic = settings.languageCode == "ar") {
                val callState by CallStateHolder.activeCallUi.collectAsStateWithLifecycle()
                LaunchedEffect(callState) {
                    if (callState == null || callState?.phase == ActiveCallPhase.ENDED) {
                        delay(500)
                        finish()
                    }
                }
                Surface(modifier = Modifier.fillMaxSize(), color = ObsidianBlack) {
                    callState?.let { InCallScreen(it, settings) }
                }
            }
        }
    }
}

@Composable
private fun InCallScreen(state: ActiveCallUiState, settings: NegmSettings) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var showKeypad by remember { mutableStateOf(false) }
    var showQuickReplies by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) CallStateHolder.toggleMicRecordingNote(context)
    }

    LaunchedEffect(state.phase, state.connectedAtMillis) {
        while (state.phase == ActiveCallPhase.ACTIVE && state.connectedAtMillis != null) {
            elapsedSeconds = ((System.currentTimeMillis() - state.connectedAtMillis) / 1000L).coerceAtLeast(0L)
            delay(1000)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "ringPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulseScale"
    )

    val statusText = when (state.phase) {
        ActiveCallPhase.RINGING -> stringResource(R.string.incall_state_ringing)
        ActiveCallPhase.DIALING -> stringResource(R.string.incall_state_dialing)
        ActiveCallPhase.ACTIVE -> String.format("%02d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
        ActiveCallPhase.HOLDING -> stringResource(R.string.incall_state_holding)
        ActiveCallPhase.ENDED -> stringResource(R.string.incall_state_ended)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MetallicGoldDim.copy(alpha = 0.35f), ObsidianBlack, ObsidianSurface, ObsidianBlack)
                )
            )
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Caller Identity & Animated Ring Halo
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "NEGM CONNECT • TELECOM",
                style = MaterialTheme.typography.labelSmall,
                color = MetallicGold
            )
            Spacer(modifier = Modifier.height(20.dp))

            Box(contentAlignment = Alignment.Center) {
                if (state.phase == ActiveCallPhase.RINGING || state.phase == ActiveCallPhase.DIALING) {
                    Box(
                        modifier = Modifier
                            .size(134.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .border(1.5.dp, MetallicGold.copy(alpha = 0.45f), CircleShape)
                    )
                }
                NegmContactAvatar(
                    displayName = state.callerName ?: state.phoneNumber,
                    photoUri = state.photoUri?.toString(),
                    size = 104.dp,
                    goldRing = true
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = state.callerName ?: state.phoneNumber,
                style = MaterialTheme.typography.headlineMedium,
                color = PureWhite,
                fontWeight = FontWeight.Bold
            )
            if (state.callerName != null) {
                Text(
                    text = state.phoneNumber,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = MetallicGold
            )

            if (state.isRecordingNote) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(CrimsonAlert.copy(alpha = 0.2f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(12.dp))
                    Text("REC • Mic Note Active", style = MaterialTheme.typography.labelSmall, color = PureWhite)
                }
            }

            if (!feedbackBanner.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(feedbackBanner!!, style = MaterialTheme.typography.bodyMedium, color = EmeraldTrust)
            }

            if (!state.spamWarning.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonAlert.copy(alpha = 0.22f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonAlert)
                        Text(state.spamWarning, color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Optional Quick-Reply SMS Panel during Ringing
        AnimatedVisibility(visible = showQuickReplies && state.phase == ActiveCallPhase.RINGING) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.quick_reply_reject_title), style = MaterialTheme.typography.labelLarge, color = MetallicGold)
                    listOf(
                        settings.quickReplyTemplate,
                        "في اجتماع الآن، سأتصل بك لاحقاً",
                        "مشغول الآن، أرسل لي رسالة",
                        "I'm in a meeting, I'll call you back."
                    ).distinct().forEach { msg ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianSurface)
                                .clickable { CallStateHolder.rejectWithQuickReply(msg) }
                                .padding(12.dp)
                        ) {
                            Text(msg, color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // Optional DTMF Keypad
        AnimatedVisibility(visible = showKeypad) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    listOf('1', '2', '3'),
                    listOf('4', '5', '6'),
                    listOf('7', '8', '9'),
                    listOf('*', '0', '#')
                ).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        row.forEach { d ->
                            TextButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    CallStateHolder.sendDtmf(d)
                                },
                                modifier = Modifier.size(56.dp)
                            ) {
                                Text(d.toString(), style = MaterialTheme.typography.titleLarge, color = PureWhite)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Controls
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.phase == ActiveCallPhase.RINGING) {
                // Rich Ringing Actions: Quick Reply, Remind Callback, Silence Ringer, Record Mic Memo, Block & Reject
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    InCallControlTile(
                        icon = Icons.Default.Message,
                        label = stringResource(R.string.incall_reply_sms),
                        active = showQuickReplies,
                        onClick = { showQuickReplies = !showQuickReplies }
                    )
                    InCallControlTile(
                        icon = Icons.Default.Alarm,
                        label = stringResource(R.string.incall_remind),
                        active = false,
                        onClick = {
                            scope.launch {
                                val normalized = PhoneNumberNormalizer.normalize(state.phoneNumber).ifBlank { state.phoneNumber }
                                NegmDatabase.getInstance(context.applicationContext).negmDao().upsertCallNoteOrRecording(
                                    CallNoteOrRecordingEntity(
                                        id = UUID.randomUUID().toString(),
                                        normalizedNumber = normalized,
                                        displayName = state.callerName,
                                        entryType = "REMINDER",
                                        contentText = "Callback reminder set from ringing call",
                                        reminderAtMillis = System.currentTimeMillis() + 15 * 60_000L
                                    )
                                )
                                feedbackBanner = "Callback reminder saved"
                            }
                        }
                    )
                    InCallControlTile(
                        icon = Icons.AutoMirrored.Filled.VolumeOff,
                        label = stringResource(R.string.incall_silence),
                        active = state.isRingerSilenced,
                        onClick = { CallStateHolder.silenceRinger(context) }
                    )
                    InCallControlTile(
                        icon = if (state.isRecordingNote) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        label = stringResource(R.string.incall_record),
                        active = state.isRecordingNote,
                        onClick = {
                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (ok) CallStateHolder.toggleMicRecordingNote(context)
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )
                    InCallControlTile(
                        icon = Icons.Default.Block,
                        label = stringResource(R.string.incall_block_reject),
                        active = false,
                        onClick = { CallStateHolder.blockAndRejectCaller(context) }
                    )
                }
            } else {
                // Rich Active Call Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    InCallControlTile(
                        icon = if (state.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = stringResource(R.string.incall_mute),
                        active = state.isMuted,
                        onClick = { CallStateHolder.toggleMute() }
                    )
                    InCallControlTile(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        label = stringResource(R.string.incall_speaker),
                        active = state.isSpeakerOn,
                        onClick = { CallStateHolder.toggleSpeaker() }
                    )
                    InCallControlTile(
                        icon = Icons.Default.BluetoothAudio,
                        label = stringResource(R.string.incall_bluetooth),
                        active = state.isBluetoothOn,
                        onClick = { CallStateHolder.toggleBluetooth() }
                    )
                    InCallControlTile(
                        icon = Icons.Default.Pause,
                        label = stringResource(R.string.incall_hold),
                        active = state.phase == ActiveCallPhase.HOLDING,
                        onClick = { CallStateHolder.toggleHold() }
                    )
                    InCallControlTile(
                        icon = Icons.Default.Dialpad,
                        label = stringResource(R.string.incall_keypad),
                        active = showKeypad,
                        onClick = { showKeypad = !showKeypad }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    InCallControlTile(
                        icon = if (state.isRecordingNote) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        label = stringResource(R.string.incall_record),
                        active = state.isRecordingNote,
                        onClick = {
                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (ok) CallStateHolder.toggleMicRecordingNote(context)
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )
                    InCallControlTile(
                        icon = Icons.Default.EditNote,
                        label = stringResource(R.string.incall_note),
                        active = false,
                        onClick = { showNoteDialog = true }
                    )
                    InCallControlTile(
                        icon = Icons.Default.Block,
                        label = stringResource(R.string.block_number),
                        active = false,
                        onClick = { CallStateHolder.blockAndRejectCaller(context) }
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(38.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.phase == ActiveCallPhase.RINGING) {
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            CallStateHolder.rejectOrDisconnect()
                        },
                        modifier = Modifier.size(74.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = CrimsonAlert)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = stringResource(R.string.incall_decline), tint = PureWhite, modifier = Modifier.size(30.dp))
                    }
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            CallStateHolder.answer()
                        },
                        modifier = Modifier.size(74.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = EmeraldTrust)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = stringResource(R.string.incall_answer), tint = ObsidianBlack, modifier = Modifier.size(30.dp))
                    }
                } else {
                    FilledIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            CallStateHolder.rejectOrDisconnect()
                        },
                        modifier = Modifier.size(74.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = CrimsonAlert)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = stringResource(R.string.incall_end), tint = PureWhite, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            containerColor = ObsidianCard,
            title = { Text(stringResource(R.string.incall_note), color = MetallicGold) },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    placeholder = { Text(stringResource(R.string.add_note_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteDraft.isNotBlank()) {
                            scope.launch {
                                val normalized = PhoneNumberNormalizer.normalize(state.phoneNumber).ifBlank { state.phoneNumber }
                                NegmDatabase.getInstance(context.applicationContext).negmDao().upsertCallNoteOrRecording(
                                    CallNoteOrRecordingEntity(
                                        id = UUID.randomUUID().toString(),
                                        normalizedNumber = normalized,
                                        displayName = state.callerName,
                                        entryType = "NOTE",
                                        contentText = noteDraft.trim()
                                    )
                                )
                                feedbackBanner = "Note saved"
                                noteDraft = ""
                            }
                        }
                        showNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack)
                ) { Text(stringResource(R.string.save_action)) }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text(stringResource(R.string.close_action)) }
            }
        )
    }
}

@Composable
private fun InCallControlTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(52.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (active) MetallicGold else ObsidianCard,
                contentColor = if (active) ObsidianBlack else PureWhite
            )
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) MetallicGold else PureWhite
        )
    }
}
