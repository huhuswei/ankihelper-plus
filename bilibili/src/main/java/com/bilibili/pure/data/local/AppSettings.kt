package com.bilibili.pure.data.local

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

object AppSettings {
    /** 优先字幕来源取值。 */
    const val SUBTITLE_PRIORITY_ONLINE = "online"
    const val SUBTITLE_PRIORITY_LOCAL = "local"
    /** 优先使用之前保存的实时识别字幕；只是选轨，不会因此启动识别。 */
    const val SUBTITLE_PRIORITY_REALTIME = "realtime"

    /** 媒体缓存默认上限（MB）。 */
    const val DEFAULT_CACHE_LIMIT_MB = 512

    /** 设置页可选的缓存上限（MB）。 */
    val CACHE_LIMIT_OPTIONS = listOf(256, 512, 1024, 2048)

    private const val PREFS_NAME = "bili_settings"
    private const val KEY_WIFI_ONLY_PLAYBACK = "wifi_only_playback"
    private const val KEY_WIFI_ONLY_DOWNLOAD = "wifi_only_download"
    private const val KEY_AUTO_FULLSCREEN = "auto_fullscreen"
    private const val KEY_SHADOWING = "shadowing_enabled"
    private const val KEY_OCCLUDER_ENABLED = "occluder_enabled"
    private const val KEY_OCCLUDER_COLOR = "occluder_color"
    private const val KEY_OCCLUDER_OPACITY = "occluder_opacity"
    private const val KEY_HIDE_ALL = "shadow_hide_all"
    private const val KEY_TIMELINE_SHIFT_ALL = "timeline_shift_all"
    private const val KEY_SUBTITLE_PRIORITY = "subtitle_priority"
    private const val KEY_ASR_ENGINE = "asr_engine_id"
    private const val KEY_ASR_PICKER_LANG = "asr_picker_lang"
    private const val KEY_ASR_MODEL = "asr_model_name"
    private const val KEY_CACHE_LIMIT_MB = "cache_limit_mb"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_WIFI_ONLY_PLAYBACK)) {
            prefs.edit().putBoolean(KEY_WIFI_ONLY_PLAYBACK, true).apply()
        }
        if (!prefs.contains(KEY_WIFI_ONLY_DOWNLOAD)) {
            prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOAD, true).apply()
        }
        if (!prefs.contains(KEY_AUTO_FULLSCREEN)) {
            prefs.edit().putBoolean(KEY_AUTO_FULLSCREEN, true).apply()
        }
    }

    var wifiOnlyPlayback: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY_PLAYBACK, true)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY_PLAYBACK, value).apply()

    var wifiOnlyDownload: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOAD, true)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOAD, value).apply()

    var autoFullscreen: Boolean
        get() = prefs.getBoolean(KEY_AUTO_FULLSCREEN, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_FULLSCREEN, value).apply()

    var shadowingEnabled: Boolean
        get() = prefs.getBoolean(KEY_SHADOWING, false)
        set(value) = prefs.edit().putBoolean(KEY_SHADOWING, value).apply()

    /** 屏幕遮挡条（盖视频字幕）相关设置。 */
    var occluderEnabled: Boolean
        get() = prefs.getBoolean(KEY_OCCLUDER_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_OCCLUDER_ENABLED, value).apply()

    var occluderColor: Int
        get() = prefs.getInt(KEY_OCCLUDER_COLOR, 0xFF000000.toInt())
        set(value) = prefs.edit().putInt(KEY_OCCLUDER_COLOR, value).apply()

    var occluderOpacity: Float
        get() = prefs.getFloat(KEY_OCCLUDER_OPACITY, 0.75f)
        set(value) = prefs.edit().putFloat(KEY_OCCLUDER_OPACITY, value).apply()

    /**
     * 优先字幕来源：online（在线）/ local（本地）/ realtime（优先使用已保存的实时识别字幕）。
     * 播放时不会自动启动实时识别；实时识别结果保存后属于本地字幕。
     * 所选来源没有可用字幕时回退到另一类。
     */
    var subtitlePriority: String
        get() = prefs.getString(KEY_SUBTITLE_PRIORITY, SUBTITLE_PRIORITY_ONLINE)
            ?: SUBTITLE_PRIORITY_ONLINE
        set(value) = prefs.edit().putString(KEY_SUBTITLE_PRIORITY, value).apply()

    /** 跟读“全部隐藏”开关 */
    var shadowHideAll: Boolean
        get() = prefs.getBoolean(KEY_HIDE_ALL, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_ALL, value).apply()

    /**
     * 字幕时间轴：调整某句终点挤到下一句时，是否把后面的句子整段平移
     * （各自时长不变），而不是把下一句压短。默认关闭。
     */
    var timelineShiftAll: Boolean
        get() = prefs.getBoolean(KEY_TIMELINE_SHIFT_ALL, false)
        set(value) = prefs.edit().putBoolean(KEY_TIMELINE_SHIFT_ALL, value).apply()

    /** 模型选择框上次选的语言（先选语言、再选模型；默认记住上次）。 */
    var asrPickerLang: String
        get() = prefs.getString(KEY_ASR_PICKER_LANG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ASR_PICKER_LANG, value.trim().lowercase()).apply()

    /** 上次生成字幕使用的引擎 id（生成对话框默认选中）。 */
    var asrEngineId: String
        get() = prefs.getString(KEY_ASR_ENGINE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ASR_ENGINE, value).apply()

    /** 上次生成字幕使用的模型 id（生成对话框默认选中）。 */
    var asrModelName: String
        get() = prefs.getString(KEY_ASR_MODEL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ASR_MODEL, value).apply()

    /**
     * 媒体缓存上限（MB）：同时作为「识别音频缓存」和「播放缓存」各自的上限。
     * 超出后按最久未使用淘汰。
     */
    var cacheLimitMb: Int
        get() = prefs.getInt(KEY_CACHE_LIMIT_MB, DEFAULT_CACHE_LIMIT_MB)
        set(value) = prefs.edit().putInt(KEY_CACHE_LIMIT_MB, value).apply()

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
