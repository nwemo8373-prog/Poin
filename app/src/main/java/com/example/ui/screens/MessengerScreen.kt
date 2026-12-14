package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.model.ChatMessageDoc
import com.example.data.model.ChatRoomDoc
import com.example.ui.NegmViewModel
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldTrust
import com.example.ui.theme.PureWhite
import com.google.android.gms.location.LocationServices

@Composable
fun MessengerScreen(
    viewModel: NegmViewModel,
    onAskAi: (String, String) -> Unit
) {
    val context = LocalContext.current
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val messages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val selectedChat = remember(chats, selectedChatId) {
        chats.firstOrNull { it.id == selectedChatId }
    }

    if (selectedChat != null) {
        BackHandler { viewModel.selectChat(null) }
        ChatThreadView(
            chat = selectedChat,
            messages = messages,
            contacts = contacts,
            aiConsent = settings.aiSummaryConsent,
            viewModel = viewModel,
            onBack = { viewModel.selectChat(null) },
            onAskAi = onAskAi
        )
    } else {
        val sortedChats = remember(chats, searchQuery, viewModel.currentUserId) {
            chats
                .filter { searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) }
                .sortedByDescending { viewModel.currentUserId in it.pinnedBy }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.messages_title), style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldTrust, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.e2ee_badge), style = MaterialTheme.typography.labelSmall, color = EmeraldTrust)
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_messages_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                if (sortedChats.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(32.dp))
                            Text("No encrypted conversations yet. Tap + to create a 1:1 or Group chat.", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(sortedChats, key = { it.id }) { chat ->
                            val isPinned = viewModel.currentUserId in chat.pinnedBy
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.selectChat(chat.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (isPinned) {
                                                Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                            }
                                            Text(chat.title, style = MaterialTheme.typography.titleMedium)
                                        }
                                        Text(
                                            text = if (chat.groupChat) "Encrypted Group (${chat.memberUids.size})" else "Direct AES-256-GCM",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { viewModel.togglePinChat(chat) }) {
                                        Icon(
                                            Icons.Default.PushPin,
                                            contentDescription = stringResource(R.string.pin_chat),
                                            tint = if (isPinned) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = ElectricBlue,
                contentColor = PureWhite,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("new_chat_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.new_chat))
            }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var isGroup by remember { mutableStateOf(false) }
        var memberUids by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.new_chat)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Conversation Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null)
                            Text(stringResource(R.string.new_group))
                        }
                        Switch(checked = isGroup, onCheckedChange = { isGroup = it })
                    }
                    OutlinedTextField(
                        value = memberUids,
                        onValueChange = { memberUids = it },
                        label = { Text("Peer UID(s) comma-separated (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank()) {
                        viewModel.createChat(title, isGroup, memberUids)
                        showCreateDialog = false
                    }
                }) {
                    Text(stringResource(R.string.new_chat))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChatThreadView(
    chat: ChatRoomDoc,
    messages: List<ChatMessageDoc>,
    contacts: List<com.example.telecom.DeviceContactItem>,
    aiConsent: Boolean,
    viewModel: NegmViewModel,
    onBack: () -> Unit,
    onAskAi: (String, String) -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var searchInChat by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var showLocationConsent by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryFileName(context, uri) ?: "media_attachment"
            viewModel.sendMessage(chat, "Shared media: $name ($uri)", "IMAGE", attachmentName = name)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryFileName(context, uri) ?: "document"
            viewModel.sendMessage(chat, "Shared file: $name", "FILE", attachmentName = name)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isRecordingVoice = viewModel.startVoiceNoteRecording()
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                LocationServices.getFusedLocationProviderClient(context).lastLocation
                    .addOnSuccessListener { loc ->
                        if (loc != null) {
                            viewModel.sendMessage(
                                chat,
                                "Shared location: ${loc.latitude}, ${loc.longitude}",
                                "LOCATION"
                            )
                        }
                    }
            } catch (_: SecurityException) {
            }
        }
    }

    val decryptedMessages = remember(messages, searchInChat, chat) {
        messages.map { msg ->
            msg to viewModel.decryptMessage(chat, msg)
        }.filter { (_, text) ->
            searchInChat.isBlank() || text.contains(searchInChat, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(chat.title, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.e2ee_badge), style = MaterialTheme.typography.labelSmall, color = EmeraldTrust)
            }
            IconButton(onClick = { showSearch = !showSearch }) {
                Icon(Icons.Default.Search, contentDescription = "Search chat")
            }
            if (aiConsent && decryptedMessages.isNotEmpty()) {
                IconButton(onClick = {
                    val transcript = decryptedMessages.takeLast(15).joinToString("\n") { it.second }
                    onAskAi("Summarize this conversation concisely:\n$transcript", "Chat Summary")
                }) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "Summarize with AI", tint = ElectricCyan)
                }
            }
        }

        if (showSearch) {
            OutlinedTextField(
                value = searchInChat,
                onValueChange = { searchInChat = it },
                placeholder = { Text(stringResource(R.string.search_messages_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // Messages List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(decryptedMessages, key = { it.first.id.ifBlank { it.first.ciphertext } }) { (msg, plain) ->
                val isMine = msg.senderUid == viewModel.currentUserId || msg.senderUid == "local"
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isMine) ElectricBlue else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (!msg.replyPreview.isNullOrBlank()) {
                                Text(
                                    text = "↩ ${msg.replyPreview}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            Text(
                                text = plain,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isMine) PureWhite else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(msg.messageType, style = MaterialTheme.typography.labelSmall)
                                if (isMine) {
                                    Icon(
                                        Icons.Default.DoneAll,
                                        contentDescription = "Read receipt",
                                        tint = if (msg.readBy.size > 1) ElectricCyan else PureWhite.copy(alpha = 0.7f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = stringResource(R.string.reply_action),
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { replyTarget = msg.id to plain.take(60) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Attachment Quick Bar
        LazyRow(
            modifier = Modifier.padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                AssistChip(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    label = { Text(stringResource(R.string.share_photo)) },
                    leadingIcon = { Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            item {
                AssistChip(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    label = { Text(stringResource(R.string.share_file)) },
                    leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            item {
                AssistChip(
                    onClick = { showContactPicker = true },
                    label = { Text(stringResource(R.string.share_contact)) },
                    leadingIcon = { Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            item {
                AssistChip(
                    onClick = { showLocationConsent = true },
                    label = { Text(stringResource(R.string.share_location)) },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        if (replyTarget != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Replying to: ${replyTarget!!.second}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel reply")
                }
            }
        }

        // Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = {
                    if (isRecordingVoice) {
                        isRecordingVoice = false
                        viewModel.stopAndSendVoiceNote(chat)
                    } else {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            isRecordingVoice = viewModel.startVoiceNoteRecording()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = if (isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = stringResource(R.string.record_voice_note),
                    tint = if (isRecordingVoice) CrimsonAlert else ElectricCyan
                )
            }

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text(stringResource(R.string.type_message_hint)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input"),
                shape = RoundedCornerShape(18.dp),
                maxLines = 3
            )

            IconButton(
                onClick = {
                    if (draft.isNotBlank()) {
                        viewModel.sendMessage(
                            chat = chat,
                            plaintext = draft.trim(),
                            replyToId = replyTarget?.first,
                            replyPreview = replyTarget?.second
                        )
                        draft = ""
                        replyTarget = null
                    }
                },
                modifier = Modifier.testTag("chat_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = ElectricBlue)
            }
        }
    }

    if (showLocationConsent) {
        AlertDialog(
            onDismissRequest = { showLocationConsent = false },
            title = { Text(stringResource(R.string.share_location)) },
            text = { Text("Share your approximate current location in this encrypted conversation?") },
            confirmButton = {
                Button(onClick = {
                    showLocationConsent = false
                    locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { showLocationConsent = false }) { Text("Cancel") }
            }
        )
    }

    if (showContactPicker) {
        AlertDialog(
            onDismissRequest = { showContactPicker = false },
            title = { Text(stringResource(R.string.share_contact)) },
            text = {
                if (contacts.isEmpty()) {
                    Text("No device contacts available.")
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(contacts.take(25), key = { it.id }) { c ->
                            TextButton(
                                onClick = {
                                    viewModel.sendMessage(chat, "Contact: ${c.displayName} (${c.phoneNumber})", "CONTACT")
                                    showContactPicker = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${c.displayName} • ${c.phoneNumber}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactPicker = false }) { Text("Close") }
            }
        )
    }
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
        }
    } catch (_: Exception) {
        null
    }
}
