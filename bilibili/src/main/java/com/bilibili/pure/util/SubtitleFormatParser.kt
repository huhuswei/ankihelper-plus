package com.bilibili.pure.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.bilibili.pure.R
import com.bilibili.pure.data.model.SubtitleCue
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * srt / vtt 字幕文件解析与 srt 导出。
 *
 * 编码：优先严格 UTF-8，失败回退 GB18030（中文 srt 常见）。
 */
object SubtitleFormatParser {

    private const val TAG = "SubtitleFormatParser"

    // 00:01:02,345 / 00:01:02.345 / 01:02.345（VTT 可省小时）
    private val TIME_LINE = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val TIME_LINE_SHORT = Regex(
        """(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    fun parse(context: Context, uri: Uri): List<SubtitleCue> {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException(context.getString(R.string.str_util_subtitle_read_failed))
        return parseText(decode(bytes), queryDisplayName(context, uri))
    }

    fun parseText(text: String, fileName: String? = null): List<SubtitleCue> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val isVtt = fileName?.endsWith(".vtt", ignoreCase = true) == true ||
            normalized.trimStart().startsWith("WEBVTT", ignoreCase = true)
        val cues = if (isVtt) parseVtt(normalized) else parseSrt(normalized)
        return cues.sortedBy { it.from }
    }

    /** 严格 UTF-8（失败回退 GB18030），处理 BOM。 */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
            }
        }
        var start = 0
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            start = 3
        }
        return try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, start, bytes.size - start))
                .toString()
        } catch (_: CharacterCodingException) {
            Log.d(TAG, "非 UTF-8 字幕，按 GB18030 解码")
            runCatching { String(bytes, start, bytes.size - start, charset("GB18030")) }
                .getOrElse { String(bytes, start, bytes.size - start, StandardCharsets.UTF_8) }
        }
    }

    fun toSrt(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { index, cue ->
            sb.append(index + 1).append('\n')
            sb.append(formatTimestamp(cue.from)).append(" --> ").append(formatTimestamp(cue.to))
                .append('\n')
            sb.append(cue.content.trim()).append("\n\n")
        }
        return sb.toString()
    }

    fun formatTimestamp(seconds: Double): String {
        val totalMs = Math.round(seconds.coerceAtLeast(0.0) * 1000)
        val ms = totalMs % 1000
        val totalSec = totalMs / 1000
        val s = totalSec % 60
        val m = (totalSec / 60) % 60
        val h = totalSec / 3600
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    // ---------------- SRT ----------------

    private fun parseSrt(text: String): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        val blocks = text.split(Regex("\n{2,}"))
        for (block in blocks) {
            val lines = block.trim('\n').split('\n')
            if (lines.isEmpty()) continue
            var timeIndex = -1
            for (i in lines.indices) {
                if (lines[i].contains("-->")) {
                    timeIndex = i
                    break
                }
            }
            if (timeIndex < 0) continue
            val range = parseTimeRange(lines[timeIndex]) ?: continue
            val content = lines.drop(timeIndex + 1).joinToString("\n").let(::cleanText)
            if (content.isEmpty()) continue
            cues.add(SubtitleCue(from = range.first, to = range.second, content = content))
        }
        return cues
    }

    // ---------------- VTT ----------------

    private fun parseVtt(text: String): List<SubtitleCue> {
        val cues = ArrayList<SubtitleCue>()
        val lines = text.split('\n')
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.isEmpty() || line.startsWith("WEBVTT") ||
                line.startsWith("NOTE") || line.startsWith("STYLE") ||
                line.startsWith("REGION")
            ) {
                i++
                continue
            }
            // 可选 cue 标识行：下一行是否时间行
            val timeLine = if (lines[i].contains("-->")) lines[i] else {
                if (i + 1 < lines.size && lines[i + 1].contains("-->")) {
                    i++
                    lines[i]
                } else {
                    i++
                    continue
                }
            }
            val range = parseTimeRange(timeLine)
            if (range == null) {
                i++
                continue
            }
            i++
            val contentLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().isNotEmpty()) {
                contentLines.add(lines[i])
                i++
            }
            val content = contentLines.joinToString("\n").let(::cleanText)
            if (content.isNotEmpty()) {
                cues.add(SubtitleCue(from = range.first, to = range.second, content = content))
            }
        }
        return cues
    }

    // ---------------- 公共 ----------------

    /** 解析时间行，返回 (from 秒, to 秒)；支持 hh:mm:ss 与 mm:ss 两种。 */
    private fun parseTimeRange(line: String): Pair<Double, Double>? {
        TIME_LINE.find(line)?.let { m ->
            return Pair(
                timeToSec(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4]),
                timeToSec(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            )
        }
        TIME_LINE_SHORT.find(line)?.let { m ->
            return Pair(
                timeToSec("0", m.groupValues[1], m.groupValues[2], m.groupValues[3]),
                timeToSec("0", m.groupValues[4], m.groupValues[5], m.groupValues[6])
            )
        }
        return null
    }

    private fun timeToSec(h: String, m: String, s: String, ms: String): Double {
        val millis = when (ms.length) {
            1 -> ms.toInt() * 100
            2 -> ms.toInt() * 10
            else -> ms.toInt()
        }
        return h.toInt() * 3600.0 + m.toInt() * 60.0 + s.toInt() + millis / 1000.0
    }

    /** 去掉 HTML/ASS 标签与多余空白，保留换行。 */
    private fun cleanText(text: String): String =
        text.replace(Regex("""<[^>]+>"""), "")
            .replace(Regex("""\{\\[^}]*\}"""), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()
}
