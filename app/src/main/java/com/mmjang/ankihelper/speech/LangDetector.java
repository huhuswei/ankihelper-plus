package com.mmjang.ankihelper.speech;

import android.content.Context;
import android.text.TextUtils;

import com.mmjang.ankihelper.MyApplication;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 文本语言识别的统一门面：按顺序询问一条可插拔的 {@link LanguageDetector} 链，
 * 第一个给出结果的识别器胜出，全部无法判定时回退 {@link #DEFAULT_CODE}。
 * <p>
 * 默认链（见 {@link #defaultChain()}）：
 * <ol>
 *   <li>{@link ScriptHeuristicDetector}：日/中/韩/俄/阿/泰等专属书写系统，高置信；</li>
 *   <li>{@link AccentHintDetector}：单 token 的变音符辅助，纠偏短词误判；</li>
 *   <li>{@link FastTextDetector}：离线 lid.176 统计模型，通用兜底。</li>
 * </ol>
 * 二次开发要换/加识别能力（在线识别、用户词典规则、领域模型等），实现
 * {@link LanguageDetector} 后调用 {@link #setChain(List)} 装配即可，
 * 所有调用方（{@link #detect(String)} 的静态 API）保持不变。
 * <p>
 * 结果按文本缓存（识别是文本的纯函数），{@link #setChain(List)} 会自动清空缓存。
 */
public final class LangDetector {

    /** 识别不出语言时的兜底语言。 */
    public static final String DEFAULT_CODE = "en";

    /** 识别结果缓存上限。 */
    private static final int CACHE_MAX = 1024;

    /** 文本 → 语言码 LRU 缓存。 */
    private static final Map<String, String> CACHE =
            new LinkedHashMap<String, String>(CACHE_MAX, 0.75f, true);

    private static volatile List<LanguageDetector> sChain = defaultChain();

    private LangDetector() {
    }

    /** 默认识别链：字符区间 → 变音符 → FastText。 */
    public static List<LanguageDetector> defaultChain() {
        return Collections.unmodifiableList(Arrays.asList(
                new ScriptHeuristicDetector(),
                new AccentHintDetector(),
                new FastTextDetector()));
    }

    /** 当前识别链（只读）。 */
    public static List<LanguageDetector> chain() {
        return sChain;
    }

    /**
     * 替换识别链（供二次开发装配自定义识别器）。
     * 传空或 null 时恢复默认链；同时清空识别缓存，避免旧结果残留。
     */
    public static void setChain(List<LanguageDetector> chain) {
        sChain = (chain == null || chain.isEmpty())
                ? defaultChain()
                : Collections.unmodifiableList(new ArrayList<>(chain));
        invalidateCache();
    }

    /** 全局识别：使用 Application Context。 */
    public static String detect(String text) {
        return detect(MyApplication.getContext(), text);
    }

    /** 识别文本语言；无有效结果返回 {@link #DEFAULT_CODE}。结果按文本缓存。 */
    public static String detect(Context context, String text) {
        if (TextUtils.isEmpty(text)) {
            return DEFAULT_CODE;
        }
        synchronized (CACHE) {
            String cached = CACHE.get(text);
            if (cached != null) {
                return cached;
            }
        }
        String code = DEFAULT_CODE;
        for (LanguageDetector detector : sChain) {
            String result = detector.detect(context, text);
            if (result != null && !result.trim().isEmpty()) {
                code = result.trim().toLowerCase(Locale.ROOT);
                break;
            }
        }
        synchronized (CACHE) {
            if (CACHE.size() >= CACHE_MAX) {
                CACHE.clear();
            }
            CACHE.put(text, code);
        }
        return code;
    }

    /**
     * 文本是否带「强语言特征」：含专属书写系统字符或语言特有变音字母。
     * 命中说明语言判定可靠，调用方（如音素评分的跨语言回退）不应改写该判定。
     */
    public static boolean hasStrongLanguageFeature(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        if (ScriptHeuristicDetector.scriptLang(text) != null) {
            return true;
        }
        return AccentHintDetector.hasAccentFeature(text);
    }

    /** 清空识别结果缓存（识别规则/链路变化后调用）。 */
    public static void invalidateCache() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    /** 后台预热整条识别链（避免首次在 UI 线程触发模型解析卡顿）。 */
    public static void warmUp() {
        Context context = MyApplication.getContext();
        for (LanguageDetector detector : sChain) {
            detector.warmUp(context);
        }
    }
}
