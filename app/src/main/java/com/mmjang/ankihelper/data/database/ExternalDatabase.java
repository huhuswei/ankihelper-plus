package com.mmjang.ankihelper.data.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.book.Book;
import com.mmjang.ankihelper.data.dict.customdict.CustomDictionaryInformation;
import com.mmjang.ankihelper.data.dict.mdict.MdictInformation;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.data.history.HistoryType;
import com.mmjang.ankihelper.data.plan.OutputPlanPOJO;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class ExternalDatabase {
    private static final String TAG = "ExternalDatabase";
    private static final String TB_DICT = "dict";
    private static final String TB_ENTRY = "entry";
    private static final String CL_ID = "id";
    private static final String CL_ORDER = "ord";
    private static final String CL_NAME = "name";
    private static final String CL_LANG = "lang";
    private static final String CL_ELEMENTS = "elements";
    private static final String CL_TMPL = "tmpl";
    private static final String CL_DESCRIPTION = "description";
    private static final String CL_DICT_ID = "dict_id";
    private static final String CL_HEADWORD = "headword";
    private static final String CL_ENTRY_TEXTS = "entry_texts";

    private static final String TB_MDICT = "mdict";
    private static final String MDL_ID = "id";
    private static final String MDL_NAME = "name";
    private static final String MDL_CSS = "css";
    private static final String MDL_JS = "js";
    private static final String MDL_DESCRIPTION = "description";
    private static final String MDL_LANG = "lang";
    private static final String MDL_TMPL = "tmpl";
    private static final String MDL_REGEX = "definition_regex";
    private static final String MDL_ELEMENTS = "elements";
    private static final String MDL_ORDER = "ord";

    private static final String SPLITTER = "\t"; //original file is splitted by \t, so it's safe.
    private static final String SQL_CREATE_INDEX = "CREATE INDEX IF NOT EXISTS headword_index ON entry (headword)";
    private static final String SQL_DROP_INDEX = "DROP INDEX IF EXISTS headword_index";
    Context mContext;
    SQLiteDatabase mDatabase;
    private static ExternalDatabase instance;
    private ExternalDatabase(Context context){
        mContext = context;
        ExternalDatabaseHelper dbHelper = new ExternalDatabaseHelper(mContext);
        mDatabase = dbHelper.getWritableDatabase();
        // 防御性补齐 history 表代码所需列（history 表可能由 litepal 的 History 模型先行创建）
        ExternalDatabaseHelper.ensureHistoryColumns(mDatabase);
    }

    public static ExternalDatabase getInstance() {
        if(instance == null){
            instance = new ExternalDatabase(MyApplication.getContext());
        }
        return instance;
    }

    /** 供备份使用：拿到当前打开的数据库。 */
    public SQLiteDatabase getDatabase() {
        return mDatabase;
    }

    /** 供恢复使用：关闭当前连接并置空单例，下次 getInstance 会重新打开（还原后的）数据库。 */
    public static void closeForRestore() {
        if (instance != null) {
            if (instance.mDatabase != null && instance.mDatabase.isOpen()) {
                instance.mDatabase.close();
            }
            instance = null;
        }
    }

    public void clearDB(){
        mDatabase.delete(TB_DICT, null, null);
        mDatabase.delete(TB_ENTRY, null, null);
    }

    public void deleteCustomDictById(int id){
        mDatabase.delete(TB_DICT,
                "" + CL_ID + "=\"" + id +"\"",
                null
        );
        mDatabase.delete(TB_ENTRY,
                "" + CL_DICT_ID + "=\"" + id +"\"",
                null
        );
    }

    public void updateOrderCustomDict(int id, int newPos) {
        ContentValues cv = new ContentValues();
        cv.put(CL_ORDER, newPos);
        mDatabase.update(TB_DICT, cv, CL_ID + "=" + id, null);
    }

    public static String getHeadwordColumnName(){
        return CL_HEADWORD;
    }

    public void addDictionaryInformation(int id, String name, String lang, String[] elements, String description, String tmpl, int order){
        SQLiteDatabase db = mDatabase;
        ContentValues values = new ContentValues();
        values.put(CL_ID, id);
        values.put(CL_NAME, name);
        values.put(CL_LANG, lang);
        values.put(CL_ELEMENTS, joinFields(elements));
        values.put(CL_DESCRIPTION, description);
        values.put(CL_TMPL, tmpl);
        values.put(CL_ORDER, order);
        db.insert(TB_DICT, null, values);
    }

    public void addEntries(int dictId, List<String[]> entries){ //assume first column is headword
        SQLiteDatabase db = mDatabase;
        db.beginTransaction();
        for(String[] entry : entries){
            if(entry.length < 2){
                continue;
            }
            ContentValues values = new ContentValues();
            values.put(CL_DICT_ID, dictId);
            values.put(CL_HEADWORD, entry[0].toLowerCase());   //must have at least 2 columns, enforced in manager
            String[] elements = entry;//Arrays.copyOfRange(entry, 1, entry.length - 1);
            values.put(CL_ENTRY_TEXTS, joinFields(elements));
            db.insert(TB_ENTRY, null, values);
        }
        db.setTransactionSuccessful();
        db.endTransaction();
    }

    public Cursor getWordLookupCursor(int dictId, String word){
        Cursor cursor = mDatabase.query(
                TB_ENTRY,
                new String[] {CL_HEADWORD, CL_ENTRY_TEXTS},
                CL_DICT_ID + "= ? AND " + CL_HEADWORD + "= ? COLLATE NOCASE",
                new String[]{String.valueOf(dictId), word},
                null,null,null, "50");
        return cursor;
    }

    public Cursor getFilterCursor(int dictId, String query){
        Cursor cursor = mDatabase.query(
                TB_ENTRY,
                new String[]{"rowid _id", CL_HEADWORD},
                CL_DICT_ID + "=? AND " + CL_HEADWORD + " LIKE ?",
                new String[]{String.valueOf(dictId), query + "%"},
                CL_HEADWORD,
                null,
                null
        );
        return cursor;
    }

    public List<Integer> getDictIdList(){
        Cursor cursor = mDatabase.query(
                TB_DICT,
                new String[] {CL_ID},
                "",
                null,
                null,
                null,
                null
        );
        List<Integer> re = new ArrayList<Integer>();
        while(cursor.moveToNext()){
            re.add(cursor.getInt(0));
        }
        return re;
    }

    @Nullable  //if null, not found
    public CustomDictionaryInformation getDictInfo(int dictId){
        Cursor cursor = mDatabase.query(
                TB_DICT,
                new String[] {CL_ID, CL_NAME, CL_DESCRIPTION, CL_LANG, CL_TMPL, CL_ELEMENTS, CL_ORDER},
                CL_ID + "=" + dictId,
                null,
                null,
                null,
                null
        );
        CustomDictionaryInformation customDictionaryInformation = null;
        while(cursor.moveToNext()){
            customDictionaryInformation = new CustomDictionaryInformation(
                    cursor.getInt(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getString(3),
                    cursor.getString(4),
                    fromFieldsString(cursor.getString(5)),
                    cursor.getInt(6)
            );
        }
        return customDictionaryInformation;
    }

    public void dropHwdIndex(){
        mDatabase.execSQL(SQL_DROP_INDEX);
    }

    public void createHwdIndex(){
        mDatabase.execSQL(SQL_CREATE_INDEX);
    }

    public List<String[]> queryHeadword(int dictId, String q){
        //dont use collate nocase
        List<String[]> result = new ArrayList<>();
        if(q.isEmpty()){
            return result;
        }
        q = q.toLowerCase();
        Cursor cursor = mDatabase.query(
                TB_ENTRY,
                new String[] {CL_ENTRY_TEXTS},
                CL_DICT_ID + "=? AND " + CL_HEADWORD + "=?",
                new String[]{String.valueOf(dictId), q}
                ,null,null,null);
//        Cursor cursor1 = mDatabase.rawQuery(
//                "select entry_texts from entry where rowid in (select rowid from entry where headword=?) and dict_id=?", new String[]{
//                        q,
//                        Integer.toString(dictId)
//                }
//        );
        while(cursor.moveToNext()){
            result.add(fromFieldsString(cursor.getString(0)));
        }
        return result;
    }

    /**
     * 若已存在「单词 + 例句」完全相同的查词记录，则只更新其查询时间并返回 true；
     * 否则返回 false，由调用方插入新记录。
     */
    public boolean touchHistoryIfExists(HistoryPOJO history){
        Cursor cursor = mDatabase.query(
                DBContract.History.TABLE_NAME,
                new String[]{DBContract.History.COLUMN_TIME_STAMP},
                DBContract.History.COLUMN_TYPE + " = ? AND " +
                        DBContract.History.COLUMN_WORD + " = ? AND " +
                        DBContract.History.COLUMN_SENTENCE + " = ?",
                new String[]{String.valueOf(HistoryType.WORD_LOOK_UP),
                        history.getWord() == null ? "" : history.getWord(),
                        history.getSentence() == null ? "" : history.getSentence()},
                null, null, null, "1"
        );
        long existing = -1;
        if (cursor.moveToFirst()) {
            existing = cursor.getLong(0);
        }
        cursor.close();
        if (existing < 0) {
            return false;
        }
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_TIME_STAMP, history.getTimeStamp());
        // 笔记/链接有内容才更新，避免重复查词时把已有的笔记/链接清空
        if (history.getNote() != null && !history.getNote().isEmpty()) {
            values.put(DBContract.History.COLUMN_NOTE, history.getNote());
        }
        if (history.getUrl() != null && !history.getUrl().isEmpty()) {
            values.put(DBContract.History.COLUMN_URL, history.getUrl());
        }
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(existing)}) > 0;
    }

    public boolean insertHistory(HistoryPOJO history){
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_TIME_STAMP, history.getTimeStamp());
        values.put(DBContract.History.COLUMN_DEFINITION, history.getDefinition());
        values.put(DBContract.History.COLUMN_AI_DEFINITION, history.getAiDefinition());
        values.put(DBContract.History.COLUMN_DICTIONARY, history.getDictionary());
        values.put(DBContract.History.COLUMN_NOTE, history.getNote());
        values.put(DBContract.History.COLUMN_URL, history.getUrl());
        values.put(DBContract.History.COLUMN_TAG, history.getTag());
        values.put(DBContract.History.COLUMN_SENTENCE, history.getSentence());
        values.put(DBContract.History.COLUMN_TYPE, history.getType());
        values.put(DBContract.History.COLUMN_WORD, history.getWord());
        values.put(DBContract.History.COLUMN_AI_ACTIONS, history.getAiActionsJson());
        values.put(DBContract.History.COLUMN_PREVIEW_GROUP_ID, history.getPreviewGroupId());
        values.put(DBContract.History.COLUMN_LANGUAGE, history.getLanguage());
        values.put(DBContract.History.COLUMN_NOTE_ID, history.getNoteId());
        long result = mDatabase.insert(DBContract.History.TABLE_NAME, null, values);
        return result >= 0;
    }

    public void insertManyHistory(List<HistoryPOJO> historyPOJOS){
        mDatabase.beginTransaction();
        for(HistoryPOJO history : historyPOJOS){
            insertHistory(history);
        }
        mDatabase.setTransactionSuccessful();
        mDatabase.endTransaction();
    }

    public List<HistoryPOJO> getHistoryAfter(long timeStamp){
        Cursor cursor = mDatabase.rawQuery(
                String.format("select %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s from %s where %s > %s",
                        DBContract.History.COLUMN_TIME_STAMP,
                        DBContract.History.COLUMN_DEFINITION,
                        DBContract.History.COLUMN_AI_DEFINITION,
                        DBContract.History.COLUMN_DICTIONARY,
                        DBContract.History.COLUMN_NOTE,
                        DBContract.History.COLUMN_URL,
                        DBContract.History.COLUMN_TAG,
                        DBContract.History.COLUMN_SENTENCE,
                        DBContract.History.COLUMN_TYPE,
                        DBContract.History.COLUMN_WORD,
                        DBContract.History.COLUMN_NOTE_ID,
                        DBContract.History.TABLE_NAME,
                        DBContract.History.COLUMN_TIME_STAMP,
                        timeStamp
                        ),
                null
        );
        List<HistoryPOJO> result = new ArrayList<>();
        while (cursor.moveToNext()){
            HistoryPOJO historyPOJO = new HistoryPOJO();
            historyPOJO.setTimeStamp(cursor.getLong(0));
            historyPOJO.setDefinition(cursor.getString(1));
            historyPOJO.setAiDefinition(cursor.getString(2));
            historyPOJO.setDictionary(cursor.getString(3));
            historyPOJO.setNote(cursor.getString(4));
            historyPOJO.setUrl(cursor.getString(5));
            historyPOJO.setTag(cursor.getString(6));
            historyPOJO.setSentence(cursor.getString(7));
            historyPOJO.setType(cursor.getInt(8));
            historyPOJO.setWord(cursor.getString(9));
            historyPOJO.setNoteId(cursor.getLong(10));
            result.add(historyPOJO);
        }
        return result;
    }

    /**
     * 保存该条历史的 AI 句中释义（只写 ai_definition，不覆盖词典释义 definition）。
     */
    public boolean updateHistoryAiDefinition(long timestamp, String aiDefinition){
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_AI_DEFINITION, aiDefinition);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    /** 更新某条卡片显式指定的语言（ISO2）；传空串表示清除指定，回到按组/文本推导。 */
    public boolean updateHistoryLanguage(long timestamp, String language){
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_LANGUAGE, language == null ? "" : language);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    /** 记录/清除某条历史记录最近一次保存到 AnkiDroid 的 note id。 */
    public boolean updateHistoryNoteId(long timestamp, long noteId){
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_NOTE_ID, Math.max(0L, noteId));
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    /** 更新某条卡片所属的预览项组。 */
    public boolean updateHistoryPreviewGroup(long timestamp, String groupId){
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_PREVIEW_GROUP_ID,
                groupId == null || groupId.isEmpty()
                        ? com.mmjang.ankihelper.data.history.HistoryPreviewGroup.DEFAULT_GROUP_ID
                        : groupId);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    /** 把引用指定组的全部卡片改为引用另一组（删除组时回退到默认组）。 */
    public boolean updateHistoryPreviewGroupByOldGroup(String oldGroupId, String newGroupId){
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_PREVIEW_GROUP_ID,
                newGroupId == null || newGroupId.isEmpty()
                        ? com.mmjang.ankihelper.data.history.HistoryPreviewGroup.DEFAULT_GROUP_ID
                        : newGroupId);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_PREVIEW_GROUP_ID + " = ?",
                new String[]{oldGroupId == null ? "" : oldGroupId}) > 0;
    }

    // ==================== 单词复习状态（遗忘曲线） ====================

    /**
     * 返回全部单词复习状态：word -> {stage, lastReview, useAi, reviewCount, successCount, lastRetention}。
     */
    public Map<String, long[]> getAllWordReviews(){
        Map<String, long[]> result = new HashMap<>();
        Cursor cursor = mDatabase.query(
                DBContract.WordReview.TABLE_NAME,
                new String[]{DBContract.WordReview.COLUMN_WORD,
                        DBContract.WordReview.COLUMN_STAGE,
                        DBContract.WordReview.COLUMN_LAST_REVIEW,
                        DBContract.WordReview.COLUMN_USE_AI,
                        DBContract.WordReview.COLUMN_REVIEW_COUNT,
                        DBContract.WordReview.COLUMN_SUCCESS_COUNT,
                        DBContract.WordReview.COLUMN_LAST_RETENTION},
                null, null, null, null, null
        );
        while (cursor.moveToNext()){
            result.put(cursor.getString(0),
                    new long[]{cursor.getLong(1), cursor.getLong(2), cursor.getLong(3),
                            cursor.getLong(4), cursor.getLong(5), cursor.getLong(6)});
        }
        cursor.close();
        return result;
    }

    /** 返回该单词累计复习次数。 */
    public int getWordReviewCount(String word){
        if (word == null) {
            return 0;
        }
        Cursor cursor = mDatabase.query(
                DBContract.WordReview.TABLE_NAME,
                new String[]{DBContract.WordReview.COLUMN_REVIEW_COUNT},
                DBContract.WordReview.COLUMN_WORD + " = ?",
                new String[]{word},
                null, null, null
        );
        int count = 0;
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0);
        }
        cursor.close();
        return count;
    }

    /** 返回该单词累计答对次数。 */
    public int getWordReviewSuccessCount(String word){
        if (word == null) {
            return 0;
        }
        Cursor cursor = mDatabase.query(
                DBContract.WordReview.TABLE_NAME,
                new String[]{DBContract.WordReview.COLUMN_SUCCESS_COUNT},
                DBContract.WordReview.COLUMN_WORD + " = ?",
                new String[]{word},
                null, null, null
        );
        int count = 0;
        if (cursor.moveToFirst()) {
            count = cursor.getInt(0);
        }
        cursor.close();
        return count;
    }

    public int getWordReviewStage(String word){
        if (word == null) {
            return 0;
        }
        Cursor cursor = mDatabase.query(
                DBContract.WordReview.TABLE_NAME,
                new String[]{DBContract.WordReview.COLUMN_STAGE},
                DBContract.WordReview.COLUMN_WORD + " = ?",
                new String[]{word},
                null, null, null
        );
        int stage = 0;
        if (cursor.moveToFirst()) {
            stage = cursor.getInt(0);
        }
        cursor.close();
        return stage;
    }

    /** 返回该单词上次复习时间（毫秒时间戳），无记录返回 0。 */
    public long getWordReviewLastReview(String word){
        if (word == null) {
            return 0;
        }
        Cursor cursor = mDatabase.query(
                DBContract.WordReview.TABLE_NAME,
                new String[]{DBContract.WordReview.COLUMN_LAST_REVIEW},
                DBContract.WordReview.COLUMN_WORD + " = ?",
                new String[]{word},
                null, null, null
        );
        long last = 0;
        if (cursor.moveToFirst()) {
            last = cursor.getLong(0);
        }
        cursor.close();
        return last;
    }

    /**
     * 返回该单词当前使用的释义类型：1=AI 句中释义，0=词典释义。无记录时默认 1。
     */
    public int getWordReviewUseAi(String word){
        if (word == null) {
            return 1;
        }
        Cursor cursor = mDatabase.query(
                DBContract.WordReview.TABLE_NAME,
                new String[]{DBContract.WordReview.COLUMN_USE_AI},
                DBContract.WordReview.COLUMN_WORD + " = ?",
                new String[]{word},
                null, null, null
        );
        int useAi = 1;
        if (cursor.moveToFirst()) {
            useAi = cursor.getInt(0);
        }
        cursor.close();
        return useAi;
    }

    /**
     * 设置该单词当前使用的释义类型：1=AI 句中释义，0=词典释义。
     */
    public void setWordReviewUseAi(String word, int useAi){
        if (word == null || word.isEmpty()) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put(DBContract.WordReview.COLUMN_USE_AI, useAi);
        int updated = mDatabase.update(DBContract.WordReview.TABLE_NAME, values,
                DBContract.WordReview.COLUMN_WORD + " = ?",
                new String[]{word});
        if (updated == 0) {
            // 该词还没有复习记录，先插入一条，保留默认 stage/lastReview
            values.put(DBContract.WordReview.COLUMN_WORD, word);
            values.put(DBContract.WordReview.COLUMN_STAGE, 0);
            values.put(DBContract.WordReview.COLUMN_LAST_REVIEW, 0);
            mDatabase.insertWithOnConflict(DBContract.WordReview.TABLE_NAME, null, values,
                    SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    /**
     * 插入或更新某个单词的复习状态（保留 useai 选择）。
     *
     * @param lastRetention 本次复习前一刻的记忆保留率百分比 0-100（供历史列表参考线显示）。
     */
    public void upsertWordReview(String word, int stage, long lastReview,
                                 int reviewCount, int successCount, int lastRetention){
        if (word == null || word.isEmpty()) {
            return;
        }
        int useAi = getWordReviewUseAi(word);
        ContentValues values = new ContentValues();
        values.put(DBContract.WordReview.COLUMN_WORD, word);
        values.put(DBContract.WordReview.COLUMN_STAGE, stage);
        values.put(DBContract.WordReview.COLUMN_LAST_REVIEW, lastReview);
        values.put(DBContract.WordReview.COLUMN_USE_AI, useAi);
        values.put(DBContract.WordReview.COLUMN_REVIEW_COUNT, reviewCount);
        values.put(DBContract.WordReview.COLUMN_SUCCESS_COUNT, successCount);
        values.put(DBContract.WordReview.COLUMN_LAST_RETENTION, lastRetention);
        mDatabase.insertWithOnConflict(DBContract.WordReview.TABLE_NAME, null, values,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    /**
     * 全部历史记录，按时间倒序
     */
    public List<HistoryPOJO> getAllHistory(){
        Cursor cursor = mDatabase.query(
                DBContract.History.TABLE_NAME,
                null,
                null, null, null, null,
                DBContract.History.COLUMN_TIME_STAMP + " desc"
        );
        return buildHistoryList(cursor);
    }

    /**
     * 仅查词（type = WORD_LOOK_UP）的历史记录，按时间倒序。用于历史列表与单词测试。
     */
    public List<HistoryPOJO> getWordLookupHistory(){
        Cursor cursor = mDatabase.query(
                DBContract.History.TABLE_NAME,
                null,
                DBContract.History.COLUMN_TYPE + " = ? AND " + DBContract.History.COLUMN_WORD + " != ''",
                new String[]{String.valueOf(HistoryType.WORD_LOOK_UP)},
                null, null,
                DBContract.History.COLUMN_TIME_STAMP + " desc"
        );
        return buildHistoryList(cursor);
    }

    public boolean deleteHistoryByTimestamp(long timestamp){
        return mDatabase.delete(DBContract.History.TABLE_NAME,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    public int clearHistory(){
        return mDatabase.delete(DBContract.History.TABLE_NAME, null, null);
    }

    /**
     * 把某个单词最新一条查词记录的词典释义回填上去。
     * 仅当 definition 为空时才写入，避免覆盖用户点击卡片后保存的释义。
     */
    public boolean updateHistoryDefinition(String word, String definition, String dictionary){
        long latest = -1;
        String existingDefinition = "";
        Cursor cursor = mDatabase.rawQuery(
                "select " + DBContract.History.COLUMN_TIME_STAMP + ", " + DBContract.History.COLUMN_DEFINITION +
                        " from " + DBContract.History.TABLE_NAME +
                        " where " + DBContract.History.COLUMN_WORD + " = ?" +
                        " order by " + DBContract.History.COLUMN_TIME_STAMP + " desc limit 1",
                new String[]{word}
        );
        if(cursor.moveToFirst()){
            latest = cursor.getLong(0);
            existingDefinition = cursor.getString(1);
        }
        cursor.close();
        if(latest < 0){
            return false;
        }
        ContentValues values = new ContentValues();
        if (existingDefinition == null || existingDefinition.isEmpty()) {
            values.put(DBContract.History.COLUMN_DEFINITION, definition);
        }
        values.put(DBContract.History.COLUMN_DICTIONARY, dictionary);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(latest)}) > 0;
    }

    /**
     * 保存某条历史记录的例句翻译。
     */
    public boolean updateHistoryTranslation(long timestamp, String translation){
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_TRANSLATION, translation);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    /**
     * 更新一条历史记录的可编辑字段（编辑功能用）。空字符串即清空对应字段。
     */
    public boolean updateHistoryEditable(long timestamp, String definition, String aiDefinition,
                                         String translation, String note, String url, String tag,
                                         String aiActionsJson) {
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_DEFINITION, definition == null ? "" : definition);
        values.put(DBContract.History.COLUMN_AI_DEFINITION, aiDefinition == null ? "" : aiDefinition);
        values.put(DBContract.History.COLUMN_TRANSLATION, translation == null ? "" : translation);
        values.put(DBContract.History.COLUMN_NOTE, note == null ? "" : note);
        values.put(DBContract.History.COLUMN_URL, url == null ? "" : url);
        values.put(DBContract.History.COLUMN_TAG, tag == null ? "" : tag);
        values.put(DBContract.History.COLUMN_AI_ACTIONS, aiActionsJson == null ? "" : aiActionsJson);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    /**
     * 按例句取共享翻译；没有返回 null。
     */
    public String getSentenceTranslation(String sentence) {
        if (sentence == null) {
            return null;
        }
        Cursor cursor = mDatabase.query(
                DBContract.SentenceTranslation.TABLE_NAME,
                new String[]{DBContract.SentenceTranslation.COLUMN_TRANSLATION},
                DBContract.SentenceTranslation.COLUMN_SENTENCE + " = ?",
                new String[]{sentence},
                null, null, null
        );
        String translation = null;
        if (cursor.moveToFirst()) {
            translation = cursor.getString(0);
        }
        cursor.close();
        return translation;
    }

    /**
     * 按按钮+共享键取共享的 AI 内容；没有返回 null。
     */
    public String getAiSharedContent(String buttonId, String shareKey) {
        if (buttonId == null || shareKey == null || shareKey.isEmpty()) {
            return null;
        }
        Cursor cursor = mDatabase.query(
                DBContract.AiShare.TABLE_NAME,
                new String[]{DBContract.AiShare.COLUMN_CONTENT},
                DBContract.AiShare.COLUMN_BUTTON_ID + " = ? AND " + DBContract.AiShare.COLUMN_SHARE_KEY + " = ?",
                new String[]{buttonId, shareKey},
                null, null, null
        );
        String content = null;
        if (cursor.moveToFirst()) {
            content = cursor.getString(0);
        }
        cursor.close();
        return content;
    }

    /**
     * 保存共享的 AI 内容（按钮 + 单词/例句 去重）。
     */
    public boolean saveAiSharedContent(String buttonId, String shareKey, String content) {
        if (buttonId == null || shareKey == null || shareKey.isEmpty()) {
            return false;
        }
        ContentValues values = new ContentValues();
        values.put(DBContract.AiShare.COLUMN_BUTTON_ID, buttonId);
        values.put(DBContract.AiShare.COLUMN_SHARE_KEY, shareKey);
        values.put(DBContract.AiShare.COLUMN_CONTENT, content == null ? "" : content);
        return mDatabase.insertWithOnConflict(DBContract.AiShare.TABLE_NAME, null, values,
                SQLiteDatabase.CONFLICT_REPLACE) >= 0;
    }

    /**
     * 删除共享的 AI 内容（按钮 + 单词/例句）。用于共享内容的删除操作。
     */
    public boolean deleteAiSharedContent(String buttonId, String shareKey) {
        if (buttonId == null || shareKey == null || shareKey.isEmpty()) {
            return false;
        }
        return mDatabase.delete(DBContract.AiShare.TABLE_NAME,
                DBContract.AiShare.COLUMN_BUTTON_ID + " = ? AND " + DBContract.AiShare.COLUMN_SHARE_KEY + " = ?",
                new String[]{buttonId, shareKey}) > 0;
    }

    /**
     * 保存例句翻译到共享缓存，同一例句的其它卡片直接复用。
     */
    public boolean saveSentenceTranslation(String sentence, String translation) {
        if (sentence == null || translation == null) {
            return false;
        }
        ContentValues values = new ContentValues();
        values.put(DBContract.SentenceTranslation.COLUMN_SENTENCE, sentence);
        values.put(DBContract.SentenceTranslation.COLUMN_TRANSLATION, translation);
        return mDatabase.insertWithOnConflict(DBContract.SentenceTranslation.TABLE_NAME, null, values,
                SQLiteDatabase.CONFLICT_REPLACE) >= 0;
    }

    /**
     * 把某个单词最新一条查词记录的例句翻译回填上去（弹窗翻译完成后调用）。
     */
    public boolean updateHistoryTranslationForWord(String word, String translation){
        long latest = -1;
        Cursor cursor = mDatabase.rawQuery(
                "select max(" + DBContract.History.COLUMN_TIME_STAMP + ") from " + DBContract.History.TABLE_NAME +
                        " where " + DBContract.History.COLUMN_WORD + " = ?",
                new String[]{word}
        );
        if(cursor.moveToFirst()){
            latest = cursor.getLong(0);
        }
        cursor.close();
        if(latest < 0){
            return false;
        }
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_TRANSLATION, translation);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(latest)}) > 0;
    }

    /**
     * 强制把某个单词最新一条查词记录的词典释义更新为指定内容（用户点击卡片时使用）。
     */
    public boolean updateHistoryDefinitionForce(String word, String definition, String dictionary){
        long latest = -1;
        Cursor cursor = mDatabase.rawQuery(
                "select max(" + DBContract.History.COLUMN_TIME_STAMP + ") from " + DBContract.History.TABLE_NAME +
                        " where " + DBContract.History.COLUMN_WORD + " = ?",
                new String[]{word}
        );
        if(cursor.moveToFirst()){
            latest = cursor.getLong(0);
        }
        cursor.close();
        if(latest < 0){
            return false;
        }
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_DEFINITION, definition);
        values.put(DBContract.History.COLUMN_DICTIONARY, dictionary);
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(latest)}) > 0;
    }

    private List<HistoryPOJO> buildHistoryList(Cursor cursor){
        List<HistoryPOJO> result = new ArrayList<>();
        while(cursor.moveToNext()){
            HistoryPOJO historyPOJO = new HistoryPOJO();
            historyPOJO.setTimeStamp(cursor.getLong(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_TIME_STAMP)));
            historyPOJO.setType(cursor.getInt(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_TYPE)));
            historyPOJO.setWord(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_WORD)));
            historyPOJO.setSentence(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_SENTENCE)));
            historyPOJO.setDictionary(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_DICTIONARY)));
            historyPOJO.setDefinition(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_DEFINITION)));
            historyPOJO.setAiDefinition(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_AI_DEFINITION)));
            historyPOJO.setTranslation(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_TRANSLATION)));
            historyPOJO.setNote(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_NOTE)));
            historyPOJO.setUrl(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_URL)));
            historyPOJO.setTag(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_TAG)));
            historyPOJO.setAiActionsJson(cursor.getString(cursor.getColumnIndexOrThrow(DBContract.History.COLUMN_AI_ACTIONS)));
            int pgIdx = cursor.getColumnIndex(DBContract.History.COLUMN_PREVIEW_GROUP_ID);
            if (pgIdx >= 0) {
                historyPOJO.setPreviewGroupId(cursor.getString(pgIdx));
            }
            int langIdx = cursor.getColumnIndex(DBContract.History.COLUMN_LANGUAGE);
            if (langIdx >= 0) {
                historyPOJO.setLanguage(cursor.getString(langIdx));
            }
            int noteIdIdx = cursor.getColumnIndex(DBContract.History.COLUMN_NOTE_ID);
            if (noteIdIdx >= 0) {
                historyPOJO.setNoteId(cursor.getLong(noteIdIdx));
            }
            result.add(historyPOJO);
        }
        cursor.close();
        return result;
    }

    /**
     * 保存某条历史记录里某个 AI 按钮的生成结果（存成 JSON Map：按钮id -> 内容）。
     */
    public boolean updateHistoryAiAction(long timestamp, String buttonId, String content) {
        if (buttonId == null || buttonId.isEmpty()) {
            return false;
        }
        Map<String, String> map = getHistoryAiActions(timestamp);
        map.put(buttonId, content == null ? "" : content);
        return updateHistoryAiActions(timestamp, map);
    }

    /**
     * 整表写某条历史记录的 AI 按钮生成结果（JSON Map：按钮id -> 内容）。
     * 可用于移除某个按钮或批量更新。
     */
    public boolean updateHistoryAiActions(long timestamp, Map<String, String> map) {
        ContentValues values = new ContentValues();
        values.put(DBContract.History.COLUMN_AI_ACTIONS, new Gson().toJson(map));
        return mDatabase.update(DBContract.History.TABLE_NAME, values,
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)}) > 0;
    }

    /**
     * 读取某条历史记录的 AI 按钮生成结果（JSON Map：按钮id -> 内容）。
     */
    public Map<String, String> getHistoryAiActions(long timestamp) {
        Cursor cursor = mDatabase.query(
                DBContract.History.TABLE_NAME,
                new String[]{DBContract.History.COLUMN_AI_ACTIONS},
                DBContract.History.COLUMN_TIME_STAMP + " = ?",
                new String[]{String.valueOf(timestamp)},
                null, null, null
        );
        String json = "";
        if (cursor.moveToFirst()) {
            json = cursor.getString(0);
        }
        cursor.close();
        if (json == null || json.isEmpty()) {
            return new HashMap<>();
        }
        try {
            Map<String, String> map = new Gson().fromJson(json,
                    new TypeToken<Map<String, String>>(){}.getType());
            return map != null ? map : new HashMap<String, String>();
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    public List<OutputPlanPOJO> getAllPlan(){
        Cursor cursor = mDatabase.rawQuery(
                String.format("select %s, %s, %s, %s, %s from %s",
                        DBContract.Plan.COLUMN_PLAN_NAME,
                        DBContract.Plan.COLUMN_DICTIONARY_KEY,
                        DBContract.Plan.COLUMN_OUTPUT_DECK_ID,
                        DBContract.Plan.COLUMN_OUTPUT_MODEL_ID,
                        DBContract.Plan.COLUMN_FIELDS_MAP,
                        DBContract.Plan.TABLE_NAME
                        ),
                null
        );
        List<OutputPlanPOJO> result = new ArrayList<>();
        while(cursor.moveToNext()){
            OutputPlanPOJO outputPlanPOJO = new OutputPlanPOJO();
            outputPlanPOJO.setPlanName(cursor.getString(0));
            outputPlanPOJO.setDictionaryKey(cursor.getString(1));
            outputPlanPOJO.setOutputDeckId(cursor.getLong(2));
            outputPlanPOJO.setOutputModelId(cursor.getLong(3));
            outputPlanPOJO.setFieldsMapString(cursor.getString(4));
            result.add(outputPlanPOJO);
        }
        return result;
    }

    public OutputPlanPOJO getPlanByName(String planName){
        Cursor cursor = mDatabase.rawQuery(
                String.format("select %s, %s, %s, %s, %s from %s where %s=\"%s\"",
                        DBContract.Plan.COLUMN_PLAN_NAME,
                        DBContract.Plan.COLUMN_DICTIONARY_KEY,
                        DBContract.Plan.COLUMN_OUTPUT_DECK_ID,
                        DBContract.Plan.COLUMN_OUTPUT_MODEL_ID,
                        DBContract.Plan.COLUMN_FIELDS_MAP,
                        DBContract.Plan.TABLE_NAME,
                        DBContract.Plan.COLUMN_PLAN_NAME,
                        planName
                ),
                null
        );
        OutputPlanPOJO result = null;
        while(cursor.moveToNext()){
            OutputPlanPOJO outputPlanPOJO = new OutputPlanPOJO();
            outputPlanPOJO.setPlanName(cursor.getString(0));
            outputPlanPOJO.setDictionaryKey(cursor.getString(1));
            outputPlanPOJO.setOutputDeckId(cursor.getLong(2));
            outputPlanPOJO.setOutputModelId(cursor.getLong(3));
            outputPlanPOJO.setFieldsMapString(cursor.getString(4));
            result = outputPlanPOJO;
        }
        return result;
    }

    public void refreshPlanWith(List<OutputPlanPOJO> outputPlanPOJOS){
        mDatabase.beginTransaction();
        mDatabase.delete(DBContract.Plan.TABLE_NAME, null, null);
        for(OutputPlanPOJO outputPlanPOJO : outputPlanPOJOS){
            insertPlan(outputPlanPOJO);
        }
        mDatabase.setTransactionSuccessful();
        mDatabase.endTransaction();
    }

    public void deleteAllPlansDB(){
        mDatabase.beginTransaction();
        mDatabase.delete(DBContract.Plan.TABLE_NAME, null, null);
        mDatabase.setTransactionSuccessful();
        mDatabase.endTransaction();
    }

    public int deletePlanByName(String planName){
        return mDatabase.delete(DBContract.Plan.TABLE_NAME,
                "" + DBContract.Plan.COLUMN_PLAN_NAME + "=\"" + planName +"\"",
                null
                );
    }

    //the plan name don't change
    public int updatePlan(OutputPlanPOJO outputPlanPOJO){
        return updatePlan(outputPlanPOJO, outputPlanPOJO.getPlanName());
    }

    //if we want to change the plan's name
    public int updatePlan(OutputPlanPOJO outputPlanPOJO, String oldPlanName){
        ContentValues contentValues = new ContentValues();
        contentValues.put(DBContract.Plan.COLUMN_PLAN_NAME, outputPlanPOJO.getPlanName());
        contentValues.put(DBContract.Plan.COLUMN_DICTIONARY_KEY, outputPlanPOJO.getDictionaryKey());
        contentValues.put(DBContract.Plan.COLUMN_OUTPUT_DECK_ID, outputPlanPOJO.getOutputDeckId());
        contentValues.put(DBContract.Plan.COLUMN_OUTPUT_MODEL_ID, outputPlanPOJO.getOutputModelId());
        contentValues.put(DBContract.Plan.COLUMN_FIELDS_MAP, outputPlanPOJO.getFieldsMapString());
        return mDatabase.update(DBContract.Plan.TABLE_NAME, contentValues,
                "" + DBContract.Plan.COLUMN_PLAN_NAME + "=\"" + oldPlanName +"\"", null);
    }

    public long insertPlan(OutputPlanPOJO outputPlanPOJO){
        ContentValues contentValues = new ContentValues();
        contentValues.put(DBContract.Plan.COLUMN_PLAN_NAME, outputPlanPOJO.getPlanName());
        contentValues.put(DBContract.Plan.COLUMN_DICTIONARY_KEY, outputPlanPOJO.getDictionaryKey());
        contentValues.put(DBContract.Plan.COLUMN_OUTPUT_DECK_ID, outputPlanPOJO.getOutputDeckId());
        contentValues.put(DBContract.Plan.COLUMN_OUTPUT_MODEL_ID, outputPlanPOJO.getOutputModelId());
        contentValues.put(DBContract.Plan.COLUMN_FIELDS_MAP, outputPlanPOJO.getFieldsMapString());
        return mDatabase.insert(DBContract.Plan.TABLE_NAME, null, contentValues);
    }

    private static String joinFields(String[] fields){
        StringBuilder sb = new StringBuilder();
        for(String s : fields){
            sb.append(s);
            sb.append(SPLITTER);
        }
        return sb.toString().trim();
    }

    private static String[] fromFieldsString(String fieldsString){
        String[] dictFields = fieldsString.split(SPLITTER);
        return dictFields;
    }

        //book operations
    public long insertBook(Book book){
        return mDatabase.insert(DBContract.Book.TABLE_NAME, null, book.getContentValues());
    }

    public long updateBook(Book book){
        return mDatabase.update(DBContract.Book.TABLE_NAME, book.getContentValues(), "id=" + book.getId(), null);
    }

    public long deleteBook(Book book){
        return mDatabase.delete(DBContract.Book.TABLE_NAME, "id=" + book.getId(), null);
    }

    public List<Book> getLastBooks(){
        List<Book> bookList = new ArrayList<>();
        Cursor cursor = mDatabase.query(
            DBContract.Book.TABLE_NAME,
            new String[]{DBContract.Book.COLUMN_ID, DBContract.Book.COLUMN_LAST_OPEN_TIME,
                    DBContract.Book.COLUMN_BOOK_NAME, DBContract.Book.COLUMN_AUTHOR, DBContract.Book.COLUMN_BOOK_PATH, DBContract.Book.COLUMN_READ_POSITION},
            null, null, null, null, DBContract.Book.COLUMN_LAST_OPEN_TIME + " desc");
        while(cursor.moveToNext()){
            bookList.add(
                    new Book(
                            cursor.getLong(0),
                            cursor.getLong(1),
                            cursor.getString(2),
                            cursor.getString(3),
                            cursor.getString(4),
                            cursor.getString(5)
                    )
            );
        }
        return bookList;
    }

    public Book refreshBook(Book oldbook){
        List<Book> bookList = new ArrayList<>();
        Cursor cursor = mDatabase.query(
                DBContract.Book.TABLE_NAME,
                new String[]{DBContract.Book.COLUMN_ID, DBContract.Book.COLUMN_LAST_OPEN_TIME,
                        DBContract.Book.COLUMN_BOOK_NAME, DBContract.Book.COLUMN_AUTHOR, DBContract.Book.COLUMN_BOOK_PATH, DBContract.Book.COLUMN_READ_POSITION},
                "id=" + oldbook.getId(), null, null, null, null);
        if(cursor.moveToFirst()) {
            return new Book(
                    cursor.getLong(0),
                    cursor.getLong(1),
                    cursor.getString(2),
                    cursor.getString(3),
                    cursor.getString(4),
                    cursor.getString(5)
            );
        }else{
            return null;
        }
    }

    //mdict
    public void clearMdictDB(){
        mDatabase.delete(TB_MDICT, null, null);
    }

    public void deleteMdictById(int id){
        mDatabase.delete(TB_MDICT,
                "" + MDL_ID + "=\"" + id +"\"",
                null
        );
    }

    public void updateOrderMdict(int id, int newPos) {
        ContentValues cv = new ContentValues();
        cv.put(MDL_ORDER, newPos);
        mDatabase.update(TB_MDICT, cv, MDL_ID + "=" + id, null);
    }

    public void addMdictInformation(int id, String name, String lang, String[] elements, String description, String tmpl, int order){
        SQLiteDatabase db = mDatabase;
        ContentValues values = new ContentValues();
        values.put(MDL_ID, id);
        values.put(MDL_NAME, name);
        values.put(MDL_CSS, name.substring(0,name.lastIndexOf(".mdx")) + ".css");
        values.put(MDL_JS, name.substring(0,name.lastIndexOf(".mdx")) + ".js");
        values.put(MDL_LANG, lang);
        values.put(MDL_ELEMENTS, joinFields(elements));
        values.put(MDL_DESCRIPTION, description);
        values.put(MDL_TMPL, tmpl);
        values.put(MDL_ORDER, order);
        db.insert(TB_MDICT, null, values);
    }

    public void addMdictInformation(MdictInformation mdictInformation){
        SQLiteDatabase db = mDatabase;
        ContentValues values = new ContentValues();
        values.put(MDL_ID, mdictInformation.getId());
        values.put(MDL_NAME, mdictInformation.getDictName());
        values.put(MDL_CSS, mdictInformation.getDictCss());
        values.put(MDL_JS, mdictInformation.getDictJs());
        values.put(MDL_LANG, mdictInformation.getDictLang());
        values.put(MDL_ELEMENTS, joinFields(mdictInformation.getFields()));
        values.put(MDL_DESCRIPTION, mdictInformation.getDictIntro());
        values.put(MDL_REGEX, mdictInformation.getCustomFields());
        values.put(MDL_TMPL, mdictInformation.getDefTpml());
        values.put(MDL_ORDER, mdictInformation.getOrder());
        db.insert(TB_MDICT, null, values);
    }

    public int updateMdictInformation(MdictInformation mdictInformation){
        try {
            SQLiteDatabase db = mDatabase;
            ContentValues values = new ContentValues();
//        values.put(MDL_ID, mdictInformation.getId());
            values.put(MDL_NAME, mdictInformation.getDictName());
            values.put(MDL_CSS, mdictInformation.getDictCss());
            values.put(MDL_JS, mdictInformation.getDictJs());
            values.put(MDL_LANG, mdictInformation.getDictLang());
            values.put(MDL_ELEMENTS, joinFields(mdictInformation.getFields()));
            values.put(MDL_DESCRIPTION, mdictInformation.getDictIntro());
            values.put(MDL_TMPL, mdictInformation.getDefTpml());
            values.put(MDL_REGEX, mdictInformation.getCustomFields());
//        values.put(MDL_ORDER, mdictInformation.getOrder());
            return db.update(TB_MDICT, values, MDL_ID + "=" + mdictInformation.getId(), null);
        } catch(Exception e) {
            return -1;
        }
    }

    public List<Integer> getMdictIdList(){
        Cursor cursor = mDatabase.query(
                TB_MDICT,
                new String[] {MDL_ID},
                "",
                null,
                null,
                null,
                null
        );
        List<Integer> re = new ArrayList<Integer>();
        while(cursor.moveToNext()){
            re.add(cursor.getInt(0));
        }
        return re;
    }

    @Nullable  //if null, not found
    public MdictInformation getMdictInfoById(int dictId){
        Cursor cursor = mDatabase.query(
                TB_MDICT,
                new String[] {MDL_ID, MDL_NAME, MDL_CSS, MDL_JS, MDL_DESCRIPTION, MDL_LANG, MDL_TMPL, MDL_REGEX, MDL_ELEMENTS, MDL_ORDER},
                MDL_ID + "=" + dictId,
                null,
                null,
                null,
                null
        );
        MdictInformation mdictInformation = null;
        while(cursor.moveToNext()){
            mdictInformation = new MdictInformation(
                    cursor.getInt(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getString(3),
                    cursor.getString(4),
                    cursor.getInt(5),
                    cursor.getString(6),
                    cursor.getString(7),
                    fromFieldsString(cursor.getString(8)),
                    cursor.getInt(9)
            );
        }
        return mdictInformation;
    }

    @Nullable  //if null, not found
    public MdictInformation getMdictInfoByOrder(int order){
        Cursor cursor = mDatabase.query(
                TB_MDICT,
                new String[] {MDL_ID, MDL_NAME, MDL_CSS, MDL_JS, MDL_DESCRIPTION, MDL_LANG, MDL_TMPL, MDL_REGEX, MDL_ELEMENTS, MDL_ORDER},
                MDL_ORDER + "=" + order,
                null,
                null,
                null,
                null
        );
        MdictInformation mdictInformation = null;
        while(cursor.moveToNext()){
            mdictInformation = new MdictInformation(
                    cursor.getInt(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getString(3),
                    cursor.getString(4),
                    cursor.getInt(5),
                    cursor.getString(6),
                    cursor.getString(7),
                    fromFieldsString(cursor.getString(8)),
                    cursor.getInt(9)
            );
        }
        return mdictInformation;
    }

    // ==================== 视频词典（单词 → 字幕句子 → 可定位链接） ====================

    /**
     * 用一条字幕轨的最新词条替换该轨的旧词条，并写入整理标记（内容指纹）。
     * 同步执行，调用方负责切到后台线程。
     */
    public void replaceSubtitleIndex(String bvid, long cid, String trackId, String trackTitle,
                                     String trackKind, String fingerprint, int cueCount,
                                     List<SubtitleWordHit> rows) {
        if (bvid == null || trackId == null) {
            return;
        }
        final String table = DBContract.SubtitleWordIndex.TABLE_NAME;
        final String where = DBContract.SubtitleWordIndex.COLUMN_BVID + " = ? AND "
                + DBContract.SubtitleWordIndex.COLUMN_CID + " = ? AND "
                + DBContract.SubtitleWordIndex.COLUMN_TRACK_ID + " = ?";
        final String[] whereArgs = new String[]{bvid, String.valueOf(cid), trackId};
        SQLiteDatabase db = mDatabase;
        db.beginTransaction();
        try {
            db.delete(table, where, whereArgs);
            if (rows != null) {
                for (SubtitleWordHit hit : rows) {
                    ContentValues values = new ContentValues();
                    values.put(DBContract.SubtitleWordIndex.COLUMN_WORD, hit.getWord().toLowerCase());
                    values.put(DBContract.SubtitleWordIndex.COLUMN_SENTENCE, hit.getSentence());
                    values.put(DBContract.SubtitleWordIndex.COLUMN_SENTENCE_NORM, hit.getSentence().toLowerCase());
                    values.put(DBContract.SubtitleWordIndex.COLUMN_BVID, hit.getBvid());
                    values.put(DBContract.SubtitleWordIndex.COLUMN_CID, hit.getCid());
                    values.put(DBContract.SubtitleWordIndex.COLUMN_TRACK_ID, trackId);
                    values.put(DBContract.SubtitleWordIndex.COLUMN_TRACK_TITLE, trackTitle == null ? "" : trackTitle);
                    values.put(DBContract.SubtitleWordIndex.COLUMN_TRACK_KIND, trackKind == null ? "" : trackKind);
                    values.put(DBContract.SubtitleWordIndex.COLUMN_FROM_MS, hit.getFromMs());
                    values.put(DBContract.SubtitleWordIndex.COLUMN_TO_MS, hit.getToMs());
                    db.insert(table, null, values);
                }
            }
            ContentValues mark = new ContentValues();
            mark.put(DBContract.SubtitleIndexMark.COLUMN_BVID, bvid);
            mark.put(DBContract.SubtitleIndexMark.COLUMN_CID, cid);
            mark.put(DBContract.SubtitleIndexMark.COLUMN_TRACK_ID, trackId);
            mark.put(DBContract.SubtitleIndexMark.COLUMN_FINGERPRINT, fingerprint == null ? "" : fingerprint);
            mark.put(DBContract.SubtitleIndexMark.COLUMN_CUE_COUNT, cueCount);
            mark.put(DBContract.SubtitleIndexMark.COLUMN_INDEXED_AT, System.currentTimeMillis());
            db.insertWithOnConflict(DBContract.SubtitleIndexMark.TABLE_NAME, null, mark,
                    SQLiteDatabase.CONFLICT_REPLACE);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** 全部已整理的字幕轨标记（归档列表用）。 */
    public List<SubtitleIndexMarkRow> getSubtitleIndexMarks() {
        List<SubtitleIndexMarkRow> result = new ArrayList<>();
        Cursor cursor = mDatabase.query(
                DBContract.SubtitleIndexMark.TABLE_NAME,
                new String[]{
                        DBContract.SubtitleIndexMark.COLUMN_BVID,
                        DBContract.SubtitleIndexMark.COLUMN_CID,
                        DBContract.SubtitleIndexMark.COLUMN_TRACK_ID,
                        DBContract.SubtitleIndexMark.COLUMN_CUE_COUNT,
                        DBContract.SubtitleIndexMark.COLUMN_INDEXED_AT},
                null, null, null, null,
                DBContract.SubtitleIndexMark.COLUMN_BVID + ", " + DBContract.SubtitleIndexMark.COLUMN_CID);
        try {
            while (cursor.moveToNext()) {
                result.add(new SubtitleIndexMarkRow(
                        cursor.getString(0),
                        cursor.getLong(1),
                        cursor.getString(2),
                        cursor.getInt(3),
                        cursor.getLong(4)));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    /** 已整理字幕轨的内容指纹，键为 "bvid|cid|trackId"。 */
    public Map<String, String> getSubtitleIndexFingerprints() {
        Map<String, String> result = new HashMap<>();
        Cursor cursor = mDatabase.query(
                DBContract.SubtitleIndexMark.TABLE_NAME,
                new String[]{
                        DBContract.SubtitleIndexMark.COLUMN_BVID,
                        DBContract.SubtitleIndexMark.COLUMN_CID,
                        DBContract.SubtitleIndexMark.COLUMN_TRACK_ID,
                        DBContract.SubtitleIndexMark.COLUMN_FINGERPRINT},
                null, null, null, null, null);
        try {
            while (cursor.moveToNext()) {
                String key = cursor.getString(0) + "|" + cursor.getLong(1) + "|" + cursor.getString(2);
                result.put(key, cursor.getString(3));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    /**
     * 字幕词条检索：先按 [firstUnit] 精确匹配词元做粗筛（走 word 索引），
     * 再要求整句包含完整 [keyword]（拉丁短语/中文词/成语都适用）。
     * 两步都在 WHERE 里，SQLite 会对满足条件的**全部**行做精筛，最后才按 [limit] 截断展示，
     * 不会出现「先取 N 条候选再过滤」导致漏掉命中。
     * [excludeBvid] 用于排除当前卡片自己的视频。同步执行，调用方负责切后台线程。
     */
    public List<SubtitleWordHit> searchSubtitleWord(
            String firstUnit, String keyword, String excludeBvid, int limit) {
        List<SubtitleWordHit> result = new ArrayList<>();
        if (keyword == null || keyword.trim().isEmpty()) {
            return result;
        }
        String phrase = keyword.trim().toLowerCase();
        String unit = firstUnit == null ? "" : firstUnit.trim().toLowerCase();
        boolean exclude = excludeBvid != null && !excludeBvid.isEmpty();
        StringBuilder selection = new StringBuilder();
        List<String> args = new ArrayList<>();
        if (exclude) {
            selection.append(DBContract.SubtitleWordIndex.COLUMN_BVID).append(" <> ? AND ");
            args.add(excludeBvid);
        }
        if (!unit.isEmpty()) {
            selection.append(DBContract.SubtitleWordIndex.COLUMN_WORD).append(" = ? AND ");
            args.add(unit);
        }
        // 粗筛词元与完整关键词相同（单个词/单字）时，精确匹配词元已经足够
        if (!phrase.equals(unit)) {
            selection.append(DBContract.SubtitleWordIndex.COLUMN_SENTENCE_NORM)
                    .append(" LIKE ? ESCAPE '\\' AND ");
            args.add("%" + escapeLike(phrase) + "%");
        }
        selection.append("1 = 1");
        Cursor cursor = mDatabase.query(
                DBContract.SubtitleWordIndex.TABLE_NAME,
                new String[]{
                        DBContract.SubtitleWordIndex.COLUMN_WORD,
                        DBContract.SubtitleWordIndex.COLUMN_SENTENCE,
                        DBContract.SubtitleWordIndex.COLUMN_BVID,
                        DBContract.SubtitleWordIndex.COLUMN_CID,
                        DBContract.SubtitleWordIndex.COLUMN_FROM_MS,
                        DBContract.SubtitleWordIndex.COLUMN_TO_MS,
                        DBContract.SubtitleWordIndex.COLUMN_TRACK_TITLE,
                        DBContract.SubtitleWordIndex.COLUMN_TRACK_KIND},
                selection.toString(),
                args.toArray(new String[0]),
                null, null,
                DBContract.SubtitleWordIndex.COLUMN_BVID + ", "
                        + DBContract.SubtitleWordIndex.COLUMN_CID + ", "
                        + DBContract.SubtitleWordIndex.COLUMN_FROM_MS,
                String.valueOf(limit > 0 ? limit : 50));
        try {
            while (cursor.moveToNext()) {
                result.add(new SubtitleWordHit(
                        cursor.getString(0),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getLong(3),
                        cursor.getLong(4),
                        cursor.getLong(5),
                        cursor.getString(6),
                        cursor.getString(7)));
            }
        } finally {
            cursor.close();
        }
        return result;
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** 删除一条字幕轨的词条与整理标记（字幕被删除时调用）。 */
    public int deleteSubtitleIndexForTrack(String bvid, long cid, String trackId) {
        if (bvid == null || trackId == null) {
            return 0;
        }
        String where = DBContract.SubtitleWordIndex.COLUMN_BVID + " = ? AND "
                + DBContract.SubtitleWordIndex.COLUMN_CID + " = ? AND "
                + DBContract.SubtitleWordIndex.COLUMN_TRACK_ID + " = ?";
        String[] args = new String[]{bvid, String.valueOf(cid), trackId};
        int deleted = mDatabase.delete(DBContract.SubtitleWordIndex.TABLE_NAME, where, args);
        mDatabase.delete(DBContract.SubtitleIndexMark.TABLE_NAME, where, args);
        return deleted;
    }

    /** 完全删除一个视频（分 P）的全部词条与整理标记（跟读面板取消「加入词典」时调用）。 */
    public int deleteSubtitleIndexForVideo(String bvid, long cid) {
        if (bvid == null) {
            return 0;
        }
        String where = DBContract.SubtitleWordIndex.COLUMN_BVID + " = ? AND "
                + DBContract.SubtitleWordIndex.COLUMN_CID + " = ?";
        String[] args = new String[]{bvid, String.valueOf(cid)};
        int deleted = 0;
        mDatabase.beginTransaction();
        try {
            deleted = mDatabase.delete(DBContract.SubtitleWordIndex.TABLE_NAME, where, args);
            mDatabase.delete(DBContract.SubtitleIndexMark.TABLE_NAME, where, args);
            mDatabase.setTransactionSuccessful();
        } finally {
            mDatabase.endTransaction();
        }
        return deleted;
    }

    /** 清空视频词典（词条 + 整理标记）。 */
    public void clearSubtitleWordIndex() {
        mDatabase.delete(DBContract.SubtitleWordIndex.TABLE_NAME, null, null);
        mDatabase.delete(DBContract.SubtitleIndexMark.TABLE_NAME, null, null);
    }
}
