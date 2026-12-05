package com.mmjang.ankihelper.speech;

import java.util.Arrays;

/**
 * CTC 强制对齐（Forced Alignment）：
 * <p>
 * 给定 CTC 声学模型输出的帧级概率 {@code probs[T][V]} 与目标 token id 序列，
 * 用动态规划在「扩展路径」{@code [blank, t0, blank, t1, ..., blank]} 上找最优对齐路径，
 * 输出每个目标 token 的时间区间（帧索引，含两端）与区间内平均后验概率。
 * <p>
 * 这是语音发音评测的标准做法（同 SpeechBrain / torchaudio 的 forced alignment）：
 * 目标音素/字符被强制对齐到音频的相应区间，区间内 CTC 后验概率即该音素/字符
 * 的发音置信度——读得越准，模型给该 token 的概率越高。
 * <p>
 * 复杂度 O(T * L)，T 为帧数（wav2vec2 约 50 帧/秒），L 为目标 token 数，适合在后台线程调用。
 */
public final class CtcForcedAlign {

    private static final double NEG_INF = -1e18;

    /** 单个目标 token 的对齐区间与得分。 */
    public static final class TokenSpan {
        /** 目标 token id。 */
        public final int tokenId;
        /** 区间起始帧（含）；无有效区间时为 -1（该 token 未被读出）。 */
        public final int startFrame;
        /** 区间结束帧（含）；无有效区间时为 -1。 */
        public final int endFrame;
        /** 区间内该 token 的平均后验概率 0~1；无有效区间时为 0。 */
        public final float avgProb;

        TokenSpan(int tokenId, int startFrame, int endFrame, float avgProb) {
            this.tokenId = tokenId;
            this.startFrame = startFrame;
            this.endFrame = endFrame;
            this.avgProb = avgProb;
        }
    }

    private CtcForcedAlign() {
    }

    /**
     * 对一段音频的帧级概率做 CTC 强制对齐。
     *
     * @param probs    帧级后验概率 [T][V]（已 softmax，T=帧数，V=词汇表大小）
     * @param blankId  词汇表中 blank 的 id
     * @param tokens   目标 token id 序列（不含 blank）
     * @return 与 {@code tokens} 等长的区间数组（顺序一一对应）；输入非法返回空数组
     */
    public static TokenSpan[] align(float[][] probs, int blankId, int[] tokens) {
        int T = probs.length;
        int L = tokens.length;
        if (T == 0 || L == 0 || probs[0].length == 0) {
            return new TokenSpan[0];
        }
        int V = probs[0].length;
        int S = 2 * L + 1;

        // 扩展路径：blank, t0, blank, t1, ..., blank
        int[] seq = new int[S];
        for (int i = 0; i < L; i++) {
            seq[2 * i] = blankId;
            seq[2 * i + 1] = tokens[i];
        }
        seq[S - 1] = blankId;

        // log 概率预计算，避免重复取对数
        double[][] logP = new double[T][V];
        for (int t = 0; t < T; t++) {
            for (int v = 0; v < V; v++) {
                logP[t][v] = Math.log(Math.max(probs[t][v], 1e-20));
            }
        }

        // DP：dp[t][s] = 到时间 t 处于扩展位置 s 的最大 log 概率（含本帧 emission）
        double[][] dp = new double[T][S];
        byte[][] back = new byte[T][S]; // 0=起点, 1=stay, 2=from s-1, 3=skip s-2
        for (double[] row : dp) {
            Arrays.fill(row, NEG_INF);
        }
        dp[0][0] = logP[0][seq[0]];
        back[0][0] = 0;
        if (L >= 1) {
            // 第一帧也可以是第一个 token（开头无前置 blank）
            dp[0][1] = logP[0][seq[1]];
            back[0][1] = 0;
        }

        for (int t = 1; t < T; t++) {
            // 位置 0（blank）只能 stay
            dp[t][0] = dp[t - 1][0] + logP[t][seq[0]];
            back[t][0] = 1;
            for (int s = 1; s < S; s++) {
                double best = dp[t - 1][s]; // stay at s
                byte dir = 1;
                double fromPrev = dp[t - 1][s - 1]; // from s-1
                if (fromPrev > best) {
                    best = fromPrev;
                    dir = 2;
                }
                if (s >= 2) {
                    int curTok = seq[s];
                    int prevTok = seq[s - 2];
                    if (curTok != blankId && curTok != prevTok) {
                        // 跳过中间 blank（重复 token 不允许，否则会 collapse）
                        double skip = dp[t - 1][s - 2];
                        if (skip > best) {
                            best = skip;
                            dir = 3;
                        }
                    }
                }
                dp[t][s] = best + logP[t][seq[s]];
                back[t][s] = dir;
            }
        }

        // 终止：允许停在任意位置，取最大者
        int endS = 0;
        double bestEnd = NEG_INF;
        for (int s = 0; s < S; s++) {
            if (dp[T - 1][s] > bestEnd) {
                bestEnd = dp[T - 1][s];
                endS = s;
            }
        }
        if (bestEnd <= NEG_INF / 2) {
            return new TokenSpan[0]; // 无法对齐（目标与音频严重不匹配）
        }

        // 回溯路径
        int[] path = new int[T];
        path[T - 1] = endS;
        int cur = endS;
        for (int t = T - 1; t >= 1; t--) {
            byte d = back[t][cur];
            if (d == 2) {
                cur = cur - 1;
            } else if (d == 3) {
                cur = cur - 2;
            }
            // d==1 stay：cur 不变
            path[t - 1] = cur;
        }

        // 提取每个目标 token 的时间区间与平均概率
        TokenSpan[] spans = new TokenSpan[L];
        for (int i = 0; i < L; i++) {
            int pos = 2 * i + 1;
            int first = -1;
            int last = -1;
            for (int t = 0; t < T; t++) {
                if (path[t] == pos) {
                    if (first < 0) {
                        first = t;
                    }
                    last = t;
                }
            }
            if (first < 0) {
                spans[i] = new TokenSpan(tokens[i], -1, -1, 0f);
            } else {
                double sum = 0.0;
                int cnt = 0;
                for (int t = first; t <= last; t++) {
                    sum += probs[t][tokens[i]];
                    cnt++;
                }
                float avg = cnt > 0 ? (float) (sum / cnt) : 0f;
                spans[i] = new TokenSpan(tokens[i], first, last, avg);
            }
        }
        return spans;
    }
}
