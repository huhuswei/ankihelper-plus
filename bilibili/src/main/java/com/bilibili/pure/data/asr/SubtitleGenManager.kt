package com.bilibili.pure.data.asr

import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.bilibili.pure.R
import com.bilibili.pure.data.asr.engine.AsrEngineRegistry
import com.bilibili.pure.data.asr.engine.AsrEngineUnavailableException
import com.bilibili.pure.data.asr.engine.AsrModelNotReadyException
import com.bilibili.pure.data.asr.engine.AsrWord
import com.bilibili.pure.data.asr.engine.MissingAsrModel
import com.bilibili.pure.data.local.LocalSubtitleStore
import com.bilibili.pure.data.model.LOCAL_SUBTITLE_KIND_ASR
import com.bilibili.pure.data.model.LOCAL_SUBTITLE_MODE_OFFLINE
import com.bilibili.pure.data.model.LocalSubtitleTrack
import com.bilibili.pure.util.shortenModelDisplayName
import com.bilibili.pure.data.repository.BilibiliRepository
import com.bilibili.pure.util.SubtitleParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * 字幕生成任务编排（单任务串行）。
 *
 * 流程：模型就绪 -> 下载/读取音频 -> 解码+识别 -> 切句 -> 落盘本地字幕。
 * 任务跑在自己的 IO 协程里并通过 [SubtitleGenService] 前台化，退出播放页/锁屏继续；
 * UI 只观察 [activeJob]/[events]。
 */
class SubtitleGenManager private constructor(private val context: Context) {

    data class Request(
        val key: String,
        val bvid: String,
        val cid: Long,
        val title: String,
        /** 引擎内的模型 id（lang 由模型信息派生）。 */
        val modelName: String,
        val source: AudioSource,
        /** ASR 引擎 id（由宿主注册，如 sherpa_onnx）。 */
        val engineId: String
    )

    /** 逐句重识别请求：只识别 [fromSec, toSec] 附近的音频。 */
    data class PatchRequest(
        val key: String,
        val bvid: String,
        val cid: Long,
        /** 该字幕轨生成时使用的模型 id。 */
        val modelName: String,
        val source: AudioSource,
        val fromSec: Double,
        val toSec: Double,
        val engineId: String
    )

    data class PatchState(val percent: Int, val message: String)

    sealed interface PatchEvent {
        data class Recognized(
            val key: String,
            val text: String,
            val fromSec: Double,
            val toSec: Double
        ) : PatchEvent

        data class Failed(val key: String, val message: String) : PatchEvent
        data class Cancelled(val key: String) : PatchEvent
    }

    enum class Phase { PREPARING, DOWNLOADING_MODEL, DOWNLOADING_AUDIO, DECODING, SAVING }

    data class JobState(val phase: Phase, val percent: Int, val message: String)

    sealed interface Event {
        data class Completed(
            val key: String,
            val bvid: String,
            val cid: Long,
            val trackId: String,
            val cueCount: Int
        ) : Event

        data class Failed(
            val key: String,
            val message: String,
            /** 模型未下载时携带，供 UI 提示并跳转宿主设置页。 */
            val missingModel: MissingAsrModel? = null
        ) : Event

        data class Cancelled(val key: String) : Event
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeJob = MutableStateFlow<Pair<Request, JobState>?>(null)
    val activeJob: StateFlow<Pair<Request, JobState>?> = _activeJob.asStateFlow()

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 8)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    private val _patchState = MutableStateFlow<PatchState?>(null)
    val patchState: StateFlow<PatchState?> = _patchState.asStateFlow()

    private val _patchEvents = MutableSharedFlow<PatchEvent>(extraBufferCapacity = 8)
    val patchEvents: SharedFlow<PatchEvent> = _patchEvents.asSharedFlow()

    /** 全量生成与逐句重识别互斥（同一时刻只允许一个任务）。 */
    private val taskMutex = Mutex()

    private var fullJob: Job? = null
    private var patchJob: Job? = null

    fun isRunning(): Boolean = fullJob?.isActive == true || patchJob?.isActive == true

    /** 启动全量生成；已有任务进行中返回 false。 */
    fun start(request: Request): Boolean {
        if (!taskMutex.tryLock()) return false
        _activeJob.value = request to JobState(
            Phase.PREPARING, 0, context.getString(R.string.str_gen_preparing_recognition)
        )
        fullJob = scope.launch {
            try {
                run(request)
            } finally {
                taskMutex.unlock()
            }
        }
        runCatching { SubtitleGenService.start(context) }
        return true
    }

    /** 启动逐句重识别；已有任务进行中返回 false。 */
    fun startPatch(request: PatchRequest): Boolean {
        if (!taskMutex.tryLock()) return false
        updatePatch(0, context.getString(R.string.str_gen_preparing_rerecognition))
        patchJob = scope.launch {
            try {
                runPatch(request)
            } catch (e: CancellationException) {
                _patchEvents.tryEmit(PatchEvent.Cancelled(request.key))
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "重识别失败: ${request.key}", e)
                _patchEvents.tryEmit(
                    PatchEvent.Failed(
                        request.key,
                        e.message ?: context.getString(R.string.str_gen_rerecognition_failed)
                    )
                )
            } finally {
                _patchState.value = null
                taskMutex.unlock()
            }
        }
        return true
    }

    fun cancel() {
        fullJob?.cancel()
    }

    fun cancelPatch() {
        patchJob?.cancel()
    }

    private fun updatePatch(percent: Int, message: String) {
        _patchState.value = PatchState(percent.coerceIn(0, 100), message)
    }

    private fun update(request: Request, phase: Phase, percent: Int, message: String) {
        _activeJob.value = request to JobState(phase, percent.coerceIn(0, 100), message)
    }

    private suspend fun run(request: Request) {
        val wakeLock = acquireWakeLock()
        try {
            update(request, Phase.PREPARING, 1, context.getString(R.string.str_gen_preparing_recognition))
            val engine = AsrEngineRegistry.engine(request.engineId)
                ?: throw AsrEngineUnavailableException(request.engineId)
            val info = engine.model(request.modelName)
                ?: throw IOException(
                    context.getString(R.string.str_gen_asr_model_not_configured, request.modelName)
                )
            engine.ensureModel(context, info.id) { percent, _, _ ->
                update(
                    request, Phase.DOWNLOADING_MODEL, 2 + percent * 13 / 100,
                    context.getString(R.string.str_gen_downloading_model, percent)
                )
            }

            val session = withContext(Dispatchers.Default) {
                engine.createSession(context, info.id)
            }
            val words = ArrayList<AsrWord>()
            // 音频流第一个输出 buffer 的 PTS：ASR 时间戳相对解码流起点，
            // 若音频轨不是从 0 开始（本地视频/带 edit list 的封装），必须整体平移到视频时间轴
            var anchorSec = 0.0
            try {
                update(request, Phase.DOWNLOADING_AUDIO, 15, context.getString(R.string.str_gen_getting_audio))
                collectPcm(
                    request,
                    keepCache = true,
                    onAnchor = { if (it > 0.0) anchorSec = it }
                ) { chunk ->
                    words.addAll(session.accept(chunk))
                }
                words.addAll(session.finish())
            } finally {
                session.close()
            }

            if (words.isEmpty()) throw IOException(context.getString(R.string.str_gen_no_speech_recognized))
            update(request, Phase.SAVING, 99, context.getString(R.string.str_gen_saving_subtitle))
            if (anchorSec > 0.001) {
                Log.i(TAG, "音频起点 ${anchorSec}s，字幕时间整体平移")
            }
            val timedWords = if (anchorSec > 0.001) {
                words.map {
                    it.copy(
                        startSec = it.startSec + anchorSec,
                        endSec = it.endSec + anchorSec
                    )
                }
            } else {
                words
            }
            val cues = SubtitleCueBuilder.build(timedWords, info.lang)
            if (cues.isEmpty()) throw IOException(context.getString(R.string.str_gen_no_speech_recognized))

            val track = LocalSubtitleTrack(
                // 同一引擎+同一模型固定同一个 id：重新生成覆盖旧轨而不是新增
                id = "${engine.id}_${info.id}",
                kind = LOCAL_SUBTITLE_KIND_ASR,
                lang = info.lang,
                // 标题里不带体积说明，否则字幕菜单里显示不全
                title = context.getString(
                    R.string.str_gen_local_recognition,
                    shortenModelDisplayName(info.displayName)
                ),
                modelName = info.id,
                createdAt = System.currentTimeMillis(),
                cues = cues,
                engine = engine.id,
                mode = LOCAL_SUBTITLE_MODE_OFFLINE
            )
            LocalSubtitleStore.upsertGenerated(
                context, request.key, request.bvid, request.cid, track,
                videoTitle = request.title
            )
            // 音频缓存留给逐句重识别复用（按缓存上限淘汰，见 AudioPcmPipeline.trimToLimit）
            Log.d(TAG, "生成完成: key=${request.key} engine=${engine.id} cues=${cues.size}")
            _events.emit(
                Event.Completed(request.key, request.bvid, request.cid, track.id, cues.size)
            )
        } catch (e: CancellationException) {
            _events.tryEmit(Event.Cancelled(request.key))
            throw e
        } catch (e: AsrModelNotReadyException) {
            val eng = AsrEngineRegistry.engine(e.engineId)
            val model = eng?.model(e.modelId)
            Log.e(TAG, "模型未就绪: ${e.engineId}/${e.modelId}")
            _events.tryEmit(
                Event.Failed(
                    request.key,
                    context.getString(
                        R.string.str_gen_asr_model_not_downloaded,
                        model?.displayName ?: e.modelId
                    ),
                    MissingAsrModel(
                        engineId = e.engineId,
                        engineName = eng?.displayName ?: e.engineId,
                        modelId = e.modelId,
                        modelName = model?.displayName ?: e.modelId
                    )
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "生成失败: ${request.key}", e)
            _events.tryEmit(
                Event.Failed(
                    request.key,
                    e.message ?: context.getString(R.string.str_gen_subtitle_gen_failed)
                )
            )
        } finally {
            _activeJob.value = null
            releaseWakeLock(wakeLock)
        }
    }

    /** 收集 PCM：下载/解码在 IO，识别（onChunk）放到 Default；403/404 时刷新音频地址重试一次。 */
    private suspend fun collectPcm(
        request: Request,
        keepCache: Boolean,
        onAnchor: (Double) -> Unit = {},
        onChunk: suspend (ShortArray) -> Unit
    ) {
        val pipeline = AudioPcmPipeline(context)
        var emitted = false
        suspend fun collect(source: AudioSource) {
            withContext(Dispatchers.Default) {
                pipeline.pcmStream(
                    source = source,
                    cacheKey = request.key,
                    keepCache = keepCache,
                    onProgress = { progress ->
                        when (progress.phase) {
                            PcmPhase.DOWNLOADING -> update(
                                request, Phase.DOWNLOADING_AUDIO,
                                15 + (progress.fraction * 20).toInt(),
                                context.getString(
                                    R.string.str_gen_downloading_audio,
                                    (progress.fraction * 100).toInt()
                                )
                            )
                            PcmPhase.DECODING -> {
                                if (progress.anchorMs > 0) onAnchor(progress.anchorMs / 1000.0)
                                update(
                                    request, Phase.DECODING,
                                    35 + (progress.fraction * 63).toInt(),
                                    context.getString(
                                        R.string.str_gen_recognizing,
                                        (progress.fraction * 100).toInt()
                                    )
                                )
                            }
                        }
                    }
                ).collect { chunk ->
                    emitted = true
                    onChunk(chunk)
                }
            }
        }

        try {
            collect(request.source)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 只有整段都没开始识别时重试才安全（否则会重复喂词）
            val code = e.causeChain().filterIsInstance<AudioDownloadHttpException>().firstOrNull()?.code
            if (emitted || (code != 403 && code != 404) || request.bvid.isBlank()) throw e
            Log.w(TAG, "音频地址失效(HTTP $code)，刷新后重试")
            val fresh = refreshAudioSource(request.bvid, request.cid) ?: throw e
            update(request, Phase.DOWNLOADING_AUDIO, 15, context.getString(R.string.str_gen_refetching_audio))
            collect(fresh)
        }
    }

    /**
     * 逐句重识别：只解码该句附近音频（缓存优先），复用当前语言模型识别并过滤到句范围内。
     * 只 emit 结果，不写库（文本可能被用户编辑后再保存）。
     */
    private suspend fun runPatch(request: PatchRequest) {
        val engine = AsrEngineRegistry.engine(request.engineId)
            ?: throw AsrEngineUnavailableException(request.engineId)
        val info = engine.model(request.modelName)
            ?: throw IOException(
                context.getString(R.string.str_gen_asr_model_not_configured_alt, request.modelName)
            )
        if (!engine.isReady(context, info.id)) {
            throw IOException(context.getString(R.string.str_gen_asr_model_not_downloaded_regen))
        }
        val pipeline = AudioPcmPipeline(context)
        val session = withContext(Dispatchers.Default) { engine.createSession(context, info.id) }
        val words = ArrayList<AsrWord>()
        var anchorSec = 0.0
        var emitted = false

        suspend fun collect(source: AudioSource) {
            withContext(Dispatchers.Default) {
                pipeline.pcmRangeStream(
                    source, request.key, request.fromSec, request.toSec
                ) { progress ->
                    when (progress.phase) {
                        PcmPhase.DOWNLOADING -> updatePatch(
                            (progress.fraction * 20).toInt(),
                            context.getString(
                                R.string.str_gen_downloading_audio,
                                (progress.fraction * 100).toInt()
                            )
                        )
                        PcmPhase.DECODING -> {
                            if (progress.anchorMs > 0) anchorSec = progress.anchorMs / 1000.0
                            updatePatch(
                                20 + (progress.fraction * 70).toInt(),
                                context.getString(
                                    R.string.str_gen_recognizing,
                                    (progress.fraction * 100).toInt()
                                )
                            )
                        }
                    }
                }.collect { chunk ->
                    emitted = true
                    words.addAll(session.accept(chunk))
                }
            }
        }

        try {
            try {
                collect(request.source)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = e.causeChain().filterIsInstance<AudioDownloadHttpException>().firstOrNull()?.code
                if (emitted || (code != 403 && code != 404) || request.bvid.isBlank()) throw e
                Log.w(TAG, "重识别音频地址失效(HTTP $code)，刷新后重试")
                val fresh = refreshAudioSource(request.bvid, request.cid) ?: throw e
                updatePatch(5, context.getString(R.string.str_gen_refetching_audio))
                collect(fresh)
            }
            words.addAll(session.finish())
        } finally {
            session.close()
        }

        if (words.isEmpty()) throw IOException(context.getString(R.string.str_gen_no_content_retry))
        // 词时间戳相对解码流起点；用 anchor 换算成绝对时间后过滤到本句范围
        // 词时间戳相对解码流起点；正常情况 anchorSec 就是该起点，取不到就按 0 处理
        val base = anchorSec
        val filtered = words.filter { word ->
            val mid = base + (word.startSec + word.endSec) / 2
            mid in (request.fromSec - 1.0)..(request.toSec + 1.0)
        }
        if (filtered.isEmpty()) throw IOException(context.getString(R.string.str_gen_no_content_retry))
        val text = SubtitleParser.capitalizeSentence(
            SubtitleParser.joinRecognizedWords(filtered.map { it.word })
        )
        if (text.isBlank()) throw IOException(context.getString(R.string.str_gen_no_content_retry))
        updatePatch(98, context.getString(R.string.str_gen_recognition_complete))
        _patchEvents.emit(
            PatchEvent.Recognized(request.key, text, request.fromSec, request.toSec)
        )
    }

    private suspend fun refreshAudioSource(bvid: String, cid: Long): AudioSource? {
        val audio = BilibiliRepository().getDashAudioStream(bvid, cid).getOrNull() ?: return null
        return AudioSource.Remote(audio.getUrl(), audio.getBackupUrls())
    }

    private fun Throwable.causeChain(): List<Throwable> {
        val chain = ArrayList<Throwable>()
        var current: Throwable? = this
        while (current != null && chain.size < 8) {
            chain.add(current)
            current = current.cause?.takeIf { it !== current }
        }
        return chain
    }

    private fun acquireWakeLock(): PowerManager.WakeLock? = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(WAKELOCK_TIMEOUT_MS)
        }
    } catch (e: Exception) {
        Log.w(TAG, "获取 WakeLock 失败", e)
        null
    }

    private fun releaseWakeLock(lock: PowerManager.WakeLock?) {
        runCatching { if (lock?.isHeld == true) lock.release() }
    }

    companion object {
        private const val TAG = "SubtitleGenManager"
        private const val WAKELOCK_TAG = "bilibili:subtitle_gen"
        private const val WAKELOCK_TIMEOUT_MS = 2 * 60 * 60 * 1000L

        @Volatile
        private var instance: SubtitleGenManager? = null

        fun getInstance(context: Context): SubtitleGenManager =
            instance ?: synchronized(this) {
                instance ?: SubtitleGenManager(context.applicationContext).also { instance = it }
            }
    }
}
