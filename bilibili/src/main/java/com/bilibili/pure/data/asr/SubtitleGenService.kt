package com.bilibili.pure.data.asr

import android.app.Service
import com.bilibili.pure.R
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 字幕生成的前台服务宿主：把 [SubtitleGenManager] 的任务状态映射成通知，
 * 保证锁屏/切页时识别继续。业务逻辑全在 manager，本服务只负责通知与前台化。
 */
class SubtitleGenService : Service() {

    private val manager by lazy { SubtitleGenManager.getInstance(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        SubtitleGenNotificationHelper.createChannel(this)
        // startForegroundService 要求 5 秒内进入前台，先发一条「准备中」
        startForeground(
            SubtitleGenNotificationHelper.NOTIFICATION_ID_PROGRESS,
            SubtitleGenNotificationHelper.buildProgressNotification(
                this, "", getString(R.string.str_gen_preparing_recognition), 0, true
            )
        )

        scope.launch {
            manager.activeJob.collect { pair ->
                if (pair == null) {
                    stopSelfSafely()
                } else {
                    val (request, state) = pair
                    startForeground(
                        SubtitleGenNotificationHelper.NOTIFICATION_ID_PROGRESS,
                        SubtitleGenNotificationHelper.buildProgressNotification(
                            this@SubtitleGenService,
                            request.title,
                            state.message.ifEmpty { getString(R.string.str_gensvc_recognizing) },
                            state.percent,
                            state.phase == SubtitleGenManager.Phase.PREPARING
                        )
                    )
                }
            }
        }

        scope.launch {
            manager.events.collect { event ->
                when (event) {
                    is SubtitleGenManager.Event.Completed -> notifyResult(
                        title = getString(R.string.str_gen_recognition_complete),
                        text = getString(R.string.str_gensvc_completed_text, event.cueCount),
                        bvid = event.bvid,
                        cid = event.cid,
                        success = true
                    )
                    is SubtitleGenManager.Event.Failed -> notifyResult(
                        title = getString(R.string.str_gen_subtitle_gen_failed),
                        text = event.message,
                        bvid = "",
                        cid = 0,
                        success = false
                    )
                    is SubtitleGenManager.Event.Cancelled -> Unit
                }
                if (manager.activeJob.value == null) stopSelfSafely()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            manager.cancel()
            return START_NOT_STICKY
        }
        if (manager.activeJob.value == null) {
            stopSelfSafely()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notifyResult(title: String, text: String, bvid: String, cid: Long, success: Boolean) {
        runCatching {
            NotificationManagerCompat.from(this).notify(
                SubtitleGenNotificationHelper.NOTIFICATION_ID_RESULT,
                SubtitleGenNotificationHelper.buildResultNotification(
                    this, title, text, bvid, cid, success
                )
            )
        }
    }

    private fun stopSelfSafely() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_CANCEL = "com.bilibili.pure.action.CANCEL_SUBTITLE_GEN"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, SubtitleGenService::class.java))
        }
    }
}
