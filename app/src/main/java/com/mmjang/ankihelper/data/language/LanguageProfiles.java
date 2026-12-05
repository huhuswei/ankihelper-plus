package com.mmjang.ankihelper.data.language;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 语言能力注册表：语言码 → {@link LanguageProfile}。
 * <p>
 * 二次开发新增语言时只需：
 * <pre>
 *   LanguageProfiles.register(new JapaneseProfile());
 * </pre>
 * 未注册的语言返回 {@link #NONE}（全部能力关闭），因此 UI 不需要为「未知语言」写分支。
 * 注册表按插入顺序保留，便于调试与展示。
 * <p>
 * 本包只描述「语言本身有什么能力」，不依赖任何具体业务模块（历史卡片、语音评分等都可依赖它）。
 */
public final class LanguageProfiles {

    private static final Map<String, LanguageProfile> REGISTRY = new LinkedHashMap<>();

    /** 未收录语言的默认档：不支持句子分析、音素评分需要词典。 */
    private static final LanguageProfile NONE = new LanguageProfile() {
        @Override
        public String code() {
            return "";
        }
    };

    static {
        register(new EnglishProfile());
        register(new ChineseProfile());
    }

    private LanguageProfiles() {
    }

    /** 注册/覆盖一种语言的能力；{@code code()} 为空的实现会被忽略。 */
    public static synchronized void register(LanguageProfile profile) {
        if (profile == null) {
            return;
        }
        String code = normalize(profile.code());
        if (code.isEmpty()) {
            return;
        }
        REGISTRY.put(code, profile);
    }

    /** 取某语言的能力；未注册返回 {@link #NONE}（永不为 null）。 */
    public static synchronized LanguageProfile of(String code) {
        LanguageProfile profile = REGISTRY.get(normalize(code));
        return profile == null ? NONE : profile;
    }

    /** 该语言是否支持 AI 句子成分分析。 */
    public static boolean supportsSentenceAnalysis(String code) {
        return of(code).supportsSentenceAnalysis();
    }

    /** 该语言的句子分析结果共享按钮 id（按语言分开，避免串缓存）。 */
    public static String sentenceAnalysisShareId(String code) {
        return of(code).sentenceAnalysisShareId();
    }

    /** 该语言的句子分析提示词。 */
    public static String sentenceAnalysisPrompt(String code) {
        return of(code).sentenceAnalysisPrompt();
    }

    /** 该语言音素评分是否必须有音素词典。 */
    public static boolean requiresPhonemeDict(String code) {
        return of(code).requiresPhonemeDict();
    }

    /** 该语言评分单元是否按「字」切分（中文等无空格分词的语言）。 */
    public static boolean tokenizeByCharacter(String code) {
        return of(code).tokenizeByCharacter();
    }

    /** 该语言是否可直接使用内置（英语 Collins/Ode2）音素词典。 */
    public static boolean usesBuiltinPhonemeDict(String code) {
        return of(code).usesBuiltinPhonemeDict();
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }
}
