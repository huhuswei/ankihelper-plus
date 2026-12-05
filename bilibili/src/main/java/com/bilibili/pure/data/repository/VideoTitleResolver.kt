package com.bilibili.pure.data.repository

/**
 * 用 bvid 取视频标题。
 *
 * 本地字幕文件不保存视频标题（生成字幕时未必拿得到），词典页对没有标题的视频
 * 按需调用这里回填一次。
 */
object VideoTitleResolver {

    private val repository = BilibiliRepository()

    suspend fun title(bvid: String): String? {
        if (bvid.isBlank()) return null
        return repository.getVideoInfo(bvid).getOrNull()?.title?.takeIf { it.isNotBlank() }
    }
}
