package com.example.telecom

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.NegmConnectTheme
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NegmConnectTheme(darkTheme = true, isArabic = false) {
                val callState by CallStateHolder.activeCallUi.collectAsStateWithLifecycle()
                LaunchedEffect(callState) {
                    if (callState == null || callState?.phase == ActiveCallPhase.ENDED) {
                        delay(500)
                        finish()
                    }
                }
                Surface(modifier = Modifier.fillMaxSize(), color = ObsidianBlack) {
                    callState?.let { InCallScreen(it) }
                }
            }
        }
    }
}

@Composable
private fun InCallScreen(state: ActiveCallUiState) {
    var showKeypad by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.phase, state.connectedAtMillis) {
        while (state.phase == ActiveCallPhase.ACTIVE && state.connectedAtMillis != null) {
            elapsedSeconds = ((System.currentTimeMillis() - state.connectedAtMillis) / 1000L).coerceAtLeast(0L)
            delay(1000)
        }
    }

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
                Brush.verticalGradient(listOf(ObsidianBlack, ObsidianCard, ObsidianBlack))
            )
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "NEGM TELECOM",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(ElectricBlue.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Caller avatar",
                    tint = ElectricCyan,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = state.callerName ?: state.phoneNumber,
                style = MaterialTheme.typography.headlineMedium,
                color = PureWhite
            )
            if (state.callerName != null) {
                Text(
                    text = state.phoneNumber,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = ElectricCyan
            )
            if (!state.spamWarning.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonAlert.copy(alpha = 0.2f)),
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
                                onClick = { CallStateHolder.sendDtmf(d) },
                                modifier = Modifier.size(56.dp)
                            ) {
                                Text(d.toString(), style = MaterialTheme.typography.titleLarge, color = PureWhite)
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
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
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.phase == ActiveCallPhase.RINGING) {
                    FilledIconButton(
                        onClick = { CallStateHolder.rejectOrDisconnect() },
                        modifier = Modifier.size(72.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = CrimsonAlert)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = stringResource(R.string.incall_decline), tint = PureWhite)
                    }
                    FilledIconButton(
                        onClick = { CallStateHolder.answer() },
                        modifier = Modifier.size(72.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = EmeraldTrust)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = stringResource(R.string.incall_answer), tint = ObsidianBlack)
                    }
                } else {
                    FilledIconButton(
                        onClick = { CallStateHolder.rejectOrDisconnect() },
                        modifier = Modifier.size(72.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = CrimsonAlert)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = stringResource(R.string.incall_end), tint = PureWhite)
                    }
                }
            }
        }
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
            modifier = Modifier.size(54.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (active) ElectricBlue else ObsidianCard,
                contentColor = PureWhite
            )
        ) {
            Icon(icon, contentDescription = label)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) ElectricCyan else PureWhite
        )
    }
}
