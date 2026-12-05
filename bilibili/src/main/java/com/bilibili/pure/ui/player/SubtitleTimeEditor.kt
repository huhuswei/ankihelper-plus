package com.bilibili.pure.ui.player

import com.bilibili.pure.data.model.SubtitleCue

/**
 * 字幕时间微调：改某一「句」的起点/终点。
 *
 * 一条展示句可能对应原始字幕里连续的多条 cue（跟读合并句），因此起点改的是
 * 首条 cue 的 from、终点改的是末条 cue 的 to，句子的时长随之变化。
 *
 * 与相邻句的关系：只「推」不「夹」——
 * - 起点早于上一句结尾：把上一句结尾提前（最多压到 0 长度），**不会**反过来限制本次起点；
 * - 终点晚于下一句开头：把下一句开头推后（最多压到 0 长度），**不会**反过来限制本次终点。
 * （之前会回夹，导致"调了没变化"，这里不再回夹。）
 *
 * 只在句子自身内部保证最小长度，避免出现负时长。
 */
object SubtitleTimeEditor {

    /** 句子内部最小长度（毫秒）。 */
    private const val MIN_LEN_MS = 50L

    /**
     * 返回调整后的新列表。[newFromMs] / [newToMs] 为 null 表示该端不变。
     * [range] 是这条展示句在 [cues] 中对应的原始 cue 下标区间。
     * [shiftAll] 为 true 时，挤到相邻句就把那一侧的所有句子整体平移（各自时长不变、
     * 句间空隙原样保留）：终点挤到下一句 → 后面的后移，起点提前挤到上一句 → 前面的前移；
     * 起点方向若移完会出现负时间（已经顶到 0）则退回压缩上一句。
     * 为 false（默认）时只推相邻句的一端，也就是把那一句压短。
     */
    fun adjust(
        cues: List<SubtitleCue>,
        range: IntRange,
        newFromMs: Long?,
        newToMs: Long?,
        shiftAll: Boolean = false
    ): List<SubtitleCue> {
        if (range.isEmpty() || range.first !in cues.indices || range.last !in cues.indices) return cues
        val out = cues.toMutableList()
        val first = range.first
        val last = range.last

        var from = out[first].from
        var to = out[last].to

        if (newFromMs != null) from = (newFromMs / 1000.0).coerceAtLeast(0.0)
        if (newToMs != null) to = (newToMs / 1000.0).coerceAtLeast(0.0)

        // 句子自身保证最小长度（只约束自己的另一端，不牵动相邻句）
        if (to - from < MIN_LEN_MS / 1000.0) {
            if (newFromMs != null && newToMs == null) {
                from = (to - MIN_LEN_MS / 1000.0).coerceAtLeast(0.0)
            } else {
                to = from + MIN_LEN_MS / 1000.0
            }
        }

        // first == last 时第二条会保留刚写入的新起点
        out[first] = out[first].copy(from = from)
        out[last] = out[last].copy(to = to)

        // 起点提前到上一句结尾之前：把上一句结尾提前（最多压到 0 长度，不回夹）
        if (first > 0) {
            val prev = out[first - 1]
            if (from < prev.to) {
                val delta = prev.to - from
                if (shiftAll && out[0].from >= delta) {
                    // 整段平移：前面的句子（含上一句）整体前移，各自时长不变。
                    // 前提是移完不会出现负时间，顶到 0 就只能退回压缩上一句。
                    for (i in 0 until first) {
                        out[i] = out[i].copy(from = out[i].from - delta, to = out[i].to - delta)
                    }
                } else {
                    out[first - 1] = prev.copy(to = from.coerceAtLeast(prev.from))
                }
            }
        }
        // 终点晚于下一句开头：把下一句开头推后（最多压到 0 长度，不回夹）
        if (last < out.lastIndex) {
            val next = out[last + 1]
            if (to > next.from) {
                if (shiftAll) {
                    // 整段平移：后面的句子（含下一句）整体后移被占掉的那一段，
                    // 各自时长不变，句与句之间的空隙也原样保留
                    val delta = to - next.from
                    for (i in last + 1 until out.size) {
                        out[i] = out[i].copy(from = out[i].from + delta, to = out[i].to + delta)
                    }
                } else {
                    out[last + 1] = next.copy(from = to.coerceAtMost(next.to))
                }
            }
        }
        return out
    }

    /**
     * 消除相邻字幕之间的小空隙：空隙小于 [maxGapSec] 时，
     * 把这段空隙**平均分给前后两句**（前句终点后移一半、后句起点前移一半），使两句首尾相接。
     * 大于等于 [maxGapSec] 的停顿视为真实静默，保持原样。
     */
    fun closeSmallGaps(cues: List<SubtitleCue>, maxGapSec: Double = DEFAULT_MAX_GAP_SEC): List<SubtitleCue> {
        if (cues.size < 2) return cues
        val out = cues.toMutableList()
        for (i in 0 until out.size - 1) {
            val a = out[i]
            val b = out[i + 1]
            val gap = b.from - a.to
            if (gap > 0 && gap < maxGapSec) {
                val mid = a.to + gap / 2.0
                out[i] = a.copy(to = mid)
                out[i + 1] = b.copy(from = mid)
            }
        }
        return out
    }

    /** 参与「消隙」的最大空隙（秒）。 */
    const val DEFAULT_MAX_GAP_SEC = 2.0
}
