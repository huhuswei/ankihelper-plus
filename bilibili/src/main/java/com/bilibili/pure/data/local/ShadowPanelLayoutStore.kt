package com.bilibili.pure.data.local

import android.content.Context
import android.content.SharedPreferences

/**
 * 影子跟读面板布局持久化：
 * 横屏浮动面板记录 (x, y, w, h)，竖屏面板记录高度。
 */
object ShadowPanelLayoutStore {
    private const val PREFS_NAME = "bili_shadow_layout"
    private const val KEY_LS_X = "ls_x"
    private const val KEY_LS_Y = "ls_y"
    private const val KEY_LS_W = "ls_w"
    private const val KEY_LS_H = "ls_h"
    private const val KEY_PORTRAIT_H = "portrait_h"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    data class LandscapeRect(val x: Int, val y: Int, val w: Int, val h: Int)

    fun landscapeRect(): LandscapeRect? {
        if (!prefs.contains(KEY_LS_X) || !prefs.contains(KEY_LS_Y) ||
            !prefs.contains(KEY_LS_W) || !prefs.contains(KEY_LS_H)
        ) {
            return null
        }
        return LandscapeRect(
            x = prefs.getInt(KEY_LS_X, 0),
            y = prefs.getInt(KEY_LS_Y, 0),
            w = prefs.getInt(KEY_LS_W, 0),
            h = prefs.getInt(KEY_LS_H, 0)
        )
    }

    fun saveLandscape(x: Int, y: Int, w: Int, h: Int) {
        prefs.edit()
            .putInt(KEY_LS_X, x)
            .putInt(KEY_LS_Y, y)
            .putInt(KEY_LS_W, w)
            .putInt(KEY_LS_H, h)
            .apply()
    }

    fun portraitHeight(): Int? =
        if (prefs.contains(KEY_PORTRAIT_H)) prefs.getInt(KEY_PORTRAIT_H, 210) else null

    fun savePortraitHeight(height: Int) {
        prefs.edit().putInt(KEY_PORTRAIT_H, height).apply()
    }
}
