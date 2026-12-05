package com.mmjang.ankihelper

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import androidx.cardview.widget.CardView
import com.mmjang.ankihelper.util.DarkModeUtils
import com.mmjang.ankihelper.widget.CustomToastPosition

class CustomToast private constructor(
    private val context: Context,
    private var message: String,
    private var title: String?,
    private var duration: Long,
    private var position: CustomToastPosition,
    private var iconResId: Int?,
    private var onDismiss: (() -> Unit)?,
    private var onClick: (() -> Unit)?
) {

    companion object {
        @Volatile
        private var instance: CustomToast? = null
        private var currentToastView: View? = null
        private var currentWindowManager: WindowManager? = null
        private var isShowing = false
        private val handler = Handler(Looper.getMainLooper())
        private var dismissRunnable: Runnable? = null
        private var currentDuration: Long = 0

        // 获取单例实例
        @JvmStatic
        fun getInstance(context: Context): CustomToast {
            return instance ?: synchronized(this) {
                instance ?: CustomToast(
                    context.applicationContext,
                    "",
                    null,
                    3000,
                    CustomToastPosition.TOP,
                    null,
                    null,
                    null
                ).also { instance = it }
            }
        }

        // 检查是否有正在显示的Toast
        @JvmStatic
        fun isShowing(): Boolean {
            return isShowing
        }

        // 强制关闭当前Toast
        @JvmStatic
        fun forceDismiss() {
            dismissInternal()
        }

        // 内部关闭方法
        @JvmStatic
        private fun dismissInternal() {
            if (!isShowing) return

            // 确保在主线程执行
            if (Looper.myLooper() != Looper.getMainLooper()) {
                Handler(Looper.getMainLooper()).post { performDismiss() }
                return
            }
            performDismiss()
        }

        @JvmStatic
        private fun performDismiss() {
            try {
                dismissRunnable?.let { handler.removeCallbacks(it) }
                removeCurrentView()
                instance?.onDismiss?.invoke()
            } catch (e: Exception) {
                e.printStackTrace()
                removeCurrentView()
            }
        }

        @JvmStatic
        private fun removeCurrentView() {
            try {
                currentToastView?.let { view ->
                    currentWindowManager?.removeView(view)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                currentToastView = null
                currentWindowManager = null
                isShowing = false
                dismissRunnable = null
                currentDuration = 0
            }
        }

        // 获取剩余显示时间
        @JvmStatic
        fun getRemainingTime(): Long {
            return currentDuration
        }
    }

//    enum class CustomToastPosition {
//        TOP, CENTER, BOTTOM, TOP_START, TOP_END, BOTTOM_START, BOTTOM_END
//    }

    fun show(
        message: String = this.message,
        title: String? = this.title,
        duration: Long = this.duration,
        position: CustomToastPosition = this.position,
        iconResId: Int? = this.iconResId,
        onDismiss: (() -> Unit)? = this.onDismiss,
        onClick: (() -> Unit)? = this.onClick
    ) {
        // 更新配置
        this.message = message
        this.title = title
        this.duration = duration
        this.position = position
        this.iconResId = iconResId
        this.onDismiss = onDismiss
        this.onClick = onClick

        // 确保在主线程执行
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { showInternal(duration, position) }
            return
        }
        showInternal(duration, position)
    }

    private fun showInternal(newDuration: Long, newPosition: CustomToastPosition) {
        try {
            if (isShowing) {
                // 如果正在显示，检查位置是否相同
                if (this.position == newPosition) {
                    // 位置相同，直接更新内容（无闪烁）
                    updateContentInternal(message, title, iconResId)
                    // 更新计时器
                    updateTimer(newDuration)
                    return
                } else {
                    // 位置不同，需要重新创建
                    removeCurrentViewImmediately()
                }
            }

            // 创建新视图
            val inflater = LayoutInflater.from(context)
            currentToastView = inflater.inflate(R.layout.custom_toast, null)

            setupView()
            setupWindowManager(newPosition)

            isShowing = true
            currentDuration = newDuration

            // 设置自动消失
            if (newDuration > 0) {
                updateTimer(newDuration)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            isShowing = false
            currentDuration = 0
        }
    }

    private fun updateTimer(newDuration: Long) {
        dismissRunnable?.let { handler.removeCallbacks(it) }
        currentDuration = newDuration

        if (newDuration > 0) {
            dismissRunnable = Runnable { dismiss() }
            handler.postDelayed(dismissRunnable!!, newDuration)
        }
    }

    private fun removeCurrentViewImmediately() {
        try {
            currentToastView?.let { view ->
                currentWindowManager?.removeView(view)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            currentToastView = null
            currentWindowManager = null
            isShowing = false
            dismissRunnable = null
            currentDuration = 0
        }
    }

    private fun setupView() {
        currentToastView?.let { view ->
            // 应用颜色
            applyColors(view)
            // 设置内容
            updateTextViewContent(view, message, title, iconResId)

            // 关闭按钮点击事件
            view.findViewById<ImageView>(R.id.btnClose).setOnClickListener {
                dismiss()
            }

            // 整体点击事件
            view.setOnClickListener {
                onClick?.invoke()
                dismiss()
            }

            // 长按显示完整内容
            view.setOnLongClickListener {
                showFullContentDialog()
                true
            }
        }
    }

    private fun applyColors(view: View) {
        val cardView = view.findViewById<CardView>(R.id.cardView)
        val tvTitle = view.findViewById<TextView>(R.id.tvTitle)
        val tvMessage = view.findViewById<TextView>(R.id.tvMessage)
        val ivIcon = view.findViewById<ImageView>(R.id.ivIcon)
        val btnClose = view.findViewById<ImageView>(R.id.btnClose)

        // 直接使用暗黑模式检测
        if (isAppDarkMode()) {
            // 暗黑模式颜色
            applyDarkColors(view)
        } else {
            // 亮色模式颜色
            applyLightColors(view)
        }
    }

    private fun applyDarkColors(view: View) {
        val cardView = view.findViewById<CardView>(R.id.cardView)
        val tvTitle = view.findViewById<TextView>(R.id.tvTitle)
        val tvMessage = view.findViewById<TextView>(R.id.tvMessage)
        val ivIcon = view.findViewById<ImageView>(R.id.ivIcon)
        val btnClose = view.findViewById<ImageView>(R.id.btnClose)

        cardView.setCardBackgroundColor(0xFF222222.toInt())
        tvTitle.setTextColor(0xFFFFFFFF.toInt())
        tvMessage.setTextColor(0xFFCCCCCC.toInt())
//        ivIcon.setColorFilter(0xFFFFFFFF.toInt())
        btnClose.setColorFilter(0xFFFFFFFF.toInt())
    }

    private fun applyLightColors(view: View) {
        val cardView = view.findViewById<CardView>(R.id.cardView)
        val tvTitle = view.findViewById<TextView>(R.id.tvTitle)
        val tvMessage = view.findViewById<TextView>(R.id.tvMessage)
        val ivIcon = view.findViewById<ImageView>(R.id.ivIcon)
        val btnClose = view.findViewById<ImageView>(R.id.btnClose)

        cardView.setCardBackgroundColor(0xFFFFFFFF.toInt())
        tvTitle.setTextColor(0xFF000000.toInt())
        tvMessage.setTextColor(0xFF666666.toInt())
//        ivIcon.setColorFilter(0xFF000000.toInt())
        btnClose.setColorFilter(0xFF000000.toInt())
    }

    // 简化的暗黑模式检测
    private fun isAppDarkMode(): Boolean {
        return try {
            // 使用 DarkModeUtils 检测 app 的暗黑模式设置
            DarkModeUtils.isDarkMode(context)
        } catch (e: Exception) {
            e.printStackTrace()
            // 如果失败，回退到系统检测
            isSystemDarkMode()
        }
    }

    private fun isSystemDarkMode(): Boolean {
        return when (context.resources?.configuration?.uiMode?.and(android.content.res.Configuration.UI_MODE_NIGHT_MASK)) {
            android.content.res.Configuration.UI_MODE_NIGHT_YES -> true
            else -> false
        }
    }

    private fun updateTextViewContent(view: View, newMessage: String, newTitle: String?, newIconResId: Int?) {
        val tvTitle = view.findViewById<TextView>(R.id.tvTitle)
        val tvMessage = view.findViewById<TextView>(R.id.tvMessage)
        val ivIcon = view.findViewById<ImageView>(R.id.ivIcon)
        val btnClose = view.findViewById<ImageView>(R.id.btnClose)

        // 处理标题文本
        newTitle?.let {
            tvTitle.text = it
        } ?: run {
            tvTitle.text = "通知"
        }

        // 处理消息文本
        tvMessage.text = newMessage

        // 设置文本显示属性
        tvTitle.isSingleLine = true
        tvTitle.ellipsize = TextUtils.TruncateAt.END
        tvMessage.maxLines = 2
        tvMessage.ellipsize = TextUtils.TruncateAt.END

        // 设置图标
        newIconResId?.let {
            ivIcon.setImageResource(it)
            // 重新应用颜色到图标
            if (isAppDarkMode()) {
//                ivIcon.setColorFilter(0xFFFFFFFF.toInt())
                btnClose.setColorFilter(0xFFFFFFFF.toInt())
            } else {
//                ivIcon.setColorFilter(0xFF000000.toInt())
                btnClose.setColorFilter(0xFF000000.toInt())
            }
        } ?: run {
            // 设置默认图标
            ivIcon.setImageResource(android.R.drawable.ic_dialog_info)
            if (isAppDarkMode()) {
//                ivIcon.setColorFilter(0xFFFFFFFF.toInt())
                btnClose.setColorFilter(0xFFFFFFFF.toInt())
            } else {
//                ivIcon.setColorFilter(0xFF000000.toInt())
                btnClose.setColorFilter(0xFF000000.toInt())
            }
        }
    }

    private fun showFullContentDialog() {
        android.widget.Toast.makeText(
            context,
            "标题: ${title ?: "无"}\n内容: $message",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }

    private fun setupWindowManager(newPosition: CustomToastPosition) {
        currentWindowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        // 获取屏幕信息
        val displayMetrics = DisplayMetrics()
        currentWindowManager?.defaultDisplay?.getMetrics(displayMetrics)
        val screenWidth = displayMetrics.widthPixels

        // 计算合适的宽度（屏幕宽度减去边距）
        val maxWidth = screenWidth - 32.dpToPx(context) // 左右各16dp边距

        val params = WindowManager.LayoutParams().apply {
            // 设置固定宽度，确保内容可见
            width = maxWidth
            height = WindowManager.LayoutParams.WRAP_CONTENT
            format = PixelFormat.TRANSLUCENT

            // 设置窗口类型
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            }

            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH

            // 设置位置
            gravity = when (newPosition) {
                CustomToastPosition.TOP -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                CustomToastPosition.CENTER -> Gravity.CENTER
                CustomToastPosition.BOTTOM -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                CustomToastPosition.TOP_START -> Gravity.TOP or Gravity.START
                CustomToastPosition.TOP_END -> Gravity.TOP or Gravity.END
                CustomToastPosition.BOTTOM_START -> Gravity.BOTTOM or Gravity.START
                CustomToastPosition.BOTTOM_END -> Gravity.BOTTOM or Gravity.END
            }

            // 设置边距
            when (newPosition) {
                CustomToastPosition.TOP_START, CustomToastPosition.BOTTOM_START -> {
                    x = 0.dpToPx(context)
                    y = if (newPosition == CustomToastPosition.TOP_START) 0.dpToPx(context) else -16.dpToPx(context)
                }
                CustomToastPosition.TOP_END, CustomToastPosition.BOTTOM_END -> {
                    x = -16.dpToPx(context)
                    y = if (newPosition == CustomToastPosition.TOP_END) 0.dpToPx(context) else -16.dpToPx(context)
                }
                else -> {
                    x = 0
                    y = when (newPosition) {
                        CustomToastPosition.TOP -> 16.dpToPx(context)
                        CustomToastPosition.BOTTOM -> -16.dpToPx(context)
                        else -> 0
                    }
                }
            }
        }

        currentWindowManager?.addView(currentToastView, params)
    }

    fun dismiss() {
        Companion.dismissInternal()
    }

    // 更新显示内容（不重置计时器）
    fun updateContent(newMessage: String, newTitle: String? = null, newIconResId: Int? = null) {
        if (!isShowing) return

        // 确保在主线程执行
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post {
                updateContentInternal(newMessage, newTitle, newIconResId)
            }
            return
        }
        updateContentInternal(newMessage, newTitle, newIconResId)
    }

    private fun updateContentInternal(newMessage: String, newTitle: String?, newIconResId: Int?) {
        // 更新内部状态
        this.message = newMessage
        newTitle?.let { this.title = it }
        newIconResId?.let { this.iconResId = it }

        // 直接更新现有视图
        currentToastView?.let { view ->
            updateTextViewContent(view, newMessage, newTitle, newIconResId)
        }
    }

    // 延长显示时间
    fun extendDuration(extraTime: Long) {
        if (!isShowing) return

        // 确保在主线程执行
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post {
                extendDurationInternal(extraTime)
            }
            return
        }
        extendDurationInternal(extraTime)
    }

    private fun extendDurationInternal(extraTime: Long) {
        dismissRunnable?.let { handler.removeCallbacks(it) }
        currentDuration += extraTime

        if (currentDuration > 0) {
            dismissRunnable = Runnable { dismiss() }
            handler.postDelayed(dismissRunnable!!, currentDuration)
        }
    }

    // 更新位置（需要重新创建视图）
    fun updatePosition(newPosition: CustomToastPosition) {
        if (!isShowing) return

        // 确保在主线程执行
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post {
                updatePositionInternal(newPosition)
            }
            return
        }
        updatePositionInternal(newPosition)
    }

    private fun updatePositionInternal(newPosition: CustomToastPosition) {
        if (this.position == newPosition) return

        this.position = newPosition
        // 位置改变需要重新创建
        showInternal(currentDuration, newPosition)
    }
}

// dp转px的扩展函数
private fun Int.dpToPx(context: Context): Int {
    val density = context.resources.displayMetrics.density
    return (this * density).toInt()
}

class Builder(private val context: Context) {
    private var message: String = ""
    private var title: String? = null
    private var duration: Long = 3000
    private var position: CustomToastPosition = CustomToastPosition.TOP
    private var iconResId: Int? = null
    private var onDismiss: (() -> Unit)? = null
    private var onClick: (() -> Unit)? = null

    fun setMessage(message: String): Builder {
        this.message = message
        return this
    }

    fun setTitle(title: String?): Builder {
        this.title = title
        return this
    }

    fun setDuration(duration: Long): Builder {
        this.duration = duration
        return this
    }

    fun setPosition(position: CustomToastPosition): Builder {
        this.position = position
        return this
    }

    fun setIcon(iconResId: Int?): Builder {
        this.iconResId = iconResId
        return this
    }

    fun setOnDismissListener(listener: () -> Unit): Builder {
        this.onDismiss = listener
        return this
    }

    fun setOnClickListener(listener: () -> Unit): Builder {
        this.onClick = listener
        return this
    }

    fun show(): CustomToast {
        val toast = CustomToast.getInstance(context)
        toast.show(message, title, duration, position, iconResId, onDismiss, onClick)
        return toast
    }
}

// 扩展函数（简化版本）
fun Context.showCustomToast(message: String): CustomToast {
    return Builder(this)
        .setMessage(message)
        .show()
}

fun Context.showCustomToast(message: String, title: String?): CustomToast {
    return Builder(this)
        .setMessage(message)
        .setTitle(title)
        .show()
}

fun Context.showCustomToast(
    message: String,
    title: String?,
    duration: Long,
    position: CustomToastPosition,
    iconResId: Int?,
    onDismiss: (() -> Unit)?,
    onClick: (() -> Unit)?
): CustomToast {
    return Builder(this)
        .setMessage(message)
        .setTitle(title)
        .setDuration(duration)
        .setPosition(position)
        .setIcon(iconResId)
        .setOnDismissListener { onDismiss?.invoke() }
        .setOnClickListener { onClick?.invoke() }
        .show()
}

fun Context.isCustomToastShowing(): Boolean {
    return CustomToast.isShowing()
}

fun Context.forceDismissCustomToast() {
    CustomToast.forceDismiss()
}

// 获取剩余时间
fun Context.getCustomToastRemainingTime(): Long {
    return CustomToast.getRemainingTime()
}

// 更新内容（不重置计时器，无闪烁）
fun Context.updateCustomToastContent(message: String, title: String? = null, iconResId: Int? = null) {
    CustomToast.getInstance(this).updateContent(message, title, iconResId)
}

// 延长显示时间
fun Context.extendCustomToastDuration(extraTime: Long) {
    CustomToast.getInstance(this).extendDuration(extraTime)
}

// 更新位置
fun Context.updateCustomToastPosition(position: CustomToastPosition) {
    CustomToast.getInstance(this).updatePosition(position)
}