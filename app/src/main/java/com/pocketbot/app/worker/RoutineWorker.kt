package com.pocketbot.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.pocketbot.app.MainActivity
import com.pocketbot.app.R
import com.pocketbot.app.data.local.AppDatabase
import com.pocketbot.app.data.local.AuditLogEntity
import com.pocketbot.app.data.local.MemoryFactEntity
import com.pocketbot.app.data.local.MessageEntity
import com.pocketbot.app.data.local.RoutineEntity
import com.pocketbot.app.data.remote.OpenAiCompatibleClient
import com.pocketbot.app.data.security.ApiKeyStore
import java.util.concurrent.TimeUnit

class RoutineWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val routineId = inputData.getLong(KEY_ROUTINE_ID, -1L)
        if (routineId <= 0) return Result.failure()

        val db = AppDatabase.getInstance(applicationContext)
        val routine = db.routineDao().getById(routineId) ?: return Result.success()
        if (!routine.enabled) return Result.success()

        val bot = db.botDao().getById(routine.botId) ?: return Result.success()
        val keyStore = ApiKeyStore(applicationContext)
        val apiKey = keyStore.getKey(bot.providerId)
        if (apiKey.isBlank()) return Result.success()

        val client = OpenAiCompatibleClient()
        db.messageDao().insert(
            MessageEntity(
                botId = bot.id,
                role = "user",
                content = "[Routine: ${routine.title}]\n${routine.prompt}"
            )
        )

        val memories = db.memoryDao().getForBot(bot.id)
        val history = db.messageDao().getForBot(bot.id)
        val tools = db.botToolDao().getForBot(bot.id)
        val result = client.complete(bot, apiKey, memories, history, tools)

        if (result.errorMessage == null) {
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
            db.routineDao().update(routine.copy(lastRunAt = System.currentTimeMillis()))
            db.botDao().update(bot.copy(updatedAt = System.currentTimeMillis()))
            db.auditLogDao().insert(
                AuditLogEntity(
                    botId = bot.id,
                    actionType = "routine_completed",
                    summary = "Ran '${routine.title}'"
                )
            )
            postNotification(bot.id, bot.name, routine.title, result.replyText)
        } else {
            db.messageDao().insert(
                MessageEntity(
                    botId = bot.id,
                    role = "system_info",
                    content = "Routine '${routine.title}' failed: ${result.errorMessage}"
                )
            )
            db.auditLogDao().insert(
                AuditLogEntity(
                    botId = bot.id,
                    actionType = "routine_failed",
                    summary = "'${routine.title}': ${result.errorMessage.take(140)}"
                )
            )
        }

        return Result.success()
    }

    private fun postNotification(botId: Long, botName: String, title: String, preview: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("bot_id", botId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            botId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$botName • $title")
            .setContentText(preview.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview.take(400)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(botId.toInt(), notification)
    }

    companion object {
        const val KEY_ROUTINE_ID = "routine_id"
        const val CHANNEL_ID = "pocketbot_routines"

        fun createNotificationChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Bot Routines",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications when scheduled bot routines finish"
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        fun schedule(context: Context, routine: RoutineEntity) {
            val workName = "routine_${routine.id}"
            val wm = WorkManager.getInstance(context)
            if (!routine.enabled) {
                wm.cancelUniqueWork(workName)
                return
            }
            val hours = routine.intervalHours.coerceAtLeast(1L)
            val request = PeriodicWorkRequestBuilder<RoutineWorker>(hours, TimeUnit.HOURS)
                .setInputData(workDataOf(KEY_ROUTINE_ID to routine.id))
                .build()
            wm.enqueueUniquePeriodicWork(
                workName,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context, routineId: Long) {
            WorkManager.getInstance(context).cancelUniqueWork("routine_$routineId")
        }
    }
}
