package com.bilibili.pure.ui.player

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.bilibili.pure.R
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.model.SubtitleCue
import com.bilibili.pure.util.SubtitleParser
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val REPLAY_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

private const val TAG = "ShadowingPanel"

// 下一句的预览背景色（当前句为白色半透明底）
private val NEXT_CUE_PREVIEW_COLOR = Color(0xFFFFC83D).copy(alpha = 0.10f)

/** A-B 复读条高度：上半是刻度与时间标签，下半是轨道。 */
private val AB_BAR_HEIGHT = 46.dp

/** A-B 轨道左右留白：给滑标半径留余量，避免停在句首/句尾时被裁掉一半。 */
private val AB_SIDE_PAD = 12.dp

/** A、B 最小间隔：防止区间退化成单点后「播到 B 就跳回」变成死循环式的 seek。 */
private const val AB_MIN_GAP_MS = 200L

/** 拖动时两次试听定位的最小毫秒差：小于它只更新滑标 UI，不碰播放器。 */
private const val AB_SEEK_MIN_STEP_MS = 50L

/** 主动跳转后，播放器位置与目标差距小于该值就算「已到位」，解除高亮锁定。 */
private const val SEEK_SETTLE_TOLERANCE_MS = 500L

/**
 * 复读范围：cueList 上的连续下标区间（含两端）。
 * 单句复读 = `startIndex == endIndex` 的退化区间，多句复读 = 合并首末句的时间范围。
 *
 * startCue/endCue 是端点句快照，只在字幕刷新 / 试听恢复时按内容重映射用 ——
 * 不能只存下标：字幕被编辑、合并、重识别后下标会漂移。
 */
private data class RepeatSpan(
    val startIndex: Int,
    val endIndex: Int,
    val startCue: SubtitleCue,
    val endCue: SubtitleCue
) {
    val isSingle: Boolean get() = startIndex == endIndex
    val indices: IntRange get() = startIndex..endIndex
}

/** 进「字幕时间轴」试听前的复读状态快照，退出时恢复。 */
private data class RepeatSnapshot(
    val sentence: Boolean,
    val span: RepeatSpan?,
    val multi: Boolean
)

/**
 * 影子跟读面板。
 *
 * 开启影子跟读后替代普通字幕：字幕以可上下滚动的句子列表展示（不跳转），
 * 当前朗读句高亮放大，点击某句才会回放跳转。控制区为播放器式圆形控制条：
 * 复读 / 上一句 / 播放暂停 / 下一句 / 定位 / 更多 同一排居中
 * （复读 = 循环播放复读范围：默认「多句」模式，可勾选相邻句子组成范围，
 * 定位 = 滚动回当前高亮句）；
 * 「更多」按钮用于显示/隐藏上方的快捷行（速度与字幕显示隐藏），同排按钮不隐藏。
 * 左划句子：隐藏/显示；右划句子：重新识别该句（仅语音识别生成的本地字幕）。
 *
 * 竖屏(landscape=false)与横屏(landscape=true)都叠加在视频上，
 * 区别仅在于列表最大高度与是否可拖动。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShadowingPanel(
    player: Player,
    speedCtl: SpeedController,
    subtitleCues: List<SubtitleCue>,
    modifier: Modifier = Modifier,
    landscape: Boolean = false,
    onWordLookup: ((word: String, cue: SubtitleCue) -> Unit)? = null,
    onReRecognize: ((cue: SubtitleCue, rawRange: IntRange) -> Unit)? = null,
    reRecognizeEnabled: Boolean = false,
    /** 当前视频（分 P）是否有本地字幕。 */
    hasLocalSubtitles: Boolean = false,
    /** 当前选中的是在线字幕：即使还没下载，也允许「加入视频词典」（点击后自动下载）。 */
    currentSubtitleOnline: Boolean = false,
    /** 当前视频（分 P）是否已加入「视频词典」整理列表。 */
    inVideoDictionary: Boolean = false,
    onToggleVideoDictionary: (Boolean) -> Unit = {},
    /** 编辑对话框正在回放试听：此时板子不要抢定位（复读循环）。 */
    previewing: Boolean = false,
    /** 打开「字幕时间轴」页（逐句校准起止时间）；为 null 时不显示该入口。 */
    onOpenTimeline: (() -> Unit)? = null,
    /** 当前字幕是否可调整时间（仅本地字幕）。 */
    timelineEnabled: Boolean = false,
    /** 非空时：定位到该时间点所在的句子并开启单句重复（消费一次后回调清空）。 */
    autoRepeatAtMs: Long? = null,
    onAutoRepeatConsumed: () -> Unit = {}
) {
    // 一条字幕一行，只做压换行与跳过空内容；不按标点拼接相邻句 ——
    // 要不要把两句并起来由用户在编辑对话框里点「合并」决定。
    // 每行记录自己的原始 cue 下标区间，供右划重识别精确回写。
    val cues = remember(subtitleCues) { SubtitleParser.indexedCues(subtitleCues) }
    val cueList = remember(cues) { cues.map { it.cue } }
    val scope = rememberCoroutineScope()
    // 提到这里声明：控制区的「定位」按钮也要用它滚动
    val listState = rememberLazyListState()
    var positionMs by remember { mutableLongStateOf(player.currentPosition) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    // 主动跳转的目标位置：seekTo 是异步生效的，播放器真正走到那儿之前，
    // 高亮先按它显示，免得采样到旧位置把高亮闪回上一句
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }
    // “隐藏字幕”模式：所有句子文本不显示，但分句跟读仍继续（持久化）
    var hideAllText by remember { mutableStateOf(AppSettings.shadowHideAll) }
    // 单句显示/隐藏覆盖：normal 模式下 forceHidden 生效；hideAll 模式下 forceShown 生效
    val forceShown = remember { mutableStateOf<Set<Int>>(emptySet()) }
    val forceHidden = remember { mutableStateOf<Set<Int>>(emptySet()) }
    var shadowSpeed by remember { mutableFloatStateOf(speedCtl.baseSpeed.coerceIn(0.25f, 2.0f)) }
    // 「更多」按钮：显示/隐藏上方快捷行（速度、字幕显示隐藏）；播放同排的按钮不隐藏
    var quickRowVisible by remember { mutableStateOf(true) }
    // 「复读」：循环播放 repeatSpan 覆盖的范围（单句或多句）
    var repeatSentence by remember { mutableStateOf(false) }
    var repeatSpan by remember { mutableStateOf<RepeatSpan?>(null) }
    // 「多句复读」模式：字幕行右侧出现复选框，勾选相邻句子组成复读范围。
    // 不做持久化：repeatSentence 本身就不持久化，单独记住模式会出现
    // 「多句模式但复读是关的、A-B 条都不显示」的割裂状态。
    var multiSelectMode by remember { mutableStateOf(false) }
    // A-B 复读区间（毫秒）：null = 跟随复读范围首尾，拖动滑标后才变成自定义的绝对时间。
    // 用「可空覆盖」而不是直接存绝对值：字幕被重识别/微调后，没拖过的区间会自动跟到新的首尾。
    var abA by remember { mutableStateOf<Long?>(null) }
    var abB by remember { mutableStateOf<Long?>(null) }
    // 拖动滑标中：抑制复读循环的「播到 B 就跳回 A」，否则手指还没松开就被拉走
    var abDragging by remember { mutableStateOf(false) }
    // 拖动前的播放状态：松手后据此恢复（暂停时只定位、不自动开播）
    var playingBeforeAbDrag by remember { mutableStateOf(false) }

    // 复读循环是长驻协程，必须用 rememberUpdatedState 才能在循环里读到最新值；
    // 直接读参数只会拿到它启动那一刻的旧值（时间轴/试听打开后仍会抢定位）。
    val previewingNow by rememberUpdatedState(previewing)
    val cueListNow by rememberUpdatedState(cueList)

    // 复读范围的首尾时间：由区间端点句派生（单句=句首/句尾，多句=合并范围）。
    // 终点防御性 coerceAtLeast：异常数据（终点早于起点）会让下面的 coerceIn 抛异常。
    val abStartMs = repeatSpan
        ?.let { cueList.getOrNull(it.startIndex) }
        ?.let { kotlin.math.ceil(it.from * 1000.0).toLong() }
        ?: 0L
    val abEndMs = repeatSpan
        ?.let { cueList.getOrNull(it.endIndex) }
        ?.let { (it.to * 1000).toLong().coerceAtLeast(abStartMs) }
        ?: 0L
    val abAMs = (abA ?: abStartMs).coerceIn(abStartMs, abEndMs)
    val abBMs = (abB ?: abEndMs).coerceIn(abStartMs, abEndMs)

    /** 某句是否在复读范围内（复选框勾选态由区间派生，视觉与区间永远一致）。 */
    fun isSelected(index: Int): Boolean = repeatSpan?.let { index in it.indices } == true

    /**
     * 字幕刷新/试听恢复时，把旧端点句按「内容相同且起点最近」映射回新下标。
     * 内容与起点都变了（重识别改写了文本）时退化为「起点最近」（沿用单句复读时的重映射策略）。
     */
    fun remapCueIndex(oldCue: SubtitleCue): Int? {
        if (cueList.isEmpty()) return null
        val sameText = cueList.withIndex().filter { it.value.content == oldCue.content }
        return (sameText.minByOrNull { abs(it.value.from - oldCue.from) }
            ?: cueList.withIndex().minByOrNull { abs(it.value.from - oldCue.from) })?.index
    }

    /** A-B 区间还原为复读范围首尾：清掉自定义值，首尾由 repeatSpan 端点派生。 */
    fun resetAbToRange() {
        abA = null
        abB = null
    }

    /**
     * 主动跳转：记下目标位置。播放器真正走到那儿之前，高亮都按目标位置显示 ——
     * seekTo 是异步生效的，中间那几拍采样到的还是旧位置，
     * 不锁的话高亮会先闪回原来那句、下一拍才跳过去。
     */
    fun seekToAndHold(targetMs: Long) {
        player.seekTo(targetMs)
        pendingSeekMs = targetMs
        positionMs = targetMs
    }

    // 进时间轴/开始试听前：先停掉复读，别让面板再碰播放位置；
    // 这里记下当时的复读状态，退出后恢复（否则回来复读按钮就灭了）
    var repeatBeforePreview by remember { mutableStateOf<RepeatSnapshot?>(null) }

    LaunchedEffect(previewing) {
        if (previewing) {
            repeatBeforePreview = RepeatSnapshot(repeatSentence, repeatSpan, multiSelectMode)
            repeatSentence = false
            repeatSpan = null
            multiSelectMode = false
            return@LaunchedEffect
        }
        val saved = repeatBeforePreview ?: return@LaunchedEffect
        repeatBeforePreview = null
        // 之前开着就恢复开着，之前是关的就恢复成关（两种都显式写回，
        // 免得这段时间里被别的逻辑打开过）
        val oldSpan = saved.span
        val restored = if (!saved.sentence || oldSpan == null) {
            null
        } else {
            // 时间轴里可能改过这些行的文本或起止时间，按内容把两个端点重新映射到新下标
            val si = remapCueIndex(oldSpan.startCue)
            val ei = remapCueIndex(oldSpan.endCue)
            if (si == null || ei == null) {
                null
            } else {
                val a = minOf(si, ei)
                val b = maxOf(si, ei)
                RepeatSpan(a, b, cueList[a], cueList[b])
            }
        }
        repeatSpan = restored
        multiSelectMode = restored != null && saved.multi
        repeatSentence = restored != null
        if (restored == null) return@LaunchedEffect
        resetAbToRange()
        // 时间轴里的试听把播放位置带走了，恢复时回到范围首句开头接着练
        if (speedCtl.isOverrideActive) speedCtl.stopOverride()
        seekToAndHold(kotlin.math.ceil(restored.startCue.from * 1000.0).toLong())
        player.play()
    }

    // 字幕内容变化（如逐句重识别替换）后，按下标记录的覆盖集合失效
    LaunchedEffect(subtitleCues) {
        forceShown.value = emptySet()
        forceHidden.value = emptySet()
        // 字幕被编辑/微调/重识别后，复读范围要指向新数据，
        // 否则仍在用旧的时间戳定位，看起来像「更新没生效」。
        val old = repeatSpan
        if (old != null) {
            val si = remapCueIndex(old.startCue)
            val ei = remapCueIndex(old.endCue)
            if (si == null || ei == null) {
                // 端点句已不存在：范围作废，别留一个指向空句的区间（A-B 条会显示 0:00）
                repeatSpan = null
                multiSelectMode = false
            } else {
                val a = minOf(si, ei)
                val b = maxOf(si, ei)
                val newStart = cueList[a]
                val newEnd = cueList[b]
                repeatSpan = RepeatSpan(a, b, newStart, newEnd)
                // 范围首尾的起止时间变了才把 A-B 拉回范围（旧区间已无意义）；
                // 只是字幕列表刷新（时间戳不变）时保留用户拖好的区间。
                val timingChanged =
                    newStart.from != old.startCue.from || newStart.to != old.startCue.to ||
                        newEnd.from != old.endCue.from || newEnd.to != old.endCue.to
                if (timingChanged) resetAbToRange()
            }
        }
    }

    // 当前句 = 「最后一句已经开始朗读的」（不是严格落在 from~to 内）：
    // 字幕按标点/停顿切条后句间会有空隙，若空隙中把当前句置空，高亮会闪没、看起来"没跟上"。
    val currentIndex = remember(cueList, positionMs) {
        cueList.indexOfLast { it.from * 1000 <= positionMs }
    }

    // 接下来要播的那句：按播放位置独立计算，这样句间空隙时也能定位到下一条字幕。
    // 预览底色只在“当前没有任何句子高亮”时显示。
    val nextIndex = remember(cueList, positionMs) {
        cueList.indexOfFirst { it.from * 1000 > positionMs }
    }

    // 某句文本当前是否隐藏：全部隐藏时默认隐藏，除非该句被“左滑显示”；
    // 正常显示时默认显示，除非该句被“左滑隐藏”
    fun isRowHidden(index: Int): Boolean =
        if (hideAllText) index !in forceShown.value else index in forceHidden.value

    fun toggleRowHidden(index: Int) {
        if (hideAllText) {
            forceShown.value =
                if (index in forceShown.value) forceShown.value - index else forceShown.value + index
        } else {
            forceHidden.value =
                if (index in forceHidden.value) forceHidden.value - index else forceHidden.value + index
        }
    }

    /**
     * 点到区间外的选择变化：
     * 正好挨着区间的上一句 / 下一句 → 扩选（并入范围）；
     * 隔了句子的 → 以点中的这句为新的选择，之前选的多句全部取消。
     */
    fun selectOutside(cur: RepeatSpan, index: Int, cue: SubtitleCue): RepeatSpan = when {
        index == cur.startIndex - 1 -> RepeatSpan(index, cur.endIndex, cue, cur.endCue)
        index == cur.endIndex + 1 -> RepeatSpan(cur.startIndex, index, cur.startCue, cue)
        else -> RepeatSpan(index, index, cue, cue)
    }

    /**
     * 勾选/取消某句参与复读。始终维持「连续区间」语义：
     * - 还没选过 → 只选这一句
     * - 区间外相邻句 → 扩选一句；区间外不相邻 → 改选这一句（清掉之前的多句选择）
     * - 区间端点 → 收缩一格
     * - 区间中间 → 收敛为只选这一句（单一区间无法表达「中间挖洞」，
     *   且必须给出可见反馈，否则用户会以为复选框坏了）
     * - 单句时点唯一勾选 → 保持不变（区间至少要有一句；关复读有复读按钮）
     */
    fun toggleRepeatSelection(index: Int) {
        val current = cueList.getOrNull(index) ?: return
        val cur = repeatSpan
        val next = when {
            cur == null -> RepeatSpan(index, index, current, current)
            index < cur.startIndex || index > cur.endIndex ->
                selectOutside(cur, index, current)
            cur.isSingle -> cur
            index == cur.startIndex -> {
                val cue = cueList.getOrNull(index + 1) ?: return
                RepeatSpan(index + 1, cur.endIndex, cue, cur.endCue)
            }
            index == cur.endIndex -> {
                val cue = cueList.getOrNull(index - 1) ?: return
                RepeatSpan(cur.startIndex, index - 1, cur.startCue, cue)
            }
            else -> RepeatSpan(index, index, current, current)
        }
        if (next == cur) return
        repeatSpan = next
        // 范围变了，A-B 拉回新范围的首尾，A-B 条刻度随之刷新
        resetAbToRange()
    }

    /** 「整句 ↔ 多句」模式开关。切回单句时锚定到当前播放句（落在范围内）或范围首句。 */
    fun toggleMultiSelectMode() {
        if (!multiSelectMode) {
            multiSelectMode = true
            return
        }
        multiSelectMode = false
        val cur = repeatSpan ?: return
        if (cur.isSingle) return
        val anchor = if (currentIndex in cur.indices) currentIndex else cur.startIndex
        val cue = cueList.getOrNull(anchor) ?: return
        repeatSpan = RepeatSpan(anchor, anchor, cue, cue)
        resetAbToRange()
    }

    /**
     * 定位到某句并开始播放（不碰复读范围）。
     * 落点必须向上取整：cue.from*1000 是浮点数（12.345*1000 = 12344.999999999998），
     * 截断后会落在句首之前一丁点，高亮按「最后一条 from ≤ 位置」判定就算成上一句。
     * 循环里的回跳边界也用的是 ceil，这里保持一致。
     */
    fun seekAndPlayTo(index: Int) {
        val cue = cueList.getOrNull(index) ?: return
        if (speedCtl.isOverrideActive) speedCtl.stopOverride()
        val target = kotlin.math.ceil(cue.from * 1000.0).toLong()
        // 播放地址过期/解码错误后 ExoPlayer 会停在 IDLE，此时 seekTo/play 都被忽略，
        // 看起来就是「点字幕没反应」。先对当前媒体源重试 prepare，能恢复就不用退出重进。
        if (player.playbackState == Player.STATE_IDLE || player.playerError != null) {
            Log.w(
                TAG,
                "seek on not-ready player: state=${player.playbackState}, " +
                    "error=${player.playerError?.message}"
            )
            runCatching { player.prepare() }.onFailure { Log.e(TAG, "prepare failed", it) }
        }
        Log.d(TAG, "seek cue=$index target=$target state=${player.playbackState}")
        seekToAndHold(target)
        player.play()
    }

    /**
     * 点某句字幕：定位播放。复读开着时，单句模式重设范围为该句；
     * 多句模式按「区间外相邻句并入、不相邻则改选这一句」调整范围（区间内只定位）。
     */
    fun replayAt(index: Int) {
        val cue = cueList.getOrNull(index) ?: return
        if (repeatSentence) {
            val cur = repeatSpan
            if (cur == null || !multiSelectMode) {
                // 单句模式：点句子 = 重新开始练这一句，A-B 回到整句（重复点同一句也要还原，
                // 否则范围没变、用户会以为「点了没反应」）
                repeatSpan = RepeatSpan(index, index, cue, cue)
                resetAbToRange()
            } else if (index !in cur.indices) {
                // 多句模式点范围外的句子：相邻句并入，隔了句子的改为只选它（清掉之前的多句选择）。
                // 无论哪种，点中的这句都会进入范围 —— 否则循环会在播到 B 时立刻把播放拉回范围，
                // 表现为「点了外面一句马上又被拽回去」，像坏了。
                repeatSpan = selectOutside(cur, index, cue)
                resetAbToRange()
            }
            // 多句模式点在范围内：正常只定位。但如果自定义 A-B 区间不包含这句，
            // 循环会在下一拍把播放拉回 A-B 小段，看起来像点击无效；手动点句优先，回到整段。
            val clickMs = kotlin.math.ceil(cue.from * 1000.0).toLong()
            val customA = abA
            val customB = abB
            if ((customA != null && clickMs < customA) || (customB != null && clickMs >= customB)) {
                resetAbToRange()
            }
        }
        seekAndPlayTo(index)
    }

    /**
     * 被长按的词 → 该词落在的那条**原始字幕**。
     * 展示项与原始字幕目前是一对一，但链接仍按原始条的下标取：
     * 重识别回写用的是原始下标，链接也必须落在原始句上才准。
     */
    fun rawCueOf(item: SubtitleParser.IndexedCue, wordOrdinal: Int): SubtitleCue {
        var seen = 0
        for (i in item.rawRange) {
            val raw = subtitleCues.getOrNull(i) ?: continue
            val words = segmentSubtitle(raw.content).count { it.isWord }
            if (wordOrdinal < seen + words) return raw
            seen += words
        }
        return item.cue
    }

    /** 复读：切换「循环播放复读范围」。开启时定位到当前句（空隙中则用即将播放的那句）。 */
    fun toggleSentenceRepeat() {
        if (repeatSentence) {
            repeatSentence = false
            repeatSpan = null
            multiSelectMode = false
            resetAbToRange()
            return
        }
        val index = when {
            currentIndex in cueList.indices -> currentIndex
            nextIndex in cueList.indices -> nextIndex
            cueList.isNotEmpty() -> 0
            else -> return
        }
        val cue = cueList[index]
        repeatSentence = true
        // 默认进入「多句」模式：先定位当前句，勾选框可直接扩选相邻句
        multiSelectMode = true
        repeatSpan = RepeatSpan(index, index, cue, cue)
        // 每次开启复读都从整句范围开始（首句已选中，可继续勾选相邻句）
        resetAbToRange()
        replayAt(index)
    }

    /**
     * 上一句 / 下一句。
     * 多句模式下是「换一句练」：勾选新句并清掉之前勾选的多句（想再连读就继续用复选框扩选），
     * 否则每翻一句都会把新句并进范围，几下就攒成一大段，没法连着复读两句。
     */
    fun stepCue(offset: Int) {
        val base = if (currentIndex >= 0) currentIndex else nextIndex - 1
        val target = base + offset
        if (target !in cueList.indices) return
        if (repeatSentence && multiSelectMode) {
            val cue = cueList[target]
            repeatSpan = RepeatSpan(target, target, cue, cue)
            resetAbToRange()
            seekAndPlayTo(target)
            return
        }
        replayAt(target)
    }

    /** 定位：把列表滚动到当前高亮句（保留上方一句作上下文）。 */
    fun scrollToActive(listState: LazyListState, scope: CoroutineScope) {
        val target = if (currentIndex >= 0) currentIndex else nextIndex
        if (target < 0) return
        scope.launch { listState.animateScrollToItem((target - 1).coerceAtLeast(0)) }
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun changeSpeed(newSpeed: Float) {
        shadowSpeed = newSpeed
        if (speedCtl.isOverrideActive) speedCtl.stopOverride()
        speedCtl.setBase(newSpeed)
    }

    // 历史卡片跳转进来：定位到指定时间点的句子并开启复读（只做一次）
    LaunchedEffect(autoRepeatAtMs, cueList) {
        val at = autoRepeatAtMs ?: return@LaunchedEffect
        if (cueList.isEmpty()) return@LaunchedEffect
        val idx = cueList.indexOfLast { it.from * 1000 <= at }
            .let { if (it >= 0) it else cueList.indexOfFirst { c -> c.from * 1000 > at } }
        val index = if (idx in cueList.indices) idx else 0
        val cue = cueList[index]
        repeatSentence = true
        // 与手动启动复读一致：默认「多句」模式，先选中词所在句，可继续勾选相邻句
        multiSelectMode = true
        repeatSpan = RepeatSpan(index, index, cue, cue)
        resetAbToRange()
        // 落点用链接里的时间戳本身（该词所在字幕句的起点），而不是整句的起点，
        // 这样从历史卡片点回来能落到那个词上。
        if (speedCtl.isOverrideActive) speedCtl.stopOverride()
        seekToAndHold(at)
        player.play()
        onAutoRepeatConsumed()
    }

    // 刷新播放位置/状态；复读开启时，播到范围结尾回到范围开头循环
    LaunchedEffect(player, cues, repeatSentence) {
        player.repeatMode = Player.REPEAT_MODE_OFF
        while (true) {
            val pos = player.currentPosition
            isPlaying = player.isPlaying
            // 主动跳转后播放器还没走到目标位置：高亮先按目标位置显示，
            // 这几拍的 pos 还是旧值，直接用它会把高亮闪回原来那句。
            // 到位（或本来就是自由播放）后解除锁定。
            val pending = pendingSeekMs
            val settled = pending == null || abs(pos - pending) <= SEEK_SETTLE_TOLERANCE_MS
            if (settled && pending != null) pendingSeekMs = null
            // 这一拍要显示的位置：默认就是播放器当前位置，回跳时改成回跳后的位置
            var displayMs = if (settled) pos else pending ?: pos

            // 复读范围：直读 state（repeatSpan / cueListNow），多句时首末句即合并段。
            val span = repeatSpan
            // 试听（编辑对话框的回放）期间不抢定位；跳转未到位时 pos 不可信，不做回跳判断
            if (settled && !previewingNow && repeatSentence && span != null && player.isPlaying) {
                val first = cueListNow.getOrNull(span.startIndex)
                val last = cueListNow.getOrNull(span.endIndex)
                if (first != null && last != null) {
                    // 向上取整：落点必须在句首之后，否则高亮/字幕会判成「上一句还没结束」
                    val fromMs = kotlin.math.ceil(first.from * 1000.0).toLong()
                    // 防御异常数据（终点早于起点）：后面的 coerceIn 在 min > max 时会抛异常
                    val toMs = (last.to * 1000).toLong().coerceAtLeast(fromMs)
                    // 循环边界取 A-B 区间；没拖过滑标时 A/B 就是范围首尾，单句时等于整句复读。
                    // 这里不用上面派生好的 abAMs/abBMs：它们是普通 val，长驻协程里读到的
                    // 会是启动那一刻的旧值。
                    val loopBackMs = (abB ?: toMs).coerceIn(fromMs, toMs).coerceAtLeast(fromMs + 1)
                    val loopFromMs = (abA ?: fromMs)
                        .coerceIn(fromMs, (loopBackMs - 1).coerceAtLeast(fromMs))
                    // 正好播到 B 就跳回 A：用 -100ms 会把尾音切掉，而多加余量会
                    // 多播进下一句、听起来像定位偏了（时间轴页的试听就是停在 to）。
                    // 位置每 60ms 才采样一次，实际只会略微多播、不会提前。
                    // 拖滑标中不回拉，否则手指还没松开就被拽走。
                    if (!abDragging && pos >= loopBackMs) {
                        // 回跳同样要锁定目标：采样时位置已经越过句末，下一拍若还读到
                        // 旧位置，高亮会先闪到下一句、再跳回来
                        seekToAndHold(loopFromMs)
                        player.play()
                        displayMs = loopFromMs
                    }
                }
            }
            positionMs = displayMs
            delay(60)
        }
    }

    Column(
        modifier = modifier
            .background(Color(0xF20B0B0B))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        // 横屏由 ResizableFloatingPanel 包裹，顶部预留 26dp 拖动条
        if (landscape) {
            Spacer(modifier = Modifier.height(26.dp))
        }
        // A-B 复读条：只在「循环复读」开启时出现（复读关闭即隐藏）。
        // 多句模式下 cueStartMs/cueEndMs 就是勾选范围的合并段，刻度与滑标随之刷新。
        if (repeatSentence && repeatSpan != null) {
            AbRepeatBar(
                cueStartMs = abStartMs,
                cueEndMs = abEndMs,
                aMs = abAMs,
                bMs = abBMs,
                positionMs = positionMs,
                multiMode = multiSelectMode,
                onToggleMode = { toggleMultiSelectMode() },
                onRangeChange = { a, b ->
                    abA = a
                    abB = b
                },
                onDragStateChange = { abDragging = it },
                onDragStart = {
                    playingBeforeAbDrag = player.isPlaying
                    if (speedCtl.isOverrideActive) speedCtl.stopOverride()
                    // 试听必须出声：拖动中先播起来，松手后再按拖动前的状态恢复
                    player.play()
                },
                onPreviewSeek = { ms -> player.seekTo(ms) },
                onDragEnd = { a ->
                    abDragging = false
                    player.seekTo(a)
                    if (playingBeforeAbDrag) player.play() else player.pause()
                },
                onResetRange = { resetAbToRange() }
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
            if (cues.isEmpty()) {
                Text(
                    text = stringResource(R.string.str_shadow_waiting_subtitles),
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                // 可滚动字幕列表：上下滚动只浏览，点击某句才跳转。
                // 正在朗读的句子若未完整显示在可视区，自动滚动定位（保留上方一句作上下文）；
                // 但若用户已向下滚动浏览未来的句子，则不打断。
                LaunchedEffect(currentIndex) {
                    if (currentIndex < 0 || listState.isScrollInProgress) return@LaunchedEffect
                    val info = listState.layoutInfo
                    val firstVisible = info.visibleItemsInfo.firstOrNull()?.index ?: 0
                    if (currentIndex < firstVisible) return@LaunchedEffect
                    val item = info.visibleItemsInfo.firstOrNull { it.index == currentIndex }
                    val fullyVisible = item != null &&
                        item.offset >= info.viewportStartOffset &&
                        item.offset + item.size <= info.viewportEndOffset
                    if (!fullyVisible) {
                        listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    itemsIndexed(cues) { index, item ->
                        val cue = item.cue
                        val active = index == currentIndex
                        val isPrev = index == currentIndex - 1
                        val isNext = index == nextIndex
                        val alpha = when {
                            active -> 1f
                            isPrev || isNext -> 0.55f
                            else -> 0.38f
                        }
                        val itemFontSize = when {
                            active && landscape -> 18.sp
                            active -> 20.sp
                            landscape -> 13.sp
                            else -> 15.sp
                        }
                        val itemLineHeight = when {
                            active && landscape -> 24.sp
                            active -> 28.sp
                            landscape -> 18.sp
                            else -> 20.sp
                        }
                        val hidden = isRowHidden(index)

                        // 左滑切换本句显示/隐藏；右滑重新识别本句。
                        // 只在「横向位移明显占优」时消费，不干扰列表上下滚动与点击；
                        // 横向锁定必须发生在长按阈值之前，避免长按查词后再拖动同时触发两件事。
                        // key 里必须带 item：手势协程是长驻的，字幕被合并/重识别改写后
                        // index 没变、协程不重启，闭包里的 cue 会一直是改写前的旧句子
                        // （表现为「右滑进编辑器还是编辑前的内容」）。
                        val swipeModifier = Modifier.pointerInput(index, reRecognizeEnabled, item) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val slop = viewConfiguration.touchSlop
                                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                val minSwipe = 48.dp.toPx()
                                var totalX = 0f
                                var totalY = 0f
                                var lockedHorizontal = false
                                var lockedInTime = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    totalX += change.positionChange().x
                                    totalY += change.positionChange().y
                                    if (!lockedHorizontal &&
                                        (abs(totalX) > slop || abs(totalY) > slop)
                                    ) {
                                        lockedHorizontal = abs(totalX) > abs(totalY) * 1.5f
                                        lockedInTime = lockedHorizontal &&
                                            (change.uptimeMillis - down.uptimeMillis) < longPressTimeout
                                    }
                                    if (lockedHorizontal) {
                                        change.consume()
                                    }
                                }
                                if (!lockedHorizontal || !lockedInTime || abs(totalX) < minSwipe) {
                                    return@awaitEachGesture
                                }
                                if (totalX < 0) {
                                    toggleRowHidden(index)
                                } else if (reRecognizeEnabled) {
                                    onReRecognize?.invoke(cue, item.rawRange)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        active -> Color.White.copy(alpha = 0.1f)
                                        isNext && currentIndex < 0 -> NEXT_CUE_PREVIEW_COLOR
                                        // 多句模式下复读范围内的句子淡黄底，合并段一眼可见
                                        multiSelectMode && isSelected(index) ->
                                            Color(0xFFFFC83D).copy(alpha = 0.08f)
                                        else -> Color.Transparent
                                    }
                                )
                                .padding(start = 6.dp, end = 8.dp, top = 3.dp, bottom = 3.dp)
                                .then(swipeModifier),
                            verticalAlignment = Alignment.Top
                        ) {
                            // 句子编号：永远显示，不受隐藏影响
                            Text(
                                text = "${index + 1}",
                                color = Color.White.copy(alpha = if (active) 0.9f else 0.45f),
                                fontSize = if (active) 13.sp else 11.sp,
                                modifier = Modifier.width(24.dp).padding(top = 4.dp)
                            )

                            Box(modifier = Modifier.weight(1f)) {
                                if (hidden) {
                                    // 隐藏句：与未隐藏用同一种 Text 渲染（同字号/行高/截断），
                                    // 文字颜色透明（字形不可见），无背景填充
                                    Text(
                                        text = AnnotatedString(cue.content),
                                        color = Color.Transparent,
                                        fontSize = itemFontSize,
                                        lineHeight = itemLineHeight,
                                        maxLines = if (active) Int.MAX_VALUE else 2,
                                        overflow = if (active) TextOverflow.Visible else TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { replayAt(index) }
                                    )
                                } else if (active) {
                                    LookupableSentence(
                                        text = cue.content,
                                        color = Color.White.copy(alpha = alpha),
                                        fontSize = itemFontSize,
                                        lineHeight = itemLineHeight,
                                        onClick = { replayAt(index) },
                                        onWordLongPress = onWordLookup?.let { outer ->
                                            // 传该词自己那条原始字幕：链接才能定位到它
                                            { word, ordinal -> outer(word, rawCueOf(item, ordinal)) }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Text(
                                        text = AnnotatedString(cue.content),
                                        color = Color.White.copy(alpha = alpha),
                                        fontSize = itemFontSize,
                                        lineHeight = itemLineHeight,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { replayAt(index) }
                                    )
                                }
                            }

                            // 多句模式的勾选框：放在行末，文本区宽度稳定不被挤压。
                            // 不用 material3 Checkbox：它带 48dp 最小触摸目标，会把密集的字幕行撑高
                            // （material3 1.2.x 无「关闭最小尺寸」的开关），这里自绘一个 22dp 的勾选框。
                            if (multiSelectMode && repeatSpan != null) {
                                val selectLabel = stringResource(R.string.str_shadow_select_sentence)
                                RepeatCheckbox(
                                    checked = isSelected(index),
                                    onClick = { toggleRepeatSelection(index) },
                                    modifier = Modifier
                                        .padding(start = 4.dp, top = 2.dp)
                                        .semantics { contentDescription = selectLabel }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 快捷设置行：加入词典 / 字幕显示隐藏 / 时间轴 / 速度（−值+在最右）；
            // 整行由「更多」按钮控制显隐
            if (quickRowVisible) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val idx = REPLAY_SPEEDS.indexOfFirst { it >= shadowSpeed }.let {
                        if (it == -1) REPLAY_SPEEDS.lastIndex else it
                    }
                    // 勾选后立即整理该视频（分 P）的本地字幕，取消后完全删除词典内容；
                    // 有本地字幕，或当前是在线字幕（点击后自动下载）时可选
                    ShadowPill(
                        text = stringResource(
                            if (inVideoDictionary) R.string.str_shadow_in_dictionary
                            else R.string.str_shadow_add_to_dictionary
                        ),
                        enabled = hasLocalSubtitles || currentSubtitleOnline,
                        active = inVideoDictionary,
                        onClick = { onToggleVideoDictionary(!inVideoDictionary) }
                    )
                    ShadowPill(
                        text = stringResource(
                            if (hideAllText) R.string.str_shadow_hide else R.string.str_shadow_show
                        ),
                        active = hideAllText,
                        onClick = {
                            hideAllText = !hideAllText
                            AppSettings.shadowHideAll = hideAllText
                        }
                    )
                    // 逐句校准字幕起止时间
                    if (onOpenTimeline != null) {
                        ShadowPill(
                            text = stringResource(R.string.str_shadow_timeline),
                            enabled = timelineEnabled,
                            onClick = onOpenTimeline
                        )
                    }
                    // −/+ 直接改变整体播放速度，范围 0.25x–2x；点中间值恢复 1x
                    ShadowPill(text = "−", enabled = idx > 0, onClick = {
                        changeSpeed(REPLAY_SPEEDS[idx - 1])
                    })
                    ShadowPill(text = formatSpeed(REPLAY_SPEEDS[idx]), active = true, onClick = {
                        changeSpeed(1.0f)
                    })
                    ShadowPill(text = "+", enabled = idx < REPLAY_SPEEDS.lastIndex, onClick = {
                        changeSpeed(REPLAY_SPEEDS[idx + 1])
                    })
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 一排按钮：定位 / 上一句 / 播放（居中稍大）/ 下一句 / 复读 / ⋯
            // 每个按钮用等高 Box 包裹，保证大小不同也上下居中对齐
            val stepBase = if (currentIndex >= 0) currentIndex else nextIndex - 1
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CenteredControlSlot {
                    CircleControlButton(
                        icon = Icons.Filled.MyLocation,
                        contentDescription = stringResource(R.string.str_shadow_locate_current),
                        enabled = cueList.isNotEmpty(),
                        onClick = { scrollToActive(listState, scope) }
                    )
                }
                CenteredControlSlot {
                    CircleControlButton(
                        icon = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.str_shadow_prev_sentence),
                        enabled = stepBase > 0,
                        onClick = { stepCue(-1) }
                    )
                }
                CenteredControlSlot {
                    CircleControlButton(
                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.str_shadow_pause else R.string.str_shadow_play
                        ),
                        size = 54.dp,
                        primary = true,
                        onClick = { togglePlayPause() }
                    )
                }
                CenteredControlSlot {
                    CircleControlButton(
                        icon = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.str_shadow_next_sentence),
                        enabled = stepBase < cues.lastIndex,
                        onClick = { stepCue(1) }
                    )
                }
                CenteredControlSlot {
                    CircleControlButton(
                        icon = Icons.Filled.Replay,
                        contentDescription = stringResource(
                            if (repeatSentence) R.string.str_shadow_cancel_repeat
                            else R.string.str_shadow_repeat_sentence
                        ),
                        enabled = cueList.isNotEmpty(),
                        active = repeatSentence,
                        onClick = { toggleSentenceRepeat() }
                    )
                }
                CenteredControlSlot {
                    CircleControlButton(
                        icon = Icons.Filled.MoreHoriz,
                        contentDescription = stringResource(
                            if (quickRowVisible) R.string.str_shadow_hide_quick
                            else R.string.str_shadow_show_quick
                        ),
                        active = quickRowVisible,
                        onClick = { quickRowVisible = !quickRowVisible }
                    )
                }
            }
        }
}

/** 固定高度的槽位：让一排里大小不同的圆形按钮按中心线对齐。 */
@Composable
private fun CenteredControlSlot(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.height(54.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** 播放器式圆形控制按钮：主按钮琥珀底深色图标，次要按钮半透明底白图标。 */
@Composable
private fun CircleControlButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    primary: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true
) {
    val background = when {
        !enabled -> Color(0x1AFFFFFF)
        primary -> Color(0xFFFFC83D)
        active -> Color(0xFFFFC83D).copy(alpha = 0.22f)
        else -> Color(0x26FFFFFF)
    }
    val tint = when {
        !enabled -> Color.White.copy(alpha = 0.3f)
        primary -> Color(0xFF151515)
        active -> Color(0xFFFFC83D)
        else -> Color.White.copy(alpha = 0.92f)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size * 0.5f)
        )
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

/**
 * 多句复读的小勾选框。
 * 自绘而不是用 material3 Checkbox：后者自带 48dp 最小触摸目标，会把密集的字幕行撑高，
 * 而 material3 1.2.x 没有关闭该行为的开关。这里是 22dp 方框 + 手绘对勾，与 ShadowPill 同风格。
 */
@Composable
private fun RepeatCheckbox(
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    val accent = Color(0xFFFFC83D)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(5.dp))
            .background(if (checked) accent else Color.White.copy(alpha = 0.10f))
            .border(
                width = 1.dp,
                color = if (checked) accent else Color.White.copy(alpha = 0.45f),
                shape = RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Canvas(modifier = Modifier.size(size * 0.55f)) {
                val w = this.size.width
                val h = this.size.height
                val stroke = w * 0.16f
                // 对勾：短划向下再向右上方挑起
                drawLine(
                    color = Color(0xFF151515),
                    start = Offset(0f, h * 0.55f),
                    end = Offset(w * 0.38f, h),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF151515),
                    start = Offset(w * 0.38f, h),
                    end = Offset(w, h * 0.08f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun ShadowPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false
) {
    val contentColor = when {
        !enabled -> Color.White.copy(alpha = 0.3f)
        active -> Color(0xFFFFC83D)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val bgColor = if (active) Color.White.copy(alpha = 0.14f) else Color(0x33FFFFFF)
    Text(
        text = text,
        color = contentColor,
        fontSize = 12.sp,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

/** A-B 条上的时间文本：分:秒.十分位（如 0:12.3）；用 US locale 保证小数点是「.」。 */
private fun formatAbTime(ms: Long): String {
    // 先按十分位取整再拆分秒数，避免 59.95s 被格式化成「0:60.0」
    val totalDeci = (ms.coerceAtLeast(0L) + 50) / 100
    val m = totalDeci / 600
    val s = (totalDeci % 600) / 10.0
    return String.format(java.util.Locale.US, "%d:%04.1f", m, s)
}

/**
 * A-B 复读区间条：只在「循环复读」开启时出现，插在字幕列表上方。
 *
 * 上一行是 A/B 当前时间、模式开关（整句 ↔ 多句）与「复位」按钮；下面一条 Canvas 画
 * 复读范围的时间刻度、轨道、A-B 高亮段、当前播放位置指针与 A/B 两个滑标。
 * 刻度范围就是复读范围：单句模式是本句，多句模式是勾选句子的合并段；
 * A/B 默认落在范围首尾（等于整段复读），拖动滑标才变成自定义区间。
 *
 * 手势只有一条 pointerInput（挂在整条上）：按下时按 x 距离决定拖 A 还是 B，
 * 拖动中按 x 反算毫秒回调父级（父级节流后实时定位试听），松手后由父级从新的 A 点续播。
 * 手指移出本条仍会收到事件（down 时指针已绑定到本节点），越界由映射函数钳制。
 */
@Composable
private fun AbRepeatBar(
    cueStartMs: Long,
    cueEndMs: Long,
    aMs: Long,
    bMs: Long,
    positionMs: Long,
    /** 是否处于多句复读模式（pill 显示当前模式并据此高亮）。 */
    multiMode: Boolean,
    onToggleMode: () -> Unit,
    /** 拖动中区间变化（内部已保证 A/B 不互相穿过）。 */
    onRangeChange: (aMs: Long, bMs: Long) -> Unit,
    onDragStateChange: (dragging: Boolean) -> Unit,
    onDragStart: () -> Unit,
    /** 拖动中的试听定位（父级已节流）。 */
    onPreviewSeek: (ms: Long) -> Unit,
    /** 松手：父级据此把播放位置落回新的 A 点。 */
    onDragEnd: (aMs: Long) -> Unit,
    /** A-B 拉回复读范围首尾（单句=整句，多句=合并段）。 */
    onResetRange: () -> Unit,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val tickStyle = remember {
        TextStyle(color = Color.White.copy(alpha = 0.45f), fontSize = 9.sp)
    }

    // 手势协程是长驻的（pointerInput(Unit)），参数与回调必须包 rememberUpdatedState：
    // 直接读只会拿到启动那一刻的旧值。而 key 也必须是 Unit —— 把 aMs/bMs 当 key 会让
    // 拖动中每帧都取消并重启手势协程，滑标完全拖不动。
    val startNow by rememberUpdatedState(cueStartMs)
    val endNow by rememberUpdatedState(cueEndMs)
    val aNow by rememberUpdatedState(aMs)
    val bNow by rememberUpdatedState(bMs)
    val onRangeChangeNow by rememberUpdatedState(onRangeChange)
    val onDragStateChangeNow by rememberUpdatedState(onDragStateChange)
    val onDragStartNow by rememberUpdatedState(onDragStart)
    val onPreviewSeekNow by rememberUpdatedState(onPreviewSeek)
    val onDragEndNow by rememberUpdatedState(onDragEnd)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "A ${formatAbTime(aMs)}", color = Color(0xFFFFC83D), fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            ShadowPill(
                text = stringResource(
                    if (multiMode) R.string.str_shadow_mode_multi else R.string.str_shadow_mode_single
                ),
                active = multiMode,
                onClick = onToggleMode
            )
            Spacer(Modifier.width(6.dp))
            ShadowPill(
                text = stringResource(R.string.str_shadow_ab_reset),
                // 已经是整个复读范围就没什么可还原的
                enabled = aMs > cueStartMs || bMs < cueEndMs,
                onClick = onResetRange
            )
            Spacer(Modifier.weight(1f))
            Text(text = "B ${formatAbTime(bMs)}", color = Color(0xFFFFC83D), fontSize = 11.sp)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(AB_BAR_HEIGHT)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val side = AB_SIDE_PAD.toPx()
                        val usable = (size.width - side * 2f).coerceAtLeast(1f)

                        fun msToX(ms: Long): Float {
                            val span = (endNow - startNow).coerceAtLeast(1L).toFloat()
                            return side + ((ms - startNow).toFloat() / span).coerceIn(0f, 1f) * usable
                        }

                        fun xToMs(x: Float): Long {
                            val span = (endNow - startNow).coerceAtLeast(1L)
                            val t = ((x - side) / usable).coerceIn(0f, 1f)
                            return startNow + (t * span).toLong()
                        }

                        // 只有明确横向拖动才改 A/B：轻点或纵向滚动不碰区间。
                        // 否则误触一次就会把复读区间缩成 200ms，之后点字幕都会被循环拉回，
                        // 看起来像「点击不跳转、不播放」，只能退出重进恢复。
                        var dragStarted = false
                        var dragA = false
                        var lastSeekMs: Long? = null
                        var finalA = aNow
                        var finalB = bNow
                        var totalX = 0f
                        var totalY = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!dragStarted) {
                                totalX += change.positionChange().x
                                totalY += change.positionChange().y
                                val slop = viewConfiguration.touchSlop
                                if (abs(totalX) <= slop || abs(totalX) <= abs(totalY)) {
                                    if (!change.pressed) return@awaitEachGesture
                                    continue
                                }
                                dragStarted = true
                                down.consume()
                                change.consume()
                                // 离哪个滑标近就拖哪个：按住轨道任意处都能微调最近的滑标
                                dragA = abs(change.position.x - msToX(aNow)) <=
                                    abs(change.position.x - msToX(bNow))
                                onDragStateChangeNow(true)
                                onDragStartNow()
                            } else {
                                change.consume()
                            }
                            // 抬起事件也带位置：先应用再退出，避免丢掉最后一次移动
                            val ms = xToMs(change.position.x)
                            if (dragA) {
                                // A 不能越过 B，至少留 AB_MIN_GAP_MS
                                finalA = ms.coerceIn(
                                    startNow,
                                    (finalB - AB_MIN_GAP_MS).coerceAtLeast(startNow)
                                )
                            } else {
                                finalB = ms.coerceIn(
                                    (finalA + AB_MIN_GAP_MS).coerceAtMost(endNow),
                                    endNow
                                )
                            }
                            onRangeChangeNow(finalA, finalB)
                            // 拖动即试听：按毫秒差节流，避免每帧都往 ExoPlayer 灌 seek
                            val seekMs = if (dragA) finalA else finalB
                            val lastSeek = lastSeekMs
                            if (lastSeek == null || abs(seekMs - lastSeek) >= AB_SEEK_MIN_STEP_MS) {
                                lastSeekMs = seekMs
                                onPreviewSeekNow(seekMs)
                            }
                            if (!change.pressed) break
                        }
                        if (dragStarted) {
                            onDragStateChangeNow(false)
                            onDragEndNow(finalA)
                        }
                    }
                }
        ) {
            val side = AB_SIDE_PAD.toPx()
            val usable = (size.width - side * 2f).coerceAtLeast(1f)
            val span = (endNow - startNow).coerceAtLeast(1L).toFloat()
            fun msToX(ms: Long): Float =
                side + ((ms - startNow).toFloat() / span).coerceIn(0f, 1f) * usable

            val tickTop = 13.dp.toPx()
            val tickBottom = 22.dp.toPx()
            val trackY = 32.dp.toPx()

            // 均分 5 条刻度：首尾两条就是句首/句尾时间戳
            for (i in 0..4) {
                val x = side + usable * i / 4f
                val tickMs = startNow + (endNow - startNow) * i / 4
                drawLine(
                    color = Color.White.copy(alpha = 0.2f),
                    start = Offset(x, tickTop),
                    end = Offset(x, tickBottom),
                    strokeWidth = 1.dp.toPx()
                )
                val layout = measurer.measure(formatAbTime(tickMs), style = tickStyle)
                // 首尾标签贴边对齐、中间居中，避免超出轨道被裁
                val labelX = when (i) {
                    0 -> x
                    4 -> x - layout.size.width
                    else -> x - layout.size.width / 2f
                }
                drawText(textLayoutResult = layout, topLeft = Offset(labelX, 0f))
            }

            val ax = msToX(aMs)
            val bx = msToX(bMs)

            // 轨道底线（整句）与 A-B 高亮段
            drawLine(
                color = Color.White.copy(alpha = 0.25f),
                start = Offset(side, trackY),
                end = Offset(side + usable, trackY),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = Color(0xFFFFC83D),
                start = Offset(ax, trackY),
                end = Offset(bx, trackY),
                strokeWidth = 3.dp.toPx()
            )

            // 当前播放位置指针：落在本句内才画
            if (positionMs in startNow..endNow) {
                val px = msToX(positionMs)
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = Offset(px, trackY - 12.dp.toPx()),
                    end = Offset(px, trackY + 8.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
            }

            // A/B 滑标：琥珀圆点 + 深色内圈（呼应主按钮的琥珀底深色图标）
            val r = 6.dp.toPx()
            listOf(ax, bx).forEach { cx ->
                drawCircle(color = Color(0xFFFFC83D), radius = r, center = Offset(cx, trackY))
                drawCircle(
                    color = Color(0xFF151515),
                    radius = r * 0.42f,
                    center = Offset(cx, trackY)
                )
            }
        }
    }
}


