package com.bilibili.pure.ui.player

import android.content.Context

/** 跟读面板「加入词典」自动执行视频词典整理 / 完全删除后的结果。 */
data class VideoDictionaryApplyResult(
    /** 操作是否成功。 */
    val success: Boolean,
    /** 本次新整理的字幕轨数。 */
    val tracks: Int = 0,
    /** 本次新写入的词条数。 */
    val entries: Int = 0,
    /** 已整理且内容未变化、本次跳过的字幕轨数。 */
    val skipped: Int = 0,
    /** 取消加入时删除的词典词条数。 */
    val removedEntries: Int = 0
)

/**
 * 视频词典自动化能力的宿主实现。
 *
 * 视频词典索引位于宿主 App，bilibili 模块不能反向依赖宿主，
 * 因此由宿主在 Application 启动时通过 [VideoDictionaryHost.install] 注入。
 */
fun interface VideoDictionaryAutomation {
    /**
     * [enabled] = true：加入词典并立即整理当前视频（分 P）的本地字幕；
     * [enabled] = false：完全删除该视频（分 P）的词典内容并移出整理列表。
     *
     * [preferredTrackId] 是当前正在播放的本地字幕轨 id，自动整理时优先整理它。
     */
    fun apply(
        context: Context,
        bvid: String,
        cid: Long,
        enabled: Boolean,
        preferredTrackId: String?
    ): VideoDictionaryApplyResult
}

/** 宿主注入点：让跟读面板的「加入词典」直接复用宿主侧的视频词典能力。 */
object VideoDictionaryHost {

    @Volatile
    private var automation: VideoDictionaryAutomation? = null

    fun install(automation: VideoDictionaryAutomation) {
        this.automation = automation
    }

    /** 未注入宿主实现时返回 null，调用方回退为只记录「加入词典」标记。 */
    fun apply(
        context: Context,
        bvid: String,
        cid: Long,
        enabled: Boolean,
        preferredTrackId: String?
    ): VideoDictionaryApplyResult? =
        automation?.apply(context, bvid, cid, enabled, preferredTrackId)
}
