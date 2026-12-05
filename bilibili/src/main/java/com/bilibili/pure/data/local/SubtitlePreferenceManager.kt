package com.bilibili.pure.data.local

import android.content.SharedPreferences
import org.json.JSONObject

data class SubtitlePreference(
    val lan: String,
    val enabled: Boolean,
    val offsetX: Float,
    val offsetY: Float,
    /**
     * 是否为用户手动选择/关闭的结果。
     * 旧版本把「自动选中」也写进了这里，那些记录没有该字段（读出来 false），
     * 必须与真正的手动选择区分，否则改了「优先字幕来源」也会被压住。
     */
    val userChosen: Boolean = false
)

class SubtitlePreferenceManager(private val prefs: SharedPreferences) {

    companion object {
        private const val KEY_PREFIX = "subtitle_"
    }

    private fun pageKey(aid: Long, cid: Long) = "$KEY_PREFIX${aid}_$cid"

    fun load(aid: Long, cid: Long): SubtitlePreference? {
        val json = prefs.getString(pageKey(aid, cid), null) ?: return null
        return try {
            val obj = JSONObject(json)
            SubtitlePreference(
                lan = obj.optString("lan", ""),
                enabled = obj.optBoolean("enabled", false),
                offsetX = obj.optDouble("offsetX", 0.0).toFloat(),
                offsetY = obj.optDouble("offsetY", 0.0).toFloat(),
                userChosen = obj.optBoolean("userChosen", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun save(aid: Long, cid: Long, pref: SubtitlePreference) {
        val obj = JSONObject().apply {
            put("lan", pref.lan)
            put("enabled", pref.enabled)
            put("offsetX", pref.offsetX.toDouble())
            put("offsetY", pref.offsetY.toDouble())
            put("userChosen", pref.userChosen)
        }
        prefs.edit()
            .putString(pageKey(aid, cid), obj.toString())
            .apply()
    }

    /** 只更新字幕偏移，保留原有的选择记录（lan/enabled/userChosen 不变）。 */
    fun saveOffsets(aid: Long, cid: Long, offsetX: Float, offsetY: Float) {
        val existing = load(aid, cid)
        save(
            aid, cid,
            SubtitlePreference(
                lan = existing?.lan.orEmpty(),
                enabled = existing?.enabled ?: false,
                offsetX = offsetX,
                offsetY = offsetY,
                userChosen = existing?.userChosen ?: false
            )
        )
    }
}
