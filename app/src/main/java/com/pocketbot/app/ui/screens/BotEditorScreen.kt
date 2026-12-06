package com.pocketbot.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.domain.BotTemplates
import com.pocketbot.app.domain.ProviderPresets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotEditorScreen(
    existingBot: BotEntity?,
    defaultProviderId: String,
    onFetchModels: suspend (String, String) -> List<String>,
    onBack: () -> Unit,
    onSave: (BotEntity) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val initialPreset = ProviderPresets.byId(existingBot?.providerId ?: defaultProviderId)

    var name by remember(existingBot) { mutableStateOf(existingBot?.name ?: "") }
    var role by remember(existingBot) { mutableStateOf(existingBot?.role ?: "") }
    var systemPrompt by remember(existingBot) { mutableStateOf(existingBot?.systemPrompt ?: "") }
    var providerId by remember(existingBot) { mutableStateOf(initialPreset.id) }
    var baseUrl by remember(existingBot) { mutableStateOf(existingBot?.baseUrl ?: initialPreset.defaultBaseUrl) }
    var model by remember(existingBot) { mutableStateOf(existingBot?.model ?: initialPreset.defaultModel) }
    var autoApproveReadOnly by remember(existingBot) { mutableStateOf(existingBot?.autoApproveReadOnly ?: false) }

    val selectedPreset = ProviderPresets.byId(providerId)
    var availableModels by remember(providerId) { mutableStateOf(selectedPreset.suggestedModels) }

    LaunchedEffect(providerId, baseUrl) {
        if (baseUrl.isNotBlank()) {
            availableModels = onFetchModels(providerId, baseUrl)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existingBot == null) "New Bot" else "Edit Bot", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Bot")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (existingBot == null) {
                Text("Role Templates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BotTemplates.ALL.forEach { tpl ->
                        FilterChip(
                            selected = name == tpl.name,
                            onClick = {
                                name = tpl.name
                                role = tpl.role
                                systemPrompt = tpl.systemPrompt
                            },
                            label = { Text(tpl.name) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Bot Name") }
            )
            OutlinedTextField(
                value = role,
                onValueChange = { role = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Short Role (e.g. Sales Outreach)") }
            )
            OutlinedTextField(
                value = systemPrompt,
                onValueChange = { systemPrompt = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                label = { Text("System Instructions") }
            )

            Text("Provider Preset", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProviderPresets.ALL.forEach { preset ->
                    FilterChip(
                        selected = providerId == preset.id,
                        onClick = {
                            providerId = preset.id
                            baseUrl = preset.defaultBaseUrl
                            model = preset.defaultModel
                        },
                        label = { Text(preset.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("API Base URL") }
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Model ID") }
            )

            if (availableModels.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableModels.forEach { suggested ->
                        FilterChip(
                            selected = model == suggested,
                            onClick = { model = suggested },
                            label = { Text(suggested) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-approve read-only web lookups", fontWeight = FontWeight.Medium)
                    Text(
                        "Skip Approval Cards when this bot fetches a public URL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoApproveReadOnly, onCheckedChange = { autoApproveReadOnly = it })
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                enabled = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onSave(
                        BotEntity(
                            id = existingBot?.id ?: 0L,
                            name = name.trim(),
                            role = role.trim().ifBlank { "AI Teammate" },
                            systemPrompt = systemPrompt.trim().ifBlank { "You are a helpful AI assistant." },
                            providerId = providerId,
                            baseUrl = baseUrl.trim(),
                            model = model.trim(),
                            autoApproveReadOnly = autoApproveReadOnly,
                            isSetupPending = false
                        )
                    )
                }
            ) {
                Text("Save Bot")
            }
        }
    }
}
