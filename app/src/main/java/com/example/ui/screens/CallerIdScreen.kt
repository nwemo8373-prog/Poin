package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.callerid.RiskLevel
import com.example.callerid.TrustBadge
import com.example.telecom.TelecomHelper
import com.example.ui.NegmViewModel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldTrust

@Composable
fun CallerIdScreen(
    viewModel: NegmViewModel,
    initialLookupQuery: String = ""
) {
    val context = LocalContext.current
    var query by remember(initialLookupQuery) { mutableStateOf(initialLookupQuery) }
    val lookupResult by viewModel.lookupResult.collectAsStateWithLifecycle()
    val isLookingUp by viewModel.isLookingUp.collectAsStateWithLifecycle()
    val blockedNumbers by viewModel.blockedNumbers.collectAsStateWithLifecycle()
    val directoryEntries by viewModel.directoryEntries.collectAsStateWithLifecycle()
    val isScreeningHeld by viewModel.isCallScreeningHeld.collectAsStateWithLifecycle()

    var listTab by remember { mutableIntStateOf(0) }
    var showReportDialog by remember { mutableStateOf(false) }

    val screeningLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshTelecomEnvironment()
    }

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
            Text(stringResource(R.string.caller_id_title), style = MaterialTheme.typography.titleLarge)
            if (!isScreeningHeld) {
                OutlinedButton(
                    onClick = {
                        TelecomHelper.createRequestCallScreeningIntent(context)?.let { screeningLauncher.launch(it) }
                    },
                    modifier = Modifier.testTag("enable_call_screening_button")
                ) {
                    Text(stringResource(R.string.call_screening_prompt))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.lookup_number_hint)) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("caller_id_search_input"),
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = { viewModel.lookupNumber(query) },
                modifier = Modifier
                    .height(54.dp)
                    .testTag("caller_id_verify_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.lookup_button))
            }
        }

        if (isLookingUp) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        lookupResult?.let { res ->
            val accent = when (res.riskLevel) {
                RiskLevel.SAFE -> EmeraldTrust
                RiskLevel.LOW -> ElectricCyan
                RiskLevel.MEDIUM -> AmberWarning
                RiskLevel.HIGH -> CrimsonAlert
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            imageVector = when (res.trustBadge) {
                                TrustBadge.VERIFIED_BUSINESS, TrustBadge.CONTACTS, TrustBadge.WHITELISTED -> Icons.Default.VerifiedUser
                                TrustBadge.SUSPECTED_SPAM, TrustBadge.BLOCKED -> Icons.Default.Warning
                                else -> Icons.Default.Shield
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = res.displayName ?: stringResource(R.string.unknown_caller),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${res.normalizedNumber} • ${res.sourceLabel} • Trust ${res.trustScore}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = accent
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { res.trustScore / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent
                    )

                    if (res.patternNotes.isNotEmpty()) {
                        res.patternNotes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.blockOrWhitelistNumber(res.rawNumber, "BLACKLIST", "User blocked") },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.block_number))
                        }
                        OutlinedButton(
                            onClick = { viewModel.blockOrWhitelistNumber(res.rawNumber, "WHITELIST", "Trusted") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.whitelist_number))
                        }
                    }
                    OutlinedButton(
                        onClick = { showReportDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Report, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.report_number))
                    }
                }
            }
        }

        TabRow(selectedTabIndex = listTab) {
            Tab(selected = listTab == 0, onClick = { listTab = 0 }, text = { Text(stringResource(R.string.blacklist_tab)) })
            Tab(selected = listTab == 1, onClick = { listTab = 1 }, text = { Text(stringResource(R.string.whitelist_tab)) })
            Tab(selected = listTab == 2, onClick = { listTab = 2 }, text = { Text(stringResource(R.string.directory_tab)) })
        }

        val blacklist = remember(blockedNumbers) { blockedNumbers.filter { it.listType == "BLACKLIST" } }
        val whitelist = remember(blockedNumbers) { blockedNumbers.filter { it.listType == "WHITELIST" } }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (listTab) {
                0 -> items(blacklist, key = { it.normalizedNumber }) { entry ->
                    BlockedRuleRow(entry.phoneNumber, entry.reason) { viewModel.removeBlockedRule(entry.normalizedNumber) }
                }
                1 -> items(whitelist, key = { it.normalizedNumber }) { entry ->
                    BlockedRuleRow(entry.phoneNumber, entry.reason) { viewModel.removeBlockedRule(entry.normalizedNumber) }
                }
                else -> items(directoryEntries, key = { it.normalizedNumber }) { dir ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dir.verifiedName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${dir.normalizedNumber} • ${dir.category} • Trust ${dir.trustScore}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ElectricCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog && lookupResult != null) {
        var selectedCat by remember { mutableStateOf("SPAM") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text(stringResource(R.string.report_number)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(lookupResult!!.normalizedNumber, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("SPAM", "SCAM", "TELEMARKETER", "SAFE").forEach { cat ->
                            FilterChip(
                                selected = selectedCat == cat,
                                onClick = { selectedCat = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Details (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.submitSpamReport(lookupResult!!.rawNumber, selectedCat, notes)
                    showReportDialog = false
                }) {
                    Text(stringResource(R.string.report_number))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun BlockedRuleRow(number: String, reason: String, onRemove: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(number, style = MaterialTheme.typography.titleMedium)
                if (reason.isNotBlank()) {
                    Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = CrimsonAlert)
            }
        }
    }
}
