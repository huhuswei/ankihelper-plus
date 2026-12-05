package com.mmjang.ankihelper.util;

import android.graphics.Color;

import androidx.core.graphics.ColorUtils;

/**
 * 以主色为基础计算主题派生颜色的工具类。
 * 所有方法入参为 ARGB 主色，输出为 ARGB 颜色。
 */
public class ThemeColors {

    private ThemeColors() {
    }

    /** 状态栏用：主色在 HSV 空间压暗。 */
    public static int primaryDark(int primary) {
        return darken(primary, 0.85f);
    }

    /** 强调色：主色向白色方向变浅（与现有预设主题的 accent 均为"主色变浅"一致）。 */
    public static int accent(int primary) {
        return ColorUtils.blendARGB(primary, Color.WHITE, 0.2f);
    }

    /** 底部栏背景：主色与浅中性色混合。 */
    public static int footerBackground(int primary) {
        return ColorUtils.blendARGB(primary, 0xFFE0E0E0, 0.75f);
    }

    /** 底部栏按下色：主色向白色混合。 */
    public static int footerPressed(int primary) {
        return ColorUtils.blendARGB(primary, Color.WHITE, 0.45f);
    }

    /** 弹窗背景：主色与白混色 0.85 后置 alpha 0x9A。 */
    public static int popupBackground(int primary) {
        int light = ColorUtils.blendARGB(primary, Color.WHITE, 0.85f);
        return (light & 0x00FFFFFF) | 0x9A000000;
    }

    /** 按钮按下色：主色置 alpha 0x4D。 */
    public static int btnDown(int primary) {
        return (primary & 0x00FFFFFF) | 0x4D000000;
    }

    /** 图标色：主色去饱和并压暗，得到适合浅色背景的柔和主色系图标色。 */
    public static int iconTint(int primary) {
        float[] hsl = new float[3];
        ColorUtils.RGBToHSL(Color.red(primary), Color.green(primary), Color.blue(primary), hsl);
        hsl[1] = Math.min(hsl[1], 0.40f);
        hsl[2] = Math.max(0.35f, Math.min(0.45f, hsl[2]));
        return ColorUtils.HSLToColor(hsl);
    }

    private static int darken(int color, float factor) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] = Math.max(0f, Math.min(1f, hsv[2] * factor));
        return Color.HSVToColor(hsv);
    }
}
