package com.mmjang.ankihelper.data.dict;

import java.util.Locale;

/**
 * 语言目录：语言码（ISO2）↔ 显示名的唯一对照表。
 * <p>
 * 顺序与 {@link DictLanguageType#getLanguageNameList()} 一一对应（含国旗的原生名直接复用后者，
 * 避免两处各维护一份字面量）；末位为「未指定」（空码）。
 * <p>
 * 所有「选择语言」的界面（预览项组语言、卡片指定语言）都应使用这里，新增语言只改本类与
 * {@link DictLanguageType#getLanguageNameList()}，不再散落到各 Activity。
 */
public final class LanguageCatalog {

    /** 未指定语言的码值（与 {@code HistoryPreviewGroup.language} 空串语义一致）。 */
    public static final String UNSPECIFIED = "";

    /**
     * 与 {@link DictLanguageType#getLanguageNameList()} 索引一一对应的 ISO2 语言代码。
     * 末位空串表示「未指定」。
     */
    private static final String[] ISO2_CODES =
            {"zh", "ru", "en", "fr", "de", "es", "ja", "ko", "th", "ar", UNSPECIFIED};

    /** 各语言在提示文案里使用的英文名（音素/文本分等对话框标题）。 */
    private static final String[] ENGLISH_NAMES =
            {"Chinese", "Russian", "English", "French", "German",
                    "Spanish", "Japanese", "Korean", "Thai", "Arabic", ""};

    /** 一条语言目录项。 */
    public static final class Entry {
        /** ISO2 语言码；空串表示「未指定」。 */
        public final String iso2;
        /** 带国旗的原生显示名（如 「🇬🇧 English」）；「未指定」为 {@code DictLanguageType} 中的占位名。 */
        public final String displayName;
        /** 提示文案里的英文名（如 "English"）；未指定为空串。 */
        public final String englishName;

        Entry(String iso2, String displayName, String englishName) {
            this.iso2 = iso2;
            this.displayName = displayName;
            this.englishName = englishName;
        }

        public boolean isUnspecified() {
            return iso2.isEmpty();
        }
    }

    private LanguageCatalog() {
    }

    /** 全部语言项（末位为「未指定」）。 */
    public static Entry[] entries() {
        String[] names = DictLanguageType.getLanguageNameList();
        Entry[] result = new Entry[ISO2_CODES.length];
        for (int i = 0; i < ISO2_CODES.length; i++) {
            String display = i < names.length ? names[i] : "";
            result[i] = new Entry(ISO2_CODES[i], display, ENGLISH_NAMES[i]);
        }
        return result;
    }

    /** 下拉/单选列表用的显示名数组。 */
    public static String[] displayNames() {
        Entry[] entries = entries();
        String[] result = new String[entries.length];
        for (int i = 0; i < entries.length; i++) {
            result[i] = entries[i].displayName;
        }
        return result;
    }

    /** 语言码在目录中的下标；未知语言返回末位「未指定」的下标。 */
    public static int indexOf(String iso2) {
        String code = normalize(iso2);
        for (int i = 0; i < ISO2_CODES.length; i++) {
            if (ISO2_CODES[i].equals(code)) {
                return i;
            }
        }
        return ISO2_CODES.length - 1;
    }

    /** 带国旗的原生显示名；未收录的语言退回 {@link DictLanguageType#getNameByLangISO2(String)}。 */
    public static String displayNameOf(String iso2) {
        String code = normalize(iso2);
        for (Entry entry : entries()) {
            if (entry.iso2.equals(code)) {
                return entry.displayName;
            }
        }
        return code.isEmpty() ? "" : DictLanguageType.getNameByLangISO2(code);
    }

    /** 提示文案里的英文名；未收录时退回大写的语言码。 */
    public static String englishNameOf(String iso2) {
        String code = normalize(iso2);
        if (code.isEmpty()) {
            return "";
        }
        for (Entry entry : entries()) {
            if (entry.iso2.equals(code)) {
                return entry.englishName;
            }
        }
        String extra = extraEnglishName(code);
        return extra != null ? extra : code.toUpperCase(Locale.ROOT);
    }

    /**
     * 目录之外的语言码英文名。这些码不出现在「选择语言」列表里（不进 {@link #entries()}），
     * 但音素评分/文本识别模型会用到，例如粤语、葡语与「中英双语」复合码。
     */
    private static String extraEnglishName(String code) {
        switch (code) {
            case "pt": return "Portuguese";
            case "yue": return "Cantonese";
            case "zh_en": return "中英双语 / Chinese + English";
            case "zh_en_ja_ko_yue":
                return "多语言 / Chinese, Cantonese, English, Japanese, Korean";
            default: return null;
        }
    }

    private static String normalize(String iso2) {
        return iso2 == null ? "" : iso2.trim().toLowerCase(Locale.ROOT);
    }
}
