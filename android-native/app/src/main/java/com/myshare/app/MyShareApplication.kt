package com.myshare.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.myshare.app.service.MyShareTransferService

class MyShareApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(MyShareTransferService.CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    MyShareTransferService.CHANNEL_ID,
                    "MyShare File Transfers",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows status while sharing or receiving files with nearby devices."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}

