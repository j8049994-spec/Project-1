package com.pocketbot.app.domain

import android.content.Context
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.pocketbot.app.data.local.AppDatabase
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.BotPageEntity
import com.pocketbot.app.data.local.GroupMessageEntity
import com.pocketbot.app.data.local.GroupThreadEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
import com.pocketbot.app.data.remote.BotCompletionResult
import com.pocketbot.app.data.remote.OpenAiCompatibleClient
import com.pocketbot.app.data.security.ApiKeyStore
import com.pocketbot.app.worker.RoutineWorker
import kotlinx.coroutines.flow.Flow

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

    fun observeGroupThreads(): Flow<List<GroupThreadEntity>> = db.groupChatDao().observeThreads()
    fun observeGroupThread(threadId: Long): Flow<GroupThreadEntity?> = db.groupChatDao().observeThread(threadId)
    fun observeGroupMessages(threadId: Long): Flow<List<GroupMessageEntity>> = db.groupChatDao().observeMessages(threadId)

    fun getApiKey(providerId: String): String = keyStore.getKey(providerId)
    fun saveApiKey(providerId: String, key: String) = keyStore.saveKey(providerId, key)
    fun hasApiKey(providerId: String): Boolean = keyStore.hasKey(providerId)

    suspend fun saveBot(bot: BotEntity): Long {
        val now = System.currentTimeMillis()
        return if (bot.id == 0L) {
            db.botDao().insert(bot.copy(createdAt = now, updatedAt = now))
        } else {
            db.botDao().update(bot.copy(updatedAt = now))
            bot.id
        }
    }

    suspend fun deleteBot(bot: BotEntity) {
        db.botDao().delete(bot)
    }

    suspend fun clearChat(botId: Long) {
        db.messageDao().clearForBot(botId)
    }

    suspend fun addMemory(botId: Long, fact: String) {
        if (fact.isNotBlank()) {
            db.memoryDao().insert(MemoryFactEntity(botId = botId, fact = fact.trim()))
        }
    }

    suspend fun deleteMemory(fact: MemoryFactEntity) {
        db.memoryDao().delete(fact)
    }

    suspend fun saveRoutine(routine: RoutineEntity): Long {
        val id = db.routineDao().insert(routine)
        val saved = routine.copy(id = if (routine.id == 0L) id else routine.id)
        RoutineWorker.schedule(context, saved)
        return saved.id
    }

    suspend fun toggleRoutine(routine: RoutineEntity, enabled: Boolean) {
        val updated = routine.copy(enabled = enabled)
        db.routineDao().update(updated)
        RoutineWorker.schedule(context, updated)
    }

    suspend fun runRoutineNow(routine: RoutineEntity) {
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
        runStreamingCompletionForBot(bot) {}
    }

    suspend fun sendMessage(
        botId: Long,
        userText: String,
        onStreamingText: (String) -> Unit
    ) {
        val bot = db.botDao().getById(botId) ?: return
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return

        db.messageDao().insert(
            MessageEntity(botId = botId, role = "user", content = trimmed)
        )
        db.botDao().update(bot.copy(updatedAt = System.currentTimeMillis()))

        runStreamingCompletionForBot(bot, onStreamingText)
    }

    suspend fun resolveApproval(
        message: MessageEntity,
        approved: Boolean,
        onStreamingText: (String) -> Unit
    ) {
        val bot = db.botDao().getById(message.botId) ?: return
        val newStatus = if (approved) "approved" else "denied"
        db.messageDao().update(message.copy(approvalStatus = newStatus))

        if (!approved) {
            db.messageDao().insert(
                MessageEntity(
                    botId = bot.id,
                    role = "system_info",
                    content = "Action denied by user."
                )
            )
            return
        }

        val url = message.pendingActionPayload.orEmpty()
        if (url.isNotBlank()) {
            val preview = client.fetchUrlPreview(url)
            db.messageDao().insert(
                MessageEntity(
                    botId = bot.id,
                    role = "tool",
                    content = preview
                )
            )
            runStreamingCompletionForBot(bot, onStreamingText)
        }
    }

    private suspend fun runStreamingCompletionForBot(
        bot: BotEntity,
        onStreamingText: (String) -> Unit
    ) {
        val apiKey = keyStore.getKey(bot.providerId)
        val memories = db.memoryDao().getForBot(bot.id)
        val history = db.messageDao().getForBot(bot.id)

        val result = client.streamComplete(
            bot = bot,
            apiKey = apiKey,
            memories = memories,
            history = history,
            onDelta = onStreamingText
        )
        onStreamingText("")
        handleCompletionResult(bot, result)
    }

    private suspend fun handleCompletionResult(bot: BotEntity, result: BotCompletionResult) {
        if (result.errorMessage != null) {
            db.messageDao().insert(
                MessageEntity(
                    botId = bot.id,
                    role = "system_info",
                    content = result.errorMessage
                )
            )
            return
        }

        result.extractedMemories.forEach { fact ->
            db.memoryDao().insert(MemoryFactEntity(botId = bot.id, fact = fact))
        }

        result.savedPages.forEach { page ->
            db.botPageDao().insert(
                BotPageEntity(
                    botId = bot.id,
                    title = page.title,
                    content = page.content,
                    isHtml = page.isHtml
                )
            )
        }

        db.messageDao().insert(
            MessageEntity(
                botId = bot.id,
                role = "assistant",
                content = result.replyText
            )
        )

        val urlToFetch = result.pendingHttpUrl ?: result.openBrowserUrl
        if (!urlToFetch.isNullOrBlank()) {
            if (bot.autoApproveReadOnly && result.pendingHttpUrl != null) {
                val preview = client.fetchUrlPreview(urlToFetch)
                db.messageDao().insert(
                    MessageEntity(botId = bot.id, role = "tool", content = preview)
                )
                runStreamingCompletionForBot(bot) {}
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

    suspend fun createGroupThread(title: String, botIds: List<Long>): Long {
        val thread = GroupThreadEntity(
            title = title.trim().ifBlank { "Team Room" },
            botIdsCsv = botIds.joinToString(",")
        )
        return db.groupChatDao().insertThread(thread)
    }

    suspend fun sendGroupMessage(threadId: Long, userText: String) {
        val thread = db.groupChatDao().getThread(threadId) ?: return
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return

        db.groupChatDao().insertMessage(
            GroupMessageEntity(
                threadId = threadId,
                senderName = "You",
                senderBotId = null,
                content = trimmed
            )
        )
        db.groupChatDao().updateThread(thread.copy(updatedAt = System.currentTimeMillis()))

        val allBots = db.botDao().getAll()
        val memberIds = thread.botIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
        val roomBots = allBots.filter { it.id in memberIds }

        // If user @mentions specific bot(s), only those reply; otherwise all room bots collaborate sequentially
        val mentioned = roomBots.filter { bot ->
            trimmed.contains("@${bot.name}", ignoreCase = true)
        }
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
                apiKey = apiKey,
                memories = memories,
                history = mappedHistory,
                extraSystemContext = "You are '${bot.name}' (${bot.role}) collaborating in a group room '${thread.title}' with other AI teammates. Be concise and build on what others said without repeating them."
            )
            val reply = result.errorMessage ?: result.replyText
            db.groupChatDao().insertMessage(
                GroupMessageEntity(
                    threadId = threadId,
                    senderName = bot.name,
                    senderBotId = bot.id,
                    content = reply
                )
            )
        }
    }
}
