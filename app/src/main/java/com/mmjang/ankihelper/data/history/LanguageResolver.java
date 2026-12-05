package com.mmjang.ankihelper.data.history;

import android.text.TextUtils;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.speech.LangDetector;

import java.util.List;
import java.util.Locale;

/**
 * 卡片「有效语言」的唯一解析入口。
 * <p>
 * 优先级链（高 → 低）：
 * <ol>
 *   <li>{@link HistoryPOJO#getLanguage()}：记录级显式语言（用户在卡片上手动指定）；</li>
 *   <li>所属预览项组的 {@link HistoryPreviewGroup#getLanguage()}：用户显式配置的组语言；</li>
 *   <li>文本识别：例句优先、单词兜底（{@link LangDetector}）；</li>
 *   <li>{@link #DEFAULT_CODE}：终兜底。</li>
 * </ol>
 * 历史页「按语言分组」、卡片渲染、TTS、音素评分、句子分析等所有需要「这张卡片是什么语言」
 * 的地方都必须走这里，避免同一概念在多处各自推导后互相漂移。
 * <p>
 * 只有第 ③ 环（纯文本识别）会被缓存，且缓存放在 {@link LangDetector} 内部；
 * 第 ①② 环依赖可变配置（组语言/记录显式语言），不缓存，改配置后立即生效。
 * <p>
 * 语言码统一为小写 ISO 639-1（如 {@code "en"}/{@code "zh"}）；{@link #UNSPECIFIED} 表示「未指定」。
 */
public final class LanguageResolver {

    /** 未指定语言（与 {@link HistoryPreviewGroup} 组语言空串语义一致）。 */
    public static final String UNSPECIFIED = "";
    /** 识别不出语言时的兜底语言。 */
    public static final String DEFAULT_CODE = "en";

    private LanguageResolver() {
    }

    /** 记录的有效语言（ISO2 小写）；{@code history} 为空时返回 {@link #DEFAULT_CODE}。 */
    public static String of(HistoryPOJO history) {
        if (history == null) {
            return DEFAULT_CODE;
        }
        String explicit = normalize(history.getLanguage());
        if (explicit != null) {
            return explicit;
        }
        String fromGroup = ofGroup(history.getPreviewGroupId());
        if (fromGroup != null) {
            return fromGroup;
        }
        return detect(textOf(history));
    }

    /** 预览项组配置的语言；未配置或组不存在返回 {@code null}（表示「未指定」）。 */
    public static String ofGroup(String groupId) {
        Settings settings = Settings.getInstance(MyApplication.getContext());
        HistoryPreviewGroup group = settings.getPreviewGroup(groupId);
        return group == null ? null : normalize(group.getLanguage());
    }

    /** 用于语言识别的文本：例句优先、单词兜底；都没有返回 null。 */
    public static String textOf(HistoryPOJO history) {
        if (history == null) {
            return null;
        }
        String sentence = history.getSentence();
        if (!TextUtils.isEmpty(sentence) && !sentence.trim().isEmpty()) {
            return sentence;
        }
        return history.getWord();
    }

    /** 文本识别（唯一识别入口）；空文本返回 {@link #DEFAULT_CODE}。缓存由 {@link LangDetector} 负责。 */
    public static String detect(String text) {
        if (TextUtils.isEmpty(text)) {
            return DEFAULT_CODE;
        }
        return LangDetector.detect(text);
    }

    /**
     * 清空文本识别缓存。
     * 识别链路被替换（{@link LangDetector#setChain(List)} 已自动处理）或识别规则可配置时使用。
     */
    public static void invalidateDetectCache() {
        LangDetector.invalidateCache();
    }

    /** 语言码 → 当前界面语言下的语言名（如 英语/English/中文）；空码返回 {@link #DEFAULT_CODE} 的语言名。 */
    public static String label(String code) {
        String normalized = normalize(code);
        if (normalized == null) {
            normalized = DEFAULT_CODE;
        }
        String name = new Locale(normalized).getDisplayLanguage();
        return (name == null || name.isEmpty()) ? normalized.toUpperCase(Locale.ROOT) : name;
    }

    /** 语言码去空白转小写；空白/空串返回 {@code null}（视为未指定）。 */
    public static String normalize(String code) {
        if (code == null) {
            return null;
        }
        String trimmed = code.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }
}
