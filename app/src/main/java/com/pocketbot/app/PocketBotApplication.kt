package com.pocketbot.app

import android.app.Application
import com.pocketbot.app.data.local.AppDatabase
import com.pocketbot.app.worker.RoutineWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PocketBotApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        RoutineWorker.createNotificationChannel(this)
        val db = AppDatabase.getInstance(this)
        appScope.launch {
            AppDatabase.seedStarterBotsIfNeeded(db)
        }
    }
}
