package com.bilibili.pure.util

import com.bilibili.pure.data.model.SubtitleCue

object SubtitleParser {

    // 句末标点：中文句号/问号/感叹号/省略号、英文 . ! ? …
    private val SENTENCE_END = setOf('。', '！', '？', '…', '!', '?', '.')

    // 出现在句末标点之后的右引号/右括号，判断“是否句子已结束”时先跳过它们
    private val TRAILING_CLOSERS = setOf('”', '’', '』', '」', '）', '】', '》', '〉', '>', '"', '\'')

    /** 一条字幕及其对应的原始 cue 下标区间（含两端），供逐句重识别回写定位。 */
    data class IndexedCue(val cue: SubtitleCue, val rawRange: IntRange)

    /**
     * 逐条返回字幕，供影子跟读面板与字幕时间轴按原字幕条显示。
     *
     * 这里**不**把相邻字幕拼成一句：标点只是文本内容，删掉某个标点并不代表用户想把
     * 这一句和下一句并起来。要不要合并由用户在编辑对话框里点「合并」显式决定。
     * 被拆成多屏的长句因此会分成几行，需要时同样用「合并」逐条并回去。
     *
     * 只做两件事：把单条字幕自带的多行换行压成一句；丢掉内容为空白的条（无处跟读）。
     */
    fun indexedCues(cues: List<SubtitleCue>): List<IndexedCue> =
        cues.mapIndexedNotNull { index, cue ->
            val text = flattenCueNewlines(cue.content)
            if (text.isBlank()) null else IndexedCue(cue.copy(content = text), index..index)
        }

    /** 去掉单条字幕文本内部的换行：按行拆开再按与跨句拼接相同的规则连起来。 */
    private fun flattenCueNewlines(text: String): String {
        val lines = text.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        var sb: String? = null
        for (line in lines) {
            sb = sb?.let { joinCueText(it, line) } ?: line
        }
        return sb ?: ""
    }

    /** 判断文本是否以“句末标点”结束；先剥离末尾空白与右引号/右括号。 */
    fun isSentenceEnd(text: String): Boolean {
        var i = text.length - 1
        while (i >= 0) {
            val ch = text[i]
            if (ch.isWhitespace() || ch in TRAILING_CLOSERS) {
                i--
            } else {
                break
            }
        }
        if (i < 0) return false
        return text[i] in SENTENCE_END
    }

    /** 英文识别结果多为小写，句首首字母补大写（中文等非拉丁字符不受影响）。 */
    fun capitalizeSentence(text: String): String {
        val first = text.firstOrNull() ?: return text
        return if (first in 'a'..'z') first.uppercaseChar() + text.substring(1) else text
    }

    /** 把识别出的词/片段按字幕拼接规则连成一句（中日韩之间不补空格，拉丁词间补空格）。 */
    fun joinRecognizedWords(pieces: List<String>): String {
        var result: String? = null
        for (piece in pieces) {
            val text = piece.trim()
            if (text.isEmpty()) continue
            result = result?.let { joinCueText(it, text) } ?: text
        }
        return result ?: ""
    }

    /**
     * 拼接两段字幕文本：中日韩之间不留空格，拉丁词间补一个空格。
     * 合并相邻句（跟读分句、手动合并）都走这一套规则，保证拼出来的文本一致。
     */
    fun joinCueText(a: String, b: String): String {
        val left = a.trimEnd()
        val right = b.trimStart()
        if (left.isEmpty()) return right
        if (right.isEmpty()) return left
        val needSpace = !isCjk(left.last()) && !isCjk(right.first()) &&
            !left.last().isWhitespace() && !right.first().isWhitespace()
        return if (needSpace) "$left $right" else left + right
    }

    /** 无空格书写（中文/日文）：拼接断点处不需补空格。韩文虽属 CJK 但像西语一样用空格分词，不在此列。 */
    private fun isCjk(ch: Char): Boolean {
        val cp = ch.code
        return cp in 0x3400..0x4DBF ||  // CJK Ext.A
            cp in 0x4E00..0x9FFF ||     // CJK 统一表意文字（中文/日文汉字）
            cp in 0x3040..0x30FF ||     // 假名（日文）
            cp in 0x3000..0x303F        // CJK 标点
    }

    fun findCurrentCue(cues: List<SubtitleCue>, positionMs: Long): SubtitleCue? {
        if (cues.isEmpty()) return null
        val positionSec = positionMs / 1000.0

        var low = 0
        var high = cues.size - 1

        while (low <= high) {
            val mid = (low + high) / 2
            val cue = cues[mid]

            when {
                positionSec < cue.from -> high = mid - 1
                positionSec > cue.to -> low = mid + 1
                else -> return cue
            }
        }

        return null
    }

    fun findCurrentCues(cues: List<SubtitleCue>, positionMs: Long): List<SubtitleCue> {
        if (cues.isEmpty()) return emptyList()
        val positionSec = positionMs / 1000.0
        return cues.filter { cue ->
            positionSec >= cue.from && positionSec <= cue.to
        }
    }
}
