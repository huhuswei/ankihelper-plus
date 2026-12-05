package com.mmjang.ankihelper.ui.history;

/**
 * 发音评分：把 Whisper 识别文本与目标文本做相似度对比。
 * <p>
 * 单词用字符级 Levenshtein 编辑距离；例句用词级 WER（词错误率）。
 * 归一化：小写、去标点、去空白。
 */
public final class PronunciationScorer {

    private PronunciationScorer() {
    }

    /** 评分目标。 */
    public static final int TARGET_WORD = 0;
    public static final int TARGET_SENTENCE = 1;

    /**
     * @param recognized Whisper 识别文本
     * @param target     目标文本（单词或例句）
     * @param targetType {@link #TARGET_WORD} 或 {@link #TARGET_SENTENCE}
     * @return 0~100 分
     */
    public static int score(String recognized, String target, int targetType) {
        String rec = normalize(recognized);
        String tgt = normalize(target);
        if (rec.isEmpty() || tgt.isEmpty()) {
            return 0;
        }
        if (targetType == TARGET_SENTENCE) {
            return sentenceScore(rec, tgt);
        }
        return wordScore(rec, tgt);
    }

    /** 单词：字符级编辑距离相似度。 */
    private static int wordScore(String rec, String tgt) {
        int distance = levenshteinDistance(rec, tgt);
        int maxLen = Math.max(rec.length(), tgt.length());
        if (maxLen == 0) {
            return 100;
        }
        // 完全匹配给满分，否则按距离比例扣分
        double score = 100.0 - 100.0 * distance / maxLen;
        return clamp((int) Math.round(score));
    }

    /** 例句：词级 WER。 */
    private static int sentenceScore(String rec, String tgt) {
        String[] recWords = rec.split("\\s+");
        String[] tgtWords = tgt.split("\\s+");
        int distance = levenshteinDistance(recWords, tgtWords);
        if (tgtWords.length == 0) {
            return 100;
        }
        double score = 100.0 - 100.0 * distance / tgtWords.length;
        return clamp((int) Math.round(score));
    }

    private static int levenshteinDistance(String a, String b) {
        return levenshteinDistance(a.toCharArray(), b.toCharArray());
    }

    private static int levenshteinDistance(char[] a, char[] b) {
        int n = a.length;
        int m = b.length;
        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        for (int j = 0; j <= m; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            for (int j = 1; j <= m; j++) {
                int cost = (a[i - 1] == b[j - 1]) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[m];
    }

    private static int levenshteinDistance(String[] a, String[] b) {
        int n = a.length;
        int m = b.length;
        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        for (int j = 0; j <= m; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            for (int j = 1; j <= m; j++) {
                int cost = a[i - 1].equals(b[j - 1]) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[m];
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }

    /** 归一化：小写、去标点、去空白。 */
    private static String normalize(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            } else if (c == ' ') {
                sb.append(' ');
            }
            // 其它标点直接丢弃
        }
        return sb.toString().trim().replaceAll("\\s+", " ");
    }
}
