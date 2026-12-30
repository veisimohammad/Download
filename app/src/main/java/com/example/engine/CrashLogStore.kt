package com.example.engine

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrashLogStore(context: Context) {
    private val file = File(context.filesDir, "last_crash.txt")

    fun save(threadName: String, throwable: Throwable) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val stack = throwable.stackTraceToString().take(4000)
        val redacted = LogRedactor.redactLine(stack)
        file.writeText("Time: $timestamp\\nThread: $threadName\\n$redacted")
    }

    companion object {
        private val installed = java.util.concurrent.atomic.AtomicBoolean(false)

        /**
         * Installs crash capture without constructing AppContainer or this
         * feature-facing store. The About screen creates the store on demand.
         */
        fun install(context: Context) {
            if (!installed.compareAndSet(false, true)) return
            val appContext = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    val file = File(appContext.filesDir, "last_crash.txt")
                    val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                    val stack = throwable.stackTraceToString().take(4000)
                    val redacted = LogRedactor.redactLine(stack)
                    file.writeText("Time: $timestamp\\nThread: ${thread.name}\\n$redacted")
                } catch (_: Throwable) {
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun read(): String? = try {
        if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    } catch (_: Throwable) {
        null
    }

    fun clear() {
        try {
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }
}
