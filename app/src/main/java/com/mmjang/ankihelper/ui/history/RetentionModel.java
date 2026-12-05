package com.mmjang.ankihelper.ui.history;

/**
 * 显式记忆保留率模型：SM-2 冷启动 + 二项式记忆模型。
 *
 * 复习次数 &lt; {@link #EXPLICIT_THRESHOLD} 时按 SM-2 阶段间隔计算（p0=1，R=0.9^(t/S)），
 * 复习次数达到阈值后切换为二项式模型（p0=(成功+1)/(总+2)，Beta 后验均值带平滑），
 * 综合历史正确率与时间衰减得到每个卡片的瞬时记忆保留率 R。
 */
public final class RetentionModel {

    /** 复习次数达到该值后切换到显式二项式保留率模型。 */
    public static final int EXPLICIT_THRESHOLD = 5;
    /** 到期阈值：保留率低于该值即视为到期，需要复习。 */
    public static final double TARGET_RETENTION = 0.9;
    public static final int MAX_STAGE = 10;
    public static final long DAY_MILLIS = 24 * 60 * 60 * 1000L;

    /** 遗忘曲线间隔（天）：stage 0 立即到期，1→1天，2→2天，3→4天，4→7天…… */
    private static final int[] INTERVALS = {0, 1, 2, 4, 7, 15, 30, 60, 120, 240, 480};

    private RetentionModel() {
    }

    public static int intervalDays(int stage) {
        if (stage <= 0) {
            return 0;
        }
        if (stage >= INTERVALS.length) {
            return INTERVALS[INTERVALS.length - 1];
        }
        return INTERVALS[stage];
    }

    /** 复习次数达到阈值后使用显式二项式保留率模型。 */
    public static boolean isExplicitMode(int reviewCount) {
        return reviewCount >= EXPLICIT_THRESHOLD;
    }

    /**
     * 瞬时记忆保留率 R，范围 [0,1]。
     *
     * @param stage         当前 SM-2 阶段
     * @param lastReview    上次复习时间（毫秒时间戳）
     * @param reviewCount   累计复习次数
     * @param successCount  累计答对次数
     * @param now           当前时间（毫秒时间戳）
     * @return 保留率；新词/答错重置（stage 0）或从未复习时返回 0（立即到期）。
     */
    public static double retention(int stage, long lastReview, int reviewCount,
                                   int successCount, long now) {
        if (stage <= 0 || reviewCount <= 0 || lastReview <= 0) {
            return 0;
        }
        double p0;
        if (isExplicitMode(reviewCount)) {
            // 二项式模型：Beta(1+成功, 1+失败) 后验均值，平滑 0/n 与 n/n 的极端情况
            p0 = (successCount + 1.0) / (reviewCount + 2.0);
        } else {
            // SM-2 冷启动：默认刚复习完保留率 1，按间隔指数衰减
            p0 = 1.0;
        }
        int days = intervalDays(stage);
        double stability = Math.max(days, 1);
        double t = (now - lastReview) / (double) DAY_MILLIS;
        double r = p0 * Math.pow(TARGET_RETENTION, t / stability);
        if (r < 0) {
            r = 0;
        }
        if (r > 1) {
            r = 1;
        }
        return r;
    }

    /** 是否到期（保留率低于阈值）。 */
    public static boolean isDue(int stage, long lastReview, int reviewCount,
                                int successCount, long now) {
        return retention(stage, lastReview, reviewCount, successCount, now) < TARGET_RETENTION;
    }
}
