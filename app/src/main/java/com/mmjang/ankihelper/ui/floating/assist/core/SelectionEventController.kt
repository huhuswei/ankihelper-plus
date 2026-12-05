package com.mmjang.ankihelper.ui.floating.assist.core

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.mmjang.ankihelper.MyApplication
import com.mmjang.ankihelper.R
import com.mmjang.ankihelper.showCustomToast
import com.mmjang.ankihelper.ui.floating.assist.AssistCustomToastPositionUtils
import com.mmjang.ankihelper.util.SentenceExtractor
import com.mmjang.ankihelper.util.TextFragmentUtils
import com.mmjang.ankihelper.util.Trace
import kotlin.math.abs

/**
 * 处理 TYPE_VIEW_TEXT_SELECTION_CHANGED：
 * 选中文本 -> 向上回溯段落 -> 提取整句 -> 尝试补充浏览器 URL -> 弹出可点击 Toast。
 */
class SelectionEventController(private val service: AccessibilityService) {

    private val nodeTreeReader = NodeTreeReader(service)
    private val urlResolver = BrowserUrlResolver(service)

    fun handle(event: AccessibilityEvent) {
        val source = event.source ?: return
        try {
            val word = getSelectedText(source, event.fromIndex, event.toIndex)
            val textWithPosition = getFullParagraphText(
                source,
                word ?: "",
                event.fromIndex,
                event.toIndex
            )
            val text = getSentenceAroundSelectionEnhanced(textWithPosition, word)
            Trace.i("worder", "$word @ $text")

            if (text.isEmpty() || word.isNullOrEmpty()) {
                return
            }

            val url = TextFragmentUtils.generateBasicTextFragment(
                TextFragmentUtils.removeTextFragment(urlResolver.resolve()),
                text
            )

            val pendingIntent = PopupIntentFactory.createPendingIntent(
                service,
                PopupRequest.Selection(
                    text = text,
                    word = word,
                    url = url.ifEmpty { null }
                ),
                System.currentTimeMillis().toInt(),
                immutable = true
            )

            service.showCustomToast(
                message = if (url.isNotEmpty()) "🔗 $text" else text,
                title = word,
                duration = 3000L,
                position = AssistCustomToastPositionUtils.getCurrentPosition(
                    MyApplication.getContext()
                ),
                iconResId = R.drawable.icon_light,
                onDismiss = null,
                onClick = {
                    pendingIntent.send()
                }
            )
        } finally {
            nodeTreeReader.recycle(source)
        }
    }

    private fun getSelectedText(
        source: AccessibilityNodeInfo,
        fromIndex: Int,
        toIndex: Int
    ): String? {
        return try {
            val selectedText = source.text ?: return null
            if (selectedText.isEmpty()) return null

            var start = fromIndex.coerceIn(0, selectedText.length)
            var end = toIndex.coerceIn(0, selectedText.length)

            if (start > end) {
                start = end.also { end = start }
            }

            if (end > start) {
                selectedText.subSequence(start, end).toString().trim()
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun String.countOccurrence(target: String): Int {
        if (target.isEmpty()) return 0
        return this.split(target).size - 1
    }

    private data class TextWithPosition(
        val text: String,
        val start: Int,
        val end: Int
    )

    private fun getFullParagraphText(
        node: AccessibilityNodeInfo,
        clickedText: String,
        fromIndex: Int,
        toIndex: Int
    ): TextWithPosition? {
        var current = node.parent
        var start = fromIndex
        var end = toIndex
        var currentFullText = nodeTreeReader.fullText(node) ?: ""
        Trace.i("as_get_curr_full_text", currentFullText)

        while (current != null) {
            val fullText = nodeTreeReader.fullText(current) ?: clickedText
            Trace.i("as_get_full_text", fullText)

            if (fullText.isNotEmpty() && fullText.indexOf(currentFullText) > -1) {
                nodeTreeReader.recycle(current)

                if (fullText == currentFullText ||
                    (currentFullText.length > clickedText.length &&
                            fullText.length > currentFullText.length &&
                            fullText.countOccurrence(currentFullText) > 1)
                ) {
                    start = currentFullText.indexOf(clickedText)
                    end = start + clickedText.length - 1
                    return TextWithPosition(currentFullText, start, end)
                } else {
                    start = fullText.indexOf(currentFullText)
                    end = start + currentFullText.length - 1
                    return TextWithPosition(fullText, start, end)
                }
            }

            val parent = current.parent
            if (current != node) {
                nodeTreeReader.recycle(current)
            }
            current = parent
        }

        Trace.i("as_textWithPosition", "null")
        return TextWithPosition(currentFullText, start, end)
    }

    private fun getSentenceAroundSelectionEnhanced(
        textWithPosition: TextWithPosition?,
        word: String?
    ): String {
        if (textWithPosition == null) return ""

        val fromIndex = textWithPosition.start
        val toIndex = textWithPosition.end
        val fullText = textWithPosition.text

        if (fullText.isEmpty() ||
            word.isNullOrEmpty() ||
            fromIndex < 0 ||
            toIndex < 0 ||
            fullText.length <= abs(toIndex - fromIndex)
        ) {
            return ""
        }

        Trace.i("as_text", fullText)
        Trace.i("as_word", word)
        return SentenceExtractor.extractSentence(fullText, fromIndex, toIndex).trim()
    }
}
