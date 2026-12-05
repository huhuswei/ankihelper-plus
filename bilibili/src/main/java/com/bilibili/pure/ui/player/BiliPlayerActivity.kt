package com.bilibili.pure.ui.player

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.R
import com.bilibili.pure.ui.theme.BilibiliPureTheme
import com.bilibili.pure.ui.theme.bilibiliBackgroundColor

/**
 * ankihelper-plus 内嵌的 B 站播放 Activity。
 *
 * 入口：
 *  1) 外部打开 bilibili video 链接（ACTION_VIEW，见 Manifest intent-filter）；
 *  2) 宿主 App 站内跳转：显式 Intent 带 [EXTRA_BVID]/[EXTRA_CID]/[EXTRA_START_MS]。
 *
 * 长按跟读面板中的单词会把查词请求发往 ankihelper 的 PopupActivity
 * （整句作为例句、带时间戳的 B 站链接作为 URL）。
 */
class BiliPlayerActivity : ComponentActivity() {

    private var currentRef by mutableStateOf<BiliVideoRef?>(null)

    /** 从历史卡片等入口进来时：自动打开跟读面板并对该句单句重复。 */
    private var autoRepeat by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BilibiliApp.refreshDarkTheme(this)
        setupSystemBars()
        val ref = resolve(intent)
        if (ref == null) {
            Toast.makeText(this, getString(R.string.str_biliplayer_invalid_link), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        currentRef = ref
        setContent {
            BilibiliPureTheme {
                val r = currentRef
                if (r != null) {
                    PlayerScreen(
                        bvid = r.bvid,
                        startCid = r.cid,
                        startTimeMs = r.startMs,
                        pageIndex = r.pageIndex,
                        autoRepeat = autoRepeat,
                        onBack = { finish() },
                        onWordLookup = { req -> openLookup(req) }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val ref = resolve(intent)
        if (ref != null) {
            currentRef = ref
        }
    }

    override fun onResume() {
        super.onResume()
        // 宿主设置切换后返回本页时立即跟随
        BilibiliApp.refreshDarkTheme(this)
        setupSystemBars()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 本页自行处理 uiMode（见 Manifest），跟随系统时需手动刷新
        BilibiliApp.refreshDarkTheme(this)
        setupSystemBars()
    }

    private fun resolve(intent: Intent?): BiliVideoRef? {
        val i = intent ?: return null
        val explicitAutoRepeat = i.getBooleanExtra(EXTRA_AUTO_REPEAT, false)
        val ref = if (i.hasExtra(EXTRA_BVID)) {
            val cid = if (i.hasExtra(EXTRA_CID)) i.getLongExtra(EXTRA_CID, 0L).takeIf { it > 0 } else null
            val startMs = if (i.hasExtra(EXTRA_START_MS)) i.getLongExtra(EXTRA_START_MS, 0L) else null
            BiliUrlParser.parseIntentExtras(i.getStringExtra(EXTRA_BVID), cid, startMs)
        } else {
            BiliUrlParser.parse(i.data)
        }
        // 外部链接（例如 AnkiDroid 卡片里的 B 站链接）只要带 t 时间点，
        // 就直接进入跟读并自动开启该句复读；无 t 的普通链接保持普通播放。
        val hasLinkTime = i.data != null && ref?.startMs != null
        autoRepeat = explicitAutoRepeat || hasLinkTime
        return ref
    }

    private fun openLookup(req: WordLookupRequest) {
        AnkihelperLookup.open(this, req)
    }

    /** 状态栏跟随 App 暗黑状态：颜色取 Compose 主题背景色，图标浅色模式=深色、深色模式=浅色。 */
    private fun setupSystemBars() {
        val night = BilibiliApp.isDarkTheme
        val background = bilibiliBackgroundColor(night)
        window.statusBarColor = background
        window.navigationBarColor = background
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }

    companion object {
        // 站内跳转 extra
        const val EXTRA_BVID = "bvid"
        const val EXTRA_CID = "cid"
        const val EXTRA_START_MS = "start_ms"

        /** 进入后自动开启跟读面板并对定位到的句子做单句重复。 */
        const val EXTRA_AUTO_REPEAT = "auto_repeat"
    }
}
