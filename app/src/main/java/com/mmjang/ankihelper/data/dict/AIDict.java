package com.mmjang.ankihelper.data.dict;

import android.content.Context;
import android.widget.ListAdapter;

import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.util.Constant;
import com.mmjang.ankihelper.util.Trace;
import com.mmjang.ankihelper.util.Utils;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AIDict implements IDictionary {

    private static final String TAG = "AIDict";

    private final int lt = DictLanguageType.ALL;
    private static final String DICT_NAME = "AI 智能词典";
    private static final String DICT_INTRO = "AI 驱动的智能词典，支持上下文感知释义";

    // Canonical field names (used as keys in the alias map)
    public static final String FIELD_AI_CONTENT = "AI 内容";
    public static final String FIELD_AI_NOTE = "AI 笔记";

    // All canonical field names (excluding keyword which is always "关键字")
    private static final String[] CANONICAL_FIELDS = {
            FIELD_AI_CONTENT,
            FIELD_AI_NOTE
    };

    private final Context context;
    private Settings settings;
    private Map<String, String> fieldAliases;

    public AIDict(Context context) {
        this.context = context;
        this.settings = Settings.getInstance(context);
        loadAliases();
    }

    private void loadAliases() {
        String aliasJson = settings.getAiFieldAliases();
        fieldAliases = new HashMap<>();
        if (aliasJson != null && !aliasJson.isEmpty()) {
            try {
                JSONObject obj = new JSONObject(aliasJson);
                for (String key : CANONICAL_FIELDS) {
                    if (obj.has(key)) {
                        fieldAliases.put(key, obj.getString(key));
                    }
                }
            } catch (Exception e) {
                Trace.e(TAG, "Failed to parse field aliases: " + e.getMessage());
            }
        }
    }

    /**
     * Get the effective field name (alias if configured, canonical otherwise).
     */
    private String getFieldName(String canonicalName) {
        if (fieldAliases != null && fieldAliases.containsKey(canonicalName)) {
            return fieldAliases.get(canonicalName);
        }
        return canonicalName;
    }

    @Override
    public String getDictionaryName() {
        return DICT_NAME;
    }

    @Override
    public String getIntroduction() {
        return DICT_INTRO;
    }

    @Override
    public int getLanguageType() {
        return lt;
    }

    @Override
    public String[] getExportElementsList() {
        loadAliases(); // refresh aliases in case they changed
        String[] fields = new String[CANONICAL_FIELDS.length + 1];
        fields[0] = Constant.DICT_FIELD_KEYWORD;
        for (int i = 0; i < CANONICAL_FIELDS.length; i++) {
            fields[i + 1] = getFieldName(CANONICAL_FIELDS[i]);
        }
        return fields;
    }

    @Override
    public List<Definition> wordLookup(String key) {
        if (key == null || key.trim().isEmpty()) {
            return new ArrayList<>();
        }

        // Get context from AIServiceManager (set by PopupActivity before lookup)
        String context = AIServiceManager.getInstance().getCurrentContext();

        // Call AI service
        AIServiceManager.LookupResult result = AIServiceManager.getInstance().lookup(key, context);

        if (result == null) {
            // AI not available, return empty list (will show "definition not found")
            return new ArrayList<>();
        }

        String audioFileName = Utils.getSpecificFileName(key);
        Definition.ResInformation resInfor = new Definition.ResInformation(
                "", audioFileName, Constant.MP3_SUFFIX
        );

        // Auto-enhance: if enabled, call enhance and merge into note field + display
        if (settings.getAiAutoEnhance()) {
            String enhanceMd = AIServiceManager.getInstance().enhance(key, context, result.displayHtml);
            if (enhanceMd != null && !enhanceMd.isEmpty()) {
                enhanceMd = enhanceMd.trim();
            }
            if (enhanceMd != null && !enhanceMd.isEmpty()) {
                if (result.note == null || result.note.isEmpty()) {
                    result.note = enhanceMd;
                } else {
                    result.note = result.note + "\n\n" + enhanceMd;
                }
                result.displayHtml = (result.displayHtml != null ? result.displayHtml + "\n\n---\n\n📖 **AI 增强内容**\n\n" : "📖 **AI 增强内容**\n\n") + enhanceMd;
            }
        }

        // Build Definition with aliased field names
        LinkedHashMap<String, String> exportElements = new LinkedHashMap<>();
        exportElements.put(Constant.DICT_FIELD_KEYWORD, key);

        if (result.content != null && !result.content.isEmpty()) {
            exportElements.put(getFieldName(FIELD_AI_CONTENT), result.content);
        }
        // Always add AI 笔记 field (even if empty) so manual enhance has a place to store content
        exportElements.put(getFieldName(FIELD_AI_NOTE), result.note != null ? result.note : "");

        String displayHtml = result.displayHtml != null ? result.displayHtml : "";

        List<Definition> defList = new ArrayList<>();
        defList.add(new Definition(exportElements, displayHtml, resInfor));
        if (settings.getAiAutoEnhance()) {
            defList.get(0).setAiEnhanced(true);
        }
        return defList;
    }

    @Override
    public String getAudioUrl() {
        return "";
    }

    @Override
    public boolean setAudioUrl(String audioUrl) {
        return false;
    }

    @Override
    public boolean isExistAudioUrl() {
        return false;
    }

    @Override
    public ListAdapter getAutoCompleteAdapter(Context context, int layout) {
        return null;
    }
}
