package com.pocketbot.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "bots")
data class BotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: String,
    val systemPrompt: String,
    val providerId: String,
    val baseUrl: String,
    val model: String,
    val temperature: Float = 0.7f,
    val autoApproveReadOnly: Boolean = false,
    val isSetupPending: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = BotEntity::class,
            parentColumns = ["id"],
            childColumns = ["botId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("botId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val botId: Long,
    val role: String, // "user", "assistant", "approval", "tool", "system_info"
    val content: String,
    val approvalStatus: String? = null,
    val pendingActionType: String? = null,
    val pendingActionPayload: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "memories",
    foreignKeys = [
        ForeignKey(
            entity = BotEntity::class,
            parentColumns = ["id"],
            childColumns = ["botId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("botId")]
)
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val botId: Long,
    val fact: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "routines",
    foreignKeys = [
        ForeignKey(
            entity = BotEntity::class,
            parentColumns = ["id"],
            childColumns = ["botId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("botId")]
)
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val botId: Long,
    val title: String,
    val prompt: String,
    val targetUrl: String? = null,
    val intervalHours: Long = 24,
    val enabled: Boolean = true,
    val lastRunAt: Long? = null
)

@Entity(
    tableName = "bot_pages",
    foreignKeys = [
        ForeignKey(
            entity = BotEntity::class,
            parentColumns = ["id"],
            childColumns = ["botId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("botId")]
)
data class BotPageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val botId: Long,
    val title: String,
    val content: String,
    val isHtml: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bot_tools",
    foreignKeys = [
        ForeignKey(
            entity = BotEntity::class,
            parentColumns = ["id"],
            childColumns = ["botId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("botId")]
)
data class BotToolEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val botId: Long,
    val name: String,
    val description: String,
    val method: String = "POST",
    val url: String,
    val requiresApproval: Boolean = true
)

@Entity(
    tableName = "audit_logs",
    foreignKeys = [
        ForeignKey(
            entity = BotEntity::class,
            parentColumns = ["id"],
            childColumns = ["botId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("botId")]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val botId: Long,
    val actionType: String,
    val summary: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "group_threads")
data class GroupThreadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val botIdsCsv: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "group_messages",
    foreignKeys = [
        ForeignKey(
            entity = GroupThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("threadId")]
)
data class GroupMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val senderName: String,
    val senderBotId: Long? = null,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)
