package com.mmjang.ankihelper.data.ai.asr;

/**
 * Whisper 语音识别结果回调。
 */
public interface WhisperResultListener {
    /**
     * 识别成功。
     *
     * @param text            识别出的文本
     * @param confidenceScore 置信度（越大越好）
     */
    void onResult(String text, double confidenceScore);

    /**
     * 识别失败。
     *
     * @param errorMessage 错误描述
     */
    void onError(String errorMessage);
}
