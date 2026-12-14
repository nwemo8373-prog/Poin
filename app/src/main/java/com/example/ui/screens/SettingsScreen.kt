package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.core.FirebaseSafe
import com.example.ui.NegmViewModel
import com.example.ui.components.IosGroupedCard
import com.example.ui.components.IosSectionHeader
import com.example.ui.components.IosSettingsRow
import com.example.ui.components.LuxuryCard
import com.example.ui.components.NegmContactAvatar
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.PureWhite

@Composable
fun SettingsScreen(
    viewModel: NegmViewModel,
    initialSection: SettingsSection = SettingsSection.ROOT,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }

    if (activeSection != SettingsSection.ROOT) {
        BackHandler { activeSection = SettingsSection.ROOT }
    }

    val authUser = remember(context) { FirebaseSafe.getAuthOrNull(context)?.currentUser }
    val profileName = settings.userDisplayName.ifBlank { authUser?.displayName ?: "NEGM User" }
    val profilePhoto = settings.userCustomPhotoUri.ifBlank { authUser?.photoUrl?.toString().orEmpty() }

    AnimatedContent(
        targetState = activeSection,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "settingsTransition"
    ) { section ->
        when (section) {
            SettingsSection.ROOT -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.headlineMedium)
                    }

                    // My Account Hero Profile Card (iOS Apple ID style)
                    item {
                        LuxuryCard(
                            highlighted = true,
                            onClick = { activeSection = SettingsSection.MY_ACCOUNT },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_row_account")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NegmContactAvatar(
                                    displayName = profileName,
                                    photoUri = profilePhoto.ifBlank { null },
                                    size = 62.dp,
                                    goldRing = true,
                                    availabilityStatus = if (settings.shareAvailability) "online" else null
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(profileName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = authUser?.email ?: settings.userStatusMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.sec_my_account),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MetallicGold
                                    )
                                }
                            }
                        }
                    }

                    item { IosSectionHeader("Security & Identity") }
                    item {
                        IosGroupedCard {
                            IosSettingsRow(
                                icon = Icons.Default.Lock,
                                title = stringResource(R.string.sec_privacy_security),
                                subtitle = if (settings.appLockEnabled) "Protected" else "Standard",
                                onClick = { activeSection = SettingsSection.PRIVACY_SECURITY }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.Notifications,
                                iconBg = Color(0xFFEF4444),
                                iconTint = PureWhite,
                                title = stringResource(R.string.sec_notifications),
                                onClick = { activeSection = SettingsSection.NOTIFICATIONS }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.DarkMode,
                                iconBg = ObsidianCard,
                                iconTint = MetallicGold,
                                title = stringResource(R.string.sec_appearance),
                                trailingText = if (settings.darkMode) "Dark" else "Light",
                                onClick = { activeSection = SettingsSection.APPEARANCE }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.Language,
                                iconBg = Color(0xFF2563EB),
                                iconTint = PureWhite,
                                title = stringResource(R.string.sec_language),
                                trailingText = if (settings.languageCode == "ar") "العربية" else "English",
                                showDivider = false,
                                onClick = { activeSection = SettingsSection.LANGUAGE }
                            )
                        }
                    }

                    item { IosSectionHeader("Telecom, VoIP & Intelligence") }
                    item {
                        IosGroupedCard {
                            IosSettingsRow(
                                icon = Icons.Default.Call,
                                iconBg = EmeraldTrust,
                                iconTint = ObsidianBlack,
                                title = stringResource(R.string.sec_call_settings),
                                onClick = { activeSection = SettingsSection.CALL_SETTINGS }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.Videocam,
                                iconBg = MetallicGold,
                                iconTint = ObsidianBlack,
                                title = stringResource(R.string.sec_video_settings),
                                trailingText = settings.defaultVideoQuality,
                                onClick = { activeSection = SettingsSection.VIDEO_SETTINGS }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.GraphicEq,
                                iconBg = ObsidianCard,
                                iconTint = MetallicGold,
                                title = stringResource(R.string.sec_voice_studio),
                                trailingText = settings.defaultVoiceEffect,
                                onClick = { activeSection = SettingsSection.VOICE_STUDIO }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.Shield,
                                iconBg = MetallicGold,
                                iconTint = ObsidianBlack,
                                title = stringResource(R.string.sec_caller_id),
                                onClick = { activeSection = SettingsSection.CALLER_ID }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.AutoAwesome,
                                iconBg = ObsidianCard,
                                iconTint = MetallicGold,
                                title = stringResource(R.string.sec_ai_assistant),
                                showDivider = false,
                                onClick = { activeSection = SettingsSection.AI_ASSISTANT }
                            )
                        }
                    }

                    item { IosSectionHeader("System & Support") }
                    item {
                        IosGroupedCard {
                            IosSettingsRow(
                                icon = Icons.Default.Storage,
                                iconBg = ObsidianCard,
                                iconTint = MetallicGold,
                                title = stringResource(R.string.sec_storage),
                                onClick = { activeSection = SettingsSection.STORAGE }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.Devices,
                                iconBg = ObsidianCard,
                                iconTint = EmeraldTrust,
                                title = stringResource(R.string.sec_connected_devices),
                                trailingText = "${devices.size}",
                                onClick = { activeSection = SettingsSection.CONNECTED_DEVICES }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.Help,
                                iconBg = ObsidianCard,
                                iconTint = MetallicGold,
                                title = stringResource(R.string.sec_help_support),
                                onClick = { activeSection = SettingsSection.HELP_SUPPORT }
                            )
                            IosSettingsRow(
                                icon = Icons.Default.Info,
                                iconBg = ObsidianCard,
                                iconTint = PureWhite,
                                title = stringResource(R.string.sec_about),
                                trailingText = "v${BuildConfig.VERSION_NAME}",
                                showDivider = false,
                                onClick = { activeSection = SettingsSection.ABOUT }
                            )
                        }
                    }
                }
            }
            SettingsSection.MY_ACCOUNT -> AccountSettingsPage(viewModel, { activeSection = SettingsSection.ROOT }, onSignOut)
            SettingsSection.PRIVACY_SECURITY -> PrivacySecuritySettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.NOTIFICATIONS -> NotificationsSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.APPEARANCE -> AppearanceSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.CALL_SETTINGS -> CallSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.VIDEO_SETTINGS -> VideoSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.VOICE_STUDIO -> VoiceStudioSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.CALLER_ID -> CallerIdSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.AI_ASSISTANT -> AiAssistantSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.LANGUAGE -> LanguageSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.STORAGE -> StorageSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.CONNECTED_DEVICES -> ConnectedDevicesSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.HELP_SUPPORT -> HelpSupportSettingsPage(viewModel) { activeSection = SettingsSection.ROOT }
            SettingsSection.ABOUT -> AboutNegmSettingsPage { activeSection = SettingsSection.ROOT }
        }
    }
}
