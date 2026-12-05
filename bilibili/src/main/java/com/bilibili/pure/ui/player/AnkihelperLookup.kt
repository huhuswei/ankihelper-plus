package com.bilibili.pure.ui.player

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.bilibili.pure.R

/**
 * 把字幕选词产生的查词请求发给 ankihelper-plus 的 PopupActivity。
 *
 * 组装参数与 ankihelper 的 Constant.java 约定一致：
 * - EXTRA_TEXT = 整句（作为例句/上下文）
 * - target_word = 被长按的单词
 * - url = 带时间戳的 B 站视频链接（存入卡片 URL 字段）
 *
 * ankihelper 的词典数据库位于外部存储（/storage/emulated/0/ankihelper），
 * 因此跳转前需保证「存储」权限已授予，否则 PopupActivity 打开数据库会崩溃。
 */
object AnkihelperLookup {

    private const val HOST_PACKAGE = "com.mmjang.ankihelper"
    private const val HOST_POPUP_ACTIVITY = "com.mmjang.ankihelper.ui.popup.PopupActivity"
    private const val KEY_TARGET_WORD = "com.mmjang.ankihelper.target_word"
    private const val KEY_TARGET_URL = "com.mmjang.ankihelper.url"
    private const val REQUEST_STORAGE = 9001

    fun open(context: Context, req: WordLookupRequest) {
        val appContext = context.applicationContext ?: context
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifyStoragePermissionNeeded(context)
            return
        }

        // 优先带 cid + 毫秒级时间戳（与视频词典链接一致），回跳时能精确匹配分 P 与秒；
        // 拿不到 cid 才退回按分 P 序号 + 整秒的旧格式。
        val link = if (req.cid != null && req.cid > 0) {
            BiliUrlParser.buildCidLink(req.bvid, req.cid, req.startMs)
        } else {
            BiliUrlParser.buildLink(req.bvid, req.page, req.startMs)
        }
        val intent = Intent().apply {
            component = ComponentName(HOST_PACKAGE, HOST_POPUP_ACTIVITY)
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, req.sentence)
            putExtra(KEY_TARGET_WORD, req.word)
            putExtra(KEY_TARGET_URL, link)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                Toast.makeText(appContext, appContext.getString(R.string.str_lookup_cannot_open), Toast.LENGTH_SHORT).show()
            }
    }

    private fun notifyStoragePermissionNeeded(context: Context) {
        val activity = context as? Activity
        if (activity == null) {
            Toast.makeText(
                context,
                context.getString(R.string.str_lookup_storage_permission_toast),
                Toast.LENGTH_LONG
            ).show()
            return
        }
        // 若系统仍允许再次弹系统授权框（未被“不再询问”锁定），先尝试请求一次
        if (ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                REQUEST_STORAGE
            )
            return
        }
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.str_lookup_storage_permission_title))
            .setMessage(activity.getString(R.string.str_lookup_storage_permission_message))
            .setPositiveButton(activity.getString(R.string.str_lookup_go_settings)) { _, _ -> openAppSettings(activity) }
            .setNegativeButton(activity.getString(R.string.str_lookup_cancel), null)
            .show()
    }

    private fun openAppSettings(activity: Activity) {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${activity.packageName}")
            )
            activity.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(activity, activity.getString(R.string.str_lookup_storage_permission_fallback), Toast.LENGTH_LONG).show()
        }
    }
}
