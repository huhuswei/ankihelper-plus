package com.mmjang.ankihelper.ui.floating.assist.core

import android.accessibilityservice.AccessibilityService
import android.app.PendingIntent
import android.graphics.Point
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import com.mmjang.ankihelper.MyApplication
import com.mmjang.ankihelper.data.Settings
import com.mmjang.ankihelper.ui.floating.assist.FloatWindowCallback
import com.mmjang.ankihelper.ui.floating.assist.HierarchyView
import com.mmjang.ankihelper.ui.floating.assist.SelectionFloatWindowCallback
import com.mmjang.ankihelper.util.ColorThemeUtils
import com.mmjang.ankihelper.util.Constant
import com.mmjang.ankihelper.util.ToastUtil
import com.mmjang.ankihelper.util.Trace
import kotlin.math.pow

/**
 * 拖拽划词：
 * - 第一次拖动时打开全屏选区层，并在后台解析当前窗口文本节点
 * - 拖动过程中按坐标捕获最小包含节点，交给 HierarchyView 高亮
 * - 悬停超过阈值后松手，取节点文本打开 PopupActivity
 */
class DragSelectionController(private val service: AccessibilityService) :
    FloatWindowCallback, SelectionFloatWindowCallback {

    private val settings = Settings.getInstance(MyApplication.getContext())
    private val nodeTreeReader = NodeTreeReader(service)
    private val mNodeInfos: MutableList<AccessibilityNodeInfo> = ArrayList()

    private var mLogoView: View? = null
    private var mHierarchyView: HierarchyView? = null
    private var mIsDragging = false
    private var mPrePoint = Point(0, 0)
    private var counter: Long = 0
    private var startingTime: Long = System.currentTimeMillis()
    private var dragGeneration = 0

    override fun onLogoWindowCreated(logoView: View) {
        mLogoView = logoView
    }

    override fun onSelectionWindowCreated(hierarchyView: HierarchyView) {
        mHierarchyView = hierarchyView
    }

    override fun hide(view: View) {
        if (!settings.floatBallEnable) {
            mLogoView?.visibility = View.GONE
        }
        FloatingFeature.dismissSelection()
        mIsDragging = false
        clearNodeInfos()
        mHierarchyView = null
    }

    override fun show(view: View) {
        if (settings.floatBallEnable) {
            mLogoView?.visibility = View.VISIBLE
        }
        change()
    }

    override fun touchEvent(view: View, event: MotionEvent) {
        // 拖拽/点击由悬浮球宿主处理，这里无需额外逻辑
    }

    override fun onDrag(view: View, event: MotionEvent) {
        if (!mIsDragging) {
            clearNodeInfos()
            val generation = dragGeneration
            parseRootNode(generation)
            FloatingFeature.showSelection(this)
            mIsDragging = true
        }

        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val point = Point(location[0] + view.width / 2, location[1] + view.height / 2)

        val nodeInfo = captureNode(point)
        val distance = Math.sqrt(
            (point.x - mPrePoint.x).toDouble().pow(2.0) +
                    (point.y - mPrePoint.y).toDouble().pow(2.0)
        ).toInt()

        if (distance < 4) {
            counter = (System.currentTimeMillis() - startingTime) % 9999
        } else {
            counter = 0
            startingTime = System.currentTimeMillis()
        }
        mPrePoint = point
        mHierarchyView?.setSelectedNode(nodeInfo, point, counter)

        Trace.i("couter", counter.toString())
    }

    override fun onDragEnd(view: View) {
        if (!mIsDragging) return

        try {
            val hoveringTime = settings.get(
                Settings.FLOATING_HOVERING_MILLISECOND,
                Constant.FLOATING_HOVERING_DEFAULT_TIME_MS
            )
            if (counter > hoveringTime) {
                mHierarchyView?.getSelectedNode()?.let { executeSelectNode(it) }
            }
        } catch (e: Exception) {
            Trace.e(
                "DragSelectionController",
                "onDragEnd executeSelectNode error: ${e.message}"
            )
        } finally {
            FloatingFeature.dismissSelection()
            mIsDragging = false
            clearNodeInfos()
            mHierarchyView = null
        }
    }

    fun onStopCapture() {
        if (mIsDragging) {
            FloatingFeature.dismissSelection()
            mIsDragging = false
            clearNodeInfos()
            mHierarchyView = null
        }
    }

    private fun change() {
        val logoView = mLogoView ?: return
        ColorThemeUtils.setFloatingLogo(MyApplication.getContext(), logoView, false)
        logoView.alpha = settings.floatingButtonAlpha.toFloat() / 100

        val params = logoView.layoutParams
        val size = settings.floatingButtonSize
        params.width = size
        params.height = size
        logoView.layoutParams = params
    }

    private fun captureNode(point: Point): AccessibilityNodeInfo? {
        val nodes: List<AccessibilityNodeInfo>
        synchronized(mNodeInfos) {
            nodes = ArrayList(mNodeInfos)
        }
        return nodeTreeReader.capture(nodes, point)
    }

    private fun parseRootNode(generation: Int) {
        Thread {
            val root = nodeTreeReader.latestWindowRoot() ?: return@Thread
            try {
                val nodes = nodeTreeReader.parseTextNodes(root)
                nodes.reverse()
                synchronized(mNodeInfos) {
                    if (generation != dragGeneration) {
                        nodeTreeReader.recycleAll(nodes)
                        return@synchronized
                    }
                    nodeTreeReader.recycleAll(mNodeInfos)
                    mNodeInfos.clear()
                    mNodeInfos.addAll(nodes)
                }
            } finally {
                nodeTreeReader.recycle(root)
            }
        }.start()
    }

    private fun clearNodeInfos() {
        dragGeneration++
        mHierarchyView?.setSelectedNode(null, mPrePoint, 0)
        synchronized(mNodeInfos) {
            nodeTreeReader.recycleAll(mNodeInfos)
            mNodeInfos.clear()
        }
    }

    private fun executeSelectNode(selectedNode: AccessibilityNodeInfo) {
        putTextToPopupWindow(selectedNode.text?.toString()?.trim().orEmpty())
        Trace.i("Fxservice", "performClipboardCheck")
    }

    private fun putTextToPopupWindow(text: String) {
        if (text.isEmpty()) {
            ToastUtil.show("解析失败，无法获取文本")
            return
        }

        processing(text)
        Trace.i("DragSelectionController", "performClipboardCheck $text")
    }

    private fun processing(content: String) {
        val pendingIntent = PopupIntentFactory.createPendingIntent(
            MyApplication.getContext(),
            PopupRequest.DragSelection(content),
            0,
            immutable = false
        )
        try {
            pendingIntent.send()
        } catch (e: PendingIntent.CanceledException) {
            e.printStackTrace()
        }
    }
}
