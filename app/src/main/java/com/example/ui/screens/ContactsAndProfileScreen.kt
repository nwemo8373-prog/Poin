package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.callerid.PhoneNumberNormalizer
import com.example.data.repository.findActivity
import com.example.telecom.DeviceContactItem
import com.example.telecom.DeviceContactsAndLogsReader
import com.example.telecom.GmailAuthOutcome
import com.example.telecom.GoogleContactsSyncManager
import com.example.telecom.SyncedAccountInfo
import com.example.ui.NegmViewModel
import com.example.ui.components.LuxuryCard
import com.example.ui.components.NegmContactAvatar
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.MetallicGoldDim
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.launch

@Composable
fun ContactsDirectoryScreen(
    viewModel: NegmViewModel,
    selectedContactId: Long?,
    onSelectContact: (Long?) -> Unit,
    onCallNumber: (String) -> Unit,
    onVideoCallPeer: (String) -> Unit,
    onMessageContact: (DeviceContactItem) -> Unit,
    onLookupNumber: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val googleAccounts by viewModel.googleAccounts.collectAsStateWithLifecycle()
    val gmailContacts by viewModel.gmailContacts.collectAsStateWithLifecycle()
    val isSyncingGmail by viewModel.isSyncingGmail.collectAsStateWithLifecycle()

    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Favorites, 2=Gmail
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showGmailModal by remember { mutableStateOf(false) }

    val selectedContact = remember(contacts, selectedContactId) {
        selectedContactId?.let { id -> contacts.firstOrNull { it.id == id } }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshTelecomEnvironment()
    }

    val gmailConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val act = context.findActivity() ?: return@rememberLauncherForActivityResult
        val token = GoogleContactsSyncManager.extractTokenFromActivityResult(act, result.data)
        if (!token.isNullOrBlank()) {
            viewModel.fetchGmailContacts(token)
        } else {
            viewModel.showBanner("Gmail Contacts permission cancelled or unavailable.")
        }
    }

    if (selectedContact != null) {
        BackHandler { onSelectContact(null) }
        ContactProfileScreen(
            contact = selectedContact,
            viewModel = viewModel,
            onBack = { onSelectContact(null) },
            onCall = { onCallNumber(selectedContact.phoneNumber) },
            onVideoCall = { onVideoCallPeer(selectedContact.phoneNumber) },
            onMessage = { onMessageContact(selectedContact) },
            onLookup = { onLookupNumber(selectedContact.phoneNumber) }
        )
        return
    }

    val displayedContacts = remember(contacts, filterTab, search) {
        contacts.filter { c ->
            val tabMatch = when (filterTab) {
                1 -> c.starred
                2 -> c.isGoogleSynced
                else -> true
            }
            val searchMatch = search.isBlank() ||
                c.displayName.contains(search, ignoreCase = true) ||
                c.phoneNumber.contains(search, ignoreCase = true) ||
                (c.organization?.contains(search, ignoreCase = true) == true)
            tabMatch && searchMatch
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.contacts_title), style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(
                    onClick = {
                        showGmailModal = true
                        val act = context.findActivity()
                        if (act != null) {
                            scope.launch {
                                when (val res = GoogleContactsSyncManager.requestContactsAuthorization(act)) {
                                    is GmailAuthOutcome.Authorized -> viewModel.fetchGmailContacts(res.accessToken)
                                    is GmailAuthOutcome.NeedsConsent ->
                                        gmailConsentLauncher.launch(IntentSenderRequest.Builder(res.intentSender).build())
                                    is GmailAuthOutcome.Error -> { /* Device Google accounts shown in sheet */ }
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("gmail_sync_button")
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, tint = MetallicGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.gmail_contacts_btn), color = MetallicGold)
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(stringResource(R.string.search_contacts_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MetallicGold) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contacts_search_input")
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filterTab == 0,
                        onClick = { filterTab = 0 },
                        label = { Text("${stringResource(R.string.filter_all)} (${contacts.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterTab == 1,
                        onClick = { filterTab = 1 },
                        label = { Text(stringResource(R.string.favorites_title)) }
                    )
                }
                item {
                    FilterChip(
                        selected = filterTab == 2,
                        onClick = { filterTab = 2 },
                        label = { Text(stringResource(R.string.gmail_synced_filter)) }
                    )
                }
            }

            if (displayedContacts.isEmpty()) {
                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MetallicGold, modifier = Modifier.size(38.dp))
                        Text(stringResource(R.string.no_contacts_yet), style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    contactsPermLauncher.launch(
                                        arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
                                    )
                                }
                            ) {
                                Text(stringResource(R.string.grant_permissions))
                            }
                            Button(
                                onClick = { showAddDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack)
                            ) {
                                Text(stringResource(R.string.add_contact))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 86.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayedContacts, key = { it.id }) { contact ->
                        LuxuryCard(
                            onClick = { onSelectContact(contact.id) },
                            highlighted = contact.starred
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NegmContactAvatar(
                                    displayName = contact.displayName,
                                    photoUri = contact.photoUri,
                                    size = 50.dp,
                                    goldRing = contact.starred,
                                    availabilityStatus = contact.availabilityStatus
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = contact.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (contact.isGoogleSynced) {
                                            Icon(Icons.Default.Email, contentDescription = "Gmail synced", tint = MetallicGold, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Text(
                                        text = contact.phoneNumber,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!contact.organization.isNullOrBlank()) {
                                        Text(
                                            text = contact.organization,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MetallicGold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.toggleContactStarred(contact) }) {
                                    Icon(
                                        imageVector = if (contact.starred) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = stringResource(R.string.favorites_title),
                                        tint = MetallicGold
                                    )
                                }
                                IconButton(onClick = { onMessageContact(contact) }) {
                                    Icon(Icons.Default.ChatBubble, contentDescription = stringResource(R.string.nav_messages), tint = MetallicGold)
                                }
                                IconButton(onClick = { onCallNumber(contact.phoneNumber) }) {
                                    Icon(Icons.Default.Call, contentDescription = stringResource(R.string.call_button), tint = EmeraldTrust)
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                val hasWrite = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
                if (!hasWrite) {
                    contactsPermLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
                }
                showAddDialog = true
            },
            containerColor = MetallicGold,
            contentColor = ObsidianBlack,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_contact_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_contact))
        }
    }

    if (showAddDialog) {
        ContactEditorDialog(
            title = stringResource(R.string.add_contact),
            initialContact = null,
            googleAccounts = googleAccounts,
            onDismiss = { showAddDialog = false },
            onSave = { name, phone, email, org, note, photoUri, account ->
                viewModel.createDeviceContact(name, phone, email, org, note, photoUri, account)
                showAddDialog = false
            }
        )
    }

    if (showGmailModal) {
        AlertDialog(
            onDismissRequest = { showGmailModal = false },
            containerColor = ObsidianCard,
            title = { Text(stringResource(R.string.gmail_contacts_btn), color = MetallicGold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (googleAccounts.isNotEmpty()) {
                        Text(
                            text = "Device Gmail accounts: ${googleAccounts.joinToString { it.accountName }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldTrust
                        )
                    }
                    if (isSyncingGmail) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MetallicGold)
                            Text("Syncing Google People API...")
                        }
                    }
                    if (gmailContacts.isEmpty()) {
                        Text(
                            text = "Grant Google Contacts access to fetch numbers stored in your Gmail account, or view Android contacts synced to ${googleAccounts.firstOrNull()?.accountName ?: "your Google account"} under the Gmail tab.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(gmailContacts, key = { it.resourceName.ifBlank { it.normalizedNumber } }) { gc ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NegmContactAvatar(gc.displayName, gc.photoUrl, size = 38.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(gc.displayName, fontWeight = FontWeight.Medium)
                                        Text("${gc.phoneNumber} ${gc.email ?: ""}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onCallNumber(gc.phoneNumber) }) {
                                        Icon(Icons.Default.Call, contentDescription = "Call", tint = EmeraldTrust)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (gmailContacts.isNotEmpty()) {
                    Button(
                        onClick = {
                            viewModel.importGmailContactsToPhone(gmailContacts, googleAccounts.firstOrNull())
                            showGmailModal = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack)
                    ) {
                        Text(stringResource(R.string.import_all_gmail))
                    }
                } else {
                    TextButton(onClick = {
                        filterTab = 2
                        showGmailModal = false
                    }) {
                        Text(stringResource(R.string.view_gmail_tab), color = MetallicGold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showGmailModal = false }) {
                    Text(stringResource(R.string.close_action), color = MetallicGold)
                }
            }
        )
    }
}

@Composable
fun ContactProfileScreen(
    contact: DeviceContactItem,
    viewModel: NegmViewModel,
    onBack: () -> Unit,
    onCall: () -> Unit,
    onVideoCall: () -> Unit,
    onMessage: () -> Unit,
    onLookup: () -> Unit
) {
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val notes by viewModel.callNotesAndRecordings.collectAsStateWithLifecycle()
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }

    val contactTail = remember(contact.normalizedNumber) {
        PhoneNumberNormalizer.tailMatchKey(contact.normalizedNumber)
    }
    val contactCalls = remember(callLogs, contactTail) {
        callLogs.filter { PhoneNumberNormalizer.tailMatchKey(it.normalizedNumber) == contactTail }
    }
    val contactNotes = remember(notes, contactTail) {
        notes.filter { PhoneNumberNormalizer.tailMatchKey(it.normalizedNumber) == contactTail }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(bottom = 40.dp)
    ) {
        // Luxury Top Bar + Large Profile Photo Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(MetallicGoldDim.copy(alpha = 0.45f), ObsidianBlack))
                    )
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Row {
                            IconButton(onClick = { viewModel.toggleContactStarred(contact) }) {
                                Icon(
                                    imageVector = if (contact.starred) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = MetallicGold
                                )
                            }
                            IconButton(onClick = { showEditDialog = true }, modifier = Modifier.testTag("edit_contact_button")) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_contact), tint = MetallicGold)
                            }
                            IconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CrimsonAlert)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    NegmContactAvatar(
                        displayName = contact.displayName,
                        photoUri = contact.photoUri,
                        size = 116.dp,
                        goldRing = true,
                        availabilityStatus = contact.availabilityStatus
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = contact.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = contact.phoneNumber,
                        style = MaterialTheme.typography.titleMedium,
                        color = MetallicGold
                    )
                    if (!contact.organization.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = contact.organization,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!contact.accountName.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (contact.isGoogleSynced) "Gmail: ${contact.accountName}" else contact.accountName,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldTrust
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    // Primary Action Buttons: Call, Video, Message, Caller ID
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ProfileActionPill(Icons.Default.Call, stringResource(R.string.call_button), EmeraldTrust, ObsidianBlack, onCall)
                        ProfileActionPill(Icons.Default.VideoCall, stringResource(R.string.video_short), MetallicGold, ObsidianBlack, onVideoCall)
                        ProfileActionPill(Icons.Default.ChatBubble, stringResource(R.string.message_short), ObsidianCard, PureWhite, onMessage)
                        ProfileActionPill(Icons.Default.Shield, stringResource(R.string.lookup_short), ObsidianCard, MetallicGold, onLookup)
                    }
                }
            }
        }

        // Additional Info Card
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.contact_details_label), style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                        Text("${stringResource(R.string.phone_label)}: ${contact.phoneNumber}", style = MaterialTheme.typography.bodyLarge)
                        if (!contact.email.isNullOrBlank()) {
                            Text("Email: ${contact.email}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!contact.note.isNullOrBlank()) {
                            Text("Notes: ${contact.note}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.edit_photo_and_info))
                        }
                    }
                }

                // Quick Call Note Input
                LuxuryCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.call_notes_and_recordings), style = MaterialTheme.typography.titleMedium, color = MetallicGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = noteDraft,
                                onValueChange = { noteDraft = it },
                                placeholder = { Text(stringResource(R.string.add_note_hint)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Button(
                                onClick = {
                                    if (noteDraft.isNotBlank()) {
                                        viewModel.saveCallNoteOrReminder(contact.phoneNumber, contact.displayName, "NOTE", noteDraft)
                                        noteDraft = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack)
                            ) {
                                Text(stringResource(R.string.save_action))
                            }
                        }
                        contactNotes.forEach { n ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("• [${n.entryType}] ${n.contentText}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.deleteCallNoteOrRecording(n.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Text("${stringResource(R.string.recents_title)} (${contactCalls.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (contactCalls.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.no_calls_for_contact),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            items(contactCalls.take(20), key = { it.id }) { call ->
                LuxuryCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(call.direction.name, fontWeight = FontWeight.SemiBold, color = MetallicGold)
                        Text(
                            "${DateUtils.getRelativeTimeSpanString(call.timestampMillis)} • ${call.durationSeconds}s",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        ContactEditorDialog(
            title = stringResource(R.string.edit_contact),
            initialContact = contact,
            googleAccounts = emptyList(),
            onDismiss = { showEditDialog = false },
            onSave = { name, phone, email, org, note, photoUri, _ ->
                viewModel.updateDeviceContact(contact, name, phone, email, org, note, photoUri)
                showEditDialog = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = ObsidianCard,
            title = { Text(stringResource(R.string.delete_contact_title)) },
            text = { Text("Delete ${contact.displayName} (${contact.phoneNumber}) from Android Contacts?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDeviceContact(contact)
                        showDeleteConfirm = false
                        onBack()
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
private fun ProfileActionPill(
    icon: ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = PureWhite)
    }
}

@Composable
private fun ContactEditorDialog(
    title: String,
    initialContact: DeviceContactItem?,
    googleAccounts: List<SyncedAccountInfo>,
    onDismiss: () -> Unit,
    onSave: (String, String, String?, String?, String?, Uri?, SyncedAccountInfo?) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialContact?.displayName ?: "") }
    var phone by remember { mutableStateOf(initialContact?.phoneNumber ?: "") }
    var email by remember { mutableStateOf(initialContact?.email ?: "") }
    var org by remember { mutableStateOf(initialContact?.organization ?: "") }
    var note by remember { mutableStateOf(initialContact?.note ?: "") }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAccount by remember { mutableStateOf(googleAccounts.firstOrNull()) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pickedPhotoUri = uri }

    val customFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) pickedPhotoUri = uri }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok -> if (ok && cameraTempUri != null) pickedPhotoUri = cameraTempUri }

    val camPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val outUri = DeviceContactsAndLogsReader.createCameraPhotoUri(context)
            cameraTempUri = outUri
            cameraLauncher.launch(outUri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text(title, color = MetallicGold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NegmContactAvatar(
                        displayName = name.ifBlank { "N" },
                        photoUri = pickedPhotoUri?.toString() ?: initialContact?.photoUri,
                        size = 56.dp,
                        goldRing = true
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.photo_sources_label), style = MaterialTheme.typography.labelLarge, color = MetallicGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianSurface)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = "Gallery", tint = MetallicGold, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    if (camOk) {
                                        val outUri = DeviceContactsAndLogsReader.createCameraPhotoUri(context)
                                        cameraTempUri = outUri
                                        cameraLauncher.launch(outUri)
                                    } else {
                                        camPermLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianSurface)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = "Camera", tint = MetallicGold, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { customFilePicker.launch(arrayOf("image/*")) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ObsidianSurface)
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = "Upload Photo", tint = MetallicGold, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = org, onValueChange = { org = it }, label = { Text("Company / Role (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())

                if (googleAccounts.isNotEmpty() && initialContact == null) {
                    Text("Save into Gmail Account:", style = MaterialTheme.typography.labelSmall, color = MetallicGold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(googleAccounts) { acc ->
                            FilterChip(
                                selected = selectedAccount == acc,
                                onClick = { selectedAccount = if (selectedAccount == acc) null else acc },
                                label = { Text(acc.accountName) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name,
                        phone,
                        email.takeIf { it.isNotBlank() },
                        org.takeIf { it.isNotBlank() },
                        note.takeIf { it.isNotBlank() },
                        pickedPhotoUri,
                        selectedAccount
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MetallicGold, contentColor = ObsidianBlack)
            ) {
                Text(stringResource(R.string.save_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close_action)) }
        }
    )
}
