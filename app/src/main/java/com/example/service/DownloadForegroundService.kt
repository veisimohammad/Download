package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.MediaDownloaderApplication
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_QUEUE"
        const val ACTION_STOP = "com.example.action.STOP_QUEUE"

        fun startSafely(context: Context): Boolean {
            return try {
                val intent = Intent(context, DownloadForegroundService::class.java).apply {
                    action = ACTION_START
                }
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun stopSafely(context: Context) {
            try {
                context.stopService(Intent(context, DownloadForegroundService::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foregroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as MediaDownloaderApplication
        val container = app.container
        ensureForeground(
            title = getString(R.string.app_name),
            content = getString(R.string.status_preparing),
            progress = -1,
            activeCount = 1,
            taskId = null,
        )
        // Foreground state is established first; database/queue initialization follows.
        container.queueManager.start()

        serviceScope.launch {
            container.queueManager.serviceNotificationState.collectLatest { state ->
                if (!state.hasActiveWork) {
                    stopForegroundAndSelf()
                } else {
                    container.notificationHelper.updateProgressNotification(
                        title = state.primaryTitle ?: getString(R.string.app_name),
                        contentText = state.statusText ?: getString(R.string.status_downloading),
                        progressPercent = state.progressPercent,
                        activeCount = state.activeCount,
                        taskId = state.primaryTaskId,
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as MediaDownloaderApplication
        val queueManager = app.container.queueManager

        when (intent?.action) {
            NotificationHelper.ACTION_CANCEL_TASK -> {
                val taskId = intent.getStringExtra(NotificationHelper.EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    queueManager.cancelTask(taskId)
                }
            }
            NotificationHelper.ACTION_CANCEL_ALL -> {
                queueManager.cancelAllActiveTasks()
            }
            ACTION_STOP -> {
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                queueManager.kickScheduler()
            }
        }
        return START_NOT_STICKY
    }

    // Android 15+ (API 35+) dataSync foreground service timeout handler
    override fun onTimeout(startId: Int, fgsType: Int) {
        val app = applicationContext as MediaDownloaderApplication
        app.container.queueManager.handleServiceTimeout()
        stopForegroundAndSelf()
    }

    private fun ensureForeground(
        title: String,
        content: String,
        progress: Int,
        activeCount: Int,
        taskId: String?,
    ) {
        if (foregroundStarted) return
        val app = applicationContext as MediaDownloaderApplication
        val notif = app.container.notificationHelper.buildProgressNotification(
            title = title,
            contentText = content,
            progressPercent = progress,
            activeCount = activeCount,
            taskId = taskId,
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.PROGRESS_NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NotificationHelper.PROGRESS_NOTIFICATION_ID, notif)
            }
            foregroundStarted = true
        } catch (_: Throwable) {
            stopSelf()
        }
    }

    private fun stopForegroundAndSelf() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        foregroundStarted = false
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
