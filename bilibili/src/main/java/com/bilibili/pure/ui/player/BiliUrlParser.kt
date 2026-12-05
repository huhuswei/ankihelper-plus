package com.bilibili.pure.ui.player

import android.net.Uri

/**
 * 从 B 站视频链接（或显式 extra 参数）解析出播放定位信息。
 *
 * 支持形如：
 *  https://www.bilibili.com/video/BV1xx411c7mD/?p=2&t=55
 *  https://b23.tv/xxxx
 * 显式 extra（宿主 App 站内跳转用）：bvid / cid / start_ms
 */
data class BiliVideoRef(
    val bvid: String,
    val cid: Long? = null,
    val pageIndex: Int? = null,
    val startMs: Long? = null
)

object BiliUrlParser {

    private val BV_RE = Regex("BV[0-9A-Za-z]{8,12}")

    /**
     * 尝试从 data Uri / 文本中提取 bvid；拿不到返回 null。
     */
    fun parse(data: Uri?): BiliVideoRef? {
        if (data == null) return null
        val text = data.toString()
        val bvid = BV_RE.find(text)?.value ?: return null

        val cid = data.getQueryParameter("cid")?.toLongOrNull()
        // 链接语义：不带 p 即第 1 分 P；显式给 p 才能跳到对应分 P
        val page = data.getQueryParameter("p")?.toIntOrNull() ?: 1
        val tSec = data.getQueryParameter("t")?.toDoubleOrNull()
        val startMs = tSec?.let { (it * 1000.0).toLong() }
        return BiliVideoRef(bvid = bvid, cid = cid, pageIndex = page, startMs = startMs)
    }

    /**
     * 从 Activity Intent 解析：
     * 1) 显式 extra（bvid/cid/start_ms）优先；
     * 2) 否则解析 data Uri。
     */
    fun parseIntentExtras(bvid: String?, cid: Long?, startMs: Long?): BiliVideoRef? {
        if (bvid.isNullOrBlank()) return null
        return BiliVideoRef(bvid = bvid.trim(), cid = cid, pageIndex = null, startMs = startMs)
    }

    /**
     * 生成一个带时间戳的 B 站视频链接，作为卡片 URL 字段保存。
     */
    fun buildLink(bvid: String, page: Int?, startMs: Long?): String {
        val sb = StringBuilder("https://www.bilibili.com/video/$bvid")
        val params = mutableListOf<String>()
        if (page != null && page > 1) params += "p=$page"
        if (startMs != null && startMs >= 0) params += "t=${startMs / 1000}"
        if (params.isNotEmpty()) sb.append("/?").append(params.joinToString("&"))
        return sb.toString()
    }

    /**
     * 生成带 cid 与秒级时间戳的 B 站视频链接（视频词典搜索结果用）。
     * cid 用于精确定位分 P，t 支持小数秒；两者都能被 [parse] 读回。
     */
    fun buildCidLink(bvid: String, cid: Long?, startMs: Long?): String {
        val params = mutableListOf<String>()
        if (cid != null && cid > 0) params += "cid=$cid"
        if (startMs != null && startMs >= 0) {
            params += "t=" + String.format(java.util.Locale.US, "%.3f", startMs / 1000.0)
        }
        val base = "https://www.bilibili.com/video/$bvid"
        return if (params.isEmpty()) base else "$base/?${params.joinToString("&")}"
    }
}
