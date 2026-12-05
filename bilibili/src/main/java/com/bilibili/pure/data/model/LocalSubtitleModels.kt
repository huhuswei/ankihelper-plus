package com.bilibili.pure.data.model

/** 本地字幕来源：已注册 ASR 引擎（如 sherpa-onnx）识别生成。 */
const val LOCAL_SUBTITLE_KIND_ASR = "asr"

/** 本地字幕来源：导入的 srt/vtt 文件。 */
const val LOCAL_SUBTITLE_KIND_IMPORT = "import"

/** 本地字幕来源：用户在播放页选择过的在线字幕（AI / UP 主 CC）自动下载保存。 */
const val LOCAL_SUBTITLE_KIND_ONLINE = "online"

/** 是否为「语音识别生成」的字幕（可重识别）。 */
fun isRecognizedSubtitleSource(kind: String): Boolean = kind == LOCAL_SUBTITLE_KIND_ASR

/** 生成方式：离线整段识别生成。 */
const val LOCAL_SUBTITLE_MODE_OFFLINE = "offline"

/** 生成方式：播放时实时识别生成。 */
const val LOCAL_SUBTITLE_MODE_REALTIME = "realtime"

/** 一个视频（bvid+cid）的全部本地字幕，持久化为一个 JSON 文件。 */
data class LocalSubtitleFile(
    val version: Int = 1,
    val bvid: String = "",
    val cid: Long = 0,
    /** 视频标题（播放页知道后写回，旧数据为空）。 */
    val title: String = "",
    /** 是否加入「视频词典」的整理列表（跟读面板里勾选，默认不加入）。 */
    val inDictionary: Boolean = false,
    val tracks: List<LocalSubtitleTrack> = emptyList()
)

/** 一条本地字幕轨（语音识别生成或导入），cues 即完整字幕内容。 */
data class LocalSubtitleTrack(
    val id: String = "",
    val kind: String = LOCAL_SUBTITLE_KIND_ASR,
    val lang: String = "",
    val title: String = "",
    val modelName: String = "",
    val sourceFileName: String = "",
    val createdAt: Long = 0L,
    val cues: List<SubtitleCue> = emptyList(),
    /** 生成该轨的 ASR 引擎 id（如 "sherpa_onnx"）；旧数据为空。 */
    val engine: String = "",
    /** 生成方式：offline（离线整段）/ realtime（播放时实时）；旧数据为空，按离线处理。 */
    val mode: String = "",
    /** 实时识别是否已把整集补齐（完成后不再重复识别、也不再提示完成）。 */
    val completed: Boolean = false
)

/** 实际引擎 id：旧数据（无 engine 字段）为空。 */
fun LocalSubtitleTrack.effectiveEngineId(): String = engine

/** 实际生成方式：旧数据按离线处理。 */
fun LocalSubtitleTrack.effectiveMode(): String =
    if (mode == LOCAL_SUBTITLE_MODE_REALTIME) LOCAL_SUBTITLE_MODE_REALTIME
    else LOCAL_SUBTITLE_MODE_OFFLINE
