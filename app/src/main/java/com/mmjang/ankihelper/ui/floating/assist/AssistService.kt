package com.mmjang.ankihelper.ui.floating.assist

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.mmjang.ankihelper.MyApplication
import com.mmjang.ankihelper.data.Settings
import com.mmjang.ankihelper.domain.ScreenListener
import com.mmjang.ankihelper.domain.ScreenListener.ScreenStateListener
import com.mmjang.ankihelper.ui.floating.assist.core.DragSelectionController
import com.mmjang.ankihelper.ui.floating.assist.core.FloatingFeature
import com.mmjang.ankihelper.ui.floating.assist.core.SelectionEventController
import com.mmjang.ankihelper.util.ColorThemeUtils
import com.mmjang.ankihelper.util.Constant
import com.mmjang.ankihelper.util.CrashManager
import com.mmjang.ankihelper.util.Trace


/**
 * @author ueban fbzhh007@gmail.comy
 * @date 2020-01-12
 */
class AssistService : AccessibilityService() {
    private val mScreenListener: ScreenListener = ScreenListener(this)
    private var screenOrientationReceiver: BroadcastReceiver? = null
    private var settings: Settings = Settings.getInstance(MyApplication.getContext())
    private val selectionEventController by lazy { SelectionEventController(this) }
    private val dragSelectionController by lazy { DragSelectionController(this) }


    override fun onCreate() {
        ColorThemeUtils.setColorTheme(this@AssistService, Constant.StyleBaseTheme.Transparent)
        super.onCreate()
        //初始化 错误日志系统
        CrashManager.getInstance(this)
        mScreenListener.begin(object : ScreenStateListener {
            override fun onScreenOn() {
                Trace.i("AssistService", "屏幕已打开")
            }

            override fun onScreenOff() {
                Trace.i("AssistService", "屏幕已关闭")
                dragSelectionController.onStopCapture()
            }

            override fun onUserPresent() {
                Trace.i("AssistService", "屏幕已解锁")
            }
        })
        screenOrientationReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_CONFIGURATION_CHANGED) {
                    settings.put(Settings.ORIENTATION_PORTRAIT,
                        context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                    )
                }
            }
        }

        val filter = IntentFilter()
        filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        registerReceiver(screenOrientationReceiver, filter)
    }

    override fun onDestroy() {
        super.onDestroy()
        if(screenOrientationReceiver != null) {
            unregisterReceiver(screenOrientationReceiver);
            screenOrientationReceiver = null;
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()

        Trace.i("Assis", "connected")
        if (android.provider.Settings.canDrawOverlays(MyApplication.getContext())) {
            if (!FloatingFeature.isShowing()) {
                FloatingFeature.open(dragSelectionController)
                FloatingFeature.show()
                if(!settings.floatBallEnable)
                    FloatingFeature.hide()
            }
        }
        notifyKeyboardBounds()
    }

    override fun onInterrupt() {
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // 输入法窗口出现/消失：悬浮球隐藏时也需要更新，供重新显示时判断遮挡
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            notifyKeyboardBounds()
            return
        }

        // Check if the floating ball feature is enabled and if the assistive float window is showing
        if (!settings.floatBallEnable ||
            !FloatingFeature.isShowing()) {
            // Stop capturing if conditions are not met
            dragSelectionController.onStopCapture()
            return
        }

        // Return if the package name of the event is empty
        if (TextUtils.isEmpty(event.packageName)) {
            return
        }

        val className = event.className.toString().lowercase()
        val packname = event.packageName.toString().lowercase()
        val PackageNames = settings.get(Settings.ACCESSIBILITY_PACKE_NAMES, Constant.ACCESSIBILITY_PACKE_NAMES).split("\n").toSet()

        Trace.i("onAccessibilityEvent", "package-class" + packname + " " +className)

        if ( (
            packname == "com.mmjang.ankihelper" ||
            packname == "com.android.systemui")
            && className == "android.widget.framelayout"
        ) {
            return
        }

        // 只处理划词事件；键盘弹出不再影响悬浮球位置
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            // 弹窗内不弹划词 Toast
            if (MyApplication.popupInForeground) return

            // 允许应用自身（如历史卡片）也触发划词，其他包仍需在配置列表内
            if (className == "android.widget.edittext"
                || (packname != Constant.ANKIHELPER_PACKAGE_NAME && packname !in PackageNames)) return

            selectionEventController.handle(event)
        }
    }

    private fun notifyKeyboardBounds() {
        val rect = Rect()
        var keyboardBounds: Rect? = null
        for (window in windows) {
            if (window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                window.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    keyboardBounds = Rect(rect)
                    break
                }
            }
        }
        FloatingFeature.updateKeyboardBounds(keyboardBounds)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (android.provider.Settings.canDrawOverlays(MyApplication.getContext())) {
            FloatingFeature.dismiss()
            FloatingFeature.dismissSelection()
        }
        Trace.i("AssistService", "onUnbind!")
        return super.onUnbind(intent)
    }
}
