package com.example

import android.app.Application
import com.example.engine.CrashLogStore

class MediaDownloaderApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val crashStore = CrashLogStore(this)
        crashStore.install()
        container = AppContainer(this)
    }
}
