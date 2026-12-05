package com.mmjang.ankihelper.speech;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 把 IPA 音标字符串切分成音素序列。
 * <p>
 * 处理多字符音素（tʃ dʒ aɪ 等）、长音符号 ː、重音标记 ˈ ˌ；
 * 词典中常见的 "/kəˈrekt/"、"kəˈrekt" 两种形式均支持。
 */
public final class IPAPhonemeParser {

    /** 多字符音素，按长度降序匹配（保证最长优先）。 */
    private static final String[] MULTI_CHAR_PHONEMES = {
            "tʃ", "dʒ", "aɪ", "aʊ", "eɪ", "oʊ", "ɔɪ", "əʊ",
            "ɪə", "eə", "ʊə", "ɔː", "ɑː", "ɜː", "iː", "uː", "ɒː", "eː"
    };

    private static final Set<String> MULTI_SET = new HashSet<>();
    private static final Set<Character> VOWEL_CHARS = new HashSet<>();

    static {
        Collections.addAll(MULTI_SET, MULTI_CHAR_PHONEMES);
        for (char c : new char[]{'a', 'e', 'i', 'o', 'u', 'ə', 'æ', 'ɛ', 'ɪ', 'ɒ', 'ʌ', 'ʊ',
                'ɜ', 'ɝ', 'ɚ', 'ɑ', 'ɔ', 'ɐ'}) {
            VOWEL_CHARS.add(c);
        }
    }

    private IPAPhonemeParser() {
    }

    /**
     * 解析 IPA 串为音素列表。空串或无法识别时返回空列表。
     *
     * @param ipa 形如 "/kəˈrekt/" 或 "kəˈrekt"
     */
    public static List<Phoneme> parse(String ipa) {
        List<Phoneme> result = new ArrayList<>();
        if (ipa == null) {
            return result;
        }
        String s = ipa.trim();
        // 剥离首尾斜杠
        if (s.length() >= 2 && s.charAt(0) == '/' && s.charAt(s.length() - 1) == '/') {
            s = s.substring(1, s.length() - 1).trim();
        }
        if (s.isEmpty()) {
            return result;
        }
        int i = 0;
        boolean stressed = false;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            // 重音标记
            if (c == 'ˈ' || c == 'ˌ' || c == '\'') {
                stressed = true;
                i++;
                continue;
            }
            // 尝试最长匹配（二字符优先）
            String phoneme = null;
            if (i + 1 < n) {
                String two = s.substring(i, i + 2);
                if (MULTI_SET.contains(two)) {
                    phoneme = two;
                }
            }
            if (phoneme == null) {
                // 单字符，可能后跟长音符号
                if (isKnownChar(c)) {
                    phoneme = String.valueOf(c);
                }
            }
            if (phoneme == null) {
                i++;
                continue;
            }
            // 统一字形：词典常使用 ɡ（U+0261 脚本 g）与 ɫ（U+026B 暗 l）表示 g/l，归一化便于显示一致
            if ("ɡ".equals(phoneme)) {
                phoneme = "g";
            } else if ("ɫ".equals(phoneme)) {
                phoneme = "l";
            }
            // 长音合并：若音素是元音且下一个字符是 ː
            if (i + phoneme.length() < n && s.charAt(i + phoneme.length()) == 'ː') {
                phoneme = phoneme + "ː";
                i += phoneme.length();
            } else {
                i += phoneme.length();
            }
            boolean vowel = isVowel(phoneme);
            result.add(new Phoneme(phoneme, vowel, stressed && vowel, durationWeight(phoneme)));
            // 重音标记只作用于紧跟其后的元音
            stressed = false;
        }
        return result;
    }

    private static boolean isKnownChar(char c) {
        return VOWEL_CHARS.contains(c)
                || "pbtdkgfvszʃʒθðmnŋlrhjwʔxqɹβɣʝʎɲɾɡɫ".indexOf(c) >= 0;
    }

    static boolean isVowel(String symbol) {
        if (symbol.endsWith("ː")) {
            return true;
        }
        if (MULTI_SET.contains(symbol)) {
            char c0 = symbol.charAt(0);
            return "aeiouəæɛɪɒʌʊɜɑɔ".indexOf(c0) >= 0;
        }
        return symbol.length() == 1 && VOWEL_CHARS.contains(symbol.charAt(0));
    }

    /** 时长先验：塞音最短，元音/双元音最长。 */
    static float durationWeight(String symbol) {
        if (isVowel(symbol)) {
            return symbol.endsWith("ː") || symbol.length() > 1 ? 1.2f : 1.0f;
        }
        if (symbol.equals("tʃ") || symbol.equals("dʒ")) {
            return 0.7f;
        }
        char c0 = symbol.charAt(0);
        if (c0 == 'l' || c0 == 'r' || c0 == 'w' || c0 == 'j') {
            return 0.8f;
        }
        if (c0 == 'm' || c0 == 'n' || c0 == 'ŋ') {
            return 0.7f;
        }
        if (c0 == 'p' || c0 == 'b' || c0 == 't' || c0 == 'd' || c0 == 'k' || c0 == 'g') {
            return 0.35f;
        }
        return 0.6f; // 擦音等
    }
}
