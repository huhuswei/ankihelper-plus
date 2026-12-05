package com.mmjang.ankihelper.speech;

import android.content.Context;

import java.util.Locale;

/**
 * 变音符启发：对「单个拉丁 token」（常见于单词评测）先用语言特有变音符判定。
 * <p>
 * FastText 对短西语/葡语/法语词容易误判成英文（实测 león→en、café→fr、está→pt），
 * 这一环只在单 token 时介入，不干扰整句的统计判定。
 */
public final class AccentHintDetector implements LanguageDetector {

    /** 单 token 的字母数上限（超过则认为是句子，交给统计模型）。 */
    private static final int MAX_SINGLE_TOKEN_LETTERS = 16;

    /** 强特征字母集：西语 ñ/¿/¡、德语 ß/äöü、法语 ç/œ/æ、葡语 ãõ 及常见重音元音。 */
    private static final String STRONG_ACCENT_CHARS =
            "ñÑ¿¡ßäöüÄÖÜçœæãõåøæðþığáéíóúÁÉÍÓÚ";

    @Override
    public String name() {
        return "accent-hint";
    }

    @Override
    public String detect(Context context, String text) {
        if (!isSingleToken(text)) {
            return null;
        }
        return accentedLang(text);
    }

    /** 是否单 token 短文本（用于变音符辅助判定）。 */
    public static boolean isSingleToken(String text) {
        if (text == null) {
            return false;
        }
        String t = text.trim();
        if (t.isEmpty()) {
            return false;
        }
        for (int i = 0; i < t.length(); i++) {
            if (Character.isWhitespace(t.charAt(i))) {
                return false;
            }
        }
        // 去掉常见标点后统计有效字母数，避免把标点当特征
        int letters = 0;
        for (int i = 0; i < t.length(); i++) {
            if (Character.isLetter(t.charAt(i))) {
                letters++;
            }
        }
        return letters > 0 && letters <= MAX_SINGLE_TOKEN_LETTERS;
    }

    /**
     * 语言特有变音符/符号启发（仅当文本足够短时用于纠偏 FastText 的单词误判）。
     * 返回 null 表示无强特征。
     */
    public static String accentedLang(String text) {
        if (text == null) {
            return null;
        }
        String t = text.toLowerCase(Locale.ROOT);
        if (t.indexOf('ñ') >= 0 || t.indexOf('¿') >= 0 || t.indexOf('¡') >= 0) {
            return "es";
        }
        if (t.indexOf('ß') >= 0) {
            return "de";
        }
        // ü 在德语（über/süß）与西语（pingüino）都出现且都高频，不单独作特征，交 FastText 判断
        boolean hasGerman = hasAny(t, "äö");
        boolean hasFrench = hasAny(t, "àâçèêëîïôùûÿœæ");
        boolean hasPortuguese = hasAny(t, "ãõ");
        if (hasPortuguese) {
            return "pt";
        }
        if (hasFrench) {
            return "fr";
        }
        if (hasGerman) {
            return "de";
        }
        // á/é/í/ó/ú：西语正字法最常用重音。FastText 对许多短西语词会误判成 en/pt/fr/sk 等
        // （实测 león→en、fácil→sk、está→pt、café→fr…），这里把重音元音也作为西语特征，
        // 避免西语词被其它语言词典/模型接管。法语同形词（café）会一并归 es，属可接受取舍。
        if (hasAny(t, "áéíóú")) {
            return "es";
        }
        return null;
    }

    /** 文本是否带语言特有的强特征字母（供跨语言回退判定使用；与具体识别结果无关）。 */
    public static boolean hasAccentFeature(String text) {
        return text != null && hasAny(text, STRONG_ACCENT_CHARS);
    }

    private static boolean hasAny(String s, String chars) {
        for (int i = 0; i < chars.length(); i++) {
            if (s.indexOf(chars.charAt(i)) >= 0) {
                return true;
            }
        }
        return false;
    }
}
