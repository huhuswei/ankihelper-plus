package com.bilibili.pure.data.asr

import com.bilibili.pure.data.model.SubtitleCue
import com.bilibili.pure.data.asr.engine.AsrWord
import com.bilibili.pure.util.SubtitleParser

/**
 * 把识别出的词时间戳切成字幕条：
 * 按停顿、单条最长时长、单条字数上限切分；文本拼接规则与字幕渲染一致
 * （中日韩之间不补空格，拉丁词间补空格）。
 */
object SubtitleCueBuilder {

    data class Options(
        /**
         * 词间停顿超过该秒数则断句（兜底用：正常断句以句末标点为准，
         * 这里只处理长时间静默/没有标点的情形）。单位秒。
         */
        val maxGapSec: Double = 1.2,
        /** 单条字幕最长时长（秒）。 */
        val maxDurationSec: Double = 8.0,
        /** 中文单条字数上限。 */
        val maxCjkChars: Int = 24,
        /** 英文单条字符上限。 */
        val maxLatinChars: Int = 90
    )

    fun build(words: List<AsrWord>, lang: String, options: Options = Options()): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        var current = ArrayList<AsrWord>()
        var currentChars = 0
        // SenseVoice 多语言模型以中日韩为主，按 CJK 字数上限断条
        val limit = if (lang == "zh" || lang == "zh_en_ja_ko_yue") {
            options.maxCjkChars
        } else {
            options.maxLatinChars
        }

        fun flush() {
            if (current.isEmpty()) return
            val text = SubtitleParser.joinRecognizedWords(current.map { it.word })
            if (text.isNotEmpty()) {
                val from = current.first().startSec
                val to = maxOf(current.last().endSec, from + 0.3)
                cues.add(
                    SubtitleCue(
                        from = from,
                        to = to,
                        content = SubtitleParser.capitalizeSentence(text)
                    )
                )
            }
            current = ArrayList()
            currentChars = 0
        }

        for (word in words) {
            if (current.isNotEmpty()) {
                val gap = word.startSec - current.last().endSec
                val duration = word.endSec - current.first().startSec
                val nextChars = currentChars + word.word.length
                if (// 上一片段以句末标点结束（标点模型或引擎已断句）：直接成条
                    SubtitleParser.isSentenceEnd(current.last().word) ||
                    gap >= options.maxGapSec ||
                    duration > options.maxDurationSec ||
                    nextChars > limit
                ) {
                    flush()
                }
            }
            current.add(word)
            currentChars += word.word.length
        }
        flush()

        // 相邻条重叠（词边界偶有交叠）：把前一条结束钳到后一条开始
        for (i in 0 until cues.size - 1) {
            if (cues[i].to > cues[i + 1].from) {
                cues[i] = cues[i].copy(to = maxOf(cues[i].from + 0.1, cues[i + 1].from))
            }
        }
        return cues
    }
}
