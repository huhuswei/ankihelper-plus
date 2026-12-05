package com.mmjang.ankihelper

import com.mmjang.ankihelper.data.ai.asr.sherpa.SherpaSentenceizer
import com.mmjang.ankihelper.data.ai.asr.sherpa.dedupSenseVoiceLatinWord
import com.mmjang.ankihelper.data.ai.asr.sherpa.senseVoiceTokenText
import com.mmjang.ankihelper.data.ai.asr.sherpa.senseVoiceTokensToWords
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * SenseVoice 的 token 时间戳是 CTC 峰值，不是词首尾边界。
 * 这些用例锁定「峰值 -> 时间区间」的换算，避免再退回成每个字只有 60ms、
 * 连续语音里被假停顿切碎的行为。
 */
class SenseVoiceTimestampTest {

    @Test
    fun `cjk tokens take their upper bound from the next token`() {
        val words = senseVoiceTokensToWords(
            arrayOf("开", "饭", "时", "间", "，", "早", "上"),
            floatArrayOf(0.78f, 0.96f, 1.26f, 1.44f, 1.50f, 1.92f, 2.10f),
            offsetSec = 0.0
        )

        assertEquals(listOf("开", "饭", "时", "间", "早", "上"), words.map { it.word })
        assertEquals(0.78, words[0].startSec, 1e-6)
        // 「开」的结束就是「饭」的峰值，而不是峰值 + 40ms
        assertEquals(0.96, words[0].endSec, 1e-6)
        assertEquals(1.26, words[1].endSec, 1e-6)
        // 逗号 token 的时间（1.50）是「间」的结束点
        assertEquals(1.50, words[3].endSec, 1e-6)
        // 最后一个字没有下一个 token，补 0.3s 尾巴
        assertEquals(2.40, words[5].endSec, 1e-6)
    }

    @Test
    fun `latin subwords merge and stop at the next word or punctuation`() {
        val words = senseVoiceTokensToWords(
            arrayOf("The", " tri", "bal", " chief", "tain", "，", " next", " stop"),
            floatArrayOf(0.90f, 1.26f, 1.56f, 1.86f, 2.22f, 2.40f, 2.70f, 3.10f),
            offsetSec = 0.0
        )

        assertEquals(listOf("The", "tribal", "chieftain", "next", "stop"), words.map { it.word })
        assertEquals(1.26, words[0].endSec, 1e-6)
        assertEquals(1.86, words[1].endSec, 1e-6)
        assertEquals(2.40, words[2].endSec, 1e-6)
        assertEquals(3.10, words[3].endSec, 1e-6)
        assertEquals(3.40, words[4].endSec, 1e-6)
    }

    @Test
    fun `window offset is applied to both ends`() {
        val words = senseVoiceTokensToWords(
            arrayOf("开", "饭"),
            floatArrayOf(0.10f, 0.30f),
            offsetSec = 10.0
        )

        assertEquals(10.10, words[0].startSec, 1e-6)
        assertEquals(10.30, words[0].endSec, 1e-6)
        assertEquals(10.60, words[1].endSec, 1e-6)
    }

    @Test
    fun `sparse ctc peaks inside continuous speech do not become pauses`() {
        // 连续语音里 CTC 峰值可以隔 0.9s 才出下一个字；补齐区间后不应被当成停顿
        val words = senseVoiceTokensToWords(
            arrayOf("连", "续", "语", "音"),
            floatArrayOf(0.0f, 0.9f, 1.8f, 2.7f),
            offsetSec = 0.0
        )

        val segments = SherpaSentenceizer.splitSentences(
            words,
            "连续语音",
            maxSegmentSec = 8.0,
            maxSegmentChars = 24,
            pauseSec = 0.5,
            leadPadSec = 0.08
        )!!

        assertEquals(1, segments.size)
        assertEquals("连续语音。", segments[0].word)
        assertEquals(0.0, segments[0].startSec, 1e-6)
        assertEquals(3.0, segments[0].endSec, 1e-6)
    }

    @Test
    fun `a real silence still splits at the word boundary`() {
        // 前三个字连续，第四个字前隔了 2s：区间补齐后仍应留下真空静音
        val words = senseVoiceTokensToWords(
            arrayOf("第", "一", "句", "第", "二", "句"),
            floatArrayOf(0.0f, 0.12f, 0.24f, 2.24f, 2.36f, 2.48f),
            offsetSec = 0.0
        )

        val segments = SherpaSentenceizer.splitSentences(
            words,
            "第一句第二句",
            maxSegmentSec = 8.0,
            maxSegmentChars = 24,
            pauseSec = 0.5,
            leadPadSec = 0.08
        )!!

        assertEquals(2, segments.size)
        assertEquals("第一句。", segments[0].word)
        assertEquals("第二句。", segments[1].word)
        assertEquals(0.84, segments[0].endSec, 1e-6)
        assertEquals(2.16, segments[1].startSec, 1e-6)
    }

    @Test
    fun `sensevoice whole word followed by its suffix is collapsed`() {
        // 2024-07-17 int8 的 ITN 模式实测：▁Tuesday + es + day → Tuesdayesday
        val words = senseVoiceTokensToWords(
            arrayOf(" Sunday", "day", " Lucy", "cy", " Tuesday", "es", "day"),
            floatArrayOf(0.2f, 0.4f, 1.0f, 1.2f, 2.0f, 2.2f, 2.4f),
            offsetSec = 0.0
        )

        assertEquals(listOf("Sunday", "Lucy", "Tuesday"), words.map { it.word })
    }

    @Test
    fun `legitimate suffix words are not collapsed`() {
        // 这些是正常的「词干 + 屈折后缀」，不能去重
        val words = senseVoiceTokensToWords(
            arrayOf(" ring", "ing", " every", "day", " birth", "day"),
            floatArrayOf(0.0f, 0.3f, 1.0f, 1.3f, 2.0f, 2.3f),
            offsetSec = 0.0
        )

        assertEquals(listOf("ringing", "everyday", "birthday"), words.map { it.word })
    }

    @Test
    fun `dedup only applies when the first token already ends with the suffix`() {
        assertEquals("Sunday", dedupSenseVoiceLatinWord("Sundayday", "Sunday", "day"))
        assertEquals("Lucy", dedupSenseVoiceLatinWord("Lucycy", "Lucy", "cy"))
        assertEquals("Tuesday", dedupSenseVoiceLatinWord("Tuesdayesday", "Tuesday", "esday"))
        // 合法派生：词干本身以 -ing/-ed/-ly/-er 结尾
        assertEquals("ringing", dedupSenseVoiceLatinWord("ringing", "ring", "ing"))
        assertEquals("needed", dedupSenseVoiceLatinWord("needed", "need", "ed"))
        assertEquals("slyly", dedupSenseVoiceLatinWord("slyly", "sly", "ly"))
        // 等长重复（byebye/haha）和前缀式派生（birthday）保持原样
        assertEquals("byebye", dedupSenseVoiceLatinWord("byebye", "bye", "bye"))
        assertEquals("birthday", dedupSenseVoiceLatinWord("birthday", "birth", "day"))
        assertEquals("everyday", dedupSenseVoiceLatinWord("everyday", "every", "day"))
    }

    @Test
    fun `token text fallback dedups the same way`() {
        assertEquals(
            "Sunday Lucy， Tuesday",
            senseVoiceTokenText(
                arrayOf(" Sunday", "day", " Lucy", "cy", "，", " Tuesday", "es", "day")
            )
        )
        assertEquals(
            "ringing everyday",
            senseVoiceTokenText(arrayOf(" ring", "ing", " every", "day"))
        )
    }
}
