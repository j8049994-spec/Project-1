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
