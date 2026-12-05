package com.mmjang.ankihelper.ui.floating.assist.core

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mmjang.ankihelper.data.Settings
import com.mmjang.ankihelper.ui.popup.PopupActivity
import com.mmjang.ankihelper.util.Constant

/**
 * 悬浮球/划词入口的 PopupActivity 启动参数。
 *
 * 三种入口的 payload 与 flag 原本散落在 AssistService、拖拽控制器和悬浮球宿主中，
 * 这里作为唯一构造入口，避免继续分叉。
 */
sealed interface PopupRequest {
    /** 系统选区划词：句子 + 目标词 + 可选 URL。 */
    data class Selection(
        val text: String,
        val word: String,
        val url: String?
    ) : PopupRequest

    /** 拖拽划词：只传文本，PopupActivity 通过 FLOATING_GET_CONTENT 读取。 */
    data class DragSelection(val text: String) : PopupRequest

    /** 悬浮球动作：传一个 flag，让 PopupActivity 自行读取剪贴板。 */
    data class ClipboardFlag(val flag: String) : PopupRequest
}

object PopupIntentFactory {

    fun createIntent(context: Context, request: PopupRequest): Intent {
        val intent = Intent(context, PopupActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        when (request) {
            is PopupRequest.Selection -> {
                intent.putExtra(Intent.EXTRA_TEXT, request.text)
                intent.putExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD, request.word)
                if (!request.url.isNullOrEmpty()) {
                    intent.putExtra(Constant.INTENT_ANKIHELPER_TARGET_URL, request.url)
                }
            }

            is PopupRequest.DragSelection -> {
                addReorderToFrontIfNeeded(context, intent)
                intent.putExtra(Intent.EXTRA_TEXT, Constant.USE_FX_SERVICE_CB_FLAG)
                intent.putExtra(Constant.FLOATING_GET_CONTENT, request.text)
                intent.putExtra(Constant.INTENT_ANKIHELPER_ACTION, true)
            }

            is PopupRequest.ClipboardFlag -> {
                addReorderToFrontIfNeeded(context, intent)
                intent.putExtra(Intent.EXTRA_TEXT, request.flag)
            }
        }

        return intent
    }

    /**
     * 保留各入口原有的 requestCode 与 mutability 差异：
     * - 选区划词使用时间戳 requestCode + IMMUTABLE
     * - 拖拽/剪贴板使用 0 + 不附加 mutability flag
     */
    fun createPendingIntent(
        context: Context,
        request: PopupRequest,
        requestCode: Int,
        immutable: Boolean
    ): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (immutable) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getActivity(
            context,
            requestCode,
            createIntent(context, request),
            flags
        )
    }

    private fun addReorderToFrontIfNeeded(context: Context, intent: Intent) {
        if (Settings.getInstance(context).getExcludeFromRecents()) {
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
    }
}
