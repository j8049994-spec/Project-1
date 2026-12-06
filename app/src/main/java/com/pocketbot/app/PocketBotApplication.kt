package com.pocketbot.app

import android.app.Application
import com.pocketbot.app.worker.RoutineWorker

class PocketBotApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        RoutineWorker.createNotificationChannel(this)
    }
}
