package com.mmjang.ankihelper.data.subtitle

import android.content.Context
import com.bilibili.pure.ui.player.segmentSubtitle
import com.mmjang.ankihelper.data.database.ExternalDatabase
import com.mmjang.ankihelper.data.database.SubtitleWordHit

/**
 * 视频词典检索：先粗筛、再精筛，两步都不限候选数量。
 *
 * 索引里拉丁按词、中文按单字存在 word 列，整句小写存在 sentence_norm 列，因此：
 * 1) 粗筛：用查询词的**第一个词元**（与索引同一套切分）精确匹配 word 列，走 word 索引；
 * 2) 精筛：要求整句包含完整的查询词，避免拉丁子串误配（如 he 命中 the）。
 *
 * 粗筛与精筛都写在 SQL 的 WHERE 中，SQLite 会对所有满足条件的行做完精筛后再按展示上限截断，
 * 不会因为先取固定条数候选而漏掉命中。对拉丁短语、中文词语、成语同样适用，无需分词。
 */
object SubtitleWordSearch {

    /** 默认展示上限（精筛完成后的最终条数上限，不是候选上限）。 */
    const val DEFAULT_LIMIT = 50

    /**
     * 检索视频词典。[excludeBvid] 非空时排除该视频（「更多视频」先找其他视频）。
     * 同步执行，调用方负责切后台线程。
     */
    fun search(
        context: Context,
        word: String,
        excludeBvid: String?,
        limit: Int = DEFAULT_LIMIT
    ): List<SubtitleWordHit> {
        val trimmed = word.trim()
        if (trimmed.isEmpty()) return emptyList()
        val keyword = trimmed.lowercase()
        // 与建索引同一套切分，保证粗筛词元一定等于 word 列里存的值
        val firstUnit = segmentSubtitle(trimmed)
            .firstOrNull { it.isWord }
            ?.text
            ?.lowercase()
            .orEmpty()
        return ExternalDatabase.getInstance()
            .searchSubtitleWord(firstUnit, keyword, excludeBvid ?: "", limit)
    }
}
