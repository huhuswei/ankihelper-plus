package com.mmjang.ankihelper.speech;

import java.util.Arrays;

/**
 * MFCC 特征提取（纯 Java）：
 * 预加重 → 分帧（25ms 窗 / 10ms 帧移，按采样率自适应）→ Hamming 窗 → FFT 功率谱
 * → Mel 三角滤波器组(40) → log → DCT-II → 取 13 维，最后做倒谱均值归一化(CMN)。
 * <p>
 * 16kHz 与 22.05kHz 采样率均约 100 帧/秒，保证 DTW 对齐的帧语义一致。
 */
public final class MFCC {

    public static final int NUM_FILTERS = 40;
    public static final int NUM_COEFFS = 13;
    private static final double PRE_EMPHASIS = 0.97;
    private static final double FRAME_MS = 25.0;
    private static final double SHIFT_MS = 10.0;

    private MFCC() {
    }

    /**
     * 提取 MFCC 特征。
     *
     * @param samples    单声道归一化采样 [-1,1]
     * @param sampleRate 采样率 Hz
     * @return [帧数][13] 特征矩阵；输入非法时返回 0 长度二维数组
     */
    public static float[][] extract(float[] samples, int sampleRate) {
        if (samples == null || samples.length == 0 || sampleRate <= 0) {
            return new float[0][0];
        }
        // 预加重
        float[] x = samples.clone();
        for (int i = x.length - 1; i > 0; i--) {
            x[i] -= (float) (PRE_EMPHASIS * x[i - 1]);
        }
        int frameLen = (int) (sampleRate * FRAME_MS / 1000.0);
        int shift = (int) (sampleRate * SHIFT_MS / 1000.0);
        if (frameLen <= 0 || shift <= 0) {
            return new float[0][0];
        }
        int fftSize = FFT.nextPow2(frameLen);
        int numBins = fftSize / 2 + 1;
        int numFrames = (x.length - frameLen) / shift + 1;
        if (numFrames <= 0) {
            return new float[0][0];
        }
        float[][] filters = melFilterBank(NUM_FILTERS, fftSize, sampleRate);
        float[] hamming = hammingWindow(frameLen);
        float[][] mfcc = new float[numFrames][NUM_COEFFS];
        float[] re = new float[fftSize];
        float[] im = new float[fftSize];
        float[] power = new float[numBins];

        for (int f = 0; f < numFrames; f++) {
            int start = f * shift;
            Arrays.fill(re, 0f);
            for (int i = 0; i < frameLen; i++) {
                re[i] = x[start + i] * hamming[i];
            }
            Arrays.fill(im, 0f);
            FFT.fft(re, im, false);
            for (int i = 0; i < numBins; i++) {
                float r = re[i];
                float iv = im[i];
                power[i] = r * r + iv * iv;
            }
            float[] mel = new float[NUM_FILTERS];
            for (int m = 0; m < NUM_FILTERS; m++) {
                float sum = 0f;
                float[] fw = filters[m];
                for (int k = 0; k < numBins; k++) {
                    sum += fw[k] * power[k];
                }
                mel[m] = (float) Math.log(sum + 1e-10);
            }
            // DCT-II，取前 NUM_COEFFS 个系数
            for (int k = 0; k < NUM_COEFFS; k++) {
                float sum = 0f;
                for (int m = 0; m < NUM_FILTERS; m++) {
                    sum += mel[m] * (float) Math.cos(Math.PI * k * (2 * m + 1) / (2.0 * NUM_FILTERS));
                }
                mfcc[f][k] = sum;
            }
        }
        // 倒谱均值归一化（每维减均值），降低信道/增益差异
        for (int k = 0; k < NUM_COEFFS; k++) {
            float mean = 0f;
            for (int f = 0; f < numFrames; f++) {
                mean += mfcc[f][k];
            }
            mean /= numFrames;
            for (int f = 0; f < numFrames; f++) {
                mfcc[f][k] -= mean;
            }
        }
        return mfcc;
    }

    private static float[] hammingWindow(int len) {
        float[] w = new float[len];
        for (int i = 0; i < len; i++) {
            w[i] = (float) (0.54 - 0.46 * Math.cos(2.0 * Math.PI * i / (len - 1)));
        }
        return w;
    }

    /** 生成 Mel 三角滤波器组 [numFilters][numBins]。 */
    private static float[][] melFilterBank(int numFilters, int fftSize, int sampleRate) {
        int numBins = fftSize / 2 + 1;
        float minFreq = 300f;
        float maxFreq = Math.min(8000f, sampleRate / 2f);
        float melMin = hzToMel(minFreq);
        float melMax = hzToMel(maxFreq);
        int n = numFilters + 2;
        int[] bin = new int[n];
        for (int i = 0; i < n; i++) {
            float hz = melToHz(melMin + (melMax - melMin) * i / (n - 1));
            bin[i] = (int) Math.floor((fftSize + 1) * hz / sampleRate);
        }
        float[][] filters = new float[numFilters][numBins];
        for (int m = 1; m <= numFilters; m++) {
            int left = bin[m - 1];
            int center = bin[m];
            int right = bin[m + 1];
            for (int k = left; k <= center && k < numBins; k++) {
                filters[m - 1][k] = (center > left) ? (float) (k - left) / (center - left) : 1f;
            }
            for (int k = center; k <= right && k < numBins; k++) {
                filters[m - 1][k] = (right > center) ? (float) (right - k) / (right - center) : 1f;
            }
        }
        return filters;
    }

    private static float hzToMel(float hz) {
        return (float) (2595.0 * Math.log10(1.0 + hz / 700.0));
    }

    private static float melToHz(float mel) {
        return (float) (700.0 * (Math.pow(10.0, mel / 2595.0) - 1.0));
    }
}
