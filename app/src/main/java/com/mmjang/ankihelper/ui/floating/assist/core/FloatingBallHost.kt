package com.mmjang.ankihelper.ui.floating.assist.core

import android.graphics.Rect
import com.mmjang.ankihelper.ui.floating.assist.FloatWindowCallback
import com.mmjang.ankihelper.ui.floating.assist.SelectionFloatWindowCallback

/**
 * 悬浮球窗口引擎的抽象。
 *
 * 当前实现为 FloatingX（FloatingXBallHost），业务层只依赖本接口。
 */
interface FloatingBallHost {
    fun open(callback: FloatWindowCallback)
    fun show()
    fun hide()
    fun dismiss()
    fun showSelection(callback: SelectionFloatWindowCallback)
    fun dismissSelection()
    fun isShowing(): Boolean

    /** 输入法窗口边界变化；null 表示键盘已收起。 */
    fun onKeyboardBoundsChanged(bounds: Rect?)
}
