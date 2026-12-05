package com.bilibili.pure.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.util.Log
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import android.media.AudioManager
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.BuildConfig
import com.bilibili.pure.R
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.local.MediaCache
import com.bilibili.pure.data.local.WifiMonitor
import com.bilibili.pure.data.model.QualityOption
import com.bilibili.pure.data.model.SubtitleCue
import com.bilibili.pure.data.model.isRecognizedSubtitleSource
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun PlayerScreen(
    bvid: String,
    onBack: () -> Unit,
    vm: PlayerViewModel = viewModel(),
    startCid: Long? = null,
    source: PlaybackSource = PlaybackSource.ONLINE,
    startTimeMs: Long? = null,
    pageIndex: Int? = null,
    /** 从历史卡片等入口进来：自动开启跟读面板，并对开始时间所在的那句做单句重复。 */
    autoRepeat: Boolean = false,
    onWordLookup: ((WordLookupRequest) -> Unit)? = null
) {
    val uiState by vm.uiState.collectAsState()
    // 当前是在线字幕（尚未下载）：允许「加入词典」并自动下载该字幕
    val currentSubtitleOnline = uiState.currentSubtitle
        ?.let { !it.isLocal && it.subtitleUrl.isNotBlank() } == true
    val context = LocalContext.current
    var isFullscreen by remember { mutableStateOf(AppSettings.autoFullscreen) }
    var playing by remember { mutableStateOf(false) }
    var lastPreparedCid by remember { mutableStateOf<Long?>(null) }
    var isWifi by remember { mutableStateOf(AppSettings.isWifiConnected(context)) }
    var showPagesPicker by remember { mutableStateOf(false) }
    var occluderEnabled by remember { mutableStateOf(AppSettings.occluderEnabled) }
    var occluderColor by remember { mutableIntStateOf(AppSettings.occluderColor) }
    var occluderOpacity by remember { mutableFloatStateOf(AppSettings.occluderOpacity) }
    var showOccluderDialog by remember { mutableStateOf(false) }
    var showGenerateDialog by remember { mutableStateOf(false) }
    /** 编辑对话框「回放」的试听区间（起点毫秒, 停点毫秒）；非空表示正在试听。 */
    var previewRange by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    /** 字幕时间轴页是否打开。 */
    var showTimeline by remember { mutableStateOf(false) }
    // 试听窗口常量：等 seek 生效的超时/容差
    val SEEK_SETTLE_TIMEOUT_MS = 1500L
    val SEEK_SETTLE_TOLERANCE_MS = 400L
    val ERROR_RELOAD_COOLDOWN_MS = 5_000L
    /** 试听前的播放位置与是否在播（关闭对话框时恢复）。 */
    var previewRestore by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    /** 播放地址过期重拉后要回到的位置；null 表示这次 mediaSource 重建不指定位置。 */
    var reloadSeekMs by remember { mutableStateOf<Long?>(null) }

    // srt/vtt 导入：立即读入解析，之后不再依赖原文件 URI
    val importSubtitleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { vm.importSubtitleFile(it) } }
    val exportSubtitleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri -> uri?.let { vm.exportSubtitleTo(it) } }

    LaunchedEffect(uiState.message) {
        val msg = uiState.message ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
        vm.consumeMessage()
    }

    LaunchedEffect(bvid, startCid, source, startTimeMs, pageIndex) {
        if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: entering bvid=$bvid cid=$startCid source=$source startTimeMs=$startTimeMs pageIndex=$pageIndex")
        if (bvid.isNotBlank()) {
            vm.load(bvid, startCid, source, startTimeMs, pageIndex)
        }
    }

    // 历史卡片入口：自动开启跟读总开关（面板会按此显示），单句重复由面板消费一次
    LaunchedEffect(autoRepeat, bvid) {
        if (autoRepeat) vm.ensureShadowingEnabled()
    }
    var autoRepeatPending by remember(autoRepeat) { mutableStateOf(autoRepeat) }

    val networkFactory = remember {
        OkHttpDataSource.Factory(BilibiliApi.httpClient)
    }
    // 播放缓存：边看边存，重复观看/来回拖动不再重新拉流（上限与清除在设置页）
    val dataSourceFactory = remember {
        val cacheFactory = CacheDataSource.Factory()
            .setCache(MediaCache.acquirePlayback(context))
            .setUpstreamDataSourceFactory(networkFactory)
            .setCacheKeyFactory(object : CacheKeyFactory {
                override fun buildCacheKey(dataSpec: DataSpec): String =
                    MediaCache.cacheKey(dataSpec.uri)
            })
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        DefaultDataSource.Factory(context, cacheFactory)
    }

    val buildMediaSource: (PlayerUiState) -> MediaSource = { st ->
        val dashVideo = st.dashVideo
        if (st.isDash && dashVideo != null) {
            val videoMediaItem = MediaItem.fromUri(dashVideo.getUrl())
            val audioMediaItem = st.dashAudio?.let { MediaItem.fromUri(it.getUrl()) }
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(videoMediaItem)
            val audioSource = audioMediaItem?.let {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(it)
            }
            if (audioSource != null) {
                androidx.media3.exoplayer.source.MergingMediaSource(videoSource, audioSource)
            } else {
                videoSource
            }
        } else {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(st.videoUrl ?: ""))
        }
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
            repeatMode = Player.REPEAT_MODE_OFF
            // 播放地址过期/网络错误的重拉冷却：避免持续错误时每帧都重新请求
            var lastErrorReloadAt = 0L
            addListener(object : Player.Listener {

                override fun onPlaybackStateChanged(state: Int) {
                    val s = when (state) {
                        Player.STATE_IDLE -> "IDLE"
                        Player.STATE_BUFFERING -> "BUFFERING"
                        Player.STATE_READY -> "READY"
                        Player.STATE_ENDED -> "ENDED"
                        else -> "UNKNOWN"
                    }
                    Log.d(BilibiliApp.TAG, "Player: state=$s")

                    if (state == Player.STATE_ENDED) {
                        // 时间轴页/编辑对话框在试听某一句：播到片尾只是这一段听完了，
                        // 不能当成看完整集去跳下一分P（试听最后一句时最容易被踢走）
                        if (showTimeline || previewRange != null) {
                            this@apply.pause()
                        } else {
                            val st = vm.uiState.value
                            if (!st.isLoading && st.pages.size > 1) {
                                val currentIdx = st.pages.indexOfFirst { it.cid == st.currentPage?.cid }
                                if (currentIdx in 0 until st.pages.size - 1) {
                                    val nextPage = st.pages[currentIdx + 1]
                                    val aid = st.videoInfo?.aid
                                    val cid = st.currentPage?.cid
                                    if (aid != null && cid != null && this@apply.currentPosition > 0) {
                                        vm.reportProgress(aid, cid, (this@apply.currentPosition / 1000).coerceAtLeast(1), (this@apply.duration / 1000).coerceAtLeast(0))
                                    }
                                    vm.selectPage(nextPage)
                                }
                            }
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.e(BilibiliApp.TAG, "Player: error=${error.message}", error)
                    // B 站播放地址会过期：错误后播放器停在 IDLE，seekTo/play 都没反应。
                    // 重拉一次当前分 P 的地址，由 videoUrl effect 重建媒体源并回到原位置。
                    val now = System.currentTimeMillis()
                    val st = vm.uiState.value
                    val isLocal = st.videoUrl?.startsWith("file://") == true
                    if (!showTimeline && previewRange == null && !isLocal &&
                        now - lastErrorReloadAt >= ERROR_RELOAD_COOLDOWN_MS
                    ) {
                        lastErrorReloadAt = now
                        reloadSeekMs = this@apply.currentPosition.coerceAtLeast(0L)
                        Log.w(BilibiliApp.TAG, "Player: reload play url at ${reloadSeekMs}ms")
                        vm.reloadPlayUrl()
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    Log.d(BilibiliApp.TAG, "Player: isPlaying=$isPlaying")
                    playing = isPlaying
                }
            })
        }
    }

    val speedCtl = remember { SpeedController(player) }

    // 跟读面板长按单词 → 组装查词请求（含整句/所在分P/起始时间）；仅当外部注册了回调才开启词块模式
    val handleWordLookup: ((String, SubtitleCue) -> Unit)? = onWordLookup?.let { outer ->
        { word, cue ->
            // 查词弹窗是透明主题（视频仍在下面可见），原声继续播会和弹窗里的发音/阅读互相干扰，
            // 所以打开查词前先暂停；不在关闭时自动续播，什么时候接着看由用户决定
            if (player.isPlaying) player.pause()
            val st = uiState
            val stPage = st.currentPage
            outer(
                WordLookupRequest(
                    word = word,
                    sentence = cue.content,
                    bvid = bvid,
                    cid = stPage?.cid,
                    page = stPage?.page,
                    // 向上取整：截断会落在句首前 1ms，而「这句开始了没」的判断用的是
                    // 未取整的 from*1000（浮点），导致回跳时选中上一句
                    startMs = kotlin.math.ceil(cue.from * 1000.0).toLong()
                )
            )
        }
    }

    val pausedByWifi = remember { mutableStateOf(false) }
    var confirmMobileResumePlay by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        WifiMonitor.wifiLost.collect {
            isWifi = false
            if (AppSettings.wifiOnlyPlayback && vm.uiState.value.localFiles.isEmpty() && player.playWhenReady) {
                pausedByWifi.value = true
                player.pause()
                android.widget.Toast.makeText(context, context.getString(R.string.str_pscreen_wifi_lost_paused), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        WifiMonitor.wifiRestored.collect {
            isWifi = true
            if (pausedByWifi.value) {
                val seekMs = player.currentPosition.coerceAtLeast(0)
                pausedByWifi.value = false
                if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: wifi restored, reloading at ${seekMs}ms")
                player.setMediaSource(buildMediaSource(vm.uiState.value), seekMs)
                player.prepare()
                player.play()
                android.widget.Toast.makeText(context, context.getString(R.string.str_pscreen_wifi_restored), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 编辑对话框的「回放」试听：只播这一段（句尾 + 尾音余量）后暂停，
    // 试听前的播放位置与状态记在 previewRestore，关闭对话框时恢复，避免影响正常播放。
    LaunchedEffect(previewRange, player) {
        val range = previewRange ?: return@LaunchedEffect
        if (previewRestore == null) {
            previewRestore = player.currentPosition.coerceAtLeast(0L) to player.isPlaying
        }
        player.seekTo(range.first)
        player.play()
        // seekTo 是异步的：立刻读 currentPosition 拿到的还是跳转前的位置，
        // 直接判定会把窗口算错（终点试听就会"不是最后 1 秒"）。
        // 先等位置真正落到窗口起点附近，再进行结束判定。
        var settleWait = 0L
        while (settleWait < SEEK_SETTLE_TIMEOUT_MS &&
            kotlin.math.abs(player.currentPosition - range.first) > SEEK_SETTLE_TOLERANCE_MS
        ) {
            delay(30)
            settleWait += 30
        }
        // 兜底：正常应播到 range.second，异常（缓冲卡住/流结束）时也不无限等
        val deadline = System.currentTimeMillis() +
            (range.second - range.first).coerceAtLeast(1000L) + 5000L
        while (true) {
            if (player.currentPosition >= range.second) {
                player.pause()
                break
            }
            if (player.playbackState == Player.STATE_ENDED) break
            if (System.currentTimeMillis() > deadline) {
                player.pause()
                break
            }
            delay(50)
        }
        previewRange = null
    }

    /** 结束试听并恢复到试听前的播放位置/状态（未试听过则什么都不做）。 */
    fun stopPreviewAndRestore() {
        previewRange = null
        val restore = previewRestore ?: return
        previewRestore = null
        player.seekTo(restore.first)
        if (restore.second) player.play() else player.pause()
    }

    // 编辑对话框关闭（保存/取消/转去识别）时恢复试听前的播放状态
    val patchEditVisible = uiState.subtitlePatch?.confirm == true && uiState.asrPicker == null
    LaunchedEffect(patchEditVisible) {
        if (!patchEditVisible && previewRange != null) stopPreviewAndRestore()
    }

    // 播放时保持屏幕常亮，暂停/离开播放页时恢复系统熄屏策略
    LaunchedEffect(playing) {
        val activity = context as? Activity ?: return@LaunchedEffect
        if (playing) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            (context as? Activity)?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val aid = uiState.videoInfo?.aid
            val cid = uiState.currentPage?.cid
            if (aid != null && cid != null && player.currentPosition > 0) {
                vm.reportProgress(aid, cid, (player.currentPosition / 1000).coerceAtLeast(1), (player.duration / 1000).coerceAtLeast(0))
            }
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: releasing player")
            player.run {
                playWhenReady = false
                stop()
                release()
            }
            // 播放器已释放，交出播放缓存占用（有「清除缓存」在等待时会在这里执行）
            MediaCache.releasePlayback()
            if (isFullscreen) {
                val activity = context as? Activity
                if (activity != null) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        activity.window.insetsController?.show(android.view.WindowInsets.Type.systemBars())
                    } else {
                        @Suppress("DEPRECATION")
                        activity.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
                    }
                }
            }
        }
    }

    LaunchedEffect(uiState.videoUrl) {
        uiState.videoUrl?.let { url ->
            if (BuildConfig.DEBUG) Log.d(BilibiliApp.TAG, "PlayerScreen: preparing media url=${url.take(80)}... isDash=${uiState.isDash}")

            val pageChanged = lastPreparedCid != uiState.currentPage?.cid
            // 地址过期重拉时优先回到出错前的位置；否则维持原来的分 P/续播逻辑
            val currentPosition = reloadSeekMs ?: if (pageChanged) {
                uiState.resumePositionMs
            } else {
                player.currentPosition
            }

            val mediaSource: MediaSource = buildMediaSource(uiState)

            player.setMediaSource(mediaSource)
            player.prepare()
            lastPreparedCid = uiState.currentPage?.cid

            if (currentPosition > 0) {
                val seekMs = currentPosition
                Log.d(BilibiliApp.TAG, "PlayerScreen: will seek to ${seekMs}ms on ready")
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) {
                            player.seekTo(seekMs)
                            reloadSeekMs = null
                            player.removeListener(this)
                        }
                    }
                }
                player.addListener(listener)
            } else {
                reloadSeekMs = null
            }
        }
    }

    LaunchedEffect(playing, uiState.videoInfo?.aid, uiState.currentPage?.cid) {
        val aid = uiState.videoInfo?.aid ?: return@LaunchedEffect
        val cid = uiState.currentPage?.cid ?: return@LaunchedEffect
        if (playing) {
            delay(30_000)
            while (true) {
                val progress = (player.currentPosition / 1000).coerceAtLeast(1)
                vm.reportProgress(aid, cid, progress, (player.duration / 1000).coerceAtLeast(0))
                delay(30_000)
            }
        } else if (player.currentPosition > 0) {
            vm.reportProgress(aid, cid, (player.currentPosition / 1000).coerceAtLeast(1), (player.duration / 1000).coerceAtLeast(0))
        }
    }

    fun toggleFullscreen() {
        isFullscreen = !isFullscreen
    }

    LaunchedEffect(isFullscreen) {
        val activity = context as? Activity ?: return@LaunchedEffect
        if (isFullscreen) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.hide(android.view.WindowInsets.Type.systemBars())
                activity.window.insetsController?.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                @Suppress("DEPRECATION")
                activity.window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                )
            }
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.show(android.view.WindowInsets.Type.systemBars())
            } else {
                @Suppress("DEPRECATION")
                activity.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    if (isFullscreen) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            PlayerContent(
                uiState = uiState,
                player = player,
                speedCtl = speedCtl,
                onFullscreenToggle = { toggleFullscreen() },
                onQualitySelected = { vm.selectQuality(it) },
                onSubtitleSelected = { vm.selectSubtitle(it) },
                onShadowingToggled = { vm.toggleShadowing() },
                onSubtitlePositionChanged = { x, y -> vm.updateSubtitlePosition(x, y) },
                onOccluderClicked = { showOccluderDialog = true },
                isFullscreen = true,
                onBack = onBack,
                isPausedByWifi = { pausedByWifi.value },
                onMobileResumePlayRequested = { confirmMobileResumePlay = true },
                isWifi = isWifi,
                onGenerateSubtitle = { showGenerateDialog = true },
                onImportSubtitle = {
                    importSubtitleLauncher.launch(
                        arrayOf(
                            "application/x-subrip",
                            "text/vtt",
                            "text/plain",
                            "application/octet-stream"
                        )
                    )
                },
                onExportSubtitle = { exportSubtitleLauncher.launch(vm.suggestExportFileName()) },
                onManageLocalSubtitles = { vm.openLocalSubtitleManager() },
                onDownloadOnlineSubtitle = { vm.openOnlineSubtitleDownload() },
                onToggleRealtimeSubtitles = {
                    vm.toggleRealtimeSubtitles(
                        startPositionMs = player.currentPosition,
                        durationMs = player.duration
                    )
                },
                subtitleGen = uiState.subtitleGen,
                onCancelSubtitleGen = { vm.cancelSubtitleGeneration() }
            )

            // 可自由调整的字幕遮挡条（盖视频内嵌字幕）
            SubtitleOccluderOverlay(enabled = occluderEnabled, colorArgb = occluderColor, opacity = occluderOpacity)

            if (uiState.shadowingEnabled && uiState.currentSubtitle != null && uiState.subtitleCues.isNotEmpty()) {
                ResizableFloatingPanel(
                    modifier = Modifier.fillMaxSize()
                ) {
                    ShadowingPanel(
                        player = player,
                        speedCtl = speedCtl,
                        subtitleCues = uiState.subtitleCues,
                        landscape = true,
                        modifier = Modifier.fillMaxSize(),
                        onWordLookup = handleWordLookup,
                        onReRecognize = { cue, range -> vm.reRecognizeCue(cue, range) },
                        reRecognizeEnabled = canEditSubtitleCue(uiState),
                        hasLocalSubtitles = uiState.hasLocalSubtitles,
                        currentSubtitleOnline = currentSubtitleOnline,
                        inVideoDictionary = uiState.inVideoDictionary,
                        onToggleVideoDictionary = { vm.setInVideoDictionary(it) },
                        previewing = previewRange != null || showTimeline,
                        onOpenTimeline = {
                            // 进页面前记住播放位置/状态，关闭时恢复；并立刻暂停播放，方便边听边校准
                            previewRestore = player.currentPosition.coerceAtLeast(0L) to player.isPlaying
                            player.pause()
                            showTimeline = true
                        },
                        timelineEnabled = uiState.currentSubtitle?.isLocal == true,
                        autoRepeatAtMs = if (autoRepeatPending) startTimeMs else null,
                        onAutoRepeatConsumed = { autoRepeatPending = false }
                    )
                }
            }
        }
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        SelectionContainer {
                            Text(
                                text = if (uiState.pages.size > 1) "${uiState.title} (${uiState.currentPage?.page ?: 1}/${uiState.pages.size})"
                                       else if (uiState.title.isNotEmpty()) uiState.title
                                       else stringResource(R.string.str_pscreen_title_playback),
                                maxLines = 1
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.str_pscreen_back))
                        }
                    }
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    PlayerContent(
                        uiState = uiState,
                        player = player,
                        speedCtl = speedCtl,
                        onFullscreenToggle = { toggleFullscreen() },
                        onQualitySelected = { vm.selectQuality(it) },
                        onSubtitleSelected = { vm.selectSubtitle(it) },
                        onShadowingToggled = { vm.toggleShadowing() },
                        onSubtitlePositionChanged = { x, y -> vm.updateSubtitlePosition(x, y) },
                onOccluderClicked = { showOccluderDialog = true },
                        isFullscreen = false,
                        onBack = onBack,
                        isPausedByWifi = { pausedByWifi.value },
                        onMobileResumePlayRequested = { confirmMobileResumePlay = true },
                        isWifi = isWifi,
                        onGenerateSubtitle = { showGenerateDialog = true },
                        onImportSubtitle = {
                            importSubtitleLauncher.launch(
                                arrayOf(
                                    "application/x-subrip",
                                    "text/vtt",
                                    "text/plain",
                                    "application/octet-stream"
                                )
                            )
                        },
                        onExportSubtitle = { exportSubtitleLauncher.launch(vm.suggestExportFileName()) },
                        onManageLocalSubtitles = { vm.openLocalSubtitleManager() },
                onDownloadOnlineSubtitle = { vm.openOnlineSubtitleDownload() },
                        onToggleRealtimeSubtitles = {
                            vm.toggleRealtimeSubtitles(
                                startPositionMs = player.currentPosition,
                                durationMs = player.duration
                            )
                        },
                        subtitleGen = uiState.subtitleGen,
                        onCancelSubtitleGen = { vm.cancelSubtitleGeneration() }
                    )
                }

                if (uiState.shadowingEnabled && uiState.currentSubtitle != null && uiState.subtitleCues.isNotEmpty()) {
                    VerticalResizePanel {
                        ShadowingPanel(
                            player = player,
                            speedCtl = speedCtl,
                            subtitleCues = uiState.subtitleCues,
                            landscape = false,
                            modifier = Modifier.fillMaxSize(),
                            onWordLookup = handleWordLookup,
                            onReRecognize = { cue, range -> vm.reRecognizeCue(cue, range) },
                            reRecognizeEnabled = canEditSubtitleCue(uiState),
                            hasLocalSubtitles = uiState.hasLocalSubtitles,
                            currentSubtitleOnline = currentSubtitleOnline,
                            inVideoDictionary = uiState.inVideoDictionary,
                            onToggleVideoDictionary = { vm.setInVideoDictionary(it) },
                            previewing = previewRange != null || showTimeline,
                            onOpenTimeline = {
                                // 进页面前记住播放位置/状态，关闭时恢复；并立刻暂停播放，方便边听边校准
                                previewRestore = player.currentPosition.coerceAtLeast(0L) to player.isPlaying
                                player.pause()
                                showTimeline = true
                            },
                            timelineEnabled = uiState.currentSubtitle?.isLocal == true,
                            autoRepeatAtMs = if (autoRepeatPending) startTimeMs else null,
                            onAutoRepeatConsumed = { autoRepeatPending = false }
                        )
                    }
                }

                if (uiState.pages.size > 1) {
                    // 分 P 较多时不再平铺一排 FilterChip（避免卡顿），改为“当前P/总数”按钮 + 底部弹出列表
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { showPagesPicker = true },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.str_pscreen_page_of_total,
                                        uiState.currentPage?.page ?: 1,
                                        uiState.pages.size
                                    )
                                )
                            }
                        )
                    }
                    if (showPagesPicker) {
                        PagesBottomSheet(
                            title = stringResource(R.string.str_pscreen_select_page),
                            pages = uiState.pages,
                            currentCid = uiState.currentPage?.cid,
                            onDismiss = { showPagesPicker = false },
                            onPageSelected = { page ->
                                showPagesPicker = false
                                val aid = uiState.videoInfo?.aid
                                val curCid = uiState.currentPage?.cid
                                if (aid != null && curCid != null && player.currentPosition > 0) {
                                    vm.reportProgress(
                                        aid, curCid,
                                        (player.currentPosition / 1000).coerceAtLeast(1),
                                        (player.duration / 1000).coerceAtLeast(0)
                                    )
                                }
                                vm.selectPage(page)
                            }
                        )
                    }
                }
            }

            // 遮挡条覆盖整个竖屏内容区，避免手势被视频区域边界截断
            SubtitleOccluderOverlay(enabled = occluderEnabled, colorArgb = occluderColor, opacity = occluderOpacity)
            }
        }
    }

    if (showOccluderDialog) {
        OccluderSettingsDialog(
            enabled = occluderEnabled,
            colorArgb = occluderColor,
            opacity = occluderOpacity,
            onSave = { en, c, o ->
                occluderEnabled = en
                occluderColor = c
                occluderOpacity = o
                AppSettings.occluderEnabled = en
                AppSettings.occluderColor = c
                AppSettings.occluderOpacity = o
            },
            onDismiss = { showOccluderDialog = false }
        )
    }

    if (showGenerateDialog) {
        SubtitleGenerateDialog(
            onDismiss = { showGenerateDialog = false },
            onConfirm = { engineId, modelId ->
                showGenerateDialog = false
                vm.generateLocalSubtitle(engineId, modelId)
            },
            onOpenHostSettings = { modelId ->
                HostSettingsNavigator.openSherpaModels(context, modelId)
            }
        )
    }

    // 识别模型选择框（实时字幕 / 逐句重识别共用）
    uiState.asrPicker?.let { picker ->
        AsrModelPickerDialog(
            title = picker.title,
            selectedEngineId = picker.engineId,
            selectedModelId = picker.modelId,
            // 实时字幕只能用流式模型：离线模型不会边播边出字
            streamingOnly = picker.purpose == AsrPickerPurpose.REALTIME,
            onDismiss = { vm.dismissAsrPicker() },
            onConfirm = { engineId, modelId -> vm.confirmAsrPicker(engineId, modelId) },
            onOpenHostSettings = { modelId -> HostSettingsNavigator.openSherpaModels(context, modelId) }
        )
    }

    uiState.localSubtitleManage?.let { manage ->
        LocalSubtitleManageDialog(
            items = manage.items,
            selected = manage.selected,
            onToggle = { vm.toggleLocalSubtitleSelection(it) },
            onToggleAll = { vm.toggleAllLocalSubtitles() },
            onDelete = { vm.deleteSelectedLocalSubtitles() },
            onDismiss = { vm.closeLocalSubtitleManager() }
        )
    }

    uiState.onlineDownload?.let { download ->
        OnlineSubtitleDownloadDialog(
            items = download.items,
            selected = download.selected,
            onToggle = { vm.toggleOnlineDownloadSelection(it) },
            onToggleAll = { vm.toggleAllOnlineDownloads() },
            onDownload = { vm.downloadSelectedOnlineSubtitles() },
            onDismiss = { vm.closeOnlineSubtitleDownload() }
        )
    }

    uiState.missingAsrModel?.let { missing ->
        AlertDialog(
            onDismissRequest = { vm.consumeMissingAsrModel() },
            title = { Text(stringResource(R.string.str_pscreen_asr_model_needed)) },
            text = {
                Text(
                    stringResource(
                        R.string.str_pscreen_asr_model_missing_message,
                        missing.modelName,
                        missing.engineName
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.consumeMissingAsrModel()
                    HostSettingsNavigator.openSherpaModels(context, missing.modelId)
                }) { Text(stringResource(R.string.str_pscreen_go_download)) }
            },
            dismissButton = {
                TextButton(onClick = { vm.consumeMissingAsrModel() }) { Text(stringResource(R.string.str_pscreen_cancel)) }
            }
        )
    }

    val subtitlePatch = uiState.subtitlePatch
    if (subtitlePatch != null && uiState.asrPicker == null && subtitlePatch.running) {
        SubtitlePatchProgressDialog(
            message = subtitlePatch.message,
            percent = subtitlePatch.percent,
            onCancel = { vm.cancelPatch() }
        )
    }
    if (subtitlePatch != null && uiState.asrPicker == null && subtitlePatch.confirm) {
        SubtitlePatchConfirmDialog(
            original = subtitlePatch.originalText,
            text = subtitlePatch.text,
            onTextChange = { vm.updatePatchText(it) },
            onRecognize = {
                stopPreviewAndRestore()
                vm.startPatchRecognition()
            },
            onMerge = {
                stopPreviewAndRestore()
                vm.requestMergePatch()
            },
            onSave = {
                stopPreviewAndRestore()
                vm.confirmPatch()
            },
            onDismiss = {
                stopPreviewAndRestore()
                vm.cancelPatch()
            },
            // 导入 / 在线下载的字幕只可编辑，不显示「识别」
            canRecognize = subtitlePatch.canRecognize
        )
    }
    // 选合并方向：主动点「合并」（选完回编辑框，保存才落盘），或保存空内容时（直接落盘）
    if (subtitlePatch != null && uiState.asrPicker == null && subtitlePatch.mergePrompt) {
        SubtitleMergeCueDialog(
            hasText = subtitlePatch.text.isNotBlank(),
            canMergePrev = subtitlePatch.rawStart > 0,
            canMergeNext = subtitlePatch.rawEnd < uiState.subtitleCues.lastIndex,
            onMergePrev = { vm.chooseMergeDirection(mergeToPrev = true) },
            onMergeNext = { vm.chooseMergeDirection(mergeToPrev = false) },
            onDismiss = { vm.reopenPatchEdit() }
        )
    }

    // 字幕时间轴：全屏覆盖，逐句校准起止时间；每点一次调整回放 1 秒
    if (showTimeline) {
        SubtitleTimelinePanel(
            subtitleCues = uiState.subtitleCues,
            positionMs = player.currentPosition,
            onSeek = { ms -> player.seekTo(ms) },
            onPreview = { fromMs, toMs -> previewRange = fromMs to toMs },
            onSave = { cues -> vm.saveEditedSubtitleCues(cues) },
            // 右划某句：与跟读面板一样打开逐句编辑对话框
            onReRecognize = { cue, range -> vm.reRecognizeCue(cue, range) },
            onClose = {
                showTimeline = false
                // 恢复到进入时间轴前的位置与播放状态
                stopPreviewAndRestore()
            }
        )
    }

    if (confirmMobileResumePlay) {
        AlertDialog(
            onDismissRequest = { confirmMobileResumePlay = false },
            title = { Text(stringResource(R.string.str_pscreen_mobile_playback_title)) },
            text = { Text(stringResource(R.string.str_pscreen_mobile_playback_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmMobileResumePlay = false
                    pausedByWifi.value = false
                    player.play()
                }) {
                    Text(stringResource(R.string.str_pscreen_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmMobileResumePlay = false }) {
                    Text(stringResource(R.string.str_pscreen_cancel))
                }
            }
        )
    }
}

/**
 * 当前选中的是本地字幕（识别生成 / 导入 / 在线下载的镜像轨）、且没有识别任务在跑时，
 * 允许右划打开逐句编辑对话框（对话框里是否出现「识别」按钮由字幕来源决定）。
 */
private fun canEditSubtitleCue(uiState: PlayerUiState): Boolean =
    uiState.subtitlePatch?.running != true &&
        uiState.currentSubtitle?.isLocal == true

@Composable
private fun PlayerContent(
    uiState: com.bilibili.pure.ui.player.PlayerUiState,
    player: Player,
    speedCtl: SpeedController,
    onFullscreenToggle: () -> Unit,
    onQualitySelected: (QualityOption) -> Unit,
    onSubtitleSelected: (com.bilibili.pure.data.model.SubtitleTrack?) -> Unit,
    onShadowingToggled: () -> Unit,
    onSubtitlePositionChanged: (Float, Float) -> Unit,
    onOccluderClicked: () -> Unit = {},
    onGenerateSubtitle: () -> Unit = {},
    onImportSubtitle: () -> Unit = {},
    onExportSubtitle: () -> Unit = {},
    onManageLocalSubtitles: () -> Unit = {},
    onToggleRealtimeSubtitles: () -> Unit = {},
    onDownloadOnlineSubtitle: () -> Unit = {},
    subtitleGen: SubtitleGenUi? = null,
    onCancelSubtitleGen: () -> Unit = {},
    isFullscreen: Boolean,
    onBack: () -> Unit = {},
    isPausedByWifi: () -> Boolean = { false },
    onMobileResumePlayRequested: () -> Unit = {},
    isWifi: Boolean = true
) {
    val context = LocalContext.current
    val batteryLevel = remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    var currentTime by remember { mutableStateOf(timeFormat.format(System.currentTimeMillis())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            currentTime = timeFormat.format(System.currentTimeMillis())
        }
    }
    val controlBar = remember {
        PlayerControlBar(
            onQualitySelected,
            onSubtitleSelected,
            onShadowingToggled,
            onOccluderClicked,
            onGenerateSubtitle,
            onImportSubtitle,
            onExportSubtitle,
            onManageLocalSubtitles,
            onToggleRealtimeSubtitles,
            onDownloadOnlineSubtitle
        )
    }
    var showBackButton by remember { mutableStateOf(true) }
    var showSpeedToast by remember { mutableStateOf(false) }
    var showBrightnessOverlay by remember { mutableStateOf(false) }
    var showVolumeOverlay by remember { mutableStateOf(false) }
    var brightnessOverlayValue by remember { mutableStateOf(0.5f) }
    var volumeOverlayValue by remember { mutableStateOf(0.5f) }
    var overlayDismissKey by remember { mutableStateOf(0) }
    var observedPositionMs by remember { mutableLongStateOf(0L) }

    // 记录上一个应用的跟读状态：跟读模式只允许「点击视频画面」唤出控制条，
    // 跟读自身触发的暂停/回放等播放状态变化不允许自动弹出控制条（controllerAutoShow=false），
    // 关闭跟读时恢复自动显示。初值 false 以便在「进入页面就已是跟读状态」时也能触发隐藏。
    var lastShadowing by remember { mutableStateOf(false) }

    LaunchedEffect(player.isPlaying) {
        while (player.isPlaying) {
            observedPositionMs = player.currentPosition
            delay(100)
        }
    }

    LaunchedEffect(speedCtl.effectiveSpeed) {
        if (speedCtl.effectiveSpeed == 1.0f && !showSpeedToast) return@LaunchedEffect
        showSpeedToast = true
        delay(if (speedCtl.effectiveSpeed == 1.0f) 600 else 1500)
        showSpeedToast = false
    }

    LaunchedEffect(overlayDismissKey) {
        if (overlayDismissKey > 0) {
            delay(800)
            showBrightnessOverlay = false
            showVolumeOverlay = false
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            uiState.isLoading -> {
                CircularProgressIndicator()
            }
            uiState.error != null -> {
                LaunchedEffect(uiState.error) {
                    android.widget.Toast.makeText(context, uiState.error!!, android.widget.Toast.LENGTH_SHORT).show()
                    onBack()
                }
            }
            uiState.videoUrl != null -> {
                val exoPlayer = player
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).also { view ->
                            view.layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            view.player = exoPlayer
                            view.useController = true
                            // 跟读模式：控制条不允许自动弹出，只由用户点击画面唤出；
                            // 该设置挂在 view 实例上，PlayerView 切 P 重建时这里会重新生效。
                            view.setControllerAutoShow(!uiState.shadowingEnabled)
                            if (uiState.shadowingEnabled) view.hideController()
                            view.setShowNextButton(false)
                            view.setShowPreviousButton(false)
                            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            view.setFullscreenButtonClickListener {
                                onFullscreenToggle()
                            }

                            controlBar.attach(ctx, view, speedCtl)

                            val playPauseId = ctx.resources.getIdentifier("exo_play_pause", "id", ctx.packageName)
                            view.findViewById<View>(playPauseId)?.setOnClickListener {
                                if (AppSettings.wifiOnlyPlayback && isPausedByWifi() && !AppSettings.isWifiConnected(ctx)) {
                                    onMobileResumePlayRequested()
                                } else {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            }

                            view.setControllerVisibilityListener(object : PlayerView.ControllerVisibilityListener {
                                override fun onVisibilityChanged(visibility: Int) {
                                    showBackButton = (visibility == View.VISIBLE)
                                }
                            })
                            showBackButton = view.isControllerFullyVisible()

                            var touchStartX = 0f
                            var touchStartY = 0f
                            var isOnLeftEdge = false
                            var isOnRightEdge = false
                            var isVerticalSwipe = false

                            val gestureDetector = GestureDetector(
                                ctx,
                                object : GestureDetector.SimpleOnGestureListener() {
                                    override fun onLongPress(e: MotionEvent) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        speedCtl.startOverride()
                                    }

                                    override fun onDoubleTap(e: MotionEvent): Boolean {
                                        val p = exoPlayer as? ExoPlayer ?: return true
                                        if (p.isPlaying) {
                                            p.pause()
                                        } else {
                                            if (AppSettings.wifiOnlyPlayback && isPausedByWifi() && !AppSettings.isWifiConnected(ctx)) {
                                                onMobileResumePlayRequested()
                                            } else {
                                                p.play()
                                            }
                                        }
                                        return true
                                    }
                                }
                            )

                            val statusBarHeight = run {
                                val resourceId = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
                                if (resourceId > 0) ctx.resources.getDimensionPixelSize(resourceId) else 0
                            }

                            view.setOnTouchListener { _, event ->
                                gestureDetector.onTouchEvent(event)

                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        if (event.y < statusBarHeight) {
                                            return@setOnTouchListener false
                                        }
                                        touchStartX = event.x
                                        touchStartY = event.y
                                        val w = view.width
                                        isOnLeftEdge = w > 0 && event.x < w * 0.3f
                                        isOnRightEdge = w > 0 && event.x > w * 0.7f
                                        isVerticalSwipe = isOnLeftEdge || isOnRightEdge
                                        false
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        if (speedCtl.isOverrideActive) return@setOnTouchListener true
                                        if (isVerticalSwipe) {
                                            val dy = kotlin.math.abs(event.y - touchStartY)
                                            val dx = kotlin.math.abs(event.x - touchStartX)
                                            if (dy > dx && dy > 5f) {
                                                if (isOnLeftEdge && !showBrightnessOverlay) {
                                                    showBrightnessOverlay = true
                                                    val activity = ctx as? Activity
                                                    if (activity != null) {
                                                        val b = activity.window.attributes.screenBrightness
                                                        brightnessOverlayValue = if (b < 0f) 0.5f else b
                                                    }
                                                }
                                                if (isOnRightEdge && !showVolumeOverlay) {
                                                    showVolumeOverlay = true
                                                    val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                                    if (audioManager != null) {
                                                        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                                        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                                        volumeOverlayValue = if (max > 0) cur.toFloat() / max else 0f
                                                    }
                                                }
                                                val delta = (touchStartY - event.y) / view.height
                                                if (isOnLeftEdge) {
                                                    val activity = ctx as? Activity
                                                    if (activity != null) {
                                                        val lp = activity.window.attributes
                                                        val current = lp.screenBrightness
                                                        val newB = if (current < 0f) 0.5f + delta else current + delta
                                                        lp.screenBrightness = newB.coerceIn(0.01f, 1.0f)
                                                        activity.window.attributes = lp
                                                        brightnessOverlayValue = newB.coerceIn(0.01f, 1.0f)
                                                    }
                                                } else {
                                                    val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                                    if (audioManager != null) {
                                                        val maxV = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                                        val curV = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                                        val newV = (curV + (delta * maxV).toInt()).coerceIn(0, maxV)
                                                        if (newV != curV) {
                                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newV, 0)
                                                        }
                                                        volumeOverlayValue = newV.toFloat() / maxV
                                                    }
                                                }
                                                touchStartY = event.y
                                                return@setOnTouchListener true
                                            }
                                        }
                                        false
                                    }
                                    MotionEvent.ACTION_UP -> {
                                        if (speedCtl.isOverrideActive) {
                                            speedCtl.stopOverride()
                                            showSpeedToast = true
                                        }
                                        if (showBrightnessOverlay || showVolumeOverlay) {
                                            overlayDismissKey++
                                        }
                                        isVerticalSwipe = false
                                        false
                                    }
                                    else -> false
                                }
                            }
                        }
                    },
                    update = { pv ->
                        // 跟随读状态联动控制条自动显示；开启瞬间把已显示的控制条隐藏
                        val shadowing = uiState.shadowingEnabled
                        pv.setControllerAutoShow(!shadowing)
                        if (shadowing != lastShadowing) {
                            lastShadowing = shadowing
                            if (shadowing) pv.hideController()
                        }
                        controlBar.update(
                            speedCtl.baseSpeed,
                            uiState.currentQuality,
                            uiState.availableQualities,
                            uiState.availableSubtitles,
                            uiState.currentSubtitle,
                            uiState.subtitleEnabled,
                            uiState.shadowingEnabled,
                            // 能走到这里说明已有播放地址（videoUrl 非空），本地字幕随时可生成/导入
                            newCanGenerateLocal = true,
                            newCanExportLocal = uiState.currentSubtitle?.let {
                                it.isLocal && isRecognizedSubtitleSource(it.localSource)
                            } == true && uiState.subtitleCues.isNotEmpty(),
                            newHasLocalSubtitles = uiState.availableSubtitles.any { it.isLocal },
                            newRealtimeEnabled = uiState.realtimeSubtitlesEnabled,
                            // 本视频只要有在线字幕轨，就可以「下载在线字幕」（弹窗里再选具体几条）
                            newHasOnlineSubtitles = uiState.availableSubtitles.any { !it.isLocal }
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (isFullscreen && showBackButton) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(36.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.str_pscreen_back_to_video),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = currentTime,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.Center)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                ) {
                    Icon(
                        imageVector = if (isWifi) Icons.Filled.Wifi else Icons.Filled.SignalCellularAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isWifi) "WiFi" else stringResource(R.string.str_pscreen_mobile_data),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "·",
                        color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.BatteryStd,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$batteryLevel%",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        if (showSpeedToast) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "%.1fx".format(speedCtl.effectiveSpeed),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        // 字幕识别进行中：播放页内进度与取消入口
        subtitleGen?.let { gen ->
            SubtitleGenProgressChip(
                gen = gen,
                onCancel = onCancelSubtitleGen,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 52.dp)
            )
        }


        if (!uiState.shadowingEnabled) {
            SubtitleOverlay(
                cues = uiState.subtitleCues,
                currentPositionMs = observedPositionMs,
                offsetX = uiState.subtitleOffsetX,
                offsetY = uiState.subtitleOffsetY,
                onPositionChanged = onSubtitlePositionChanged,
                modifier = Modifier.fillMaxSize()
            )
        }

        AnimatedVisibility(
            visible = showBrightnessOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Box(
                modifier = Modifier
                    .padding(start = 48.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.BrightnessHigh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${(brightnessOverlayValue * 100).toInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(100.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(brightnessOverlayValue)
                                .align(Alignment.BottomCenter)
                                .background(Color.White, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showVolumeOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 48.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${(volumeOverlayValue * 100).toInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(100.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(volumeOverlayValue)
                                .align(Alignment.BottomCenter)
                                .background(Color.White, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}
