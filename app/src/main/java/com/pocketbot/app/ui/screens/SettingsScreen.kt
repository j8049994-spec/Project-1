package com.pocketbot.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.pocketbot.app.domain.ProviderPreset
import com.pocketbot.app.domain.ProviderPresets
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    planLabel: String,
    getApiKey: (String) -> String,
    onSaveApiKey: (String, String) -> Unit,
    onTestConnection: suspend (String, String, String, String) -> Pair<Boolean, String>,
    onApplyProviderToAllBots: (ProviderPreset) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(searchQuery) {
        if (searchQuery.isBlank()) ProviderPresets.ALL
        else ProviderPresets.ALL.filter {
            it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.tagline.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("API Keys & Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Plan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(planLabel, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Keys are encrypted on your device with Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Filter providers...") },
                    singleLine = true
                )
            }

            items(filtered, key = { it.id }) { preset ->
                val isExpanded = expandedId == preset.id
                var keyValue by remember(preset.id) { mutableStateOf(getApiKey(preset.id)) }
                var isTesting by remember(preset.id) { mutableStateOf(false) }
                var statusText by remember(preset.id) { mutableStateOf<Pair<Boolean, String>?>(null) }
                val hasKey = keyValue.isNotBlank()

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedId = if (isExpanded) null else preset.id },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(preset.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    if (hasKey && statusText?.first != false) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = "Key saved", tint = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                                Text(preset.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                        }

                        if (isExpanded) {
                            Spacer(modifier = Modifier.height(10.dp))
                            if (preset.defaultBaseUrl.isNotBlank()) {
                                Text("Endpoint: ${preset.defaultBaseUrl}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            OutlinedTextField(
                                value = keyValue,
                                onValueChange = {
                                    keyValue = it
                                    statusText = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                visualTransformation = PasswordVisualTransformation(),
                                label = { Text(preset.keyHint) },
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    enabled = !isTesting,
                                    onClick = {
                                        isTesting = true
                                        scope.launch {
                                            val res = onTestConnection(preset.id, preset.defaultBaseUrl, keyValue, preset.defaultModel)
                                            statusText = res
                                            if (res.first) {
                                                onSaveApiKey(preset.id, keyValue)
                                            }
                                            isTesting = false
                                        }
                                    }
                                ) {
                                    if (isTesting) CircularProgressIndicator(modifier = Modifier.height(16.dp))
                                    else Text("Test & Save")
                                }
                                Button(onClick = {
                                    onSaveApiKey(preset.id, keyValue)
                                    statusText = true to "Saved!"
                                }) {
                                    Text("Save")
                                }
                            }
                            if (hasKey) {
                                TextButton(onClick = {
                                    onSaveApiKey(preset.id, keyValue)
                                    onApplyProviderToAllBots(preset)
                                    statusText = true to "All bots switched to ${preset.displayName}!"
                                }) {
                                    Text("Use ${preset.displayName} for all my bots")
                                }
                            }
                            if (statusText != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    statusText!!.second,
                                    color = if (statusText!!.first) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
