package com.mmjang.ankihelper.data.ai.asr.sherpa

import android.content.Context
import android.os.StatFs
import android.util.Log
import com.bilibili.pure.data.asr.engine.AsrEngineRegistry
import com.bilibili.pure.data.asr.engine.AsrModelDownloadState
import com.bilibili.pure.data.local.AppSettings
import com.mmjang.ankihelper.data.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * sherpa-onnx 模型管理：清单、按文件下载（HuggingFace 镜像优先）、就绪检查、删除。
 *
 * 模型下载到 {@code getExternalFilesDir("sherpa_models")}（免存储权限）。
 * 说明：官方分发包是 GitHub release 的 tar.bz2，但国内网络常不可达；
 * 这里改为从 HuggingFace 按文件下载（hf-mirror 优先，官方站兜底），无需解压。
 */
object SherpaModelManager {

    const val ENGINE_ID = "sherpa_onnx"

    /** 官方模型列表页（「更多模型」入口）。 */
    const val MORE_MODELS_URL =
        "https://k2-fsa.github.io/sherpa/onnx/pretrained_models/online-transducer/zipformer-transducer-models.html"

    private const val TAG = "SherpaModelManager"
    private const val MODEL_DIR = "sherpa_models"
    private const val HF_MIRROR = "https://hf-mirror.com"
    private const val HF_OFFICIAL = "https://huggingface.co"
    private const val PROGRESS_INTERVAL_MS = 500L

    /** 已下架的模型（English zipformer chunk-16 等）：启动时删除残留文件并清理旧选择。 */
    private val REMOVED_MODEL_IDS = setOf(
        "sherpa-onnx-streaming-zipformer-en-2023-06-26"
    )

    data class FileSpec(val name: String, val sizeBytes: Long)

    /** 模型用途：识别（可在生成字幕时选择）或辅助（标点）。 */
    enum class Kind { ASR, PUNCT }

    /** 识别模型族：决定加载时使用哪套 sherpa 配置。 */
    enum class Family { TRANSDUCER, SENSE_VOICE }

    /** 一个可用的模型（文件均位于 HF 仓库根目录）。 */
    data class Model(
        val id: String,
        val lang: String,
        val displayName: String,
        val repo: String,
        /**
         * 非空时改用 tar.bz2 归档下载并解压（HF 上没有按文件托管的模型）。
         * [files] 仍需列出归档内需要的文件名与解压后大小，用于就绪检查与进度展示。
         */
        val archiveUrl: String = "",
        val files: List<FileSpec>,
        val kind: Kind = Kind.ASR,
        val family: Family = Family.TRANSDUCER,
        val encoder: String = "",
        val decoder: String = "",
        val joiner: String = "",
        /** 单文件模型（SenseVoice）的文件名；transducer 模型留空。 */
        val modelFile: String = "",
        val tokens: String = "",
        val modelType: String = "zipformer",
        val numThreads: Int = 2,
        /**
         * true = 模型输出全大写，识别文本需要转小写（icefall zipformer）；
         * false = 保留模型输出的大小写（SenseVoice 等带 ITN 的模型）。
         */
        val lowercaseLatin: Boolean = true,
        /**
         * true=离线（非流式）模型：攒够音频再整段解码，**不能用于实时字幕**，
         * 只能用于「生成离线字幕」与「逐句重识别」。
         */
        val offline: Boolean = false,
        /**
         * true = 模型输出自带标点：识别结果不再过中英标点模型（否则会重复加标点）。
         * 不带标点的模型（icefall 那批全大写输出的流式 zipformer）保持 false。
         */
        val hasPunctuation: Boolean = false,
        /**
         * 流开始时先喂的静音长度（秒）：icefall 流式模型冷启动会吞掉开头 1~2 秒语音，
         * 实测先喂 1.0s 静音可完整识别首句（该时长会从时间戳里扣除）。
         * 注意：除此之外不对 token 时间戳做任何补偿，模型给什么时间戳就用什么。
         */
        val leadInSilenceSec: Double = 1.0
    ) {
        val sizeBytes: Long get() = files.sumOf { it.sizeBytes }
    }

    private fun file(name: String, sizeBytes: Long) = FileSpec(name, sizeBytes)

    /** 模型清单（体积为下载前实测值）。 */
    val MODELS: List<Model> = listOf(
        Model(
            id = "sherpa-onnx-streaming-zipformer-zh-int8-2025-06-30",
            lang = "zh",
            displayName = "中文 · zipformer 2025 int8（约 167MB，更准）",
            repo = "csukuangfj/sherpa-onnx-streaming-zipformer-zh-int8-2025-06-30",
            files = listOf(
                file("encoder.int8.onnx", 161_141_793),
                file("decoder.onnx", 5_165_083),
                file("joiner.int8.onnx", 1_033_416),
                file("tokens.txt", 20_628)
            ),
            encoder = "encoder.int8.onnx",
            decoder = "decoder.onnx",
            joiner = "joiner.int8.onnx",
            tokens = "tokens.txt",
            // 导出文件 metadata 写的是 model_type=zipformer2（无 attention_dims），
            // 用默认 "zipformer" 会在原生层 exit(-1)（闪退）
            modelType = "zipformer2",
            // 编码器 161MB，默认 2 线程实时跟不上会丢字，给 4 个线程
            numThreads = 4
        ),
        Model(
            id = "sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20",
            lang = "zh_en",
            displayName = "中英双语 · zipformer（大，约 199MB）",
            repo = "csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20",
            files = listOf(
                file("encoder-epoch-99-avg-1.int8.onnx", 181_895_032),
                file("decoder-epoch-99-avg-1.onnx", 13_876_452),
                file("joiner-epoch-99-avg-1.int8.onnx", 3_228_404),
                file("tokens.txt", 56_317)
            ),
            encoder = "encoder-epoch-99-avg-1.int8.onnx",
            decoder = "decoder-epoch-99-avg-1.onnx",
            joiner = "joiner-epoch-99-avg-1.int8.onnx",
            tokens = "tokens.txt"
        ),
        Model(
            id = "sherpa-onnx-x-asr-480ms-streaming-zipformer-transducer-zh-en-punct-int8-2026-06-05",
            lang = "zh_en",
            displayName = "中英 · X-ASR zipformer 流式 480ms（约 161MB，自带标点）",
            repo = "",
            archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-x-asr-480ms-streaming-zipformer-transducer-zh-en-punct-int8-2026-06-05.tar.bz2",
            files = listOf(
                file("encoder.int8.onnx", 155_278_641),
                file("decoder.onnx", 11_309_084),
                file("joiner.int8.onnx", 2_581_422),
                file("tokens.txt", 58_806)
            ),
            encoder = "encoder.int8.onnx",
            decoder = "decoder.onnx",
            joiner = "joiner.int8.onnx",
            tokens = "tokens.txt",
            // metadata 为 zipformer2（无 attention_dims），必须显式指定
            modelType = "zipformer2",
            numThreads = 4,
            hasPunctuation = true
        ),
        Model(
            id = "sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06",
            lang = "en",
            displayName = "English · Kroko zipformer2（约 70MB，自带标点）",
            repo = "csukuangfj/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06",
            files = listOf(
                file("encoder.onnx", 70_092_599),
                file("decoder.onnx", 617_488),
                file("joiner.onnx", 336_817),
                file("tokens.txt", 6_310)
            ),
            encoder = "encoder.onnx",
            decoder = "decoder.onnx",
            joiner = "joiner.onnx",
            tokens = "tokens.txt",
            // 该导出为 zipformer2（metadata 无 attention_dims）；必须显式指定，
            // 否则 sherpa-onnx 走旧 zipformer 加载路径并在原生层 exit(-1)（闪退）
            modelType = "zipformer2",
            hasPunctuation = true
        ),
        Model(
            id = "sherpa-onnx-nemotron-speech-streaming-en-0.6b-int8-2026-01-14",
            lang = "en",
            displayName = "English · Nemotron streaming 0.6B（662MB／内存约 0.8GB／需 64 位，自带标点）",
            repo = "csukuangfj/sherpa-onnx-nemotron-speech-streaming-en-0.6b-int8-2026-01-14",
            files = listOf(
                file("encoder.int8.onnx", 652_916_830),
                file("decoder.int8.onnx", 7_257_753),
                file("joiner.int8.onnx", 1_735_862),
                file("tokens.txt", 8_952)
            ),
            encoder = "encoder.int8.onnx",
            decoder = "decoder.int8.onnx",
            joiner = "joiner.int8.onnx",
            tokens = "tokens.txt",
            // NVIDIA NeMo cache-aware streaming（EncDecHybridRNNTCTCBPEModel，只导出 transducer 分支）
            modelType = "nemo_transducer",
            // 0.6B 模型较大，多给两个线程，否则太慢
            numThreads = 4,
            hasPunctuation = true
        ),
        Model(
            id = "sherpa-onnx-streaming-zipformer-es-kroko-2025-08-06",
            lang = "es",
            displayName = "Español · zipformer（约 149MB，自带标点）",
            repo = "csukuangfj/sherpa-onnx-streaming-zipformer-es-kroko-2025-08-06",
            files = listOf(
                file("encoder.onnx", 154_878_102),
                file("decoder.onnx", 617_488),
                file("joiner.onnx", 336_817),
                file("tokens.txt", 6_385)
            ),
            encoder = "encoder.onnx",
            decoder = "decoder.onnx",
            joiner = "joiner.onnx",
            tokens = "tokens.txt",
            // 该导出为 zipformer2（metadata 无 attention_dims）；用默认的 "zipformer"
            // 会让 sherpa-onnx 走旧加载路径并在原生层 exit(-1)（表现为闪退）
            modelType = "zipformer2",
            hasPunctuation = true
        ),
        Model(
            id = "sherpa-onnx-streaming-zipformer-de-kroko-2025-08-06",
            lang = "de",
            displayName = "Deutsch · Kroko zipformer2（约 71MB，自带标点）",
            repo = "csukuangfj/sherpa-onnx-streaming-zipformer-de-kroko-2025-08-06",
            files = listOf(
                file("encoder.onnx", 70_091_557),
                file("decoder.onnx", 617_489),
                file("joiner.onnx", 336_817),
                file("tokens.txt", 5_606)
            ),
            encoder = "encoder.onnx",
            decoder = "decoder.onnx",
            joiner = "joiner.onnx",
            tokens = "tokens.txt",
            // 同 en/es Kroko：metadata 写的是 zipformer2（无 attention_dims）
            modelType = "zipformer2",
            hasPunctuation = true
        ),
        // ---------------- 离线（非流式）模型：时间戳普遍比流式准，但不能用于实时字幕 ----------------
        Model(
            id = "sherpa-onnx-x-asr-zipformer-transducer-zh-en-punct-int8-2026-06-03",
            lang = "zh_en",
            displayName = "中英 · zipformer 离线（约 176MB，自带标点）",
            repo = "csukuangfj2/sherpa-onnx-x-asr-zipformer-transducer-zh-en-punct-int8-2026-06-03",
            files = listOf(
                file("encoder-epoch-99-avg-1.int8.onnx", 161_744_450),
                file("decoder-epoch-99-avg-1.onnx", 11_309_084),
                file("joiner-epoch-99-avg-1.int8.onnx", 2_581_422),
                file("tokens.txt", 58_806)
            ),
            encoder = "encoder-epoch-99-avg-1.int8.onnx",
            decoder = "decoder-epoch-99-avg-1.onnx",
            joiner = "joiner-epoch-99-avg-1.int8.onnx",
            tokens = "tokens.txt",
            offline = true,
            hasPunctuation = true
        ),
        Model(
            id = "sherpa-onnx-zipformer-en-libriheavy-20230830-small-punct-case",
            lang = "en",
            displayName = "English · zipformer 离线（约 70MB，自带标点大小写）",
            repo = "csukuangfj/sherpa-onnx-zipformer-en-libriheavy-20230830-small-punct-case",
            files = listOf(
                file("encoder-epoch-88-avg-41.int8.onnx", 68_780_141),
                file("decoder-epoch-88-avg-41.int8.onnx", 670_318),
                file("joiner-epoch-88-avg-41.int8.onnx", 391_431),
                file("tokens.txt", 7_368)
            ),
            encoder = "encoder-epoch-88-avg-41.int8.onnx",
            decoder = "decoder-epoch-88-avg-41.int8.onnx",
            joiner = "joiner-epoch-88-avg-41.int8.onnx",
            tokens = "tokens.txt",
            offline = true,
            hasPunctuation = true
        ),
        Model(
            id = "sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17",
            lang = "zh_en_ja_ko_yue",
            displayName = "多语言 · SenseVoiceSmall 中/粤/英/日/韩（约 228MB，自带标点，离线）",
            repo = "csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17",
            files = listOf(
                file("model.int8.onnx", 239_233_841),
                file("tokens.txt", 315_894)
            ),
            family = Family.SENSE_VOICE,
            modelFile = "model.int8.onnx",
            tokens = "tokens.txt",
            numThreads = 4,
            offline = true,
            hasPunctuation = true,
            lowercaseLatin = false
        ),
        Model(
            id = "sherpa-onnx-punct-ct-transformer-zh-en-vocab272727-2024-04-12-int8",
            lang = "zh_en",
            displayName = "中英标点模型（约 76MB，可选）",
            repo = "lorneluo/sherpa-onnx-punct-ct-transformer-zh-en-vocab272727-2024-04-12-int8",
            files = listOf(file("model.int8.onnx", 75_519_198)),
            kind = Kind.PUNCT
        )
    )

    /** 可作为字幕识别模型的条目。 */
    fun asrModels(): List<Model> = MODELS.filter { it.kind == Kind.ASR }

    /** 标点模型（可选；未下载时字幕不带标点）。 */
    fun punctuationModel(): Model? = MODELS.firstOrNull { it.kind == Kind.PUNCT }

    fun punctuationModelPath(context: Context): String? {
        val model = punctuationModel() ?: return null
        if (!isReady(context, model.id)) return null
        return File(modelRoot(context, model.id), model.files.first().name).absolutePath
    }

    interface DownloadListener {
        fun onProgress(modelId: String, percent: Int, soFarBytes: Long, totalBytes: Long)
        fun onCompleted(modelId: String)
        fun onError(modelId: String, error: Throwable)
        fun onCancelled(modelId: String)
    }

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    @Volatile
    private var downloadingId: String? = null

    // ---------------- 查询 ----------------

    fun allModels(): List<Model> = MODELS

    fun model(id: String): Model? = MODELS.find { it.id == id }

    /** 默认模型：优先流式（可实时），没有再退回同语言的离线模型。 */
    fun defaultModel(lang: String): Model? =
        asrModels().firstOrNull { it.lang == lang && !it.offline }
            ?: asrModels().firstOrNull { it.lang == lang }
            ?: asrModels().firstOrNull { it.lang == "zh_en" }

    fun modelDir(context: Context): File =
        context.getExternalFilesDir(MODEL_DIR) ?: File(context.filesDir, MODEL_DIR)

    fun modelRoot(context: Context, id: String): File = File(modelDir(context), id)

    fun filePath(context: Context, id: String, name: String): String =
        File(modelRoot(context, id), name).absolutePath

    /** 全部文件存在且非空即视为就绪。 */
    fun isReady(context: Context, id: String): Boolean {
        val model = model(id) ?: return false
        val root = modelRoot(context, id)
        return model.files.all { val f = File(root, it.name); f.isFile && f.length() > 0 }
    }

    /** 已下载字节数（进度展示用）。 */
    fun installedBytes(context: Context, id: String): Long {
        val model = model(id) ?: return 0L
        val root = modelRoot(context, id)
        return model.files.sumOf { spec ->
            val f = File(root, spec.name)
            if (f.isFile) f.length().coerceAtMost(spec.sizeBytes) else 0L
        }
    }

    fun isDownloading(): Boolean = downloadJob?.isActive == true

    fun downloadingModelId(): String? = downloadingId

    // ---------------- 下载 ----------------

    /** 开始下载；已有下载在进行时返回 false。 */
    fun startDownload(context: Context, id: String, listener: DownloadListener? = null): Boolean {
        val model = model(id) ?: return false
        val appContext = context.applicationContext
        if (isReady(appContext, id)) {
            listener?.onCompleted(id)
            return true
        }
        if (downloadJob?.isActive == true) return false
        downloadJob = scope.launch { runDownload(appContext, model, listener) }
        return true
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    private suspend fun runDownload(context: Context, model: Model, listener: DownloadListener?) {
        downloadingId = model.id
        val total = model.sizeBytes.coerceAtLeast(1L)
        var done = 0L
        try {
            if (AppSettings.wifiOnlyDownload && !AppSettings.isWifiConnected(context)) {
                throw IOException("已开启仅 WiFi 下载，请在 WiFi 下下载模型")
            }
            val root = modelRoot(context, model.id)
            root.mkdirs()
            // 归档模型下载期间压缩包与解压文件会同时占用空间
            val spaceNeeded = if (model.archiveUrl.isNotEmpty()) {
                (total * 2.2).toLong()
            } else {
                (total * 1.1).toLong()
            }
            requireFreeSpace(root, spaceNeeded)
            report(model.id, 0, "准备下载…")
            listener?.onProgress(model.id, 0, 0L, total)
            if (model.archiveUrl.isNotEmpty()) {
                downloadArchive(model, root, listener)
            } else {
                for (spec in model.files) {
                    coroutineContext.ensureActive()
                    val target = File(root, spec.name)
                    if (target.isFile && target.length() == spec.sizeBytes) {
                        done += spec.sizeBytes
                        continue
                    }
                    downloadFile(model, spec, target) { soFar ->
                        val overall = done + soFar
                        val percent = (overall * 100 / total).toInt()
                        report(model.id, percent, "下载中 $percent%")
                        // 必须回调 listener：设置页的进度对话框靠它刷新（此前只更新状态流，
                        // 导致进度条一直不动、结束时才突然关闭）
                        listener?.onProgress(model.id, percent, overall, total)
                    }
                    done += spec.sizeBytes
                }
            }
            if (!isReady(context, model.id)) throw IOException("模型文件不完整，请重试")
            AsrEngineRegistry.notifyModelsChanged()
            listener?.onCompleted(model.id)
            Log.i(TAG, "模型就绪: ${model.id}")
        } catch (e: CancellationException) {
            AsrEngineRegistry.reportDownloadState(null)
            listener?.onCancelled(model.id)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "模型下载失败: ${model.id}", e)
            listener?.onError(model.id, e)
        } finally {
            AsrEngineRegistry.reportDownloadState(null)
            downloadingId = null
        }
    }

    private suspend fun downloadFile(
        model: Model,
        spec: FileSpec,
        target: File,
        onProgress: (Long) -> Unit
    ) {
        val part = File(target.parentFile, "${target.name}.part")
        var lastError: Exception? = null
        for (base in listOf(HF_MIRROR, HF_OFFICIAL)) {
            try {
                part.delete()
                val url = "$base/${model.repo}/resolve/main/${spec.name}"
                val request = Request.Builder().url(url).build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val body = response.body
                    var soFar = 0L
                    var lastEmit = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(part).use { output ->
                            val buf = ByteArray(128 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                soFar += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= PROGRESS_INTERVAL_MS) {
                                    lastEmit = now
                                    onProgress(soFar)
                                }
                            }
                            output.flush()
                        }
                    }
                    onProgress(spec.sizeBytes)
                }
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "下载失败: ${spec.name} @ $base", e)
                lastError = e
                part.delete()
            }
        }
        throw IOException("${spec.name} 下载失败: ${lastError?.message}", lastError)
    }

    /**
     * 下载 tar.bz2 归档并解压出 [Model.files] 中列出的文件。
     * 归档顶层目录会被忽略（按文件名扁平化写入模型目录）。
     */
    private suspend fun downloadArchive(
        model: Model,
        root: File,
        listener: DownloadListener?
    ) {
        val archive = File(root, "${model.id}.tar.bz2.part")
        var lastError: Exception? = null
        try {
            // GitHub release 直连在国内常不可达，依次尝试直连与两个常用镜像
            val sources = listOf(
                model.archiveUrl,
                "https://gh-proxy.com/${model.archiveUrl}",
                "https://ghfast.top/${model.archiveUrl}"
            )
            for (url in sources) {
                try {
                    archive.delete()
                    downloadArchiveFile(model, url, archive, listener)
                    report(model.id, 99, "解压中…")
                    extractArchive(archive, root, model)
                    return
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "归档下载/解压失败: $url", e)
                    lastError = e
                }
            }
            throw IOException("${model.id} 下载失败: ${lastError?.message}", lastError)
        } finally {
            archive.delete()
        }
    }

    private suspend fun downloadArchiveFile(
        model: Model,
        url: String,
        target: File,
        listener: DownloadListener?
    ) {
        val part = File(target.parentFile, "${target.name}.downloading")
        part.delete()
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body
            val contentLength = body.contentLength()
            // 未知长度时按解压后大小粗估，避免进度为 0
            val total = if (contentLength > 0) contentLength else model.sizeBytes * 2
            requireFreeSpace(target.parentFile!!, model.sizeBytes + total)
            var soFar = 0L
            var lastEmit = 0L
            body.byteStream().use { input ->
                FileOutputStream(part).use { output ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        soFar += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= PROGRESS_INTERVAL_MS) {
                            lastEmit = now
                            val percent = (soFar * 100 / total).toInt().coerceIn(0, 99)
                            report(model.id, percent, "下载中 $percent%")
                            listener?.onProgress(model.id, percent, soFar, total)
                        }
                    }
                }
            }
            listener?.onProgress(model.id, 99, soFar, total)
        }
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
    }

    private suspend fun extractArchive(archive: File, root: File, model: Model) {
        val expected = model.files.map { it.name }.toSet()
        val extracted = HashSet<String>()
        BufferedInputStream(FileInputStream(archive)).use { input ->
            BZip2CompressorInputStream(input, true).use { bz ->
                TarArchiveInputStream(bz).use { tar ->
                    var entry = tar.nextEntry
                    while (entry != null) {
                        coroutineContext.ensureActive()
                        if (!entry.isDirectory) {
                            // 只取归档里的文件名，避免路径穿越；顶层目录被忽略
                            val name = entry.name.substringAfterLast('/')
                            if (name in expected) {
                                FileOutputStream(File(root, name)).use { output ->
                                    val buf = ByteArray(128 * 1024)
                                    while (true) {
                                        val n = tar.read(buf)
                                        if (n < 0) break
                                        output.write(buf, 0, n)
                                    }
                                }
                                extracted.add(name)
                            }
                        }
                        entry = tar.nextEntry
                    }
                }
            }
        }
        val missing = expected - extracted
        if (missing.isNotEmpty()) {
            throw IOException("压缩包缺少文件: ${missing.joinToString()}")
        }
    }

    private fun report(modelId: String, percent: Int, message: String) {
        AsrEngineRegistry.reportDownloadState(
            AsrModelDownloadState(
                engineId = ENGINE_ID,
                modelId = modelId,
                percent = percent.coerceIn(0, 100),
                message = message
            )
        )
    }

    private fun requireFreeSpace(dir: File, needed: Long) {
        dir.mkdirs()
        val available = StatFs(dir.absolutePath).availableBytes
        if (available < needed) {
            throw IOException(
                "存储空间不足：需要约 ${needed / 1024 / 1024}MB，剩余 ${available / 1024 / 1024}MB"
            )
        }
    }

    /** 删除模型文件；识别任务正在使用或下载中返回 false。 */
    fun deleteModel(context: Context, id: String): Boolean {
        if (model(id) == null) return false
        if (downloadingId == id || downloadJob?.isActive == true) return false
        if (SherpaAsrEngine.isModelInUse()) return false
        if (model(id)?.kind == Kind.PUNCT) {
            SherpaPunctuation.release()
        }
        runCatching { modelRoot(context, id).deleteRecursively() }
        AsrEngineRegistry.notifyModelsChanged()
        Log.d(TAG, "已删除模型: $id")
        return true
    }

    /**
     * 清理已下架模型：删除已下载文件，并清掉仍指向它们的「上次使用 / 文本分」设置。
     * 在应用启动、尚未开始识别时调用（需在 AppSettings 初始化之后）。
     */
    fun cleanupRemovedModels(context: Context) {
        if (REMOVED_MODEL_IDS.isEmpty()) return
        val app = context.applicationContext ?: context
        // 立即清掉指向已下架模型的选择，避免启动后短时间仍能选到失效模型
        if (AppSettings.asrEngineId == ENGINE_ID &&
            AppSettings.asrModelName in REMOVED_MODEL_IDS
        ) {
            AppSettings.asrModelName = ""
        }
        // 文本分如果曾选过该模型，清掉对应语言的设置，避免播放时识别报错
        runCatching {
            Settings.getInstance(app).clearHistoryTextScoreChoices(REMOVED_MODEL_IDS)
        }.onFailure { Log.w(TAG, "清理下架模型的文本分设置失败", it) }
        // 文件删除放后台，不阻塞启动
        scope.launch {
            for (id in REMOVED_MODEL_IDS) {
                runCatching {
                    val root = modelRoot(app, id)
                    if (root.exists()) {
                        if (root.deleteRecursively()) {
                            Log.i(TAG, "已清理下架模型: $id")
                        } else {
                            Log.w(TAG, "下架模型目录未能完全删除: $id")
                        }
                    }
                }.onFailure { Log.w(TAG, "清理下架模型失败: $id", it) }
            }
        }
    }
}
