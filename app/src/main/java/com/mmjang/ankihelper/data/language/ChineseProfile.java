package com.mmjang.ankihelper.data.language;

/**
 * 中文：支持句子分析（现代文/文言文/诗词），音素评分按字发音，不需要音素词典。
 */
public final class ChineseProfile implements LanguageProfile {

    /** 中文句子分析提示词：覆盖现代汉语成分、文言文（词类活用/虚词/通假/特殊句式）与诗词（修辞/意象/炼字）。 */
    private static final String SENTENCE_ANALYSIS_PROMPT =
            "你是一位中文语言分析专家。请对给出的中文句子进行语言分析，先判断它属于现代文、文言文还是诗词，"
            + "再按相应的语法/修辞规则分析。请严格输出如下 JSON 格式，不要输出任何其他文字、不要 Markdown 代码块围栏：\n"
            + "{\n"
            + "  \"segments\": [\n"
            + "    {\"text\": \"字词或短语原文\", \"type\": \"类型\", \"sep\": \"\", \"note\": \"中文说明\"}\n"
            + "  ]\n"
            + "}\n"
            + "\n"
            + "type 按文体取以下值之一：\n"
            + "现代汉语（现代文句子成分）：\n"
            + "- \"subject\"：主语\n"
            + "- \"predicate\"：谓语（note 注明谓语类型：动词/形容词/名词/主谓短语等）\n"
            + "- \"object\"：宾语\n"
            + "- \"attribute\"：定语\n"
            + "- \"adverbial\"：状语\n"
            + "- \"complement\"：补语（述补结构中的补语，如「跑得〈快〉」的「快」）\n"
            + "- \"center\"：中心语\n"
            + "文言文：\n"
            + "- 成分类同上（subject/predicate/object/attribute/adverbial/complement）\n"
            + "- \"flexion\"：词类活用（名词作动词、形容词作名词、使动、意动、为动等，note 注明活用方式）\n"
            + "- \"empty_word\"：虚词（之、其、而、以、于、为、乃、则、且、若、所、者、乎、焉 等，note 注明词性与用法）\n"
            + "- \"tongjia\"：通假字（note 注明通作哪个字、什么意思）\n"
            + "- \"special_sentence\"：特殊句式（宾语前置、状语后置、定语后置、判断句、被动句、省略句），"
            + "text 为该句式的关键标志字词，note 注明句式类型与还原后的语序\n"
            + "诗词：\n"
            + "- 成分类同上（subject/predicate/object/attribute/adverbial/complement）\n"
            + "- \"rhetoric\"：修辞手法（对仗、比喻、拟人、夸张、借代、互文、用典、双关、叠词等，note 注明修辞类型）\n"
            + "- \"imagery\"：意象（如「明月」「孤舟」「雁」「柳」，note 说明意象的典型含义与情感色彩）\n"
            + "- \"key_word\"：炼字/诗眼/关键词（精妙的字或词，note 说明表达效果）\n"
            + "通用：\n"
            + "- \"sep\"：停顿分隔。text 为空字符串，sep 字段为 \"|\"（文言文句读处、诗词节奏停顿处、现代文分句边界），"
            + "note 说明停顿原因\n"
            + "- \"normal\"：其他普通字词\n"
            + "\n"
            + "规则要点：\n"
            + "1. 谓语用 \"predicate\"，客户端显示为蓝色粗体。\n"
            + "2. 主语、宾语、定语、状语、补语等成分用对应 type，客户端加粗显示。\n"
            + "3. 词类活用、虚词、通假、特殊句式、修辞、意象、炼字等用对应 type，客户端特殊着色并显示说明。\n"
            + "4. \"sep\" 用于停顿分隔（现代文分句、文言文句读、诗词节奏），text 为空，sep 字段为 \"|\"。\n"
            + "5. 所有非 sep 片段的 text 依序拼接后应约等于原句（包含标点），客户端以原句为基准显示，"
            + "所以 text 不需要纠结空格细节，但字词与顺序必须准确。\n"
            + "6. note 用简洁中文说明该字词/成分在句中的作用，点击时展示。\n"
            + "\n"
            + "需要分析的句子：{{上下文}}";

    @Override
    public String code() {
        return "zh";
    }

    @Override
    public boolean supportsSentenceAnalysis() {
        return true;
    }

    @Override
    public String sentenceAnalysisPrompt() {
        return SENTENCE_ANALYSIS_PROMPT;
    }

    @Override
    public String sentenceAnalysisShareId() {
        return "sentence_analysis_zh";
    }

    @Override
    public boolean requiresPhonemeDict() {
        return false;
    }

    @Override
    public boolean tokenizeByCharacter() {
        return true;
    }
}
