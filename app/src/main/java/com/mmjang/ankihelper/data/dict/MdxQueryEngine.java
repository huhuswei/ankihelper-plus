package com.mmjang.ankihelper.data.dict;

import android.content.Context;

import com.cy.mdict.MdictUtil;
import com.mmjang.ankihelper.data.dict.JPDeinflector.Deinflection;
import com.mmjang.ankihelper.data.dict.JPDeinflector.Deinflector;
import com.mmjang.ankihelper.data.dict.mdict.MdictInformation;
import com.mmjang.ankihelper.util.FormUtils;
import com.mmjang.ankihelper.util.RegexUtil;
import com.mmjang.ankihelper.util.WanaKanaJava;

import java.io.IOException;
import java.util.ArrayList;
import java.util.function.Consumer;

/**
 * 共享查询引擎：封装 MDX 查询的语言特定逻辑（日语变形/英语 forms）。
 *
 * Mdict 和 MultiMdx 都使用此引擎进行词形展开查询，唯一区别在于
 * 各自使用自己的 fromResultsToDefinition() 构建 Definition。
 */
public class MdxQueryEngine {

    private static WanaKanaJava mWanaKanaJava;

    /**
     * 流式查询：对 keyword 应用语言特定的词形变化处理，逐条回调原始数据。
     *
     * @param key        原始查询词
     * @param mdx        低层 MDX 句柄
     * @param info       词典语言信息
     * @param context    Android context
     * @param onRawEntry 每找到一个结果回调 {keyword, htmlContent}
     * @param onComplete 当前词典处理完毕回调
     */
    public static void queryWithFormsStream(
            String key,
            com.cy.mdict.Mdict mdx,
            MdictInformation info,
            Context context,
            Consumer<String[]> onRawEntry,
            Runnable onComplete
    ) throws IOException {
        if (key == null || mdx == null) {
            onComplete.run();
            return;
        }

        final boolean[] hasResults = {false};

        switch (info.getDictLang()) {
            case DictLanguageType.JPN:
                // 用mdict词典查词性形态变化
                ArrayList<String> deflectResult = FormUtils.getJForms(key);
                if (deflectResult.size() > 0) {
                    for (String deflectedWord : deflectResult) {
                        queryStream(deflectedWord, mdx, onRawEntry, hasResults);
                    }
                }
                if (!hasResults[0]) {
                    if (mWanaKanaJava == null) {
                        mWanaKanaJava = new WanaKanaJava(false);
                    }
                    String hiraganaKey = key;
                    if (mWanaKanaJava.isKatakana(key) || RegexUtil.isEnglish(key)) {
                        hiraganaKey = mWanaKanaJava.toHiragana(key);
                    }
                    queryStream(hiraganaKey, mdx, onRawEntry, hasResults);
                    for (Deinflection df : Deinflector.deinflect(hiraganaKey)) {
                        queryStream(df.getBaseForm(), mdx, onRawEntry, hasResults);
                    }
                }
                break;

            case DictLanguageType.ENG:
                queryStream(key, mdx, onRawEntry, hasResults);
                String[] formsEn = FormsUtil.getInstance(context).getForms(key);
                for (String f : formsEn) {
                    if (!f.equals(key)) {
                        queryStream(f, mdx, onRawEntry, hasResults);
                    }
                }
                break;
        }

        // 如果以上都无结果，用原词直接查
        if (!hasResults[0]) {
            queryStream(key, mdx, onRawEntry, hasResults);
        }

        onComplete.run();
    }

    private static void queryStream(
            String q, com.cy.mdict.Mdict mdx,
            Consumer<String[]> onEntry, boolean[] hasResults
    ) throws IOException {
        MdictUtil.queryWordDetailsStream(q, mdx, htmlContent -> {
            hasResults[0] = true;
            onEntry.accept(new String[]{q, htmlContent});
        });
    }
}
