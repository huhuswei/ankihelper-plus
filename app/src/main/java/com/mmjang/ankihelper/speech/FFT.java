package com.mmjang.ankihelper.speech;

/**
 * Radix-2 迭代 FFT（纯 Java）。输入输出均为实部/虚部两个 float 数组，长度须为 2 的幂。
 */
public final class FFT {

    private FFT() {
    }

    /** 返回不小于 n 的 2 的幂。 */
    public static int nextPow2(int n) {
        int p = 1;
        while (p < n) {
            p <<= 1;
        }
        return p;
    }

    /**
     * 就地 FFT。{@code inverse=false} 为前向变换，{@code inverse=true} 为逆变换。
     *
     * @throws IllegalArgumentException 长度非 2 的幂或与 im 不等长
     */
    public static void fft(float[] re, float[] im, boolean inverse) {
        int n = re.length;
        if (n == 0) {
            return;
        }
        if (n != im.length) {
            throw new IllegalArgumentException("re and im must have same length");
        }
        if ((n & (n - 1)) != 0) {
            throw new IllegalArgumentException("length must be power of 2");
        }
        // 位逆序置换
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            while ((j & bit) != 0) {
                j ^= bit;
                bit >>= 1;
            }
            j ^= bit;
            if (i < j) {
                float tr = re[i];
                re[i] = re[j];
                re[j] = tr;
                float ti = im[i];
                im[i] = im[j];
                im[j] = ti;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            float ang = (float) (2.0 * Math.PI / len) * (inverse ? 1 : -1);
            float wRe = (float) Math.cos(ang);
            float wIm = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float curRe = 1f;
                float curIm = 0f;
                int half = len >> 1;
                for (int k = 0; k < half; k++) {
                    int ia = i + k;
                    int ib = i + k + half;
                    float aRe = re[ib] * curRe - im[ib] * curIm;
                    float aIm = re[ib] * curIm + im[ib] * curRe;
                    re[ib] = re[ia] - aRe;
                    im[ib] = im[ia] - aIm;
                    re[ia] += aRe;
                    im[ia] += aIm;
                    float nextRe = curRe * wRe - curIm * wIm;
                    curIm = curRe * wIm + curIm * wRe;
                    curRe = nextRe;
                }
            }
        }
        if (inverse) {
            for (int i = 0; i < n; i++) {
                re[i] /= n;
                im[i] /= n;
            }
        }
    }
}
