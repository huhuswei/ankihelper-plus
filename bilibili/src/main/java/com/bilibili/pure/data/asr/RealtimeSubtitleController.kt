package com.bilibili.pure.data.asr

import android.content.Context
import android.util.Log
import com.bilibili.pure.R
import com.bilibili.pure.data.asr.engine.AsrEngineRegistry
import com.bilibili.pure.data.asr.engine.AsrWord
import com.bilibili.pure.data.model.SubtitleCue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 实时字幕：进入视频后用流式识别把**整集**字幕补齐，边识别边上屏并增量保存。
 *
 * 行为要点：
 * - 只识别「还没有字幕的区间」：已保存的实时字幕先导入，缺失的部分才重新识别，
 *   全部补齐后回调 [onCompleted]（由上层保存并提示）；
 * - **不依赖播放进度**：暂停、拖动进度都不影响识别继续（只有退出播放页才停止）；
 * - 识别结果按句成条（引擎内部按静默分组 + 标点断句），逐条交给上层展示与保存。
 */
class RealtimeSubtitleController(
    private val context: Context,
    private val scope: CoroutineScope,
    /** 新增字幕条（已带视频绝对时间）。 */
    private val onCues: (newCues: List<SubtitleCue>) -> Unit,
    /** 运行状态/错误提示；null 表示正常。 */
    private val onStatus: (message: String?) -> Unit,
    /** 整集补齐完成（正常结束，非取消）。 */
    private val onCompleted: () -> Unit
) {

    private var job: Job? = null
    private var running = false

    val isRunning: Boolean get() = running

    /**
     * @param existingCues 已保存的实时字幕（会先导入，只补缺失区间）
     * @param startPositionSec 当前播放位置（时长未知时的兜底起点）
     * @param durationSec 视频总时长（秒；<=0 表示未知）
     */
    fun start(
        engineId: String,
        modelName: String,
        source: AudioSource,
        cacheKey: String,
        existingCues: List<SubtitleCue>,
        startPositionSec: Double,
        durationSec: Double
    ) {
        if (running) return
        running = true
        job = scope.launch(Dispatchers.Default) {
            try {
                runAll(engineId, modelName, source, cacheKey, existingCues, startPositionSec, durationSec)
                onCompleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "实时字幕失败", e)
                onStatus(e.message ?: context.getString(R.string.str_rt_recognition_failed))
            } finally {
                running = false
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        running = false
    }

    private suspend fun runAll(
        engineId: String,
        modelName: String,
        source: AudioSource,
        cacheKey: String,
        existingCues: List<SubtitleCue>,
        startPositionSec: Double,
        durationSec: Double
    ) {
        val engine = AsrEngineRegistry.engine(engineId)
            ?: throw IllegalStateException(
                context.getString(R.string.str_rt_engine_unavailable, engineId)
            )
        val model = engine.model(modelName)
            ?: throw IllegalStateException(context.getString(R.string.str_rt_model_not_configured))
        if (!engine.isReady(context, model.id)) {
            throw IllegalStateException(
                context.getString(R.string.str_rt_model_not_downloaded, model.displayName)
            )
        }
        onStatus(null)

        val ranges = missingRanges(existingCues, startPositionSec, durationSec)
        Log.d(TAG, "待识别区间: ${ranges.size} 段 $ranges")
        if (ranges.isEmpty()) {
            Log.d(TAG, "已有字幕已覆盖整集，无需识别")
            return
        }
        val pipeline = AudioPcmPipeline(context)
        for ((rangeStart, rangeEnd) in ranges) {
            runRange(pipeline, engine, model, source, cacheKey, rangeStart, rangeEnd)
        }
    }

    /** 识别一个区间：新建会话（含流首静音预热），从头到尾按识别速度跑完，不做播放节流。 */
    private suspend fun runRange(
        pipeline: AudioPcmPipeline,
        engine: com.bilibili.pure.data.asr.engine.AsrEngine,
        model: com.bilibili.pure.data.asr.engine.AsrModelInfo,
        source: AudioSource,
        cacheKey: String,
        rangeStartSec: Double,
        rangeEndSec: Double
    ) {
        var anchorSec = -1.0
        var session: com.bilibili.pure.data.asr.engine.AsrSession? = null
        try {
            pipeline.pcmRangeStream(
                source = source,
                cacheKey = cacheKey,
                fromSec = rangeStartSec,
                toSec = rangeEndSec,
                padSec = 0.5
            ) { progress ->
                if (anchorSec < 0 && progress.anchorMs > 0) {
                    anchorSec = progress.anchorMs / 1000.0
                }
            }.collect { chunk ->
                val active = session ?: engine.createSession(context, model.id).also { session = it }
                val words = active.accept(chunk)
                if (words.isNotEmpty()) {
                    val cues = cuesFrom(words, anchorSec.coerceAtLeast(0.0), model.lang)
                    if (cues.isNotEmpty()) onCues(cues)
                }
            }
            val tail = session?.finish().orEmpty()
            if (tail.isNotEmpty()) {
                val cues = cuesFrom(tail, anchorSec.coerceAtLeast(0.0), model.lang)
                if (cues.isNotEmpty()) onCues(cues)
            }
        } finally {
            runCatching { session?.close() }
        }
    }

    /**
     * 计算需要识别的区间：以已保存字幕的覆盖范围为准，
     * 小于 [BRIDGE_GAP_SEC] 的空隙视为「已覆盖」（多半是静音），只补真正缺失的段落。
     */
    private fun missingRanges(
        existingCues: List<SubtitleCue>,
        startPositionSec: Double,
        durationSec: Double
    ): List<Pair<Double, Double>> {
        val end = if (durationSec > 0) durationSec else DAY_SECONDS
        val cues = existingCues.sortedBy { it.from }
        if (cues.isEmpty()) {
            val from = when {
                durationSec > 0 && startPositionSec > 0 -> 0.0 // 补全整集（含已播过的部分）
                else -> startPositionSec.coerceAtLeast(0.0)
            }
            return listOf(from to end)
        }

        val ranges = ArrayList<Pair<Double, Double>>()
        var cursor = 0.0
        for (cue in cues) {
            if (cue.from - cursor >= BRIDGE_GAP_SEC) ranges.add(cursor to cue.from)
            cursor = maxOf(cursor, cue.to)
        }
        if (end - cursor >= BRIDGE_GAP_SEC) ranges.add(cursor to end)
        return ranges.filter { it.second - it.first > 0.5 }
    }

    /** 词 → 字幕条：时间戳加上 anchor 转成视频绝对时间。 */
    private fun cuesFrom(words: List<AsrWord>, anchorSec: Double, lang: String): List<SubtitleCue> {
        if (words.isEmpty()) return emptyList()
        val shifted = words.map {
            it.copy(startSec = it.startSec + anchorSec, endSec = it.endSec + anchorSec)
        }
        return SubtitleCueBuilder.build(shifted, lang)
    }

    companion object {
        private const val TAG = "RealtimeSubtitle"

        /** 缺失区间小于该秒数视为静音，不单独再识别（避免为每句话之间的小空隙建会话）。 */
        private const val BRIDGE_GAP_SEC = 5.0

        private const val DAY_SECONDS = 24.0 * 3600.0
    }
}
