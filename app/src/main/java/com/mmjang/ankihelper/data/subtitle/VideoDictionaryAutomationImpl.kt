package com.mmjang.ankihelper.data.subtitle

import android.content.Context
import android.util.Log
import com.bilibili.pure.data.local.LocalSubtitleStore
import com.bilibili.pure.ui.player.VideoDictionaryApplyResult
import com.bilibili.pure.ui.player.VideoDictionaryAutomation

/**
 * 跟读面板「加入词典」的宿主实现：
 * 勾选 = 视频词典页的「整理」，取消 = 视频词典归档页的「完全删除」。
 *
 * 整个流程串行执行，避免快速勾选/取消时索引与删除交错，留下已删除又写回的索引。
 */
class VideoDictionaryAutomationImpl : VideoDictionaryAutomation {

    private val lock = Any()

    override fun apply(
        context: Context,
        bvid: String,
        cid: Long,
        enabled: Boolean,
        preferredTrackId: String?
    ): VideoDictionaryApplyResult = synchronized(lock) {
        if (enabled) join(context, bvid, cid, preferredTrackId)
        else leave(context, bvid, cid)
    }

    /** 加入词典并立即整理；没有可整理的字幕时回滚标记，让按钮恢复为「加入词典」以便重试。 */
    private fun join(
        context: Context,
        bvid: String,
        cid: Long,
        preferredTrackId: String?
    ): VideoDictionaryApplyResult {
        // 先落标记；整理失败或没有可整理的字幕时会在下面回滚，按钮恢复为可重试状态
        LocalSubtitleStore.setInDictionary(context, bvid, cid, true)
        if (!LocalSubtitleStore.isInDictionary(context, bvid, cid)) {
            return VideoDictionaryApplyResult(success = false)
        }
        return runCatching {
            val result = SubtitleIndexer.indexVideo(context, bvid, cid, preferredTrackId)
            if (result.tracks == 0 && result.skipped == 0) {
                LocalSubtitleStore.setInDictionary(context, bvid, cid, false)
                VideoDictionaryApplyResult(success = false)
            } else {
                VideoDictionaryApplyResult(
                    success = true,
                    tracks = result.tracks,
                    entries = result.entries,
                    skipped = result.skipped
                )
            }
        }.onFailure {
            Log.e(TAG, "自动整理视频词典失败: bvid=$bvid cid=$cid", it)
        }.getOrElse {
            LocalSubtitleStore.setInDictionary(context, bvid, cid, false)
            VideoDictionaryApplyResult(success = false)
        }
    }

    /** 完全删除该视频（分 P）的词典内容，并移出整理列表。 */
    private fun leave(
        context: Context,
        bvid: String,
        cid: Long
    ): VideoDictionaryApplyResult {
        val removed = runCatching { SubtitleIndexer.deleteVideo(bvid, cid) }
            .onFailure {
                Log.e(TAG, "完全删除视频词典失败: bvid=$bvid cid=$cid", it)
            }
            .getOrNull()
        LocalSubtitleStore.setInDictionary(context, bvid, cid, false)
        return VideoDictionaryApplyResult(
            success = removed != null,
            removedEntries = removed ?: 0
        )
    }

    private companion object {
        const val TAG = "VideoDictionaryAuto"
    }
}
