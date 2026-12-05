package com.mmjang.ankihelper.data.language;

/**
 * 一种语言的「卡片能力」声明。
 * <p>
 * 历史上这些能力以 {@code "en".equals(lang) || "zh".equals(lang)} 之类的 if-else 散落在
 * 卡片适配器、预览项编辑页、卡片页里，导致新增一种语言必须翻遍 UI 代码。
 * 现在改为：一个语言 = 一个 {@code LanguageProfile} 实现 + 在
 * {@link LanguageProfiles#register(LanguageProfile)} 注册，
 * 未注册的语言自动落到「全部能力关闭」的默认档，UI 无需改动。
 * <p>
 * 只声明与「语言」本身相关的能力；与某本词典/某个模型相关的可用性由各自的 Manager 判断。
 */
public interface LanguageProfile {

    /** ISO2 语言码（小写，如 {@code "en"}）。 */
    String code();

    /** 是否支持 AI 句子成分分析（需要专用提示词与片段类型解析规则）。 */
    default boolean supportsSentenceAnalysis() {
        return false;
    }

    /**
     * 句子成分分析的提示词；{@link #supportsSentenceAnalysis()} 为 true 时必须返回非空。
     * 其中的 {@code {{上下文}}} 占位符会被替换为待分析例句。
     */
    default String sentenceAnalysisPrompt() {
        return "";
    }

    /**
     * 句子分析结果在 ai_share 表复用的按钮 id。
     * 按语言分开，避免中英文例句的分析结果互相串缓存。
     */
    default String sentenceAnalysisShareId() {
        return "sentence_analysis_" + code();
    }

    /**
     * 音素评分是否必须依赖音素词典。
     * 中文按字/拼音评分，不需要词典，因此为 false；同时这类语言也不作为跨语言评分回退候选
     * （见 {@code HistoryCardActivity#fallbackScoringLang}）。
     */
    default boolean requiresPhonemeDict() {
        return true;
    }

    /**
     * 评分单元是否按「字」切分（无空格分词的语言）。
     * 影响音素评分的逐单元着色方式。
     */
    default boolean tokenizeByCharacter() {
        return false;
    }

    /**
     * 该语言的音素解析是否可直接使用内置（随 APK 打包的英语 Collins/Ode2）词典。
     * 目前仅英语为 true；打包了其它语言的内置词典后，其 Profile 可覆盖为 true。
     */
    default boolean usesBuiltinPhonemeDict() {
        return false;
    }
}
