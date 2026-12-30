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

/**
 * Application-scoped dependency container.
 *
 * Dependencies are created independently on first access so constructing the
 * Application does not open the database or initialize the download engine.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val crashLogStore: CrashLogStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CrashLogStore(appContext)
    }

    val database: AppDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppDatabase.build(appContext)
    }

    val downloadDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        database.downloadDao()
    }

    val settingsRepository: SettingsRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SettingsRepository(appContext)
    }

    val storageManager: StorageManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        StorageManager(appContext)
    }

    val engine: DownloadEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        YoutubeDlEngine(appContext)
    }

    val notificationHelper: NotificationHelper by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NotificationHelper(appContext)
    }

    val queueManager: DownloadQueueManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        DownloadQueueManager(
            appContext = appContext,
            dao = downloadDao,
            engine = engine,
            storageManager = storageManager,
            settingsRepository = settingsRepository,
            notificationHelper = notificationHelper,
        )
    }
}
