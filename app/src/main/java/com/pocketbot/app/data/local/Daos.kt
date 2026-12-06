package com.pocketbot.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BotDao {
    @Query("SELECT * FROM bots ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BotEntity>>

    @Query("SELECT * FROM bots")
    suspend fun getAll(): List<BotEntity>

    @Query("SELECT * FROM bots WHERE id = :botId")
    fun observeById(botId: Long): Flow<BotEntity?>

    @Query("SELECT * FROM bots WHERE id = :botId")
    suspend fun getById(botId: Long): BotEntity?

    @Query("SELECT COUNT(*) FROM bots")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bot: BotEntity): Long

    @Update
    suspend fun update(bot: BotEntity)

    @Delete
    suspend fun delete(bot: BotEntity)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE botId = :botId ORDER BY timestamp ASC, id ASC")
    fun observeForBot(botId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE botId = :botId ORDER BY timestamp ASC, id ASC")
    suspend fun getForBot(botId: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity): Long

    @Update
    suspend fun update(message: MessageEntity)

    @Query("DELETE FROM messages WHERE botId = :botId")
    suspend fun clearForBot(botId: Long)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories WHERE botId = :botId ORDER BY createdAt DESC")
    fun observeForBot(botId: Long): Flow<List<MemoryFactEntity>>

    @Query("SELECT * FROM memories WHERE botId = :botId ORDER BY createdAt DESC")
    suspend fun getForBot(botId: Long): List<MemoryFactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(fact: MemoryFactEntity): Long

    @Delete
    suspend fun delete(fact: MemoryFactEntity)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines WHERE botId = :botId ORDER BY id DESC")
    fun observeForBot(botId: Long): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines WHERE enabled = 1")
    suspend fun getAllEnabled(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE id = :routineId")
    suspend fun getById(routineId: Long): RoutineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(routine: RoutineEntity): Long

    @Update
    suspend fun update(routine: RoutineEntity)

    @Delete
    suspend fun delete(routine: RoutineEntity)
}

@Dao
interface BotPageDao {
    @Query("SELECT * FROM bot_pages WHERE botId = :botId ORDER BY createdAt DESC")
    fun observeForBot(botId: Long): Flow<List<BotPageEntity>>

    @Query("SELECT * FROM bot_pages WHERE id = :pageId")
    suspend fun getById(pageId: Long): BotPageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(page: BotPageEntity): Long

    @Delete
    suspend fun delete(page: BotPageEntity)
}

@Dao
interface BotToolDao {
    @Query("SELECT * FROM bot_tools WHERE botId = :botId ORDER BY id DESC")
    fun observeForBot(botId: Long): Flow<List<BotToolEntity>>

    @Query("SELECT * FROM bot_tools WHERE botId = :botId ORDER BY id DESC")
    suspend fun getForBot(botId: Long): List<BotToolEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tool: BotToolEntity): Long

    @Delete
    suspend fun delete(tool: BotToolEntity)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs WHERE botId = :botId ORDER BY timestamp DESC LIMIT 100")
    fun observeForBot(botId: Long): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AuditLogEntity): Long
}

@Dao
interface GroupChatDao {
    @Query("SELECT * FROM group_threads ORDER BY updatedAt DESC")
    fun observeThreads(): Flow<List<GroupThreadEntity>>

    @Query("SELECT * FROM group_threads WHERE id = :threadId")
    fun observeThread(threadId: Long): Flow<GroupThreadEntity?>

    @Query("SELECT * FROM group_threads WHERE id = :threadId")
    suspend fun getThread(threadId: Long): GroupThreadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThread(thread: GroupThreadEntity): Long

    @Update
    suspend fun updateThread(thread: GroupThreadEntity)

    @Delete
    suspend fun deleteThread(thread: GroupThreadEntity)

    @Query("SELECT * FROM group_messages WHERE threadId = :threadId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(threadId: Long): Flow<List<GroupMessageEntity>>

    @Query("SELECT * FROM group_messages WHERE threadId = :threadId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessages(threadId: Long): List<GroupMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(msg: GroupMessageEntity): Long
}
