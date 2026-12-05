package com.mmjang.ankihelper.data.ai.asr;

/**
 * Whisper 解码用的小工具（源自 RTranslator tools/nn/Utils.java）。
 */
final class WhisperUtils {

    private WhisperUtils() {
    }

    static int getIndexOfLargest(float[] array) {
        if (array == null || array.length == 0) {
            return -1;
        }
        int largestIndex = 0;
        float largest = -Float.MAX_VALUE;
        for (int i = 0; i < array.length; i++) {
            if (array[i] > largest) {
                largestIndex = i;
                largest = array[largestIndex];
            }
        }
        return largestIndex;
    }
}
