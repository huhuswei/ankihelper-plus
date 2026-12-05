package com.mmjang.ankihelper.data.history;

public class HistoryPOJO {
    private long timeStamp;
    private int type;
    private String word;
    private String sentence;
    private String dictionary;
    private String definition;
    private String aiDefinition;
    private String translation;

    private String note;
    private String url;
    private String tag;
    private String aiActionsJson;
    /** 卡片所属的预览项组 id；空时视为默认组。 */
    private String previewGroupId;
    /** 卡片显式指定的语言（ISO2）；空表示未指定，交由 {@link LanguageResolver} 按组/文本推导。 */
    private String language;
    /** 最近一次保存到 AnkiDroid 的 note id；0 表示尚未保存/已失效。 */
    private long noteId;

    public HistoryPOJO(){
        word = "";
        sentence = "";
        dictionary = "";
        definition = "";
        aiDefinition = "";
        translation = "";
        note = "";
        url = "";
        tag = "";
        aiActionsJson = "";
        previewGroupId = HistoryPreviewGroup.DEFAULT_GROUP_ID;
        language = "";
        noteId = 0L;
    }

    public long getTimeStamp() {
        return timeStamp;
    }

    public void setTimeStamp(long timeStamp) {
        this.timeStamp = timeStamp;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public String getWord() {
        return word;
    }

    public void setWord(String word) {
        this.word = word;
    }

    public String getSentence() {
        return sentence;
    }

    public void setSentence(String sentence) {
        this.sentence = sentence;
    }

    public String getDictionary() {
        return dictionary;
    }

    public void setDictionary(String dictionary) {
        this.dictionary = dictionary;
    }

    public String getDefinition() {
        return definition;
    }

    public void setDefinition(String definition) {
        this.definition = definition;
    }

    public String getAiDefinition() {
        return aiDefinition;
    }

    public void setAiDefinition(String aiDefinition) {
        this.aiDefinition = aiDefinition;
    }

    public String getTranslation() {
        return translation;
    }

    public void setTranslation(String translation) {
        this.translation = translation;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getTag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public String getAiActionsJson() {
        return aiActionsJson;
    }

    public void setAiActionsJson(String aiActionsJson) {
        this.aiActionsJson = aiActionsJson == null ? "" : aiActionsJson;
    }

    public String getPreviewGroupId() {
        if (previewGroupId == null || previewGroupId.isEmpty()) {
            return HistoryPreviewGroup.DEFAULT_GROUP_ID;
        }
        return previewGroupId;
    }

    public void setPreviewGroupId(String previewGroupId) {
        this.previewGroupId = previewGroupId == null || previewGroupId.isEmpty()
                ? HistoryPreviewGroup.DEFAULT_GROUP_ID : previewGroupId;
    }

    /** 卡片显式指定的语言（ISO2）；空串表示未指定。 */
    public String getLanguage() {
        return language == null ? "" : language;
    }

    public void setLanguage(String language) {
        this.language = language == null ? "" : language;
    }

    /** 最近一次保存到 AnkiDroid 的 note id；0 表示未保存。 */
    public long getNoteId() {
        return noteId;
    }

    public void setNoteId(long noteId) {
        this.noteId = noteId;
    }
}