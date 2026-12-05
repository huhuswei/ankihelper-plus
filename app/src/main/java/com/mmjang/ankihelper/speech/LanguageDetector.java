package com.mmjang.ankihelper.speech;

import android.content.Context;

/**
 * 文本语言识别的一环。
 * <p>
 * {@link LangDetector} 按注册顺序依次询问链上的识别器，第一个给出非空结果者胜出，
 * 全部返回 null 时回退 {@code "en"}。这样「识别能力」可以按需增删：
 * 例如接入在线识别、用户自定义词典规则，只需实现本接口并用
 * {@link LangDetector#setChain(java.util.List)} 装配，不必改动任何调用方。
 */
public interface LanguageDetector {

    /**
     * 识别语言。
     *
     * @return ISO 639-1 语言码（小写，如 {@code "en"}）；无法判定返回 {@code null}，
     *         由链上的下一个识别器继续处理。
     */
    String detect(Context context, String text);

    /** 识别器名称（用于日志与调试）。 */
    String name();

    /**
     * 后台预热（可选，默认空实现）。
     * 需要加载模型的识别器可在这里提前加载，避免首次调用落在主线程上。
     */
    default void warmUp(Context context) {
    }
}
