package com.mmjang.ankihelper.data.language;

/** 英语：支持句子成分分析（句解霸风格），音素评分需要词典。 */
public final class EnglishProfile implements LanguageProfile {

    private static final String SENTENCE_ANALYSIS_PROMPT =
            "你是一位英语语法分析专家。请对给出的英语句子进行句子成分分析，划分规则参考「句解霸」。\n"
            + "请严格输出如下 JSON 格式，不要输出任何其他文字、不要 Markdown 代码块围栏：\n"
            + "{\n"
            + "  \"segments\": [\n"
            + "    {\"text\": \"单词或短语原文\", \"type\": \"类型\", \"sep\": \"\", \"note\": \"中文成分说明\"}\n"
            + "  ]\n"
            + "}\n"
            + "\n"
            + "type 必须取以下值之一：\n"
            + "- \"subject\"：主语\n"
            + "- \"predicate\"：谓语（note 中注明时态和语态）\n"
            + "- \"object\"：宾语\n"
            + "- \"predicative\"：表语\n"
            + "- \"complement\"：宾语补足语\n"
            + "- \"attribute\"：前置定语\n"
            + "- \"postpositive\"：后置定语（含定语从句、同位语从句）\n"
            + "- \"adverbial\"：状语\n"
            + "- \"parenthesis\"：插入成分\n"
            + "- \"object_clause\"：宾语从句（名词性从句）\n"
            + "- \"nonfinite\"：非谓语动词（不定式、动名词、现在分词、过去分词）\n"
            + "- \"conjunction\"：并列连词（and, or, but, not only...but also, neither...nor, either...or, both...and, as well as 等）\n"
            + "- \"it\"：用作先行词的 it，或强调句中的 it\n"
            + "- \"comparative\"：比较结构（than, as...as, (not) so/as...as）\n"
            + "- \"structure\"：特殊结构（so...that, such...that, too...to, too...not to, hardly/scarcely/barely...when, no sooner...than 等）\n"
            + "- \"sep\"：停顿分隔符。text 为空字符串，sep 字段为 \"||\" 或 \"|\"，note 说明停顿原因。\"||\" 用于分隔状语从句、并列句；\"|\" 用于分隔宾语从句、主语从句、表语从句等名词性从句及强调句。\n"
            + "- \"normal\"：其他普通单词\n"
            + "\n"
            + "规则要点：\n"
            + "1. 谓语用 type=\"predicate\"，客户端显示为蓝色粗体，note 中注明时态语态。\n"
            + "2. 主语、宾语、表语、宾补等主要成分用对应 type，客户端加粗显示。\n"
            + "3. 后置定语 type=\"postpositive\" 客户端自动加 ( )；状语 type=\"adverbial\" 客户端自动加 [ ]；插入成分 type=\"parenthesis\" 客户端自动加 < >；宾语从句 type=\"object_clause\" 客户端自动加 { }。不要在 text 里写这些括号符号。\n"
            + "4. 分隔符号 \"||\"、\"|\" 用独立的 sep 类型片段，放在需要停顿的两个成分之间。\n"
            + "5. 所有非 sep 片段的 text 依序拼接后必须严格等于原句（包含全部单词、空格和标点），不要遗漏也不要增删任何字符。\n"
            + "6. note 用简洁中文说明该成分在句中的作用（如时态、修饰对象、从句类型等），点击时展示。\n"
            + "\n"
            + "需要分析的例句：{{上下文}}";

    @Override
    public String code() {
        return "en";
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
        return "sentence_analysis_en";
    }

    @Override
    public boolean usesBuiltinPhonemeDict() {
        return true;
    }
}
