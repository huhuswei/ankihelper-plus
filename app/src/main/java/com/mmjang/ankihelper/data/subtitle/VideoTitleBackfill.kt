package com.mmjang.ankihelper.data.subtitle

import android.content.Context
import com.bilibili.pure.data.local.LocalSubtitleStore
import com.bilibili.pure.data.repository.VideoTitleResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 给缺少视频标题的本地字幕文件回填标题（早于「保存字幕时记录标题」这一改动建立的文件）。
 * 只取视频基本信息，不下载任何资源；失败的 bvid 下次进词典页再试。
 */
object VideoTitleBackfill {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** [bvids] 中成功回填标题的个数会通过 [onDone]（主线程）回调。 */
    fun backfill(context: Context, bvids: List<String>, onDone: (Int) -> Unit) {
        if (bvids.isEmpty()) {
            onDone(0)
            return
        }
        scope.launch {
            val app = context.applicationContext
            val files = LocalSubtitleStore.listAll(app)
            var resolved = 0
            for (bvid in bvids) {
                // 没有对应本地字幕文件就不算回填成功，避免调用方反复重试
                val matched = files.filter { it.bvid == bvid }
                if (matched.isEmpty()) continue
                val title = runCatching { VideoTitleResolver.title(bvid) }.getOrNull() ?: continue
                matched.forEach { file ->
                    LocalSubtitleStore.updateVideoTitle(app, bvid, file.cid, title)
                }
                resolved++
            }
            withContext(Dispatchers.Main) { onDone(resolved) }
        }
    }
}
