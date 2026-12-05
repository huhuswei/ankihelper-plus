package com.mmjang.ankihelper.data.ai.asr.sherpa

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflinePunctuation
import com.k2fsa.sherpa.onnx.OfflinePunctuationConfig
import com.k2fsa.sherpa.onnx.OfflinePunctuationModelConfig

/**
 * 可选标点模型（中英 ct-transformer）：给识别文本补标点，并按标点断句。
 * 模型未下载时返回 null，字幕保持无标点（不影响识别本身）。
 */
object SherpaPunctuation {

    private const val TAG = "SherpaPunctuation"

    private val lock = Any()
    private var cachedPath: String? = null
    private var cached: OfflinePunctuation? = null

    private fun instance(context: Context): OfflinePunctuation? {
        val path = SherpaModelManager.punctuationModelPath(context) ?: return null
        synchronized(lock) {
            cached?.let { if (cachedPath == path) return it }
            cached?.let { runCatching { it.release() } }
            cached = null
            cachedPath = null
            return try {
                OfflinePunctuation(
                    config = OfflinePunctuationConfig(
                        model = OfflinePunctuationModelConfig(ctTransformer = path, numThreads = 2)
                    )
                ).also {
                    cached = it
                    cachedPath = path
                    Log.i(TAG, "标点模型已加载")
                }
            } catch (e: Exception) {
                Log.e(TAG, "标点模型加载失败", e)
                null
            }
        }
    }

    fun isAvailable(context: Context): Boolean =
        SherpaModelManager.punctuationModelPath(context) != null

    /** 给一段文本补标点；模型不可用/失败时返回 null。 */
    fun addPunctuation(context: Context, text: String): String? {
        if (text.isBlank()) return null
        val punctuation = instance(context) ?: return null
        return runCatching { punctuation.addPunctuation(text) }
            .onFailure { Log.w(TAG, "标点处理失败", it) }
            .getOrNull()
    }

    /** 释放已加载的标点模型（删除模型时调用）。 */
    fun release() {
        synchronized(lock) {
            cached?.let { runCatching { it.release() } }
            cached = null
            cachedPath = null
        }
    }
}
