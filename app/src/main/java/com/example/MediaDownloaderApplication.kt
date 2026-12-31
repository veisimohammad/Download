package com.example

import android.app.Application

/**
 * Application startup intentionally performs no feature initialization.
 * The first screen is rendered without opening preferences, storage, Room,
 * the download queue, crash logging, or native download runtimes.
 */
class MediaDownloaderApplication : Application() {
    val container: AppContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppContainer(applicationContext)
    }
}
