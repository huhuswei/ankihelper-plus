package com.bilibili.pure

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.download.DownloadManager
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.local.LocalSubtitleStore
import com.bilibili.pure.data.local.OccluderLayoutStore
import com.bilibili.pure.data.local.ShadowPanelLayoutStore
import com.bilibili.pure.data.local.WifiMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * bilibili 模块宿主初始化器。
 *
 * 该模块作为 Android Library 被 ankihelper-plus 内嵌，不再拥有独立 Application，
 * 故原 [android.app.Application] 的初始化逻辑搬到这里，由宿主 App 的 Application
 * （MyApplication）在 onCreate 时调用 [init]。
 */
/** 宿主注入的暗黑判定：返回宿主 App 的暗黑设置（含「跟随系统」的解析结果）。 */
fun interface DarkThemeResolver {
    fun isDark(): Boolean
}

object BilibiliApp {

    const val TAG = "BiliPure"

    @Volatile
    lateinit var instance: Context
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var darkThemeResolver: DarkThemeResolver? = null

    /** Compose 可观察的暗黑状态，Activity 的 onResume/配置变化时调用 [refreshDarkTheme] 刷新。 */
    private val darkThemeState = mutableStateOf(false)

    /** 当前是否暗黑：Compose 中读取会随 [refreshDarkTheme] 自动重组。 */
    val isDarkTheme: Boolean
        get() = darkThemeState.value

    /** 由宿主 App 注入暗黑设置来源，优先于系统 uiMode。 */
    fun setDarkThemeResolver(resolver: DarkThemeResolver) {
        darkThemeResolver = resolver
    }

    /** 解析当前暗黑状态：宿主已注入时以宿主设置为准，否则回退系统。 */
    fun resolveDarkTheme(context: Context): Boolean {
        darkThemeResolver?.let { return it.isDark() }
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    /** 刷新 Compose 暗黑状态；需在主线程调用。 */
    fun refreshDarkTheme(context: Context) {
        darkThemeState.value = resolveDarkTheme(context)
    }

    fun init(context: Context) {
        instance = context.applicationContext
        AppSettings.init(instance)
        ShadowPanelLayoutStore.init(instance)
        OccluderLayoutStore.init(instance)

        val prefs = instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
        if (!prefs.contains("buvid3")) {
            prefs.edit().putString("buvid3", UUID.randomUUID().toString()).apply()
        }
        BilibiliApi.buvid3 = prefs.getString("buvid3", "")!!
        BilibiliApi.activateBuvidIfNeeded(appScope)

        val sessdata = prefs.getString("sessdata", null)
        val biliJct = prefs.getString("bili_jct", null)
        val dedeUserId = prefs.getString("dede_userid", null)
        if (!sessdata.isNullOrEmpty() && !biliJct.isNullOrEmpty() && !dedeUserId.isNullOrEmpty()) {
            BilibiliApi.setLoginCookies(sessdata, biliJct, dedeUserId)
            Log.d(TAG, "Restored login session for UID=$dedeUserId")
        }
        Log.d(TAG, "Bilibili module initialized")

        // Vosk 引擎已移除：清理旧的 Vosk 字幕轨与已下载的 Vosk 模型
        appScope.launch { LocalSubtitleStore.purgeLegacyVosk(instance) }

        WifiMonitor.start(instance)
        appScope.launch {
            WifiMonitor.wifiLost.collect {
                DownloadManager.getInstance(instance).pauseForWifi()
            }
        }
    }
}
