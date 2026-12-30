package com.example

import android.content.Context
import com.example.data.db.AppDatabase
import com.example.data.settings.SettingsRepository
import com.example.engine.CrashLogStore
import com.example.engine.DownloadEngine
import com.example.engine.YoutubeDlEngine
import com.example.queue.DownloadQueueManager
import com.example.service.NotificationHelper
import com.example.storage.StorageManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val crashLogStore = CrashLogStore(appContext)
    val database = AppDatabase.build(appContext)
    val downloadDao = database.downloadDao()
    val settingsRepository = SettingsRepository(appContext)
    val storageManager = StorageManager(appContext)
    val engine: DownloadEngine = YoutubeDlEngine(appContext)
    val notificationHelper = NotificationHelper(appContext)
    val queueManager = DownloadQueueManager(
        appContext = appContext,
        dao = downloadDao,
        engine = engine,
        storageManager = storageManager,
        settingsRepository = settingsRepository,
        notificationHelper = notificationHelper,
    )
}
