package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.text.TextUtils;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.data.history.LanguageResolver;
import com.mmjang.ankihelper.speech.PhonemeDictManager;

import java.util.HashMap;
import java.util.Map;

/**
 * 预览卡片与卡片编辑共用的 AI 按钮内容解析：
 * 已持久化内容直接复用；无持久化内容时，仅当勾选了「首次进入自动获取内容」才自动查本地音素词典并写入卡片数据库。
 */
public final class PhonemeActionResolver {

    private PhonemeActionResolver() {
    }

    /**
     * 取某个按钮的显示内容（与预览卡片保持一致）：
     * 先看已持久化内容（本地音标或 AI 内容），无则按 autoFetch 决定是否自动查本地音标。
     */
    public static String resolveEffectiveContent(Context context, Map<String, String> results,
                                                 HistoryActionConfig config, HistoryPOJO history) {
        if (config == null) {
            return null;
        }
        String persisted = resolveContent(results, config, history);
        if (!TextUtils.isEmpty(persisted)) {
            return persisted;
        }
        if (config.isPhonemeDictEnabled() && config.isAutoFetch()) {
            String local = localPhonemeContent(context, history, config);
            if (local != null) {
                persistLocalPhonemeContent(history, config, local);
                return local;
            }
        }
        return null;
    }

    /** 先看该记录自己的 ai_actions，再按共享条件查共享缓存。 */
    public static String resolveContent(Map<String, String> results,
                                        HistoryActionConfig config, HistoryPOJO history) {
        String content = results.get(config.getId());
        if (TextUtils.isEmpty(content) && !TextUtils.isEmpty(config.getShareKey())) {
            String shareKeyValue = "word".equals(config.getShareKey())
                    ? history.getWord() : history.getSentence();
            content = ExternalDatabase.getInstance().getAiSharedContent(config.getId(), shareKeyValue);
        }
        return content;
    }

    /**
     * 用本地音素词典查询该记录单词的音标：按该卡片的语言（见 {@link LanguageResolver}）从已选词典中
     * 选匹配的词典，返回格式化串（如 {@code us/riːd/, /rɛd/ uk/riːd/}）；未命中返回 null。
     */
    public static String localPhonemeContent(Context context, HistoryPOJO history,
                                             HistoryActionConfig config) {
        if (config == null || !config.isPhonemeDictEnabled()) {
            return null;
        }
        if (config.getPhonemeDictKeys().isEmpty()) {
            return null;
        }
        String word = history.getWord();
        if (TextUtils.isEmpty(word)) {
            return null;
        }
        // 语言口径统一：显式指定 → 所属组语言 → 文本识别（与历史分组、卡片渲染同源）
        String lang = LanguageResolver.of(history);
        return PhonemeDictManager.lookupWordInDicts(context, word, config.getPhonemeDictKeys(), lang);
    }

    /** 把查到的本地音标写入该卡片的 ai_actions，并同步更新内存，避免下次重复查询。 */
    public static void persistLocalPhonemeContent(HistoryPOJO history, HistoryActionConfig config,
                                                  String content) {
        ExternalDatabase.getInstance()
                .updateHistoryAiAction(history.getTimeStamp(), config.getId(), content);
        Map<String, String> map = parseAiActions(history.getAiActionsJson());
        map.put(config.getId(), content);
        history.setAiActionsJson(new Gson().toJson(map));
    }

    private static Map<String, String> parseAiActions(String json) {
        if (json == null || json.isEmpty()) {
            return new HashMap<>();
        }
        try {
            Map<String, String> map = new Gson().fromJson(json,
                    new TypeToken<Map<String, String>>() {}.getType());
            return map != null ? map : new HashMap<String, String>();
        } catch (Exception e) {
            return new HashMap<>();
        }
    }
}
