package com.mmjang.ankihelper.util;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.ScrollView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.widget.ImageViewCompat;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.ui.floating.assist.core.FloatingFeature;

import java.util.HashSet;
import java.util.Set;

/**
 * @ProjectName: ankihelper
 * @Package: com.mmjang.ankihelper.util
 * @ClassName: ThemeUtils
 * @Description: java类作用描述
 * @Author: ss
 * @CreateDate: 2022/10/26 10:42 PM
 * @UpdateUser: 更新者
 * @UpdateDate: 2022/10/26 10:42 PM
 * @UpdateRemark: 更新说明
 * @Version: 1.0
 */
public class ColorThemeUtils {

    /**
     * 主题资源查找表：行 = 颜色（ThemeColor 顺序），列 = StyleBaseTheme 顺序。
     * 静态主题保证 ?attr/colorPrimary 等编译期正确解析，覆盖所有控件与对话框。
     */
    private static final int[][] THEME_RES = new int[][]{
            // Green
            {R.style.AppTheme, R.style.AppThemeNoActionBar, R.style.Transparent,
                    R.style.BigBangTheme, R.style.ScreenCaptureTheme, R.style.CustomDicTheme, R.style.AndroidFilePickerTheme},
            // Blue
            {R.style.AppThemeBlue, R.style.AppThemeBlueNoActionBar, R.style.TransparentBlue,
                    R.style.BigBangThemeBlue, R.style.ScreenCaptureThemeBlue, R.style.CustomDicThemeBlue, R.style.AndroidFilePickerThemeBlue},
            // Pink
            {R.style.AppThemePink, R.style.AppThemePinkNoActionBar, R.style.TransparentPink,
                    R.style.BigBangThemePink, R.style.ScreenCaptureThemePink, R.style.CustomDicThemePink, R.style.AndroidFilePickerThemePink},
            // Red
            {R.style.AppThemeRed, R.style.AppThemeRedNoActionBar, R.style.TransparentRed,
                    R.style.BigBangThemeRed, R.style.ScreenCaptureThemeRed, R.style.CustomDicThemeRed, R.style.AndroidFilePickerThemeRed},
            // Orange
            {R.style.AppThemeOrange, R.style.AppThemeOrangeNoActionBar, R.style.TransparentOrange,
                    R.style.BigBangThemeOrange, R.style.ScreenCaptureThemeOrange, R.style.CustomDicThemeOrange, R.style.AndroidFilePickerThemeOrange},
            // Teal
            {R.style.AppThemeTeal, R.style.AppThemeTealNoActionBar, R.style.TransparentTeal,
                    R.style.BigBangThemeTeal, R.style.ScreenCaptureThemeTeal, R.style.CustomDicThemeTeal, R.style.AndroidFilePickerThemeTeal},
            // Indigo
            {R.style.AppThemeIndigo, R.style.AppThemeIndigoNoActionBar, R.style.TransparentIndigo,
                    R.style.BigBangThemeIndigo, R.style.ScreenCaptureThemeIndigo, R.style.CustomDicThemeIndigo, R.style.AndroidFilePickerThemeIndigo},
            // Purple
            {R.style.AppThemePurple, R.style.AppThemePurpleNoActionBar, R.style.TransparentPurple,
                    R.style.BigBangThemePurple, R.style.ScreenCaptureThemePurple, R.style.CustomDicThemePurple, R.style.AndroidFilePickerThemePurple},
            // Cyan
            {R.style.AppThemeCyan, R.style.AppThemeCyanNoActionBar, R.style.TransparentCyan,
                    R.style.BigBangThemeCyan, R.style.ScreenCaptureThemeCyan, R.style.CustomDicThemeCyan, R.style.AndroidFilePickerThemeCyan},
            // Light Blue
            {R.style.AppThemeLightBlue, R.style.AppThemeLightBlueNoActionBar, R.style.TransparentLightBlue,
                    R.style.BigBangThemeLightBlue, R.style.ScreenCaptureThemeLightBlue, R.style.CustomDicThemeLightBlue, R.style.AndroidFilePickerThemeLightBlue},
            // Amber
            {R.style.AppThemeAmber, R.style.AppThemeAmberNoActionBar, R.style.TransparentAmber,
                    R.style.BigBangThemeAmber, R.style.ScreenCaptureThemeAmber, R.style.CustomDicThemeAmber, R.style.AndroidFilePickerThemeAmber},
            // Lime
            {R.style.AppThemeLime, R.style.AppThemeLimeNoActionBar, R.style.TransparentLime,
                    R.style.BigBangThemeLime, R.style.ScreenCaptureThemeLime, R.style.CustomDicThemeLime, R.style.AndroidFilePickerThemeLime},
            // Deep Orange
            {R.style.AppThemeDeepOrange, R.style.AppThemeDeepOrangeNoActionBar, R.style.TransparentDeepOrange,
                    R.style.BigBangThemeDeepOrange, R.style.ScreenCaptureThemeDeepOrange, R.style.CustomDicThemeDeepOrange, R.style.AndroidFilePickerThemeDeepOrange},
            // Brown
            {R.style.AppThemeBrown, R.style.AppThemeBrownNoActionBar, R.style.TransparentBrown,
                    R.style.BigBangThemeBrown, R.style.ScreenCaptureThemeBrown, R.style.CustomDicThemeBrown, R.style.AndroidFilePickerThemeBrown},
            // Blue Grey
            {R.style.AppThemeBlueGrey, R.style.AppThemeBlueGreyNoActionBar, R.style.TransparentBlueGrey,
                    R.style.BigBangThemeBlueGrey, R.style.ScreenCaptureThemeBlueGrey, R.style.CustomDicThemeBlueGrey, R.style.AndroidFilePickerThemeBlueGrey},
            // Light Green
            {R.style.AppThemeLightGreen, R.style.AppThemeLightGreenNoActionBar, R.style.TransparentLightGreen,
                    R.style.BigBangThemeLightGreen, R.style.ScreenCaptureThemeLightGreen, R.style.CustomDicThemeLightGreen, R.style.AndroidFilePickerThemeLightGreen},
            // Ink (墨水屏)
            {R.style.AppThemeInk, R.style.AppThemeInkNoActionBar, R.style.TransparentInk,
                    R.style.BigBangThemeInk, R.style.ScreenCaptureThemeInk, R.style.CustomDicThemeInk, R.style.AndroidFilePickerThemeInk},
    };

    /**
     * 色块对话框的显示顺序：按渐变（色相）排列。
     * 注意保持 ThemeColor 枚举顺序不变（兼容已保存的索引），仅在此调整展示顺序。
     */
    private static final Constant.ThemeColor[] THEME_DISPLAY_ORDER = new Constant.ThemeColor[]{
            Constant.ThemeColor.THEME_COLOR_RED,
            Constant.ThemeColor.THEME_COLOR_DEEP_ORANGE,
            Constant.ThemeColor.THEME_COLOR_ORANGE,
            Constant.ThemeColor.THEME_COLOR_AMBER,
            Constant.ThemeColor.THEME_COLOR_LIME,
            Constant.ThemeColor.THEME_COLOR_LIGHT_GREEN,
            Constant.ThemeColor.THEME_COLOR_GREEN,
            Constant.ThemeColor.THEME_COLOR_TEAL,
            Constant.ThemeColor.THEME_COLOR_CYAN,
            Constant.ThemeColor.THEME_COLOR_LIGHT_BLUE,
            Constant.ThemeColor.THEME_COLOR_BLUE,
            Constant.ThemeColor.THEME_COLOR_INDIGO,
            Constant.ThemeColor.THEME_COLOR_PURPLE,
            Constant.ThemeColor.THEME_COLOR_PINK,
            Constant.ThemeColor.THEME_COLOR_BROWN,
            Constant.ThemeColor.THEME_COLOR_BLUE_GREY,
            Constant.ThemeColor.THEME_COLOR_INK,
    };

    /** 切换主题后需要重新打开主题对话框（用于多次切换对比）。 */
    private static boolean sReopenThemeDialog = false;

    /**
     * 消费"重新打开主题对话框"标记。Activity 重建后调用，返回 true 则应重新弹出对话框。
     */
    public static boolean consumeReopenThemeDialog() {
        boolean reopen = sReopenThemeDialog;
        sReopenThemeDialog = false;
        return reopen;
    }

    public static void initColorTheme(Context activityContext) {
        setColorTheme(activityContext, Constant.StyleBaseTheme.AppTheme);
    }

    public static void setColorTheme(Context activityContext, Constant.StyleBaseTheme style) {
        Settings settings = Settings.getInstance(activityContext);
        int index = settings.get(Settings.THEME_COLOR_INDEX, 0);
        Constant.ThemeColor color = Constant.ThemeColor.values()[index];
        activityContext.setTheme(themeRes(style, color));
        // 图标运行时着色（共享基础图标按激活主题主色 tint）
        applyThemeColors(activityContext);
    }

    public static int getColorTheme(Context activityContext, Constant.StyleBaseTheme style) {
        Settings settings = Settings.getInstance(activityContext);
        int index = settings.get(Settings.THEME_COLOR_INDEX, 0);
        Constant.ThemeColor color = Constant.ThemeColor.values()[index];
        return themeRes(style, color);
    }

    private static int themeRes(Constant.StyleBaseTheme style, Constant.ThemeColor color) {
        return THEME_RES[color.ordinal()][style.ordinal()];
    }

    public static void setFloatingLogo(Context activityContext, View v, boolean toActive) {
        Settings settings = Settings.getInstance(activityContext);
        int index = settings.get(Settings.THEME_COLOR_INDEX, 0);
        Constant.ThemeColor color = Constant.ThemeColor.values()[index];
        ViewGroup.LayoutParams params = v.getLayoutParams();
        params.height = settings.getFloatingButtonSize();
        params.width = settings.getFloatingButtonSize();
        v.setLayoutParams(params);
        v.setAlpha(settings.getFloatingButtonAlpha()/100f);

        switch (color) {
            case THEME_COLOR_GREEN:
                v.setBackgroundResource(R.drawable.floating);
                break;
            case THEME_COLOR_BLUE:
                v.setBackgroundResource(R.drawable.floating_blue);
                break;
            case THEME_COLOR_PINK:
                v.setBackgroundResource(R.drawable.floating_windbell);
                break;
            case THEME_COLOR_RED:
                v.setBackgroundResource(R.drawable.floating_red);
                break;
            case THEME_COLOR_ORANGE:
                v.setBackgroundResource(R.drawable.floating_orange);
                break;
            case THEME_COLOR_TEAL:
                v.setBackgroundResource(R.drawable.floating_teal);
                break;
            case THEME_COLOR_INDIGO:
                v.setBackgroundResource(R.drawable.floating_indigo);
                break;
            case THEME_COLOR_PURPLE:
                v.setBackgroundResource(R.drawable.floating_purple);
                break;
            case THEME_COLOR_CYAN:
                v.setBackgroundResource(R.drawable.floating_cyan);
                break;
            case THEME_COLOR_LIGHT_BLUE:
                v.setBackgroundResource(R.drawable.floating_lightblue);
                break;
            case THEME_COLOR_AMBER:
                v.setBackgroundResource(R.drawable.floating_amber);
                break;
            case THEME_COLOR_LIME:
                v.setBackgroundResource(R.drawable.floating_lime);
                break;
            case THEME_COLOR_DEEP_ORANGE:
                v.setBackgroundResource(R.drawable.floating_deeporange);
                break;
            case THEME_COLOR_BROWN:
                v.setBackgroundResource(R.drawable.floating_brown);
                break;
            case THEME_COLOR_BLUE_GREY:
                v.setBackgroundResource(R.drawable.floating_bluegrey);
                break;
            case THEME_COLOR_LIGHT_GREEN:
                v.setBackgroundResource(R.drawable.floating_lightgreen);
                break;
            case THEME_COLOR_INK:
                v.setBackgroundResource(R.drawable.floating_ink);
                break;
        }
    }

    public static void themeSettingDialog(Context activityContext) {
        Settings settings = Settings.getInstance(activityContext);
        final int checkedIndex = settings.get(Settings.THEME_COLOR_INDEX, 0);

        Constant.ThemeColor[] colors = THEME_DISPLAY_ORDER;
        final int cellSize = dp2px(activityContext, 48);
        final int ringSize = dp2px(activityContext, 44);
        final int selectedSwatchSize = dp2px(activityContext, 34);
        final int unselectedSwatchSize = dp2px(activityContext, 28);
        final int cornerRadius = dp2px(activityContext, 8);
        final int cellMargin = dp2px(activityContext, 1);

        // 动态列数：按屏幕宽度计算，平板上自动增多列，避免布局死板
        int screenWidthDp = activityContext.getResources().getConfiguration().screenWidthDp;
        int pitchDp = 48 + 2; // 格子 48dp + 左右间距 1dp×2
        int columns = Math.max(3, (screenWidthDp - 56) / pitchDp);
        columns = Math.min(columns, 12);

        GridLayout grid = new GridLayout(activityContext);
        grid.setColumnCount(columns);
        grid.setPadding(dp2px(activityContext, 6), dp2px(activityContext, 10),
                dp2px(activityContext, 6), dp2px(activityContext, 10));

        for (int i = 0; i < colors.length; i++) {
            Constant.ThemeColor themeColor = colors[i];
            final int index = themeColor.ordinal(); // 保存到设置中的枚举索引
            final boolean selected = (index == checkedIndex);
            final int primary = getPresetPrimaryColor(activityContext, themeColor);

            FrameLayout cell = new FrameLayout(activityContext);

            // 选中描边：比色块大一圈、留间隙，不与色块贴合
            if (selected) {
                GradientDrawable ring = new GradientDrawable();
                ring.setShape(GradientDrawable.RECTANGLE);
                ring.setCornerRadius(cornerRadius);
                ring.setColor(Color.TRANSPARENT);
                ring.setStroke(dp2px(activityContext, 2), 0xFF444444);
                View ringView = new View(activityContext);
                ringView.setBackground(ring);
                FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(ringSize, ringSize);
                ringLp.gravity = Gravity.CENTER;
                cell.addView(ringView, ringLp);
            }

            // 色块（圆角方形）：选中的更大
            GradientDrawable block = new GradientDrawable();
            block.setShape(GradientDrawable.RECTANGLE);
            block.setCornerRadius(cornerRadius);
            block.setColor(primary);
            View swatch = new View(activityContext);
            swatch.setBackground(block);
            int swatchSize = selected ? selectedSwatchSize : unselectedSwatchSize;
            FrameLayout.LayoutParams swatchLp = new FrameLayout.LayoutParams(swatchSize, swatchSize);
            swatchLp.gravity = Gravity.CENTER;
            cell.addView(swatch, swatchLp);

            cell.setOnClickListener(v -> {
                settings.put(Settings.THEME_COLOR_INDEX, index);
                sReopenThemeDialog = true;
                ((Activity) activityContext).recreate();
                if (settings.getFloatBallEnable() && android.provider.Settings.canDrawOverlays(activityContext.getApplicationContext())) {
                    FloatingFeature.show();
                }
            });

            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cellSize;
            lp.height = cellSize;
            lp.setMargins(cellMargin, cellMargin, cellMargin, cellMargin);
            grid.addView(cell, lp);
        }

        ScrollView scrollView = new ScrollView(activityContext);
        scrollView.addView(grid);

        AlertDialog.Builder dialog = new AlertDialog.Builder(activityContext);
        dialog.setTitle(R.string.str_color_theme_q);
        dialog.setView(scrollView);
        dialog.setNegativeButton(R.string.str_cancel, null);
        dialog.show();
    }

    private static int dp2px(Context context, int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * 获取指定预设主题的主色。
     */
    private static int getPresetPrimaryColor(Context context, Constant.ThemeColor color) {
        switch (color) {
            case THEME_COLOR_BLUE:
                return ContextCompat.getColor(context, R.color.colorPrimaryBlue);
            case THEME_COLOR_PINK:
                return ContextCompat.getColor(context, R.color.colorPrimaryPink);
            case THEME_COLOR_RED:
                return ContextCompat.getColor(context, R.color.colorPrimaryRed);
            case THEME_COLOR_ORANGE:
                return ContextCompat.getColor(context, R.color.colorPrimaryOrange);
            case THEME_COLOR_TEAL:
                return ContextCompat.getColor(context, R.color.colorPrimaryTeal);
            case THEME_COLOR_INDIGO:
                return ContextCompat.getColor(context, R.color.colorPrimaryIndigo);
            case THEME_COLOR_PURPLE:
                return ContextCompat.getColor(context, R.color.colorPrimaryPurple);
            case THEME_COLOR_CYAN:
                return ContextCompat.getColor(context, R.color.colorPrimaryCyan);
            case THEME_COLOR_LIGHT_BLUE:
                return ContextCompat.getColor(context, R.color.colorPrimaryLightBlue);
            case THEME_COLOR_AMBER:
                return ContextCompat.getColor(context, R.color.colorPrimaryAmber);
            case THEME_COLOR_LIME:
                return ContextCompat.getColor(context, R.color.colorPrimaryLime);
            case THEME_COLOR_DEEP_ORANGE:
                return ContextCompat.getColor(context, R.color.colorPrimaryDeepOrange);
            case THEME_COLOR_BROWN:
                return ContextCompat.getColor(context, R.color.colorPrimaryBrown);
            case THEME_COLOR_BLUE_GREY:
                return ContextCompat.getColor(context, R.color.colorPrimaryBlueGrey);
            case THEME_COLOR_LIGHT_GREEN:
                return ContextCompat.getColor(context, R.color.colorPrimaryLightGreen);
            case THEME_COLOR_INK:
                return ContextCompat.getColor(context, R.color.colorPrimaryInk);
            case THEME_COLOR_GREEN:
            default:
                return ContextCompat.getColor(context, R.color.colorPrimary);
        }
    }

    /**
     * 统一应用图标着色。用 Handler 延迟到 onCreate/setContentView 之后执行。
     */
    private static void applyThemeColors(Context context) {
        if (!(context instanceof Activity)) {
            return;
        }
        final int primary = getActivePrimaryColor(context);
        final int iconTint = ThemeColors.iconTint(primary);
        final Activity activity = (Activity) context;

        new Handler(Looper.getMainLooper()).post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            tintThemeIcons(activity, iconTint);
        });
    }

    /**
     * 获取当前激活主题的主色（预设色）。
     */
    public static int getActivePrimaryColor(Context context) {
        Settings settings = Settings.getInstance(context);
        int index = settings.get(Settings.THEME_COLOR_INDEX, 0);
        return getPresetPrimaryColor(context, Constant.ThemeColor.values()[index]);
    }

    /**
     * 设置翻译按钮图标：正常/等待态随主题着色，完成态保持 @drawable/icon_translate_done 原样。
     */
    public static void setTranslateButtonIcon(ImageView imageView, int attrResId) {
        int resId = Utils.getResIdFromAttribute(imageView.getContext(), attrResId);
        imageView.setImageResource(resId);
        if (resId == R.drawable.icon_translate_done) {
            ImageViewCompat.setImageTintList(imageView, null);
        } else {
            int primary = getActivePrimaryColor(imageView.getContext());
            ImageViewCompat.setImageTintList(imageView, ColorStateList.valueOf(ThemeColors.iconTint(primary)));
        }
    }

    /**
     * 静态主题已自动覆盖对话框颜色（对话框继承 Activity 主题）。
     * 保留空实现以兼容既有调用，无实际逻辑。
     */
    public static void applyThemeToDialog(Dialog dialog) {
        // no-op
    }

    /** 需要随主题色着色的基础图标资源 id。 */
    private static final int[] TINTABLE_ICONS = new int[]{
            R.drawable.icon_scroll_top,
            R.drawable.icon_scroll_bottom,
            R.drawable.ic_ali_share,
            R.drawable.icon_translate_normal,
            R.drawable.icon_translate_wait,
            R.drawable.ic_ali_arrow_up,
            R.drawable.ic_ali_arrow_down,
            R.drawable.ic_ali_note,
            R.drawable.ic_ali_tag,
            R.drawable.ic_ali_translate,
            R.drawable.ic_ali_copy,
            R.drawable.ic_ali_play,
            R.drawable.ic_set_dict,
            R.drawable.ic_ali_add,
            R.drawable.ic_ali_search,
    };

    private static Set<Drawable.ConstantState> sTintableStates;

    private static void tintThemeIcons(Activity activity, int tint) {
        if (sTintableStates == null) {
            sTintableStates = buildTintableIconStates(activity);
        }
        if (sTintableStates.isEmpty()) {
            return;
        }
        ColorStateList tintList = ColorStateList.valueOf(tint);
        tintIconViews(activity.getWindow().getDecorView(), tintList);
    }

    private static Set<Drawable.ConstantState> buildTintableIconStates(Context context) {
        Set<Drawable.ConstantState> states = new HashSet<>();
        for (int resId : TINTABLE_ICONS) {
            Drawable d = ContextCompat.getDrawable(context, resId);
            if (d != null && d.getConstantState() != null) {
                states.add(d.getConstantState());
            }
        }
        return states;
    }

    private static void tintIconViews(View view, ColorStateList tint) {
        if (view instanceof ImageView) {
            Drawable d = ((ImageView) view).getDrawable();
            if (d != null && d.getConstantState() != null && sTintableStates.contains(d.getConstantState())) {
                ImageViewCompat.setImageTintList((ImageView) view, tint);
            }
        }
        Drawable bg = view.getBackground();
        if (bg != null && bg.getConstantState() != null && sTintableStates.contains(bg.getConstantState())) {
            DrawableCompat.setTint(bg.mutate(), tint.getDefaultColor());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintIconViews(group.getChildAt(i), tint);
            }
        }
    }

    public static int getThemeColor(Context context, int attrResId) {
        TypedValue typedValue = new TypedValue();
        TypedArray a = context.obtainStyledAttributes(typedValue.data, new int[]{attrResId});
        int color = a.getColor(0, 0);
        a.recycle();
        return color;
    }

    public static int[] getThemeColors(Context context, Constant.StyleBaseTheme style) {
        int themeResId = getColorTheme(context, style);
        Context themedContext = new ContextThemeWrapper(context, themeResId);

        TypedArray ta = themedContext.obtainStyledAttributes(new int[]{
                android.R.attr.colorBackground,
                android.R.attr.textColorPrimary,
                android.R.attr.textColorSecondary,
                android.R.attr.colorControlNormal
        });

        int[] colors = new int[4];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = ta.getColor(i, 0xFF000000);
        }
        ta.recycle();

        return colors;
    }
}
