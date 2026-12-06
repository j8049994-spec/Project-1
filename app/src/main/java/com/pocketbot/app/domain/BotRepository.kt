package com.pocketbot.app.domain

import android.content.Context
import com.pocketbot.app.data.local.AppDatabase
import com.pocketbot.app.data.local.BotEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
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

    suspend fun deleteRoutine(routine: RoutineEntity) {
        RoutineWorker.cancel(context, routine.id)
        db.routineDao().delete(routine)
    }

    suspend fun sendMessage(botId: Long, userText: String) {
        val bot = db.botDao().getById(botId) ?: return
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return

        db.messageDao().insert(
            MessageEntity(botId = botId, role = "user", content = trimmed)
        )
        db.botDao().update(bot.copy(updatedAt = System.currentTimeMillis()))

        runCompletionForBot(bot)
    }

    suspend fun resolveApproval(message: MessageEntity, approved: Boolean) {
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
            runCompletionForBot(bot)
        }
    }

    private suspend fun runCompletionForBot(bot: BotEntity) {
        val apiKey = keyStore.getKey(bot.providerId)
        val memories = db.memoryDao().getForBot(bot.id)
        val history = db.messageDao().getForBot(bot.id)

        val result = client.complete(bot, apiKey, memories, history)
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

        db.messageDao().insert(
            MessageEntity(
                botId = bot.id,
                role = "assistant",
                content = result.replyText
            )
        )

        if (!result.pendingHttpUrl.isNullOrBlank()) {
            db.messageDao().insert(
                MessageEntity(
                    botId = bot.id,
                    role = "approval",
                    content = "Allow ${bot.name} to fetch ${result.pendingHttpUrl}?",
                    approvalStatus = "pending",
                    pendingActionType = "http_get",
                    pendingActionPayload = result.pendingHttpUrl
                )
            )
        }
    }
}
