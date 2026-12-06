package com.pocketbot.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

@Composable
fun OnboardingWizardScreen(
    onTestConnection: suspend (String, String, String, String) -> Pair<Boolean, String>,
    onComplete: (ProviderPreset, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedPreset by remember { mutableStateOf<ProviderPreset?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var customBaseUrl by remember { mutableStateOf("") }
    var customModel by remember { mutableStateOf("") }
    var isTesting by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val filteredProviders = remember(searchQuery) {
        if (searchQuery.isBlank()) ProviderPresets.ALL
        else ProviderPresets.ALL.filter {
            it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.tagline.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                "Welcome to PocketBot",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Pick your AI provider and paste your API key. Nothing is pre-filled—your keys stay encrypted on your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (selectedPreset == null) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Search providers (OpenAI, Claude, Gemini, xAI, Venice...)") },
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredProviders, key = { it.id }) { preset ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPreset = preset
                                    apiKey = ""
                                    customBaseUrl = preset.defaultBaseUrl
                                    customModel = preset.defaultModel
                                    testStatus = null
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(preset.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(preset.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { onComplete(ProviderPresets.OPENAI, "") },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Skip for now (add key later)")
                }
            } else {
                val preset = selectedPreset!!
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(preset.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { selectedPreset = null }) {
                            Text("Change")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (preset.id == ProviderPresets.CUSTOM.id || preset.id == ProviderPresets.OLLAMA.id) {
                    OutlinedTextField(
                        value = customBaseUrl,
                        onValueChange = { customBaseUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Base URL (e.g. https://api.example.com/v1)") },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customModel,
                        onValueChange = { customModel = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Default Model ID") },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        testStatus = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("API Key (${preset.keyHint})") },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (testStatus != null) {
                    val (ok, msg) = testStatus!!
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (ok) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        }
                        Text(
                            msg,
                            color = if (ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        enabled = !isTesting,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            isTesting = true
                            scope.launch {
                                testStatus = onTestConnection(preset.id, customBaseUrl, apiKey, customModel)
                                isTesting = false
                            }
                        }
                    ) {
                        if (isTesting) CircularProgressIndicator(modifier = Modifier.height(18.dp))
                        else Text("Test Key")
                    }

                    Button(
                        enabled = apiKey.isNotBlank() || preset.id == ProviderPresets.OLLAMA.id,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val finalPreset = preset.copy(
                                defaultBaseUrl = customBaseUrl.trim().ifBlank { preset.defaultBaseUrl },
                                defaultModel = customModel.trim().ifBlank { preset.defaultModel }
                            )
                            onComplete(finalPreset, apiKey)
                        }
                    ) {
                        Text("Save & Start")
                    }
                }
            }
        }
    }
}
