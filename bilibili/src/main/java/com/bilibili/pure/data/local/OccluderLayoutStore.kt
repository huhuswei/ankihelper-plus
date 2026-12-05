package com.bilibili.pure.data.local

import android.content.Context
import android.content.SharedPreferences

/**
 * 字幕遮挡条的布局持久化：横屏/竖屏各记一份 (x, y, w, h)（像素）。
 *
 * 套路与 [ShadowPanelLayoutStore] 一致；读取端要按当前容器尺寸重新钳制，
 * 否则换屏幕/旋转后会停在屏幕外。
 */
object OccluderLayoutStore {
    private const val PREFS_NAME = "bili_occluder_layout"

    private const val KEY_LAND_X = "land_x"
    private const val KEY_LAND_Y = "land_y"
    private const val KEY_LAND_W = "land_w"
    private const val KEY_LAND_H = "land_h"
    private const val KEY_PORT_X = "port_x"
    private const val KEY_PORT_Y = "port_y"
    private const val KEY_PORT_W = "port_w"
    private const val KEY_PORT_H = "port_h"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    data class OccluderRect(val x: Int, val y: Int, val w: Int, val h: Int)

    fun rect(landscape: Boolean): OccluderRect? {
        val kx = if (landscape) KEY_LAND_X else KEY_PORT_X
        val ky = if (landscape) KEY_LAND_Y else KEY_PORT_Y
        val kw = if (landscape) KEY_LAND_W else KEY_PORT_W
        val kh = if (landscape) KEY_LAND_H else KEY_PORT_H
        if (!prefs.contains(kx) || !prefs.contains(ky) ||
            !prefs.contains(kw) || !prefs.contains(kh)
        ) {
            return null
        }
        return OccluderRect(
            x = prefs.getInt(kx, 0),
            y = prefs.getInt(ky, 0),
            w = prefs.getInt(kw, 0),
            h = prefs.getInt(kh, 0)
        )
    }

    fun save(landscape: Boolean, x: Int, y: Int, w: Int, h: Int) {
        val editor = prefs.edit()
        if (landscape) {
            editor.putInt(KEY_LAND_X, x).putInt(KEY_LAND_Y, y)
                .putInt(KEY_LAND_W, w).putInt(KEY_LAND_H, h)
        } else {
            editor.putInt(KEY_PORT_X, x).putInt(KEY_PORT_Y, y)
                .putInt(KEY_PORT_W, w).putInt(KEY_PORT_H, h)
        }
        editor.apply()
    }
}
