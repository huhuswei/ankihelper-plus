package com.mmjang.ankihelper.speech;

import java.util.List;

/**
 * 一个英文词的音素序列（用于音标解析阶段）。
 */
public final class WordPhonemes {

    public final String word;
    /** 第一组发音的音素（评分引擎使用）。 */
    public final List<Phoneme> phonemes;
    /** 所有发音的音素组（一个词可有多个发音，显示时逗号分隔；无多发音时只有一组）。 */
    public final List<List<Phoneme>> phonemeSets;
    /** 音标来源是否权威（本地词典或内置词表）；G2P 兜底为 false。 */
    public final boolean authoritative;

    public WordPhonemes(String word, List<Phoneme> phonemes, boolean authoritative) {
        this(word, phonemes, java.util.Collections.singletonList(phonemes), authoritative);
    }

    public WordPhonemes(String word, List<Phoneme> phonemes,
                        List<List<Phoneme>> phonemeSets, boolean authoritative) {
        this.word = word;
        this.phonemes = phonemes;
        this.phonemeSets = phonemeSets != null && !phonemeSets.isEmpty()
                ? phonemeSets : java.util.Collections.singletonList(phonemes);
        this.authoritative = authoritative;
    }
}
