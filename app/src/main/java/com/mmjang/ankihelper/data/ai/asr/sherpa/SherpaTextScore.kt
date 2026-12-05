package com.mmjang.ankihelper.data.ai.asr.sherpa

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.bilibili.pure.data.asr.engine.AsrEngineRegistry
import com.bilibili.pure.data.asr.engine.AsrWord
import com.bilibili.pure.util.SubtitleParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 文本分（朗读识别）用已下载的 sherpa 模型把整段录音转成文本。
 *
 * 与 Whisper 那条路等价：输入 16kHz 单声道 PCM16 小端字节，输出识别文本，回调在主线程。
 * 流式与离线模型都支持：流式边喂边出字，离线模型在 finish() 时整段解码。
 */
object SherpaTextScore {

    private const val TAG = "SherpaTextScore"

    /** 识别结果回调（主线程）。 */
    interface Callback {
        fun onResult(text: String)
        fun onError(errorMessage: String)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val main = Handler(Looper.getMainLooper())
    private var job: Job? = null

    /** 丢弃在途识别（重录/取消评分时调用）。 */
    fun cancel() {
        job?.cancel()
        job = null
    }

    fun recognize(context: Context, modelId: String, pcm: ByteArray, callback: Callback) {
        cancel()
        val samples = ShortArray(pcm.size / 2) { i ->
            val lo = pcm[i * 2].toInt() and 0xFF
            val hi = pcm[i * 2 + 1].toInt()
            ((hi shl 8) or lo).toShort()
        }
        val appContext = context.applicationContext
        job = scope.launch {
            try {
                val engine = AsrEngineRegistry.engine(SherpaModelManager.ENGINE_ID)
                    ?: throw IllegalStateException("sherpa engine not registered")
                val session = engine.createSession(appContext, modelId)
                val text = try {
                    val words = ArrayList<AsrWord>()
                    words.addAll(session.accept(samples, samples.size))
                    words.addAll(session.finish())
                    SubtitleParser.capitalizeSentence(
                        SubtitleParser.joinRecognizedWords(words.map { it.word })
                    )
                } finally {
                    runCatching { session.close() }
                }
                main.post { callback.onResult(text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "文本分识别失败: $modelId", e)
                main.post { callback.onError(e.message ?: "sherpa recognize failed") }
            }
        }
    }
}
