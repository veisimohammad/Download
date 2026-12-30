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
        // Install the crash handler only. Feature dependencies are initialized
        // by the feature that needs them, not during process startup.
        container.crashLogStore.install()
    }
}
