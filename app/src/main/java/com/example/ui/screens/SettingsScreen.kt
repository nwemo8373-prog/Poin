package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiProviderMode
import com.example.ui.NegmViewModel
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldTrust

@Composable
fun SettingsScreen(
    viewModel: NegmViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
    val aiProvider by viewModel.aiProviderMode.collectAsStateWithLifecycle()

    var signalingDraft by remember(settings.signalingServerUrl) { mutableStateOf(settings.signalingServerUrl) }
    var speedDial1 by remember(settings.speedDial1) { mutableStateOf(settings.speedDial1) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val permissionsSummary = listOf(
        "Contacts" to Manifest.permission.READ_CONTACTS,
        "Call Log" to Manifest.permission.READ_CALL_LOG,
        "Phone" to Manifest.permission.CALL_PHONE,
        "Microphone" to Manifest.permission.RECORD_AUDIO,
        "Camera" to Manifest.permission.CAMERA
    ).map { (label, perm) ->
        label to (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge)

        // Appearance & Bilingual Language
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${stringResource(R.string.theme_mode)} (Dark / Light)", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.darkMode,
                        onCheckedChange = { viewModel.setDarkMode(it) },
                        modifier = Modifier.testTag("settings_dark_mode_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.language_mode), style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.languageCode == "en",
                            onClick = { viewModel.setLanguage("en") },
                            label = { Text("EN") },
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                        FilterChip(
                            selected = settings.languageCode == "ar",
                            onClick = { viewModel.setLanguage("ar") },
                            label = { Text("العربية") },
                            modifier = Modifier.testTag("lang_ar_chip")
                        )
                    }
                }
            }
        }

        // Privacy & Consent Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = ElectricCyan)
                    Text(stringResource(R.string.privacy_controls), style = MaterialTheme.typography.titleMedium)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow AI Summarization on explicit tap", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = settings.aiSummaryConsent, onCheckedChange = { viewModel.setAiConsent(it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Contacts stay device-local (opt-in sync)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = settings.contactSyncConsent, onCheckedChange = { viewModel.setContactSyncConsent(it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto Call Screening for Blacklist", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = settings.autoScreenSpam, onCheckedChange = { viewModel.setAutoScreenSpam(it) })
                }
            }
        }

        // Speed Dial, Signaling & AI Provider Config
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = speedDial1,
                    onValueChange = { speedDial1 = it },
                    label = { Text("Speed Dial #1 Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = signalingDraft,
                    onValueChange = { signalingDraft = it },
                    label = { Text(stringResource(R.string.signaling_server_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        viewModel.setSpeedDial(1, speedDial1)
                        viewModel.setSignalingUrl(signalingDraft)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Network & Speed Dial")
                }

                Text("AI Provider Mode", style = MaterialTheme.typography.labelLarge)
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
        }

        // Permissions Manager
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.permissions_manager), style = MaterialTheme.typography.titleMedium)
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
            }
        }

        // Connected Devices
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Devices, contentDescription = null, tint = ElectricCyan)
                    Text("${stringResource(R.string.connected_devices)} (${devices.size})", style = MaterialTheme.typography.titleMedium)
                }
                devices.forEach { dev ->
                    Text(
                        "${dev.deviceName} (${dev.platform}) • ${if (dev.revoked) "REVOKED" else "ACTIVE"}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.revokeAllDevices() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.sign_out_all_devices))
                }
            }
        }

        // Account Actions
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
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
