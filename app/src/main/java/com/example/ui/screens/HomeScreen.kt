package com.example.ui.screens

import android.Manifest
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.callerid.PhoneNumberNormalizer
import com.example.core.FirebaseSafe
import com.example.telecom.CallDirection
import com.example.telecom.DeviceContactItem
import com.example.telecom.TelecomHelper
import com.example.ui.NegmViewModel
import com.example.ui.components.LuxuryCard
import com.example.ui.components.NegmBrandHeaderLogo
import com.example.ui.components.NegmContactAvatar
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface

@Composable
fun HomeScreen(
    viewModel: NegmViewModel,
    onOpenDialer: () -> Unit,
    onOpenProfile: (DeviceContactItem) -> Unit,
    onOpenSettingsAccount: () -> Unit,
    onLookupNumber: (String) -> Unit,
    onStartVoip: (String) -> Unit,
    onOpenShield: () -> Unit = {},
    onOpenAi: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val isDefaultDialer by viewModel.isDefaultDialer.collectAsStateWithLifecycle()
    val reminders by viewModel.callNotesAndRecordings.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<CallDirection?>(null) }
    var showMissedAlertsDialog by remember { mutableStateOf(false) }

    val authUser = remember(context) { FirebaseSafe.getAuthOrNull(context)?.currentUser }
    val userName = settings.userDisplayName.ifBlank { authUser?.displayName ?: "NEGM User" }
    val userPhoto = settings.userCustomPhotoUri.ifBlank { authUser?.photoUrl?.toString().orEmpty() }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshTelecomEnvironment()
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshTelecomEnvironment()
    }

    val favorites = remember(contacts) { contacts.filter { it.starred } }
    val missedCalls = remember(callLogs) { callLogs.filter { it.direction == CallDirection.MISSED } }
    val contactByTail = remember(contacts) {
        contacts.associateBy { PhoneNumberNormalizer.tailMatchKey(it.normalizedNumber) }
    }

    val filteredCalls = remember(callLogs, selectedFilter, searchQuery) {
        callLogs.filter { item ->
            val dirMatch = selectedFilter == null || item.direction == selectedFilter
            val queryMatch = searchQuery.isBlank() ||
                item.number.contains(searchQuery, ignoreCase = true) ||
                (item.cachedName?.contains(searchQuery, ignoreCase = true) == true)
            dirMatch && queryMatch
        }
    }

    val matchingContacts = remember(contacts, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else contacts.filter {
            it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.phoneNumber.contains(searchQuery, ignoreCase = true)
        }.take(6)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Luxury Top Header: NEGM CONNECT Logo + Notifications Badge + User Profile Avatar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NegmBrandHeaderLogo()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = { showMissedAlertsDialog = true },
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (missedCalls.isNotEmpty() || reminders.any { it.entryType == "REMINDER" && !it.completed }) {
                                        Badge(containerColor = CrimsonAlert) {
                                            Text(
                                                text = (missedCalls.size.coerceAtMost(99)).toString(),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Default.Notifications,
                                    contentDescription = stringResource(R.string.missed_call_alerts),
                                    tint = MetallicGold
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onOpenSettingsAccount)
                                .testTag("home_user_avatar")
                        ) {
                            NegmContactAvatar(
                                displayName = userName,
                                photoUri = userPhoto.ifBlank { null },
                                size = 40.dp,
                                goldRing = true,
                                availabilityStatus = if (settings.shareAvailability) "online" else null
                            )
                        }
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.home_search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MetallicGold) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onLookupNumber(searchQuery) }) {
                                Icon(Icons.Default.Shield, contentDescription = stringResource(R.string.lookup_button), tint = MetallicGold)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface,
                        focusedBorderColor = MetallicGold,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_input")
                )
            }

            // Quick Luxury Action Pills (Dialer, Caller ID Shield, NEGM AI)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenDialer,
                        modifier = Modifier.weight(1f).testTag("home_quick_dialer"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Dialpad, contentDescription = null, tint = MetallicGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.nav_dialer), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenShield,
                        modifier = Modifier.weight(1f).testTag("home_quick_shield"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MetallicGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.nav_caller_id), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenAi,
                        modifier = Modifier.weight(1f).testTag("home_quick_ai"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.nav_ai), color = MetallicGold, maxLines = 1)
                    }
                }
            }

            // Default Dialer Activation Card if needed
            item {
                AnimatedVisibility(visible = !isDefaultDialer) {
                    LuxuryCard(highlighted = true) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MetallicGold.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Phone, contentDescription = null, tint = MetallicGold)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.default_dialer_banner_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.default_dialer_banner_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                            Button(
                                onClick = {
                                    TelecomHelper.createRequestDefaultDialerIntent(context)?.let { roleLauncher.launch(it) }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("home_set_default_dialer")
                            ) {
                                Text(stringResource(R.string.set_default_dialer))
                            }
                        }
                    }
                }
            }

            // Quick Search Contact Results when typing
            if (matchingContacts.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.contacts_title), style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                }
                items(matchingContacts, key = { "search_${it.id}" }) { contact ->
                    LuxuryCard(onClick = { onOpenProfile(contact) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NegmContactAvatar(contact.displayName, contact.photoUri, size = 44.dp, goldRing = contact.starred)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(contact.phoneNumber, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                viewModel.setDialInput(contact.phoneNumber)
                                viewModel.placeCellularCall(contact.phoneNumber)
                            }) {
                                Icon(Icons.Default.Call, contentDescription = "Call", tint = EmeraldTrust)
                            }
                        }
                    }
                }
            }

            // Favorites Strip
            if (favorites.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.favorites_title), style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(favorites, key = { "fav_home_${it.id}" }) { fav ->
                            Column(
                                modifier = Modifier
                                    .width(72.dp)
                                    .clickable { onOpenProfile(fav) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NegmContactAvatar(
                                    displayName = fav.displayName,
                                    photoUri = fav.photoUri,
                                    size = 58.dp,
                                    goldRing = true,
                                    availabilityStatus = fav.availabilityStatus
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = fav.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Missed Call Quick Notice if any
            if (missedCalls.isNotEmpty()) {
                item {
                    LuxuryCard(
                        highlighted = false,
                        onClick = { selectedFilter = CallDirection.MISSED }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.CallMissed, contentDescription = null, tint = CrimsonAlert)
                            Text(
                                text = stringResource(R.string.missed_calls_count_fmt, missedCalls.size),
                                style = MaterialTheme.typography.bodyLarge,
                                color = CrimsonAlert,
                                modifier = Modifier.weight(1f)
                            )
                            Text(stringResource(R.string.filter_missed), style = MaterialTheme.typography.labelLarge, color = MetallicGold)
                        }
                    }
                }
            }

            // Recent Calls Filter Bar
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.recents_title), style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedFilter == null,
                                onClick = { selectedFilter = null },
                                label = { Text(stringResource(R.string.filter_all)) }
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
                                selected = selectedFilter == CallDirection.BLOCKED,
                                onClick = { selectedFilter = CallDirection.BLOCKED },
                                label = { Text(stringResource(R.string.filter_blocked)) }
                            )
                        }
                    }
                }
            }

            if (filteredCalls.isEmpty()) {
                item {
                    LuxuryCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = MetallicGold, modifier = Modifier.size(34.dp))
                            Text(stringResource(R.string.no_calls_yet), style = MaterialTheme.typography.bodyLarge)
                            OutlinedButton(
                                onClick = {
                                    permLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALL_LOG,
                                            Manifest.permission.READ_CONTACTS,
                                            Manifest.permission.WRITE_CONTACTS
                                        )
                                    )
                                }
                            ) {
                                Text(stringResource(R.string.grant_permissions))
                            }
                        }
                    }
                }
            } else {
                items(filteredCalls.take(80), key = { it.id }) { call ->
                    val matchedContact = contactByTail[PhoneNumberNormalizer.tailMatchKey(call.normalizedNumber)]
                    val dirIcon = when (call.direction) {
                        CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
                        CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
                        CallDirection.MISSED -> Icons.AutoMirrored.Filled.CallMissed
                        CallDirection.BLOCKED -> Icons.Default.Block
                    }
                    val dirTint = when (call.direction) {
                        CallDirection.MISSED, CallDirection.BLOCKED -> CrimsonAlert
                        CallDirection.INCOMING -> EmeraldTrust
                        CallDirection.OUTGOING -> MetallicGold
                    }
                    val title = matchedContact?.displayName
                        ?: call.cachedName?.takeIf { it.isNotBlank() }
                        ?: call.number

                    LuxuryCard(
                        onClick = {
                            if (matchedContact != null) onOpenProfile(matchedContact)
                            else onLookupNumber(call.number)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NegmContactAvatar(
                                displayName = title,
                                photoUri = matchedContact?.photoUri,
                                size = 46.dp,
                                goldRing = matchedContact?.starred == true
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (call.direction == CallDirection.MISSED) CrimsonAlert else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (matchedContact?.starred == true) {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = MetallicGold, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(dirIcon, contentDescription = null, tint = dirTint, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "${DateUtils.getRelativeTimeSpanString(call.timestampMillis)} • ${call.durationSeconds}s",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                            IconButton(onClick = { onStartVoip(call.number) }) {
                                Icon(Icons.Default.VideoCall, contentDescription = "VoIP", tint = MetallicGold)
                            }
                            IconButton(onClick = { viewModel.placeCellularCall(call.number) }) {
                                Icon(Icons.Default.Call, contentDescription = "Call", tint = EmeraldTrust)
                            }
                        }
                    }
                }
            }
        }

        // Floating Gold Dialer Call FAB
        FloatingActionButton(
            onClick = onOpenDialer,
            containerColor = MetallicGold,
            contentColor = ObsidianBlack,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .size(62.dp)
                .testTag("home_dialer_fab")
        ) {
            Icon(Icons.Default.Dialpad, contentDescription = stringResource(R.string.nav_dialer), modifier = Modifier.size(26.dp))
        }
    }

    if (showMissedAlertsDialog) {
        AlertDialog(
            onDismissRequest = { showMissedAlertsDialog = false },
            containerColor = ObsidianCard,
            title = { Text(stringResource(R.string.missed_call_alerts), color = MetallicGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (missedCalls.isEmpty() && reminders.isEmpty()) {
                        Text(stringResource(R.string.no_missed_alerts))
                    } else {
                        missedCalls.take(5).forEach { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.cachedName?.ifBlank { m.number } ?: m.number, fontWeight = FontWeight.SemiBold)
                                    Text(DateUtils.getRelativeTimeSpanString(m.timestampMillis).toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = {
                                    showMissedAlertsDialog = false
                                    viewModel.placeCellularCall(m.number)
                                }) {
                                    Icon(Icons.Default.Call, contentDescription = "Call back", tint = EmeraldTrust)
                                }
                            }
                        }
                        reminders.filter { it.entryType == "REMINDER" }.take(4).forEach { rem ->
                            Text("⏰ ${rem.displayName ?: rem.normalizedNumber}: ${rem.contentText}", color = MetallicGold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMissedAlertsDialog = false }) {
                    Text(stringResource(R.string.close_action), color = MetallicGold)
                }
            }
        )
    }
}
