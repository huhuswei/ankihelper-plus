package com.bilibili.pure.ui.player

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ContextThemeWrapper
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import com.bilibili.pure.R
import com.bilibili.pure.data.model.QualityOption
import com.bilibili.pure.data.model.SubtitleTrack
import com.bilibili.pure.data.model.sameTrack
import androidx.media3.ui.PlayerView
import com.bilibili.pure.util.shortenModelDisplayName

class PlayerControlBar(
    private val onQualitySelected: (QualityOption) -> Unit,
    private val onSubtitleSelected: (SubtitleTrack?) -> Unit,
    private val onShadowingToggled: () -> Unit = {},
    private val onOccluderClicked: () -> Unit = {},
    private val onGenerateSubtitle: () -> Unit = {},
    private val onImportSubtitle: () -> Unit = {},
    private val onExportSubtitle: () -> Unit = {},
    private val onManageLocalSubtitles: () -> Unit = {},
    private val onToggleRealtimeSubtitles: () -> Unit = {},
    private val onDownloadOnlineSubtitle: () -> Unit = {}
) {
    private var speedCtl: SpeedController? = null

    private var speedButton: TextView? = null
    private var qualityButton: TextView? = null
    private var subtitleButton: TextView? = null
    private var shadowingButton: TextView? = null
    private var occluderButton: TextView? = null

    private var currentSpeed = 1.0f
    private var currentQuality: QualityOption? = null
    private var availableQualities: List<QualityOption> = emptyList()
    private var availableSubtitles: List<SubtitleTrack> = emptyList()
    private var currentSubtitle: SubtitleTrack? = null
    private var subtitleEnabled: Boolean = false
    private var shadowingEnabled: Boolean = false
    private var canGenerateLocal: Boolean = false
    private var canExportLocal: Boolean = false
    private var hasLocalSubtitles: Boolean = false
    private var realtimeEnabled: Boolean = false
    private var hasOnlineSubtitles: Boolean = false

    fun attach(ctx: Context, playerView: PlayerView, speedCtl: SpeedController) {
        this.speedCtl = speedCtl

        val settingsId = ctx.resources.getIdentifier("exo_settings", "id", ctx.packageName)
        if (settingsId == 0) return

        val settingsView = playerView.findViewById<View>(settingsId)
        val row = settingsView?.parent as? ViewGroup ?: return

        // PlayerView 会因切 P/重新加载被销毁重建，此时必须把按钮从旧 row 迁到新 row，
        // 否则按钮会停留在已从窗口移除的旧 PlayerView 上，导致控制栏按钮消失。
        subtitleButton = (subtitleButton ?: createSubtitleButton(ctx)).also {
            (it.parent as? ViewGroup)?.removeView(it)
            row.addView(it, 0)
        }
        speedButton = (speedButton ?: createSpeedButton(ctx)).also {
            (it.parent as? ViewGroup)?.removeView(it)
            row.addView(it, 0)
        }
        qualityButton = (qualityButton ?: createQualityButton(ctx)).also {
            (it.parent as? ViewGroup)?.removeView(it)
            row.addView(it, 0)
        }
        shadowingButton = (shadowingButton ?: createShadowingButton(ctx)).also {
            (it.parent as? ViewGroup)?.removeView(it)
            row.addView(it, 0)
        }
        occluderButton = (occluderButton ?: createOccluderButton(ctx)).also {
            (it.parent as? ViewGroup)?.removeView(it)
            row.addView(it, 0)
        }
    }

    fun update(
        newSpeed: Float,
        newQuality: QualityOption?,
        newQualities: List<QualityOption>,
        newSubtitles: List<SubtitleTrack>,
        newCurrentSubtitle: SubtitleTrack?,
        newSubtitleEnabled: Boolean,
        newShadowingEnabled: Boolean = false,
        newCanGenerateLocal: Boolean = false,
        newCanExportLocal: Boolean = false,
        newHasLocalSubtitles: Boolean = false,
        newRealtimeEnabled: Boolean = false,
        newHasOnlineSubtitles: Boolean = false
    ) {
        currentSpeed = newSpeed
        currentQuality = newQuality
        availableQualities = newQualities
        availableSubtitles = newSubtitles
        currentSubtitle = newCurrentSubtitle
        subtitleEnabled = newSubtitleEnabled
        shadowingEnabled = newShadowingEnabled
        canGenerateLocal = newCanGenerateLocal
        canExportLocal = newCanExportLocal
        hasLocalSubtitles = newHasLocalSubtitles
        realtimeEnabled = newRealtimeEnabled
        hasOnlineSubtitles = newHasOnlineSubtitles

        speedButton?.text = "%.1fx".format(currentSpeed)

        val qb = qualityButton ?: return
        qb.visibility = if (newQualities.size > 1) View.VISIBLE else View.GONE
        qb.text = currentQuality?.description ?: qb.context.getString(R.string.str_player_quality)

        val sb = subtitleButton ?: return
        // 没有在线轨时也要显示，否则无法触发生成/导入本地字幕
        if (newSubtitles.isEmpty() && !newCanGenerateLocal) {
            sb.visibility = View.GONE
        } else {
            sb.visibility = View.VISIBLE
            sb.text = when {
                realtimeEnabled -> sb.context.getString(R.string.str_player_live)
                !newSubtitleEnabled -> "CC"
                newCurrentSubtitle?.isLocal == true -> sb.context.getString(R.string.str_player_local)
                newCurrentSubtitle?.isAiSubtitle == true -> "AI"
                newCurrentSubtitle != null -> newCurrentSubtitle.lanDoc.take(2)
                else -> "CC"
            }
            // 实时字幕运行中：CC 按钮琥珀色，提示点击=停止实时
            sb.setTextColor(
                if (realtimeEnabled) android.graphics.Color.parseColor("#FFC83D")
                else android.graphics.Color.WHITE
            )
        }

        val shb = shadowingButton ?: return
        if (newSubtitles.isEmpty()) {
            shb.visibility = View.GONE
        } else {
            shb.visibility = View.VISIBLE
            shb.text = shb.context.getString(R.string.str_player_shadowing)
            shb.setTextColor(
                if (newShadowingEnabled) android.graphics.Color.parseColor("#FFC83D")
                else android.graphics.Color.WHITE
            )
        }
    }

    private fun createSubtitleButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "CC"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { anchor ->
                // 实时字幕运行中：先停止实时识别（结果自动保存），再打开字幕菜单；
                // 已经在这里停掉了，菜单里就不能再出现「关闭实时字幕」
                var realtimeRunning = realtimeEnabled
                if (realtimeRunning) {
                    onToggleRealtimeSubtitles()
                    realtimeRunning = false
                }
                val subtitles = availableSubtitles
                if (subtitles.isEmpty() && !canGenerateLocal) return@setOnClickListener
                val darkCtx = ContextThemeWrapper(ctx, R.style.ThemeOverlay_Bilibili_DarkPopup)
                val popup = PopupMenu(darkCtx, anchor, Gravity.TOP)

                popup.menu.add(0, ID_CLOSE, 0, ctx.getString(R.string.str_player_close_subtitle)).apply {
                    isChecked = !subtitleEnabled
                }
                subtitles.forEachIndexed { i, track ->
                    // 菜单窄：长名字会被截断，这里去掉体积说明够长的再省掉引擎前缀
                    popup.menu.add(
                        0, ID_TRACK_BASE + i, 10 + i,
                        shortenModelDisplayName(track.displayName)
                    ).apply {
                        isChecked = track.sameTrack(currentSubtitle) && subtitleEnabled
                    }
                }

                popup.menu.setGroupCheckable(0, true, false)

                popup.menu.add(1, ID_GENERATE, 0, ctx.getString(R.string.str_player_generate_subtitle))
                popup.menu.add(1, ID_IMPORT, 1, ctx.getString(R.string.str_player_import_subtitle))
                if (hasOnlineSubtitles) {
                    popup.menu.add(
                        1, ID_DOWNLOAD_ONLINE, 2,
                        ctx.getString(R.string.str_player_download_online_subtitle)
                    )
                }
                if (canExportLocal) {
                    popup.menu.add(1, ID_EXPORT, 3, ctx.getString(R.string.str_player_export_srt))
                }
                if (hasLocalSubtitles) {
                    popup.menu.add(1, ID_MANAGE_LOCAL, 4, ctx.getString(R.string.str_player_manage_local_subtitles))
                }
                if (canGenerateLocal) {
                    popup.menu.add(
                        1, ID_REALTIME, 5,
                        if (realtimeRunning) ctx.getString(R.string.str_player_stop_realtime)
                        else ctx.getString(R.string.str_player_start_realtime)
                    )
                }

                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        ID_CLOSE -> onSubtitleSelected(null)
                        ID_GENERATE -> onGenerateSubtitle()
                        ID_IMPORT -> onImportSubtitle()
                        ID_DOWNLOAD_ONLINE -> onDownloadOnlineSubtitle()
                        ID_EXPORT -> onExportSubtitle()
                        ID_MANAGE_LOCAL -> onManageLocalSubtitles()
                        ID_REALTIME -> onToggleRealtimeSubtitles()
                        else -> {
                            val track = subtitles.getOrNull(item.itemId - ID_TRACK_BASE)
                            if (track != null) onSubtitleSelected(track)
                        }
                    }
                    true
                }
                popup.show()
            }
        }
    }

    private companion object {
        const val ID_CLOSE = -1
        const val ID_GENERATE = -100
        const val ID_IMPORT = -101
        const val ID_EXPORT = -102
        const val ID_MANAGE_LOCAL = -103
        const val ID_REALTIME = -104
        const val ID_DOWNLOAD_ONLINE = -105
        const val ID_TRACK_BASE = 10_000
    }

    private fun createShadowingButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = ctx.getString(R.string.str_player_shadowing)
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { onShadowingToggled() }
        }
    }

    private fun createOccluderButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = ctx.getString(R.string.str_player_occluder)
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { onOccluderClicked() }
        }
    }

    private fun createSpeedButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = "1.0x"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setOnClickListener { anchor ->
                val ctl = speedCtl ?: return@setOnClickListener
                val darkCtx = ContextThemeWrapper(ctx, R.style.ThemeOverlay_Bilibili_DarkPopup)
                val popup = PopupMenu(darkCtx, anchor, Gravity.TOP)
                val speeds = listOf(0.5f, 1.0f, 2.0f, 3.0f)

                popup.menu.setGroupCheckable(0, true, false)
                speeds.forEachIndexed { i, speed ->
                    popup.menu.add(0, i, 0, "%.1fx".format(speed)).apply {
                        isChecked = speed == ctl.baseSpeed
                    }
                }

                popup.setOnMenuItemClickListener { item ->
                    val speed = speeds.getOrNull(item.itemId) ?: return@setOnMenuItemClickListener false
                    ctl.setBase(speed)
                    true
                }
                popup.show()
            }
        }
    }

    private fun createQualityButton(ctx: Context): TextView {
        val density = ctx.resources.displayMetrics.density
        val btnSize = (48 * density).toInt()
        val btnMargin = (2 * density).toInt()

        return TextView(ctx).apply {
            text = currentQuality?.description ?: ctx.getString(R.string.str_player_quality)
            setTextColor(android.graphics.Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                btnSize
            ).also {
                it.leftMargin = btnMargin
                it.rightMargin = btnMargin
            }
            setMinWidth(btnSize)
            setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
            setOnClickListener { anchor ->
                val qualities = availableQualities
                if (qualities.size <= 1) return@setOnClickListener
                val darkCtx = ContextThemeWrapper(ctx, R.style.ThemeOverlay_Bilibili_DarkPopup)
                val popup = PopupMenu(darkCtx, anchor, Gravity.TOP)

                popup.menu.setGroupCheckable(0, true, false)
                qualities.forEachIndexed { i, q ->
                    popup.menu.add(0, i, 0, q.description).apply {
                        isChecked = q.quality == currentQuality?.quality
                    }
                }

                popup.setOnMenuItemClickListener { item ->
                    val quality = qualities.getOrNull(item.itemId)
                    if (quality != null) {
                        onQualitySelected(quality)
                    }
                    true
                }
                popup.show()
            }
        }
    }
}
