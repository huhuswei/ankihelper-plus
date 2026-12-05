package com.bilibili.pure.util

private val TAG_REGEX = Regex("<[^>]*>")
private val BR_REGEX = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val HEX_ENTITY_REGEX = Regex("&#[xX]([0-9a-fA-F]+);?")
private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d+);?")

private val NAMED_ENTITIES = mapOf(
    "&quot;" to "\"",
    "&apos;" to "'",
    "&amp;" to "&",
    "&lt;" to "<",
    "&gt;" to ">",
    "&nbsp;" to " "
)

private fun decodeEntities(text: String): String {
    var result = text
    NAMED_ENTITIES.forEach { (entity, replacement) ->
        result = result.replace(entity, replacement, ignoreCase = true)
    }
    result = HEX_ENTITY_REGEX.replace(result) { match ->
        match.groupValues[1].toIntOrNull(16)?.takeIf { it in 0..0x10FFFF }
            ?.let { String(Character.toChars(it)) } ?: match.value
    }
    result = NUMERIC_ENTITY_REGEX.replace(result) { match ->
        match.groupValues[1].toIntOrNull()?.takeIf { it in 0..0x10FFFF }
            ?.let { String(Character.toChars(it)) } ?: match.value
    }
    return result
}

fun cleanHtmlText(text: String): String =
    decodeEntities(TAG_REGEX.replace(BR_REGEX.replace(text, "\n"), ""))

fun decodeHtmlEntities(text: String): String =
    decodeEntities(TAG_REGEX.replace(BR_REGEX.replace(text, "\n"), ""))

/** 文件大小格式化：B/KB/MB/GB，保留一位小数（MB 以上）。 */
fun formatFileSize(bytes: Long): String {
    if (bytes < 0) return "0B"
    if (bytes < 1024) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.toInt()}KB"
    val mb = kb / 1024.0
    if (mb < 1024) return if (mb >= 100) "${mb.toInt()}MB" else String.format(java.util.Locale.US, "%.1fMB", mb)
    val gb = mb / 1024.0
    return String.format(java.util.Locale.US, "%.1fGB", gb)
}

fun formatDuration(raw: String): String {
    val parts = raw.split(":")
    if (parts.size == 2) {
        val minutes = parts[0].toIntOrNull() ?: return raw
        val seconds = parts[1].toIntOrNull() ?: return raw
        return "$minutes:${seconds.toString().padStart(2, '0')}"
    }
    return raw
}
/**
 * 精简模型/字幕轨显示名：去掉「（约 74MB，更准）」这类体积说明括号，
 * 太长时再去掉最前面的「引擎 · 」前缀，保证在字幕菜单等窄处能完整显示。
 */
fun shortenModelDisplayName(name: String): String {
    if (name.isBlank()) return name
    var text = name.replace(Regex("（[^）]*(约|MB|GB|KB)[^）]*）"), "").trim()
    if (text.length > 34 && text.contains(" · ")) {
        text = text.substringAfter(" · ")
    }
    return text
}
