package com.mmjang.ankihelper.data.history;

import android.text.TextUtils;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.ExternalDatabase;

//private long timeStamp;
//private int type;
//private String word;
//private String sentence;
//private String dictionary;
//private String definition;
//private String translation;
//
//private String note;
//private String tag;
public class HistoryUtil {
    public static void savePopupOpen(String sentence){
        HistoryPOJO history = new HistoryPOJO();
        history.setType(HistoryType.POPUP_OPEN);
        history.setTimeStamp(System.currentTimeMillis());
        history.setSentence(sentence);
        ExternalDatabase.getInstance().insertHistory(history);
        }

    public static void saveWordlookup(String sentence, String word, String note, String url){
        HistoryPOJO history = new HistoryPOJO();
        history.setType(HistoryType.WORD_LOOK_UP);
        history.setTimeStamp(System.currentTimeMillis());
        history.setSentence(sentence);
        history.setWord(word);
        history.setNote(note == null ? "" : note);
        history.setUrl(url == null ? "" : url);
        // 同一单词 + 同一例句不重复记录，只更新查询时间（同时刷新笔记/链接）
        if (!ExternalDatabase.getInstance().touchHistoryIfExists(history)) {
            // 首次产生查词记录时，按例句/单词语言自动选择匹配的预览项组
            applyLanguagePreviewGroup(history);
            ExternalDatabase.getInstance().insertHistory(history);
        }
    }

    /**
     * 首次查词（同词同句无已有记录）时，通过例句语言自动选择预览项组：
     * 在设置了该语言的组中优先取最近使用的那一个；没有匹配组则保持默认组。
     */
    private static void applyLanguagePreviewGroup(HistoryPOJO history) {
        String text = history.getSentence();
        if (TextUtils.isEmpty(text)) {
            text = history.getWord();
        }
        if (TextUtils.isEmpty(text)) {
            return;
        }
        String lang = LanguageResolver.detect(text);
        HistoryPreviewGroup group = Settings.getInstance(MyApplication.getContext())
                .getPreviewGroupByLanguage(lang);
        if (group != null) {
            history.setPreviewGroupId(group.getId());
        }
    }

    public static void saveNoteAdd(String sentence, String word,
                                   String dictionary, String definition,
                                   String translation, String note, String tag){
        HistoryPOJO history = new HistoryPOJO();
        history.setType(HistoryType.NOTE_ADD);
        history.setTimeStamp(System.currentTimeMillis());
        history.setSentence(sentence);
        history.setWord(word);
        history.setDictionary(dictionary);
        history.setDefinition(definition);
        history.setTranslation(translation);
        history.setNote(note);
        history.setTag(tag);
        ExternalDatabase.getInstance().insertHistory(history);
    }

    /**
     * 查词完成后，把该单词最新一条查词记录的释义与词典名回填上去（仅填空）。
     */
    public static void updateWordLookupDefinition(String word, String definition, String dictionary){
        ExternalDatabase.getInstance().updateHistoryDefinition(word, definition, dictionary);
    }

    /**
     * 用户点击某张释义卡片时，强制更新该单词最新一条查词记录的词典释义。
     */
    public static void updateWordLookupDefinitionForce(String word, String definition, String dictionary){
        ExternalDatabase.getInstance().updateHistoryDefinitionForce(word, definition, dictionary);
    }

    /**
     * 弹窗翻译完成后，把该单词最新一条查词记录的例句翻译回填上去。
     */
    public static void updateWordLookupTranslation(String word, String translation){
        ExternalDatabase.getInstance().updateHistoryTranslationForWord(word, translation);
    }
}
