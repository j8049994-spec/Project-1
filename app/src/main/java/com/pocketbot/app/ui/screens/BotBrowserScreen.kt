package com.pocketbot.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pocketbot.app.data.local.RoutineEntity

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotBrowserScreen(
    botId: Long,
    initialUrl: String,
    onBack: () -> Unit,
    onSendSnapshotToBot: (String, String) -> Unit,
    onSaveTaughtRoutine: (RoutineEntity) -> Unit
) {
    var urlInput by remember { mutableStateOf(initialUrl.ifBlank { "https://duckduckgo.com" }) }
    var currentUrl by remember { mutableStateOf(urlInput) }
    var isRecordingTask by remember { mutableStateOf(false) }
    val recordedUrls = remember { mutableStateListOf<String>() }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var statusText by remember { mutableStateOf("You have control — sign in or browse, then Hand Back to Bot.") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bot Browser", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("URL") }
                )
                Button(onClick = {
                    val fixed = if (urlInput.startsWith("http")) urlInput else "https://$urlInput"
                    currentUrl = fixed
                    webViewRef?.loadUrl(fixed)
                }) {
                    Text("Go")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        webViewRef?.evaluateJavascript(
                            "(function(){return document.body ? document.body.innerText : '';})()"
                        ) { raw ->
                            val cleaned = raw
                                ?.removeSurrounding("\"")
                                ?.replace("\\n", "\n")
                                ?.replace("\\\"", "\"")
                                .orEmpty()
                            onSendSnapshotToBot(currentUrl, cleaned)
                            statusText = "Sent page snapshot to bot!"
                            onBack()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Send, contentDescription = null)
                    Spacer(modifier = Modifier.padding(2.dp))
                    Text("Hand Back to Bot")
                }

                Button(
                    colors = if (isRecordingTask) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    onClick = {
                        if (!isRecordingTask) {
                            recordedUrls.clear()
                            recordedUrls.add(currentUrl)
                            isRecordingTask = true
                            statusText = "Teaching mode ON: navigate pages, then tap Stop & Save."
                        } else {
                            isRecordingTask = false
                            val steps = recordedUrls.distinct().joinToString(" -> ")
                            onSaveTaughtRoutine(
                                RoutineEntity(
                                    botId = botId,
                                    title = "Taught Task (${recordedUrls.firstOrNull()?.take(28) ?: "Web"})",
                                    prompt = "Check and summarize updates from this taught workflow: $steps",
                                    targetUrl = recordedUrls.lastOrNull(),
                                    intervalHours = 24,
                                    enabled = true
                                )
                            )
                            statusText = "Saved taught workflow as a daily Routine!"
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        if (isRecordingTask) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.padding(2.dp))
                    Text(if (isRecordingTask) "Stop & Save" else "Teach a Task")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    CookieManager.getInstance().setAcceptCookie(true)
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    urlInput = url
                                    if (isRecordingTask) {
                                        recordedUrls.add(url)
                                    }
                                }
                            }
                        }
                        loadUrl(currentUrl)
                        webViewRef = this
                    }
                }
            )
        }
    }
}
