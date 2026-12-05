package com.mmjang.ankihelper.speech;

/**
 * 单个音素的声学评分结果。
 */
public final class PhonemeScore {

    public final Phoneme phoneme;
    public final int score;
    public final Grade grade;
    /** 该音素在标准音频上的帧区间 [start, end]。 */
    public final int startFrameStd;
    public final int endFrameStd;

    public PhonemeScore(Phoneme phoneme, int score, Grade grade,
                        int startFrameStd, int endFrameStd) {
        this.phoneme = phoneme;
        this.score = score;
        this.grade = grade;
        this.startFrameStd = startFrameStd;
        this.endFrameStd = endFrameStd;
    }

    public static Grade gradeOf(int score) {
        if (score >= 80) {
            return Grade.GOOD;
        }
        if (score >= 60) {
            return Grade.MID;
        }
        return Grade.BAD;
    }
}
