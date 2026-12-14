package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ai.AiProviderMode
import com.example.core.FirebaseSafe
import com.example.telecom.DeviceContactsAndLogsReader
import com.example.telecom.TelecomHelper
import com.example.ui.NegmViewModel
import com.example.ui.components.IosGroupedCard
import com.example.ui.components.IosSectionHeader
import com.example.ui.components.NegmContactAvatar
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.voip.VoiceEffectMode

enum class SettingsSection(val routeKey: String) {
    ROOT("root"),
    MY_ACCOUNT("account"),
    PRIVACY_SECURITY("privacy"),
    NOTIFICATIONS("notifications"),
    APPEARANCE("appearance"),
    CALL_SETTINGS("calls"),
    VIDEO_SETTINGS("video"),
    VOICE_STUDIO("voice"),
    CALLER_ID("caller_id"),
    AI_ASSISTANT("ai"),
    LANGUAGE("language"),
    STORAGE("storage"),
    CONNECTED_DEVICES("devices"),
    HELP_SUPPORT("help"),
    ABOUT("about")
}

@Composable
fun SettingsSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_subpage_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MetallicGold)
            }
            Spacer(Modifier.width(4.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        content()
    }
}

@Composable
fun SettingsSwitchRow(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
fun AccountSettingsPage(
    viewModel: NegmViewModel,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val authUser = remember(context) { FirebaseSafe.getAuthOrNull(context)?.currentUser }

    var nameDraft by remember(settings.userDisplayName) {
        mutableStateOf(settings.userDisplayName.ifBlank { authUser?.displayName ?: "NEGM User" })
    }
    var statusDraft by remember(settings.userStatusMessage) { mutableStateOf(settings.userStatusMessage) }
    var pickedPhoto by remember { mutableStateOf<Uri?>(null) }
    var camTempUri by remember { mutableStateOf<Uri?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pickedPhoto = uri }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok -> if (ok && camTempUri != null) pickedPhoto = camTempUri }

    val camPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val out = DeviceContactsAndLogsReader.createCameraPhotoUri(context)
            camTempUri = out
            cameraLauncher.launch(out)
        }
    }

    SettingsSubPageScaffold(title = stringResource(R.string.sec_my_account), onBack = onBack) {
        IosGroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NegmContactAvatar(
                    displayName = nameDraft,
                    photoUri = pickedPhoto?.toString()
                        ?: settings.userCustomPhotoUri.ifBlank { authUser?.photoUrl?.toString() },
                    size = 86.dp,
                    goldRing = true
                )
                Text(authUser?.email ?: "Local Device Account", style = MaterialTheme.typography.bodyMedium, color = MetallicGold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery")
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (ok) {
                                val out = DeviceContactsAndLogsReader.createCameraPhotoUri(context)
                                camTempUri = out
                                cameraLauncher.launch(out)
                            } else {
                                camPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Camera")
                    }
                }
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = statusDraft,
                    onValueChange = { statusDraft = it },
                    label = { Text("Availability Status Message") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { viewModel.updateUserProfile(nameDraft, statusDraft, pickedPhoto) },
                    colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.save_action))
                }
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sign_out_button")
        ) {
            Icon(Icons.Default.Logout, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.sign_out))
        }

        Button(
            onClick = { showDeleteConfirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.DeleteForever, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.delete_account_data))
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = ObsidianCard,
            title = { Text(stringResource(R.string.delete_account_data)) },
            text = { Text("This permanently deletes your cloud profile, device sessions, and local encrypted cache.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteAccountAndData(onSignOut)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.close_action)) }
            }
        )
    }
}

@Composable
fun PrivacySecuritySettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsSubPageScaffold(title = stringResource(R.string.sec_privacy_security), onBack = onBack) {
        IosSectionHeader("Protection & Identity")
        IosGroupedCard {
            SettingsSwitchRow(
                label = "Share Availability Status",
                subtitle = "Allow NEGM contacts to see when you're reachable",
                checked = settings.shareAvailability,
                onCheckedChange = { viewModel.setShareAvailability(it) }
            )
            SettingsSwitchRow(
                label = "Hide Outgoing Caller ID Hint",
                subtitle = "Request private presentation on VoIP sessions",
                checked = settings.hideCallerIdOutgoing,
                onCheckedChange = { viewModel.setHideCallerId(it) }
            )
            SettingsSwitchRow(
                label = "Biometric / App Lock Guard",
                subtitle = "Require verification before opening encrypted chats",
                checked = settings.appLockEnabled,
                onCheckedChange = { viewModel.setAppLockEnabled(it) }
            )
        }
        IosSectionHeader("Data & Sync Consent")
        IosGroupedCard {
            SettingsSwitchRow(
                label = "Contacts Stay Device-Local (Opt-in Sync)",
                checked = settings.contactSyncConsent,
                onCheckedChange = { viewModel.setContactSyncConsent(it) }
            )
            SettingsSwitchRow(
                label = "Allow Explicit AI Summarization",
                checked = settings.aiSummaryConsent,
                onCheckedChange = { viewModel.setAiConsent(it) }
            )
        }
    }
}

@Composable
fun NotificationsSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    SettingsSubPageScaffold(title = stringResource(R.string.sec_notifications), onBack = onBack) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                OutlinedButton(
                    onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow System Call & Message Notifications")
                }
            }
        }
        IosGroupedCard {
            SettingsSwitchRow(
                label = "Missed Call Alerts",
                checked = settings.missedCallNotifications,
                onCheckedChange = { viewModel.setNotificationSettings(it, settings.spamAlertsEnabled, settings.ringVibrateEnabled, settings.messageSoundEnabled) }
            )
            SettingsSwitchRow(
                label = "Spam & Threat Warnings",
                checked = settings.spamAlertsEnabled,
                onCheckedChange = { viewModel.setNotificationSettings(settings.missedCallNotifications, it, settings.ringVibrateEnabled, settings.messageSoundEnabled) }
            )
            SettingsSwitchRow(
                label = "Vibrate on Ring",
                checked = settings.ringVibrateEnabled,
                onCheckedChange = { viewModel.setNotificationSettings(settings.missedCallNotifications, settings.spamAlertsEnabled, it, settings.messageSoundEnabled) }
            )
            SettingsSwitchRow(
                label = "Encrypted Message Tone",
                checked = settings.messageSoundEnabled,
                onCheckedChange = { viewModel.setNotificationSettings(settings.missedCallNotifications, settings.spamAlertsEnabled, settings.ringVibrateEnabled, it) }
            )
        }
    }
}

@Composable
fun AppearanceSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsSubPageScaffold(title = stringResource(R.string.sec_appearance), onBack = onBack) {
        IosGroupedCard {
            SettingsSwitchRow(
                label = "Pure Obsidian Dark Mode (#050505)",
                subtitle = "Signature luxury black & metallic gold palette",
                checked = settings.darkMode,
                testTag = "settings_dark_mode_switch",
                onCheckedChange = { viewModel.setDarkMode(it) }
            )
            SettingsSwitchRow(
                label = "Tactile Haptic Feedback",
                subtitle = "Apple-grade subtle feedback on dialpad & controls",
                checked = settings.hapticFeedbackEnabled,
                onCheckedChange = { viewModel.setHapticFeedback(it) }
            )
            SettingsSwitchRow(
                label = "Compact Contact Rows",
                checked = settings.compactCards,
                onCheckedChange = { viewModel.setCompactCards(it) }
            )
        }
    }
}

@Composable
fun CallSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isDefault by viewModel.isDefaultDialer.collectAsStateWithLifecycle()
    var sd1 by remember(settings.speedDial1) { mutableStateOf(settings.speedDial1) }
    var sd2 by remember(settings.speedDial2) { mutableStateOf(settings.speedDial2) }
    var sd3 by remember(settings.speedDial3) { mutableStateOf(settings.speedDial3) }
    var quickReply by remember(settings.quickReplyTemplate) { mutableStateOf(settings.quickReplyTemplate) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshTelecomEnvironment() }

    SettingsSubPageScaffold(title = stringResource(R.string.sec_call_settings), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isDefault) stringResource(R.string.default_dialer_active) else stringResource(R.string.default_dialer_banner_title),
                    color = if (isDefault) EmeraldTrust else MetallicGold,
                    style = MaterialTheme.typography.titleMedium
                )
                if (!isDefault) {
                    Button(
                        onClick = { TelecomHelper.createRequestDefaultDialerIntent(context)?.let { roleLauncher.launch(it) } },
                        colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.set_default_dialer)) }
                }
            }
        }
        IosGroupedCard {
            SettingsSwitchRow(
                label = "Auto Speaker on Call Pickup",
                checked = settings.autoSpeakerOnPickup,
                onCheckedChange = { viewModel.setCallSettings(it, settings.flashOnRing, quickReply) }
            )
            SettingsSwitchRow(
                label = "Visual Ring Flash Alert",
                checked = settings.flashOnRing,
                onCheckedChange = { viewModel.setCallSettings(settings.autoSpeakerOnPickup, it, quickReply) }
            )
        }
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = quickReply, onValueChange = { quickReply = it }, label = { Text("Quick Decline SMS Template") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sd1, onValueChange = { sd1 = it }, label = { Text("Speed Dial #1") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sd2, onValueChange = { sd2 = it }, label = { Text("Speed Dial #2") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sd3, onValueChange = { sd3 = it }, label = { Text("Speed Dial #3") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        viewModel.setCallSettings(settings.autoSpeakerOnPickup, settings.flashOnRing, quickReply)
                        viewModel.setSpeedDial(1, sd1)
                        viewModel.setSpeedDial(2, sd2)
                        viewModel.setSpeedDial(3, sd3)
                        viewModel.showBanner("Call settings saved")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.save_action)) }
            }
        }
    }
}

@Composable
fun VideoSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsSubPageScaffold(title = stringResource(R.string.sec_video_settings), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default VoIP Video Resolution", style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("360P", "720P", "1080P").forEach { q ->
                        FilterChip(
                            selected = settings.defaultVideoQuality == q,
                            onClick = { viewModel.setVideoSettings(q, settings.mirrorFrontCamera, settings.hdVoipBandwidth) },
                            label = { Text(q) }
                        )
                    }
                }
            }
            SettingsSwitchRow(
                label = "Mirror Front Camera Preview",
                checked = settings.mirrorFrontCamera,
                onCheckedChange = { viewModel.setVideoSettings(settings.defaultVideoQuality, it, settings.hdVoipBandwidth) }
            )
            SettingsSwitchRow(
                label = "High-Bitrate HD VoIP Stream",
                checked = settings.hdVoipBandwidth,
                onCheckedChange = { viewModel.setVideoSettings(settings.defaultVideoQuality, settings.mirrorFrontCamera, it) }
            )
        }
    }
}

@Composable
fun VoiceStudioSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsSubPageScaffold(title = stringResource(R.string.sec_voice_studio), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default VoIP Voice Changer Preset", style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(VoiceEffectMode.NONE, VoiceEffectMode.DEEP, VoiceEffectMode.ROBOT, VoiceEffectMode.ECHO, VoiceEffectMode.STUDIO).forEach { m ->
                        FilterChip(
                            selected = settings.defaultVoiceEffect == m.name,
                            onClick = { viewModel.setVoiceStudioDefaults(m.name, settings.voiceNoiseReduction, settings.voiceEnhancement) },
                            label = { Text(m.name) }
                        )
                    }
                }
            }
            SettingsSwitchRow(
                label = "Android NoiseSuppressor + AEC",
                checked = settings.voiceNoiseReduction,
                onCheckedChange = { viewModel.setVoiceStudioDefaults(settings.defaultVoiceEffect, it, settings.voiceEnhancement) }
            )
            SettingsSwitchRow(
                label = "LoudnessEnhancer + AGC",
                checked = settings.voiceEnhancement,
                onCheckedChange = { viewModel.setVoiceStudioDefaults(settings.defaultVoiceEffect, settings.voiceNoiseReduction, it) }
            )
        }
    }
}

@Composable
fun CallerIdSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val screeningHeld by viewModel.isCallScreeningHeld.collectAsStateWithLifecycle()
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshTelecomEnvironment() }

    SettingsSubPageScaffold(title = stringResource(R.string.sec_caller_id), onBack = onBack) {
        if (!screeningHeld) {
            Button(
                onClick = { TelecomHelper.createRequestCallScreeningIntent(context)?.let { roleLauncher.launch(it) } },
                colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.call_screening_prompt)) }
        }
        IosGroupedCard {
            SettingsSwitchRow(
                label = "Auto-Block Blacklisted Numbers",
                checked = settings.autoScreenSpam,
                onCheckedChange = { viewModel.setAutoScreenSpam(it) }
            )
            SettingsSwitchRow(
                label = "Screen Unknown Callers",
                checked = settings.screenUnknownCallers,
                onCheckedChange = { viewModel.setCallerIdSettings(it, settings.showSuspiciousBanner, settings.autoBlockTopSpammers) }
            )
            SettingsSwitchRow(
                label = "Show Pre-Answer Risk Warning",
                checked = settings.showSuspiciousBanner,
                onCheckedChange = { viewModel.setCallerIdSettings(settings.screenUnknownCallers, it, settings.autoBlockTopSpammers) }
            )
            SettingsSwitchRow(
                label = "Auto-Reject High-Risk Spammers",
                checked = settings.autoBlockTopSpammers,
                onCheckedChange = { viewModel.setCallerIdSettings(settings.screenUnknownCallers, settings.showSuspiciousBanner, it) }
            )
        }
    }
}

@Composable
fun AiAssistantSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val aiProvider by viewModel.aiProviderMode.collectAsStateWithLifecycle()
    SettingsSubPageScaffold(title = stringResource(R.string.sec_ai_assistant), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AI Inference Engine", style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProviderMode.entries.forEach { mode ->
                        FilterChip(
                            selected = aiProvider == mode,
                            onClick = { viewModel.setAiProviderMode(mode) },
                            label = { Text(if (mode == AiProviderMode.FIREBASE_AI_LOGIC) "Firebase AI" else "Server Gateway") }
                        )
                    }
                }
            }
            SettingsSwitchRow(
                label = "Explicit Tap AI Summarization",
                checked = settings.aiSummaryConsent,
                onCheckedChange = { viewModel.setAiConsent(it) }
            )
            SettingsSwitchRow(
                label = "Phishing & Scam Pattern Hints",
                checked = settings.aiAutoDetectPhishing,
                onCheckedChange = { viewModel.setAiAutoPhishing(it) }
            )
        }
    }
}

@Composable
fun LanguageSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsSubPageScaffold(title = stringResource(R.string.sec_language), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select Interface Language & Layout Direction", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = settings.languageCode == "ar",
                        onClick = { viewModel.setLanguage("ar") },
                        label = { Text("العربية (RTL)") },
                        modifier = Modifier.testTag("lang_ar_chip")
                    )
                    FilterChip(
                        selected = settings.languageCode == "en",
                        onClick = { viewModel.setLanguage("en") },
                        label = { Text("English (LTR)") },
                        modifier = Modifier.testTag("lang_en_chip")
                    )
                }
            }
        }
    }
}

@Composable
fun StorageSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val voipHistory by viewModel.voipHistory.collectAsStateWithLifecycle()
    val notes by viewModel.callNotesAndRecordings.collectAsStateWithLifecycle()

    SettingsSubPageScaffold(title = stringResource(R.string.sec_storage), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Encrypted Chats Cached: ${chats.size}", style = MaterialTheme.typography.bodyLarge)
                Text("VoIP Session Logs: ${voipHistory.size}", style = MaterialTheme.typography.bodyLarge)
                Text("Call Notes & Audio Notes: ${notes.size}", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { viewModel.clearLocalCaches() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear Local Message & VoIP Caches", color = CrimsonAlert)
                }
            }
        }
    }
}

@Composable
fun ConnectedDevicesSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
    var urlDraft by remember(settings.signalingServerUrl) { mutableStateOf(settings.signalingServerUrl) }

    SettingsSubPageScaffold(title = stringResource(R.string.sec_connected_devices), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${stringResource(R.string.connected_devices)} (${devices.size})", style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                devices.forEach { dev ->
                    Text("${dev.deviceName} (${dev.platform}) • ${if (dev.revoked) "REVOKED" else "ACTIVE"}", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedButton(
                    onClick = { viewModel.revokeAllDevices() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.sign_out_all_devices)) }
            }
        }
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = { Text(stringResource(R.string.signaling_server_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        viewModel.setSignalingUrl(urlDraft)
                        viewModel.showBanner("Signaling URL saved")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.save_action)) }
            }
        }
    }
}

@Composable
fun HelpSupportSettingsPage(viewModel: NegmViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshTelecomEnvironment() }

    val permissionsSummary = listOf(
        "Read Contacts" to Manifest.permission.READ_CONTACTS,
        "Write Contacts" to Manifest.permission.WRITE_CONTACTS,
        "Call Log" to Manifest.permission.READ_CALL_LOG,
        "Phone" to Manifest.permission.CALL_PHONE,
        "Microphone" to Manifest.permission.RECORD_AUDIO,
        "Camera" to Manifest.permission.CAMERA
    ).map { (label, perm) ->
        label to (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED)
    }

    SettingsSubPageScaffold(title = stringResource(R.string.sec_help_support), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.permissions_manager), style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                permissionsSummary.forEach { (label, granted) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (granted) "Granted" else "Not Granted",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (granted) EmeraldTrust else CrimsonAlert
                        )
                    }
                }
                Button(
                    onClick = {
                        permLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_CONTACTS,
                                Manifest.permission.WRITE_CONTACTS,
                                Manifest.permission.READ_CALL_LOG,
                                Manifest.permission.CALL_PHONE,
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.CAMERA
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.grant_permissions)) }
            }
        }
        IosGroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("System Audio & Telecom Disclosure", style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                Text(
                    "NEGM CONNECT executes real-time Voice Changer DSP & Android AudioEffect processing exclusively on VoIP streams. Android restricts altering standard SIM cellular call audio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AboutNegmSettingsPage(onBack: () -> Unit) {
    SettingsSubPageScaffold(title = stringResource(R.string.sec_about), onBack = onBack) {
        IosGroupedCard {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NEGM CONNECT", style = MaterialTheme.typography.headlineMedium, color = MetallicGold)
                Text("Version ${BuildConfig.VERSION_NAME} • Android Telecom + VoIP + E2EE + AI", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Built natively with Jetpack Compose, Android Telecom APIs, Android AudioEffect DSP, ContactsContract & People API Sync, AES-256-GCM Messaging, and Firebase AI Logic.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
