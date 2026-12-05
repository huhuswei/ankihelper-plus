package com.mmjang.ankihelper.ui.floating.assist.core

import android.accessibilityservice.AccessibilityService
import android.graphics.Point
import android.graphics.Rect
import android.text.TextUtils
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import com.mmjang.ankihelper.MyApplication
import com.mmjang.ankihelper.data.Settings
import com.mmjang.ankihelper.util.Constant
import com.mmjang.ankihelper.util.Trace

/**
 * 无障碍节点树的读取、捕获与回收。
 *
 * 所有权约定：
 * - [parseTextNodes] 返回的节点归调用方所有，调用方在结束使用时必须 [recycleAll]。
 * - [capture] 只借用节点，不负责回收。
 * - [fullText] 内部创建的临时节点在方法内回收。
 */
class NodeTreeReader(private val service: AccessibilityService) {

    private val settings = Settings.getInstance(MyApplication.getContext())

    fun latestWindowRoot(): AccessibilityNodeInfo? {
        return service.windows.lastOrNull()?.root
    }

    fun parseTextNodes(root: AccessibilityNodeInfo): MutableList<AccessibilityNodeInfo> {
        val result: MutableList<AccessibilityNodeInfo> = ArrayList()
        iterateNodes(root, result)
        return result
    }

    private fun iterateNodes(
        node: AccessibilityNodeInfo,
        result: MutableList<AccessibilityNodeInfo>
    ) {
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val keep = !TextUtils.isEmpty(child.text) || isWechatMsgNode(child)
            if (keep) {
                result.add(child)
            }
            iterateNodes(child, result)
            if (!keep) {
                recycle(child)
            }
        }
    }

    fun capture(nodes: List<AccessibilityNodeInfo>, point: Point): AccessibilityNodeInfo? {
        var targetNode: AccessibilityNodeInfo? = null
        for (item in nodes) {
            try {
                val itemRect = Rect()
                item.getBoundsInScreen(itemRect)
                if (!itemRect.contains(point.x, point.y)) {
                    continue
                }
                if (targetNode == null) {
                    targetNode = item
                } else {
                    val targetRect = Rect()
                    targetNode.getBoundsInScreen(targetRect)
                    if (itemRect.width() < targetRect.width() &&
                        itemRect.height() < targetRect.height()
                    ) {
                        targetNode = item
                    }
                }
            } catch (_: Exception) {
                // 节点已失效(stale)，跳过
            }
        }
        return targetNode
    }

    fun fullText(node: AccessibilityNodeInfo): String? {
        val text = StringBuilder()

        node.text?.toString()?.trim()?.let {
            if (it.isNotEmpty()) {
                text.append(it)
            }
        }

        val packageNames = settings.get(
            Settings.ACCESSIBILITY_PACKE_NAMES,
            Constant.ACCESSIBILITY_PACKE_NAMES
        )

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                val packageName = child.packageName?.toString() ?: ""
                if (packageName in packageNames) {
                    fullText(child)?.let { childText ->
                        if (childText.isNotEmpty()) {
                            if (text.isNotEmpty() && !childText.startsWith(' ')) {
                                text.append(" ")
                            }
                            if (text.toString() != childText) {
                                text.append(childText)
                            }
                            Trace.i("as_get_full_text_$i", text.toString())
                        }
                    }
                }
            } finally {
                recycle(child)
            }
        }

        Trace.i("as_get_full_text_final", text.toString())
        return if (text.isNotEmpty()) text.toString().trim() else null
    }

    fun recycle(node: AccessibilityNodeInfo?) {
        if (node == null) return
        try {
            @Suppress("DEPRECATION")
            node.recycle()
        } catch (_: Exception) {
            // 已回收或节点失效时忽略
        }
    }

    fun recycleAll(nodes: Collection<AccessibilityNodeInfo>) {
        nodes.forEach { recycle(it) }
    }

    companion object {
        const val PACKAGE_NAME_WECHAT = "com.tencent.mm"

        @JvmStatic
        fun isWechatMsgNode(node: AccessibilityNodeInfo): Boolean {
            val charSequence = node.contentDescription?.toString()
            val packageName = node.packageName
            val className = node.className

            if (TextUtils.isEmpty(packageName) && TextUtils.isEmpty(className)) {
                Trace.i(
                    "wechat",
                    String.format("%s %s %s", packageName ?: "", className ?: "", charSequence)
                )
            }

            return !TextUtils.isEmpty(packageName) &&
                    packageName.toString() == PACKAGE_NAME_WECHAT &&
                    !TextUtils.isEmpty(className) &&
                    className.toString() == View::class.java.canonicalName &&
                    TextUtils.isEmpty(charSequence) &&
                    node.isClickable &&
                    node.isLongClickable &&
                    node.isEnabled &&
                    !TextUtils.isEmpty(node.viewIdResourceName)
        }
    }
}
