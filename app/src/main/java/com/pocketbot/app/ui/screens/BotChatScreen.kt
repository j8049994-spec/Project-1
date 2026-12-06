package com.pocketbot.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.BotPageEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotChatScreen(
    bot: BotEntity?,
    messages: List<MessageEntity>,
    memories: List<MemoryFactEntity>,
    routines: List<RoutineEntity>,
    pages: List<BotPageEntity>,
    isSending: Boolean,
    streamingText: String,
    onBack: () -> Unit,
    onEditBot: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenPage: (Long) -> Unit,
    onSendMessage: (String) -> Unit,
    onResolveApproval: (MessageEntity, Boolean) -> Unit,
    onAddMemory: (String) -> Unit,
    onDeleteMemory: (MemoryFactEntity) -> Unit,
    onSaveRoutine: (RoutineEntity) -> Unit,
    onToggleRoutine: (RoutineEntity, Boolean) -> Unit,
    onRunRoutineNow: (RoutineEntity) -> Unit,
    onDeleteRoutine: (RoutineEntity) -> Unit,
    onDeletePage: (BotPageEntity) -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showRoutinesSheet by remember { mutableStateOf(false) }
    var showPagesSheet by remember { mutableStateOf(false) }
    var voiceReplyEnabled by remember { mutableStateOf(false) }
    var lastSpokenId by remember { mutableStateOf(-1L) }
    val listState = rememberLazyListState()

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
            }
        }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
        }
    }

    LaunchedEffect(messages.size, voiceReplyEnabled) {
        val last = messages.lastOrNull()
        if (voiceReplyEnabled && last != null && last.role == "assistant" && last.id != lastSpokenId) {
            lastSpokenId = last.id
            tts?.speak(last.content.take(1500), TextToSpeech.QUEUE_FLUSH, null, "msg_${last.id}")
        }
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(bot?.name ?: "Bot", fontWeight = FontWeight.SemiBold)
                        if (bot != null) {
                            Text(
                                bot.model,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        voiceReplyEnabled = !voiceReplyEnabled
                        if (!voiceReplyEnabled) tts?.stop()
                    }) {
                        Icon(
                            if (voiceReplyEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = "Voice replies"
                        )
                    }
                    IconButton(onClick = { onOpenBrowser("https://duckduckgo.com") }) {
                        Icon(Icons.Default.Language, contentDescription = "Bot Browser")
                    }
                    IconButton(onClick = { showPagesSheet = true }) {
                        Icon(Icons.Default.Article, contentDescription = "Pages")
                    }
                    IconButton(onClick = { showMemorySheet = true }) {
                        Icon(Icons.Default.Psychology, contentDescription = "Memory")
                    }
                    IconButton(onClick = { showRoutinesSheet = true }) {
                        Icon(Icons.Default.Schedule, contentDescription = "Routines")
                    }
                    IconButton(onClick = onEditBot) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Bot")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column {
                    if (isSending) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                            }
                            runCatching { voiceLauncher.launch(intent) }
                        }) {
                            Icon(Icons.Default.Mic, contentDescription = "Voice input")
                        }
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Message ${bot?.name ?: "bot"}...") },
                            maxLines = 4
                        )
                        IconButton(
                            enabled = inputText.isNotBlank() && !isSending,
                            onClick = {
                                val text = inputText
                                inputText = ""
                                onSendMessage(text)
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (messages.isEmpty() && streamingText.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Start chatting with ${bot?.name ?: "your bot"}.\nUse the Browser icon for Login Handoff & Teach-a-Task, or the Clock icon for Routines.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    when (msg.role) {
                        "approval" -> ApprovalCard(
                            message = msg,
                            onApprove = {
                                if (msg.pendingActionType == "open_url" && !msg.pendingActionPayload.isNullOrBlank()) {
                                    onResolveApproval(msg, true)
                                    onOpenBrowser(msg.pendingActionPayload)
                                } else {
                                    onResolveApproval(msg, true)
                                }
                            },
                            onDeny = { onResolveApproval(msg, false) }
                        )
                        "system_info" -> SystemInfoBubble(msg.content)
                        "tool" -> SystemInfoBubble("Tool Result:\n${msg.content.take(400)}")
                        else -> ChatBubble(isUser = msg.role == "user", content = msg.content)
                    }
                }
                if (streamingText.isNotBlank()) {
                    item(key = "streaming") {
                        ChatBubble(isUser = false, content = streamingText)
                    }
                }
            }
        }
    }

    if (showMemorySheet && bot != null) {
        ModalBottomSheet(onDismissRequest = { showMemorySheet = false }) {
            MemorySheetContent(
                memories = memories,
                onAdd = onAddMemory,
                onDelete = onDeleteMemory
            )
        }
    }

    if (showRoutinesSheet && bot != null) {
        ModalBottomSheet(onDismissRequest = { showRoutinesSheet = false }) {
            RoutinesSheetContent(
                botId = bot.id,
                routines = routines,
                onSave = onSaveRoutine,
                onToggle = onToggleRoutine,
                onRunNow = onRunRoutineNow,
                onDelete = onDeleteRoutine
            )
        }
    }

    if (showPagesSheet && bot != null) {
        ModalBottomSheet(onDismissRequest = { showPagesSheet = false }) {
            PagesSheetContent(
                pages = pages,
                onOpen = { pageId ->
                    showPagesSheet = false
                    onOpenPage(pageId)
                },
                onDelete = onDeletePage
            )
        }
    }
}

@Composable
private fun ChatBubble(isUser: Boolean, content: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = content,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SystemInfoBubble(text: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(10.dp)
        )
    }
}

@Composable
private fun ApprovalCard(
    message: MessageEntity,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("Approval Required", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(message.content, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(10.dp))
            when (message.approvalStatus) {
                "pending" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onApprove) {
                        Text(if (message.pendingActionType == "open_url") "Open Browser" else "Allow")
                    }
                    OutlinedButton(onClick = onDeny) { Text("Deny") }
                }
                "approved" -> Text("Approved", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                else -> Text("Denied", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun MemorySheetContent(
    memories: List<MemoryFactEntity>,
    onAdd: (String) -> Unit,
    onDelete: (MemoryFactEntity) -> Unit
) {
    var newFact by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Bot Memory", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Facts saved here are automatically included in this bot's context.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = newFact, onValueChange = { newFact = it }, modifier = Modifier.weight(1f), label = { Text("Add a memory fact") })
            IconButton(enabled = newFact.isNotBlank(), onClick = { onAdd(newFact); newFact = "" }) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = "Save memory")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        memories.forEach { fact ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("• ${fact.fact}", modifier = Modifier.weight(1f))
                IconButton(onClick = { onDelete(fact) }) { Icon(Icons.Default.Delete, contentDescription = "Delete memory") }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun RoutinesSheetContent(
    botId: Long,
    routines: List<RoutineEntity>,
    onSave: (RoutineEntity) -> Unit,
    onToggle: (RoutineEntity, Boolean) -> Unit,
    onRunNow: (RoutineEntity) -> Unit,
    onDelete: (RoutineEntity) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var hoursText by remember { mutableStateOf("24") }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Scheduled Routines", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Runs in the background on Android and notifies you when finished.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(value = title, onValueChange = { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Routine title") })
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Prompt to run") })
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = hoursText, onValueChange = { hoursText = it.filter { ch -> ch.isDigit() } }, modifier = Modifier.weight(1f), label = { Text("Every N hours") })
            Button(
                enabled = title.isNotBlank() && prompt.isNotBlank(),
                onClick = {
                    val hours = hoursText.toLongOrNull()?.coerceAtLeast(1L) ?: 24L
                    onSave(RoutineEntity(botId = botId, title = title.trim(), prompt = prompt.trim(), intervalHours = hours, enabled = true))
                    title = ""
                    prompt = ""
                }
            ) { Text("Add") }
        }
        Spacer(modifier = Modifier.height(14.dp))
        routines.forEach { routine ->
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(routine.title, fontWeight = FontWeight.SemiBold)
                        Text("Every ${routine.intervalHours}h • ${routine.prompt}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onRunNow(routine) }) { Icon(Icons.Default.PlayArrow, contentDescription = "Run now") }
                    Switch(checked = routine.enabled, onCheckedChange = { onToggle(routine, it) })
                    IconButton(onClick = { onDelete(routine) }) { Icon(Icons.Default.Delete, contentDescription = "Delete routine") }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PagesSheetContent(
    pages: List<BotPageEntity>,
    onOpen: (Long) -> Unit,
    onDelete: (BotPageEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Bot Pages & Dashboards", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Ask your bot to create a report or HTML dashboard as a Page.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(12.dp))
        if (pages.isEmpty()) {
            Text("No pages yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            pages.forEach { page ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { onOpen(page.id) }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(page.title, fontWeight = FontWeight.SemiBold)
                            Text(if (page.isHtml) "HTML Dashboard" else "Markdown Report", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(page) }) { Icon(Icons.Default.Delete, contentDescription = "Delete page") }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
