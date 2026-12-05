package com.bilibili.pure.data.asr.engine

import android.content.Context
import com.bilibili.pure.BilibiliApp
import com.bilibili.pure.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.Closeable
import java.io.IOException

/** 识别出的一个词/字及其时间戳（秒，相对音频流起点）。 */
data class AsrWord(
    val word: String,
    val startSec: Double,
    val endSec: Double,
    val conf: Double = 0.0
)

/** 引擎内的一个可选模型。 */
data class AsrModelInfo(
    /** 引擎内唯一 id（持久化进 LocalSubtitleTrack.modelName）。 */
    val id: String,
    val engineId: String,
    val lang: String,
    val displayName: String,
    val sizeBytes: Long = 0L,
    val extractedBytes: Long = 0L,
    /** true: 生成任务可自动下载；false: 需先去宿主设置页下载（如 sherpa）。 */
    val autoDownload: Boolean = false,
    /**
     * true=流式（可边喂边出字，能用于实时字幕）；
     * false=离线模型（攒够音频才解码，只能用于生成字幕与逐句重识别）。
     */
    val streaming: Boolean = true
)

/** 宿主引擎上报的模型下载进度（bilibili 侧展示用）。 */
data class AsrModelDownloadState(
    val engineId: String,
    val modelId: String,
    val percent: Int,
    val message: String
)

/** 单次识别会话。非线程安全：accept/finish/close 必须串行调用。 */
interface AsrSession : Closeable {
    /** 喂一块 16kHz 单声道 PCM16；返回本次新识别出的词（通常为空，端点时返回整段）。 */
    fun accept(pcm: ShortArray, length: Int = pcm.size): List<AsrWord>

    /** 音频结束，返回最后一段的词。 */
    fun finish(): List<AsrWord>

    override fun close()
}

/**
 * 离线 ASR 引擎接口。由宿主 app 注册实现（如 sherpa-onnx），
 * 实现类与模型可完全留在宿主侧。
 */
interface AsrEngine {
    val id: String
    val displayName: String

    fun models(): List<AsrModelInfo>
    fun model(modelId: String): AsrModelInfo?
    fun defaultModel(lang: String): AsrModelInfo?
    fun isReady(context: Context, modelId: String): Boolean

    /** 加载模型并创建识别会话（可能耗时数秒、占用数百 MB），调用方须在后台线程调用。 */
    suspend fun createSession(context: Context, modelId: String): AsrSession

    /**
     * 生成流程用：确保模型可用。默认只检查就绪并在缺失时抛
     * [AsrModelNotReadyException]；支持自动下载的引擎可覆盖为下载。
     */
    suspend fun ensureModel(
        context: Context,
        modelId: String,
        onProgress: (percent: Int, downloaded: Long, total: Long) -> Unit = { _, _, _ -> }
    ) {
        if (!isReady(context, modelId)) throw AsrModelNotReadyException(id, modelId)
    }
}

/** 模型未下载/未就绪（sherpa 等宿主引擎的默认行为）。 */
class AsrModelNotReadyException(val engineId: String, val modelId: String) :
    IOException(
        BilibiliApp.instance.getString(R.string.str_engine_model_not_downloaded, engineId, modelId)
    )

/** 引擎未注册（bilibili 单独运行或宿主未接入）。 */
class AsrEngineUnavailableException(val engineId: String) :
    IOException(
        BilibiliApp.instance.getString(R.string.str_engine_unavailable, engineId)
    )

/** 生成失败时携带的「缺哪个模型」信息，供 UI 提示并跳转宿主设置页。 */
data class MissingAsrModel(
    val engineId: String,
    val engineName: String,
    val modelId: String,
    val modelName: String
)

/** 引擎注册表：宿主在启动时注册识别引擎（如 sherpa-onnx）。 */
object AsrEngineRegistry {

    private val engines = LinkedHashMap<String, AsrEngine>()
    private val lock = Any()

    private val _modelsRevision = MutableStateFlow(0L)

    /** 模型增删/下载完成自增，供 UI 刷新「已下载」状态。 */
    val modelsRevision: StateFlow<Long> = _modelsRevision.asStateFlow()

    private val _downloadState = MutableStateFlow<AsrModelDownloadState?>(null)
    val downloadState: StateFlow<AsrModelDownloadState?> = _downloadState.asStateFlow()

    fun register(engine: AsrEngine) {
        synchronized(lock) { engines[engine.id] = engine }
        notifyModelsChanged()
    }

    fun unregister(engineId: String) {
        synchronized(lock) { engines.remove(engineId) }
        notifyModelsChanged()
    }

    /** 已注册引擎（按注册顺序）。 */
    fun engines(): List<AsrEngine> = synchronized(lock) { engines.values.toList() }

    fun engine(id: String): AsrEngine? = synchronized(lock) { engines[id] }

    fun model(engineId: String, modelId: String): AsrModelInfo? =
        engine(engineId)?.model(modelId)

    fun defaultModel(engineId: String, lang: String): AsrModelInfo? =
        engine(engineId)?.defaultModel(lang)

    fun isReady(context: Context, engineId: String, modelId: String): Boolean =
        engine(engineId)?.isReady(context, modelId) == true

    fun notifyModelsChanged() {
        _modelsRevision.value = System.currentTimeMillis()
    }

    /** 宿主引擎上报下载进度；传 null 表示当前没有下载。 */
    fun reportDownloadState(state: AsrModelDownloadState?) {
        _downloadState.value = state
    }
}
