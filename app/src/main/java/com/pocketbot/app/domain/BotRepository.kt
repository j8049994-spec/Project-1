package com.pocketbot.app.domain

import android.content.Context
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.pocketbot.app.data.local.AppDatabase
import com.pocketbot.app.data.local.AuditLogEntity
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.BotPageEntity
import com.pocketbot.app.data.local.BotToolEntity
import com.pocketbot.app.data.local.GroupMessageEntity
import com.pocketbot.app.data.local.GroupThreadEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
import com.pocketbot.app.data.remote.BotCompletionResult
import com.pocketbot.app.data.remote.OpenAiCompatibleClient
import com.pocketbot.app.data.security.ApiKeyStore
import com.pocketbot.app.worker.RoutineWorker
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow

data class ParallelBotResponse(
    val bot: BotEntity,
    val responseText: String
)

class BotRepository(private val context: Context) {
    private val db = AppDatabase.getInstance(context)
    private val keyStore = ApiKeyStore(context)
    private val client = OpenAiCompatibleClient()

    fun observeBots(): Flow<List<BotEntity>> = db.botDao().observeAll()
    fun observeBot(botId: Long): Flow<BotEntity?> = db.botDao().observeById(botId)
    fun observeMessages(botId: Long): Flow<List<MessageEntity>> = db.messageDao().observeForBot(botId)
    fun observeMemories(botId: Long): Flow<List<MemoryFactEntity>> = db.memoryDao().observeForBot(botId)
    fun observeRoutines(botId: Long): Flow<List<RoutineEntity>> = db.routineDao().observeForBot(botId)
    fun observePages(botId: Long): Flow<List<BotPageEntity>> = db.botPageDao().observeForBot(botId)
    fun observeTools(botId: Long): Flow<List<BotToolEntity>> = db.botToolDao().observeForBot(botId)
    fun observeAuditLogs(botId: Long): Flow<List<AuditLogEntity>> = db.auditLogDao().observeForBot(botId)

    fun observeGroupThreads(): Flow<List<GroupThreadEntity>> = db.groupChatDao().observeThreads()
    fun observeGroupThread(threadId: Long): Flow<GroupThreadEntity?> = db.groupChatDao().observeThread(threadId)
    fun observeGroupMessages(threadId: Long): Flow<List<GroupMessageEntity>> = db.groupChatDao().observeMessages(threadId)

    fun getApiKey(providerId: String): String = keyStore.getKey(providerId)
    fun saveApiKey(providerId: String, key: String) = keyStore.saveKey(providerId, key)
    fun hasApiKey(providerId: String): Boolean = keyStore.hasKey(providerId)

    suspend fun testProviderConnection(
        providerId: String,
        baseUrl: String,
        apiKey: String,
        model: String
    ): Pair<Boolean, String> = client.testConnection(providerId, baseUrl, apiKey, model)

    suspend fun fetchModelsForProvider(
        providerId: String,
        baseUrl: String,
        apiKey: String
    ): List<String> = client.fetchAvailableModels(providerId, baseUrl, apiKey)

    suspend fun applyProviderToAllBots(preset: ProviderPreset) {
        val all = db.botDao().getAll()
        all.forEach { bot ->
            db.botDao().update(
                bot.copy(
                    providerId = preset.id,
                    baseUrl = preset.defaultBaseUrl,
                    model = preset.defaultModel,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun completeOnboardingWithProvider(preset: ProviderPreset, apiKey: String) {
        if (apiKey.isNotBlank()) {
            keyStore.saveKey(preset.id, apiKey)
        }
        AppDatabase.seedStarterBotsForProvider(db, preset)
    }

    suspend fun createConversationalBot(fallbackProviderId: String): Long {
        val existingBots = db.botDao().getAll()
        val activePresetId = existingBots.firstOrNull()?.providerId
            ?: ProviderPresets.ALL.firstOrNull { keyStore.hasKey(it.id) }?.id
            ?: fallbackProviderId
        val preset = ProviderPresets.byId(activePresetId)

        val newBotId = db.botDao().insert(
            BotEntity(
                name = "New Teammate",
                role = "Setting up in chat...",
                systemPrompt = "You are a helpful AI teammate.",
                providerId = preset.id,
                baseUrl = existingBots.firstOrNull()?.baseUrl ?: preset.defaultBaseUrl,
                model = existingBots.firstOrNull()?.model ?: preset.defaultModel,
                isSetupPending = true
            )
        )

        db.messageDao().insert(
            MessageEntity(
                botId = newBotId,
                role = "assistant",
                content = "Hey! I'm your new teammate. What should we call me, and what job do you want me to handle for you? (For example: daily research briefs, outreach drafts, tracking expenses, or watching a webpage.)"
            )
        )
        logAudit(newBotId, "bot_created", "Started conversational bot setup")
        return newBotId
    }

    suspend fun saveBot(bot: BotEntity): Long {
        val now = System.currentTimeMillis()
        return if (bot.id == 0L) {
            db.botDao().insert(bot.copy(createdAt = now, updatedAt = now))
        } else {
            db.botDao().update(bot.copy(updatedAt = now))
            bot.id
        }
    }

    suspend fun deleteBot(bot: BotEntity) = db.botDao().delete(bot)
    suspend fun clearChat(botId: Long) = db.messageDao().clearForBot(botId)

    suspend fun addMemory(botId: Long, fact: String) {
        if (fact.isNotBlank()) {
            db.memoryDao().insert(MemoryFactEntity(botId = botId, fact = fact.trim()))
            logAudit(botId, "memory_saved", fact.trim())
        }
    }

    suspend fun deleteMemory(fact: MemoryFactEntity) = db.memoryDao().delete(fact)

    suspend fun saveTool(tool: BotToolEntity) {
        db.botToolDao().insert(tool)
        logAudit(tool.botId, "tool_added", "${tool.name} (${tool.method})")
    }

    suspend fun deleteTool(tool: BotToolEntity) = db.botToolDao().delete(tool)

    suspend fun saveRoutine(routine: RoutineEntity): Long {
        val id = db.routineDao().insert(routine)
        val saved = routine.copy(id = if (routine.id == 0L) id else routine.id)
        RoutineWorker.schedule(context, saved)
        logAudit(routine.botId, "routine_scheduled", "${routine.title} (every ${routine.intervalHours}h)")
        return saved.id
    }

    suspend fun toggleRoutine(routine: RoutineEntity, enabled: Boolean) {
        val updated = routine.copy(enabled = enabled)
        db.routineDao().update(updated)
        RoutineWorker.schedule(context, updated)
    }

    suspend fun runRoutineNow(routine: RoutineEntity) {
        logAudit(routine.botId, "routine_run", "Triggered '${routine.title}' manually")
        val request = OneTimeWorkRequestBuilder<RoutineWorker>()
            .setInputData(workDataOf(RoutineWorker.KEY_ROUTINE_ID to routine.id))
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    suspend fun deleteRoutine(routine: RoutineEntity) {
        RoutineWorker.cancel(context, routine.id)
        db.routineDao().delete(routine)
    }

    suspend fun getPage(pageId: Long): BotPageEntity? = db.botPageDao().getById(pageId)
    suspend fun deletePage(page: BotPageEntity) = db.botPageDao().delete(page)

    suspend fun sendBrowserContextToBot(botId: Long, url: String, pageText: String) {
        val bot = db.botDao().getById(botId) ?: return
        db.messageDao().insert(
            MessageEntity(
                botId = botId,
                role = "tool",
                content = "Browser snapshot from $url:\n${pageText.take(3000)}"
            )
        )
        logAudit(botId, "browser_handoff", "Read page snapshot from $url")
        runStreamingCompletionForBot(bot, depth = 0) {}
    }

    suspend fun sendMessage(botId: Long, userText: String, onStreamingText: (String) -> Unit) {
        val bot = db.botDao().getById(botId) ?: return
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return

        db.messageDao().insert(MessageEntity(botId = botId, role = "user", content = trimmed))
        db.botDao().update(bot.copy(updatedAt = System.currentTimeMillis()))
        runStreamingCompletionForBot(bot, depth = 0, onStreamingText = onStreamingText)
    }

    suspend fun resolveApproval(message: MessageEntity, approved: Boolean, onStreamingText: (String) -> Unit) {
        val bot = db.botDao().getById(message.botId) ?: return
        val newStatus = if (approved) "approved" else "denied"
        db.messageDao().update(message.copy(approvalStatus = newStatus))

        if (!approved) {
            logAudit(bot.id, "approval_denied", message.content)
            db.messageDao().insert(
                MessageEntity(botId = bot.id, role = "system_info", content = "Action denied by user.")
            )
            return
        }

        logAudit(bot.id, "approval_granted", message.content)
        val payload = message.pendingActionPayload.orEmpty()
        when (message.pendingActionType) {
            "webhook_call" -> {
                val parts = payload.split("|||", limit = 2)
                val toolName = parts.getOrNull(0).orEmpty()
                val toolBody = parts.getOrNull(1).orEmpty()
                val tool = db.botToolDao().getForBot(bot.id)
                    .firstOrNull { it.name.equals(toolName, ignoreCase = true) }
                if (tool != null) {
                    val result = client.executeWebhookTool(tool, toolBody)
                    db.messageDao().insert(MessageEntity(botId = bot.id, role = "tool", content = result))
                    runStreamingCompletionForBot(bot, depth = 0, onStreamingText = onStreamingText)
                }
            }
            else -> if (payload.isNotBlank()) {
                val preview = client.fetchUrlPreview(payload)
                db.messageDao().insert(MessageEntity(botId = bot.id, role = "tool", content = preview))
                runStreamingCompletionForBot(bot, depth = 0, onStreamingText = onStreamingText)
            }
        }
    }

    private suspend fun runStreamingCompletionForBot(
        bot: BotEntity,
        depth: Int,
        onStreamingText: (String) -> Unit
    ) {
        if (depth > 2) return
        val freshBot = db.botDao().getById(bot.id) ?: bot
        val apiKey = keyStore.getKey(freshBot.providerId)
        val memories = db.memoryDao().getForBot(freshBot.id)
        val history = db.messageDao().getForBot(freshBot.id)
        val tools = db.botToolDao().getForBot(freshBot.id)
        val peers = db.botDao().getAll().filter { it.id != freshBot.id }.map { it.name }

        val result = client.streamComplete(
            bot = freshBot,
            rawApiKey = apiKey,
            memories = memories,
            history = history,
            tools = tools,
            peerBotNames = peers,
            onDelta = onStreamingText
        )
        onStreamingText("")
        handleCompletionResult(freshBot, result, tools, depth, onStreamingText)
    }

    private suspend fun handleCompletionResult(
        bot: BotEntity,
        result: BotCompletionResult,
        tools: List<BotToolEntity>,
        depth: Int,
        onStreamingText: (String) -> Unit
    ) {
        if (result.errorMessage != null) {
            db.messageDao().insert(MessageEntity(botId = bot.id, role = "system_info", content = result.errorMessage))
            return
        }

        result.botConfig?.let { cfg ->
            val updated = bot.copy(
                name = cfg.name,
                role = cfg.role,
                systemPrompt = cfg.systemPrompt,
                isSetupPending = false,
                updatedAt = System.currentTimeMillis()
            )
            db.botDao().update(updated)
            logAudit(bot.id, "bot_configured", "Configured as ${cfg.name} (${cfg.role})")
            db.messageDao().insert(
                MessageEntity(
                    botId = bot.id,
                    role = "system_info",
                    content = "Configured teammate: ${cfg.name} • ${cfg.role}"
                )
            )
        }

        result.extractedMemories.forEach { fact ->
            db.memoryDao().insert(MemoryFactEntity(botId = bot.id, fact = fact))
            logAudit(bot.id, "memory_saved", fact)
        }

        result.createdRoutines.forEach { r ->
            val id = db.routineDao().insert(
                RoutineEntity(
                    botId = bot.id,
                    title = r.title,
                    prompt = r.prompt,
                    intervalHours = r.intervalHours,
                    enabled = true
                )
            )
            RoutineWorker.schedule(
                context,
                RoutineEntity(id = id, botId = bot.id, title = r.title, prompt = r.prompt, intervalHours = r.intervalHours, enabled = true)
            )
            logAudit(bot.id, "routine_scheduled", "${r.title} (every ${r.intervalHours}h)")
            db.messageDao().insert(
                MessageEntity(
                    botId = bot.id,
                    role = "system_info",
                    content = "Scheduled routine: ${r.title} (every ${r.intervalHours}h)"
                )
            )
        }

        result.savedPages.forEach { page ->
            db.botPageDao().insert(
                BotPageEntity(botId = bot.id, title = page.title, content = page.content, isHtml = page.isHtml)
            )
            logAudit(bot.id, "page_created", page.title)
        }

        db.messageDao().insert(MessageEntity(botId = bot.id, role = "assistant", content = result.replyText))

        result.delegation?.let { del ->
            val peer = db.botDao().getAll().firstOrNull {
                it.id != bot.id && it.name.equals(del.targetBotName, ignoreCase = true)
            }
            if (peer != null) {
                logAudit(bot.id, "delegated", "Delegated to ${peer.name}: ${del.task}")
                db.messageDao().insert(
                    MessageEntity(
                        botId = bot.id,
                        role = "system_info",
                        content = "Delegated subtask to ${peer.name}: ${del.task}"
                    )
                )
                val peerKey = keyStore.getKey(peer.providerId)
                val peerMem = db.memoryDao().getForBot(peer.id)
                val peerRes = client.complete(
                    bot = peer,
                    rawApiKey = peerKey,
                    memories = peerMem,
                    history = listOf(MessageEntity(botId = peer.id, role = "user", content = del.task))
                )
                db.messageDao().insert(
                    MessageEntity(
                        botId = bot.id,
                        role = "tool",
                        content = "[Response from ${peer.name}]:\n${peerRes.errorMessage ?: peerRes.replyText}"
                    )
                )
                runStreamingCompletionForBot(bot, depth + 1, onStreamingText)
                return
            }
        }

        val pendingTool = result.pendingToolCall
        if (pendingTool != null) {
            val matched = tools.firstOrNull { it.name.equals(pendingTool.toolName, ignoreCase = true) }
            if (matched != null) {
                if (!matched.requiresApproval) {
                    val toolResult = client.executeWebhookTool(matched, pendingTool.payload)
                    logAudit(bot.id, "tool_run", "${matched.name} auto-executed")
                    db.messageDao().insert(MessageEntity(botId = bot.id, role = "tool", content = toolResult))
                    runStreamingCompletionForBot(bot, depth + 1, onStreamingText)
                    return
                } else {
                    db.messageDao().insert(
                        MessageEntity(
                            botId = bot.id,
                            role = "approval",
                            content = "Allow ${bot.name} to run '${matched.name}' (${matched.method} ${matched.url})?",
                            approvalStatus = "pending",
                            pendingActionType = "webhook_call",
                            pendingActionPayload = "${matched.name}|||${pendingTool.payload}"
                        )
                    )
                }
            }
        }

        val urlToFetch = result.pendingHttpUrl ?: result.openBrowserUrl
        if (!urlToFetch.isNullOrBlank()) {
            if (bot.autoApproveReadOnly && result.pendingHttpUrl != null) {
                val preview = client.fetchUrlPreview(urlToFetch)
                logAudit(bot.id, "http_get", "Auto-fetched $urlToFetch")
                db.messageDao().insert(MessageEntity(botId = bot.id, role = "tool", content = preview))
                runStreamingCompletionForBot(bot, depth + 1, onStreamingText)
            } else {
                db.messageDao().insert(
                    MessageEntity(
                        botId = bot.id,
                        role = "approval",
                        content = "Allow ${bot.name} to access $urlToFetch?",
                        approvalStatus = "pending",
                        pendingActionType = if (result.openBrowserUrl != null) "open_url" else "http_get",
                        pendingActionPayload = urlToFetch
                    )
                )
            }
        }
    }

    private suspend fun logAudit(botId: Long, actionType: String, summary: String) {
        db.auditLogDao().insert(
            AuditLogEntity(botId = botId, actionType = actionType, summary = summary)
        )
    }

    suspend fun runParallelScenario(botIds: List<Long>, prompt: String): List<ParallelBotResponse> = coroutineScope {
        val allBots = db.botDao().getAll().filter { it.id in botIds }
        allBots.map { bot ->
            async {
                val apiKey = keyStore.getKey(bot.providerId)
                val memories = db.memoryDao().getForBot(bot.id)
                val res = client.complete(
                    bot = bot,
                    rawApiKey = apiKey,
                    memories = memories,
                    history = listOf(MessageEntity(botId = bot.id, role = "user", content = prompt))
                )
                ParallelBotResponse(bot, res.errorMessage ?: res.replyText)
            }
        }.awaitAll()
    }

    suspend fun sendGroupMessage(threadId: Long, userText: String) {
        val thread = db.groupChatDao().getThread(threadId) ?: return
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return

        db.groupChatDao().insertMessage(
            GroupMessageEntity(threadId = threadId, senderName = "You", senderBotId = null, content = trimmed)
        )
        db.groupChatDao().updateThread(thread.copy(updatedAt = System.currentTimeMillis()))

        val allBots = db.botDao().getAll()
        val memberIds = thread.botIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
        val roomBots = allBots.filter { it.id in memberIds }

        val mentioned = roomBots.filter { bot -> trimmed.contains("@${bot.name}", ignoreCase = true) }
        val responders = mentioned.ifEmpty { roomBots }

        for (bot in responders) {
            val apiKey = keyStore.getKey(bot.providerId)
            val memories = db.memoryDao().getForBot(bot.id)
            val groupMessages = db.groupChatDao().getMessages(threadId)
            val mappedHistory = groupMessages.map { gm ->
                MessageEntity(
                    botId = bot.id,
                    role = if (gm.senderBotId == bot.id) "assistant" else "user",
                    content = if (gm.senderBotId == null) gm.content else "[${gm.senderName}]: ${gm.content}"
                )
            }
            val result = client.complete(
                bot = bot,
                rawApiKey = apiKey,
                memories = memories,
                history = mappedHistory,
                extraSystemContext = "You are '${bot.name}' (${bot.role}) collaborating in a group room '${thread.title}' with other AI teammates. Be concise and build on what others said without repeating them."
            )
            val reply = result.errorMessage ?: result.replyText
            db.groupChatDao().insertMessage(
                GroupMessageEntity(threadId = threadId, senderName = bot.name, senderBotId = bot.id, content = reply)
            )
        }
    }
}
