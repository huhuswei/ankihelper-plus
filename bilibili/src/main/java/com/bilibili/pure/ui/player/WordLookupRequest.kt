package com.bilibili.pure.ui.player

/**
 * 用户在跟读面板中长按某个字幕单词时产生的查词请求。
 *
 * @param word 被长按的单词
 * @param sentence 该单词所在的整句字幕（作为查词弹窗的例句/上下文）
 * @param bvid B 站视频 id
 * @param cid 当前分 P 的 cid（多 P 时需要，用于回跳精确定位分 P）
 * @param page 当前分 P 序号（用于生成带 p 参数的链接）
 * @param startMs 例句在视频中的起始时间（毫秒），回跳定位点
 */
data class WordLookupRequest(
    val word: String,
    val sentence: String,
    val bvid: String,
    val cid: Long?,
    val page: Int?,
    val startMs: Long
)
