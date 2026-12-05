package com.mmjang.ankihelper.speech;

/**
 * 单个音素：IPA 符号 + 时长先验权重（用于标准音频音素边界估计）。
 */
public final class Phoneme {

    public final String symbol;
    /** 是否元音（含双元音/长元音）。 */
    public final boolean vowel;
    /** 是否带主重音标记 ˈ（仅显示用）。 */
    public final boolean stressed;
    /** 时长先验权重，越大该音素在词内占的时间越长。 */
    public final float durationWeight;

    public Phoneme(String symbol, boolean vowel, boolean stressed, float durationWeight) {
        this.symbol = symbol;
        this.vowel = vowel;
        this.stressed = stressed;
        this.durationWeight = durationWeight;
    }

    @Override
    public String toString() {
        return symbol;
    }
}
