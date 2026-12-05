package com.bilibili.pure.data.asr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.bilibili.pure.R
import android.os.Build
import androidx.core.app.NotificationCompat
import com.bilibili.pure.ui.player.BiliPlayerActivity

/** 字幕识别的前台服务通知（进度 / 完成 / 失败）。 */
object SubtitleGenNotificationHelper {

    private const val CHANNEL_ID = "bilibili_subtitle_gen"
    const val NOTIFICATION_ID_PROGRESS = 2001
    const val NOTIFICATION_ID_RESULT = 2002

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.str_gensvc_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.str_gensvc_channel_desc)
                setShowBadge(false)
            }
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    fun buildProgressNotification(
        context: Context,
        videoTitle: String,
        message: String,
        percent: Int,
        indeterminate: Boolean
    ): Notification {
        createChannel(context)
        val cancelIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, SubtitleGenService::class.java).setAction(SubtitleGenService.ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.str_gensvc_progress_title))
            .setContentText(if (videoTitle.isBlank()) message else "$videoTitle · $message")
            .setProgress(100, percent, indeterminate)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, context.getString(R.string.str_gensvc_cancel), cancelIntent)
            .build()
    }

    fun buildResultNotification(
        context: Context,
        title: String,
        text: String,
        bvid: String,
        cid: Long,
        success: Boolean
    ): Notification {
        createChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(buildContentIntent(context, bvid, cid))
            .setAutoCancel(true)
            .build()
    }

    private fun buildContentIntent(context: Context, bvid: String, cid: Long): PendingIntent? {
        if (bvid.isBlank()) return null
        val intent = Intent(context, BiliPlayerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(BiliPlayerActivity.EXTRA_BVID, bvid)
            if (cid > 0) putExtra(BiliPlayerActivity.EXTRA_CID, cid)
        }
        return PendingIntent.getActivity(
            context,
            (bvid.hashCode() * 31 + cid.hashCode()),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
