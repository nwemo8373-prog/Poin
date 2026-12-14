package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.NegmViewModel
import com.example.ui.components.LuxuryCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.MetallicGoldDim
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.voip.VoiceEffectMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoipAndVoiceStudioScreen(
    viewModel: NegmViewModel,
    initialPeerId: String = ""
) {
    val context = LocalContext.current
    var peerInput by remember(initialPeerId) { mutableStateOf(initialPeerId.ifBlank { "negm_room_1" }) }
    val voipState by viewModel.voipState.collectAsStateWithLifecycle()
    val voiceConfig by viewModel.voiceConfig.collectAsStateWithLifecycle()
    val monitorActive by viewModel.isVoiceMonitorActive.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val activeAudioEffects by viewModel.activeAudioEffects.collectAsStateWithLifecycle()
    val signalingStatus by viewModel.signalingClient.status.collectAsStateWithLifecycle()
    val signalingLog by viewModel.signalingClient.lastSignalLog.collectAsStateWithLifecycle()
    val voipHistory by viewModel.voipHistory.collectAsStateWithLifecycle()

    var hasAvPerms by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val avPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasAvPerms = grants[Manifest.permission.RECORD_AUDIO] == true &&
            grants[Manifest.permission.CAMERA] == true
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.setScreenSharing(true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.voip_title), style = MaterialTheme.typography.headlineMedium)

        if (voiceConfig.mode != VoiceEffectMode.NONE || activeAudioEffects.isNotEmpty()) {
            LuxuryCard(highlighted = true) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MetallicGold)
                        Text(
                            text = stringResource(R.string.voice_fx_active_indicator, voiceConfig.mode.name),
                            style = MaterialTheme.typography.labelLarge,
                            color = MetallicGold
                        )
                    }
                    if (activeAudioEffects.isNotEmpty()) {
                        Text(
                            text = "Android AudioEffect DSP: ${activeAudioEffects.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldTrust
                        )
                    }
                }
            }
        }

        if (voipState.active && voipState.callType != "AUDIO" && hasAvPerms) {
            CameraXVoipPreview(
                isFront = voipState.isFrontCamera,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
        }

        LuxuryCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = peerInput,
                    onValueChange = { peerInput = it },
                    label = { Text(stringResource(R.string.voip_room_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voip_peer_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                Text(
                    text = "Signaling: ${signalingStatus.name} • STUN: stun.l.google.com:19302",
                    style = MaterialTheme.typography.labelSmall,
                    color = MetallicGold
                )
                if (signalingLog.isNotBlank()) {
                    Text(signalingLog, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(R.string.video_quality), style = MaterialTheme.typography.labelLarge)
                    listOf("360P", "720P", "1080P").forEach { q ->
                        FilterChip(
                            selected = voipState.videoQuality == q,
                            onClick = { viewModel.setVideoQuality(q) },
                            label = { Text(q) }
                        )
                    }
                }

                if (!voipState.active) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!hasAvPerms) {
                                    avPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                                }
                                viewModel.startVoipCall(peerInput, "AUDIO")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldTrust, contentColor = ObsidianBlack),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voip_start_audio_button")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.start_voice_voip))
                        }
                        Button(
                            onClick = {
                                if (!hasAvPerms) {
                                    avPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                                }
                                viewModel.startVoipCall(peerInput, "VIDEO")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voip_start_video_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack)
                        ) {
                            Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.start_video_voip))
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (!hasAvPerms) {
                                avPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                            }
                            viewModel.startVoipCall(peerInput, "GROUP")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp), tint = MetallicGold)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.start_group_voip))
                    }
                } else {
                    Text(
                        text = "Live ${voipState.callType} • ${voipState.peerId} • ${String.format("%02d:%02d", voipState.durationSeconds / 60, voipState.durationSeconds % 60)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldTrust
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = { viewModel.toggleVoipMute() }) {
                            Icon(
                                if (voipState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "Mute",
                                tint = if (voipState.isMuted) CrimsonAlert else PureWhite
                            )
                        }
                        IconButton(onClick = { viewModel.toggleVoipSpeaker() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Speaker",
                                tint = if (voipState.isSpeaker) MetallicGold else PureWhite
                            )
                        }
                        IconButton(onClick = { viewModel.toggleVoipBluetooth() }) {
                            Icon(
                                Icons.Default.BluetoothAudio,
                                contentDescription = "Bluetooth",
                                tint = if (voipState.isBluetooth) MetallicGold else PureWhite
                            )
                        }
                        IconButton(onClick = { viewModel.switchVoipCamera() }) {
                            Icon(Icons.Default.Cameraswitch, contentDescription = stringResource(R.string.switch_camera))
                        }
                        IconButton(onClick = {
                            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                            if (mgr != null && !voipState.isScreenSharing) {
                                screenShareLauncher.launch(mgr.createScreenCaptureIntent())
                            } else {
                                viewModel.setScreenSharing(false)
                            }
                        }) {
                            Icon(
                                Icons.Default.ScreenShare,
                                contentDescription = stringResource(R.string.screen_share),
                                tint = if (voipState.isScreenSharing) EmeraldTrust else PureWhite
                            )
                        }
                    }
                    Button(
                        onClick = { viewModel.endVoipCall() },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.incall_end))
                    }
                }
            }
        }

        // Voice Changer Android AudioEffect + Real-Time PCM DSP Studio
        LuxuryCard(highlighted = voiceConfig.mode != VoiceEffectMode.NONE) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.voice_changer_title), style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                Text(
                    text = stringResource(R.string.voice_changer_sim_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AmberWarning
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceEffectMode.entries.forEach { mode ->
                        FilterChip(
                            selected = voiceConfig.mode == mode,
                            onClick = { viewModel.setVoiceEffect(mode) },
                            label = { Text(mode.name) },
                            modifier = Modifier.testTag("voice_fx_${mode.name.lowercase()}")
                        )
                    }
                }

                if (voiceConfig.mode == VoiceEffectMode.PITCH) {
                    Text("Pitch Modulation: ${String.format("%.2fx", voiceConfig.pitchFactor)}", style = MaterialTheme.typography.labelLarge, color = MetallicGold)
                    Slider(
                        value = voiceConfig.pitchFactor,
                        onValueChange = { viewModel.voiceDspEngine.setPitchFactor(it) },
                        valueRange = 0.65f..1.45f
                    )
                }

                if (voiceConfig.mode == VoiceEffectMode.ECHO) {
                    Text("Echo & PresetReverb Depth: ${(voiceConfig.echoDepth * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MetallicGold)
                    Slider(
                        value = voiceConfig.echoDepth,
                        onValueChange = { viewModel.voiceDspEngine.setEchoDepth(it) },
                        valueRange = 0.1f..0.85f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Noise Reduction (NoiseSuppressor + AEC)", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = voiceConfig.noiseReduction,
                        onCheckedChange = { viewModel.voiceDspEngine.setNoiseReduction(it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Voice Enhancement (LoudnessEnhancer + AGC)", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = voiceConfig.voiceEnhancement,
                        onCheckedChange = { viewModel.voiceDspEngine.setVoiceEnhancement(it) }
                    )
                }

                if (activeAudioEffects.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeAudioEffects.forEach { fxName ->
                            AssistChip(onClick = {}, label = { Text(fxName, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }

                // Live Audio Level Visualizer in Luxury Gold
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBlack)
                ) {
                    val bars = 26
                    val barW = size.width / (bars * 1.4f)
                    val gap = (size.width - bars * barW) / (bars + 1)
                    for (i in 0 until bars) {
                        val threshold = i.toFloat() / bars
                        val active = audioLevel >= threshold * 0.85f
                        val h = if (active) size.height * (0.35f + 0.65f * audioLevel) else size.height * 0.16f
                        drawRoundRect(
                            color = if (active) MetallicGold else MetallicGoldDim,
                            topLeft = Offset(gap + i * (barW + gap), (size.height - h) / 2f),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (!hasAvPerms) {
                            avPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                        } else {
                            viewModel.voiceDspEngine.toggleLiveMonitor(enablePlayback = true)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_dsp_monitor_button")
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MetallicGold)
                    Spacer(Modifier.width(6.dp))
                    Text(if (monitorActive) "Stop DSP Monitor" else stringResource(R.string.test_voice_loopback))
                }
            }
        }

        if (voipHistory.isNotEmpty()) {
            Text("VoIP Call History", style = MaterialTheme.typography.titleMedium)
            voipHistory.take(6).forEach { h ->
                LuxuryCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${h.peerId} (${h.callType})", style = MaterialTheme.typography.bodyLarge)
                        Text("FX: ${h.voiceEffect} • ${h.durationSeconds}s", style = MaterialTheme.typography.labelSmall, color = MetallicGold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraXVoipPreview(isFront: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(isFront, lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (isFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (_: Exception) {
            }
        }, executor)
        onDispose {
            try {
                future.get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    Box(modifier = modifier) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    }
}
