package com.mmjang.ankihelper.speech;

import java.util.List;

/**
 * 声学音素评分的最终结果。
 */
public final class ScoreResult {

    /** 融合后的总体分 0~100。 */
    public final int overall;
    /** 纯文本编辑距离分。 */
    public final int textScore;
    /** 纯声学音素分。 */
    public final int acousticScore;
    /** 是否成功完成声学音素评分（false 时仅 textScore 有效）。 */
    public final boolean available;
    public final List<WordPhonemeScore> words;

    /** 标准发音的帧振幅（按标准时间轴，每帧一个值），用于波形对齐显示。 */
    public final float[] standardAmplitudes;
    /** 用户录音按标准时间轴对齐后的帧振幅（与 standardAmplitudes 等长）。 */
    public final float[] alignedUserAmplitudes;
    /** 诊断信息：评分降级或未识别到目标音素时的原因；正常为 null。 */
    public final String reason;

    public ScoreResult(int overall, int textScore, int acousticScore,
                       boolean available, List<WordPhonemeScore> words) {
        this(overall, textScore, acousticScore, available, words, null, null, null);
    }

    public ScoreResult(int overall, int textScore, int acousticScore,
                       boolean available, List<WordPhonemeScore> words,
                       float[] standardAmplitudes, float[] alignedUserAmplitudes) {
        this(overall, textScore, acousticScore, available, words,
                standardAmplitudes, alignedUserAmplitudes, null);
    }

    public ScoreResult(int overall, int textScore, int acousticScore,
                       boolean available, List<WordPhonemeScore> words,
                       float[] standardAmplitudes, float[] alignedUserAmplitudes, String reason) {
        this.overall = overall;
        this.textScore = textScore;
        this.acousticScore = acousticScore;
        this.available = available;
        this.words = words;
        this.standardAmplitudes = standardAmplitudes;
        this.alignedUserAmplitudes = alignedUserAmplitudes;
        this.reason = reason;
    }
}
