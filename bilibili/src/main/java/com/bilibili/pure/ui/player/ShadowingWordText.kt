package com.bilibili.pure.ui.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/**
 * 把一句字幕渲染成「可长按单元」的词块流。
 *
 * - 点击任意单元：等价于整句点击（回放该句，与原 Text 行为一致）；
 * - 长按某个单元：回调该单元文本及其「第几个可读单元」（从 0 起），用于站内调起划词查词
 *   （拉丁词整词、中日韩逐字）；带序号是为了让调用方能把词映射回它所属的原始字幕条。
 *
 * 注意：回想（Recall）模式请继续使用 ShadowingPanel 里基于 AnnotatedString 的整句渐隐实现。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun LookupableSentence(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onWordLongPress: ((String, Int) -> Unit)? = null
) {
    val segments = remember(text) { segmentSubtitle(text) }
    // 每个可读单元在整句里的序号；非可读段为 null
    val wordOrdinals = remember(segments) {
        var n = 0
        segments.map { if (it.isWord) n++ else null }
    }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(1.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        segments.forEachIndexed { i, seg ->
            if (seg.isWord) {
                Text(
                    text = seg.text,
                    color = color,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    modifier = Modifier
                        .combinedClickable(
                            onClick = onClick,
                            onLongClick = onWordLongPress?.let { { it(seg.text, wordOrdinals[i] ?: 0) } }
                        )
                        .padding(vertical = 0.dp)
                )
            } else {
                Text(
                    text = seg.text,
                    color = color,
                    fontSize = fontSize,
                    lineHeight = lineHeight
                )
            }
        }
    }
}

/**
 * 隐藏字幕：把每个“可读单元”（拉丁按词、中日韩按字符）用 [fillColor] 填成
 * 与其同宽同高的**实心矩形**（字符本身不显示）——颜色与不隐藏时的文字一致。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HiddenSentenceBlocks(
    text: String,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fillColor: Color = Color.White,
    highlightIndex: Int? = null,
    highlightColor: Color = Color(0xFFFFC83D)
) {
    val segments = remember(text) { segmentSubtitle(text) }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        var wordIndex = 0
        segments.forEach { seg ->
            if (seg.isWord) {
                val current = wordIndex == highlightIndex
                Box(
                    modifier = Modifier.background(if (current) highlightColor else fillColor)
                ) {
                    // 文字透明仅用于撑出与原文一致的宽高，看到的实心矩形颜色即 fillColor
                    Text(
                        text = seg.text,
                        color = Color.Transparent,
                        fontSize = fontSize,
                        lineHeight = lineHeight
                    )
                }
                wordIndex++
            } else {
                Text(
                    text = seg.text,
                    color = Color.Transparent,
                    fontSize = fontSize,
                    lineHeight = lineHeight
                )
            }
        }
    }
}
