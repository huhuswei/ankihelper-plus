package com.bilibili.pure.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.bilibili.pure.MainActivity
import com.bilibili.pure.R

object DownloadNotificationHelper {
    private const val CHANNEL_ID = "bilibili_download"
    const val NOTIFICATION_ID_PROGRESS = 1001
    const val NOTIFICATION_ID_COMPLETE = 1002

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.str_dlnotif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.str_dlnotif_channel_desc)
                setShowBadge(false)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    fun buildProgressNotification(
        context: Context,
        title: String,
        progress: Int,
        maxProgress: Int = 100,
        isIndeterminate: Boolean = false,
        paused: Boolean = false
    ): Notification {
        createChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(
                context.getString(if (paused) R.string.str_dlnotif_paused else R.string.str_dlnotif_downloading)
            )
            .setContentText(title)
            .setProgress(maxProgress, progress, isIndeterminate)
            .setContentIntent(buildContentIntent(context))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun formatRemaining(seconds: Long): String {
        val ctx = com.bilibili.pure.BilibiliApp.instance
        if (seconds <= 0) return ctx.getString(R.string.str_dlnotif_remaining_under_1s)
        return when {
            seconds < 60 -> ctx.getString(R.string.str_dlnotif_remaining_seconds, seconds)
            seconds < 3600 -> {
                val m = seconds / 60
                val s = seconds % 60
                if (s > 0) ctx.getString(R.string.str_dlnotif_remaining_min_sec, m, s)
                else ctx.getString(R.string.str_dlnotif_remaining_min, m)
            }
            else -> {
                val h = seconds / 3600
                val m = (seconds % 3600) / 60
                if (m > 0) ctx.getString(R.string.str_dlnotif_remaining_hour_min, h, m)
                else ctx.getString(R.string.str_dlnotif_remaining_hour, h)
            }
        }
    }

    private fun buildContentIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_DOWNLOADS, true)
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showCompleted(context: Context, title: String) {
        createChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.str_dlnotif_complete))
            .setContentText(title)
            .setContentIntent(buildContentIntent(context))
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID_COMPLETE, notification)
    }
}