package com.mmjang.ankihelper.data.ai.asr.sherpa

import android.content.Context
import com.bilibili.pure.data.asr.engine.AsrWord
import com.bilibili.pure.util.SubtitleParser

/**
 * 识别结果的标点与断句（流式与离线会话共用）：
 * 用标点模型给整段文本补标点，再按句末标点切成句子级片段，
 * 每个片段仍带首/末词的时间戳，直接用于生成字幕条。
 */
internal object SherpaSentenceizer {

    /** 一帧时长（zipformer 40ms），用于给词的结束时间兜底。 */
    const val FRAME_SEC = 0.04

    /** 英文疑问句常见开头（用于补问号）。 */
    private val QUESTION_STARTERS = setOf(
        "what", "why", "how", "who", "whom", "whose", "where", "when", "which",
        "do", "does", "did", "is", "are", "was", "were", "am",
        "can", "could", "will", "would", "shall", "should", "may", "might", "must",
        "have", "has", "had"
    )

    /**
     * @param punctuate true 时调用标点模型补标点；模型自带标点时（见
     *   [SherpaModelManager.Model.hasPunctuation]）传 false，只按自带的标点断句，
     *   免得再过一遍中英标点模型、加出重复标点。
     */
    fun sentenceize(
        context: Context,
        words: List<AsrWord>,
        punctuate: Boolean = true
    ): List<AsrWord> {
        if (words.isEmpty()) return words
        val joined = SubtitleParser.joinRecognizedWords(words.map { it.word })
        if (joined.isBlank()) return words
        val text = if (punctuate) {
            SherpaPunctuation.addPunctuation(context, joined) ?: return words
        } else {
            joined
        }
        return splitSentences(words, text) ?: words
    }

    /**
     * 把带标点的整段文本按句末标点切分，并映射回词的时间范围。
     *
     * 映射采用「容错下标对齐」：只按非标点、非空白字符的顺序一一对应。
     * 标点模型可能把 `'` 换成 `’`、增删空格/引号，严格比较会整段判为失败，
     * 结果就是整段丢掉标点（实测约 30% 的句子因此没有标点）。
     *
     * [maxSegmentSec]/[maxSegmentChars]/[pauseSec] 用于把没有句末标点的长段
     * 按词时间戳继续切开（SenseVoice 连续语音常整段不出句号）；
     * [clauseMinChars]/[clauseMinSec] 控制逗号/分号处是否断句；
     * [leadPadSec] 给每句开头留一点提前量（CTC 峰值落在字中间，首字容易晚出）。
     * 默认值保持旧行为：只按句末标点切。
     */
    fun splitSentences(
        words: List<AsrWord>,
        punctuated: String,
        maxSegmentSec: Double = Double.MAX_VALUE,
        maxSegmentChars: Int = Int.MAX_VALUE,
        pauseSec: Double = Double.MAX_VALUE,
        clauseMinChars: Int = Int.MAX_VALUE,
        clauseMinSec: Double = Double.MAX_VALUE,
        leadPadSec: Double = 0.0
    ): List<AsrWord>? {
        if (words.isEmpty()) return null

        // 每个词的非标点字符数（与下方 charIndex 的口径一致；词内可能带撇号等符号）
        val wordLengths = IntArray(words.size) {
            words[it].word.count { c -> !c.isWhitespace() && !isPunct(c) }
        }
        val cumulative = IntArray(words.size)
        var acc = 0
        for (i in words.indices) {
            acc += wordLengths[i]
            cumulative[i] = acc
        }

        fun wordIndexForChar(charIndex: Int): Int {
            if (charIndex < 0) return 0
            for (i in cumulative.indices) if (charIndex < cumulative[i]) return i
            return words.lastIndex
        }

        val result = ArrayList<AsrWord>()
        val sentence = StringBuilder()
        var charIndex = 0          // 已消费的非标点字符数
        var startWord = 0
        var startChar = 0

        fun flush(endWordExclusive: Int) {
            val end = endWordExclusive.coerceIn(startWord, words.size)
            val text = sentence.toString().trim()
            // 只有标点没有文字的分片（例如句首就是标点）直接丢弃
            if (text.any { it.isLetterOrDigit() } && end > startWord) {
                val startSec = (words[startWord].startSec - leadPadSec).coerceAtLeast(0.0)
                result.add(
                    AsrWord(
                        word = finishSentence(text),
                        startSec = startSec,
                        endSec = words[end - 1].endSec.coerceAtLeast(startSec + 0.2),
                        conf = 0.0
                    )
                )
            }
            sentence.setLength(0)
            startWord = end
            startChar = charIndex
        }

        /** 从 startWord 到 [lastWord] 的当前分片时长。 */
        fun segmentSec(lastWord: Int): Double {
            if (lastWord < startWord || lastWord !in words.indices) return 0.0
            return words[lastWord].endSec - words[startWord].startSec
        }

        /** 在词 [w] 开始前判断是否需要切：超时长、超字数，或遇到明显停顿。 */
        fun shouldSplitBeforeWord(w: Int): Boolean {
            if (w <= startWord || w !in words.indices) return false
            val chars = charIndex - startChar
            val gap = words[w].startSec - words[w - 1].endSec
            return segmentSec(w - 1) >= maxSegmentSec ||
                chars >= maxSegmentChars ||
                gap >= pauseSec
        }

        for (ch in punctuated) {
            if (ch.isWhitespace()) {
                if (sentence.isNotEmpty()) sentence.append(' ')
                continue
            }
            if (!isPunct(ch)) {
                val w = wordIndexForChar(charIndex)
                val wordStartChar = if (w == 0) 0 else cumulative[w - 1]
                if (charIndex == wordStartChar && shouldSplitBeforeWord(w)) {
                    flush(w)
                }
                charIndex++
            }
            sentence.append(ch)
            if (isPunct(ch)) {
                when {
                    isSentenceEnd(ch) ->
                        flush(wordIndexForChar(charIndex - 1) + 1)
                    // 逗号/分号：分片已经够长才断，避免切出两三个字的碎句
                    isClauseEnd(ch) && charIndex > startChar &&
                        (charIndex - startChar >= clauseMinChars ||
                            segmentSec(wordIndexForChar(charIndex - 1)) >= clauseMinSec) ->
                        flush(wordIndexForChar(charIndex - 1) + 1)
                }
            }
        }
        flush(words.size)
        return if (result.isEmpty()) null else result
    }

    /** 句子收尾：补句末标点、纯英文转英文标点、疑问句用问号。 */
    private fun finishSentence(raw: String): String {
        val text = localizeLatinPunctuation(raw).trim()
        if (text.isEmpty()) return text
        if (isSentenceEnd(text.last())) {
            // 标点模型对英文疑问句也常给句号，按疑问词/助动词开头改问号
            return if (!containsCjk(text) && text.last() == '.' && looksLikeQuestion(text)) {
                text.dropLast(1) + "?"
            } else {
                text
            }
        }
        // 按逗号/分号切出的分段保留原标点，不再补句号
        if (isClauseEnd(text.last())) return text
        val isLatin = !containsCjk(text)
        if (isLatin && looksLikeQuestion(text)) return "$text?"
        return text + if (isLatin) "." else "。"
    }

    fun containsCjk(text: String): Boolean = text.any { isCjk(it) }

    /** 英文疑问句启发式：以疑问词/助动词/be 动词开头。 */
    private fun looksLikeQuestion(text: String): Boolean {
        val first = text.trimStart().substringBefore(' ').substringBefore(',').lowercase()
        return first in QUESTION_STARTERS
    }

    /** 纯英文句子把中文标点换成英文标点（标点模型是中英混排，英文也会输出中文标点）。 */
    private fun localizeLatinPunctuation(text: String): String {
        if (containsCjk(text)) return text
        return text
            .replace("，", ", ")
            .replace("、", ", ")
            .replace("。", ".")
            .replace("？", "?")
            .replace("！", "!")
            .replace("；", "; ")
            .replace("：", ": ")
            .replace(Regex(" {2,}"), " ")
    }

    private fun isPunct(ch: Char): Boolean =
        ch in "。，、！？；：…—·「」『』（）《》〈〉【】“”‘’" ||
            (ch in ".,!?;:'\"()[]{}<>-")

    /** 句内停顿标点：分段够长时可在这里断句。 */
    private fun isClauseEnd(ch: Char): Boolean = ch in "，,、；;：:"

    /** 句末标点（含 ASCII 句点：英文句子的 '。' 会被本地化成 '.'，漏掉会导致重复补句点）。 */
    private fun isSentenceEnd(ch: Char): Boolean = ch in "。！？!?…."

    /** 英文模型词表为全大写（icefall BPE），统一转小写（句首大小写由切句器处理）。 */
    fun normalizeEnglish(text: String): String {
        if (text.isEmpty()) return text
        val lower = text.lowercase()
        return when {
            lower == "i" -> "I"
            lower.startsWith("i'") -> "I" + lower.substring(1)
            else -> lower
        }
    }

    fun isCjkToken(text: String): Boolean = text.isNotEmpty() && isCjk(text[0])

    private fun isCjk(ch: Char): Boolean {
        val cp = ch.code
        // 韩文（0xAC00..0xD7AF）用空格分词，不按 CJK 逐字拼接
        return cp in 0x3400..0x4DBF ||
            cp in 0x4E00..0x9FFF ||
            cp in 0xF900..0xFAFF ||
            cp in 0x3040..0x30FF ||
            cp in 0x31F0..0x31FF ||
            cp in 0xFF66..0xFF9F
    }
}
