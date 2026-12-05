package com.bilibili.pure.data.asr

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import com.bilibili.pure.R
import com.bilibili.pure.data.api.BilibiliApi
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.local.MediaCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

/** 识别音频来源：在线 DASH 纯音频流，或本地已下载视频文件。 */
sealed class AudioSource {
    data class Remote(val url: String, val backupUrls: List<String> = emptyList()) : AudioSource()
    data class Local(val path: String) : AudioSource()
}

enum class PcmPhase { DOWNLOADING, DECODING }

data class PcmProgress(
    val phase: PcmPhase,
    val fraction: Float,
    val processedMs: Long = 0L,
    val durationMs: Long = 0L,
    /** 分段解码时，实际解码流起点（第一个输出 buffer 的绝对 PTS，毫秒）；0 表示未知。 */
    val anchorMs: Long = 0L
)

/** 音频下载返回非 2xx 时抛出，调用方可据此刷新过期 URL 重试。 */
class AudioDownloadHttpException(val code: Int) :
    IOException(com.bilibili.pure.BilibiliApp.instance.getString(R.string.str_audio_download_http_failed, code))

/**
 * 音频 -> 16kHz 单声道 PCM16 的流式管线。
 *
 * 在线音频（DASH m4s）先下载到 cacheDir；本地视频直接读文件。
 * 解码用 MediaExtractor + MediaCodec，边解码边重采样，输出的 PCM 块通过
 * [pcmStream] 逐个 emit，内存占用与视频时长无关。
 */
class AudioPcmPipeline(private val context: Context) {

    /**
     * 冷流：collect 时触发下载/解码，取消时释放 codec/extractor。
     * 每块 16kHz 单声道 PCM16（约 256ms）。
     *
     * @param keepCache true 时保留下载的音频缓存（供逐句重识别复用），否则用后删除
     */
    fun pcmStream(
        source: AudioSource,
        cacheKey: String,
        onProgress: suspend (PcmProgress) -> Unit = {},
        keepCache: Boolean = false
    ): Flow<ShortArray> = pcmFlow(source, cacheKey, null, null, onProgress, keepCache)

    /**
     * 只解码 [fromSec, toSec] 附近音频（前后各留 [padSec] 秒），用于逐句重识别。
     * 复用音频缓存，不删。
     */
    fun pcmRangeStream(
        source: AudioSource,
        cacheKey: String,
        fromSec: Double,
        toSec: Double,
        padSec: Double = 1.0,
        onProgress: suspend (PcmProgress) -> Unit = {}
    ): Flow<ShortArray> = pcmFlow(
        source, cacheKey,
        (fromSec - padSec).coerceAtLeast(0.0),
        toSec + padSec,
        onProgress,
        keepCache = true
    )

    private fun pcmFlow(
        source: AudioSource,
        cacheKey: String,
        startSec: Double?,
        endSec: Double?,
        onProgress: suspend (PcmProgress) -> Unit,
        keepCache: Boolean
    ): Flow<ShortArray> = flow {
        val remote = source as? AudioSource.Remote
        var file = resolveAudioFile(source, cacheKey, onProgress)
        var emittedAny = false
        try {
            try {
                decode(file, startSec, endSec, onProgress) { chunk ->
                    emittedAny = true
                    emit(chunk)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 缓存可能被系统清理/截断：删掉重下一次（仅在还没开始输出时重试）
                if (remote == null || emittedAny) throw e
                Log.w(TAG, "解码失败，缓存作废重下", e)
                file.delete()
                File(file.parentFile, "${file.name}.part").delete()
                file = resolveAudioFile(source, cacheKey, onProgress)
                decode(file, startSec, endSec, onProgress) { chunk ->
                    emittedAny = true
                    emit(chunk)
                }
            }
        } finally {
            if (remote != null && !keepCache) file.delete()
        }
    }.flowOn(Dispatchers.IO)

    /** 本地文件直接用；远程音频命中缓存则复用，否则下载。 */
    private suspend fun resolveAudioFile(
        source: AudioSource,
        cacheKey: String,
        onProgress: suspend (PcmProgress) -> Unit
    ): File = when (source) {
        is AudioSource.Local -> File(source.path).also {
            if (!it.isFile) throw IOException(
                    com.bilibili.pure.BilibiliApp.instance.getString(R.string.str_audio_file_not_found, it.absolutePath)
                )
        }
        is AudioSource.Remote -> {
            val dir = MediaCache.audioDir(context).apply { mkdirs() }
            val target = File(dir, "$cacheKey.m4s")
            if (target.isFile && target.length() > 0) {
                onProgress(PcmProgress(PcmPhase.DOWNLOADING, 1f))
                target
            } else {
                download(source, target, onProgress)
            }
        }
    }

    /**
     * 按「缓存上限」淘汰最久未使用的音频缓存，[keepName] 除外。
     * 下载完成后自动调用，所以实时/离线两条路径都受同一个上限约束。
     */
    fun trimToLimit(keepName: String? = null) {
        val limitBytes = AppSettings.cacheLimitMb.toLong() * 1024 * 1024
        // .part（续传残留）也计入占用，避免中途放弃的下载把目录撑大
        val files = MediaCache.audioDir(context).listFiles { f -> f.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= limitBytes) return
        val oldestFirst = files.filter { it.name != keepName }.sortedBy { it.lastModified() }
        for (file in oldestFirst) {
            if (total <= limitBytes) break
            val length = file.length()
            if (file.delete()) {
                total -= length
                // 同一份缓存的续传残留一起删掉
                if (file.name.endsWith(CACHE_SUFFIX)) {
                    File(file.parentFile, "${file.name}.part").delete()
                }
            }
        }
    }

    // ---------------- 下载 ----------------

    private suspend fun download(
        source: AudioSource.Remote,
        target: File,
        onProgress: suspend (PcmProgress) -> Unit
    ): File {
        // 先写 .part，成功后再原子改名，避免截断文件被当成有效缓存。
        // .part 保留在本地：中断/失败后（或换备用地址）可从断点续传，不必整段重下。
        val part = File(target.parentFile, "${target.name}.part")
        var lastError: Exception? = null
        for (url in listOf(source.url) + source.backupUrls) {
            try {
                val existingBytes = if (part.isFile) part.length() else 0L
                val requestBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", UA)
                    .header("Referer", "https://www.bilibili.com/")
                    .header("Cookie", cookieHeader())
                if (existingBytes > 0) requestBuilder.header("Range", "bytes=$existingBytes-")
                BilibiliApi.httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) throw AudioDownloadHttpException(response.code)
                    // 服务器不支持续传（回 200 而不是 206）时只能从头写
                    val append = existingBytes > 0 && response.code == 206
                    if (existingBytes > 0 && !append) part.delete()
                    val startBytes = if (append) existingBytes else 0L
                    val body = response.body ?: throw IOException(com.bilibili.pure.BilibiliApp.instance.getString(R.string.str_audio_download_empty))
                    val contentLength = body.contentLength()
                    val total = if (contentLength > 0) startBytes + contentLength else -1L
                    body.byteStream().use { input ->
                        FileOutputStream(part, append).use { output ->
                            val buf = ByteArray(64 * 1024)
                            var downloaded = startBytes
                            var lastPercent = -1
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                downloaded += n
                                val percent = if (total > 0) (downloaded * 100 / total).toInt() else 0
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(
                                        PcmProgress(
                                            PcmPhase.DOWNLOADING,
                                            if (total > 0) (downloaded.toFloat() / total) else 0f
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                // 新文件写完后按上限淘汰旧缓存（保留刚下好的这份）
                trimToLimit(target.name)
                return target
            } catch (e: CancellationException) {
                // 保留 .part 以便下次续传
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "下载音频失败: $url", e)
                lastError = e
            }
        }
        throw IOException(
            com.bilibili.pure.BilibiliApp.instance.getString(
                R.string.str_audio_download_failed, lastError?.message ?: ""
            ), lastError
        )
    }

    private fun cookieHeader(): String = buildString {
        append("buvid3=${BilibiliApi.buvid3}")
        if (BilibiliApi.loginCookies.isNotEmpty()) {
            append("; ${BilibiliApi.loginCookies}")
        }
    }

    // ---------------- 解码 ----------------

    private suspend fun decode(
        file: File,
        startSec: Double?,
        endSec: Double?,
        onProgress: suspend (PcmProgress) -> Unit,
        emit: suspend (ShortArray) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val audioFormat = format
                ?: throw IOException(com.bilibili.pure.BilibiliApp.instance.getString(R.string.str_audio_no_track))
            if (trackIndex < 0) throw IOException(
                com.bilibili.pure.BilibiliApp.instance.getString(R.string.str_audio_no_track)
            )
            extractor.selectTrack(trackIndex)

            val durationUs = audioFormat.longOrNull(MediaFormat.KEY_DURATION) ?: -1L
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IOException(com.bilibili.pure.BilibiliApp.instance.getString(R.string.str_audio_unknown_codec))

            // 分段解码：seek 到前一个同步帧（落点通常略早于 start），
            // 从落点连续解码（不丢 pre-roll，否则句首会被切碎，
            // 且词时间戳会失去可推算的原点）；以第一个实际输出 buffer 的 PTS 为锚点。
            val startUs = startSec?.let { (it * 1_000_000).toLong().coerceAtLeast(0L) }
            val endUs = endSec?.let { (it * 1_000_000).toLong() }
            if (startUs != null && startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val landedUs = extractor.sampleTime
                if (landedUs > 0 && endUs != null && landedUs > endUs) {
                    throw IOException(com.bilibili.pure.BilibiliApp.instance.getString(R.string.str_audio_segment_not_found))
                }
            }

            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var resampler: Pcm16MonoResampler? = null
            var lastProgressAt = 0L
            var anchorUs = -1L
            var anchorReported = false

            while (!outputDone) {
                coroutineContext.ensureActive()
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inputBuf = decoder.getInputBuffer(inIndex)
                        val size = if (inputBuf != null) extractor.readSampleData(inputBuf, 0) else -1
                        if (size < 0) {
                            decoder.queueInputBuffer(
                                inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = decoder.outputFormat
                        resampler = Pcm16MonoResampler(
                            inputRate = outFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE)
                                ?: TARGET_SAMPLE_RATE,
                            channels = (outFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT)
                                ?: 1).coerceAtLeast(1),
                            pcmEncoding = outFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING)
                                ?: AudioFormat.ENCODING_PCM_16BIT
                        )
                    }
                    outIndex >= 0 -> {
                        val ptsUs = bufferInfo.presentationTimeUs
                        if (anchorUs < 0 && bufferInfo.size > 0) {
                            anchorUs = ptsUs
                        }
                        if (endUs != null && ptsUs > endUs) {
                            decoder.releaseOutputBuffer(outIndex, false)
                            outputDone = true
                        } else {
                            if (bufferInfo.size > 0) {
                                val outBuf = decoder.getOutputBuffer(outIndex)
                                val r = resampler
                                if (outBuf != null && r != null) {
                                    r.process(outBuf, bufferInfo, emit)
                                }
                            }
                            decoder.releaseOutputBuffer(outIndex, false)
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                            // 锚点建立后立刻上报一次（分段识别需要它换算绝对时间），之后按节流上报
                            val now = SystemClock.elapsedRealtime()
                            if (anchorUs >= 0 && !anchorReported || now - lastProgressAt >= 500) {
                                lastProgressAt = now
                                anchorReported = anchorReported || anchorUs >= 0
                                onProgress(
                                    PcmProgress(
                                        phase = PcmPhase.DECODING,
                                        fraction = if (endUs != null && endUs > anchorUs) {
                                            ((ptsUs - anchorUs).toFloat() / (endUs - anchorUs))
                                                .coerceIn(0f, 1f)
                                        } else if (durationUs > 0) {
                                            (ptsUs.toFloat() / durationUs).coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        },
                                        processedMs = ptsUs / 1000,
                                        durationMs = if (endUs != null) {
                                            (endUs / 1000) - (anchorUs / 1000)
                                        } else if (durationUs > 0) {
                                            durationUs / 1000
                                        } else {
                                            0
                                        },
                                        anchorMs = if (anchorUs >= 0) anchorUs / 1000 else 0L
                                    )
                                )
                            }
                        }
                    }
                }
            }
            resampler?.flush(emit)
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            extractor.release()
        }
    }

    private fun MediaFormat.longOrNull(key: String): Long? =
        if (containsKey(key)) runCatching { getLong(key) }.getOrNull() else null

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    companion object {
        private const val TAG = "AudioPcmPipeline"
        const val TARGET_SAMPLE_RATE = 16000
        private const val OUT_CHUNK = 4096
        private const val CACHE_SUFFIX = ".m4s"
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}

/**
 * 有状态的 PCM16 -> 16kHz 单声道重采样器。
 *
 * 跨块保留上一块最后一帧做线性插值（块边界不产生咔哒声、时长不漂移）；
 * 多声道按帧取平均下混。codec 输出编码支持 16bit / float / 8bit。
 */
internal class Pcm16MonoResampler(
    private val inputRate: Int,
    private val channels: Int,
    private val pcmEncoding: Int,
    private val outputRate: Int = AudioPcmPipeline.TARGET_SAMPLE_RATE
) {
    private val bytesPerSample = when (pcmEncoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> 4
        AudioFormat.ENCODING_PCM_8BIT -> 1
        else -> 2
    }
    private val step = if (outputRate > 0) inputRate.toDouble() / outputRate else 1.0
    private val outBuf = ShortArray(OUT_CHUNK)
    private var outCount = 0
    private var pos = 0.0
    private var last = 0f
    private var hasLast = false

    suspend fun process(
        buffer: java.nio.ByteBuffer,
        info: MediaCodec.BufferInfo,
        emit: suspend (ShortArray) -> Unit
    ) {
        val frames = info.size / (bytesPerSample * channels)
        if (frames <= 0) return
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        val base = info.offset
        val offset = if (hasLast) 1 else 0
        val virtualLen = frames + offset

        fun sampleAt(actualIndex: Int): Float = when {
            actualIndex < 0 -> last
            actualIndex >= frames -> monoAt(buffer, base, frames - 1)
            else -> monoAt(buffer, base, actualIndex)
        }

        while (pos < virtualLen - 1) {
            val i0 = kotlin.math.floor(pos).toInt()
            val frac = (pos - i0).toFloat()
            val s0 = sampleAt(i0 - offset)
            val s1 = sampleAt(i0 + 1 - offset)
            outBuf[outCount++] = toShort(s0 + (s1 - s0) * frac)
            if (outCount == outBuf.size) {
                emit(outBuf.copyOf(outCount))
                outCount = 0
            }
            pos += step
        }
        pos -= (virtualLen - 1)
        last = monoAt(buffer, base, frames - 1)
        hasLast = true
    }

    suspend fun flush(emit: suspend (ShortArray) -> Unit) {
        if (outCount > 0) {
            emit(outBuf.copyOf(outCount))
            outCount = 0
        }
    }

    private fun monoAt(buffer: java.nio.ByteBuffer, base: Int, frameIndex: Int): Float {
        if (channels == 1) return sampleAtByte(buffer, base, frameIndex)
        var sum = 0f
        for (c in 0 until channels) {
            sum += sampleAtByte(buffer, base, frameIndex * channels + c)
        }
        return sum / channels
    }

    private fun sampleAtByte(buffer: java.nio.ByteBuffer, base: Int, sampleIndex: Int): Float =
        when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> buffer.getFloat(base + sampleIndex * 4)
            AudioFormat.ENCODING_PCM_8BIT ->
                ((buffer.get(base + sampleIndex).toInt() and 0xFF) - 128) / 128f
            else -> buffer.getShort(base + sampleIndex * 2) / 32768f
        }

    private fun toShort(sample: Float): Short =
        (sample.coerceIn(-1f, 1f) * 32767f).toInt().toShort()

    private companion object {
        const val OUT_CHUNK = 4096
    }
}
