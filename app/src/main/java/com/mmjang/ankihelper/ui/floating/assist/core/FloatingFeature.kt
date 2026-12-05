package com.mmjang.ankihelper.ui.floating.assist.core

import android.graphics.Rect
import com.mmjang.ankihelper.ui.floating.assist.FloatWindowCallback
import com.mmjang.ankihelper.ui.floating.assist.SelectionFloatWindowCallback

/**
 * 悬浮球可见性的唯一门面。
 *
 * 只负责窗口的显示/隐藏，不接管 Shizuku 无障碍启停，
 * 各入口原有的 Shizuku 调用继续保留在原位置。
 */
object FloatingFeature {

    private val host: FloatingBallHost
        get() = FloatingXBallHost.instance

    @JvmStatic
    fun open(callback: FloatWindowCallback) {
        host.open(callback)
    }

    @JvmStatic
    fun show() {
        host.show()
    }

    @JvmStatic
    fun hide() {
        host.hide()
    }

    @JvmStatic
    fun isShowing(): Boolean {
        return host.isShowing()
    }

    @JvmStatic
    fun dismiss() {
        host.dismiss()
    }

    @JvmStatic
    fun dismissSelection() {
        host.dismissSelection()
    }

    @JvmStatic
    fun showSelection(callback: SelectionFloatWindowCallback) {
        host.showSelection(callback)
    }

    @JvmStatic
    fun updateKeyboardBounds(bounds: Rect?) {
        host.onKeyboardBoundsChanged(bounds)
    }
}
