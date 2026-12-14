package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiResultState
import com.example.ui.NegmViewModel
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NegmAiScreen(viewModel: NegmViewModel) {
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val aiProvider by viewModel.aiProviderMode.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    var prompt by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ElectricCyan)
            Column {
                Text(stringResource(R.string.ai_title), style = MaterialTheme.typography.titleLarge)
                Text("${stringResource(R.string.ai_subtitle)} • ${aiProvider.label}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
            }
        }

        Text(
            text = stringResource(R.string.ai_consent_notice),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistChip(
                onClick = {
                    val text = prompt.ifBlank { "Analyze whether this message is phishing: 'Urgent bank suspension, verify PIN at http://bit.ly/xyz'" }
                    viewModel.runAiTask("Analyze this message for scam/phishing indicators:\n$text", "Scam Detector")
                },
                label = { Text("Scam Check") },
                leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            AssistChip(
                onClick = {
                    val text = prompt.ifBlank { "مرحباً، سأتصل بك بعد الاجتماع" }
                    viewModel.runAiTask("Translate cleanly between Arabic and English:\n$text", "Translator")
                },
                label = { Text("Translate AR/EN") },
                leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            AssistChip(
                onClick = {
                    val sample = contacts.take(15).joinToString(", ") { "${it.displayName}:${it.phoneNumber}" }
                    viewModel.runAiTask(
                        "Suggest clean contact organization categories and duplicate checks for these local contacts (do not invent missing data): $sample",
                        "Contact Organizer"
                    )
                },
                label = { Text("Organize Contacts") },
                leadingIcon = { Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            AssistChip(
                onClick = {
                    val recent = callLogs.take(10).joinToString(", ") { "${it.number}(${it.direction})" }
                    viewModel.runAiTask(
                        "Suggest call classification categories for these recent call numbers based strictly on patterns (never invent identities): $recent",
                        "Call Classifier"
                    )
                },
                label = { Text("Classify Calls") }
            )
            AssistChip(
                onClick = { viewModel.transcribeLastRecordedVoiceNote() },
                label = { Text("Transcribe Voice Note") },
                leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            placeholder = { Text(stringResource(R.string.ai_prompt_hint)) },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_prompt_input"),
            shape = RoundedCornerShape(16.dp)
        )

        Button(
            onClick = {
                if (prompt.isNotBlank()) {
                    viewModel.runAiTask(prompt, "NEGM AI")
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_submit_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Run NEGM AI")
        }

        when (val state = aiState) {
            AiResultState.Idle -> {}
            AiResultState.Loading -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    Text("Thinking with Gemini 4 Hydrogen…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            is AiResultState.Streaming -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(state.taskLabel, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        Text(state.text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            is AiResultState.Success -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(state.taskLabel, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        Text(state.text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            is AiResultState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonAlert.copy(alpha = 0.16f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.message,
                        color = CrimsonAlert,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}
