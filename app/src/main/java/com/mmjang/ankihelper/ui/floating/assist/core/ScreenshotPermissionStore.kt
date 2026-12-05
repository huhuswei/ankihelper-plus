package com.mmjang.ankihelper.ui.floating.assist.core

import android.content.Intent

/** 媒体投影授权结果的进程内缓存，供截图模块复用。 */
object ScreenshotPermissionStore {
    var intent: Intent? = null
}
