package com.example

import android.app.Application

class MediaDownloaderApplication : Application() {
    /**
     * The container itself is cheap to create and its dependencies are lazy.
     * Do not initialize databases, storage maintenance or download workers here.
     */
    val container: AppContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppContainer(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        // Crash capture uses only application filesDir and does not create the
        // feature container, Room database, download engine or queue.
        com.example.engine.CrashLogStore.install(applicationContext)
    }
}
