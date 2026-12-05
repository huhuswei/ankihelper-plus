package com.mmjang.ankihelper.ui.history;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.text.TextUtils;

import com.ichi2.anki.FlashCardsContract;
import com.ichi2.anki.api.AddContentApi;
import com.ichi2.anki.api.NoteInfo;
import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.history.HistoryPOJO;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 把查询历史批量制作成 Anki 卡片。
 *
 * <p>不使用划词方案：目标模板固定为 {@link HistoryAnkiModel} 的历史卡片模板，
 * 卡片内容由 {@link HistoryCardContentBuilder} 按该记录所属预览项组的预览项动态生成。
 * 音频支持三种模式：本地 TTS 合成 {@code [sound:...]}、Anki TTS 标签 {@code [anki:tts]}、无音频；
 * 保存方式支持新建、覆盖已保存卡片、忽略已保存卡片。</p>
 */
public final class HistoryAnkiExporter {

    /** 防止旋转屏幕/切换页签后旧后台任务仍在跑时又发起一批，导致重复卡片。 */
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private HistoryAnkiExporter() {
    }

    public enum AudioMode {
        /** 用本地 TTS 合成音频文件，写入 [sound:文件名]。 */
        SOUND,
        /** 写入 [anki:tts lang=xx]单词[/anki:tts]，由 Anki 在复习时发音。 */
        TTS,
        /** 不写入音频。 */
        NONE
    }

    public enum SaveMode {
        /** 总是新增一张卡片。 */
        NEW,
        /** 该记录已保存过且 note 还在时更新原卡片，否则新增。 */
        OVERWRITE,
        /** 该记录已保存过且 note 还在时跳过，否则新增。 */
        IGNORE
    }

    public static final class ExportResult {
        public final int added;
        public final int overwritten;
        public final int ignored;
        public final int failed;
        /** 卡片已保存但本地音频合成失败的条数。 */
        public final int audioFailed;
        public final String firstError;
        /** 已处理（新增/覆盖/忽略）的记录时间戳，用于从选中项中移除。 */
        public final Set<Long> handledTimestamps;

        ExportResult(int added, int overwritten, int ignored, int failed, int audioFailed,
                     String firstError, Set<Long> handledTimestamps) {
            this.added = added;
            this.overwritten = overwritten;
            this.ignored = ignored;
            this.failed = failed;
            this.audioFailed = audioFailed;
            this.firstError = firstError;
            this.handledTimestamps = handledTimestamps == null
                    ? new HashSet<Long>() : handledTimestamps;
        }
    }

    public interface ProgressCallback {
        void onProgress(int done, int total);
    }

    /**
     * 批量添加/更新卡片。必须在后台线程调用；TTS 初始化必须在 UI 线程提前完成。
     */
    public static ExportResult export(Context context, List<HistoryPOJO> records,
                                      AudioMode audioMode, SaveMode saveMode,
                                      HistoryAnkiModel.DeckInfo deck,
                                      HistoryTtsAudio tts, ProgressCallback callback) {
        Set<Long> handled = new HashSet<>();
        if (records == null || records.isEmpty()) {
            return new ExportResult(0, 0, 0, 0, 0, null, handled);
        }
        Context appContext = context == null ? MyApplication.getContext()
                : context.getApplicationContext();
        if (!RUNNING.compareAndSet(false, true)) {
            return new ExportResult(0, 0, 0, records.size(), 0,
                    appContext.getString(R.string.str_history_export_busy), handled);
        }
        try {
            return exportInternal(appContext, records, audioMode, saveMode, deck, tts,
                    callback, handled);
        } finally {
            RUNNING.set(false);
        }
    }

    private static ExportResult exportInternal(Context appContext, List<HistoryPOJO> records,
                                               AudioMode audioMode, SaveMode saveMode,
                                               HistoryAnkiModel.DeckInfo deck,
                                               HistoryTtsAudio tts,
                                               ProgressCallback callback,
                                               Set<Long> handled) {
        AddContentApi api;
        try {
            api = MyApplication.getAnkiDroid().getApi();
        } catch (Exception e) {
            return new ExportResult(0, 0, 0, records.size(), 0,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(),
                    handled);
        }

        long deckId = HistoryAnkiModel.resolveDeckId(api,
                deck == null ? 0 : deck.id,
                deck == null ? null : deck.name);
        if (deckId <= 0) {
            return new ExportResult(0, 0, 0, records.size(), 0,
                    appContext.getString(R.string.str_history_card_deck_failed), handled);
        }
        Long modelId = HistoryAnkiModel.ensureModel(api, deckId, appContext);
        if (modelId == null) {
            return new ExportResult(0, 0, 0, records.size(), 0,
                    appContext.getString(R.string.str_history_card_model_failed), handled);
        }

        SaveMode mode = saveMode == null ? SaveMode.NEW : saveMode;
        File mediaDir = new File(Settings.getInstance(appContext).getAnkiDroidDir());
        int added = 0;
        int overwritten = 0;
        int ignored = 0;
        int failed = 0;
        int audioFailed = 0;
        String firstError = null;
        int total = records.size();
        Set<Long> usedNoteIds = new HashSet<>();

        for (int i = 0; i < total; i++) {
            HistoryPOJO history = records.get(i);
            try {
                long existingNoteId = history.getNoteId();
                if (existingNoteId > 0 && usedNoteIds.contains(existingNoteId)) {
                    // 同一批里两条历史记录指向同一个 note 时，只让第一条覆盖/忽略，
                    // 后续记录按未保存处理，避免互相覆盖。
                    existingNoteId = 0;
                }
                if (mode != SaveMode.NEW && existingNoteId <= 0) {
                    existingNoteId = backfillNoteId(api, modelId, history, usedNoteIds);
                }
                if (existingNoteId > 0) {
                    usedNoteIds.add(existingNoteId);
                }

                if (mode == SaveMode.IGNORE && existingNoteId > 0) {
                    boolean exists;
                    try {
                        exists = api.getNote(existingNoteId) != null;
                    } catch (Exception e) {
                        // 查询失败时宁可跳过，避免生成重复卡片
                        exists = true;
                    }
                    if (exists) {
                        ignored++;
                        handled.add(history.getTimeStamp());
                        continue;
                    }
                    forgetNoteId(history);
                    existingNoteId = 0;
                }

                HistoryCardContentBuilder.Content content =
                        HistoryCardContentBuilder.build(appContext, history);
                String audio = buildAudio(content, audioMode, tts, mediaDir);
                if (audioMode == AudioMode.SOUND && TextUtils.isEmpty(audio)) {
                    audioFailed++;
                }
                String[] fields = new String[]{
                        content.word,
                        audio,
                        content.html,
                        ""
                };
                Set<String> tags = parseTags(history.getTag());

                if (mode == SaveMode.OVERWRITE && existingNoteId > 0) {
                    fields[HistoryAnkiModel.NOTE_ID_INDEX] = Long.toString(existingNoteId);
                    boolean updated = api.updateNoteFields(existingNoteId, fields);
                    if (updated) {
                        try {
                            api.updateNoteTags(existingNoteId,
                                    tags == null ? Collections.<String>emptySet() : tags);
                        } catch (Exception ignoredTags) {
                            // 字段已经更新成功，标签失败不影响覆盖结果
                        }
                        moveNoteCardsToDeck(appContext, existingNoteId, deckId);
                        overwritten++;
                        handled.add(history.getTimeStamp());
                        history.setNoteId(existingNoteId);
                        rememberNoteId(history, existingNoteId);
                        continue;
                    }
                    // 原 note 已被删除：清掉失效映射，下面按新增处理
                    forgetNoteId(history);
                    existingNoteId = 0;
                }

                Long noteId = api.addNote(modelId, deckId, fields, tags);
                if (noteId == null) {
                    failed++;
                    if (firstError == null) {
                        firstError = "AnkiDroid returned null note id";
                    }
                } else {
                    fields[HistoryAnkiModel.NOTE_ID_INDEX] = Long.toString(noteId);
                    try {
                        api.updateNoteFields(noteId, fields);
                    } catch (Exception ignoredUpdate) {
                        // 卡片已经添加成功，Note ID 回填失败不改变成功计数
                    }
                    added++;
                    handled.add(history.getTimeStamp());
                    history.setNoteId(noteId);
                    usedNoteIds.add(noteId);
                    rememberNoteId(history, noteId);
                }
            } catch (Exception e) {
                failed++;
                if (firstError == null) {
                    firstError = e.getMessage() == null
                            ? e.getClass().getSimpleName() : e.getMessage();
                }
            } finally {
                if (callback != null) {
                    try {
                        callback.onProgress(i + 1, total);
                    } catch (Exception ignoredProgress) {
                        // 进度回调属于 UI 层，异常不能中断整批制卡
                    }
                }
            }
        }
        return new ExportResult(added, overwritten, ignored, failed, audioFailed,
                firstError, handled);
    }

    /**
     * 覆盖已有卡片时把它的所有卡片移动到本次选择的牌组。
     * AddContentApi 没有移动牌组的接口，这里按 FlashCardsContract.Card 的约定直接更新。
     * 移动失败不影响字段覆盖结果。
     */
    private static void moveNoteCardsToDeck(Context context, long noteId, long deckId) {
        if (context == null || noteId <= 0 || deckId <= 0) {
            return;
        }
        Cursor cursor = null;
        try {
            ContentResolver resolver = context.getContentResolver();
            Uri noteUri = Uri.withAppendedPath(
                    FlashCardsContract.Note.CONTENT_URI, Long.toString(noteId));
            Uri cardsUri = Uri.withAppendedPath(noteUri, "cards");
            cursor = resolver.query(cardsUri,
                    new String[]{FlashCardsContract.Card.CARD_ORD,
                            FlashCardsContract.Card.DECK_ID},
                    null, null, null);
            if (cursor == null) {
                return;
            }
            while (cursor.moveToNext()) {
                long oldDeckId = cursor.getLong(1);
                if (oldDeckId == deckId) {
                    continue;
                }
                String ord = cursor.getString(0);
                if (TextUtils.isEmpty(ord)) {
                    continue;
                }
                ContentValues values = new ContentValues();
                values.put(FlashCardsContract.Card.DECK_ID, deckId);
                Uri cardUri = Uri.withAppendedPath(cardsUri, ord);
                try {
                    resolver.update(cardUri, values, null, null);
                } catch (Exception ignored) {
                    // 某张卡移动失败；继续尝试同一 note 的其他卡片
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    /**
     * 旧版本保存的卡片没有 note_id 映射。对「覆盖/忽略」模式，按单词在历史卡片模型里
     * 找唯一匹配的旧 note 并回填；同词多张卡时不贸然覆盖。
     */
    private static long backfillNoteId(AddContentApi api, long modelId, HistoryPOJO history,
                                       Set<Long> usedNoteIds) {
        String word = HistoryCardContentBuilder.escapeHtml(history.getWord());
        if (TextUtils.isEmpty(word)) {
            return 0;
        }
        try {
            List<NoteInfo> matches = api.findDuplicateNotes(modelId, word);
            if (matches != null && matches.size() == 1) {
                long noteId = matches.get(0).getId();
                if (usedNoteIds.contains(noteId)) {
                    return 0;
                }
                history.setNoteId(noteId);
                rememberNoteId(history, noteId);
                return noteId;
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static void rememberNoteId(HistoryPOJO history, long noteId) {
        try {
            ExternalDatabase.getInstance().updateHistoryNoteId(
                    history.getTimeStamp(), noteId);
        } catch (Exception ignored) {
            // 卡片已成功保存；数据库映射失败不影响本次结果
        }
    }

    private static void forgetNoteId(HistoryPOJO history) {
        history.setNoteId(0);
        rememberNoteId(history, 0);
    }

    private static String buildAudio(HistoryCardContentBuilder.Content content,
                                     AudioMode audioMode, HistoryTtsAudio tts, File mediaDir) {
        if (content == null || TextUtils.isEmpty(content.audioText)
                || audioMode == null || audioMode == AudioMode.NONE) {
            return "";
        }
        if (audioMode == AudioMode.TTS) {
            return HistoryTtsAudio.ttsTag(content.audioText, content.language);
        }
        if (tts == null) {
            return "";
        }
        String fileName = tts.synthesizeToFile(content.audioText, content.language, mediaDir);
        return TextUtils.isEmpty(fileName) ? "" : "[sound:" + fileName + "]";
    }

    private static Set<String> parseTags(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return null;
        }
        Set<String> tags = new HashSet<>();
        for (String tag : raw.split("[,\\s，]+")) {
            tag = tag.trim();
            if (!tag.isEmpty()) {
                tags.add(tag);
            }
        }
        return tags.isEmpty() ? null : tags;
    }
}
