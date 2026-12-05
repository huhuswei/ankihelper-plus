package com.mmjang.ankihelper.speech;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * CTC 模型词汇表：token 列表 + token→id 映射，并把目标文本编码为 token id 序列
 * （词间空格映射为词汇表中的空格 token，如 wav2vec2 的 "|"）。
 * <p>
 * 支持三类来源：
 * <ul>
 *   <li>内置英文 wav2vec2 字符集（{@link #charEn()}）；</li>
 *   <li>外部文本文件（每行一个 token，行号即 id，首行为 blank）；</li>
 *   <li>HuggingFace {@code vocab.json}（{@link #fromVocabJson(File)}，{@code {"token": id}}），
 *       用于中文等字符级模型。</li>
 * </ul>
 * <p>
 * {@link #encode(String)} 做通用编码：优先最长 token 匹配（兼容多字符 IPA/子词 token），
 * 单字符回退支持拉丁字母大小写双向匹配；未知字母用 unk，非字母（标点/数字）跳过，空格用空格 token。
 */
public final class CtcVocab {

    private final List<String> tokens;
    private final Map<String, Integer> tokenToId;
    private final int blankId;
    /** 词间空格对应的 token 文本（如 "|"）；无空格 token 时为 null。 */
    private final String spaceToken;
    /** 未知字符替换用的 unk token id（无则 -1，编码时未知字母跳过）。 */
    private final int unkId;

    private CtcVocab(List<String> tokens, String spaceToken) {
        this.tokens = tokens;
        this.tokenToId = new java.util.HashMap<>();
        for (int i = 0; i < tokens.size(); i++) {
            tokenToId.put(tokens.get(i), i);
        }
        this.blankId = 0; // 约定：id 0 为 blank
        this.spaceToken = spaceToken;
        Integer u = tokenToId.get("<unk>");
        this.unkId = u != null ? u : -1;
    }

    public int size() {
        return tokens.size();
    }

    public int blankId() {
        return blankId;
    }

    public String token(int id) {
        return (id >= 0 && id < tokens.size()) ? tokens.get(id) : null;
    }

    public boolean isSpace(int id) {
        return spaceToken != null && id >= 0 && id < tokens.size()
                && spaceToken.equals(tokens.get(id));
    }

    /** 空格 token 的 id；词汇表无空格 token 时返回 -1。 */
    public int spaceId() {
        return spaceToken != null && tokenToId.containsKey(spaceToken)
                ? tokenToId.get(spaceToken) : -1;
    }

    /** 指定文本是否在词表中（直接查，不做大小写回退）。 */
    public boolean contains(String token) {
        return tokenToId.containsKey(token);
    }

    /**
     * 内置英文 wav2vec2 base-960h 字符集（HuggingFace {@code facebook/wav2vec2-base-960h}，
     * fairseq 词表，与 Xenova int8 ONNX 导出一致）。
     * 共 32 tokens：blank='&lt;pad&gt;'=0，'|'=4（词间空格），其余为 A-Z 及撇号。
     */
    public static CtcVocab charEn() {
        List<String> t = new ArrayList<>();
        t.add("<pad>");
        t.add("<s>");
        t.add("</s>");
        t.add("<unk>");
        t.add("|");
        t.add("E");
        t.add("T");
        t.add("A");
        t.add("O");
        t.add("N");
        t.add("I");
        t.add("H");
        t.add("S");
        t.add("R");
        t.add("D");
        t.add("L");
        t.add("U");
        t.add("M");
        t.add("W");
        t.add("C");
        t.add("F");
        t.add("G");
        t.add("Y");
        t.add("P");
        t.add("B");
        t.add("V");
        t.add("K");
        t.add("'");
        t.add("X");
        t.add("J");
        t.add("Q");
        t.add("Z");
        return new CtcVocab(t, "|");
    }

    /** 从文本文件加载词汇表（每行一个 token，行号即 id，首行为 blank）。 */
    public static CtcVocab fromFile(File vocabFile) {
        List<String> t = new ArrayList<>();
        String space = null;
        if (vocabFile != null && vocabFile.exists()) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(
                    new FileInputStream(vocabFile), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) {
                        continue;
                    }
                    t.add(line);
                    if (space == null && ("|".equals(line) || " ".equals(line))) {
                        space = line;
                    }
                }
            } catch (IOException e) {
                // 文件损坏按空处理，由调用方回退
            }
        }
        return new CtcVocab(t, space);
    }

    /**
     * 从 HuggingFace {@code vocab.json} 加载词汇表（结构 {@code {"token": id, ...}}，
     * 按 id 升序排列，id 0 为 blank，如 wav2vec2 中文模型的汉字词表）。
     */
    public static CtcVocab fromVocabJson(File jsonFile) {
        List<String> t = new ArrayList<>();
        String space = null;
        if (jsonFile != null && jsonFile.exists()) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(
                    new FileInputStream(jsonFile), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                Map<Integer, String> byId = new TreeMap<>();
                String s = sb.toString();
                int idx = 0;
                while ((idx = s.indexOf('"', idx)) >= 0) {
                    int keyEnd = s.indexOf('"', idx + 1);
                    if (keyEnd < 0) {
                        break;
                    }
                    String key = s.substring(idx + 1, keyEnd);
                    int colon = s.indexOf(':', keyEnd);
                    if (colon < 0) {
                        break;
                    }
                    int numStart = colon + 1;
                    while (numStart < s.length() && !Character.isDigit(s.charAt(numStart))) {
                        numStart++;
                    }
                    int numEnd = numStart;
                    while (numEnd < s.length() && Character.isDigit(s.charAt(numEnd))) {
                        numEnd++;
                    }
                    if (numEnd > numStart) {
                        int id = Integer.parseInt(s.substring(numStart, numEnd));
                        byId.put(id, key);
                    }
                    idx = Math.max(keyEnd + 1, numEnd);
                }
                for (Map.Entry<Integer, String> e : byId.entrySet()) {
                    t.add(e.getValue());
                }
            } catch (IOException e) {
                // 文件损坏按空处理
            }
        }
        for (String tok : t) {
            if (space == null && ("|".equals(tok) || " ".equals(tok))) {
                space = tok;
            }
        }
        return new CtcVocab(t, space);
    }

    /**
     * 把目标文本编码为 token id 序列。
     * <p>
     * 通用策略：优先最长 token 匹配（支持多字符 IPA/子词），单字符回退支持拉丁字母大小写双向匹配；
     * 未知字母用 unk（无 unk 则跳过），非字母字符（标点/数字）跳过，空格映射空格 token。
     * 这样同一实现同时兼容英文（小写字母→大写 token）、中文（汉字直接查表）与外部音素表。
     *
     * @param text 目标文本（如单个词，或中文字/字母串），可为 null/空
     * @return token id 数组；无法编码时返回空数组
     */
    public int[] encode(String text) {
        if (text == null || text.isEmpty()) {
            return new int[0];
        }
        List<Integer> ids = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == ' ') {
                int sp = spaceId();
                if (sp >= 0) {
                    ids.add(sp);
                }
                i++;
                continue;
            }
            int matchedId = -1;
            int matchedLen = 0;
            // 最长 token 匹配（多字符音素/子词最多 4 字符）
            int maxLen = Math.min(4, text.length() - i);
            for (int len = maxLen; len >= 1; len--) {
                String sub = text.substring(i, i + len);
                Integer id = tokenToId.get(sub);
                if (id != null) {
                    matchedId = id;
                    matchedLen = len;
                    break;
                }
            }
            // 单字符：大小写回退。英文词表大小写两套都要兼容：
            // base-960h 的字符表是大写（A-Z），xlsr-53 的是小写（a-z）
            if (matchedId < 0) {
                char alt = Character.isLowerCase(c)
                        ? Character.toUpperCase(c) : Character.toLowerCase(c);
                if (alt != c) {
                    Integer id = tokenToId.get(String.valueOf(alt));
                    if (id != null) {
                        matchedId = id;
                        matchedLen = 1;
                    }
                }
            }
            if (matchedId >= 0) {
                ids.add(matchedId);
                i += matchedLen;
            } else {
                // 字母（含汉字）查不到用 unk，标点/数字等跳过
                if (unkId >= 0 && Character.isLetter(c)) {
                    ids.add(unkId);
                }
                i++;
            }
        }
        int[] out = new int[ids.size()];
        for (int k = 0; k < out.length; k++) {
            out[k] = ids.get(k);
        }
        return out;
    }
}
