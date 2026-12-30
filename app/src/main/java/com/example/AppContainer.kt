package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
    val appContext = context.applicationContext

    /** Checks connectivity without constructing the download queue or opening Room. */
    fun hasActiveNetwork(): Boolean {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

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
