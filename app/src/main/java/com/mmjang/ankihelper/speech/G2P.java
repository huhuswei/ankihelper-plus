package com.mmjang.ankihelper.speech;

import java.util.ArrayList;
import java.util.List;

/**
 * 规则式 字母→音素（G2P）兜底：仅用于词典和内置词表都查不到的生词。
 * <p>
 * 采用从左到右最长组合匹配，处理常见字母组合与词尾不发音 e。
 * 结果为低置信（调用方 {@code confidence=false} 标记）。
 */
public final class G2P {

    /** 多字母组合规则，按长度降序匹配（元音组合在前）。 */
    private static final String[][] RULES = {
            // 元音组合
            {"eigh", "eɪ"}, {"igh", "aɪ"}, {"ear", "ɪə"}, {"air", "eə"}, {"ure", "ʊə"},
            {"ee", "iː"}, {"ea", "iː"}, {"ai", "eɪ"}, {"ay", "eɪ"}, {"oa", "əʊ"},
            {"oo", "uː"}, {"ou", "aʊ"}, {"ow", "aʊ"}, {"oy", "ɔɪ"}, {"oi", "ɔɪ"},
            {"ie", "iː"}, {"ar", "ɑː"}, {"er", "əː"}, {"ir", "ɜː"}, {"ur", "ɜː"},
            {"or", "ɔː"}, {"au", "ɔː"}, {"aw", "ɔː"}, {"ey", "eɪ"},
            // 辅音组合
            {"sh", "ʃ"}, {"ch", "tʃ"}, {"th", "θ"}, {"ck", "k"}, {"ph", "f"},
            {"wh", "w"}, {"ng", "ŋ"}, {"nk", "ŋk"}, {"qu", "kw"}, {"gh", ""},
            {"kn", "n"}, {"wr", "r"}
    };

    private G2P() {
    }

    /**
     * 把英文单词转成音素序列。返回空列表表示完全无法识别。
     */
    public static List<Phoneme> parse(String word) {
        List<Phoneme> result = new ArrayList<>();
        if (word == null) {
            return result;
        }
        String w = word.trim().toLowerCase();
        if (w.isEmpty()) {
            return result;
        }
        int i = 0;
        int n = w.length();
        boolean stressed = true; // 第一个音节元音重读
        List<String> raw = new ArrayList<>();
        while (i < n) {
            if (!Character.isLetter(w.charAt(i))) {
                i++;
                continue;
            }
            String matched = null;
            // 最长组合匹配
            for (String[] rule : RULES) {
                if (w.startsWith(rule[0], i)) {
                    matched = rule[1];
                    i += rule[0].length();
                    break;
                }
            }
            if (matched == null) {
                char c = w.charAt(i);
                matched = singleLetter(c);
                i++;
            }
            if (matched.isEmpty()) {
                continue; // 不发音（如 gh）
            }
            raw.add(matched);
        }
        // 词尾不发音 e：移除最后的 "e"（若它是孤立元音且词长 > 2）
        if (raw.size() > 2 && raw.get(raw.size() - 1).equals("e")) {
            raw.remove(raw.size() - 1);
        }
        // 转成 Phoneme，第一个元音标记重音
        for (String s : raw) {
            boolean vowel = IPAPhonemeParser.isVowel(s);
            result.add(new Phoneme(s, vowel, stressed && vowel, IPAPhonemeParser.durationWeight(s)));
            if (vowel) {
                stressed = false;
            }
        }
        return result;
    }

    private static String singleLetter(char c) {
        switch (c) {
            case 'b': return "b";
            case 'c': return "k";
            case 'd': return "d";
            case 'f': return "f";
            case 'g': return "g";
            case 'h': return "h";
            case 'j': return "dʒ";
            case 'k': return "k";
            case 'l': return "l";
            case 'm': return "m";
            case 'n': return "n";
            case 'p': return "p";
            case 'q': return "k";
            case 'r': return "r";
            case 's': return "s";
            case 't': return "t";
            case 'v': return "v";
            case 'w': return "w";
            case 'x': return "ks";
            case 'y': return "j";
            case 'z': return "z";
            case 'a': return "æ";
            case 'e': return "e";
            case 'i': return "ɪ";
            case 'o': return "ɒ";
            case 'u': return "ʌ";
            default: return "";
        }
    }

}
