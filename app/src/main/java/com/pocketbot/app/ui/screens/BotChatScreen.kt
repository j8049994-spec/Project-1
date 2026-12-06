package com.pocketbot.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketbot.app.data.local.AuditLogEntity
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.BotPageEntity
import com.pocketbot.app.data.local.BotToolEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotChatScreen(
    bot: BotEntity?,
    messages: List<MessageEntity>,
    memories: List<MemoryFactEntity>,
    routines: List<RoutineEntity>,
    pages: List<BotPageEntity>,
    tools: List<BotToolEntity>,
    auditLogs: List<AuditLogEntity>,
    isSending: Boolean,
    streamingText: String,
    onBack: () -> Unit,
    onEditBot: () -> Unit,
    onClearChat: () -> Unit,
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
    onDeletePage: (BotPageEntity) -> Unit,
    onSaveTool: (BotToolEntity) -> Unit,
    onDeleteTool: (BotToolEntity) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var inputText by remember { mutableStateOf("") }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showRoutinesSheet by remember { mutableStateOf(false) }
    var showPagesSheet by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var showAuditSheet by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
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
                        Text(
                            text = bot?.name ?: "Bot",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (bot != null) {
                            Text(
                                text = if (bot.isSetupPending) "Setup mode • tell me what to do" else bot.model,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Bot tools & settings")
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text("Bot Browser & Teach-a-Task") },
                                leadingIcon = { Icon(Icons.Default.Language, contentDescription = null) },
                                onClick = { showOverflow = false; onOpenBrowser("https://duckduckgo.com") }
                            )
                            DropdownMenuItem(
                                text = { Text("Memory (${memories.size})") },
                                leadingIcon = { Icon(Icons.Default.Psychology, contentDescription = null) },
                                onClick = { showOverflow = false; showMemorySheet = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Routines (${routines.size})") },
                                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                                onClick = { showOverflow = false; showRoutinesSheet = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Pages & Dashboards (${pages.size})") },
                                leadingIcon = { Icon(Icons.Default.Article, contentDescription = null) },
                                onClick = { showOverflow = false; showPagesSheet = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Webhooks & Tools (${tools.size})") },
                                leadingIcon = { Icon(Icons.Default.Build, contentDescription = null) },
                                onClick = { showOverflow = false; showToolsSheet = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Activity & Audit Log") },
                                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                onClick = { showOverflow = false; showAuditSheet = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Bot & Model") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = { showOverflow = false; onEditBot() }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear Chat") },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                onClick = { showOverflow = false; onClearChat() }
                            )
                        }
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
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (bot?.isSetupPending == true) {
                            AssistChip(
                                onClick = { onSendMessage("Call yourself Research Pro. Send me a daily brief on AI & tech news.") },
                                label = { Text("Daily research brief") }
                            )
                            AssistChip(
                                onClick = { onSendMessage("Call yourself Outreach Assistant. Help me draft personalized outreach emails and remember my tone.") },
                                label = { Text("Outreach drafts") }
                            )
                            AssistChip(
                                onClick = { onSendMessage("Call yourself Ops Tracker. Help me organize daily priorities and save summaries as Pages.") },
                                label = { Text("Ops & priorities") }
                            )
                        } else {
                            AssistChip(
                                onClick = { onOpenBrowser("https://duckduckgo.com") },
                                leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Browser") }
                            )
                            AssistChip(
                                onClick = { showMemorySheet = true },
                                leadingIcon = { Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Memory") }
                            )
                            AssistChip(
                                onClick = { showRoutinesSheet = true },
                                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Routines") }
                            )
                            AssistChip(
                                onClick = { inputText = "Turn this into a daily scheduled routine." },
                                label = { Text("Make Routine") }
                            )
                            AssistChip(
                                onClick = { inputText = "Save your last answer as a clean HTML Page." },
                                label = { Text("Save as Page") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                            shape = MaterialTheme.shapes.extraLarge,
                            placeholder = {
                                Text(
                                    "Message ${bot?.name ?: "bot"}...",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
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
                    "Start chatting with ${bot?.name ?: "your bot"}.",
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
                        else -> ChatBubble(
                            isUser = msg.role == "user",
                            content = msg.content,
                            onCopy = { clipboard.setText(AnnotatedString(msg.content)) },
                            onShare = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg.content)
                                }
                                context.startActivity(Intent.createChooser(share, "Share message"))
                            }
                        )
                    }
                }
                if (streamingText.isNotBlank()) {
                    item(key = "streaming") {
                        ChatBubble(isUser = false, content = streamingText, onCopy = {}, onShare = {})
                    }
                }
            }
        }
    }

    if (showMemorySheet && bot != null) {
        ModalBottomSheet(onDismissRequest = { showMemorySheet = false }) {
            MemorySheetContent(memories = memories, onAdd = onAddMemory, onDelete = onDeleteMemory)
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
                onOpen = { pageId -> showPagesSheet = false; onOpenPage(pageId) },
                onDelete = onDeletePage
            )
        }
    }

    if (showToolsSheet && bot != null) {
        ModalBottomSheet(onDismissRequest = { showToolsSheet = false }) {
            ToolsSheetContent(
                botId = bot.id,
                tools = tools,
                onSave = onSaveTool,
                onDelete = onDeleteTool
            )
        }
    }

    if (showAuditSheet && bot != null) {
        ModalBottomSheet(onDismissRequest = { showAuditSheet = false }) {
            AuditLogSheetContent(logs = auditLogs)
        }
    }
}

@Composable
private fun ChatBubble(
    isUser: Boolean,
    content: String,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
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
        if (!isUser) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onCopy, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onShare, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Share, contentDescription = "Share", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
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

@Composable
private fun ToolsSheetContent(
    botId: Long,
    tools: List<BotToolEntity>,
    onSave: (BotToolEntity) -> Unit,
    onDelete: (BotToolEntity) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("POST") }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Webhooks & Custom Tools", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Connect Zapier, n8n, Make, or any REST API endpoint for this bot.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Tool name (e.g. post_to_slack)") })
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("What does it do?") })
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Webhook / API URL") })
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = method == "POST", onClick = { method = "POST" }, label = { Text("POST") })
            FilterChip(selected = method == "GET", onClick = { method = "GET" }, label = { Text("GET") })
            Spacer(modifier = Modifier.weight(1f))
            Button(
                enabled = name.isNotBlank() && url.isNotBlank(),
                onClick = {
                    onSave(
                        BotToolEntity(
                            botId = botId,
                            name = name.trim(),
                            description = description.trim().ifBlank { "Custom webhook" },
                            method = method,
                            url = url.trim(),
                            requiresApproval = true
                        )
                    )
                    name = ""
                    description = ""
                    url = ""
                }
            ) { Text("Add Tool") }
        }
        Spacer(modifier = Modifier.height(12.dp))
        tools.forEach { tool ->
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${tool.name} (${tool.method})", fontWeight = FontWeight.SemiBold)
                        Text(tool.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(tool) }) { Icon(Icons.Default.Delete, contentDescription = "Delete tool") }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AuditLogSheetContent(logs: List<AuditLogEntity>) {
    val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Activity & Audit Log", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Every action, memory, routine, and delegation this bot performed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(12.dp))
        if (logs.isEmpty()) {
            Text("No activity recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            logs.take(30).forEach { log ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.actionType.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(fmt.format(Date(log.timestamp)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
