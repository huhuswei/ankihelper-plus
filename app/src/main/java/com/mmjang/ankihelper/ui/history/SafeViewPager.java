package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;

import androidx.viewpager.widget.ViewPager;

/**
 * 安全的 ViewPager：触摸事件序列异常（如触摸过程中页面被重建导致 activePointer 失效）
 * 时 ViewPager 可能抛 IllegalArgumentException("pointerIndex out of range")。
 * 这里捕获该异常避免应用崩溃，并放弃本次手势。
 */
public class SafeViewPager extends ViewPager {

    public SafeViewPager(Context context) {
        super(context);
    }

    public SafeViewPager(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        try {
            return super.onInterceptTouchEvent(ev);
        } catch (IllegalArgumentException | IllegalStateException e) {
            // pointerIndex out of range：事件序列异常，丢弃本次拦截
            return false;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        try {
            return super.onTouchEvent(ev);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return false;
        }
    }
}
