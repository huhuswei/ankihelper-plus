package com.bilibili.pure.ui.player

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.bilibili.pure.R

/**
 * 跳转到宿主 ankihelper 的「历史记录设置」，用于下载宿主侧提供的 ASR 模型
 * （如 sherpa-onnx：代码与模型都在宿主模块里，bilibili 侧不负责下载）。
 *
 * extra 约定与 app 端 HistoryGroupSettingActivity 保持一致：
 * - HIGHLIGHT_SECTION = "sherpa_asr" 时滚动到该区块
 * - FOCUS_MODEL = 模型 id 时高亮对应行
 */
object HostSettingsNavigator {

    private const val HOST_PACKAGE = "com.mmjang.ankihelper"
    private const val HISTORY_SETTINGS_ACTIVITY =
        "com.mmjang.ankihelper.ui.history.HistoryGroupSettingActivity"

    const val EXTRA_HIGHLIGHT_SECTION = "com.mmjang.ankihelper.extra.HIGHLIGHT_SECTION"
    const val EXTRA_FOCUS_MODEL = "com.mmjang.ankihelper.extra.FOCUS_MODEL"
    const val SECTION_SHERPA_ASR = "sherpa_asr"

    fun openSherpaModels(context: Context, focusModelId: String? = null) {
        val appContext = context.applicationContext ?: context
        val intent = Intent().apply {
            component = ComponentName(HOST_PACKAGE, HISTORY_SETTINGS_ACTIVITY)
            putExtra(EXTRA_HIGHLIGHT_SECTION, SECTION_SHERPA_ASR)
            focusModelId?.let { putExtra(EXTRA_FOCUS_MODEL, it) }
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                Toast.makeText(
                    appContext,
                    appContext.getString(R.string.str_hostnav_cannot_open),
                    Toast.LENGTH_LONG
                ).show()
            }
    }
}
