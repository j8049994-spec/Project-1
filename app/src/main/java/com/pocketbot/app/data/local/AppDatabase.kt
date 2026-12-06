package com.pocketbot.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.pocketbot.app.domain.ProviderPresets

@Database(
    entities = [
        BotEntity::class,
        MessageEntity::class,
        MemoryFactEntity::class,
        RoutineEntity::class,
        BotPageEntity::class,
        GroupThreadEntity::class,
        GroupMessageEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun botDao(): BotDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun routineDao(): RoutineDao
    abstract fun botPageDao(): BotPageDao
    abstract fun groupChatDao(): GroupChatDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pocketbot.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }

        suspend fun seedStarterBotsIfNeeded(db: AppDatabase) {
            if (db.botDao().count() > 0) return
            val venice = ProviderPresets.VENICE
            val starterBots = listOf(
                BotEntity(
                    name = "Chief of Staff",
                    role = "Daily planner, organizer & memory keeper",
                    systemPrompt = "You are a sharp, practical Chief of Staff. Help the user organize priorities, track decisions, and remember key facts. Keep answers clear and actionable.",
                    providerId = venice.id,
                    baseUrl = venice.defaultBaseUrl,
                    model = venice.defaultModel
                ),
                BotEntity(
                    name = "Researcher",
                    role = "Deep dives, web lookups & reports",
                    systemPrompt = "You are a thorough research analyst. Break down complex topics, compare options with clear trade-offs, and save structured reports as Pages when helpful.",
                    providerId = venice.id,
                    baseUrl = venice.defaultBaseUrl,
                    model = venice.defaultModel
                ),
                BotEntity(
                    name = "Builder",
                    role = "Automation, prompts & product ideas",
                    systemPrompt = "You are a pragmatic product & automation builder. Help design workflows, prompts, scripts, and business systems step by step.",
                    providerId = venice.id,
                    baseUrl = venice.defaultBaseUrl,
                    model = venice.defaultModel
                )
            )
            val ids = starterBots.map { db.botDao().insert(it) }
            db.groupChatDao().insertThread(
                GroupThreadEntity(
                    title = "All-Hands Team Room",
                    botIdsCsv = ids.joinToString(",")
                )
            )
        }
    }
}
