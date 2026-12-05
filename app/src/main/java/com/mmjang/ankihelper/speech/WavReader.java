package com.mmjang.ankihelper.speech;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 简易 wav 读取器：解析 RIFF 头（fmt/data chunk），支持 8/16/24bit 位深、
 * 单/双声道，归一化到 [-1,1] 的单声道 float 采样，并返回采样率。
 * <p>
 * 标准 TTS 合成的 wav 采样率可能为 22.05kHz，用户录音为 16kHz，两者都兼容。
 */
public final class WavReader {

    /** 读取结果：单声道归一化采样 + 采样率。 */
    public static final class WavData {
        public final float[] samples;
        public final int sampleRate;

        public WavData(float[] samples, int sampleRate) {
            this.samples = samples;
            this.sampleRate = sampleRate;
        }
    }

    private WavReader() {
    }

    /**
     * 读取 wav 文件。解析失败或异常时返回空数据（samples 长度 0）。
     */
    public static WavData read(File file) {
        if (file == null || !file.exists() || file.length() < 44) {
            return new WavData(new float[0], 16000);
        }
        byte[] data;
        try {
            data = new byte[(int) file.length()];
            try (FileInputStream in = new FileInputStream(file)) {
                int read = 0;
                while (read < data.length) {
                    int n = in.read(data, read, data.length - read);
                    if (n <= 0) {
                        break;
                    }
                    read += n;
                }
            }
        } catch (IOException e) {
            return new WavData(new float[0], 16000);
        }
        if (data.length < 12
                || !"RIFF".equals(new String(data, 0, 4, StandardCharsets.US_ASCII))
                || !"WAVE".equals(new String(data, 8, 4, StandardCharsets.US_ASCII))) {
            return new WavData(new float[0], 16000);
        }

        int sampleRate = 16000;
        int channels = 1;
        int bitsPerSample = 16;
        int dataOffset = -1;
        int dataLength = 0;

        int offset = 12;
        while (offset + 8 <= data.length) {
            String id = new String(data, offset, 4, StandardCharsets.US_ASCII);
            int size = readIntLE(data, offset + 4);
            int body = offset + 8;
            if (body + size > data.length) {
                break;
            }
            if ("fmt ".equals(id) && size >= 16 && body + 16 <= data.length) {
                channels = readShortLE(data, body + 2);
                sampleRate = readIntLE(data, body + 4);
                bitsPerSample = readShortLE(data, body + 14);
            } else if ("data".equals(id)) {
                dataOffset = body;
                dataLength = size;
                break;
            }
            offset += 8 + size + (size & 1);
        }
        if (dataOffset < 0) {
            // 兜底：标准 44 字节 16bit PCM 头
            sampleRate = 16000;
            channels = 1;
            bitsPerSample = 16;
            dataOffset = 44;
            dataLength = data.length - 44;
        }

        if (sampleRate <= 0 || channels <= 0 || bitsPerSample <= 0 || dataOffset < 0) {
            return new WavData(new float[0], 16000);
        }
        if (dataLength < 0 || dataOffset + dataLength > data.length) {
            dataLength = data.length - dataOffset;
        }

        int bytesPerSample = bitsPerSample / 8;
        if (bytesPerSample <= 0) {
            return new WavData(new float[0], sampleRate);
        }
        int frameCount = dataLength / (bytesPerSample * channels);
        float[] samples = new float[frameCount];
        for (int i = 0; i < frameCount; i++) {
            float acc = 0f;
            for (int c = 0; c < channels; c++) {
                int pos = dataOffset + (i * channels + c) * bytesPerSample;
                acc += readSample(data, pos, bytesPerSample);
            }
            samples[i] = acc / channels;
        }
        return new WavData(samples, sampleRate);
    }

    private static float readSample(byte[] data, int pos, int bytesPerSample) {
        if (pos < 0 || pos + bytesPerSample > data.length) {
            return 0f;
        }
        int value = 0;
        for (int b = bytesPerSample - 1; b >= 0; b--) {
            value = (value << 8) | (data[pos + b] & 0xFF);
        }
        // 有符号整数，按位深归一化
        if (bytesPerSample == 1) {
            return ((data[pos] & 0xFF) - 128) / 128f;
        }
        int max = (1 << (bytesPerSample * 8 - 1));
        int signMask = (1 << (bytesPerSample * 8 - 1));
        if ((value & signMask) != 0) {
            value -= (1 << (bytesPerSample * 8));
        }
        return value / (float) max;
    }

    private static int readIntLE(byte[] data, int pos) {
        return (data[pos] & 0xFF)
                | ((data[pos + 1] & 0xFF) << 8)
                | ((data[pos + 2] & 0xFF) << 16)
                | ((data[pos + 3] & 0xFF) << 24);
    }

    private static int readShortLE(byte[] data, int pos) {
        return (data[pos] & 0xFF) | ((data[pos + 1] & 0xFF) << 8);
    }
}
