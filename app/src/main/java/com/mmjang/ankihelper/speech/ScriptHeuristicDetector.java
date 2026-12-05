package com.mmjang.ankihelper.speech;

import android.content.Context;

/**
 * 字符区间启发：识别带有专属书写系统的语言（日/中/韩/俄/阿拉伯/泰）。
 * <p>
 * 这类语言在文本里出现特征字符即可高置信判定，优先于统计模型，
 * 避免 FastText 在 CJK/假名上的噪声。
 */
public final class ScriptHeuristicDetector implements LanguageDetector {

    @Override
    public String name() {
        return "script-heuristic";
    }

    @Override
    public String detect(Context context, String text) {
        return scriptLang(text);
    }

    /** 命中返回语言码，未命中返回 null。 */
    public static String scriptLang(String text) {
        if (text == null) {
            return null;
        }
        // 假名先于汉字：日文含汉字，若先判汉字会误归中文
        if (containsRange(text, '\u3040', '\u309F') || containsRange(text, '\u30A0', '\u30FF')) {
            return "ja";
        }
        if (containsRange(text, '\u4E00', '\u9FFF')) {
            return "zh";
        }
        if (containsRange(text, '\uAC00', '\uD7AF')) {
            return "ko";
        }
        if (containsRange(text, '\u0400', '\u04FF')) {
            return "ru";
        }
        if (containsRange(text, '\u0600', '\u06FF')) {
            return "ar";
        }
        if (containsRange(text, '\u0E00', '\u0E7F')) {
            return "th";
        }
        return null;
    }

    /** 文本是否含某一字符区间内的字符（含专属书写系统 = 强语言特征）。 */
    public static boolean containsRange(String text, char from, char to) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= from && c <= to) {
                return true;
            }
        }
        return false;
    }
}
