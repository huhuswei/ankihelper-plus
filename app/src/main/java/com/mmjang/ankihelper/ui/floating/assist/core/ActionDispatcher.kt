package com.mmjang.ankihelper.ui.floating.assist.core

import android.app.PendingIntent
import android.content.Intent
import com.mmjang.ankihelper.MyApplication
import com.mmjang.ankihelper.ui.floating.screenshot.ScreenCaptureActivity
import com.mmjang.ankihelper.util.Constant

/** 把悬浮球动作转换为具体的页面/弹窗启动。 */
class ActionDispatcher {

    fun dispatch(action: FloatingAction) {
        when (action) {
            FloatingAction.Screenshot -> startScreenCapture()
            FloatingAction.ClipboardSearch -> openClipboardSearch()
        }
    }

    private fun startScreenCapture() {
        val context = MyApplication.getContext()
        val intent = Intent(context, ScreenCaptureActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(intent)
    }

    private fun openClipboardSearch() {
        val pendingIntent = PopupIntentFactory.createPendingIntent(
            MyApplication.getContext(),
            PopupRequest.ClipboardFlag(Constant.FLOATING_USE_CLIPBOARD_CONTENT_FLAG),
            0,
            immutable = false
        )
        try {
            pendingIntent.send()
        } catch (e: PendingIntent.CanceledException) {
            e.printStackTrace()
        }
    }
}
