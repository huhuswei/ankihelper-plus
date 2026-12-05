package com.mmjang.ankihelper.data.database;

public final class DBContract {
    private DBContract(){}

    public static class History{
        public static final String TABLE_NAME = "history";
        public static final String COLUMN_TIME_STAMP = "timestamp";
        public static final String COLUMN_TYPE = "type";
        public static final String COLUMN_WORD = "word";
        public static final String COLUMN_SENTENCE = "sentence";
        public static final String COLUMN_DICTIONARY = "dictionary";
        public static final String COLUMN_DEFINITION = "definition";
        public static final String COLUMN_AI_DEFINITION = "ai_definition";
        public static final String COLUMN_TRANSLATION = "translation";
        public static final String COLUMN_NOTE = "note";
        public static final String COLUMN_URL = "url";
        public static final String COLUMN_TAG = "tag";
        public static final String COLUMN_AI_ACTIONS = "ai_actions";
        public static final String COLUMN_PREVIEW_GROUP_ID = "preview_group_id";
        /** 卡片显式指定的语言（ISO2）；空表示未指定，由 LanguageResolver 按组/文本推导。 */
        public static final String COLUMN_LANGUAGE = "language";
        /** 最近一次保存到 AnkiDroid 的 note id；0 表示尚未保存/已失效。 */
        public static final String COLUMN_NOTE_ID = "note_id";
    }

    public static class Plan{
        public static final String TABLE_NAME = "plan";
        public static final String COLUMN_PLAN_NAME = "planname";
        public static final String COLUMN_DICTIONARY_KEY = "dictionarykey";
        public static final String COLUMN_OUTPUT_DECK_ID = "outputdeckid";
        public static final String COLUMN_OUTPUT_MODEL_ID = "outputmodelid";
        public static final String COLUMN_FIELDS_MAP = "fieldsmap";
    }

    public static class Book{
        public static final String TABLE_NAME = "book";
        public static final String COLUMN_ID = "id"; //creation OPOCH time in millis
        public static final String COLUMN_LAST_OPEN_TIME =  "lastopentime";
        public static final String COLUMN_BOOK_NAME = "bookname";
        public static final String COLUMN_AUTHOR = "author";
        public static final String COLUMN_BOOK_PATH = "bookpath";
        public static final String COLUMN_READ_POSITION = "readposition"; //stored in json format
    }

    /** 单词复习状态（遗忘曲线）。按单词去重。 */
    public static class WordReview{
        public static final String TABLE_NAME = "word_review";
        public static final String COLUMN_WORD = "word";
        public static final String COLUMN_STAGE = "stage";
        public static final String COLUMN_LAST_REVIEW = "lastreview";
        public static final String COLUMN_USE_AI = "useai";
        public static final String COLUMN_REVIEW_COUNT = "reviewcount";
        public static final String COLUMN_SUCCESS_COUNT = "successcount";
        /** 上次复习前一刻的记忆保留率百分比 0-100（供历史列表参考线使用）。 */
        public static final String COLUMN_LAST_RETENTION = "lastretention";
    }

    /** 例句翻译共享缓存：同一例句只翻译一次，其它卡片直接复用。 */
    public static class SentenceTranslation{
        public static final String TABLE_NAME = "sentence_translation";
        public static final String COLUMN_SENTENCE = "sentence";
        public static final String COLUMN_TRANSLATION = "translation";
    }

    /** AI 按钮内容共享缓存：按按钮 + 单词/例句 去重。 */
    public static class AiShare{
        public static final String TABLE_NAME = "ai_share";
        public static final String COLUMN_BUTTON_ID = "button_id";
        public static final String COLUMN_SHARE_KEY = "share_key";
        public static final String COLUMN_CONTENT = "content";
    }

    /** 视频词典：单词 → 字幕句子 → 可定位的 B 站视频链接。 */
    public static class SubtitleWordIndex{
        public static final String TABLE_NAME = "subtitle_word_index";
        /** 归一化（小写）词元；中文按单字存储，多字查询走 sentence_norm 子串匹配。 */
        public static final String COLUMN_WORD = "word";
        /** 原字幕句子，用于展示。 */
        public static final String COLUMN_SENTENCE = "sentence";
        /** 小写字幕句子，用于中文子串搜索。 */
        public static final String COLUMN_SENTENCE_NORM = "sentence_norm";
        public static final String COLUMN_BVID = "bvid";
        public static final String COLUMN_CID = "cid";
        public static final String COLUMN_TRACK_ID = "track_id";
        public static final String COLUMN_TRACK_TITLE = "track_title";
        public static final String COLUMN_TRACK_KIND = "track_kind";
        public static final String COLUMN_FROM_MS = "from_ms";
        public static final String COLUMN_TO_MS = "to_ms";
    }

    /** 字幕整理标记：记录已整理的 (视频, 字幕轨) 及其内容指纹，防止重复整理。 */
    public static class SubtitleIndexMark{
        public static final String TABLE_NAME = "subtitle_index_mark";
        public static final String COLUMN_BVID = "bvid";
        public static final String COLUMN_CID = "cid";
        public static final String COLUMN_TRACK_ID = "track_id";
        /** 内容指纹 "{cueCount}:{cues.hashCode()}"，变化表示字幕已更新需重新整理。 */
        public static final String COLUMN_FINGERPRINT = "fingerprint";
        public static final String COLUMN_CUE_COUNT = "cue_count";
        public static final String COLUMN_INDEXED_AT = "indexed_at";
    }
}
