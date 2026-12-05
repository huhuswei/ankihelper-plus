package com.bilibili.pure.data.local

import android.content.Context
import android.util.Log
import com.bilibili.pure.data.model.LOCAL_SUBTITLE_KIND_ASR
import com.bilibili.pure.data.model.LOCAL_SUBTITLE_KIND_IMPORT
import com.bilibili.pure.data.model.LOCAL_SUBTITLE_KIND_ONLINE
import com.bilibili.pure.data.model.LOCAL_SUBTITLE_MODE_REALTIME
import com.bilibili.pure.data.model.effectiveEngineId
import com.bilibili.pure.data.model.effectiveMode
import com.bilibili.pure.data.model.isRecognizedSubtitleSource
import com.bilibili.pure.data.model.LocalSubtitleFile
import com.bilibili.pure.data.model.LocalSubtitleTrack
import com.bilibili.pure.data.model.SubtitleCue
import com.bilibili.pure.data.model.SubtitleTrack
import com.google.gson.Gson
import java.io.File

/**
 * 本地字幕（识别生成 / srt、vtt 导入 / 在线字幕镜像）的持久化。
 *
 * 每个视频（bvid+cid）一个 JSON 文件，放在应用私有目录 {@code getExternalFilesDir("subtitles")}，
 * 免存储权限。写入走「同目录临时文件 + rename」原子替换，避免中途失败留下半截文件。
 */
object LocalSubtitleStore {

    private const val TAG = "LocalSubtitleStore"
    private const val DIR_NAME = "subtitles"

    /** Vosk 引擎已移除：仅用于清理旧数据。 */
    private const val LEGACY_VOSK_KIND = "vosk"
    private const val LEGACY_VOSK_MODEL_DIR = "vosk_models"

    private val gson = Gson()
    private val lock = Any()

    /** 存储键：bvid_cid（在线/离线统一，cid 全局唯一）。 */
    fun key(bvid: String, cid: Long): String = "${sanitize(bvid)}_$cid"

    private fun sanitize(s: String): String =
        s.replace(Regex("[^A-Za-z0-9_-]"), "_").ifEmpty { "unknown" }

    fun list(context: Context, key: String): List<LocalSubtitleTrack> = synchronized(lock) {
        read(context, key).tracks.sortedBy { it.createdAt }
    }

    fun get(context: Context, key: String, id: String): LocalSubtitleTrack? = synchronized(lock) {
        read(context, key).tracks.find { it.id == id }
    }

    /** 读取一个视频（分 P）的本地字幕文件；没有字幕时返回 null。 */
    fun getFile(context: Context, bvid: String, cid: Long): LocalSubtitleFile? = synchronized(lock) {
        if (bvid.isBlank()) return@synchronized null
        read(context, key(bvid, cid))
            .takeIf { it.tracks.isNotEmpty() }
            ?.copy(bvid = bvid, cid = cid)
    }

    /**
     * 枚举全部本地字幕文件（跨视频），供「视频词典」整理使用。
     * 单个文件解析失败只跳过，不影响其它文件。
     */
    fun listAll(context: Context): List<LocalSubtitleFile> = synchronized(lock) {
        val files = dir(context).listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?: return@synchronized emptyList()
        files.mapNotNull { f ->
            try {
                gson.fromJson(f.readText(Charsets.UTF_8), LocalSubtitleFile::class.java)
            } catch (e: Exception) {
                Log.e(TAG, "读取本地字幕失败: ${f.absolutePath}", e)
                null
            }
        }.filter { it.tracks.isNotEmpty() }
    }

    fun upsert(
        context: Context,
        key: String,
        bvid: String,
        cid: Long,
        track: LocalSubtitleTrack,
        videoTitle: String = ""
    ) = synchronized(lock) {
        val file = read(context, key)
        val tracks = file.tracks.filterNot { it.id == track.id } + track
        write(
            context, key,
            file.copy(bvid = bvid, cid = cid, title = mergeTitle(file.title, videoTitle), tracks = tracks)
        )
    }

    /** 补充视频标题（本地字幕文件不存标题，播放页知道后写回）；文件不存在则忽略。 */
    fun updateVideoTitle(context: Context, bvid: String, cid: Long, title: String) =
        synchronized(lock) {
            if (bvid.isBlank() || title.isBlank()) return@synchronized
            val key = key(bvid, cid)
            if (!file(context, key).isFile) return@synchronized
            val data = read(context, key)
            if (data.title == title) return@synchronized
            write(context, key, data.copy(bvid = bvid, cid = cid, title = title))
        }

    private fun mergeTitle(existing: String, incoming: String): String =
        incoming.ifBlank { existing }

    /** 该视频（分 P）是否加入了「视频词典」整理列表。 */
    fun isInDictionary(context: Context, bvid: String, cid: Long): Boolean = synchronized(lock) {
        read(context, key(bvid, cid)).inDictionary
    }

    /** 设置是否加入「视频词典」整理列表；没有本地字幕时忽略（无字幕无可整理）。 */
    fun setInDictionary(context: Context, bvid: String, cid: Long, enabled: Boolean) =
        synchronized(lock) {
            if (bvid.isBlank()) return@synchronized
            val k = key(bvid, cid)
            val data = read(context, k)
            if (data.tracks.isEmpty() || data.inDictionary == enabled) return@synchronized
            write(context, k, data.copy(bvid = bvid, cid = cid, inDictionary = enabled))
        }

    /**
     * 写入「识别生成」的字幕轨：同一引擎 + 同一模型 + 同一生成方式（离线/实时）的结果
     * 视为同一轨（重新生成即覆盖），同时清理历史遗留的同键重复轨。
     * 实时识别的结果因此不会覆盖离线生成的那一份。
     */
    fun upsertGenerated(
        context: Context,
        key: String,
        bvid: String,
        cid: Long,
        track: LocalSubtitleTrack,
        videoTitle: String = ""
    ) = synchronized(lock) {
        val file = read(context, key)
        val tracks = file.tracks.filterNot { existing ->
            existing.id == track.id || (
                isRecognizedSubtitleSource(existing.kind) &&
                    existing.effectiveEngineId() == track.effectiveEngineId() &&
                    existing.modelName == track.modelName &&
                    existing.effectiveMode() == track.effectiveMode()
                )
        } + track
        write(
            context, key,
            file.copy(bvid = bvid, cid = cid, title = mergeTitle(file.title, videoTitle), tracks = tracks)
        )
    }

    /**
     * 追加写入「识别生成」的字幕轨（不覆盖已有内容）：
     * 轨已存在时保留原有 cues，只把**时间上尚未覆盖**的新 cues 追加进去；
     * 轨不存在时以 [track] 建立。返回新增的条数。
     */
    fun appendGeneratedCues(
        context: Context,
        key: String,
        bvid: String,
        cid: Long,
        track: LocalSubtitleTrack,
        videoTitle: String = ""
    ): Int = synchronized(lock) {
        val file = read(context, key)
        val existing = file.tracks.find { it.id == track.id }
        val mergedCues = if (existing == null) {
            track.cues.sortedBy { it.from }
        } else {
            mergeCues(existing.cues, track.cues)
        }
        val mergedTrack = track.copy(
            cues = mergedCues,
            createdAt = existing?.createdAt ?: track.createdAt
        )
        val tracks = file.tracks.filterNot { it.id == track.id } + mergedTrack
        write(
            context, key,
            file.copy(bvid = bvid, cid = cid, title = mergeTitle(file.title, videoTitle), tracks = tracks)
        )
        mergedCues.size - (existing?.cues?.size ?: 0)
    }

    /** 合并：保留已有 cues 原样，只追加与已有内容重叠较少的新 cues。 */
    private fun mergeCues(existing: List<SubtitleCue>, incoming: List<SubtitleCue>): List<SubtitleCue> {
        val result = ArrayList(existing.sortedBy { it.from })
        for (cue in incoming.sortedBy { it.from }) {
            val duration = (cue.to - cue.from).coerceAtLeast(0.01)
            val overlapped = result.any { e ->
                val inter = minOf(e.to, cue.to) - maxOf(e.from, cue.from)
                inter > 0 && inter / duration > 0.5
            }
            if (!overlapped) result.add(cue)
        }
        return result.sortedBy { it.from }
    }

    fun delete(context: Context, key: String, id: String) = synchronized(lock) {
        val file = read(context, key)
        write(context, key, file.copy(tracks = file.tracks.filterNot { it.id == id }))
    }

    /** 批量删除本地字幕轨；返回是否写入成功。 */
    fun deleteMany(context: Context, key: String, ids: Collection<String>): Boolean =
        synchronized(lock) {
            if (ids.isEmpty()) return true
            val file = read(context, key)
            write(context, key, file.copy(tracks = file.tracks.filterNot { it.id in ids }))
        }

    /** 替换某条本地字幕轨的完整 cues；轨不存在或写盘失败返回 false。 */
    fun updateCues(
        context: Context,
        key: String,
        id: String,
        cues: List<SubtitleCue>
    ): Boolean = synchronized(lock) {
        val file = read(context, key)
        if (file.tracks.none { it.id == id }) {
            false
        } else {
            val updated = file.tracks.map { if (it.id == id) it.copy(cues = cues) else it }
            write(context, key, file.copy(tracks = updated))
        }
    }

    /**
     * 清理已移除的 Vosk 引擎留下的数据：
     * 1) 本地字幕文件里 kind/engine 为 vosk 的轨；
     * 2) 已下载的 Vosk 模型目录（getExternalFilesDir("vosk_models")）。
     * 返回删除的字幕轨数。幂等，可在启动时调用。
     */
    fun purgeLegacyVosk(context: Context): Int {
        var removed = 0
        synchronized(lock) {
            val files = dir(context).listFiles { f -> f.isFile && f.name.endsWith(".json") }
                ?: emptyArray()
            for (f in files) {
                val key = f.name.removeSuffix(".json")
                val data = read(context, key)
                val kept = data.tracks.filterNot { it.kind == LEGACY_VOSK_KIND || it.engine == LEGACY_VOSK_KIND }
                val count = data.tracks.size - kept.size
                if (count > 0) {
                    removed += count
                    write(context, key, data.copy(tracks = kept))
                }
            }
        }
        runCatching {
            val modelDir = context.getExternalFilesDir(LEGACY_VOSK_MODEL_DIR)
                ?: File(context.filesDir, LEGACY_VOSK_MODEL_DIR)
            if (modelDir.isDirectory) modelDir.deleteRecursively()
        }
        if (removed > 0) Log.i(TAG, "已清理 Vosk 字幕轨 $removed 条")
        return removed
    }

    /**
     * 本地字幕轨的稳定 lan 键（[SubtitlePreferenceManager] 的恢复键），
     * 需跨重启稳定且不与在线轨冲突。
     */
    fun lanFor(track: LocalSubtitleTrack): String = when {
        track.kind == LOCAL_SUBTITLE_KIND_IMPORT -> "local_import_${track.id}"
        // 在线字幕（AI / CC）的本地镜像：与在线轨的 lan（如 ai-zh）区分开，偏好键互不覆盖
        track.kind == LOCAL_SUBTITLE_KIND_ONLINE -> "local_online_${track.lang}_${track.id}"
        else ->
            "local_${track.effectiveEngineId().ifBlank { "unknown" }}_${track.lang}_${track.modelName}" +
                realtimeSuffix(track)
    }

    /** 实时识别结果保存成本地字幕轨后的 lan 键（用于下次进入时直接恢复该字幕）。 */
    fun realtimeLan(engineId: String, lang: String, modelName: String): String =
        lanFor(
            LocalSubtitleTrack(
                kind = LOCAL_SUBTITLE_KIND_ASR,
                lang = lang,
                modelName = modelName,
                engine = engineId,
                mode = LOCAL_SUBTITLE_MODE_REALTIME
            )
        )

    /** 映射成本地字幕轨，供字幕菜单展示与选择。 */
    fun toSubtitleTrack(key: String, track: LocalSubtitleTrack): SubtitleTrack = SubtitleTrack(
        id = track.id.hashCode().toLong(),
        lan = lanFor(track),
        lanDoc = track.title,
        subtitleUrl = "",
        type = 2,
        isLocal = true,
        localSource = track.kind,
        localId = track.id,
        localKey = key,
        localMode = track.effectiveMode()
    )

    /** 实时识别的轨用不同的偏好键，避免与离线轨互相顶掉选择。 */
    private fun realtimeSuffix(track: LocalSubtitleTrack): String =
        if (track.effectiveMode() == LOCAL_SUBTITLE_MODE_REALTIME) "_realtime" else ""

    private fun dir(context: Context): File =
        context.getExternalFilesDir(DIR_NAME) ?: File(context.filesDir, DIR_NAME)

    private fun file(context: Context, key: String): File = File(dir(context), "$key.json")

    private fun read(context: Context, key: String): LocalSubtitleFile {
        val f = file(context, key)
        if (!f.isFile) return LocalSubtitleFile()
        return try {
            gson.fromJson(f.readText(Charsets.UTF_8), LocalSubtitleFile::class.java)
                ?: LocalSubtitleFile()
        } catch (e: Exception) {
            Log.e(TAG, "读取本地字幕失败: ${f.absolutePath}", e)
            LocalSubtitleFile()
        }
    }

    private fun write(context: Context, key: String, data: LocalSubtitleFile): Boolean {
        val f = file(context, key)
        // 字幕全部删除后自动退出视频词典列表（有字幕才谈得上加入）
        val payload = if (data.tracks.isEmpty()) data.copy(inDictionary = false) else data
        return try {
            f.parentFile?.mkdirs()
            val tmp = File.createTempFile("$key-", ".tmp", f.parentFile)
            tmp.writeText(gson.toJson(payload), Charsets.UTF_8)
            if (f.exists() && !f.delete()) {
                Log.w(TAG, "删除旧本地字幕文件失败: ${f.absolutePath}")
            }
            if (!tmp.renameTo(f)) {
                tmp.copyTo(f, overwrite = true)
                tmp.delete()
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "写入本地字幕失败: ${f.absolutePath}", e)
            false
        }
    }
}
