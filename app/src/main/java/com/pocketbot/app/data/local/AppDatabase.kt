package com.pocketbot.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.pocketbot.app.domain.BotTemplates
import com.pocketbot.app.domain.ProviderPreset

@Database(
    entities = [
        BotEntity::class,
        MessageEntity::class,
        MemoryFactEntity::class,
        RoutineEntity::class,
        BotPageEntity::class,
        BotToolEntity::class,
        AuditLogEntity::class,
        GroupThreadEntity::class,
        GroupMessageEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun botDao(): BotDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun routineDao(): RoutineDao
    abstract fun botPageDao(): BotPageDao
    abstract fun botToolDao(): BotToolDao
    abstract fun auditLogDao(): AuditLogDao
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

        suspend fun seedStarterBotsForProvider(db: AppDatabase, preset: ProviderPreset) {
            if (db.botDao().count() > 0) return
            val starterTemplates = BotTemplates.ALL.take(3)
            val ids = starterTemplates.map { tpl ->
                db.botDao().insert(
                    BotEntity(
                        name = tpl.name,
                        role = tpl.role,
                        systemPrompt = tpl.systemPrompt,
                        providerId = preset.id,
                        baseUrl = preset.defaultBaseUrl,
                        model = preset.defaultModel
                    )
                )
            }
            if (ids.isNotEmpty()) {
                db.groupChatDao().insertThread(
                    GroupThreadEntity(
                        title = "All-Hands Team Room",
                        botIdsCsv = ids.joinToString(",")
                    )
                )
            }
        }
    }
}
