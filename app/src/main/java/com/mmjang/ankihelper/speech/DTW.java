package com.mmjang.ankihelper.speech;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * DTW 时间规整对齐：把标准特征序列与用户特征序列逐帧对齐。
 * <p>
 * 局部距离使用余弦距离（1-cos），Sakoe-Chiba 比例带限制规整路径，
 * 返回规整路径（每行为 {标准帧索引, 用户帧索引}）。
 */
public final class DTW {

    private DTW() {
    }

    /**
     * 对齐两个特征序列。
     *
     * @param standard 标准特征序列 [N][D]
     * @param user     用户特征序列 [M][D]
     * @param band     Sakoe-Chiba 带（帧数），取 {@link #defaultBand(int, int)} 即可
     * @return 规整路径，每行 {si, ui}；输入非法时返回空数组
     */
    public static int[][] align(float[][] standard, float[][] user, int band) {
        int ns = standard.length;
        int nu = user.length;
        if (ns == 0 || nu == 0 || standard[0].length != user[0].length) {
            return new int[0][2];
        }
        int d = standard[0].length;

        // Sakoe-Chiba 比例带：每行 j 的允许范围
        int[] jLo = new int[ns];
        int[] jHi = new int[ns];
        for (int i = 0; i < ns; i++) {
            int center = (int) Math.round((double) i * nu / ns);
            jLo[i] = Math.max(0, center - band);
            jHi[i] = Math.min(nu - 1, center + band);
        }
        // 方向记录：0=对角，1=上(标准-1)，2=左(用户-1)
        byte[][] dir = new byte[ns][];
        for (int i = 0; i < ns; i++) {
            dir[i] = new byte[jHi[i] - jLo[i] + 1];
        }
        float[] prevCost = null;
        for (int i = 0; i < ns; i++) {
            float[] curCost = new float[nu];
            Arrays.fill(curCost, Float.POSITIVE_INFINITY);
            int lo = jLo[i];
            int hi = jHi[i];
            int prevLo = i > 0 ? jLo[i - 1] : lo;
            int prevHi = i > 0 ? jHi[i - 1] : hi;
            for (int j = lo; j <= hi; j++) {
                float dLocal = dist(standard[i], user[j], d);
                int idx = j - lo;
                if (i == 0 && j == 0) {
                    curCost[j] = dLocal;
                    dir[i][idx] = 0;
                    continue;
                }
                float best = Float.POSITIVE_INFINITY;
                byte bestDir = 0;
                // 对角 (i-1, j-1)
                if (i > 0 && j > 0 && j - 1 >= prevLo && j - 1 <= prevHi) {
                    float c = prevCost[j - 1];
                    if (c < best) {
                        best = c;
                        bestDir = 0;
                    }
                }
                // 上 (i-1, j)
                if (i > 0 && j >= prevLo && j <= prevHi) {
                    float c = prevCost[j];
                    if (c < best) {
                        best = c;
                        bestDir = 1;
                    }
                }
                // 左 (i, j-1)
                if (j > 0 && !Float.isInfinite(curCost[j - 1])) {
                    float c = curCost[j - 1];
                    if (c < best) {
                        best = c;
                        bestDir = 2;
                    }
                }
                curCost[j] = best + dLocal;
                dir[i][idx] = bestDir;
            }
            prevCost = curCost;
        }

        // 回溯路径
        int i = ns - 1;
        int j = nu - 1;
        if (jLo[i] > j || jHi[i] < j) {
            j = Math.max(jLo[i], Math.min(jHi[i], j));
        }
        List<int[]> path = new ArrayList<>();
        path.add(new int[]{i, j});
        while (i > 0 || j > 0) {
            byte b = dir[i][j - jLo[i]];
            if (b == 0) {
                i--;
                j--;
            } else if (b == 1) {
                i--;
            } else {
                j--;
            }
            if (i < 0 || j < 0) {
                break;
            }
            path.add(new int[]{i, j});
        }
        Collections.reverse(path);
        return path.toArray(new int[0][2]);
    }

    /** 默认带宽度：按较长序列的 30% 帧数。 */
    public static int defaultBand(int ns, int nu) {
        return Math.max(1, (int) Math.round(Math.max(ns, nu) * 0.3));
    }

    static float dist(float[] a, float[] b, int d) {
        float dot = 0f;
        float na = 0f;
        float nb = 0f;
        for (int k = 0; k < d; k++) {
            dot += a[k] * b[k];
            na += a[k] * a[k];
            nb += b[k] * b[k];
        }
        if (na == 0f || nb == 0f) {
            return 1f;
        }
        float cos = dot / (float) (Math.sqrt(na) * Math.sqrt(nb));
        if (cos > 1f) {
            cos = 1f;
        } else if (cos < -1f) {
            cos = -1f;
        }
        return 1f - cos;
    }
}
