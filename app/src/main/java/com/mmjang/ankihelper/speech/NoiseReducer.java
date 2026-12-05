package com.mmjang.ankihelper.speech;

import java.util.Arrays;

/**
 * 谱减法背景降噪（纯 Java）：
 * 分帧 → FFT → 估计每个频点的噪声幅度（所有帧的第 20% 分位数）
 * → 幅度谱减（过减因子 α，谱下限 β）→ 保留原相位 → IFFT → OLA 重叠相加重建。
 * <p>
 * 适用于平稳背景噪声（环境底噪、电流声等），在 16k/22.05k 采样率下都可用。
 * 处理后信号可直接用于回放或 MFCC 特征提取。
 */
public final class NoiseReducer {

    /** 过减因子：越大去噪越激进（1.0~2.0）。 */
    private static final float ALPHA = 1.2f;
    /** 谱下限：保留原始幅度的该比例，避免完全削平产生音乐噪声。 */
    private static final float BETA = 0.02f;
    /** 低能量帧比例（用于噪声估计）：取能量最低的该比例帧平均作为噪声谱。 */
    private static final float NOISE_FRAME_RATIO = 0.25f;

    private NoiseReducer() {
    }

    /**
     * 对归一化采样降噪，返回等长的降噪信号。
     * 输入过短（不足一帧）时原样返回。
     */
    public static float[] reduce(float[] samples, int sampleRate) {
        if (samples == null || samples.length == 0 || sampleRate <= 0) {
            return samples;
        }
        int frameLen = (int) (sampleRate * 0.025);
        int shift = frameLen / 2; // 50% 重叠
        if (frameLen <= 0 || shift <= 0) {
            return samples;
        }
        int fftSize = FFT.nextPow2(frameLen);
        int numBins = fftSize / 2 + 1;
        int numFrames = (samples.length - frameLen) / shift + 1;
        if (numFrames <= 0) {
            return samples;
        }

        float[] hamming = hammingWindow(frameLen);
        float[][] mags = new float[numFrames][numBins];
        float[][] phases = new float[numFrames][numBins];
        float[] re = new float[fftSize];
        float[] im = new float[fftSize];
        // 分帧 FFT，存幅度与相位
        for (int f = 0; f < numFrames; f++) {
            int start = f * shift;
            Arrays.fill(re, 0f);
            for (int i = 0; i < frameLen; i++) {
                re[i] = samples[start + i] * hamming[i];
            }
            Arrays.fill(im, 0f);
            FFT.fft(re, im, false);
            for (int b = 0; b < numBins; b++) {
                float r = re[b];
                float iv = im[b];
                mags[f][b] = (float) Math.sqrt(r * r + iv * iv);
                phases[f][b] = (float) Math.atan2(iv, r);
            }
        }

        // 噪声估计：优先用 VAD 判定出的静音帧平均幅度谱；无足够静音（连续语音）时
        // 回退到能量最低的 NOISE_FRAME_RATIO 帧，避免把连续语音的频点统计成噪声
        float[] energies = new float[numFrames];
        float maxE = 0f;
        for (int f = 0; f < numFrames; f++) {
            int start = f * shift;
            float e = 0f;
            int end = Math.min(start + frameLen, samples.length);
            for (int i = start; i < end; i++) {
                float v = samples[i];
                e += v * v;
            }
            energies[f] = e;
            if (e > maxE) {
                maxE = e;
            }
        }
        boolean[] isVoice = new boolean[numFrames];
        float voiceThreshold = maxE * 0.05f;
        int silenceCount = 0;
        for (int f = 0; f < numFrames; f++) {
            isVoice[f] = energies[f] > voiceThreshold;
            if (!isVoice[f]) {
                silenceCount++;
            }
        }
        float[] noiseMag = new float[numBins];
        int noiseFrames = 0;
        if (silenceCount >= numFrames / 8) {
            // 有足够静音帧：用静音帧估计
            for (int f = 0; f < numFrames; f++) {
                if (!isVoice[f]) {
                    for (int b = 0; b < numBins; b++) {
                        noiseMag[b] += mags[f][b];
                    }
                    noiseFrames++;
                }
            }
        } else {
            // 连续语音：用能量最低的 NOISE_FRAME_RATIO 帧
            float[] sortedE = energies.clone();
            Arrays.sort(sortedE);
            float threshold = sortedE[Math.min(numFrames - 1,
                    Math.max(0, (int) (numFrames * NOISE_FRAME_RATIO)))];
            for (int f = 0; f < numFrames; f++) {
                if (energies[f] <= threshold) {
                    for (int b = 0; b < numBins; b++) {
                        noiseMag[b] += mags[f][b];
                    }
                    noiseFrames++;
                }
            }
        }
        if (noiseFrames > 0) {
            for (int b = 0; b < numBins; b++) {
                noiseMag[b] /= noiseFrames;
            }
        }

        // 幅度谱减
        for (int f = 0; f < numFrames; f++) {
            for (int b = 0; b < numBins; b++) {
                float m = mags[f][b];
                float clean = m - ALPHA * noiseMag[b];
                float floor = BETA * m;
                mags[f][b] = clean > floor ? clean : floor;
            }
        }

        // OLA 重建（保留原相位，Hermitian 对称填充后 IFFT）
        float[] out = new float[samples.length];
        float[] winSum = new float[samples.length];
        for (int f = 0; f < numFrames; f++) {
            int start = f * shift;
            Arrays.fill(re, 0f);
            Arrays.fill(im, 0f);
            for (int b = 0; b < numBins; b++) {
                float m = mags[f][b];
                re[b] = (float) (m * Math.cos(phases[f][b]));
                im[b] = (float) (m * Math.sin(phases[f][b]));
            }
            // Hermitian 对称填充后一半
            for (int b = 1; b < numBins - 1; b++) {
                re[fftSize - b] = re[b];
                im[fftSize - b] = -im[b];
            }
            FFT.fft(re, im, true);
            // 加权重叠相加（WOLA）：合成时再乘一次窗，分母为窗平方和，保证幅度无缩放
            for (int i = 0; i < frameLen && start + i < samples.length; i++) {
                out[start + i] += re[i] * hamming[i];
                winSum[start + i] += hamming[i] * hamming[i];
            }
        }
        for (int i = 0; i < out.length; i++) {
            if (winSum[i] > 1e-5f) {
                out[i] /= winSum[i];
            }
        }
        return out;
    }

    private static float[] hammingWindow(int len) {
        float[] w = new float[len];
        for (int i = 0; i < len; i++) {
            w[i] = (float) (0.54 - 0.46 * Math.cos(2.0 * Math.PI * i / (len - 1)));
        }
        return w;
    }
}
