package com.bilibili.pure.ui.player

/**
 * 跟读字幕的“可读单元”切分。
 *
 * 拉丁/数字按空格成词（支持 don’t / I'm 缩写整体成词）；
 * 中日韩无空格文字则**逐字切分**（每个汉字/假名/谚文作为一个可读单元），
 * 这样回想淡化对中文、日文同样可用，而不是把整句当一个大词。
 */
data class SubtitleToken(val text: String, val isWord: Boolean)

/** 中日韩“可成词”的字符范围（汉字、扩展汉字、兼容汉字、假名、片假名扩展、谚文音节、半角片假名）。 */
private fun isCjkWordChar(cp: Int): Boolean =
    cp in 0x3400..0x4DBF ||   // CJK 扩展 A
    cp in 0x4E00..0x9FFF ||   // CJK 统一表意（简繁汉字）
    cp in 0xF900..0xFAFF ||   // CJK 兼容汉字
    cp in 0x3040..0x309F ||   // 平假名
    cp in 0x30A0..0x30FF ||   // 片假名
    cp in 0x31F0..0x31FF ||   // 片假名注音扩展
    cp in 0xFF66..0xFF9F ||   // 半角片假名
    cp in 0xAC00..0xD7AF      // 谚文音节

/**
 * 把一段字幕切成连续的分段，返回的片段按顺序可直接拼接还原原文。
 * [SubtitleToken.isWord] 为 true 表示该段是可读/可高亮/可长按查词的单元。
 */
fun segmentSubtitle(text: String): List<SubtitleToken> {
    if (text.isEmpty()) return emptyList()

    val result = mutableListOf<SubtitleToken>()
    val sep = StringBuilder()
    val word = StringBuilder()

    fun flushSep() {
        if (sep.isNotEmpty()) {
            result.add(SubtitleToken(sep.toString(), false))
            sep.clear()
        }
    }

    fun flushWord() {
        if (word.isNotEmpty()) {
            result.add(SubtitleToken(word.toString(), true))
            word.clear()
        }
    }

    text.forEach { ch ->
        val cp = ch.code
        when {
            isCjkWordChar(cp) -> {
                flushSep()
                flushWord()
                result.add(SubtitleToken(ch.toString(), true))
            }
            Character.isLetterOrDigit(ch) -> {
                flushSep()
                word.append(ch)
            }
            (ch == '\'' || ch == '’') && word.isNotEmpty() -> {
                // 缩写/apostrophe：仅当处于单词内部时并入单词
                word.append(ch)
            }
            else -> {
                flushWord()
                sep.append(ch)
            }
        }
    }
    flushWord()
    flushSep()
    return result
}

/**
 * 回想模式：返回“已读完并应淡化”的前导单元个数（词长加权，整词读完才算）。
 */
fun recallFadedCount(content: String, progress: Float): Int {
    val words = segmentSubtitle(content).filter { it.isWord }
    if (words.isEmpty()) return 0
    val totalWeight = words.sumOf { it.text.length }
    if (totalWeight <= 0) return 0
    val consumed = progress.coerceIn(0f, 1f) * totalWeight
    var cum = 0
    var count = 0
    for (w in words) {
        cum += w.text.length
        if (cum <= consumed) count++ else break
    }
    return count
}
