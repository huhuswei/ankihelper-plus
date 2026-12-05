package com.bilibili.pure.ui.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.R
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.asr.AudioSource
import com.bilibili.pure.data.asr.RealtimeSubtitleController
import com.bilibili.pure.data.asr.SubtitleGenManager
import com.bilibili.pure.data.asr.engine.AsrEngineRegistry
import com.bilibili.pure.data.asr.engine.MissingAsrModel
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.local.LocalSubtitleStore
import com.bilibili.pure.data.local.PlaybackProgressManager
import com.bilibili.pure.data.local.SubtitlePreference
import com.bilibili.pure.data.local.SubtitlePreferenceManager
import com.bilibili.pure.data.model.*
import com.bilibili.pure.data.download.DownloadManager
import com.bilibili.pure.data.repository.BilibiliRepository
import com.bilibili.pure.util.SubtitleFormatParser
import com.bilibili.pure.util.SubtitleParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import com.bilibili.pure.util.shortenModelDisplayName

enum class PlaybackSource { ONLINE, LOCAL }

/** 实时字幕每新增这么多条就增量落盘一次（避免退出播放页丢结果）。 */
private const val REALTIME_AUTOSAVE_STEP = 10

/**
 * 旧版本字幕偏好里表示「该视频用实时识别模式」的标记值。
 * 现在不再据此启动实时识别；读取时改为恢复已保存的实时识别字幕（若有）。
 */
private const val LEGACY_REALTIME_PREF_LAN = "realtime"

/** 实时识别字幕轨的固定 id：同一引擎+模型共用一条，内容按缺失区间追加。 */
private fun realtimeTrackId(engineId: String, modelId: String) = "${engineId}_${modelId}_realtime"

/** 在线字幕保存成本地轨后的固定 id（同一语言覆盖）。 */
private fun onlineTrackId(lan: String) = "online_$lan"

/** 实时识别字幕轨的标题：完成后带「已完成」标记，便于区分与避免重复提示。 */
private fun realtimeTrackTitle(engineName: String, modelName: String, completed: Boolean) =
    BilibiliApp.instance.getString(
        if (completed) R.string.str_pvm_realtime_track_done else R.string.str_pvm_realtime_track,
        shortenModelDisplayName(modelName)
    )

/**
 * 实时字幕落盘的进程级作用域：退出播放页时 ViewModel 会被清理、viewModelScope 会被取消，
 * 用它保存才能把最后一段字幕写完。
 */
private val realtimePersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** 字幕生成任务的 UI 状态。 */
data class SubtitleGenUi(
    val videoTitle: String,
    val phase: SubtitleGenManager.Phase,
    val percent: Int,
    val message: String
)

/** 本地字幕管理（多选删除）弹窗里的一条。 */
data class LocalSubtitleItem(val id: String, val title: String, val cueCount: Int)

/** 本地字幕管理（多选删除）弹窗状态。 */
data class LocalSubtitleManageUi(
    val key: String,
    val items: List<LocalSubtitleItem>,
    val selected: Set<String> = emptySet()
)

/** 「下载在线字幕」弹窗的一项。 */
data class OnlineSubtitleItem(
    /** 字幕语言标识，作为选择与存储 id 的键（本地轨 id 为 online_<lan>）。 */
    val lan: String,
    val title: String,
    /** 本地已经存过这条轨的内容（仍可再下，用于刷新）。 */
    val downloaded: Boolean = false
)

/** 「下载在线字幕」弹窗状态。 */
data class OnlineDownloadUi(
    val key: String,
    val items: List<OnlineSubtitleItem>,
    val selected: Set<String> = emptySet()
)

/** 逐句重识别（右划句子）的 UI 状态。 */
data class SubtitlePatchUi(
    val running: Boolean = false,
    val percent: Int = 0,
    val message: String = "",
    val confirm: Boolean = false,
    val text: String = "",
    val originalText: String = "",
    val rawStart: Int = 0,
    val rawEnd: Int = 0,
    val trackId: String = "",
    val trackKey: String = "",
    /** 该句音频区间（毫秒）：既是重识别范围，也是可微调的起止时间。 */
    val fromMs: Long = 0L,
    val toMs: Long = 0L,
    /** 打开对话框时的原始起止（毫秒），用于判断时间是否被改过。 */
    val originalFromMs: Long = 0L,
    val originalToMs: Long = 0L,
    /** 待选合并方向：确认框让位给「并入上一句还是下一句」。 */
    val mergePrompt: Boolean = false,
    /**
     * 这次方向选择是「保存空内容」触发的（而不是点「合并」按钮）：
     * 空内容没什么可编辑的，选完方向直接落盘，不用再回编辑框。
     */
    val blankPrompt: Boolean = false,
    /**
     * 已选好合并方向、等点「保存」：这时 rawStart..rawEnd 是合并后的整段，
     * 保存会把这一段并成一条。true 并入上一句、false 并入下一句、null 表示没合并。
     */
    val mergeToPrev: Boolean? = null,
    /** 该轨生成时用的引擎/模型，作为模型选择框的默认项。 */
    val engineId: String = "",
    val modelId: String = "",
    /**
     * 是否显示「识别」（语音重识别）按钮：只有语音识别生成的轨才有音频对应的识别能力；
     * 导入 / 在线下载的轨可以编辑文本与时间，但不能重新识别。
     */
    val canRecognize: Boolean = false
)

/** 模型选择框的用途：选择后接着做什么。 */
enum class AsrPickerPurpose { REALTIME, PATCH }

/** 识别模型选择框状态（实时字幕 / 逐句重识别共用）。 */
data class AsrPickerUi(
    val purpose: AsrPickerPurpose,
    val title: String,
    val engineId: String = "",
    val modelId: String = ""
)

data class PlayerUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val videoUrl: String? = null,
    val videoInfo: VideoInfo? = null,
    val currentBvid: String = "",
    val currentAid: Long = 0L,
    val currentPage: VideoPage? = null,
    val pages: List<VideoPage> = emptyList(),
    val title: String = "",
    val resumePositionMs: Long = 0L,
    val availableQualities: List<QualityOption> = emptyList(),
    val currentQuality: QualityOption? = null,
    val dashVideo: DashStream? = null,
    val dashAudio: DashStream? = null,
    val isDash: Boolean = false,
    val localFiles: Map<Long, String> = emptyMap(),
    val availableSubtitles: List<SubtitleTrack> = emptyList(),
    val currentSubtitle: SubtitleTrack? = null,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val subtitleEnabled: Boolean = false,
    val shadowingEnabled: Boolean = false,
    val subtitleOffsetX: Float = 0f,
    val subtitleOffsetY: Float = 0f,
    val subtitleGen: SubtitleGenUi? = null,
    val subtitlePatch: SubtitlePatchUi? = null,
    /** 识别模型选择框（实时字幕 / 逐句重识别）。 */
    val asrPicker: AsrPickerUi? = null,
    val localSubtitleManage: LocalSubtitleManageUi? = null,
    /** 「下载在线字幕」弹窗状态（非空即显示）。 */
    val onlineDownload: OnlineDownloadUi? = null,
    /** 实时字幕（边播边识别）是否开启。 */
    val realtimeSubtitlesEnabled: Boolean = false,
    /** 当前视频（分 P）是否有本地字幕（没有则「加入视频词典」不可选）。 */
    val hasLocalSubtitles: Boolean = false,
    /** 当前视频（分 P）是否已加入「视频词典」整理列表。 */
    val inVideoDictionary: Boolean = false,
    /** 生成失败且缺少宿主引擎模型时的跳转提示（UI 消费后清空）。 */
    val missingAsrModel: MissingAsrModel? = null,
    /** 一次性提示（UI 消费后调用 [PlayerViewModel.consumeMessage] 清空）。 */
    val message: String? = null
)

class PlayerViewModel(
    private val repository: BilibiliRepository = BilibiliRepository(),
    private val playbackProgressManager: PlaybackProgressManager = PlaybackProgressManager(
        BilibiliApp.instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    ),
    private val subtitlePreferenceManager: SubtitlePreferenceManager = SubtitlePreferenceManager(
        BilibiliApp.instance.getSharedPreferences("bili_prefs", Context.MODE_PRIVATE)
    )
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var cachedDashData: DashData? = null

    /** 字幕选择的代数：用于丢弃晚到的旧内容请求。 */
    private var subtitleSelectionGeneration = 0

    /** 「加入词典」操作的代数：同一视频（分 P）快速勾选/取消时丢弃已被取代的操作。 */
    private val dictionaryRequestSerials = ConcurrentHashMap<String, Int>()

    fun load(
        bvid: String,
        cid: Long? = null,
        source: PlaybackSource = PlaybackSource.ONLINE,
        forcedSeekMs: Long? = null,
        pageIndex: Int? = null
    ) {
        Log.d(BilibiliApp.TAG, "PlayerVM: load bvid=$bvid cid=$cid source=$source forcedSeekMs=$forcedSeekMs pageIndex=$pageIndex")
        viewModelScope.launch {
            if (source == PlaybackSource.LOCAL) {
                // 下载会话：只查「已完成」的下载记录，离线可活；不碰网络
                val completed = DownloadManager.getInstance(BilibiliApp.instance)
                    .getDownloads()
                    .filter { it.bvid == bvid && it.status == DownloadInfo.STATUS_COMPLETED }
                    .sortedBy { it.page }
                if (completed.isEmpty()) {
                    _uiState.value = PlayerUiState(
                        isLoading = false,
                        error = BilibiliApp.instance.getString(R.string.str_pvm_no_local_download)
                    )
                    return@launch
                }
                val pages = completed.map { VideoPage(cid = it.cid, page = it.page, part = it.part, duration = 0) }
                val current = completed.find { it.cid == cid } ?: completed.first()
                val currentPage = pages.find { it.cid == current.cid } ?: pages.first()
                _uiState.value = PlayerUiState(
                    isLoading = false,
                    videoUrl = "file://${current.filePath}",
                    currentBvid = bvid,
                    currentAid = 0L,
                    pages = pages,
                    currentPage = currentPage,
                    title = completed.first().title,
                    isDash = false,
                    localFiles = completed.associate { it.cid to it.filePath }
                )
                loadLocalSubtitles(currentPage.cid)
                return@launch
            }

            // 在线会话：纯联网，localFiles 留空（不混本地文件）
            _uiState.value = PlayerUiState(isLoading = true)

            repository.getVideoInfo(bvid)
                .onSuccess { info ->
                val pages = info.pages?.ifEmpty {
                    listOf(VideoPage(info.cid, 1, "", info.pages?.firstOrNull()?.duration ?: 0))
                } ?: listOf(VideoPage(info.cid, 1, "", 0))

                val firstPage = pages.first()

                val lastPageCid = playbackProgressManager.lastCid(info.aid)
                val startPage = cid?.let { pages.find { p -> p.cid == it } }
                    ?: pageIndex?.let { idx -> pages.getOrNull(idx - 1) }
                    ?: lastPageCid?.let { pages.find { p -> p.cid == it } }
                    ?: firstPage

                val historyMs = (playbackProgressManager.load(info.aid, startPage.cid) ?: 0L) * 1000L
                // forcedSeekMs 非空表示「从外部链接/回跳进入」，覆盖历史进度
                val resumeMs = forcedSeekMs ?: historyMs

                _uiState.value = _uiState.value.copy(
                    videoInfo = info,
                    currentBvid = info.bvid,
                    currentAid = info.aid,
                    pages = pages,
                    currentPage = startPage,
                    title = info.title,
                    resumePositionMs = resumeMs,
                    localFiles = emptyMap()
                )
                Log.d(BilibiliApp.TAG, "PlayerVM: resume aid=${info.aid} -> pageCid=${startPage.cid} resumeMs=${resumeMs}")
                loadPlayUrlDash(bvid, startPage.cid)
                loadSubtitles(info.aid, startPage.cid)
            }
            .onFailure { e ->
                Log.e(BilibiliApp.TAG, "PlayerVM: load failed", e)
                _uiState.value = PlayerUiState(
                    isLoading = false,
                    error = e.message ?: BilibiliApp.instance.getString(R.string.str_pvm_load_failed)
                )
            }
        }
    }

    fun selectPage(page: VideoPage) {
        // 切分 P：实时字幕绑的是上一 P 的音频，先停止（结果照常保存）
        if (_uiState.value.realtimeSubtitlesEnabled) {
            stopRealtimeSubtitles(save = true)
        }
        // 本地已下载的分 P：直接切本地文件，不联网；字幕只可能是本地字幕库里的
        val localPath = _uiState.value.localFiles[page.cid]
        if (localPath != null) {
            Log.d(BilibiliApp.TAG, "PlayerVM: selectPage local page=${page.page} cid=${page.cid}")
            _uiState.value = _uiState.value.copy(
                currentPage = page,
                videoUrl = "file://$localPath",
                isDash = false,
                isLoading = false,
                availableSubtitles = emptyList(),
                currentSubtitle = null,
                subtitleCues = emptyList(),
                subtitleEnabled = false,
                shadowingEnabled = false
            )
            loadLocalSubtitles(page.cid)
            return
        }

        val info = _uiState.value.videoInfo ?: return
        val bvid = info.bvid
        Log.d(BilibiliApp.TAG, "PlayerVM: selectPage page=${page.page} cid=${page.cid} part=${page.part}")

        // Resume this page's own progress (never inherit the previous page's position).
        val resumeMs = (playbackProgressManager.load(info.aid, page.cid) ?: 0L) * 1000L

        // 切换到新分 P：先清空上一分 P 的字幕状态，避免旧字幕残留，
        // 随后 loadSubtitles 会按新分 P 的持久化偏好重新加载字幕。
        _uiState.value = _uiState.value.copy(
            currentPage = page,
            resumePositionMs = resumeMs,
            isLoading = true,
            videoUrl = null,
            availableSubtitles = emptyList(),
            currentSubtitle = null,
            subtitleCues = emptyList(),
            subtitleEnabled = false,
            shadowingEnabled = false
        )
        loadPlayUrlDash(bvid, page.cid)
        loadSubtitles(info.aid, page.cid)
    }

    fun selectQuality(quality: QualityOption) {
        val bvid = _uiState.value.videoInfo?.bvid ?: return
        val cid = _uiState.value.currentPage?.cid ?: return
        if (quality.quality == _uiState.value.currentQuality?.quality) return
        Log.d(BilibiliApp.TAG, "PlayerVM: selectQuality qn=${quality.quality} desc=${quality.description}")

        val dash = cachedDashData ?: return
        val videoStream = pickVideoStream(dash.video, quality.quality) ?: return
        val audioStream = dash.audio?.firstOrNull() ?: dash.flac?.audio

        val url = videoStream.getUrl()
        _uiState.value = _uiState.value.copy(
            currentQuality = quality,
            videoUrl = url,
            dashVideo = videoStream,
            dashAudio = audioStream,
            isDash = true
        )
    }

    /**
     * 播放地址过期/网络错误后重新拉当前分 P 的播放地址。
     *
     * 跟读等长时间停留的场景里 B 站播放 URL 会过期，ExoPlayer 报错后停在 IDLE，
     * 此时 seekTo/play 都不会有反应，看起来像「点字幕没反应」，重进播放页才会重新取地址。
     * 这里复用正常加载路径；PlayerScreen 拿到新 videoUrl 后会重建媒体源并回到原位置。
     */
    fun reloadPlayUrl() {
        val st = _uiState.value
        val bvid = st.videoInfo?.bvid ?: return
        val cid = st.currentPage?.cid ?: return
        // 本地文件没有过期问题，重拉 DASH 反而会切错源
        if (st.videoUrl?.startsWith("file://") == true) return
        Log.d(BilibiliApp.TAG, "PlayerVM: reloadPlayUrl bvid=$bvid cid=$cid")
        if (st.error != null) _uiState.value = st.copy(error = null)
        loadPlayUrlDash(bvid, cid)
    }

    fun reportProgress(aid: Long, cid: Long, progress: Long, duration: Long = 0L) {
        if (BilibiliApi.loginCookies.isNotBlank()) {
            viewModelScope.launch {
                repository.reportProgress(aid, cid, progress)
            }
        }
        if (duration > 0) {
            playbackProgressManager.save(aid, cid, progress, duration)
        }
    }

    private fun loadPlayUrlDash(bvid: String, cid: Long) {
        viewModelScope.launch {
            repository.getPlayUrlDash(bvid, cid)
                .onSuccess { playUrlInfo ->
                    // 切 P 后旧请求可能才返回：只认当前分 P 的结果
                    if (_uiState.value.currentPage?.cid != cid) return@onSuccess
                    Log.d(BilibiliApp.TAG, "PlayerVM: dash loaded, accept=${playUrlInfo.accept_quality}")
                    val dash = playUrlInfo.dash
                    if (dash != null) {
                        cachedDashData = dash

                        val qualities = buildQualityList(playUrlInfo)
                        val defaultQuality = qualities.firstOrNull()

                        val videoStream = defaultQuality?.let { pickVideoStream(dash.video, it.quality) }
                        val audioStream = dash.audio?.firstOrNull() ?: dash.flac?.audio

                        val videoUrl = videoStream?.getUrl()

                        _uiState.value = _uiState.value.copy(
                            videoUrl = videoUrl,
                            availableQualities = qualities,
                            currentQuality = defaultQuality,
                            dashVideo = videoStream,
                            dashAudio = audioStream,
                            isDash = true,
                            isLoading = false
                        )
                        Log.d(BilibiliApp.TAG, "PlayerVM: default quality=${defaultQuality?.description} videoUrl=${videoUrl?.take(80)}")
                    } else {
                        val url = playUrlInfo.durl?.firstOrNull()?.url
                        if (url != null) {
                            _uiState.value = _uiState.value.copy(
                                videoUrl = url,
                                isDash = false,
                                isLoading = false
                            )
                        } else {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = BilibiliApp.instance.getString(R.string.str_pvm_cannot_get_play_url)
                            )
                        }
                    }
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "PlayerVM: loadPlayUrlDash failed", e)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message
                            ?: BilibiliApp.instance.getString(R.string.str_pvm_load_play_url_failed)
                    )
                }
        }
    }

    private fun buildQualityList(playUrlInfo: PlayUrlInfo): List<QualityOption> {
        val acceptQuality = playUrlInfo.accept_quality ?: return emptyList()
        val acceptDesc = playUrlInfo.accept_description ?: return emptyList()

        return acceptQuality.zip(acceptDesc).map { (q, desc) ->
            QualityOption(quality = q, description = desc)
        }
    }

    private fun pickVideoStream(videos: List<DashStream>?, targetQuality: Int): DashStream? {
        if (videos.isNullOrEmpty()) return null

        val matching = videos.filter { it.id == targetQuality }
        if (matching.isNotEmpty()) {
            return matching.minByOrNull { it.bandwidth } ?: matching.first()
        }

        val lower = videos.filter { it.id < targetQuality }
        if (lower.isNotEmpty()) {
            return lower.maxByOrNull { it.id } ?: lower.first()
        }

        return videos.minByOrNull { it.id }
    }

    private fun loadSubtitles(aid: Long, cid: Long) {
        viewModelScope.launch {
            repository.getSubtitleTracks(aid, cid)
                .onSuccess { tracks ->
                    // 切 P 后旧请求可能才返回：只认当前分 P 的结果，避免 P2 显示 P1 字幕
                    if (_uiState.value.currentPage?.cid != cid) return@onSuccess
                    Log.d(BilibiliApp.TAG, "loadSubtitles: ${tracks.size} tracks")
                    val sortedTracks = tracks.sortedWith(
                        compareBy<SubtitleTrack> { it.type }.thenBy { it.lan }
                    )
                    publishSubtitles(sortedTracks, aid, cid)
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "loadSubtitles failed", e)
                    if (_uiState.value.currentPage?.cid != cid) return@onFailure
                    // 在线轨拉取失败时本地字幕仍可用
                    publishSubtitles(emptyList(), aid, cid)
                }
        }
    }

    /** 本地会话（无 aid）：只加载本地字幕库并恢复上次选择。 */
    private fun loadLocalSubtitles(cid: Long) {
        publishSubtitles(emptyList(), 0L, cid)
    }

    /** 合并在线轨与本地字幕轨，恢复按视频持久化的选择/偏移，并应用跟读总开关。 */
    private fun publishSubtitles(remoteTracks: List<SubtitleTrack>, aid: Long, cid: Long) {
        val st = _uiState.value
        // 结果可能来自已切走的分 P：直接丢弃
        if (st.currentPage?.cid != cid) return
        val allTracks = remoteTracks + localTracks(st.currentBvid, cid)
        _uiState.value = st.copy(availableSubtitles = allTracks)

        // 「加入视频词典」状态随本地字幕轨变化
        refreshDictionaryState()

        // 本地字幕文件不存视频标题，播放页知道标题后回填（旧文件也能在词典页显示视频名）
        if (st.currentBvid.isNotBlank() && st.title.isNotBlank()) {
            val bvid = st.currentBvid
            val title = st.title
            viewModelScope.launch(Dispatchers.IO) {
                LocalSubtitleStore.updateVideoTitle(BilibiliApp.instance, bvid, cid, title)
            }
        }

        var preferenceApplied = false
        var explicitlyOff = false
        val saved = subtitlePreferenceManager.load(aid, cid)
        Log.d(
            BilibiliApp.TAG,
            "publishSubtitles: cid=$cid remote=${remoteTracks.size} local=${allTracks.size - remoteTracks.size} " +
                "saved={lan=${saved?.lan} enabled=${saved?.enabled} userChosen=${saved?.userChosen}} " +
                "priority=${AppSettings.subtitlePriority}"
        )
        if (saved != null) {
            // 偏移无论如何都恢复（与选择来源无关）
            _uiState.value = _uiState.value.copy(
                subtitleOffsetX = saved.offsetX,
                subtitleOffsetY = saved.offsetY
            )
            when {
                // 旧版本保存的实时模式：不再自动启动实时识别；
                // 上次退出时实时是开的，就直接恢复已保存的实时字幕（没有则正常选轨）
                saved.lan == LEGACY_REALTIME_PREF_LAN -> {
                    if (saved.enabled) {
                        val realtimeTrack = allTracks.lastOrNull {
                            it.isLocal && it.localMode == LOCAL_SUBTITLE_MODE_REALTIME
                        }
                        if (realtimeTrack != null) {
                            selectSubtitle(realtimeTrack)
                            preferenceApplied = true
                        }
                    }
                }
                // 其它用户手动选择/关闭
                saved.userChosen && saved.enabled && saved.lan.isNotBlank() -> {
                    val matched = allTracks.find { it.lan == saved.lan }
                    if (matched != null) {
                        selectSubtitle(matched)
                        preferenceApplied = true
                    }
                }
                saved.userChosen && !saved.enabled -> explicitlyOff = true
            }
        }

        // 播放时不会自动启动实时识别：按「优先字幕来源」挑一条已有字幕（自动选择不落盘）
        if (!preferenceApplied && !explicitlyOff && _uiState.value.currentSubtitle == null) {
            val picked = pickPreferredTrack(allTracks)
            Log.d(
                BilibiliApp.TAG,
                "自动选轨: lan=${picked?.lan} local=${picked?.isLocal} realtime=${picked?.localMode}"
            )
            picked?.let { selectSubtitle(it, persist = false) }
        }

        // 影子跟读为全局总开关（控制栏按钮持久化）：有字幕的视频自动进入跟读
        applyGlobalShadowing(allTracks)
    }

    /**
     * 按「优先字幕来源」挑一条已有字幕轨。
     * 「实时」不再启动识别，而是优先使用之前保存下来的实时识别字幕（属于本地字幕）；
     * 没有时按 本地 → 在线 回退。其余来源没有可用轨时回退到另一类。
     */
    private fun pickPreferredTrack(tracks: List<SubtitleTrack>): SubtitleTrack? {
        if (tracks.isEmpty()) return null
        fun isRealtimeTrack(t: SubtitleTrack) =
            t.isLocal && t.localMode == LOCAL_SUBTITLE_MODE_REALTIME

        val online = { tracks.firstOrNull { !it.isLocal } }
        // 有多条已保存的实时识别字幕时，用最新的一条
        val realtimeLocal = { tracks.lastOrNull { isRealtimeTrack(it) } }
        // 本地优先离线生成/导入的；只有实时保存的字幕时，「本地」也接受它
        val local = {
            tracks.firstOrNull { it.isLocal && !isRealtimeTrack(it) }
                ?: tracks.firstOrNull { it.isLocal }
        }

        val order = when (AppSettings.subtitlePriority) {
            AppSettings.SUBTITLE_PRIORITY_LOCAL -> listOf(local, online)
            AppSettings.SUBTITLE_PRIORITY_REALTIME -> listOf(realtimeLocal, local, online)
            else -> listOf(online, local)
        }
        for (pick in order) {
            pick()?.let { return it }
        }
        return null
    }

    private fun localTracks(bvid: String, cid: Long): List<SubtitleTrack> {
        if (bvid.isBlank() || cid <= 0) return emptyList()
        val key = LocalSubtitleStore.key(bvid, cid)
        return LocalSubtitleStore.list(BilibiliApp.instance, key)
            .map { LocalSubtitleStore.toSubtitleTrack(key, it) }
    }

    /** 重新读取当前视频的本地字幕轨（生成完成/导入后），保留在线轨。 */
    private fun refreshLocalTracks() {
        val st = _uiState.value
        val cid = st.currentPage?.cid ?: return
        val remote = st.availableSubtitles.filter { !it.isLocal }
        _uiState.value = st.copy(availableSubtitles = remote + localTracks(st.currentBvid, cid))
        refreshDictionaryState()
    }

    /**
     * 刷新「加入视频词典」状态：只有存在本地字幕时才真正加入；
     * 当前是在线字幕时也可点击，加入前会自动下载（见 [setInVideoDictionary]）。
     * 字幕被删除后本地轨为空，会自动变为未加入（不再出现在视频词典列表里）。
     */
    private fun refreshDictionaryState() {
        val st = _uiState.value
        val bvid = st.currentBvid
        val cid = st.currentPage?.cid ?: return
        if (bvid.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val hasLocal = LocalSubtitleStore
                .list(BilibiliApp.instance, LocalSubtitleStore.key(bvid, cid)).isNotEmpty()
            val inDict = hasLocal &&
                LocalSubtitleStore.isInDictionary(BilibiliApp.instance, bvid, cid)
            withContext(Dispatchers.Main) {
                val cur = _uiState.value
                if (cur.currentPage?.cid != cid) return@withContext
                _uiState.value = cur.copy(hasLocalSubtitles = hasLocal, inVideoDictionary = inDict)
            }
        }
    }

    /**
     * 勾选/取消「加入视频词典」：勾选后自动整理该视频（分 P）的本地字幕，
     * 取消后完全删除它的词典内容；分别等价于视频词典页的「整理」与归档页的「完全删除」。
     * 还没有本地字幕、但当前选中的是在线字幕时，先自动把当前在线字幕下载成本地轨再加入。
     */
    fun setInVideoDictionary(enabled: Boolean) {
        val st = _uiState.value
        val bvid = st.currentBvid
        val cid = st.currentPage?.cid ?: return
        if (bvid.isBlank()) return
        val requestKey = "$bvid|$cid"
        val serial = (dictionaryRequestSerials[requestKey] ?: 0) + 1
        dictionaryRequestSerials[requestKey] = serial
        // 立即反馈勾选状态；后台操作完成后 refreshDictionaryState 会按实际存储纠正
        _uiState.value = _uiState.value.copy(inVideoDictionary = enabled)
        viewModelScope.launch(Dispatchers.IO) {
            var hasLocal = LocalSubtitleStore
                .list(BilibiliApp.instance, LocalSubtitleStore.key(bvid, cid)).isNotEmpty()
            var preferredTrackId = st.currentSubtitle
                ?.takeIf { it.isLocal }
                ?.localId
                ?.takeIf { it.isNotBlank() }
            if (enabled && !hasLocal) {
                val current = st.currentSubtitle
                if (current == null || current.isLocal || current.subtitleUrl.isBlank()) {
                    withContext(Dispatchers.Main) {
                        setMessage(
                            BilibiliApp.instance.getString(R.string.str_shadow_dict_add_failed)
                        )
                        refreshDictionaryState()
                    }
                    return@launch
                }
                // 当前在线轨的内容通常已在内存里；没有时按 subtitle_url 拉取
                val cues = st.subtitleCues.ifEmpty {
                    repository.getSubtitleContent(current.subtitleUrl).getOrNull()?.body.orEmpty()
                }
                if (cues.isEmpty() || !saveOnlineTrack(bvid, cid, current, cues, st.title)) {
                    withContext(Dispatchers.Main) {
                        setMessage(BilibiliApp.instance.getString(R.string.str_pvm_save_failed))
                        refreshDictionaryState()
                    }
                    return@launch
                }
                hasLocal = true
                preferredTrackId = onlineTrackId(current.lan)
            }
            if (enabled && !hasLocal) {
                withContext(Dispatchers.Main) {
                    setMessage(BilibiliApp.instance.getString(R.string.str_shadow_dict_add_failed))
                    refreshDictionaryState()
                }
                return@launch
            }

            // 下载在线字幕可能耗时，期间用户可能已再次点击；被取代的操作不再执行
            if (dictionaryRequestSerials[requestKey] != serial) return@launch
            val result = VideoDictionaryHost.apply(
                BilibiliApp.instance, bvid, cid, enabled, preferredTrackId
            )
            if (result == null) {
                // 宿主未注入（bilibili 模块独立运行）：保持旧行为，只记录标记
                LocalSubtitleStore.setInDictionary(BilibiliApp.instance, bvid, cid, enabled)
            }
            val stillCurrent = dictionaryRequestSerials[requestKey] == serial
            withContext(Dispatchers.Main) {
                // 已被后续点击取代：交给最新一次操作刷新状态，避免旧结果闪回
                if (!stillCurrent) return@withContext
                // 自动下载的字幕轨要立刻出现在字幕菜单里
                if (enabled) refreshLocalTracks()
                refreshDictionaryState()
                result?.let { showDictionaryApplyResult(enabled, it) }
            }
        }
    }

    /** 提示自动整理 / 完全删除的结果。 */
    private fun showDictionaryApplyResult(
        enabled: Boolean,
        result: VideoDictionaryApplyResult
    ) {
        val message = when {
            !enabled && result.success -> R.string.str_shadow_dict_removed
            !enabled -> R.string.str_shadow_dict_remove_failed
            !result.success -> R.string.str_shadow_dict_add_failed
            result.tracks > 0 -> R.string.str_shadow_dict_indexed
            result.skipped > 0 -> R.string.str_shadow_dict_already_indexed
            else -> R.string.str_shadow_dict_no_indexable
        }
        setMessage(
            if (message == R.string.str_shadow_dict_indexed) {
                BilibiliApp.instance.getString(message, result.entries)
            } else {
                BilibiliApp.instance.getString(message)
            }
        )
    }

    private fun applyGlobalShadowing(sortedTracks: List<SubtitleTrack>) {
        val want = AppSettings.shadowingEnabled && sortedTracks.isNotEmpty()
        if (!want) {
            _uiState.value = _uiState.value.copy(shadowingEnabled = false)
            return
        }
        val st = _uiState.value
        if (st.currentSubtitle == null || !st.subtitleEnabled) {
            val track = st.currentSubtitle ?: pickPreferredTrack(sortedTracks) ?: return
            selectSubtitle(track, persist = false)
        }
        _uiState.value = _uiState.value.copy(shadowingEnabled = true)
    }

    /**
     * 选择字幕轨。
     * [persist] 为 false 表示这是程序自动选择（如按「优先字幕来源」挑轨、跟读总开关自动启用），
     * 不写入本视频的字幕偏好——否则会自动选中被当成"用户手动选择"永久占住，
     * 之后改设置也不会生效。
     *
     * 只负责切换与拉取内容，不落盘：想留在本地要用菜单里的「下载在线字幕」
     * （见 [openOnlineSubtitleDownload]）。
     */
    fun selectSubtitle(track: SubtitleTrack?, persist: Boolean = true) {
        val st = _uiState.value
        val aid = st.currentAid
        val cid = st.currentPage?.cid ?: return
        // 每次选择递增：异步拉取字幕内容回来时，只有仍是"最新一次选择"才允许写入，
        // 否则晚到的旧请求会把手动选择的结果覆盖掉（表现为"选了又变回在线"）。
        val generation = ++subtitleSelectionGeneration
        Log.d(
            BilibiliApp.TAG,
            "selectSubtitle: lan=${track?.lan} local=${track?.isLocal} persist=$persist gen=$generation"
        )

        if (track == null) {
            _uiState.value = st.copy(
                currentSubtitle = null,
                subtitleCues = emptyList(),
                subtitleEnabled = false,
                shadowingEnabled = false
            )
            if (persist) {
                subtitlePreferenceManager.save(aid, cid, SubtitlePreference(
                    lan = "", enabled = false,
                    offsetX = _uiState.value.subtitleOffsetX,
                    offsetY = _uiState.value.subtitleOffsetY,
                    userChosen = true
                ))
            }
            return
        }

        _uiState.value = st.copy(
            currentSubtitle = track,
            subtitleEnabled = true
        )
        if (persist) {
            subtitlePreferenceManager.save(aid, cid, SubtitlePreference(
                lan = track.lan, enabled = true,
                offsetX = _uiState.value.subtitleOffsetX,
                offsetY = _uiState.value.subtitleOffsetY,
                userChosen = true
            ))
        }

        // 本地字幕（识别生成/导入/在线镜像）内容在本地库里，不走网络
        if (track.isLocal) {
            val local = LocalSubtitleStore.get(BilibiliApp.instance, track.localKey, track.localId)
            _uiState.value = _uiState.value.copy(subtitleCues = local?.cues ?: emptyList())
            return
        }

        viewModelScope.launch {
            repository.getSubtitleContent(track.subtitleUrl)
                .onSuccess { body ->
                    // 内容拉取期间可能切了分 P 或换了字幕轨：只认仍然有效的结果
                    val cur = _uiState.value
                    if (cur.currentPage?.cid != cid || !track.sameTrack(cur.currentSubtitle)) {
                        Log.d(BilibiliApp.TAG, "丢弃过期字幕内容: lan=${track.lan} gen=$generation")
                        return@onSuccess
                    }
                    if (generation != subtitleSelectionGeneration) {
                        Log.d(BilibiliApp.TAG, "丢弃旧选择结果: lan=${track.lan} gen=$generation")
                        return@onSuccess
                    }
                    Log.d(BilibiliApp.TAG, "selectSubtitle: ${body.body.size} cues")
                    _uiState.value = cur.copy(subtitleCues = body.body)
                }
                .onFailure { e ->
                    Log.e(BilibiliApp.TAG, "selectSubtitle failed", e)
                }
        }
    }

    // ---------------- 下载在线字幕（多选） ----------------

    /** 打开「下载在线字幕」弹窗：列出当前视频的全部在线字幕轨，标出已经下载过的。 */
    fun openOnlineSubtitleDownload() {
        val st = _uiState.value
        val cid = st.currentPage?.cid ?: return
        val online = st.availableSubtitles.filter { !it.isLocal && it.subtitleUrl.isNotBlank() }
        if (online.isEmpty()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_no_online_subtitle))
            return
        }
        if (st.currentBvid.isBlank()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_video_info_not_ready))
            return
        }
        viewModelScope.launch {
            val key = LocalSubtitleStore.key(st.currentBvid, cid)
            val existing = withContext(Dispatchers.IO) {
                LocalSubtitleStore.list(BilibiliApp.instance, key).map { it.id }.toSet()
            }
            val items = online.map {
                OnlineSubtitleItem(
                    lan = it.lan,
                    title = it.displayName,
                    downloaded = "online_${it.lan}" in existing
                )
            }
            _uiState.value = _uiState.value.copy(onlineDownload = OnlineDownloadUi(key, items))
        }
    }

    fun toggleOnlineDownloadSelection(lan: String) {
        val ui = _uiState.value.onlineDownload ?: return
        val selected = if (lan in ui.selected) ui.selected - lan else ui.selected + lan
        _uiState.value = _uiState.value.copy(onlineDownload = ui.copy(selected = selected))
    }

    /** 全选 / 取消全选。 */
    fun toggleAllOnlineDownloads() {
        val ui = _uiState.value.onlineDownload ?: return
        val all = ui.items.map { it.lan }.toSet()
        val selected = if (ui.selected.size == all.size) emptySet() else all
        _uiState.value = _uiState.value.copy(onlineDownload = ui.copy(selected = selected))
    }

    /**
     * 下载勾选的全部在线字幕：逐条取内容后写成「在线」本地轨，供离线查看、导出、编辑
     * 与「视频词典」整理。正在播放的那条直接用内存里的内容，其余按 subtitle_url 拉取。
     */
    fun downloadSelectedOnlineSubtitles() {
        val ui = _uiState.value.onlineDownload ?: return
        if (ui.selected.isEmpty()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_select_subtitle_to_download))
            return
        }
        val st = _uiState.value
        val cid = st.currentPage?.cid ?: return
        if (st.currentBvid.isBlank()) return
        val tracks = st.availableSubtitles.filter { !it.isLocal && it.lan in ui.selected }
        if (tracks.isEmpty()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_no_online_subtitle))
            return
        }
        _uiState.value = st.copy(onlineDownload = null)
        viewModelScope.launch {
            var saved = 0
            for (track in tracks) {
                // 当前正在用的在线轨内容已在内存；按 lan 判断，避免 AI 轨 id 相同认错
                val current = st.currentSubtitle
                val inMemory = current != null && !current.isLocal && current.lan == track.lan
                val cues = if (inMemory && st.subtitleCues.isNotEmpty()) {
                    st.subtitleCues
                } else {
                    withContext(Dispatchers.IO) {
                        repository.getSubtitleContent(track.subtitleUrl).getOrNull()?.body.orEmpty()
                    }
                }
                if (cues.isEmpty()) continue
                val ok = withContext(Dispatchers.IO) {
                    saveOnlineTrack(st.currentBvid, cid, track, cues, st.title)
                }
                if (ok) saved++
            }
            if (saved == 0) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_save_failed))
            } else {
                // 新轨要立刻出现在字幕菜单里
                refreshLocalTracks()
                setMessage(
                    BilibiliApp.instance.getString(R.string.str_pvm_online_subtitles_saved, saved)
                )
            }
        }
    }

    fun closeOnlineSubtitleDownload() {
        _uiState.value = _uiState.value.copy(onlineDownload = null)
    }

    /** 把在线字幕写成「在线」本地轨（同一语言覆盖）。 */
    private fun saveOnlineTrack(
        bvid: String,
        cid: Long,
        track: SubtitleTrack,
        cues: List<SubtitleCue>,
        videoTitle: String
    ): Boolean = runCatching {
        LocalSubtitleStore.upsertGenerated(
            BilibiliApp.instance,
            LocalSubtitleStore.key(bvid, cid),
            bvid,
            cid,
            LocalSubtitleTrack(
                id = onlineTrackId(track.lan),
                kind = LOCAL_SUBTITLE_KIND_ONLINE,
                lang = track.lan,
                title = BilibiliApp.instance.getString(
                    R.string.str_pvm_online_track_title, track.lanDoc
                ),
                createdAt = System.currentTimeMillis(),
                cues = cues,
                mode = LOCAL_SUBTITLE_MODE_OFFLINE
            ),
            videoTitle = videoTitle
        )
    }.onFailure { Log.e(BilibiliApp.TAG, "保存在线字幕失败: lan=${track.lan}", it) }.isSuccess

    fun toggleSubtitle() {
        val st = _uiState.value
        val aid = st.currentAid
        val cid = st.currentPage?.cid ?: return
        val current = st.currentSubtitle
        val enabled = st.subtitleEnabled

        if (current == null) {
            val firstTrack = _uiState.value.availableSubtitles.firstOrNull()
            if (firstTrack != null) {
                selectSubtitle(firstTrack)
            }
        } else {
            val newEnabled = !enabled
            _uiState.value = _uiState.value.copy(subtitleEnabled = newEnabled)
            subtitlePreferenceManager.save(aid, cid, SubtitlePreference(
                lan = current.lan, enabled = newEnabled,
                offsetX = _uiState.value.subtitleOffsetX,
                offsetY = _uiState.value.subtitleOffsetY
            ))
        }
    }

    /** 强制开启跟读（历史卡片跳转进来时用）：打开总开关并确保有字幕被启用。 */
    fun ensureShadowingEnabled() {
        AppSettings.shadowingEnabled = true
        val st = _uiState.value
        if (st.currentSubtitle == null || !st.subtitleEnabled) {
            val track = st.currentSubtitle ?: pickPreferredTrack(st.availableSubtitles) ?: return
            selectSubtitle(track, persist = false)
        }
        _uiState.value = _uiState.value.copy(shadowingEnabled = true)
    }

    fun toggleShadowing() {
        val st = _uiState.value
        if (st.availableSubtitles.isEmpty()) return
        val enable = !AppSettings.shadowingEnabled
        AppSettings.shadowingEnabled = enable
        if (enable && (st.currentSubtitle == null || !st.subtitleEnabled)) {
            // 影子跟读依赖字幕，若当前字幕未启用则按「优先字幕来源」自动启用一条
            val track = st.currentSubtitle ?: pickPreferredTrack(st.availableSubtitles) ?: return
            selectSubtitle(track, persist = false)
        }
        _uiState.value = _uiState.value.copy(shadowingEnabled = enable)
    }

    fun updateSubtitlePosition(offsetX: Float, offsetY: Float) {
        val st = _uiState.value
        val cid = st.currentPage?.cid
        _uiState.value = st.copy(
            subtitleOffsetX = offsetX,
            subtitleOffsetY = offsetY
        )
        if (cid != null) {
            // 只更新偏移，保留原有的选择记录（不改变"是否用户手选"）
            subtitlePreferenceManager.saveOffsets(st.currentAid, cid, offsetX, offsetY)
        }
    }

    // ---------------- 本地字幕：生成 / 导入 / 导出 ----------------

    /** 用所选 ASR 引擎/模型识别当前视频音频生成字幕。 */
    fun generateLocalSubtitle(engineId: String, modelName: String) {
        val st = _uiState.value
        if (st.realtimeSubtitlesEnabled) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_close_realtime_first))
            return
        }
        val cid = st.currentPage?.cid ?: return
        if (st.currentBvid.isBlank()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_video_info_not_ready))
            return
        }
        val engine = AsrEngineRegistry.engine(engineId)
        if (engine == null) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_asr_engine_unavailable, engineId))
            return
        }
        val info = engine.model(modelName)
        if (info == null) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_asr_model_not_configured))
            return
        }
        if (!info.autoDownload && !engine.isReady(BilibiliApp.instance, info.id)) {
            _uiState.value = st.copy(
                missingAsrModel = MissingAsrModel(
                    engineId = engine.id,
                    engineName = engine.displayName,
                    modelId = info.id,
                    modelName = info.displayName
                )
            )
            setMessage(
                BilibiliApp.instance.getString(R.string.str_pvm_asr_model_not_downloaded, info.displayName)
            )
            return
        }
        AppSettings.asrEngineId = engine.id
        AppSettings.asrModelName = info.id
        viewModelScope.launch {
            val source = resolveAudioSource()
            if (source == null) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_play_url_not_ready_gen))
                return@launch
            }
            // 解析期间可能已切分P
            if (_uiState.value.currentPage?.cid != cid) return@launch
            val request = SubtitleGenManager.Request(
                key = LocalSubtitleStore.key(st.currentBvid, cid),
                bvid = st.currentBvid,
                cid = cid,
                title = st.title,
                modelName = info.id,
                source = source,
                engineId = engine.id
            )
            if (!SubtitleGenManager.getInstance(BilibiliApp.instance).start(request)) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_gen_task_running))
            }
        }
    }

    fun consumeMissingAsrModel() {
        if (_uiState.value.missingAsrModel != null) {
            _uiState.value = _uiState.value.copy(missingAsrModel = null)
        }
    }

    fun cancelSubtitleGeneration() {
        SubtitleGenManager.getInstance(BilibiliApp.instance).cancel()
    }

    /** 导入 srt/vtt 字幕文件：立即解析并存入本地字幕库（不依赖原文件 URI）。 */
    fun importSubtitleFile(uri: Uri) {
        val st = _uiState.value
        val cid = st.currentPage?.cid ?: return
        val bvid = st.currentBvid
        if (bvid.isBlank()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_video_info_not_ready))
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val cues = SubtitleFormatParser.parse(BilibiliApp.instance, uri)
                    if (cues.isEmpty()) {
                        throw IllegalStateException(
                            BilibiliApp.instance.getString(R.string.str_pvm_no_subtitle_content_parsed)
                        )
                    }
                    val name = uri.lastPathSegment?.substringAfterLast('/')
                        ?: BilibiliApp.instance.getString(R.string.str_pvm_imported_default_name)
                    val track = LocalSubtitleTrack(
                        id = "import_${System.currentTimeMillis()}",
                        kind = LOCAL_SUBTITLE_KIND_IMPORT,
                        lang = "import",
                        title = name,
                        sourceFileName = name,
                        createdAt = System.currentTimeMillis(),
                        cues = cues
                    )
                    val key = LocalSubtitleStore.key(bvid, cid)
                    LocalSubtitleStore.upsert(
                        BilibiliApp.instance, key, bvid, cid, track,
                        videoTitle = _uiState.value.title
                    )
                    track
                }
            }
            result.onSuccess { track ->
                refreshLocalTracks()
                val key = LocalSubtitleStore.key(bvid, cid)
                selectSubtitle(LocalSubtitleStore.toSubtitleTrack(key, track))
                setMessage(
                    BilibiliApp.instance.getString(R.string.str_pvm_imported_subtitle_count, track.cues.size)
                )
            }.onFailure { e ->
                setMessage(e.message ?: BilibiliApp.instance.getString(R.string.str_pvm_import_failed))
            }
        }
    }

    /** 把当前显示的字幕导出为 srt。 */
    fun exportSubtitleTo(uri: Uri) {
        val cues = _uiState.value.subtitleCues
        if (cues.isEmpty()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_no_subtitle_to_export))
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    BilibiliApp.instance.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                        output.write(SubtitleFormatParser.toSrt(cues).toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException(
                        BilibiliApp.instance.getString(R.string.str_pvm_write_file_failed)
                    )
                }.isSuccess
            }
            setMessage(
                if (ok) BilibiliApp.instance.getString(R.string.str_pvm_subtitle_exported)
                else BilibiliApp.instance.getString(R.string.str_pvm_export_failed)
            )
        }
    }

    fun suggestExportFileName(): String {
        val base = _uiState.value.title.ifBlank { "subtitle" }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(40)
        return "$base.srt"
    }

    fun consumeMessage() {
        if (_uiState.value.message != null) {
            _uiState.value = _uiState.value.copy(message = null)
        }
    }

    /**
     * 解析识别用音频源，优先级：
     * 本地已下载文件 > 当前 DASH 音频流 > 按 bvid/cid 重新请求 DASH 纯音频 > [PlayerUiState.videoUrl] 兜底。
     *
     * 前三级都是纯音频，流量按音频体积计；最后一级是视频流（含音轨），
     * 识别会先把整段视频下载到本地再抽音轨，一集可达数百 MB，所以只在拿不到任何音频流时才用。
     */
    private suspend fun resolveAudioSource(): AudioSource? {
        val st = _uiState.value
        val cid = st.currentPage?.cid
        val localPath = cid?.let { st.localFiles[it] }
        if (!localPath.isNullOrBlank()) return AudioSource.Local(localPath)
        val dash = st.dashAudio
        if (dash != null && dash.getUrl().isNotBlank()) {
            return AudioSource.Remote(dash.getUrl(), dash.getBackupUrls())
        }
        if (st.currentBvid.isNotBlank() && cid != null) {
            val audio = repository.getDashAudioStream(st.currentBvid, cid).getOrNull()
            if (audio != null) {
                return AudioSource.Remote(audio.getUrl(), audio.getBackupUrls())
            }
        }
        // 最后兜底：视频流（含音轨）——代价是会整段下载视频
        val url = st.videoUrl
        if (url != null && url.startsWith("http")) return AudioSource.Remote(url)
        return null
    }

    private fun setMessage(message: String) {
        _uiState.value = _uiState.value.copy(message = message)
    }

    /**
     * 重新加载当前字幕轨。字幕内容写盘后统一走这里刷新界面：
     * 和「重新进入播放页」是同一条加载路径，界面拿到的一定是磁盘上的最新内容。
     */
    private fun reloadCurrentSubtitle() {
        val track = _uiState.value.currentSubtitle ?: return
        selectSubtitle(track, persist = false)
    }

    // ---------------- 逐句重识别（右划句子） ----------------

    /**
     * 右划某句：直接打开可编辑对话框（原句已填入，可手动修改后保存）；
     * 对话框里的「识别」按钮才触发语音重识别。识别失败时保留对话框，仍可手动编辑。
     *
     * 所有本地字幕都可编辑（识别生成 / 导入 / 在线下载的镜像轨）；
     * 「识别」按钮只对语音识别生成的轨显示（见 [SubtitlePatchUi.canRecognize]）。
     */
    fun reRecognizeCue(cue: SubtitleCue, rawRange: IntRange) {
        val st = _uiState.value
        if (st.subtitlePatch?.running == true) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_recognizing))
            return
        }
        val track = st.currentSubtitle
        if (track == null || !track.isLocal) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_only_local_can_edit))
            return
        }
        val stored = LocalSubtitleStore.get(BilibiliApp.instance, track.localKey, track.localId)
        if (stored == null) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_local_subtitle_not_exist))
            return
        }
        if (cue.to <= cue.from) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_invalid_cue_time))
            return
        }
        // 该轨生成时的引擎/模型，作为模型选择框的默认项
        val storedEngineId = stored.effectiveEngineId()
        val storedModelId = stored.modelName.ifBlank {
            AsrEngineRegistry.engine(storedEngineId)?.defaultModel(stored.lang)?.id.orEmpty()
        }
        _uiState.value = st.copy(
            subtitlePatch = SubtitlePatchUi(
                running = false,
                confirm = true,
                originalText = cue.content,
                text = cue.content,
                rawStart = rawRange.first,
                rawEnd = rawRange.last,
                trackId = track.localId,
                trackKey = track.localKey,
                fromMs = (cue.from * 1000).toLong(),
                toMs = (cue.to * 1000).toLong(),
                originalFromMs = (cue.from * 1000).toLong(),
                originalToMs = (cue.to * 1000).toLong(),
                engineId = storedEngineId,
                modelId = storedModelId,
                canRecognize = isRecognizedSubtitleSource(track.localSource)
            )
        )
    }

    /** 可编辑对话框里点「识别」：先弹模型选择框（默认该轨用的模型，记住选择）。 */
    fun startPatchRecognition() {
        val st = _uiState.value
        val patch = st.subtitlePatch ?: return
        if (patch.running) return
        if (!patch.canRecognize) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_only_asr_local_support_rerecognize))
            return
        }
        val track = st.currentSubtitle
        if (track == null || track.localId != patch.trackId) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_track_switched_cannot_recognize))
            return
        }
        _uiState.value = st.copy(
            asrPicker = AsrPickerUi(
                purpose = AsrPickerPurpose.PATCH,
                title = BilibiliApp.instance.getString(R.string.str_pvm_choose_asr_model),
                engineId = patch.engineId.ifBlank { AppSettings.asrEngineId },
                modelId = patch.modelId.ifBlank { AppSettings.asrModelName }
            )
        )
    }

    /** 用指定引擎/模型识别选区音频（模型选择框确认后调用）。 */
    private fun startPatchWithModel(engineId: String, modelId: String) {
        val st = _uiState.value
        val patch = st.subtitlePatch ?: return
        val track = st.currentSubtitle
        if (track == null || track.localId != patch.trackId) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_track_switched_cannot_recognize))
            return
        }
        val cid = st.currentPage?.cid ?: return
        val engine = AsrEngineRegistry.engine(engineId)
        if (engine == null) {
            setMessage(
                BilibiliApp.instance.getString(
                    R.string.str_pvm_asr_engine_unavailable_paren,
                    engineId.ifBlank { BilibiliApp.instance.getString(R.string.str_pvm_unknown) }
                )
            )
            return
        }
        val modelInfo = engine.model(modelId)
        if (modelId.isEmpty() || modelInfo == null) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_asr_model_not_configured_rerecognize))
            return
        }
        if (!engine.isReady(BilibiliApp.instance, modelId)) {
            if (modelInfo.autoDownload) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_asr_model_deleted_regenerate))
            } else {
                setMessage(
                    BilibiliApp.instance.getString(
                        R.string.str_pvm_asr_model_not_downloaded, modelInfo.displayName
                    )
                )
                _uiState.value = _uiState.value.copy(
                    missingAsrModel = MissingAsrModel(
                        engineId = engine.id,
                        engineName = engine.displayName,
                        modelId = modelInfo.id,
                        modelName = modelInfo.displayName
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            val source = resolveAudioSource()
            if (source == null) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_play_url_not_ready_rerecognize))
                return@launch
            }
            // 解析期间可能已切分P
            if (_uiState.value.currentPage?.cid != cid) return@launch
            val request = SubtitleGenManager.PatchRequest(
                key = patch.trackKey,
                bvid = st.currentBvid,
                cid = cid,
                modelName = modelId,
                source = source,
                fromSec = patch.fromMs / 1000.0,
                toSec = patch.toMs / 1000.0,
                engineId = engine.id
            )
            if (!SubtitleGenManager.getInstance(BilibiliApp.instance).startPatch(request)) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_task_running_try_later))
                return@launch
            }
            _uiState.value = _uiState.value.copy(
                subtitlePatch = patch.copy(
                    running = true,
                    confirm = false,
                    percent = 0,
                    message = BilibiliApp.instance.getString(R.string.str_pvm_preparing_rerecognize)
                )
            )
        }
    }

    /** 关闭识别模型选择框。 */
    fun dismissAsrPicker() {
        _uiState.value = _uiState.value.copy(asrPicker = null)
    }

    /** 模型选择框确认：记住选择，然后按用途继续（开启实时识别 / 逐句重识别）。 */
    fun confirmAsrPicker(engineId: String, modelId: String) {
        val picker = _uiState.value.asrPicker ?: return
        // 记住选择，下次默认用它
        AppSettings.asrEngineId = engineId
        AppSettings.asrModelName = modelId
        _uiState.value = _uiState.value.copy(asrPicker = null)
        when (picker.purpose) {
            AsrPickerPurpose.REALTIME -> {
                realtimeModelChosen = true
                try {
                    toggleRealtimeSubtitles(
                        startPositionMs = pendingRealtimeStartMs,
                        durationMs = pendingRealtimeDurationMs
                    )
                } finally {
                    realtimeModelChosen = false
                }
            }
            AsrPickerPurpose.PATCH -> startPatchWithModel(engineId, modelId)
        }
    }

    /**
     * 字幕时间轴页保存：把调整后的整份 cues 写回当前本地字幕轨。
     * 只支持本地字幕（识别生成/导入/实时/在线镜像），在线字幕无法保存。
     */
    fun saveEditedSubtitleCues(cues: List<SubtitleCue>) {
        val st = _uiState.value
        val track = st.currentSubtitle
        if (track == null || !track.isLocal) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_only_local_can_adjust_time))
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                LocalSubtitleStore.updateCues(
                    BilibiliApp.instance, track.localKey, track.localId, cues
                )
            }
            if (ok) {
                reloadCurrentSubtitle()
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_subtitle_time_saved))
            } else {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_save_failed))
            }
        }
    }

    fun updatePatchText(text: String) {
        val patch = _uiState.value.subtitlePatch ?: return
        _uiState.value = _uiState.value.copy(subtitlePatch = patch.copy(text = text))
    }

    /** 微调该句起止时间（毫秒）；起点不能越过终点，终点不能早于起点。 */
    fun nudgePatchTime(start: Boolean, deltaMs: Long) {
        val patch = _uiState.value.subtitlePatch ?: return
        val minLen = 200L
        val updated = if (start) {
            patch.copy(fromMs = (patch.fromMs + deltaMs).coerceIn(0L, (patch.toMs - minLen).coerceAtLeast(0L)))
        } else {
            patch.copy(toMs = (patch.toMs + deltaMs).coerceAtLeast(patch.fromMs + minLen))
        }
        _uiState.value = _uiState.value.copy(subtitlePatch = updated)
    }

    /** 句首对齐到当前播放位置（终点早于该位置时顺延，保持句子不为空）。 */
    fun alignPatchStartTo(positionMs: Long) {
        val patch = _uiState.value.subtitlePatch ?: return
        val pos = positionMs.coerceAtLeast(0L)
        _uiState.value = _uiState.value.copy(
            subtitlePatch = patch.copy(
                fromMs = pos,
                toMs = if (patch.toMs <= pos) pos + 1000L else patch.toMs
            )
        )
    }

    /** 确认重识别结果：替换该句（可能是合并句对应的多条原始 cue）并写回本地字幕。 */
    fun confirmPatch() {
        val patch = _uiState.value.subtitlePatch ?: return
        if (!patch.confirm) return
        val st = _uiState.value
        val track = st.currentSubtitle
        if (track == null || track.localId != patch.trackId) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_track_switched_not_saved))
            _uiState.value = st.copy(subtitlePatch = null)
            return
        }
        // 手动编辑必须原样保留：用户特意删掉的句末标点不能又被补回来
        val text = patch.text.trim()
        // 选过合并方向：rawStart..rawEnd 已经是合并后的整段，保存时并成一条
        val merging = patch.mergeToPrev != null
        if (text.isBlank()) {
            // 清空内容 = 不要这一段了，但时间段不能凭空消失：
            // 合并过的就把整段删掉；否则先让用户选并入上一句还是下一句
            // （唯一一句、没有邻居可并时直接删）。
            when {
                merging -> applyBlankCue(
                    mergeToPrev = null, range = patch.rawStart..patch.rawEnd
                )
                hasMergeNeighbor(patch, st.subtitleCues.lastIndex) ->
                    openMergePrompt(st, patch, fromBlank = true)
                else -> applyBlankCue(mergeToPrev = null)
            }
            return
        }
        val textChanged = text != patch.originalText.trim()
        val timeChanged = patch.fromMs != patch.originalFromMs || patch.toMs != patch.originalToMs
        if (!merging && !textChanged && !timeChanged) {
            // 文本与时间都没改：直接关闭，不写盘
            _uiState.value = st.copy(subtitlePatch = null)
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                // 合并（或文本有改动）时整段并成一条；只改时间时保留原 cue 结构
                val newCues = buildPatchedCues(
                    st.subtitleCues, patch.rawStart, patch.rawEnd, text,
                    patch.fromMs, patch.toMs, collapse = merging || textChanged
                ) ?: return@withContext false
                LocalSubtitleStore.updateCues(
                    BilibiliApp.instance, patch.trackKey, patch.trackId, newCues
                )
            }
            _uiState.value = _uiState.value.copy(subtitlePatch = null)
            if (ok) {
                reloadCurrentSubtitle()
                setMessage(
                    BilibiliApp.instance.getString(
                        if (merging) R.string.str_pvm_cue_merged
                        else R.string.str_pvm_cue_updated
                    )
                )
            } else {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_save_failed))
            }
        }
    }

    /** 从「并入相邻句」的方向选择退回编辑对话框。 */
    fun reopenPatchEdit() {
        val patch = _uiState.value.subtitlePatch ?: return
        _uiState.value = _uiState.value.copy(
            subtitlePatch = patch.copy(
                confirm = true, mergePrompt = false, blankPrompt = false
            )
        )
    }

    /**
     * 编辑对话框点「合并」：把这一句并入上一句或下一句。
     * 这里只打开方向选择，合并结果要等用户点「保存」才写回字幕。
     */
    fun requestMergePatch() {
        val st = _uiState.value
        val patch = st.subtitlePatch ?: return
        if (!patch.confirm) return
        if (!hasMergeNeighbor(patch, st.subtitleCues.lastIndex)) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_no_neighbor_to_merge))
            return
        }
        openMergePrompt(st, patch, fromBlank = false)
    }

    /** 方向选择里选好往哪边并：空内容直接落盘，其余套进编辑框等「保存」。 */
    fun chooseMergeDirection(mergeToPrev: Boolean) {
        val patch = _uiState.value.subtitlePatch ?: return
        if (patch.blankPrompt) applyBlankCue(mergeToPrev) else requestMergeCue(mergeToPrev)
    }

    /**
     * 把这一句并进相邻句，但**先不落盘**：合并后的文本、起止时间与原始下标区间
     * 都套进编辑框，用户可以接着改，点「保存」才写回字幕。
     */
    fun requestMergeCue(mergeToPrev: Boolean) {
        val st = _uiState.value
        val patch = st.subtitlePatch ?: return
        val neighborIndex = if (mergeToPrev) patch.rawStart - 1 else patch.rawEnd + 1
        val neighbor = st.subtitleCues.getOrNull(neighborIndex) ?: return
        val text = patch.text.trim()
        val mergedText = if (mergeToPrev) {
            SubtitleParser.joinCueText(neighbor.content, text)
        } else {
            SubtitleParser.joinCueText(text, neighbor.content)
        }
        _uiState.value = st.copy(
            subtitlePatch = patch.copy(
                text = mergedText,
                // 下标区间扩到合并后的整段：保存按这一段并成一条，
                // 之后继续点「合并」也是从整段往外扩，不会把邻居重复拼进来
                rawStart = if (mergeToPrev) neighborIndex else patch.rawStart,
                rawEnd = if (mergeToPrev) patch.rawEnd else neighborIndex,
                mergeToPrev = mergeToPrev,
                fromMs = if (mergeToPrev) (neighbor.from * 1000).toLong() else patch.fromMs,
                toMs = if (mergeToPrev) patch.toMs else (neighbor.to * 1000).toLong(),
                confirm = true,
                mergePrompt = false,
                blankPrompt = false
            )
        )
    }

    /** 这一句是否还有可并入的相邻句（首句没有上一句、末句没有下一句）。 */
    private fun hasMergeNeighbor(patch: SubtitlePatchUi, lastIndex: Int): Boolean =
        patch.rawStart > 0 || patch.rawEnd < lastIndex

    /** 收起编辑对话框、切到「并入上一句还是下一句」的方向选择。 */
    private fun openMergePrompt(st: PlayerUiState, patch: SubtitlePatchUi, fromBlank: Boolean) {
        _uiState.value = st.copy(
            subtitlePatch = patch.copy(
                confirm = false, mergePrompt = true, blankPrompt = fromBlank
            )
        )
    }

    /**
     * 内容被清空后的收尾：删掉这一段，把时间段交给相邻句。
     * [mergeToPrev] 为 true 并入上一句、false 并入下一句、null 表示没有相邻句可并（只删，不并给谁）。
     * [range] 为要删的原始 cue 下标区间，缺省是编辑的这一句。
     */
    fun applyBlankCue(mergeToPrev: Boolean?, range: IntRange? = null) {
        val st = _uiState.value
        val patch = st.subtitlePatch ?: return
        val track = st.currentSubtitle
        if (track == null || track.localId != patch.trackId) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_track_switched_not_saved))
            _uiState.value = st.copy(subtitlePatch = null)
            return
        }
        val from = range?.first ?: patch.rawStart
        val to = range?.last ?: patch.rawEnd
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                // 内容为空：只把时间段交出去，没有文本要拼
                val newCues = mergeCueIntoNeighbor(
                    st.subtitleCues, from, to,
                    "", patch.fromMs, patch.toMs, mergeToPrev
                ) ?: return@withContext false
                LocalSubtitleStore.updateCues(
                    BilibiliApp.instance, patch.trackKey, patch.trackId, newCues
                )
            }
            _uiState.value = _uiState.value.copy(subtitlePatch = null)
            if (ok) {
                reloadCurrentSubtitle()
                setMessage(
                    BilibiliApp.instance.getString(
                        if (mergeToPrev == null) R.string.str_pvm_cue_deleted
                        else R.string.str_pvm_cue_merged
                    )
                )
            } else {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_save_failed))
            }
        }
    }

    /**
     * 合并的收尾：删掉 [start]..[end]，文本与时间段一起交给相邻句 ——
     * [mergeToPrev] 为 true 时并进上一句（文本接在它后面、终点延到本段终点），
     * false 时并进下一句（文本接在它前面、起点提前到本段起点）。
     * [text] 为空时退化成「只把时间段给相邻句」，也就是删句。
     * 返回 null 表示下标非法、或该方向没有相邻句可并（与 [buildPatchedCues] 一致的失败语义）。
     */
    private fun mergeCueIntoNeighbor(
        cues: List<SubtitleCue>,
        start: Int,
        end: Int,
        text: String,
        fromMs: Long,
        toMs: Long,
        mergeToPrev: Boolean?
    ): List<SubtitleCue>? {
        if (start !in cues.indices || end !in cues.indices || start > end) return null
        val from = (fromMs / 1000.0).coerceAtLeast(0.0)
        val to = (toMs / 1000.0).coerceAtLeast(from + 0.05)
        val merged = cues.toMutableList()
        // 接手这一段的相邻句；null 表示不并给谁、直接删（-1 与真实下标不会撞）
        val target = when (mergeToPrev) {
            true -> start - 1
            false -> end + 1
            null -> -1
        }
        if (mergeToPrev == true) {
            if (target < 0) return null
            val prev = merged[target]
            merged[target] = prev.copy(
                content = SubtitleParser.joinCueText(prev.content, text),
                to = to
            )
        } else if (mergeToPrev == false) {
            if (target > merged.lastIndex) return null
            val next = merged[target]
            merged[target] = next.copy(
                content = SubtitleParser.joinCueText(text, next.content),
                from = from
            )
        }
        repeat(end - start + 1) { merged.removeAt(start) }
        // 删除后目标句下标要前移；合并处与更外侧相邻句的重叠交给 reconcileNeighbors 顺出去
        val kept = if (target > end) target - (end - start + 1) else target
        return if (kept >= 0) reconcileNeighbors(merged, kept, kept) else merged
    }

    // ---------------- 实时字幕（边播边识别，结果保存为独立轨） ----------------

    private var realtimeController: RealtimeSubtitleController? = null
    private val realtimeCues = ArrayList<SubtitleCue>()
    private var realtimeEngineId: String? = null
    private var realtimeModelId: String? = null
    private var realtimeLang: String? = null
    private var realtimeSavedCount = 0
    /** 模型选择框已确认（避免确认后再次弹框）。 */
    private var realtimeModelChosen = false
    /** 手动开启实时前的播放位置/时长，选完模型后继续用。 */
    private var pendingRealtimeStartMs = 0L
    private var pendingRealtimeDurationMs = 0L

    /**
     * 已就绪的**流式**识别模型（实时字幕必须流式，离线模型只能增量攒着解码，会一直不出字）：
     * 优先上次选择，其次任一引擎下已下载的流式模型。
     */
    private fun resolveRealtimeModel(): Triple<com.bilibili.pure.data.asr.engine.AsrEngine, com.bilibili.pure.data.asr.engine.AsrModelInfo, String>? {
        val savedEngine = AsrEngineRegistry.engine(AppSettings.asrEngineId)
        val saved = savedEngine?.model(AppSettings.asrModelName)
        if (savedEngine != null && saved != null && saved.streaming &&
            savedEngine.isReady(BilibiliApp.instance, saved.id)
        ) {
            return Triple(savedEngine, saved, saved.lang)
        }
        for (engine in AsrEngineRegistry.engines()) {
            val ready = engine.models()
                .firstOrNull { it.streaming && engine.isReady(BilibiliApp.instance, it.id) }
            if (ready != null) return Triple(engine, ready, ready.lang)
        }
        return null
    }

    /**
     * 开关实时字幕。实时识别只由用户手动开启，播放/进入视频时不会自动启动。
     *
     * 识别与播放状态无关：暂停/拖动都不会中断，只有退出播放页才停止；
     * 已保存的实时字幕会先导入，只识别缺失区间，整集补齐后自动保存。
     * 识别结果同时作为普通本地字幕被记住，下次进入直接恢复，不会重新识别。
     */
    fun toggleRealtimeSubtitles(
        startPositionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        if (_uiState.value.realtimeSubtitlesEnabled) {
            stopRealtimeSubtitles(save = true, userInitiated = true)
            return
        }
        val st = _uiState.value
        val cid = st.currentPage?.cid ?: return
        if (st.currentBvid.isBlank()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_video_info_not_ready))
            return
        }
        if (SubtitleGenManager.getInstance(BilibiliApp.instance).isRunning()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_offline_gen_running_try_later))
            return
        }
        // 实时识别只由用户手动开启；先让用户选识别模型（记住选择）
        if (!realtimeModelChosen) {
            pendingRealtimeStartMs = startPositionMs
            pendingRealtimeDurationMs = durationMs
            val current = resolveRealtimeModel()
            _uiState.value = st.copy(
                asrPicker = AsrPickerUi(
                    purpose = AsrPickerPurpose.REALTIME,
                    title = BilibiliApp.instance.getString(R.string.str_pvm_choose_realtime_asr_model),
                    engineId = current?.first?.id ?: AppSettings.asrEngineId,
                    modelId = current?.second?.id ?: AppSettings.asrModelName
                )
            )
            return
        }
        val resolved = resolveRealtimeModel()
        if (resolved == null) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_no_asr_model_go_settings))
            return
        }
        val (engine, model, lang) = resolved
        val key = LocalSubtitleStore.key(st.currentBvid, cid)
        val trackId = realtimeTrackId(engine.id, model.id)

        // 已完成过：直接导入已保存的实时字幕，不再重新识别、不再提示"完成"
        val existingTrack = LocalSubtitleStore.get(BilibiliApp.instance, key, trackId)
        if (existingTrack?.completed == true && existingTrack.cues.isNotEmpty()) {
            Log.d(BilibiliApp.TAG, "实时字幕已完成(${existingTrack.cues.size} 条)，直接导入")
            _uiState.value = st.copy(realtimeSubtitlesEnabled = false)
            refreshLocalTracks()
            val mapped = _uiState.value.availableSubtitles
                .find { it.isLocal && it.localId == trackId }
            // 记住这条已保存的字幕，下次进入直接使用（不会重新启动识别）
            if (mapped != null) selectSubtitle(mapped, persist = true)
            setMessage(
                BilibiliApp.instance.getString(
                    R.string.str_pvm_realtime_completed_imported, existingTrack.cues.size
                )
            )
            return
        }

        // 已有保存的实时字幕先导入（立即显示出来），只补缺失区间
        val existing = withExistingRealtimeCues(key, trackId)
        realtimeCues.clear()
        realtimeCues.addAll(existing)
        realtimeSavedCount = realtimeCues.size
        realtimeEngineId = engine.id
        realtimeModelId = model.id
        realtimeLang = lang

        viewModelScope.launch {
            val source = resolveAudioSource()
            if (source == null) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_play_url_not_ready_realtime))
                return@launch
            }
            // 解析期间可能已切分P
            if (_uiState.value.currentPage?.cid != cid) return@launch

            // 记住下次直接使用这条实时识别字幕：它保存后是普通本地字幕，
            // 恢复时只选轨、不会重新启动识别；字幕尚未落盘时按来源回退选轨
            subtitlePreferenceManager.save(
                st.currentAid, cid,
                SubtitlePreference(
                    lan = LocalSubtitleStore.realtimeLan(engine.id, lang, model.id),
                    enabled = true,
                    offsetX = st.subtitleOffsetX,
                    offsetY = st.subtitleOffsetY,
                    userChosen = true
                )
            )

            val controller = RealtimeSubtitleController(
                context = BilibiliApp.instance,
                scope = viewModelScope,
                onCues = { newCues ->
                    realtimeCues.addAll(newCues)
                    _uiState.value = _uiState.value.copy(subtitleCues = ArrayList(realtimeCues))
                    // 边识别边增量落盘（追加，不覆盖已有内容）
                    if (realtimeCues.size - realtimeSavedCount >= REALTIME_AUTOSAVE_STEP) {
                        realtimeSavedCount = realtimeCues.size
                        saveRealtimeToStore(
                            engine.id, model.id, lang, st.currentBvid, cid,
                            ArrayList(realtimeCues)
                        )
                    }
                },
                onStatus = { status ->
                    if (status != null) {
                        // 先静默停止，再把真正的失败原因显示出来（否则会被"已停止"覆盖）
                        stopRealtimeSubtitles(save = true, quiet = true)
                        setMessage(status)
                    }
                },
                onCompleted = {
                    onRealtimeCompleted(engine.id, model.id, lang, st.currentBvid, cid)
                }
            )
            realtimeController = controller

            // 临时轨：实时结果先直接上屏（不落盘），停止时再保存
            val transient = SubtitleTrack(
                id = -1L,
                lan = "realtime",
                lanDoc = BilibiliApp.instance.getString(R.string.str_pvm_realtime_lan_doc),
                subtitleUrl = "",
                type = 2,
                isLocal = true,
                localSource = LOCAL_SUBTITLE_KIND_ASR,
                localId = "realtime",
                localKey = key,
                localMode = LOCAL_SUBTITLE_MODE_REALTIME
            )
            _uiState.value = _uiState.value.copy(
                realtimeSubtitlesEnabled = true,
                subtitleEnabled = true,
                currentSubtitle = transient,
                subtitleCues = ArrayList(realtimeCues)
            )
            controller.start(
                engineId = engine.id,
                modelName = model.id,
                source = source,
                cacheKey = key,
                existingCues = existing,
                startPositionSec = (startPositionMs / 1000.0).coerceAtLeast(0.0),
                durationSec = if (durationMs > 0) durationMs / 1000.0 else 0.0
            )
            setMessage(
                if (existing.isEmpty()) {
                    BilibiliApp.instance.getString(R.string.str_pvm_realtime_started, model.displayName)
                } else {
                    BilibiliApp.instance.getString(
                        R.string.str_pvm_realtime_started_imported, existing.size
                    )
                }
            )
        }
    }

    /** 读取已保存的实时字幕内容（用于先导入再补缺失）。 */
    private fun withExistingRealtimeCues(key: String, trackId: String): List<SubtitleCue> =
        LocalSubtitleStore.get(BilibiliApp.instance, key, trackId)?.cues.orEmpty()

    /** 整集补齐完成：保存（追加）并切到保存好的实时字幕轨。 */
    private fun onRealtimeCompleted(
        engineId: String,
        modelId: String,
        lang: String,
        bvid: String,
        cid: Long
    ) {
        val cues = ArrayList(realtimeCues)
        realtimeController = null
        realtimeEngineId = null
        realtimeModelId = null
        realtimeLang = null
        realtimeCues.clear()
        _uiState.value = _uiState.value.copy(realtimeSubtitlesEnabled = false)
        if (cues.isEmpty()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_realtime_nothing_recognized))
            return
        }
        // 保存并打上「已完成」标记：下次进视频直接用，不再重复识别与提示
        saveRealtimeToStore(engineId, modelId, lang, bvid, cid, cues, completed = true)
        viewModelScope.launch {
            delay(200)
            refreshLocalTracks()
            val saved = _uiState.value.availableSubtitles.find {
                it.isLocal && it.localId == realtimeTrackId(engineId, modelId)
            }
            // 记住这条已保存的实时字幕，下次进入直接使用（不会重新启动识别）
            if (saved != null) selectSubtitle(saved, persist = true)
            setMessage(
                BilibiliApp.instance.getString(R.string.str_pvm_realtime_completed_saved, cues.size)
            )
        }
    }

    /**
     * 停止实时字幕；[save] 为 true 且已有结果时保存为「实时识别」轨（不覆盖离线轨）。
     * [quiet] 为 true 时不发提示（用于失败路径，保留真正的错误信息）。
     */
    fun stopRealtimeSubtitles(
        save: Boolean = true,
        quiet: Boolean = false,
        userInitiated: Boolean = false
    ) {
        val controller = realtimeController ?: return
        controller.stop()
        realtimeController = null
        val engineId = realtimeEngineId
        val modelId = realtimeModelId
        val lang = realtimeLang
        realtimeEngineId = null
        realtimeModelId = null
        realtimeLang = null
        val cues = ArrayList(realtimeCues)
        realtimeCues.clear()

        val st = _uiState.value
        val cid = st.currentPage?.cid
        val bvid = st.currentBvid
        _uiState.value = st.copy(
            realtimeSubtitlesEnabled = false,
            currentSubtitle = null,
            subtitleCues = emptyList(),
            subtitleEnabled = false
        )
        if (userInitiated && cid != null) {
            // 实时开关本身不跨会话保存；只记录偏移，保留原本的手动选轨/关闭状态
            subtitlePreferenceManager.saveOffsets(
                st.currentAid, cid, st.subtitleOffsetX, st.subtitleOffsetY
            )
        }
        if (!save || cues.isEmpty() || engineId == null || modelId == null || cid == null ||
            bvid.isBlank()
        ) {
            if (!quiet) setMessage(BilibiliApp.instance.getString(R.string.str_pvm_realtime_stopped))
            return
        }
        saveRealtimeAndRefresh(engineId, modelId, lang.orEmpty(), bvid, cid, cues)
    }

    /**
     * 保存实时识别结果：固定用「引擎+模型+_realtime」的 id，只覆盖同一条实时轨，
     * 不会覆盖离线生成的同模型字幕。
     *
     * 写在进程级作用域里（不是 viewModelScope）：退出播放页时 ViewModel 会被清理、
     * viewModelScope 随之取消，若用它保存会写不完整。
     */
    private fun saveRealtimeToStore(
        engineId: String,
        modelId: String,
        lang: String,
        bvid: String,
        cid: Long,
        cues: List<SubtitleCue>,
        completed: Boolean = false
    ) {
        if (cues.isEmpty()) return
        val snapshot = ArrayList(cues)
        realtimePersistScope.launch {
            val engine = AsrEngineRegistry.engine(engineId)
            val model = engine?.model(modelId)
            val track = LocalSubtitleTrack(
                id = realtimeTrackId(engineId, modelId),
                kind = LOCAL_SUBTITLE_KIND_ASR,
                lang = lang,
                title = realtimeTrackTitle(engine?.displayName ?: engineId, model?.displayName ?: modelId, completed),
                modelName = modelId,
                createdAt = System.currentTimeMillis(),
                cues = snapshot,
                engine = engineId,
                mode = LOCAL_SUBTITLE_MODE_REALTIME,
                completed = completed
            )
            val key = LocalSubtitleStore.key(bvid, cid)
            // 追加保存：已有内容不覆盖，只补新识别出来的部分
            LocalSubtitleStore.appendGeneratedCues(
                BilibiliApp.instance, key, bvid, cid, track,
                videoTitle = _uiState.value.title
            )
        }
    }

    /** 保存并在页面上刷新/选中（用户手动停止实时字幕时用）。 */
    private fun saveRealtimeAndRefresh(
        engineId: String,
        modelId: String,
        lang: String,
        bvid: String,
        cid: Long,
        cues: List<SubtitleCue>
    ) {
        saveRealtimeToStore(engineId, modelId, lang, bvid, cid, cues)
        viewModelScope.launch {
            // 等落盘完成再刷新列表（写入在进程级作用域里，这里只是稍作等待）
            delay(150)
            refreshLocalTracks()
            val id = realtimeTrackId(engineId, modelId)
            val saved = _uiState.value.availableSubtitles
                .find { it.isLocal && it.localId == id }
            // 记住这条已保存的实时字幕，下次进入直接使用（不会重新启动识别）
            if (saved != null) selectSubtitle(saved, persist = true)
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_realtime_saved, cues.size))
        }
    }

    // ---------------- 本地字幕管理（多选删除） ----------------

    /** 打开本地字幕管理弹窗（读取当前视频的全部本地字幕）。 */
    fun openLocalSubtitleManager() {
        val st = _uiState.value
        val cid = st.currentPage?.cid ?: return
        if (st.currentBvid.isBlank()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_video_info_not_ready))
            return
        }
        viewModelScope.launch {
            val key = LocalSubtitleStore.key(st.currentBvid, cid)
            val items = withContext(Dispatchers.IO) {
                LocalSubtitleStore.list(BilibiliApp.instance, key).map {
                    LocalSubtitleItem(
                        id = it.id,
                        title = it.title.ifBlank { it.id },
                        cueCount = it.cues.size
                    )
                }
            }
            if (items.isEmpty()) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_no_local_subtitle_current))
                return@launch
            }
            _uiState.value = _uiState.value.copy(
                localSubtitleManage = LocalSubtitleManageUi(key, items)
            )
        }
    }

    fun toggleLocalSubtitleSelection(id: String) {
        val ui = _uiState.value.localSubtitleManage ?: return
        val selected = if (id in ui.selected) ui.selected - id else ui.selected + id
        _uiState.value = _uiState.value.copy(localSubtitleManage = ui.copy(selected = selected))
    }

    /** 全选/取消全选。 */
    fun toggleAllLocalSubtitles() {
        val ui = _uiState.value.localSubtitleManage ?: return
        val all = ui.items.map { it.id }.toSet()
        val selected = if (ui.selected.size == all.size) emptySet() else all
        _uiState.value = _uiState.value.copy(localSubtitleManage = ui.copy(selected = selected))
    }

    fun deleteSelectedLocalSubtitles() {
        val ui = _uiState.value.localSubtitleManage ?: return
        if (ui.selected.isEmpty()) {
            setMessage(BilibiliApp.instance.getString(R.string.str_pvm_select_subtitle_to_delete))
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                LocalSubtitleStore.deleteMany(BilibiliApp.instance, ui.key, ui.selected)
            }
            if (!ok) {
                setMessage(BilibiliApp.instance.getString(R.string.str_pvm_delete_failed))
                return@launch
            }
            val current = _uiState.value.currentSubtitle
            if (current != null && current.isLocal && current.localId in ui.selected) {
                selectSubtitle(null)
            }
            _uiState.value = _uiState.value.copy(localSubtitleManage = null)
            refreshLocalTracks()
            setMessage(
                BilibiliApp.instance.getString(R.string.str_pvm_deleted_local_subtitles, ui.selected.size)
            )
        }
    }

    fun closeLocalSubtitleManager() {
        _uiState.value = _uiState.value.copy(localSubtitleManage = null)
    }

    fun cancelPatch() {
        SubtitleGenManager.getInstance(BilibiliApp.instance).cancelPatch()
        _uiState.value = _uiState.value.copy(subtitlePatch = null)
    }

    /** 用识别文本替换 [start, end] 区间的原始 cue（合并句可能对应多条），时间沿用 union。 */
    private fun buildPatchedCues(
        cues: List<SubtitleCue>,
        start: Int,
        end: Int,
        text: String,
        fromMs: Long,
        toMs: Long,
        collapse: Boolean
    ): List<SubtitleCue>? {
        if (start !in cues.indices || end !in cues.indices || start > end) return null
        val from = (fromMs / 1000.0).coerceAtLeast(0.0)
        val to = (toMs / 1000.0).coerceAtLeast(from + 0.05)
        // 只微调时间：保留原有 cue 结构，只改首条起点与末条终点
        if (!collapse) {
            val updated = cues.toMutableList()
            // 逐条赋值：start == end 时第二条会保留刚写入的新起点
            updated[start] = updated[start].copy(from = from)
            updated[end] = updated[end].copy(to = to)
            // 再把与相邻句的重叠顺出去（上一句结尾/下一句开头跟着挪）
            return reconcileNeighbors(updated, start, end)
        }
        // 文本有变化（或合并句改写）：整段并为一条
        val newCue = SubtitleCue(from = from, to = to, content = text)
        val merged = (cues.take(start) + newCue + cues.drop(end + 1)).toMutableList()
        return reconcileNeighbors(merged, start, start)
    }

    /**
     * 让 [start]..[end] 这段与相邻句不重叠：
     * - 起点早于上一句结尾 → 上一句结尾跟着提前；
     * - 终点晚于下一句开头 → 下一句开头跟着推后。
     * 顺出去后若相邻句被压成非正长度，则给它保留最小长度并同步本次边界，避免产生无效字幕。
     */
    private fun reconcileNeighbors(
        cues: MutableList<SubtitleCue>,
        start: Int,
        end: Int
    ): List<SubtitleCue> {
        if (start !in cues.indices || end !in cues.indices || start > end) return cues
        if (start > 0) {
            val prev = cues[start - 1]
            val headFrom = cues[start].from
            // 只推不夹：相邻句最多被压到 0 长度，绝不反过来限制本次调整
            if (headFrom < prev.to) {
                cues[start - 1] = prev.copy(to = headFrom.coerceAtLeast(prev.from))
            }
        }
        if (end < cues.lastIndex) {
            val next = cues[end + 1]
            val tailTo = cues[end].to
            if (tailTo > next.from) {
                cues[end + 1] = next.copy(from = tailTo.coerceAtMost(next.to))
            }
        }
        return cues
    }

    /**
     * 识别文本缺句末标点时沿用原句标点，避免改变跟读的合并分句行为。
     * 只对识别结果用：手动编辑（保存/合并）要原样保留用户写的文本。
     */
    private fun carryTrailingPunctuation(text: String, original: String): String {
        if (text.isEmpty()) return text
        val marks = setOf('。', '！', '？', '…', '!', '?', '.')
        if (text.last() in marks) return text
        var i = original.length - 1
        val closers = setOf('”', '’', '"', '\'', '）', ')', '」', '』')
        val closerPart = StringBuilder()
        while (i >= 0 && original[i] in closers) {
            closerPart.insert(0, original[i])
            i--
        }
        return if (i >= 0 && original[i] in marks) {
            text + original[i] + closerPart
        } else {
            text
        }
    }

    private fun onGenCompleted(event: SubtitleGenManager.Event.Completed) {
        val st = _uiState.value
        val currentKey = st.currentPage?.let {
            if (st.currentBvid.isBlank()) "" else LocalSubtitleStore.key(st.currentBvid, it.cid)
        } ?: ""
        if (event.key == currentKey) {
            refreshLocalTracks()
            val track = _uiState.value.availableSubtitles
                .find { it.isLocal && it.localId == event.trackId }
            if (track != null && (!st.subtitleEnabled || st.currentSubtitle == null)) {
                selectSubtitle(track, persist = false)
            } else {
                // 重新生成覆盖了当前正在看的本地轨：刷新 cues 立即生效
                val current = _uiState.value.currentSubtitle
                if (current != null && current.isLocal && current.localId == event.trackId) {
                    LocalSubtitleStore.get(BilibiliApp.instance, current.localKey, current.localId)
                        ?.let { updated ->
                            _uiState.value = _uiState.value.copy(subtitleCues = updated.cues)
                        }
                }
            }
        }
        setMessage(
            BilibiliApp.instance.getString(R.string.str_pvm_subtitle_gen_completed, event.cueCount)
        )
    }

    override fun onCleared() {
        // 退出播放页：若实时字幕还在识别中，停止并保存当前已识别的内容
        realtimeController?.stop()
        realtimeController = null
        val engineId = realtimeEngineId
        val modelId = realtimeModelId
        val lang = realtimeLang.orEmpty()
        val cues = ArrayList(realtimeCues)
        val st = _uiState.value
        val cid = st.currentPage?.cid
        val bvid = st.currentBvid
        realtimeEngineId = null
        realtimeModelId = null
        realtimeLang = null
        realtimeCues.clear()
        if (cues.isNotEmpty() && engineId != null && modelId != null && cid != null &&
            bvid.isNotBlank()
        ) {
            // 用进程级作用域落盘，保证 ViewModel 被清理后写入仍能完成
            saveRealtimeToStore(engineId, modelId, lang, bvid, cid, cues)
        }
        super.onCleared()
    }

    init {
        val manager = SubtitleGenManager.getInstance(BilibiliApp.instance)
        viewModelScope.launch {
            manager.activeJob.collect { pair ->
                _uiState.value = _uiState.value.copy(
                    subtitleGen = pair?.let { (request, state) ->
                        SubtitleGenUi(request.title, state.phase, state.percent, state.message)
                    }
                )
            }
        }
        viewModelScope.launch {
            manager.events.collect { event ->
                when (event) {
                    is SubtitleGenManager.Event.Completed -> onGenCompleted(event)
                    is SubtitleGenManager.Event.Failed -> {
                        setMessage(event.message)
                        if (event.missingModel != null) {
                            _uiState.value = _uiState.value.copy(
                                missingAsrModel = event.missingModel
                            )
                        }
                    }
                    is SubtitleGenManager.Event.Cancelled ->
                        setMessage(BilibiliApp.instance.getString(R.string.str_pvm_gen_cancelled))
                }
            }
        }
        viewModelScope.launch {
            manager.patchState.collect { state ->
                val patch = _uiState.value.subtitlePatch ?: return@collect
                if (!patch.running || state == null) return@collect
                _uiState.value = _uiState.value.copy(
                    subtitlePatch = patch.copy(percent = state.percent, message = state.message)
                )
            }
        }
        viewModelScope.launch {
            manager.patchEvents.collect { event ->
                when (event) {
                    is SubtitleGenManager.PatchEvent.Recognized -> {
                        val patch = _uiState.value.subtitlePatch
                        if (patch != null && patch.trackKey == event.key) {
                            _uiState.value = _uiState.value.copy(
                                subtitlePatch = patch.copy(
                                    running = false,
                                    confirm = true,
                                    mergePrompt = false,
                                    blankPrompt = false,
                                    // 补标点只在这里做：识别结果常缺句末标点，沿用原句的，
                                    // 免得跟读把这一句和下一句并成一段。用户之后在编辑框里
                                    // 删掉标点则按他改的来，保存/合并都不会再补。
                                    text = carryTrailingPunctuation(
                                        event.text.trim(), patch.originalText
                                    )
                                )
                            )
                        }
                    }
                    is SubtitleGenManager.PatchEvent.Failed -> {
                        _uiState.value = _uiState.value.copy(subtitlePatch = null)
                        setMessage(event.message)
                    }
                    is SubtitleGenManager.PatchEvent.Cancelled -> {
                        _uiState.value = _uiState.value.copy(subtitlePatch = null)
                    }
                }
            }
        }
    }

}
