package com.mmjang.ankihelper.data.ai.asr.sherpa

import android.content.Context
import android.util.Log
import com.bilibili.pure.data.asr.engine.AsrEngine
import com.bilibili.pure.data.asr.engine.AsrEngineRegistry
import com.bilibili.pure.data.asr.engine.AsrModelInfo
import com.bilibili.pure.data.asr.engine.AsrModelNotReadyException
import com.bilibili.pure.data.asr.engine.AsrSession
import com.bilibili.pure.data.asr.engine.AsrWord
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizerResult
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizerResult
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.VersionInfo
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * sherpa-onnx 流式识别引擎（宿主 app 实现并注册到 bilibili 的 [AsrEngineRegistry]）。
 *
 * 用 OnlineRecognizer（zipformer transducer）边喂 PCM 边解码；endpoint 触发一段结束，
 * 取该段 tokens + 时间戳转成通用 [AsrWord]（token→词：CJK 逐字、英文按 ▁/@@ 合并）。
 * 时间戳以「reset 时刻已喂样本数」为段基准换算成绝对时间（JNI 不回传 segment 起点）。
 */
object SherpaAsrEngine : AsrEngine {

    private const val TAG = "SherpaAsrEngine"

    override val id: String = SherpaModelManager.ENGINE_ID
    override val displayName: String = "sherpa-onnx"

    private val useCount = AtomicInteger(0)
    private val lock = Any()

    private var cached: OnlineRecognizer? = null
    private var cachedModelId: String? = null
    private var cachedOffline: OfflineRecognizer? = null
    private var cachedOfflineModelId: String? = null

    /** 应用启动时调用：JNI 可用才注册（不可用时静默跳过，不影响其它功能）。 */
    fun register() {
        val ok = runCatching {
            System.loadLibrary("sherpa-onnx-jni")
            Log.i(
                TAG,
                "sherpa-onnx ${VersionInfo.version} / onnxruntime ${VersionInfo.onnxruntimeVersion}"
            )
        }.isSuccess
        if (ok) {
            AsrEngineRegistry.register(this)
        } else {
            Log.e(TAG, "sherpa JNI 不可用，跳过注册")
        }
    }

    fun isModelInUse(): Boolean = useCount.get() > 0

    /** 释放缓存的 recognizer（删除模型/切换模型时调用）。 */
    fun release(modelId: String? = null) {
        synchronized(lock) {
            if (modelId == null || cachedModelId == modelId) {
                cached?.let { runCatching { it.release() } }
                cached = null
                cachedModelId = null
            }
            if (modelId == null || cachedOfflineModelId == modelId) {
                cachedOffline?.let { runCatching { it.release() } }
                cachedOffline = null
                cachedOfflineModelId = null
            }
        }
    }

    override fun models(): List<AsrModelInfo> = SherpaModelManager.asrModels().map { it.toInfo() }

    override fun model(modelId: String): AsrModelInfo? =
        SherpaModelManager.model(modelId)
            ?.takeIf { it.kind == SherpaModelManager.Kind.ASR }
            ?.toInfo()

    override fun defaultModel(lang: String): AsrModelInfo? =
        SherpaModelManager.defaultModel(lang)?.toInfo()

    override fun isReady(context: Context, modelId: String): Boolean =
        SherpaModelManager.isReady(context, modelId)

    override suspend fun createSession(context: Context, modelId: String): AsrSession {
        val model = SherpaModelManager.model(modelId)
            ?: throw IOException("未知的 sherpa 模型: $modelId")
        if (!SherpaModelManager.isReady(context, modelId)) {
            throw AsrModelNotReadyException(id, modelId)
        }
        // 离线模型（非流式 transducer，如 libriheavy / x-asr zh-en）：
        // 攒够音频再整段解码，不能边喂边出字，因此只用于「生成字幕」与「逐句重识别」。
        if (model.offline) {
            useCount.incrementAndGet()
            return SherpaOfflineSession(context.applicationContext, model, { loadOffline(context, model) }) {
                useCount.decrementAndGet()
            }
        }
        val recognizer = synchronized(lock) {
            val existing = cached
            if (existing != null && cachedModelId == modelId) {
                existing
            } else {
                existing?.let { runCatching { it.release() } }
                cached = null
                cachedModelId = null
                Log.i(TAG, "加载模型: $modelId")
                OnlineRecognizer(config = buildConfig(context, model)).also {
                    cached = it
                    cachedModelId = modelId
                }
            }
        }
        useCount.incrementAndGet()
        return SherpaStreamingSession(context.applicationContext, recognizer, model) {
            useCount.decrementAndGet()
        }
    }

    /** 离线模型缓存（一次只留一个，切换模型时释放）。 */
    private fun loadOffline(context: Context, model: SherpaModelManager.Model): OfflineRecognizer =
        synchronized(lock) {
            val existing = cachedOffline
            if (existing != null && cachedOfflineModelId == model.id) {
                existing
            } else {
                existing?.let { runCatching { it.release() } }
                cachedOffline = null
                cachedOfflineModelId = null
                Log.i(TAG, "加载离线模型: ${model.id}")
                // assetManager 必须为 null：模型是外部存储上的绝对路径时，
                // sherpa 会拒绝读取并直接 exit(-1)（"assetManager is NOT set to null" → 闪退）。
                // 见 https://github.com/k2-fsa/sherpa-onnx/issues/2562
                OfflineRecognizer(
                    assetManager = null,
                    config = buildOfflineConfig(context, model)
                ).also {
                    cachedOffline = it
                    cachedOfflineModelId = model.id
                }
            }
        }

    private fun buildConfig(context: Context, model: SherpaModelManager.Model): OnlineRecognizerConfig {
        val root = SherpaModelManager.modelRoot(context, model.id)
        fun path(name: String) = File(root, name).absolutePath
        return OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = path(model.encoder),
                    decoder = path(model.decoder),
                    joiner = path(model.joiner)
                ),
                tokens = path(model.tokens),
                numThreads = model.numThreads,
                provider = "cpu",
                modelType = model.modelType
            ),
            // 不用 sherpa 的 endpoint：不 reset 时它的 rule3（单段 20s 上限）会每块都触发，
            // 分组改由会话按词间静默自己做（见 SherpaStreamingSession）。
            endpointConfig = EndpointConfig(),
            enableEndpoint = false,
            decodingMethod = "greedy_search"
        )
    }

    /** 离线模型配置：transducer（encoder/decoder/joiner）或 SenseVoice（单文件）。
     *  说明：paraformer / whisper / moonshine 的 sherpa 导出都不返回 token 时间戳
     *  （实测 paraformer、distil-small.en whisper、moonshine base 均为 0 个时间戳），
     *  没有时间戳就无法生成字幕时间轴，因此不收录；SenseVoice 返回 token 时间戳。 */
    private fun buildOfflineConfig(
        context: Context,
        model: SherpaModelManager.Model
    ): OfflineRecognizerConfig {
        val root = SherpaModelManager.modelRoot(context, model.id)
        fun path(name: String) = File(root, name).absolutePath
        val modelConfig = when (model.family) {
            SherpaModelManager.Family.TRANSDUCER -> OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = path(model.encoder),
                    decoder = path(model.decoder),
                    joiner = path(model.joiner)
                ),
                tokens = path(model.tokens),
                numThreads = model.numThreads,
                provider = "cpu",
                modelType = ""
            )
            SherpaModelManager.Family.SENSE_VOICE -> OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = path(model.modelFile),
                    language = "auto",
                    useInverseTextNormalization = true
                ),
                tokens = path(model.tokens),
                numThreads = model.numThreads,
                provider = "cpu",
                modelType = ""
            )
        }
        return OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = modelConfig,
            decodingMethod = "greedy_search"
        )
    }

    private fun SherpaModelManager.Model.toInfo() = AsrModelInfo(
        id = id,
        engineId = SherpaModelManager.ENGINE_ID,
        lang = lang,
        displayName = displayName,
        sizeBytes = sizeBytes,
        extractedBytes = sizeBytes,
        autoDownload = false,
        streaming = !offline
    )
}

/**
 * 单次离线识别会话：accept 只缓存 PCM（离线模型不能增量出字），finish 时分窗解码。
 *
 * 分窗原因：这些离线模型都按短句训练，
 * 直接喂一小时音频既吃内存又掉准确率；窗口切点选在目标位置附近**能量最低**处，
 * 尽量落在停顿上，避免把词切断。
 */
private class SherpaOfflineSession(
    private val context: Context,
    private val model: SherpaModelManager.Model,
    private val recognizerProvider: () -> OfflineRecognizer,
    private val onClose: () -> Unit
) : AsrSession {

    private val chunks = ArrayList<ShortArray>()
    private var buffered = 0

    /** 已解码掉的样本数：作为词时间戳的基准（相对本会话音频流起点）。 */
    private var processed = 0
    private var closed = false

    /**
     * 攒够一个窗口就立刻解码：既避免把整段音频（长视频可上百 MB）留在内存里，
     * 也让生成进度能陆续产出结果。
     */
    override fun accept(pcm: ShortArray, length: Int): List<AsrWord> {
        if (length <= 0 || closed) return emptyList()
        val copy = ShortArray(length)
        pcm.copyInto(copy, 0, 0, length)
        chunks.add(copy)
        buffered += length

        val out = ArrayList<AsrWord>()
        while (buffered >= WINDOW_SAMPLES + CUT_SEARCH_SAMPLES) {
            val all = flatten()
            val cut = cutAtQuietest(all, 0, WINDOW_SAMPLES)
            out.addAll(decodeWindow(recognizerProvider(), all.copyOfRange(0, cut), processed.toDouble() / SAMPLE_RATE))
            processed += cut
            replaceBuffer(all, cut)
        }
        return out
    }

    override fun finish(): List<AsrWord> {
        if (closed) return emptyList()
        val out = ArrayList<AsrWord>()
        if (buffered > 0) {
            val all = flatten()
            out.addAll(decodeWindow(recognizerProvider(), all, processed.toDouble() / SAMPLE_RATE))
            processed += all.size
            chunks.clear()
            buffered = 0
        }
        return out
    }

    private fun flatten(): ShortArray {
        val all = ShortArray(buffered)
        var pos = 0
        for (c in chunks) {
            c.copyInto(all, pos)
            pos += c.size
        }
        return all
    }

    private fun replaceBuffer(all: ShortArray, cut: Int) {
        chunks.clear()
        if (cut < all.size) chunks.add(all.copyOfRange(cut, all.size))
        buffered = all.size - cut
    }

    /** 解码一个窗口并转成词；自带标点的模型（如 whisper）只断句、不再过标点模型。 */
    private fun decodeWindow(
        recognizer: OfflineRecognizer,
        window: ShortArray,
        offsetSec: Double
    ): List<AsrWord> {
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(FloatArray(window.size) { window[it] / 32768f }, SAMPLE_RATE)
            recognizer.decode(stream)
            val result = recognizer.getResult(stream)
            val words = tokensToWords(result.tokens, result.timestamps, offsetSec)
            when {
                words.isEmpty() -> emptyList()
                model.family == SherpaModelManager.Family.SENSE_VOICE ->
                    sentenceizeSenseVoice(result, result.tokens, words)
                else -> SherpaSentenceizer.sentenceize(
                    context, words, punctuate = !model.hasPunctuation
                )
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "离线解码失败: ${model.id} @${offsetSec}s", e)
            emptyList()
        } finally {
            runCatching { stream.release() }
        }
    }

    /**
     * SenseVoice 自带标点，直接用它的文本断句。
     * ITN 可能改变数字写法（如「九点」→「9点」），字符数对不上词表时
     * 退回按 token 拼出的原文，保证时间戳映射不串位。
     */
    private fun sentenceizeSenseVoice(
        result: OfflineRecognizerResult,
        tokens: Array<String>,
        words: List<AsrWord>
    ): List<AsrWord> {
        val wordsAlnum = words.sumOf { w -> w.word.count { it.isLetterOrDigit() } }
        val resultAlnum = result.text.count { it.isLetterOrDigit() }
        val punctuated = if (result.text.isNotBlank() && resultAlnum == wordsAlnum) {
            result.text
        } else {
            senseVoiceTokenText(tokens)
        }
        // SenseVoice 连续语音常常整段不出句号，仅按句末标点会得到十几秒的超长分片；
        // 这里再按词时间戳的时长/字数、明显停顿和逗号切开。
        return SherpaSentenceizer.splitSentences(
            words,
            punctuated,
            maxSegmentSec = 8.0,
            maxSegmentChars = if (SherpaSentenceizer.containsCjk(punctuated)) 24 else 72,
            // token 区间补齐后，这里的 gap 才是真空静音；0.5s 可避开 CTC 峰值的假间隔
            pauseSec = 0.5,
            clauseMinChars = 12,
            clauseMinSec = 3.0,
            // 首字时间戳落在字中间，整句往前让 80ms，避免字幕比声音晚出
            leadPadSec = 0.08
        ) ?: words
    }

    /** 按原始 token 顺序拼出带标点的文本（仅用于断句映射）。 */

    /** token + 时间戳拼成词：CJK 逐字，拉丁按 ▁/@@ 合并（与流式会话同一套规则）。 */
    private fun tokensToWords(
        tokens: Array<String>,
        timestamps: FloatArray,
        offsetSec: Double
    ): List<AsrWord> {
        // SenseVoice 的 CTC 时间戳是「峰值」不是词边界：必须用相邻 token 补齐成时间区间，
        // 否则每个字只占 60ms、字与字之间全是假停顿，断句会切在连续语音中间。
        if (model.family == SherpaModelManager.Family.SENSE_VOICE) {
            return senseVoiceTokensToWords(tokens, timestamps, offsetSec)
        }
        val out = ArrayList<AsrWord>()
        var word: StringBuilder? = null
        var wordStart = 0.0
        var wordLast = 0.0

        fun normalize(text: String): String =
            if (model.lowercaseLatin) SherpaSentenceizer.normalizeEnglish(text) else text

        fun flush() {
            val text = word?.toString()?.trim().orEmpty()
            word = null
            if (text.isEmpty()) return
            out.add(
                AsrWord(
                    word = normalize(text),
                    startSec = (wordStart + offsetSec).coerceAtLeast(0.0),
                    endSec = (wordLast + offsetSec + SherpaSentenceizer.FRAME_SEC)
                        .coerceAtLeast(wordStart + offsetSec),
                    conf = 0.0
                )
            )
        }

        for (i in tokens.indices) {
            val raw = tokens[i]
            if (raw.startsWith("<") && raw.endsWith(">")) continue
            val ts = offsetSec + (if (i < timestamps.size) timestamps[i].toDouble() else 0.0)
            val startsNewWord = raw.startsWith("▁") || raw.startsWith(" ") || raw.startsWith("\u2581")
            val piece = raw.removePrefix("▁").removePrefix("\u2581").trimStart().replace("@@", "")
            if (piece.isEmpty()) continue
            // SenseVoice 的标点单列成 token：句读标点只用于断句（见 tokenText），
            // 不进入词；撇号/连字符属于词内符号。其它模型保持原有拼接方式。
            if (model.family == SherpaModelManager.Family.SENSE_VOICE &&
                piece.all { !it.isLetterOrDigit() }
            ) {
                if (piece.all { it == '\'' || it == '’' || it == '-' }) {
                    if (word != null) {
                        word?.append(piece)
                        wordLast = ts
                    }
                } else {
                    flush()
                }
                continue
            }
            if (SherpaSentenceizer.isCjkToken(piece)) {
                flush()
                out.add(
                    AsrWord(
                        word = normalize(piece),
                        startSec = ts.coerceAtLeast(0.0),
                        endSec = (ts + SherpaSentenceizer.FRAME_SEC),
                        conf = 0.0
                    )
                )
                continue
            }
            if (startsNewWord || word == null) {
                flush()
                word = StringBuilder()
                wordStart = ts
            }
            word?.append(piece)
            wordLast = ts
        }
        flush()
        return out
    }

    override fun close() {
        if (closed) return
        closed = true
        chunks.clear()
        buffered = 0
        onClose()
    }

    private companion object {
        const val LOG_TAG = "SherpaAsrEngine"

        const val SAMPLE_RATE = 16000

        /** 单个解码窗口时长（秒）。 */
        const val WINDOW_SEC = 30

        /** 切点搜索范围（秒）：在目标位置前后找能量最低处下刀。 */
        const val CUT_SEARCH_SEC = 2

        /** 静音检测窗（秒）。 */
        const val CUT_PROBE_SEC = 0.05
        const val WINDOW_SAMPLES = SAMPLE_RATE * WINDOW_SEC
        const val CUT_SEARCH_SAMPLES = SAMPLE_RATE * CUT_SEARCH_SEC
        const val CUT_PROBE_SAMPLES = (SAMPLE_RATE * CUT_PROBE_SEC).toInt()

        /** 在 target 附近找能量最低的切点，尽量避免在词中间切开。 */
        fun cutAtQuietest(pcm: ShortArray, start: Int, target: Int): Int {
            val lo = (target - CUT_SEARCH_SAMPLES).coerceAtLeast(start + SAMPLE_RATE / 2)
            val hi = (target + CUT_SEARCH_SAMPLES).coerceAtMost(pcm.size - CUT_PROBE_SAMPLES - 1)
            if (hi <= lo) return target.coerceIn(start + 1, pcm.size)
            var best = target
            var bestEnergy = Long.MAX_VALUE
            var i = lo
            while (i <= hi) {
                var sum = 0L
                var j = i
                val end = i + CUT_PROBE_SAMPLES
                while (j < end) {
                    val v = pcm[j].toInt()
                    sum += v.toLong() * v
                    j++
                }
                if (sum < bestEnergy) {
                    bestEnergy = sum
                    best = i
                }
                i += CUT_PROBE_SAMPLES
            }
            return best.coerceIn(start + 1, pcm.size)
        }
    }
}

/** 单次流式识别会话：accept 返回新词、finish 收尾。 */
private class SherpaStreamingSession(
    private val context: Context,
    private val recognizer: OnlineRecognizer,
    private val model: SherpaModelManager.Model,
    private val onClose: () -> Unit
) : AsrSession {

    /**
     * 唯一的时间戳处理：扣掉流首预喂的静音（静音不属于视频时间轴）。
     * 不做任何前瞻/补偿修正，token 时间戳原样使用。
     */
    private val shift = -model.leadInSilenceSec

    private val stream = recognizer.createStream()

    /** 已取走的 token 数：流不 reset，每次只取增量，避免每句冷启动丢开头词。 */
    private var consumedTokens = 0
    private val pending = ArrayList<AsrWord>()
    private var closed = false

    // 正在拼接的词（必须跨 accept 调用保留：一个词的子词 token 常跨两次增量）
    private var wordText: StringBuilder? = null
    private var wordStartSec = 0.0
    private var wordLastTs = 0.0

    init {
        // 先喂一段静音，避免流式模型冷启动吞掉视频开头的一两句
        val padSamples = (model.leadInSilenceSec * 16000).toInt()
        if (padSamples > 0) {
            stream.acceptWaveform(FloatArray(padSamples), 16000)
        }
    }

    override fun accept(pcm: ShortArray, length: Int): List<AsrWord> {
        if (length <= 0 || closed) return emptyList()
        val samples = FloatArray(length) { pcm[it] / 32768f }
        stream.acceptWaveform(samples, 16000)
        while (recognizer.isReady(stream)) recognizer.decode(stream)
        collectNewWords()
        return drainCompletedGroups()
    }

    override fun finish(): List<AsrWord> {
        if (closed) return emptyList()
        stream.inputFinished()
        while (recognizer.isReady(stream)) recognizer.decode(stream)
        collectNewWords()
        flushWord()
        val out = ArrayList(drainCompletedGroups())
        if (pending.isNotEmpty()) {
            out.addAll(sentenceize(ArrayList(pending)))
            pending.clear()
        }
        return out
    }

    /**
     * 增量取新 token 并拼成词；未拼完的词保留在 [wordText] 里跨调用继续
     * （子词 token 常跨两次增量，若每次调用都收尾会把 "learning" 拆成 "lear"+"n"）。
     */
    private fun collectNewWords() {
        val result = recognizer.getResult(stream)
        val tokens = result.tokens
        if (tokens.size <= consumedTokens) return
        val times = result.timestamps
        for (index in consumedTokens until tokens.size) {
            val raw = tokens[index]
            val ts = if (index < times.size) times[index].toDouble() else 0.0
            if (raw.startsWith("<") && raw.endsWith(">")) continue
            val startsNewWord = raw.startsWith("▁") || raw.startsWith(" ") || raw.startsWith("\u2581")
            val piece = raw.removePrefix("▁").removePrefix("\u2581").trimStart().replace("@@", "")
            if (piece.isEmpty()) continue

            if (SherpaSentenceizer.isCjkToken(piece)) {
                flushWord()
                pending.add(shifted(SherpaSentenceizer.normalizeEnglish(piece), ts, ts + SherpaSentenceizer.FRAME_SEC))
                continue
            }
            if (startsNewWord || wordText == null) {
                flushWord()
                wordText = StringBuilder()
                wordStartSec = ts
            }
            wordText?.append(piece)
            wordLastTs = ts
        }
        consumedTokens = tokens.size
    }

    /** 收尾当前正在拼接的词并放入 [pending]。 */
    private fun flushWord() {
        val text = wordText?.toString()?.trim().orEmpty()
        wordText = null
        if (text.isEmpty()) return
        pending.add(shifted(SherpaSentenceizer.normalizeEnglish(text), wordStartSec, wordLastTs + SherpaSentenceizer.FRAME_SEC))
    }

    /** 套用时间戳前移补偿并保证不倒序。 */
    private fun shifted(text: String, start: Double, end: Double): AsrWord {
        val s = (start + shift).coerceAtLeast(0.0)
        val e = (end + shift).coerceAtLeast(s + SherpaSentenceizer.FRAME_SEC)
        return AsrWord(text, s, e, 0.0)
    }

    /**
     * 按「词间真实静默」把已完成的组取出（每组单独补标点并按句切分）。
     * 组在下一个词到来时才判定完成，因此不受模型解码延迟影响。
     */
    private fun drainCompletedGroups(): List<AsrWord> {
        if (pending.size < 2) return emptyList()
        val out = ArrayList<AsrWord>()
        var start = 0
        for (i in 1 until pending.size) {
            val gap = pending[i].startSec - pending[i - 1].endSec
            val span = pending[i - 1].endSec - pending[start].startSec
            if (gap >= GROUP_GAP_SEC || span >= GROUP_MAX_SEC) {
                out.addAll(sentenceize(pending.subList(start, i)))
                start = i
            }
        }
        if (start > 0) {
            val remaining = ArrayList(pending.subList(start, pending.size))
            pending.clear()
            pending.addAll(remaining)
        }
        return out
    }

    // ---------------- 标点与断句 ----------------

    /**
     * 标点模型可用、且当前模型不自带标点时：给整段文本补标点，并按句末标点切成
     * 句子级片段（每个片段仍带首/末词的时间戳，供上层直接生成字幕条）。
     */
    private fun sentenceize(words: List<AsrWord>): List<AsrWord> =
        SherpaSentenceizer.sentenceize(context, words, punctuate = !model.hasPunctuation)


    private companion object {
        /** 词间静默 ≥ 该值才断组：给标点模型尽量完整的句子（标点负责真正的断句）。 */
        const val GROUP_GAP_SEC = 1.2

        /** 连续无停顿语音的组时长上限，避免整段无限增长（组内仍按标点切句）。 */
        const val GROUP_MAX_SEC = 20.0
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { stream.release() }
        onClose()
    }
}

/**
 * SenseVoice 的 token 时间戳是 CTC 峰值（每帧 60ms），不是词的首尾边界：
 * 连续语音里相邻字的峰值可能相差 0.5~0.8s，直接当成「词起点/起点+40ms」会
 * 在字与字之间制造大量假停顿，字幕断句和结束时间都会错位。
 *
 * 这里把每个词补成真正的时间区间：
 * - 下一个 token（包括标点）的时间就是当前词的上界；超过 [SV_MAX_EXTEND_SEC]
 *   的静音不并入（留给停顿检测）；
 * - 句读标点的 token 时间是前一个词的自然结束点，不再被丢掉；
 * - 词尾最多补 [SV_TAIL_SEC]，保证最后一个字的韵母不被切掉。
 */
internal fun senseVoiceTokensToWords(
    tokens: Array<String>,
    timestamps: FloatArray,
    offsetSec: Double
): List<AsrWord> {
    val out = ArrayList<AsrWord>()
    var word: StringBuilder? = null
    var wordStartTs = 0.0
    var wordLastTs = 0.0
    // 拉丁词的首个 token 与后续 token：SenseVoice 的 ITN 模式偶尔会先吐整词
    // （如 ▁Sunday），再吐一遍词尾（day），拼出来就是 Sundayday。这里用来去重。
    var wordFirst: String? = null
    val wordRest = StringBuilder()
    var lastCjkIndex = -1
    var lastCjkPeak = 0.0

    /** 把上一个 CJK 字的结束时间补到 [boundarySec]。 */
    fun closeCjk(boundarySec: Double) {
        val index = lastCjkIndex
        if (index < 0) return
        lastCjkIndex = -1
        val current = out[index]
        val end = minOf(boundarySec, lastCjkPeak + SV_MAX_EXTEND_SEC)
            .coerceAtLeast(lastCjkPeak + SV_MIN_WORD_SEC)
        out[index] = current.copy(endSec = end)
    }

    /** 收尾拉丁词；[boundarySec] 是下一个 token（或静音上限）的绝对时间。 */
    fun flushWord(boundarySec: Double) {
        val rawText = word?.toString()?.trim().orEmpty()
        val text = dedupSenseVoiceLatinWord(rawText, wordFirst, wordRest.toString())
        word = null
        wordFirst = null
        wordRest.setLength(0)
        if (text.isEmpty()) return
        val start = (wordStartTs + offsetSec).coerceAtLeast(0.0)
        val last = wordLastTs + offsetSec
        val end = minOf(boundarySec, last + SV_MAX_EXTEND_SEC)
            .coerceAtLeast(last + SV_MIN_WORD_SEC)
            .coerceAtLeast(start + SV_MIN_WORD_SEC)
        out.add(AsrWord(text, start, end, 0.0))
    }

    for (i in tokens.indices) {
        val raw = tokens[i]
        if (raw.startsWith("<") && raw.endsWith(">")) continue
        val startsNewWord = raw.startsWith("▁") || raw.startsWith(" ") || raw.startsWith("\u2581")
        val piece = raw.removePrefix("▁").removePrefix("\u2581").trimStart().replace("@@", "")
        if (piece.isEmpty()) continue
        val relTs = if (i < timestamps.size) timestamps[i].toDouble() else 0.0
        val ts = offsetSec + relTs

        // 当前 token 就是上一个 CJK 字的时间上界
        closeCjk(ts)

        // 标点 token：只用来收尾，不进入词表（与旧逻辑一致）
        if (piece.all { !it.isLetterOrDigit() }) {
            if (piece.all { it == '\'' || it == '’' || it == '-' }) {
                if (word != null) {
                    word?.append(piece)
                    wordRest.append(piece)
                    wordLastTs = relTs
                }
            } else {
                flushWord(ts)
            }
            continue
        }
        if (SherpaSentenceizer.isCjkToken(piece)) {
            flushWord(ts)
            out.add(AsrWord(piece, ts.coerceAtLeast(0.0), ts + SV_MIN_WORD_SEC, 0.0))
            lastCjkIndex = out.lastIndex
            lastCjkPeak = ts
            continue
        }
        if (startsNewWord || word == null) {
            flushWord(ts)
            word = StringBuilder()
            wordStartTs = relTs
            wordFirst = piece
            wordRest.setLength(0)
        } else {
            wordRest.append(piece)
        }
        word?.append(piece)
        wordLastTs = relTs
    }

    // 音频/窗口结束：最后一个字没有下一个 token 可参考，补一个短尾巴
    closeCjk(lastCjkPeak + SV_TAIL_SEC)
    flushWord(offsetSec + wordLastTs + SV_TAIL_SEC)
    return out
}

private const val SV_MIN_WORD_SEC = 0.06
private const val SV_MAX_EXTEND_SEC = 0.6
private const val SV_TAIL_SEC = 0.3

/**
 * 去掉 SenseVoice ITN 模式偶发的「整词 + 词尾重复」：
 * `▁Sunday` + `day` → Sundayday，`▁Lucy` + `cy` → Lucycy，
 * `▁Tuesday` + `es` + `day` → Tuesdayesday。
 *
 * 判定很保守：只有首个 token 本身已经以「后续 token 的某个后缀」结尾时才截断，
 * 所以 `▁every` + `day`（everyday）、`▁birth` + `day`（birthday）不会被误伤。
 * `-ing/-ed/-ly/-er/-est` 这类屈折后缀可能出现合法的重复（singing、needed、
 * slyly、referrer），保留原词。
 */
internal fun dedupSenseVoiceLatinWord(full: String, first: String?, rest: String): String {
    if (first == null || rest.isEmpty()) return full
    if (first.length <= rest.length) return full

    // first 的结尾与 rest 的后缀重合多少（至少 2 个字符才认为是重复词尾）
    var overlap = 0
    val maxOverlap = minOf(rest.length, first.length - 1)
    for (length in maxOverlap downTo 2) {
        if (first.endsWith(rest.substring(rest.length - length))) {
            overlap = length
            break
        }
    }
    if (overlap == 0) return full

    val repeated = rest.substring(rest.length - overlap)
    if (repeated in SV_PRODUCTIVE_ENDINGS) return full
    return first
}

/** 这些后缀本身是屈折/派生词尾，重复出现可能是合法的（singing、needed、slyly...）。 */
private val SV_PRODUCTIVE_ENDINGS = setOf("ing", "ed", "ly", "er", "est")

/**
 * 按原始 token 顺序拼出带标点的文本（仅用于断句映射）。
 * 与 [senseVoiceTokensToWords] 一样对拉丁词做词尾去重，否则 ITN 文本因字符数
 * 对不上而回退到 token 原文时，Sundayday 会被重新拼出来。
 */
internal fun senseVoiceTokenText(tokens: Array<String>): String {
    val sb = StringBuilder()
    var word: StringBuilder? = null
    var wordFirst: String? = null
    val wordRest = StringBuilder()
    var wordNeedsSpace = false

    fun flushWord() {
        val raw = word?.toString().orEmpty()
        val text = dedupSenseVoiceLatinWord(raw, wordFirst, wordRest.toString())
        word = null
        wordFirst = null
        wordRest.setLength(0)
        if (text.isEmpty()) return
        if (wordNeedsSpace && sb.isNotEmpty() && !sb.last().isWhitespace() &&
            text.first().isLetterOrDigit()
        ) {
            sb.append(' ')
        }
        sb.append(text)
    }

    for (raw in tokens) {
        if (raw.startsWith("<") && raw.endsWith(">")) continue
        val startsNewWord = raw.startsWith("▁") || raw.startsWith(" ") || raw.startsWith("\u2581")
        val piece = raw.removePrefix("▁").removePrefix("\u2581").trimStart().replace("@@", "")
        if (piece.isEmpty()) continue

        // 词内撇号/连字符：并入当前拉丁词
        if (piece.all { !it.isLetterOrDigit() }) {
            if (piece.all { it == '\'' || it == '’' || it == '-' } && word != null) {
                word?.append(piece)
                wordRest.append(piece)
            } else {
                flushWord()
                sb.append(piece)
            }
            continue
        }
        if (SherpaSentenceizer.isCjkToken(piece)) {
            flushWord()
            if (startsNewWord && sb.isNotEmpty() && !sb.last().isWhitespace()) sb.append(' ')
            sb.append(piece)
            continue
        }
        if (startsNewWord || word == null) {
            flushWord()
            word = StringBuilder()
            wordFirst = piece
            wordRest.setLength(0)
            wordNeedsSpace = startsNewWord
        } else {
            wordRest.append(piece)
        }
        word?.append(piece)
    }
    flushWord()
    return sb.toString().trim()
}
