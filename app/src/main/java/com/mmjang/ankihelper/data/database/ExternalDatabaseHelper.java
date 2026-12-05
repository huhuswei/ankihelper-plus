package com.mmjang.ankihelper.data.database;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.mmjang.ankihelper.util.Trace;

public class ExternalDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "ankihelper.db";
    private static final int VERSION = 20;
    Context mContext;

    private static final String SQL_CREATE_WORD_REVIEW = String.format(
            "create table if not exists %s (%s text primary key, %s integer default 0, %s integer default 0, %s integer default 1, %s integer default 0, %s integer default 0, %s integer default -1)",
            DBContract.WordReview.TABLE_NAME,
            DBContract.WordReview.COLUMN_WORD,
            DBContract.WordReview.COLUMN_STAGE,
            DBContract.WordReview.COLUMN_LAST_REVIEW,
            DBContract.WordReview.COLUMN_USE_AI,
            DBContract.WordReview.COLUMN_REVIEW_COUNT,
            DBContract.WordReview.COLUMN_SUCCESS_COUNT,
            DBContract.WordReview.COLUMN_LAST_RETENTION);

    private static final String SQL_CREATE_SENTENCE_TRANSLATION = String.format(
            "create table if not exists %s (%s text primary key, %s text)",
            DBContract.SentenceTranslation.TABLE_NAME,
            DBContract.SentenceTranslation.COLUMN_SENTENCE,
            DBContract.SentenceTranslation.COLUMN_TRANSLATION);

    private static final String SQL_CREATE_AI_SHARE = String.format(
            "create table if not exists %s (%s text, %s text, %s text, primary key (%s, %s))",
            DBContract.AiShare.TABLE_NAME,
            DBContract.AiShare.COLUMN_BUTTON_ID,
            DBContract.AiShare.COLUMN_SHARE_KEY,
            DBContract.AiShare.COLUMN_CONTENT,
            DBContract.AiShare.COLUMN_BUTTON_ID,
            DBContract.AiShare.COLUMN_SHARE_KEY);

    private static final String SQL_CREATE_SUBTITLE_WORD_INDEX = String.format(
            "create table if not exists %s (%s text, %s text, %s text, %s text, %s integer, %s text, %s text, %s text, %s integer, %s integer)",
            DBContract.SubtitleWordIndex.TABLE_NAME,
            DBContract.SubtitleWordIndex.COLUMN_WORD,
            DBContract.SubtitleWordIndex.COLUMN_SENTENCE,
            DBContract.SubtitleWordIndex.COLUMN_SENTENCE_NORM,
            DBContract.SubtitleWordIndex.COLUMN_BVID,
            DBContract.SubtitleWordIndex.COLUMN_CID,
            DBContract.SubtitleWordIndex.COLUMN_TRACK_ID,
            DBContract.SubtitleWordIndex.COLUMN_TRACK_TITLE,
            DBContract.SubtitleWordIndex.COLUMN_TRACK_KIND,
            DBContract.SubtitleWordIndex.COLUMN_FROM_MS,
            DBContract.SubtitleWordIndex.COLUMN_TO_MS);

    private static final String SQL_CREATE_INDEX_SUBTITLE_WORD = String.format(
            "create index if not exists idx_subtitle_word on %s (%s)",
            DBContract.SubtitleWordIndex.TABLE_NAME,
            DBContract.SubtitleWordIndex.COLUMN_WORD);

    private static final String SQL_CREATE_SUBTITLE_INDEX_MARK = String.format(
            "create table if not exists %s (%s text, %s integer, %s text, %s text, %s integer, %s integer, primary key (%s, %s, %s))",
            DBContract.SubtitleIndexMark.TABLE_NAME,
            DBContract.SubtitleIndexMark.COLUMN_BVID,
            DBContract.SubtitleIndexMark.COLUMN_CID,
            DBContract.SubtitleIndexMark.COLUMN_TRACK_ID,
            DBContract.SubtitleIndexMark.COLUMN_FINGERPRINT,
            DBContract.SubtitleIndexMark.COLUMN_CUE_COUNT,
            DBContract.SubtitleIndexMark.COLUMN_INDEXED_AT,
            DBContract.SubtitleIndexMark.COLUMN_BVID,
            DBContract.SubtitleIndexMark.COLUMN_CID,
            DBContract.SubtitleIndexMark.COLUMN_TRACK_ID);

    private static final String SQL_CREATE_HISTORY = String.format(
            "create table if not exists %s (%s integer primary key, %s integer, %s text, %s text, %s text, %s text, %s text, %s text, %s text, %s text, %s text, %s text, %s text, %s text, %s integer default 0)",
            DBContract.History.TABLE_NAME, DBContract.History.COLUMN_TIME_STAMP,
            DBContract.History.COLUMN_TYPE, DBContract.History.COLUMN_WORD,
            DBContract.History.COLUMN_SENTENCE, DBContract.History.COLUMN_DICTIONARY,
            DBContract.History.COLUMN_DEFINITION, DBContract.History.COLUMN_AI_DEFINITION,
            DBContract.History.COLUMN_TRANSLATION, DBContract.History.COLUMN_NOTE,
            DBContract.History.COLUMN_URL, DBContract.History.COLUMN_TAG,
            DBContract.History.COLUMN_AI_ACTIONS, DBContract.History.COLUMN_PREVIEW_GROUP_ID,
            DBContract.History.COLUMN_LANGUAGE, DBContract.History.COLUMN_NOTE_ID);

    private static final String SQL_CREATE_PLAN = String.format(
            "create table if not exists %s (%s text, %s text, %s integer, %s integer, %s text)",
            DBContract.Plan.TABLE_NAME,
            DBContract.Plan.COLUMN_PLAN_NAME,
            DBContract.Plan.COLUMN_DICTIONARY_KEY,
            DBContract.Plan.COLUMN_OUTPUT_DECK_ID,
            DBContract.Plan.COLUMN_OUTPUT_MODEL_ID,
            DBContract.Plan.COLUMN_FIELDS_MAP
    );

    private static final String SQL_CREATE_DICT_TABLE = "CREATE TABLE IF NOT EXISTS dict" +
            "(id integer, name text, lang text, " +
            "elements text, description text, tmpl text," +
            "ord integer)";
    private static final String SQL_CREATE_ENTRY_TABLE = "CREATE TABLE IF NOT EXISTS entry" +
            "(dict_id integer, headword text, entry_texts text)";

    private static final String SQL_CREATE_INDEX = "CREATE INDEX IF NOT EXISTS headword_index ON entry (headword)";
    private static final String SQL_DROP_INDEX = "DROP INDEX IF EXISTS headword_index";


    private static final String SQL_CREATE_BOOK_TABLE = String.format(
            "create table if not exists %s (%s integer, %s integer, %s text, %s text, %s text, %s text)",
                DBContract.Book.TABLE_NAME,
                DBContract.Book.COLUMN_ID,
                DBContract.Book.COLUMN_LAST_OPEN_TIME,
                DBContract.Book.COLUMN_BOOK_NAME,
                DBContract.Book.COLUMN_AUTHOR,
                DBContract.Book.COLUMN_BOOK_PATH,
                DBContract.Book.COLUMN_READ_POSITION);

    private static final String SQL_ALTER_DICT_TABLE_ORD_COLUMN = "ALTER TABLE dict ADD COLUMN ord INTEGER DEFAULT 0";

    //mdict start
    private static final String SQL_CREATE_MDICT_TABLE = "CREATE TABLE IF NOT EXISTS mdict" +
            "(id integer, name text, css text, js text, lang integer, " +
            "elements text, description text, definition_regex text, tmpl text," +
            "ord integer)";
    private static final String SQL_DROP_MDICT_TABLE = "DROP TABLE mdict";

    private static final String SQL_ALTER_MDICT_TABLE_ORD_COLUMN = "ALTER TABLE mdict ADD COLUMN ord INTEGER DEFAULT 0";
    //mdict end

    public ExternalDatabaseHelper(Context context) {
        super(new ExternalDatabaseContext(context), DB_NAME, null, VERSION);
        mContext = context;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(SQL_CREATE_HISTORY);
        db.execSQL(SQL_CREATE_PLAN);
        db.execSQL(SQL_CREATE_DICT_TABLE);
        db.execSQL(SQL_CREATE_ENTRY_TABLE);
        db.execSQL(SQL_CREATE_BOOK_TABLE);
        db.execSQL(SQL_CREATE_MDICT_TABLE);
        db.execSQL(SQL_CREATE_WORD_REVIEW);
        db.execSQL(SQL_CREATE_SENTENCE_TRANSLATION);
        db.execSQL(SQL_CREATE_AI_SHARE);
        db.execSQL(SQL_CREATE_SUBTITLE_WORD_INDEX);
        db.execSQL(SQL_CREATE_INDEX_SUBTITLE_WORD);
        db.execSQL(SQL_CREATE_SUBTITLE_INDEX_MARK);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if(oldVersion == 1 && newVersion == 6){
            db.execSQL(SQL_CREATE_BOOK_TABLE);
            db.execSQL(SQL_CREATE_INDEX);
            db.execSQL(SQL_ALTER_DICT_TABLE_ORD_COLUMN);
            db.execSQL(SQL_CREATE_MDICT_TABLE);
        }

        if((oldVersion == 2) && newVersion == 6){
            db.execSQL(SQL_CREATE_INDEX);
            db.execSQL(SQL_ALTER_DICT_TABLE_ORD_COLUMN);
            db.execSQL(SQL_CREATE_MDICT_TABLE);
        }

        if(oldVersion == 3 && newVersion == 6) {
            db.execSQL(SQL_ALTER_DICT_TABLE_ORD_COLUMN);
            db.execSQL(SQL_CREATE_MDICT_TABLE);
        }

        if(oldVersion == 4 && newVersion == 6) {
            db.execSQL(SQL_CREATE_MDICT_TABLE);
        }

        if(oldVersion == 5 && newVersion == 6) {
            db.execSQL(SQL_DROP_MDICT_TABLE);
            db.execSQL(SQL_CREATE_MDICT_TABLE);
        }

        if(oldVersion == 6 && newVersion == 7) {
            db.execSQL(SQL_DROP_MDICT_TABLE);
            db.execSQL(SQL_CREATE_MDICT_TABLE);
        }

        // v8: 历史表新增 ai_definition 列，用于保存 AI 句中释义
        if(oldVersion < 8) {
            addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                    DBContract.History.COLUMN_AI_DEFINITION, "TEXT");
        }

        // v9: 新增单词复习状态表（遗忘曲线）
        if(oldVersion < 9) {
            db.execSQL(SQL_CREATE_WORD_REVIEW);
        }

        // v10: word_review 新增 useai 列（当前显示/测试使用词典释义还是 AI 释义）
        if(oldVersion < 10) {
            addColumnIfNotExists(db, DBContract.WordReview.TABLE_NAME,
                    DBContract.WordReview.COLUMN_USE_AI, "INTEGER DEFAULT 1");
        }

        // v11: 历史表新增 url 列，保存查词时的链接
        if(oldVersion < 11) {
            addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                    DBContract.History.COLUMN_URL, "TEXT");
        }

        // v12: 历史表新增 ai_actions 列，保存历史卡片底部按钮的 AI 生成结果（JSON Map）
        if(oldVersion < 12) {
            addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                    DBContract.History.COLUMN_AI_ACTIONS, "TEXT");
        }

        // v13: 新增例句翻译共享缓存表
        if(oldVersion < 13) {
            db.execSQL(SQL_CREATE_SENTENCE_TRANSLATION);
        }

        // v14: 新增 AI 按钮内容共享缓存表
        if(oldVersion < 14) {
            db.execSQL(SQL_CREATE_AI_SHARE);
        }

        // v15: word_review 新增复习次数/答对次数（二项式记忆保留率模型）
        if(oldVersion < 15) {
            addColumnIfNotExists(db, DBContract.WordReview.TABLE_NAME,
                    DBContract.WordReview.COLUMN_REVIEW_COUNT, "INTEGER DEFAULT 0");
            addColumnIfNotExists(db, DBContract.WordReview.TABLE_NAME,
                    DBContract.WordReview.COLUMN_SUCCESS_COUNT, "INTEGER DEFAULT 0");
        }

        // v16: word_review 新增上次留存率（复习前一刻的保留率百分比，-1 表示未保存过）
        if(oldVersion < 16) {
            addColumnIfNotExists(db, DBContract.WordReview.TABLE_NAME,
                    DBContract.WordReview.COLUMN_LAST_RETENTION, "INTEGER DEFAULT -1");
        }

        // v17: 历史表新增 preview_group_id 列，卡片关联预览项组（默认组）
        if(oldVersion < 17) {
            addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                    DBContract.History.COLUMN_PREVIEW_GROUP_ID,
                    "TEXT DEFAULT '" + com.mmjang.ankihelper.data.history.HistoryPreviewGroup.DEFAULT_GROUP_ID + "'");
        }

        // v18: 新增「视频词典」词条表 + 字幕整理标记表
        if(oldVersion < 18) {
            db.execSQL(SQL_CREATE_SUBTITLE_WORD_INDEX);
            db.execSQL(SQL_CREATE_INDEX_SUBTITLE_WORD);
            db.execSQL(SQL_CREATE_SUBTITLE_INDEX_MARK);
        }

        // v19: 历史表新增 language 列，卡片可显式指定语言（空表示未指定，按组/文本推导）
        if(oldVersion < 19) {
            addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                    DBContract.History.COLUMN_LANGUAGE, "TEXT DEFAULT ''");
        }

        // v20: 历史表新增 note_id，记录已保存到 AnkiDroid 的 note id（0=未保存）
        if(oldVersion < 20) {
            addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                    DBContract.History.COLUMN_NOTE_ID, "INTEGER DEFAULT 0");
        }
    }

    /**
     * 数据库版本高于当前代码版本时（例如设备上还留有旧版本构建的数据库），
     * 默认的 onDowngrade 会直接抛 SQLiteException 导致应用崩溃。
     * 这里改为复用 onUpgrade：其中所有迁移都用「建表/加列前先检查」的幂等语句，
     * 对高版本数据库执行不会造成破坏，因此可以安全放行。
     */
    @Override
    public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        onUpgrade(db, oldVersion, newVersion);
    }

    /**
     * 方法：检查表中某列是否存在
     * @param tableName 表名
     * @param columnName 列名
     * @return
     */
    private static boolean checkColumnExists(SQLiteDatabase db, String tableName, String columnName) {
        boolean result = false;
        Cursor cursor = null;
        try {
            cursor = db.rawQuery("PRAGMA table_info(" + tableName + ")", null);
            while (cursor.moveToNext()) {
                if (columnName.equals(cursor.getString(1))) {
                    result = true;
                    break;
                }
            }
        } catch (Exception e) {
            Trace.e("ExternalDatabaseHelper", "checkColumnExists..." + e.getMessage());
        } finally {
            if (cursor != null && !cursor.isClosed()) {
                cursor.close();
            }
        }
        return result;
    }

    //判断表是否有某个字段，没有则添加
    private static void addColumnIfNotExists(SQLiteDatabase db, String table, String column, String type) {
        if (!checkColumnExists(db, table, column)) {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    /**
     * 确保 history 表存在代码所需的列（ai_definition、url、ai_actions、language）。
     * 因 history 表也可能由 litepal 的 History 模型创建（不含这些列），
     * 打开数据库时需防御性补齐，避免查询报「no such column」。
     */
    public static void ensureHistoryColumns(SQLiteDatabase db) {
        addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                DBContract.History.COLUMN_AI_DEFINITION, "TEXT");
        addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                DBContract.History.COLUMN_URL, "TEXT");
        addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                DBContract.History.COLUMN_AI_ACTIONS, "TEXT");
        addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                DBContract.History.COLUMN_LANGUAGE, "TEXT DEFAULT ''");
        addColumnIfNotExists(db, DBContract.History.TABLE_NAME,
                DBContract.History.COLUMN_NOTE_ID, "INTEGER DEFAULT 0");
    }
}
