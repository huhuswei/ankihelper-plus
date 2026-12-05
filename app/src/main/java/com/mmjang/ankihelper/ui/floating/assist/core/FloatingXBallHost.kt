package com.mmjang.ankihelper.ui.floating.assist.core

import android.content.Context
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import com.mmjang.ankihelper.MyApplication
import com.mmjang.ankihelper.R
import com.mmjang.ankihelper.data.Settings
import com.mmjang.ankihelper.ui.floating.assist.FloatWindowCallback
import com.mmjang.ankihelper.ui.floating.assist.HierarchyView
import com.mmjang.ankihelper.ui.floating.assist.SelectionFloatWindowCallback
import com.mmjang.ankihelper.ui.floating.assist.ScreenUtil
import com.mmjang.ankihelper.util.ColorThemeUtils
import com.mmjang.ankihelper.util.ScreenUtils
import com.mmjang.ankihelper.util.ViewUtil
import com.petterp.floatingx.FloatingX
import com.petterp.floatingx.assist.FxAdsorbDirection
import com.petterp.floatingx.assist.FxDisplayMode
import com.petterp.floatingx.assist.FxGravity
import com.petterp.floatingx.assist.FxScopeType
import com.petterp.floatingx.assist.helper.FxAppHelper
import com.petterp.floatingx.listener.IFxConfigStorage
import com.petterp.floatingx.listener.IFxTouchListener
import com.petterp.floatingx.listener.IFxViewLifecycle
import com.petterp.floatingx.listener.control.IFxAppControl
import com.petterp.floatingx.view.FxBasicContainerView
import com.petterp.floatingx.view.FxViewHolder

/**
 * FloatingX 2.2.6 宿主。
 *
 * - 悬浮球使用 FloatingX 的 SYSTEM scope（真正的 WindowManager 窗口）
 * - 全屏划词选区层仍用独立 WindowManager，避免和浮窗库的手势/尺寸策略耦合
 */
class FloatingXBallHost private constructor() : FloatingBallHost {

    private val context: Context = MyApplication.getContext()
    private val settings = Settings.getInstance(context)
    private val actionDispatcher = ActionDispatcher()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var callback: FloatWindowCallback? = null
    private var control: IFxAppControl? = null
    private var logoView: ImageView? = null

    private var selectionView: View? = null
    private var selectionWindowManager: WindowManager? = null

    private var longClickedState = false
    private var isDragging = false
    private var pinnedHalfHidePosition: Point? = null
    private var keyboardBounds: Rect? = null
    private var keyboardRestorePosition: Point? = null
    private var saveDirectionEnabled = false
    private var suppressPositionSave = false

    private var listenerRegistered = false
    private var pinState = false
    private var autoSideState = false
    private var portraitState = true
    private var sizeState = 0
    private var halfHideState = false
    private var halfHidePercentState = 50
    private var edgeReboundState = true

    private val settingsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            val nowPin = settings.get(Settings.FLOATING_BUTTON_PIN_POSITION_ENABLE, false)
            val nowAutoSide = settings.get(Settings.FlOATING_BUTTON_AUTO_SIDE, false)
            val nowPortrait = settings.get(Settings.ORIENTATION_PORTRAIT, true)
            val nowSize = settings.floatingButtonSize
            val nowHalfHide = settings.floatingHalfHideEnable
            val nowHalfHidePercent = settings.floatingHalfHidePercent
            val nowEdgeRebound = settings.floatingEdgeReboundEnable

            if (nowPin == pinState &&
                nowAutoSide == autoSideState &&
                nowPortrait == portraitState &&
                nowSize == sizeState &&
                nowHalfHide == halfHideState &&
                nowHalfHidePercent == halfHidePercentState &&
                nowEdgeRebound == edgeReboundState
            ) {
                return@OnSharedPreferenceChangeListener
            }

            val oldPin = pinState
            val oldAutoSide = autoSideState
            val oldPortrait = portraitState
            val oldSize = sizeState
            val oldHalfHide = halfHideState
            val oldHalfHidePercent = halfHidePercentState
            val oldEdgeRebound = edgeReboundState

            pinState = nowPin
            autoSideState = nowAutoSide
            portraitState = nowPortrait
            sizeState = nowSize
            halfHideState = nowHalfHide
            halfHidePercentState = nowHalfHidePercent
            edgeReboundState = nowEdgeRebound

            if (!settings.floatBallEnable || !canDrawOverlays()) return@OnSharedPreferenceChangeListener

            // 悬浮球尚未由无障碍服务创建时，不在设置页里抢先创建
            if (control == null) return@OnSharedPreferenceChangeListener

            // 尺寸变化需要重建 WindowManager 容器；旋转沿用原来的重建逻辑
            if (nowSize != oldSize || nowPortrait != oldPortrait) {
                relaunchBall()
                return@OnSharedPreferenceChangeListener
            }

            applyRuntimeSettings(
                oldPin = oldPin,
                oldAutoSide = oldAutoSide,
                oldHalfHide = oldHalfHide,
                oldHalfHidePercent = oldHalfHidePercent,
                oldEdgeRebound = oldEdgeRebound,
                nowPin = nowPin,
                nowAutoSide = nowAutoSide,
                nowHalfHide = nowHalfHide,
                nowHalfHidePercent = nowHalfHidePercent,
                nowEdgeRebound = nowEdgeRebound
            )
        }

    override fun open(callback: FloatWindowCallback) {
        this.callback = callback
        registerSettingsListener()
        relaunchBall()
    }

    override fun show() {
        if (!canDrawOverlays()) return
        val fx = control ?: return
        fx.show()
        fx.getView()?.let { callback?.show(it) }

        if (keyboardBounds != null && !isDragging) {
            keyboardRestorePosition = intendedBasePosition()
            scheduleKeyboardAdjustment(100)
        }
    }

    override fun hide() {
        control?.hide()
        control?.getView()?.let { callback?.hide(it) }
    }

    override fun dismiss() {
        dismissSelection()
        mainHandler.removeCallbacks(keyboardAdjustRunnable)
        keyboardRestorePosition = null
        control?.cancel()
        control = null
        logoView = null
        unregisterSettingsListener()
    }

    override fun isShowing(): Boolean {
        return control?.isShow() == true
    }

    override fun onKeyboardBoundsChanged(bounds: Rect?) {
        if (keyboardBounds == bounds) return
        keyboardBounds = bounds

        if (bounds == null) {
            mainHandler.removeCallbacks(keyboardAdjustRunnable)
            val restore = keyboardRestorePosition
            keyboardRestorePosition = null
            if (!isDragging && restore != null) {
                moveWithoutSaving(restore.x.toFloat(), restore.y.toFloat())
            }
            return
        }

        if (!isShowing()) return
        if (isDragging) return
        scheduleKeyboardAdjustment(100)
    }

    private val keyboardAdjustRunnable = Runnable {
        if (!isDragging && keyboardBounds != null) {
            adjustForKeyboard()
        }
    }

    /** 等 FloatingX 的吸附动画（200ms）结束后再调整，避免被动画覆盖。 */
    private fun scheduleKeyboardAdjustment(delayMs: Long) {
        mainHandler.removeCallbacks(keyboardAdjustRunnable)
        mainHandler.postDelayed(keyboardAdjustRunnable, delayMs)
    }

    /**
     * 只有悬浮球与输入法窗口相交时才临时上移。
     * keyboardRestorePosition 始终保存“用户原本想要的位置”。
     */
    private fun adjustForKeyboard() {
        val bounds = keyboardBounds ?: return
        if (bounds.width() <= 0 || bounds.height() <= 0) return
        if (control == null) return

        val size = settings.floatingButtonSize
        val statusBarHeight = ScreenUtils.getStatusBarHeight(context)
        val baseline = keyboardRestorePosition ?: currentBallLocation()?.also {
            keyboardRestorePosition = it
        } ?: return

        // baseline 是 FloatingX 窗口坐标；键盘矩形是屏幕坐标
        val offsetY = containerScreenOffsetY()
        val screenBaselineY = baseline.y + offsetY
        val ballRect = Rect(baseline.x, screenBaselineY, baseline.x + size, screenBaselineY + size)
        if (!Rect.intersects(ballRect, bounds)) {
            moveWithoutSaving(baseline.x.toFloat(), baseline.y.toFloat())
            return
        }

        val margin = ViewUtil.dp2px(8f)
        val safeScreenY = (bounds.top - size - margin).coerceAtLeast(statusBarHeight)
        moveWithoutSaving(baseline.x.toFloat(), (safeScreenY - offsetY).toFloat())
    }

    /** FloatingX 窗口坐标与屏幕坐标在 y 方向的差值（通常是状态栏高度）。 */
    private fun containerScreenOffsetY(): Int {
        val container = control?.getManagerView() as? FxBasicContainerView ?: return 0
        val location = IntArray(2)
        container.getLocationOnScreen(location)
        return location[1] - container.currentY().toInt()
    }

    /** 键盘引起的临时移动不能写入用户位置。 */
    private fun moveWithoutSaving(x: Float, y: Float) {
        val fx = control ?: return
        val wasEnabled = saveDirectionEnabled
        if (wasEnabled) fx.configControl.setEnableSaveDirection(false)
        try {
            fx.move(x, y, false)
        } finally {
            if (wasEnabled) fx.configControl.setEnableSaveDirection(true)
        }
    }

    private fun intendedBasePosition(): Point? {
        if (isPinned() && shouldHalfHide()) {
            pinnedHalfHidePosition?.let { return it }
        }
        val stored = settings.floatingButtonPosition
        return Point(stored.x, stored.y)
    }

    override fun showSelection(callback: SelectionFloatWindowCallback) {
        if (selectionView != null) return
        if (!canDrawOverlays()) return

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = LayoutInflater.from(context)
            .inflate(R.layout.view_float_window_hierarchy, null)
        val hierarchyView = view.findViewById<HierarchyView>(R.id.hierarchy_view)

        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                dismissSelection()
            }
            true
        }

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        try {
            wm.addView(view, params)
        } catch (e: Exception) {
            e.printStackTrace()
            return
        }

        selectionView = view
        selectionWindowManager = wm
        callback.onSelectionWindowCreated(hierarchyView)
    }

    override fun dismissSelection() {
        val view = selectionView ?: return
        selectionView = null
        try {
            selectionWindowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
            // 已经移除或窗口失效时忽略
        }
        selectionWindowManager = null
    }

    private fun relaunchBall() {
        control?.cancel()
        control = null
        logoView = null
        if (!canDrawOverlays()) return
        launchBall()
        control?.show()
        control?.getView()?.let { callback?.show(it) }
        keyboardRestorePosition = null
        if (keyboardBounds != null) {
            keyboardRestorePosition = intendedBasePosition()
            scheduleKeyboardAdjustment(350)
        }
        if (shouldHalfHide() && !isPinned()) {
            // 等待窗口完成首次布局后再吸附，避免按 0 尺寸计算边界
            mainHandler.postDelayed({
                if (shouldHalfHide() && !isPinned() && !isDragging) {
                    val stored = settings.floatingButtonPosition
                    val size = settings.floatingButtonSize
                    val left = isLeftSide(stored.x.toFloat(), size)
                    val suppress = keyboardBounds != null
                    if (suppress) suppressPositionSave = true
                    try {
                        control?.configControl?.setEnableHalfHide(
                            true,
                            halfHideLibPercent(left)
                        )
                    } finally {
                        if (suppress) suppressPositionSave = false
                    }
                    if (suppress) {
                        settings.floatingButtonPosition =
                            Point(halfHideTargetX(left, size), stored.y)
                    }
                    if (keyboardBounds != null) {
                        scheduleKeyboardAdjustment(250)
                    }
                }
            }, 100)
        }
    }

    /**
     * 不重建悬浮窗，尽量只更新 Config 和位置。
     * 只有尺寸变化和屏幕旋转会走重建。
     */
    private fun applyRuntimeSettings(
        oldPin: Boolean,
        oldAutoSide: Boolean,
        oldHalfHide: Boolean,
        oldHalfHidePercent: Int,
        oldEdgeRebound: Boolean,
        nowPin: Boolean,
        nowAutoSide: Boolean,
        nowHalfHide: Boolean,
        nowHalfHidePercent: Int,
        nowEdgeRebound: Boolean
    ) {
        val fx = control ?: return
        val size = settings.floatingButtonSize

        val pinTurnedOn = nowPin && !oldPin
        // 键盘把球临时上移时，固定位置应记录键盘弹出前的原始位置
        val currentPosition = if (pinTurnedOn) {
            keyboardRestorePosition ?: currentBallLocation()
        } else null

        val wasHalfHide = oldHalfHide && oldHalfHidePercent > 0
        val isHalfHide = nowHalfHide && nowHalfHidePercent > 0
        val oldEdgeAdsorption = !oldPin && oldAutoSide && !wasHalfHide
        val newEdgeAdsorption = !nowPin && nowAutoSide && !isHalfHide

        // 键盘弹出时，配置触发的吸附不应把临时上移的 y 写回用户位置
        val suppressSaves = keyboardBounds != null
        if (suppressSaves) suppressPositionSave = true
        try {
            if (nowEdgeRebound != oldEdgeRebound) {
                fx.configControl.setEnableEdgeRebound(nowEdgeRebound)
            }

            if (isHalfHide != wasHalfHide || nowHalfHidePercent != oldHalfHidePercent) {
                if (isHalfHide) {
                    val stored = settings.floatingButtonPosition
                    val left = isLeftSide(stored.x.toFloat(), size)
                    fx.configControl.setEnableHalfHide(true, halfHideLibPercent(left))
                } else {
                    fx.configControl.setEnableHalfHide(false)
                }
            }

            if (newEdgeAdsorption != oldEdgeAdsorption) {
                fx.configControl.setEnableEdgeAdsorption(newEdgeAdsorption)
            }
        } finally {
            if (suppressSaves) suppressPositionSave = false
        }

        // 打开固定位置：用当前实际坐标覆盖保存值
        if (pinTurnedOn && currentPosition != null) {
            settings.floatingButtonPosition = Point(currentPosition.x, currentPosition.y)
        }

        val stored = settings.floatingButtonPosition
        val desiredY = stored.y

        // 非固定模式下半隐比例变化：更新基准 x，y 保持用户原始位置
        if (isHalfHide && !nowPin &&
            (isHalfHide != wasHalfHide || nowHalfHidePercent != oldHalfHidePercent)
        ) {
            val left = isLeftSide(stored.x.toFloat(), size)
            settings.floatingButtonPosition = Point(halfHideTargetX(left, size), stored.y)
        }

        if (isHalfHide && nowPin) {
            val halfHideChanged =
                isHalfHide != wasHalfHide || nowHalfHidePercent != oldHalfHidePercent

            if (pinTurnedOn && currentPosition != null) {
                // 打开固定位置时，直接使用球当前的实际坐标
                pinnedHalfHidePosition = currentPosition
            } else {
                val left = isLeftSide(stored.x.toFloat(), size)
                val targetX = if (halfHideChanged) halfHideTargetX(left, size) else stored.x
                if (targetX != stored.x) {
                    settings.floatingButtonPosition = Point(targetX, stored.y)
                }
                pinnedHalfHidePosition = Point(targetX, desiredY)
            }
        } else {
            pinnedHalfHidePosition = null
        }

        if (keyboardBounds != null && !isDragging) {
            keyboardRestorePosition = intendedBasePosition()
            scheduleKeyboardAdjustment(250)
        }
    }

    private fun launchBall() {
        val size = settings.floatingButtonSize
        val stored = settings.floatingButtonPosition
        val pin = isPinned()
        val autoSide = settings.get(Settings.FlOATING_BUTTON_AUTO_SIDE, false)
        val halfHide = shouldHalfHide()
        val edgeAdsorption = !pin && autoSide && !halfHide

        var x = stored.x
        if (autoSide && !pin && !halfHide) {
            val screenWidth = ScreenUtil.getScreenWidthPixels(context)
            x = if (x >= screenWidth / 2) screenWidth else 1
        }
        val y = stored.y

        if (halfHide && pin) {
            // 固定位置：直接使用开启固定位置时保存的实际坐标
            x = stored.x
            pinnedHalfHidePosition = Point(stored.x, y)
        } else {
            pinnedHalfHidePosition = null
        }

        val builder = FxAppHelper.builder()
            .setContext(context)
            .setTag(TAG)
            .setLayout(R.layout.layout_assist_float_window)
            .setScopeType(FxScopeType.SYSTEM)
            .setXY(x.toFloat(), y.toFloat())
            .setManagerParams(FrameLayout.LayoutParams(size, size))
            .setGravity(FxGravity.DEFAULT)
            .setDisplayMode(FxDisplayMode.Normal)
            .setEnableEdgeAdsorption(edgeAdsorption)
            .setEdgeAdsorbDirection(FxAdsorbDirection.LEFT_OR_RIGHT)
            .setEnableScrollOutsideScreen(settings.floatingEdgeReboundEnable)
            .setEnableHalfHide(halfHide)
            .setEnableAnimation(false)
            .setTouchListener(touchListener)
            .addViewLifecycle(viewLifecycle)

        saveDirectionEnabled = edgeAdsorption || halfHide
        if (saveDirectionEnabled) {
            builder.setSaveDirectionImpl(positionStorage)
        }
        if (halfHide) {
            builder.setHalfHidePercent(halfHideLibPercent(isLeftSide(x.toFloat(), size)))
        }

        control = FloatingX.install(builder.build())
    }

    private fun shouldHalfHide(): Boolean {
        return settings.floatingHalfHideEnable && settings.floatingHalfHidePercent > 0
    }

    private fun isPinned(): Boolean {
        return settings.get(Settings.FLOATING_BUTTON_PIN_POSITION_ENABLE, false)
    }

    private fun isLeftSide(x: Float, size: Int): Boolean {
        val screenWidth = ScreenUtil.getScreenWidthPixels(context)
        return when {
            x < 0f -> true
            x > screenWidth - size -> false
            else -> x + size / 2f < screenWidth / 2f
        }
    }

    /**
     * 左右两侧统一使用“隐藏比例”语义：
     * 左侧 x = -size * percent，右侧 x = screenWidth - size + size * percent。
     */
    private fun halfHideTargetX(left: Boolean, size: Int): Int {
        val screenWidth = ScreenUtil.getScreenWidthPixels(context)
        val hidden = size * settings.floatingHalfHidePercent / 100f
        return if (left) {
            (-hidden).toInt()
        } else {
            (screenWidth - size + hidden).toInt()
        }
    }

    /**
     * FloatingX 2.2.6 的右边界使用 parentW - halfWidth，
     * 因此右侧需要把“隐藏比例”换算成 (1 - percent) 才能得到正确位置。
     */
    private fun halfHideLibPercent(left: Boolean): Float {
        val percent = settings.floatingHalfHidePercent / 100f
        return if (left) percent else 1f - percent
    }

    private val positionStorage = object : IFxConfigStorage {
        override fun getX(): Float = 0f

        override fun getY(): Float = 0f

        override fun update(x: Float, y: Float) {
            if (suppressPositionSave) return
            savePosition(x, y)
        }

        override fun hasConfig(): Boolean = false

        override fun clear() {
            // 位置始终由 Settings 管理，无需额外清理
        }
    }

    private val viewLifecycle = object : IFxViewLifecycle {
        override fun initView(holder: FxViewHolder) {
            val logo = holder.getViewOrNull<ImageView>(R.id.ic_logo) ?: return
            logoView = logo

            val params = logo.layoutParams
            params.width = FrameLayout.LayoutParams.MATCH_PARENT
            params.height = FrameLayout.LayoutParams.MATCH_PARENT
            logo.layoutParams = params

            logo.setOnClickListener {
                performAction(settings.get(Settings.FLOATING_SNIP_SEARCH_SWITCH, false))
            }
            logo.setOnLongClickListener {
                performAction(!settings.get(Settings.FLOATING_SNIP_SEARCH_SWITCH, false))
                true
            }
            logo.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_UP ||
                    event.actionMasked == MotionEvent.ACTION_CANCEL
                ) {
                    resetActiveIconIfNeeded()
                }
                false
            }

            callback?.onLogoWindowCreated(logo)
            callback?.show(holder.view)
        }

        override fun attach(view: View) {
            callback?.show(view)
        }

        override fun detached(view: View) {
            callback?.hide(view)
        }
    }

    private val touchListener = object : IFxTouchListener {
        override fun onDragIng(event: MotionEvent, x: Float, y: Float) {
            if (!isDragging) {
                mainHandler.removeCallbacks(keyboardAdjustRunnable)
                keyboardRestorePosition = null
                isDragging = true
            }
            val view = control?.getView() ?: return
            callback?.onDrag(view, event)
        }

        override fun onUp() {
            isDragging = false
            val view = control?.getView() ?: return
            savePositionAfterDrag()
            if (keyboardBounds != null) {
                keyboardRestorePosition = intendedBasePosition()
                scheduleKeyboardAdjustment(250)
            }
            callback?.onDragEnd(view)
            resetActiveIconIfNeeded()
        }
    }

    private fun savePositionAfterDrag() {
        val current = currentBallLocation() ?: return
        val location = intArrayOf(current.x, current.y)

        val pin = isPinned()
        val autoSide = settings.get(Settings.FlOATING_BUTTON_AUTO_SIDE, false)
        val halfHide = shouldHalfHide()
        val screenWidth = ScreenUtil.getScreenWidthPixels(context)
        val size = settings.floatingButtonSize

        if (halfHide && pin) {
            // 固定位置 + 半隐：无论拖到哪里，松手都回到锁定的半隐位置
            val pinned = pinnedHalfHidePosition ?: return
            control?.move(pinned.x.toFloat(), pinned.y.toFloat(), false)
            return
        }

        if (halfHide) {
            // 非固定模式：按最近的一侧重新吸附，使用该侧正确的隐藏比例
            val left = isLeftSide(location[0].toFloat(), size)
            control?.configControl?.setEnableHalfHide(true, halfHideLibPercent(left))
            return
        }

        if (pin) {
            val nearEdge = location[0] <= 8 || location[0] + size >= screenWidth - 8
            val atTop = location[1] <= 8
            if (nearEdge || atTop) {
                savePosition(location[0].toFloat(), location[1].toFloat())
            } else {
                val saved = settings.floatingButtonPosition
                control?.move(saved.x.toFloat(), saved.y.toFloat(), false)
            }
        } else if (!autoSide) {
            savePosition(location[0].toFloat(), location[1].toFloat())
        }
        // autoSide 的最终吸附位置由 positionStorage 在 moveToEdge 时写入
    }

    /** 读取 FloatingX 自己的窗口坐标（与 move() 使用同一坐标系）。 */
    private fun currentBallLocation(): Point? {
        val container = control?.getManagerView() as? FxBasicContainerView ?: return null
        return Point(container.currentX().toInt(), container.currentY().toInt())
    }

    private fun savePosition(x: Float, y: Float) {
        settings.floatingButtonPosition = Point(x.toInt(), y.toInt())
    }

    private fun performAction(toggle: Boolean) {
        if (toggle) {
            actionDispatcher.dispatch(FloatingAction.ClipboardSearch)
            logoView?.let { ColorThemeUtils.setFloatingLogo(context, it, true) }
            longClickedState = true
        } else {
            actionDispatcher.dispatch(FloatingAction.Screenshot)
        }
    }

    private fun resetActiveIconIfNeeded() {
        if (!longClickedState) return
        mainHandler.postDelayed({
            logoView?.let { ColorThemeUtils.setFloatingLogo(context, it, false) }
            longClickedState = false
        }, 100)
    }

    private fun canDrawOverlays(): Boolean {
        return android.provider.Settings.canDrawOverlays(context)
    }

    private fun registerSettingsListener() {
        if (listenerRegistered) return
        pinState = settings.get(Settings.FLOATING_BUTTON_PIN_POSITION_ENABLE, false)
        autoSideState = settings.get(Settings.FlOATING_BUTTON_AUTO_SIDE, false)
        portraitState = settings.get(Settings.ORIENTATION_PORTRAIT, true)
        sizeState = settings.floatingButtonSize
        halfHideState = settings.floatingHalfHideEnable
        halfHidePercentState = settings.floatingHalfHidePercent
        edgeReboundState = settings.floatingEdgeReboundEnable
        settings.sharedPreferences.registerOnSharedPreferenceChangeListener(settingsListener)
        listenerRegistered = true
    }

    private fun unregisterSettingsListener() {
        if (!listenerRegistered) return
        settings.sharedPreferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        listenerRegistered = false
    }

    companion object {
        private const val TAG = "ankihelper_floating_ball"

        val instance: FloatingXBallHost by lazy {
            FloatingXBallHost()
        }
    }
}
