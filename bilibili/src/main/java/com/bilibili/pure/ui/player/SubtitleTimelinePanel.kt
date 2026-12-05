package com.bilibili.pure.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilibili.pure.R
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.model.SubtitleCue
import com.bilibili.pure.util.SubtitleParser

/**
 * 字幕时间轴：全屏覆盖在播放器上，逐句校准起止时间。
 *
 * - 句子列表与跟读面板一致（一条字幕一行），点击或右划某句即定位到该句；
 * - 选中句可在下方微调起点/终点，**每点一次调整立刻回放 1 秒**：
 *   调起点播「起点起 1 秒」，调终点播「终点前 1 秒」；
 * - 调整只作用于本句（相邻句只被推开、不会把本次调整夹回去）；
 * - 「整段平移」开关：打开后挤到相邻句时，那一侧的所有句子整体平移（时长不变、
 *   句间空隙保留）——终点挤到下一句则后面的后移、起点提前到上一句则前面的前移；
 *   而不是把相邻句压短；
 * - 改动先存在内存里，点「保存」才写回本地字幕轨，「还原」放弃改动。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitleTimelinePanel(
    subtitleCues: List<SubtitleCue>,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onPreview: (fromMs: Long, toMs: Long) -> Unit,
    onSave: (List<SubtitleCue>) -> Unit,
    onClose: () -> Unit,
    /** 右划某句：打开与跟读面板相同的逐句编辑对话框；为 null 时右划不响应。 */
    onReRecognize: ((cue: SubtitleCue, rawRange: IntRange) -> Unit)? = null
) {
    // 工作副本：所有调整先落在这里，保存时才写回
    val working = remember(subtitleCues) { mutableStateListOf<SubtitleCue>().also { it.addAll(subtitleCues) } }
    val dirty = remember(subtitleCues) { mutableStateOf(false) }
    // 每次调整自增：working 是 SnapshotStateList，内部变化不会改变 size，需要版本号驱动重算
    var revision by remember(subtitleCues) { mutableStateOf(0) }
    val merged = remember(revision, subtitleCues) {
        SubtitleParser.indexedCues(working.toList())
    }

    var selected by remember(subtitleCues) { mutableStateOf(-1) }
    val listState = rememberLazyListState()
    // 「消除空隙」：先弹框选秒数，默认 2 秒
    var showGapDialog by remember(subtitleCues) { mutableStateOf(false) }
    var gapSec by remember(subtitleCues) {
        mutableStateOf(SubtitleTimeEditor.DEFAULT_MAX_GAP_SEC)
    }
    // 「整段平移」：终点挤到下一句时，后面整体后移而不是压短下一句（跨会话记住）
    var shiftAll by remember { mutableStateOf(AppSettings.timelineShiftAll) }

    // 进入页面：默认选中当前播放位置所在的那一句
    LaunchedEffect(subtitleCues) {
        if (merged.isEmpty()) return@LaunchedEffect
        selected = merged.indexOfLast { it.cue.from * 1000 <= positionMs }
            .let { if (it >= 0) it else 0 }
    }

    LaunchedEffect(selected, merged.size) {
        if (selected >= 0 && merged.isNotEmpty()) {
            listState.animateScrollToItem((selected - 1).coerceAtLeast(0))
        }
    }

    val current = merged.getOrNull(selected)

    /**
     * 把这条字幕的起点（[isStart]）或终点挪 [deltaMs]（正=往后），
     * 走 [SubtitleTimeEditor.adjust] 那套规则（含「整段平移」开关）。
     */
    fun adjustEdge(range: IntRange, isStart: Boolean, deltaMs: Long) {
        val cur = working.getOrNull(if (isStart) range.first else range.last) ?: return
        val baseMs = ((if (isStart) cur.from else cur.to) * 1000).toLong()
        val target = baseMs + deltaMs
        val newList = SubtitleTimeEditor.adjust(
            working.toList(), range,
            if (isStart) target else null,
            if (isStart) null else target,
            shiftAll
        )
        working.clear()
        working.addAll(newList)
        revision++
        dirty.value = true
    }

    /** 传入 ±毫秒，end=false 调起点、true 调终点；调完立刻回放 1 秒。 */
    fun nudge(end: Boolean, deltaMs: Long) {
        val row = current ?: return
        adjustEdge(row.rawRange, isStart = !end, deltaMs = deltaMs)
        // 回放：起点播 [起点, 起点+1s]；终点播 [终点-1s, 终点]
        val idx = if (end) row.rawRange.last else row.rawRange.first
        val cue = working.getOrNull(idx) ?: return
        if (end) {
            val newTo = cue.to * 1000
            onPreview((newTo - 1000).toLong().coerceAtLeast(0L), newTo.toLong())
        } else {
            val newFrom = cue.from * 1000
            onPreview(newFrom.toLong(), (newFrom + 1000).toLong())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF20B0B0B))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.str_timeline_title), color = Color.White, fontSize = 15.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(
                        if (dirty.value) R.string.str_timeline_unsaved else R.string.str_timeline_synced
                    ),
                    color = if (dirty.value) Color(0xFFFFC83D) else Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp
                )
                Spacer(Modifier.width(12.dp))
                TimelineChip(stringResource(R.string.str_timeline_close)) { onClose() }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                itemsIndexed(merged, key = { _, row -> row.rawRange.first }) { index, row ->
                    val active = index == selected
                    val isCurrent = row.cue.from * 1000 <= positionMs && positionMs <= row.cue.to * 1000
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when {
                                    active -> Color(0x33FFC83D)
                                    isCurrent -> Color.White.copy(alpha = 0.08f)
                                    else -> Color.Transparent
                                }
                            )
                            .clickable {
                                selected = index
                                onSeek((row.cue.from * 1000).toLong())
                                // 点句子直接放这一句的视频音频（起点→终点），
                                // 用来判断时间戳准不准——听 TTS 没有意义
                                onPreview(
                                    (row.cue.from * 1000).toLong(),
                                    (row.cue.to * 1000).toLong()
                                )
                            }
                            // 右划某句 = 打开跟读面板那套逐句编辑对话框（手势也一致）。
                            // key 里带 row：手势协程长驻，改过时间后 row 是新对象而下标没变，
                            // 不带就会拿着改之前的那条去开编辑器。
                            .pointerInput(index, row) {
                                var dx = 0f
                                detectHorizontalDragGestures(
                                    onDragEnd = { dx = 0f },
                                    onHorizontalDrag = { change, drag ->
                                        change.consume()
                                        dx += drag
                                        if (dx > 60f) {
                                            dx = 0f
                                            onReRecognize?.invoke(row.cue, row.rawRange)
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = row.cue.content,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "${formatSec(row.cue.from)} → ${formatSec(row.cue.to)}" +
                                    "  (${formatSec(row.cue.to - row.cue.from)})",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // 底部：选中句的起止微调
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141414))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (current == null) {
                    Text(stringResource(R.string.str_timeline_pick_sentence), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                } else {
                    Text(
                        text = stringResource(
                            R.string.str_timeline_duration_fmt,
                            formatSec(current.cue.to - current.cue.from)
                        ),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    TimeRow(stringResource(R.string.str_timeline_start), current.cue.from, { delta -> nudge(end = false, deltaMs = delta) })
                    Spacer(Modifier.height(4.dp))
                    TimeRow(stringResource(R.string.str_timeline_end), current.cue.to, { delta -> nudge(end = true, deltaMs = delta) })
                    Spacer(Modifier.height(8.dp))
                    // 按钮用 FlowRow：小屏放不下时自动换行，不会挤成一团
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TimelineChip(stringResource(R.string.str_timeline_save), enabled = dirty.value) {
                            onSave(working.toList())
                            dirty.value = false
                        }
                        TimelineChip(stringResource(R.string.str_timeline_revert), enabled = dirty.value) {
                            working.clear()
                            working.addAll(subtitleCues)
                            revision++
                            dirty.value = false
                        }
                        // 先弹框选秒数（默认 2 秒），确认后才按该阈值抹平空隙
                        TimelineChip(stringResource(R.string.str_timeline_close_gaps)) {
                            showGapDialog = true
                        }
                        // 终点挤到下一句时的处理方式：开=后面整段后移，关=把下一句压短
                        TimelineChip(
                            label = stringResource(R.string.str_timeline_shift_all),
                            active = shiftAll,
                            onClick = {
                                shiftAll = !shiftAll
                                AppSettings.timelineShiftAll = shiftAll
                            }
                        )
                        TimelineChip(stringResource(R.string.str_timeline_close)) { onClose() }
                    }
                }
            }
        }
    }

    if (showGapDialog) {
        CloseGapsDialog(
            selectedSec = gapSec,
            onSelect = { gapSec = it },
            onConfirm = {
                showGapDialog = false
                // 必须先算再清空：clear() 之后再 toList() 会得到空列表（会把整份字幕清掉）
                val closed = SubtitleTimeEditor.closeSmallGaps(working.toList(), gapSec)
                working.clear()
                working.addAll(closed)
                revision++
                dirty.value = true
            },
            onDismiss = { showGapDialog = false }
        )
    }
}

/** 「消除空隙」可选的阈值（秒）。 */
private val GAP_OPTIONS = listOf(1.0, 2.0, 3.0, 5.0)

/** 消除空隙的秒数选项：默认 2 秒，选定后点「确定」才动手。 */
@Composable
private fun CloseGapsDialog(
    selectedSec: Double,
    onSelect: (Double) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.str_timeline_close_gaps)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.str_timeline_close_gaps_hint),
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GAP_OPTIONS.forEach { sec ->
                        TimelineChip(
                            label = "${sec.toInt()}s",
                            active = sec == selectedSec,
                            onClick = { onSelect(sec) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.str_subui_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.str_subui_cancel))
            }
        }
    )
}

@Composable
private fun TimeRow(label: String, sec: Double, onNudge: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.width(34.dp))
        TimelineChip("−0.5") { onNudge(-500) }
        Spacer(Modifier.width(4.dp))
        TimelineChip("−0.1") { onNudge(-100) }
        Spacer(Modifier.width(6.dp))
        Text(
            text = formatSec(sec),
            color = Color.White,
            fontSize = 13.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(70.dp)
        )
        Spacer(Modifier.width(6.dp))
        TimelineChip("+0.1") { onNudge(100) }
        Spacer(Modifier.width(4.dp))
        TimelineChip("+0.5") { onNudge(500) }
    }
}

@Composable
private fun TimelineChip(
    label: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Text(
        text = label,
        fontSize = 12.sp,
        color = when {
            !enabled -> Color.White.copy(alpha = 0.3f)
            active -> Color(0xFF151515)
            else -> Color(0xFFFFC83D)
        },
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (active) Color(0xFFFFC83D) else Color.White.copy(alpha = 0.12f)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

/** 12.340s */
private fun formatSec(sec: Double): String =
    String.format(java.util.Locale.US, "%.3fs", sec)
