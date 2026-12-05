package com.mmjang.ankihelper.ui.floating.assist.core

/** 悬浮球单击/长按对应的产品动作。 */
sealed interface FloatingAction {
    data object Screenshot : FloatingAction
    data object ClipboardSearch : FloatingAction
}
