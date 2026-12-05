package com.mmjang.ankihelper.speech;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 能量静音检测：用于在标准 TTS 例句音频上切出词区间（TTS 词间通常有停顿），
 * 以及剪切录音首尾的无效静音。
 */
public final class VAD {

    private VAD() {
    }

    /**
     * 切出语音段（词区间），返回 [][2] 帧区间（MFCC 帧索引，含两端）。
     * 静音间隙 < 120ms 视为词内停顿，不切分。
     */
    public static int[][] wordSegments(float[] samples, int sampleRate) {
        if (samples == null || sampleRate <= 0) {
            return new int[0][2];
        }
        int frameLen = (int) (sampleRate * 0.025);
        int shift = (int) (sampleRate * 0.010);
        if (frameLen <= 0 || shift <= 0 || samples.length < frameLen) {
            return new int[0][2];
        }
        int numFrames = (samples.length - frameLen) / shift + 1;
        float[] energy = new float[numFrames];
        float maxE = 0f;
        for (int f = 0; f < numFrames; f++) {
            int start = f * shift;
            int end = Math.min(start + frameLen, samples.length);
            float e = 0f;
            for (int i = start; i < end; i++) {
                e += samples[i] * samples[i];
            }
            energy[f] = e / frameLen;
            if (energy[f] > maxE) {
                maxE = energy[f];
            }
        }
        if (maxE <= 0f) {
            return new int[0][2];
        }
        // 阈值取峰值的 2%（约 -17dB）：比原 5% 更保守，避免把末尾弱音/尾辅音误判为静音
        float threshold = maxE * 0.02f;
        boolean[] voice = new boolean[numFrames];
        for (int f = 0; f < numFrames; f++) {
            voice[f] = energy[f] >= threshold;
        }
        int minGapFrames = Math.max(6, (int) (sampleRate * 0.12) / shift);
        List<int[]> segments = new ArrayList<>();
        int segStart = -1;
        int silentCount = 0;
        for (int f = 0; f < numFrames; f++) {
            if (voice[f]) {
                if (segStart < 0) {
                    segStart = f;
                }
                silentCount = 0;
            } else if (segStart >= 0) {
                silentCount++;
                if (silentCount >= minGapFrames) {
                    segments.add(new int[]{segStart, f - silentCount});
                    segStart = -1;
                    silentCount = 0;
                }
            }
        }
        if (segStart >= 0) {
            segments.add(new int[]{segStart, numFrames - 1});
        }
        return segments.toArray(new int[0][2]);
    }

    /**
     * 剪切掉首尾多余的无效静音，但保留适当静音边距（默认约 100ms），
     * 使剪切后的录音与 TTS 波形的静音结构相近。
     * 无语音段时返回原数组。
     */
    public static float[] trimSilence(float[] samples, int sampleRate) {
        return trimSilence(samples, sampleRate, (int) (sampleRate * 0.1));
    }

    /**
     * 剪切掉首尾多余的无效静音，保留有声段前后各 marginSamples 的静音边距。
     */
    public static float[] trimSilence(float[] samples, int sampleRate, int marginSamples) {
        if (samples == null || samples.length == 0 || sampleRate <= 0) {
            return samples;
        }
        int[][] segs = wordSegments(samples, sampleRate);
        if (segs.length == 0) {
            return samples;
        }
        int frameLen = (int) (sampleRate * 0.025);
        int shift = (int) (sampleRate * 0.010);
        int margin = Math.max(0, marginSamples);
        // 尾部保护：额外保留约 250ms，避免 VAD 把末尾渐弱尾音（尾辅音/轻声）判为静音而切掉
        int tailGuard = (int) (sampleRate * 0.25);
        int startSample = Math.max(0, segs[0][0] * shift - margin);
        int endSample = Math.min(samples.length,
                (segs[segs.length - 1][1] + 1) * shift + frameLen + margin + tailGuard);
        if (endSample <= startSample) {
            return samples;
        }
        return Arrays.copyOfRange(samples, startSample, endSample);
    }
}
