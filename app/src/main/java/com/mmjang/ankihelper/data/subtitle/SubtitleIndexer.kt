package com.mmjang.ankihelper.data.subtitle

import android.content.Context
import com.bilibili.pure.data.local.LocalSubtitleStore
import com.bilibili.pure.data.model.LocalSubtitleFile
import com.bilibili.pure.data.model.LocalSubtitleTrack
import com.bilibili.pure.ui.player.segmentSubtitle
import com.mmjang.ankihelper.data.database.ExternalDatabase
import com.mmjang.ankihelper.data.database.SubtitleWordHit

/** 词典页里一条可整理的字幕轨。 */
data class IndexTrackRef(
    val bvid: String,
    val cid: Long,
    val trackId: String,
    val title: String,
    val kind: String,
    val cueCount: Int,
    val fingerprint: String,
    /** 已整理且内容未变化。 */
    val indexed: Boolean,
    /** 整理过但字幕内容已变化，需要重新整理。 */
    val changed: Boolean
)

/** 按视频（bvid）分组的字幕轨列表。 */
data class IndexVideoGroup(
    val bvid: String,
    /** 视频标题；旧字幕文件未存标题时为空，界面回退显示 bvid。 */
    val title: String,
    val tracks: List<IndexTrackRef>
)

data class IndexResult(val tracks: Int, val entries: Int, val skipped: Int)

/** 归档列表里一条已整理的字幕轨。 */
data class ArchiveTrackRef(
    val bvid: String,
    val cid: Long,
    val trackId: String,
    val title: String,
    val cueCount: Int,
    /** 该视频（分 P）当前是否还在「加入视频词典」列表里。 */
    val inDictionary: Boolean,
    /** 对应的本地字幕是否还在（字幕被删则只剩词典内容）。 */
    val hasSubtitles: Boolean
)

/** 归档列表按视频分组。 */
data class ArchiveVideoGroup(
    val bvid: String,
    val videoTitle: String,
    val tracks: List<ArchiveTrackRef>
)

/** 整理进度回调（Java 侧可直接用 lambda）。 */
fun interface IndexProgress {
    fun onProgress(done: Int, total: Int, label: String)
}

/**
 * 视频词典的整理引擎：把本地字幕里的单词抽出来建成「单词 → 字幕句子 → 可定位链接」索引。
 *
 * 只读本地字幕（导入 / sherpa 离线识别 / 实时保存 / 在线镜像），不联网。
 * 每条字幕轨记录内容指纹，字幕没变时再次整理直接跳过（防止重复整理）。
 * 所有方法都是同步阻塞的，调用方负责放在后台线程执行。
 */
object SubtitleIndexer {

    /** 列出全部视频及其字幕轨，并标注已整理 / 待整理 / 有更新。 */
    @Synchronized
    fun listGroups(context: Context): List<IndexVideoGroup> {
        val marks = ExternalDatabase.getInstance().subtitleIndexFingerprints
        return LocalSubtitleStore.listAll(context)
            // 只有跟读面板里勾选了「加入视频词典」的视频（分 P）才进入整理列表
            .filter { it.bvid.isNotBlank() && it.inDictionary }
            // 已整理过的分 P 移到「归档」，不再出现在整理列表里
            .filter { file ->
                file.tracks.none { marks.containsKey(markKey(file.bvid, file.cid, it.id)) }
            }
            .groupBy { it.bvid }
            .toSortedMap()
            .map { (bvid, files) ->
                val tracks = ArrayList<IndexTrackRef>()
                for (file in files) {
                    for (track in file.tracks) {
                        if (track.cues.isEmpty() || track.id.isBlank()) continue
                        tracks.add(toTrackRef(file, track, marks))
                    }
                }
                IndexVideoGroup(
                    bvid = bvid,
                    title = files.firstOrNull { it.title.isNotBlank() }?.title.orEmpty(),
                    tracks = tracks
                )
            }
            .filter { it.tracks.isNotEmpty() }
    }

    /**
     * 整理选中的字幕轨。已整理且内容未变化的直接跳过。
     * [onProgress] 参数为 (已完成, 总数, 当前字幕轨名)。
     */
    @Synchronized
    fun index(
        context: Context,
        refs: List<IndexTrackRef>,
        onProgress: IndexProgress? = null
    ): IndexResult {
        var tracksDone = 0
        var entries = 0
        var skipped = 0
        val db = ExternalDatabase.getInstance()
        // 只读取被整理视频的文件，避免每次自动整理都扫描全部本地字幕
        val files = HashMap<Pair<String, Long>, LocalSubtitleFile?>()

        refs.forEachIndexed { i, ref ->
            onProgress?.onProgress(i, refs.size, ref.title)
            if (ref.indexed && !ref.changed) {
                skipped++
                return@forEachIndexed
            }
            val key = ref.bvid to ref.cid
            val file = if (files.containsKey(key)) {
                files[key]
            } else {
                LocalSubtitleStore.getFile(context, ref.bvid, ref.cid)
                    .also { files[key] = it }
            } ?: return@forEachIndexed
            val track = file.tracks.find { it.id == ref.trackId } ?: return@forEachIndexed
            val rows = buildRows(ref, track)
            db.replaceSubtitleIndex(
                ref.bvid, ref.cid, ref.trackId, ref.title, ref.kind,
                fingerprint(track), track.cues.size, rows
            )
            tracksDone++
            entries += rows.size
            onProgress?.onProgress(i + 1, refs.size, ref.title)
        }
        return IndexResult(tracksDone, entries, skipped)
    }

    /**
     * 跟读面板勾选「加入词典」后自动整理该视频（分 P）的字幕。
     *
     * 手动整理页约定同一分 P 只整理一条字幕轨，自动整理沿用该约定：
     * 优先 [preferredTrackId]（当前正在播放的本地字幕轨），否则取最新建立的一条，
     * 避免同一段内容被重复索引。没有可整理的字幕时返回全 0。
     */
    @Synchronized
    fun indexVideo(
        context: Context,
        bvid: String,
        cid: Long,
        preferredTrackId: String? = null
    ): IndexResult {
        val file = LocalSubtitleStore.getFile(context, bvid, cid)
            ?: return IndexResult(0, 0, 0)
        val tracks = file.tracks.filter { it.id.isNotBlank() && it.cues.isNotEmpty() }
        if (tracks.isEmpty()) return IndexResult(0, 0, 0)
        val track = tracks.firstOrNull { it.id == preferredTrackId }
            ?: tracks.maxByOrNull { it.createdAt }
            ?: tracks.first()
        val ref = toTrackRef(file, track, ExternalDatabase.getInstance().subtitleIndexFingerprints)
        return index(context, listOf(ref))
    }

    /** 已整理的字幕轨（归档列表），按视频分组。 */
    @Synchronized
    fun listArchived(context: Context): List<ArchiveVideoGroup> {
        val marks = ExternalDatabase.getInstance().subtitleIndexMarks
        if (marks.isEmpty()) return emptyList()
        val files = LocalSubtitleStore.listAll(context).associateBy { it.bvid to it.cid }
        return marks
            .groupBy { it.bvid }
            .toSortedMap()
            .map { (bvid, list) ->
                val tracks = list.map { mark ->
                    val file = files[bvid to mark.cid]
                    val track = file?.tracks?.find { it.id == mark.trackId }
                    ArchiveTrackRef(
                        bvid = bvid,
                        cid = mark.cid,
                        trackId = mark.trackId,
                        title = track?.title?.ifBlank { mark.trackId } ?: mark.trackId,
                        cueCount = track?.cues?.size ?: mark.cueCount,
                        inDictionary = file?.inDictionary ?: false,
                        hasSubtitles = track != null
                    )
                }
                ArchiveVideoGroup(
                    bvid = bvid,
                    videoTitle = files[bvid to list.first().cid]?.title.orEmpty(),
                    tracks = tracks
                )
            }
    }

    /**
     * 删除归档字幕轨的词典内容。[keepInDictionary] 为 true 时保留「加入视频词典」勾选，
     * 视频回到整理列表且状态为待整理；为 false 时同时把视频移出词典列表。
     */
    @Synchronized
    fun deleteArchived(context: Context, refs: List<ArchiveTrackRef>, keepInDictionary: Boolean) {
        val db = ExternalDatabase.getInstance()
        for (ref in refs) {
            db.deleteSubtitleIndexForTrack(ref.bvid, ref.cid, ref.trackId)
        }
        if (!keepInDictionary) {
            for ((bvid, cid) in refs.map { it.bvid to it.cid }.distinct()) {
                LocalSubtitleStore.setInDictionary(context, bvid, cid, false)
            }
        }
    }

    /**
     * 完全删除一个视频（分 P）的词典内容：归档里的全部字幕轨词条与整理标记一起清掉。
     * 与归档页的「完全删除」一致，但作用于整个分 P（跟读面板取消勾选时无法逐轨选择）。
     * 返回删除的词条行数。
     */
    @Synchronized
    fun deleteVideo(bvid: String, cid: Long): Int =
        ExternalDatabase.getInstance().deleteSubtitleIndexForVideo(bvid, cid)

    /** 一条字幕轨 → 整理列表项（内容指纹用于判断是否已整理 / 有更新）。 */
    private fun toTrackRef(
        file: LocalSubtitleFile,
        track: LocalSubtitleTrack,
        marks: Map<String, String>
    ): IndexTrackRef {
        val fp = fingerprint(track)
        val marked = marks[markKey(file.bvid, file.cid, track.id)]
        return IndexTrackRef(
            bvid = file.bvid,
            cid = file.cid,
            trackId = track.id,
            title = track.title.ifBlank { track.kind },
            kind = track.kind,
            cueCount = track.cues.size,
            fingerprint = fp,
            indexed = marked == fp,
            changed = marked != null && marked != fp
        )
    }

    /** 一条字幕轨 → 全部词条（同一句里重复出现的同一个词只记一次）。 */
    private fun buildRows(ref: IndexTrackRef, track: LocalSubtitleTrack): List<SubtitleWordHit> {
        val rows = ArrayList<SubtitleWordHit>()
        for (cue in track.cues) {
            val sentence = cue.content.trim()
            if (sentence.isEmpty()) continue
            // 向上取整：截断会落在句首前 1ms，而播放端判断「这句开始了没」用的是
            // 未取整的 from*1000（浮点），结果总是落到上一句
            val fromMs = kotlin.math.ceil(cue.from * 1000.0).toLong()
            val toMs = (cue.to * 1000).toLong()
            val seen = HashSet<String>()
            for (token in segmentSubtitle(sentence)) {
                if (!token.isWord) continue
                val word = token.text.lowercase()
                if (word.isEmpty() || !seen.add(word)) continue
                rows.add(
                    SubtitleWordHit(
                        word, sentence, ref.bvid, ref.cid, fromMs, toMs, ref.title, ref.kind
                    )
                )
            }
        }
        return rows
    }

    private fun fingerprint(track: LocalSubtitleTrack): String =
        "${track.cues.size}:${track.cues.hashCode()}"

    private fun markKey(bvid: String, cid: Long, trackId: String): String = "$bvid|$cid|$trackId"
}
