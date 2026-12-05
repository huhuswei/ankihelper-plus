package com.mmjang.ankihelper.speech;

import java.util.List;

/**
 * 一个英文词的逐音素评分结果。
 */
public final class WordPhonemeScore {

    public final String word;
    /** 是否成功切出音素（false 时该词不着色）。 */
    public final boolean hasPhonemes;
    /** 第一组发音的逐音素得分。 */
    public final List<PhonemeScore> scores;
    /** 所有发音组的逐音素得分（每组一个 List；无多发音时只有一组）。 */
    public final List<List<PhonemeScore>> scoreSets;
    /** 所有发音的音素组（显示用；无多发音时只有一组）。 */
    public final List<List<Phoneme>> phonemeSets;
    /** 该词所有音素得分的时长加权平均（多发音时取最优组）。 */
    public final int acousticScore;
    /** 用户是否读出该词（例句评分时未读词显示为黑色）。 */
    public final boolean userRead;

    public WordPhonemeScore(String word, boolean hasPhonemes,
                            List<PhonemeScore> scores, int acousticScore, boolean userRead) {
        this(word, hasPhonemes, scores, null, null, acousticScore, userRead);
    }

    public WordPhonemeScore(String word, boolean hasPhonemes,
                            List<PhonemeScore> scores, List<List<Phoneme>> phonemeSets,
                            int acousticScore, boolean userRead) {
        this(word, hasPhonemes, scores, null, phonemeSets, acousticScore, userRead);
    }

    public WordPhonemeScore(String word, boolean hasPhonemes,
                            List<PhonemeScore> scores, List<List<PhonemeScore>> scoreSets,
                            List<List<Phoneme>> phonemeSets,
                            int acousticScore, boolean userRead) {
        this.word = word;
        this.hasPhonemes = hasPhonemes;
        this.scores = scores;
        this.scoreSets = scoreSets;
        this.phonemeSets = phonemeSets;
        this.acousticScore = acousticScore;
        this.userRead = userRead;
    }
}
