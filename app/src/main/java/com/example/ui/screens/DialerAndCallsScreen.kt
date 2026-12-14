@file:OptIn(ExperimentalFoundationApi::class)

package com.example.ui.screens

import android.Manifest
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.telecom.CallDirection
import com.example.telecom.TelecomHelper
import com.example.ui.NegmViewModel
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite

@Composable
fun DialerScreen(
    viewModel: NegmViewModel,
    onLookupNumber: (String) -> Unit,
    onStartVoipCall: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val dialInput by viewModel.dialInput.collectAsStateWithLifecycle()
    val isDefaultDialer by viewModel.isDefaultDialer.collectAsStateWithLifecycle()
    val simAccounts by viewModel.simAccounts.collectAsStateWithLifecycle()
    val selectedSimIdx by viewModel.selectedSimIndex.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshTelecomEnvironment()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshTelecomEnvironment()
    }

    val matchedContacts = remember(dialInput, contacts) {
        if (dialInput.isBlank()) emptyList()
        else contacts.filter {
            it.phoneNumber.contains(dialInput) ||
                it.normalizedNumber.contains(dialInput) ||
                it.displayName.contains(dialInput, ignoreCase = true)
        }.take(4)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Default Dialer Banner
        if (!isDefaultDialer) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.default_dialer_banner_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.default_dialer_banner_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val intent = TelecomHelper.createRequestDefaultDialerIntent(context)
                            if (intent != null) roleLauncher.launch(intent)
                        },
                        modifier = Modifier.testTag("set_default_dialer_button")
                    ) {
                        Text(stringResource(R.string.set_default_dialer))
                    }
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldTrust, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.default_dialer_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldTrust
                )
            }
        }

        // Dual SIM Selector + Speed Dial Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(simAccounts.size) { index ->
                val sim = simAccounts[index]
                FilterChip(
                    selected = selectedSimIdx == index,
                    onClick = { viewModel.selectSimIndex(index) },
                    label = { Text(stringResource(R.string.sim_slot_format, sim.slotIndex, sim.label)) },
                    leadingIcon = { Icon(Icons.Default.SimCard, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            listOf(1 to settings.speedDial1, 2 to settings.speedDial2, 3 to settings.speedDial3).forEach { (slot, num) ->
                if (num.isNotBlank()) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.triggerSpeedDial(slot) },
                            label = { Text("SD #$slot: $num") },
                            leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }
        }

        // Live T9 / Number Match Strip
        if (matchedContacts.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matchedContacts, key = { it.id }) { contact ->
                    Card(
                        modifier = Modifier.clickable { viewModel.setDialInput(contact.phoneNumber) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Column {
                                Text(contact.displayName, style = MaterialTheme.typography.labelLarge)
                                Text(contact.phoneNumber, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Dial Input Display
        OutlinedTextField(
            value = dialInput,
            onValueChange = { viewModel.setDialInput(it) },
            placeholder = { Text(stringResource(R.string.dialpad_hint)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
            trailingIcon = {
                Row {
                    if (dialInput.isNotBlank()) {
                        IconButton(
                            onClick = { onLookupNumber(dialInput) },
                            modifier = Modifier.testTag("dial_lookup_button")
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = stringResource(R.string.lookup_button), tint = ElectricCyan)
                        }
                        IconButton(
                            onClick = { viewModel.backspaceDialDigit() },
                            modifier = Modifier.testTag("dial_backspace_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace")
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dial_number_input"),
            shape = RoundedCornerShape(18.dp)
        )

        // Numeric Dialpad Grid
        val keys = listOf(
            listOf('1' to "SD1", '2' to "ABC", '3' to "DEF"),
            listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
            listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
            listOf('*' to "", '0' to "+", '#' to "")
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            keys.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { (digit, sub) ->
                        Surface(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.appendDialDigit(digit)
                                    },
                                    onLongClick = {
                                        when (digit) {
                                            '0' -> viewModel.appendDialDigit('+')
                                            '1' -> viewModel.triggerSpeedDial(1)
                                            '2' -> viewModel.triggerSpeedDial(2)
                                            '3' -> viewModel.triggerSpeedDial(3)
                                        }
                                    }
                                )
                                .testTag("dial_key_$digit"),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = digit.toString(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = MonoFontFamily
                                )
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Action Row: Cellular Call + VoIP Call + Grant Telecom Permissions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.CALL_PHONE,
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_CALL_LOG,
                            Manifest.permission.READ_CONTACTS
                        )
                    )
                    if (dialInput.isNotBlank()) {
                        viewModel.placeCellularCall(dialInput)
                    }
                },
                modifier = Modifier
                    .weight(1.4f)
                    .height(54.dp)
                    .testTag("place_call_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldTrust)
            ) {
                Icon(Icons.Default.Call, contentDescription = null, tint = ObsidianBlack)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.call_button), color = ObsidianBlack, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { onStartVoipCall(dialInput.ifBlank { "negm_peer_room" }) },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("dial_voip_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
            ) {
                Icon(Icons.Default.VideoCall, contentDescription = null, tint = PureWhite)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.voip_call_button))
            }
        }
    }
}

@Composable
fun CallsAndContactsScreen(
    viewModel: NegmViewModel,
    onLookupNumber: (String) -> Unit,
    onDialNumber: (String) -> Unit
) {
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    var subTab by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf<CallDirection?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshTelecomEnvironment()
    }

    val filteredCalls = remember(callLogs, selectedFilter) {
        if (selectedFilter == null) callLogs
        else callLogs.filter { it.direction == selectedFilter }
    }

    val favorites = remember(contacts) { contacts.filter { it.starred } }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                text = { Text(stringResource(R.string.recents_title)) }
            )
            Tab(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                text = { Text(stringResource(R.string.contacts_title)) }
            )
        }

        if (subTab == 0) {
            LazyRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text(stringResource(R.string.filter_all)) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == CallDirection.INCOMING,
                        onClick = { selectedFilter = CallDirection.INCOMING },
                        label = { Text(stringResource(R.string.filter_incoming)) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == CallDirection.OUTGOING,
                        onClick = { selectedFilter = CallDirection.OUTGOING },
                        label = { Text(stringResource(R.string.filter_outgoing)) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == CallDirection.MISSED,
                        onClick = { selectedFilter = CallDirection.MISSED },
                        label = { Text(stringResource(R.string.filter_missed)) }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == CallDirection.BLOCKED,
                        onClick = { selectedFilter = CallDirection.BLOCKED },
                        label = { Text(stringResource(R.string.filter_blocked)) }
                    )
                }
            }

            if (filteredCalls.isEmpty()) {
                PermissionEmptyCard(
                    message = stringResource(R.string.no_calls_yet),
                    onGrant = {
                        permLauncher.launch(
                            arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
                        )
                    }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredCalls, key = { it.id }) { call ->
                        val icon = when (call.direction) {
                            CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
                            CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
                            CallDirection.MISSED -> Icons.AutoMirrored.Filled.CallMissed
                            CallDirection.BLOCKED -> Icons.Default.Block
                        }
                        val tint = when (call.direction) {
                            CallDirection.MISSED, CallDirection.BLOCKED -> CrimsonAlert
                            CallDirection.INCOMING -> EmeraldTrust
                            CallDirection.OUTGOING -> ElectricCyan
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = call.cachedName?.takeIf { it.isNotBlank() } ?: call.number,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${call.number} • ${DateUtils.getRelativeTimeSpanString(call.timestampMillis)} • ${call.durationSeconds}s",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onLookupNumber(call.number) }) {
                                    Icon(Icons.Default.Shield, contentDescription = "Verify", tint = ElectricCyan)
                                }
                                IconButton(onClick = { onDialNumber(call.number) }) {
                                    Icon(Icons.Default.Phone, contentDescription = "Call", tint = EmeraldTrust)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (contacts.isEmpty()) {
                PermissionEmptyCard(
                    message = stringResource(R.string.no_contacts_yet),
                    onGrant = { permLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS)) }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (favorites.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.favorites_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan
                            )
                        }
                        items(favorites, key = { "fav_${it.id}" }) { contact ->
                            ContactRowCard(contact, onLookupNumber, onDialNumber)
                        }
                        item { HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp)) }
                    }
                    items(contacts, key = { it.id }) { contact ->
                        ContactRowCard(contact, onLookupNumber, onDialNumber)
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactRowCard(
    contact: com.example.telecom.DeviceContactItem,
    onLookup: (String) -> Unit,
    onDial: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(ElectricBlue.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = contact.displayName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricCyan
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(contact.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    contact.phoneNumber,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onLookup(contact.phoneNumber) }) {
                Icon(Icons.Default.Shield, contentDescription = "Caller ID", tint = ElectricCyan)
            }
            IconButton(onClick = { onDial(contact.phoneNumber) }) {
                Icon(Icons.Default.Call, contentDescription = "Call", tint = EmeraldTrust)
            }
        }
    }
}

@Composable
private fun PermissionEmptyCard(message: String, onGrant: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Default.Phone, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(36.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(onClick = onGrant) {
                Text(stringResource(R.string.grant_permissions))
            }
        }
    }
}
