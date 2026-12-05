package com.mmjang.ankihelper.speech;

/**
 * 音标风格转换（英式 IPA → 美式 IPA 的常用规则映射）。
 * <p>
 * 仅转换影响听感的主要差异：短 o（ɒ→ɑ）、长 a（ɑː→ɑ）、长 o（ɔː→ɔ）、
 * 中元音儿化（ɜː→ɜ）、英式双元音（əʊ→oʊ）。其余符号保持原样，
 * 且转换结果都在 {@link IPAPhonemeParser} 支持的符号集内，不会丢失音素。
 */
public final class IpaStyle {

    private IpaStyle() {
    }

    /** 把英式 IPA 串转换为美式风格；输入为 null 时原样返回。 */
    public static String toAmerican(String ipa) {
        if (ipa == null) {
            return null;
        }
        return ipa
                .replace("ɑː", "ɑ")
                .replace("ɒ", "ɑ")
                .replace("ɔː", "ɔ")
                .replace("ɜː", "ɜ")
                .replace("əʊ", "oʊ");
    }
}
