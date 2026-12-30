package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val appContext: Context) {

    companion object {
        const val CHANNEL_PROGRESS = "download_progress"
        const val CHANNEL_RESULTS = "download_results"
        const val PROGRESS_NOTIFICATION_ID = 1001
        const val ACTION_CANCEL_TASK = "com.example.action.CANCEL_TASK"
        const val ACTION_CANCEL_ALL = "com.example.action.CANCEL_ALL"
        const val EXTRA_TASK_ID = "extra_task_id"
    }

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS,
                appContext.getString(R.string.notif_channel_progress),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = appContext.getString(R.string.notif_channel_progress_desc)
                setShowBadge(false)
            }
            val resultChannel = NotificationChannel(
                CHANNEL_RESULTS,
                appContext.getString(R.string.notif_channel_results),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = appContext.getString(R.string.notif_channel_results_desc)
            }
            manager.createNotificationChannel(progressChannel)
            manager.createNotificationChannel(resultChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelIntent(taskId: String?): PendingIntent {
        val intent = Intent(appContext, DownloadForegroundService::class.java).apply {
            action = if (taskId != null) ACTION_CANCEL_TASK else ACTION_CANCEL_ALL
            if (taskId != null) putExtra(EXTRA_TASK_ID, taskId)
        }
        val reqCode = taskId?.hashCode() ?: 99
        return PendingIntent.getService(
            appContext,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun buildProgressNotification(
        title: String,
        contentText: String,
        progressPercent: Int,
        activeCount: Int,
        taskId: String?,
    ): Notification {
        val indeterminate = progressPercent < 0
        val displayTitle = if (activeCount > 1) {
            appContext.getString(R.string.notif_multi_title, activeCount)
        } else {
            title.ifBlank { appContext.getString(R.string.app_name) }
        }

        return NotificationCompat.Builder(appContext, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(displayTitle)
            .setContentText(contentText)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                appContext.getString(R.string.action_cancel),
                cancelIntent(taskId),
            )
            .build()
    }

    fun updateProgressNotification(
        title: String,
        contentText: String,
        progressPercent: Int,
        activeCount: Int,
        taskId: String?,
    ) {
        if (!hasNotificationPermission()) return
        try {
            val notif = buildProgressNotification(title, contentText, progressPercent, activeCount, taskId)
            NotificationManagerCompat.from(appContext).notify(PROGRESS_NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
        }
    }

    fun showResultNotification(
        notificationId: Int,
        title: String,
        message: String,
        isError: Boolean,
        enabledBySettings: Boolean,
    ) {
        if (!enabledBySettings || !hasNotificationPermission()) return
        try {
            val notif = NotificationCompat.Builder(appContext, CHANNEL_RESULTS)
                .setSmallIcon(
                    if (isError) android.R.drawable.stat_notify_error
                    else android.R.drawable.stat_sys_download_done,
                )
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(appContext).notify(notificationId, notif)
        } catch (_: SecurityException) {
        }
    }
}
