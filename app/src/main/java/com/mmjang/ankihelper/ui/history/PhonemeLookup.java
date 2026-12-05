package com.mmjang.ankihelper.ui.history;

import com.mmjang.ankihelper.data.dict.Collins;
import com.mmjang.ankihelper.data.dict.Ode2;
import com.mmjang.ankihelper.speech.G2P;
import com.mmjang.ankihelper.speech.IPAPhonemeParser;
import com.mmjang.ankihelper.speech.Phoneme;
import com.mmjang.ankihelper.speech.PhonemeLexicon;
import com.mmjang.ankihelper.speech.WordPhonemes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 离线音标解析链：下载音素词典 → 本地词典 collins/ode2 → 内置词表 → G2P 兜底。
 * <p>
 * 只在后台线程调用（词典查询涉及 SQLite 打开 / 词典文件读取）。
 */
public final class PhonemeLookup {

    private PhonemeLookup() {
    }

    /**
     * 解析目标文本为逐词音素序列。
     * <p>
     * 单词模式下的目标也可能是一个短语（如 "no idea"），因此总是按空白分词，
     * 逐词解析音素。
     *
     * @param text     目标单词/短语或例句
     * @param collins  可为 null（不可用时跳过该词典，仅英文）
     * @param ode2     可为 null（仅英文）
     * @param extDict  按语言下载的音素词典（word→IPA，多个发音用逗号分隔），可为 null
     * @param english  英文时启用 Collins/Ode2/内置词表/G2P 兜底；非英文只用 extDict，
     *                 未命中词跳过（避免英文 G2P 规则套到其他语言）
     */
    public static List<WordPhonemes> resolve(String text, Collins collins, Ode2 ode2,
                                             Map<String, String> extDict,
                                             boolean english) {
        List<WordPhonemes> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        // 中文目标：按「字/连续字母串」切分为评分单元（字级音素评分）
        if (containsCjk(text)) {
            return resolveChineseUnits(text);
        }
        String[] tokens = text.trim().split("\\s+");
        for (String token : tokens) {
            String cleaned = cleanToken(token);
            if (cleaned.isEmpty()) {
                continue;
            }
            String ipa = null;
            // 词典的多发音（第一个用于评分，全部用于显示逗号分隔）
            List<String> ipaVariants = null;
            boolean authoritative = false;
            if (extDict != null) {
                String raw = extDict.get(cleaned);
                if (raw != null && !raw.isEmpty()) {
                    String[] arr = raw.split("\\s*,\\s*");
                    ipa = arr[0];
                    ipaVariants = Arrays.asList(arr);
                    authoritative = true;
                }
            }
            if (ipa == null && english) {
                if (collins != null) {
                    try {
                        ipa = collins.getPhonetics(cleaned);
                    } catch (Exception ignored) {
                    }
                    if (ipa != null) {
                        authoritative = true;
                    }
                }
                if (ipa == null && ode2 != null) {
                    try {
                        ipa = ode2.getPhonetics(cleaned);
                    } catch (Exception ignored) {
                    }
                    if (ipa != null) {
                        authoritative = true;
                    }
                }
                if (ipa == null) {
                    ipa = PhonemeLexicon.getIPA(cleaned);
                    if (ipa != null) {
                        authoritative = true;
                    }
                }
            }
            List<Phoneme> phonemes;
            if (ipa != null) {
                phonemes = IPAPhonemeParser.parse(ipa);
            } else if (english) {
                phonemes = G2P.parse(cleaned); // 英文低置信兜底
            } else {
                phonemes = new ArrayList<>(); // 非英文未命中词典：跳过该词
            }
            if (phonemes.isEmpty()) {
                continue;
            }
            // 多发音组（显示用）：词典提供多个发音时全部解析，否则单组
            List<List<Phoneme>> phonemeSets;
            if (ipaVariants != null && ipaVariants.size() > 1) {
                phonemeSets = new ArrayList<>();
                for (String variant : ipaVariants) {
                    List<Phoneme> set = IPAPhonemeParser.parse(variant);
                    if (!set.isEmpty()) {
                        phonemeSets.add(set);
                    }
                }
                if (phonemeSets.isEmpty()) {
                    phonemeSets.add(phonemes);
                }
            } else {
                phonemeSets = Collections.singletonList(phonemes);
            }
            result.add(new WordPhonemes(cleaned, phonemes, phonemeSets, authoritative));
        }
        return result;
    }

    /** 去掉标点/数字，保留 Unicode 字母（含重音、ñ 等）与连字符/撇号，转小写。 */
    private static String cleanToken(String token) {
        if (token == null) {
            return "";
        }
        return token.trim().replaceAll("[^\\p{L}'\\-]", "").toLowerCase(Locale.ROOT);
    }

    // ---------------- 中文（字级评分单元） ----------------

    /** 是否含 CJK 统一表意文字（汉字）。 */
    private static boolean containsCjk(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u4E00' && c <= '\u9FFF') {
                return true;
            }
        }
        return false;
    }

    private static boolean isCjk(char c) {
        return c >= '\u4E00' && c <= '\u9FFF';
    }

    /**
     * 中文目标按「字/连续字母串」切分为评分单元：每个汉字一个单元，连续拉丁字母/数字
     * （如句子中夹的英文词、年份）作为一个单元，标点/空格跳过。
     * 每个单元用一个占位音素（symbol=单元文本），供 CTC 字级对齐评分。
     */
    private static List<WordPhonemes> resolveChineseUnits(String text) {
        List<WordPhonemes> result = new ArrayList<>();
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (c == ' ' || (!Character.isLetterOrDigit(c) && !isCjk(c))) {
                i++; // 标点/空白跳过
                continue;
            }
            if (isCjk(c)) {
                // 单个汉字作为一个单元
                String unit = String.valueOf(c);
                result.add(unitWordPhonemes(unit));
                i++;
            } else {
                // 连续字母/数字作为一个单元
                int j = i;
                while (j < n) {
                    char cc = text.charAt(j);
                    if (cc == ' ' || (!Character.isLetterOrDigit(cc) && !isCjk(cc))) {
                        break;
                    }
                    if (isCjk(cc)) {
                        break;
                    }
                    j++;
                }
                if (j > i) {
                    result.add(unitWordPhonemes(text.substring(i, j)));
                    i = j;
                } else {
                    i++;
                }
            }
        }
        return result;
    }

    /** 构造一个"字/单元"的 WordPhonemes：词文本=单元，单个占位音素（无真实音素切分）。 */
    private static WordPhonemes unitWordPhonemes(String unit) {
        Phoneme p = new Phoneme(unit, false, false, 1f);
        List<Phoneme> phonemes = new ArrayList<>();
        phonemes.add(p);
        return new WordPhonemes(unit, phonemes, true);
    }
}
