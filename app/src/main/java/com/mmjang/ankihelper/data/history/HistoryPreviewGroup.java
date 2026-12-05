package com.mmjang.ankihelper.data.history;

import java.util.ArrayList;
import java.util.List;

/**
 * 历史卡片预览项组：一组独立的预览项管理配置。
 * 每个组自带自己的预览项顺序、AI 按钮配置、预览区块配置；
 * 卡片选择某个组后，按该组的配置决定预览项/按钮的显示与隐藏。
 * 内置一个不可删除的「默认」组（id="default"），旧的全局配置迁移到它。
 */
public class HistoryPreviewGroup {

    public static final String DEFAULT_GROUP_ID = "default";

    private String id;
    private String name;
    /** 预览项顺序：预览区块 key（word/sentence/definition/note/url）+ "config:&lt;id&gt;"。 */
    private List<String> previewOrder;
    /** 组内 AI 按钮配置。 */
    private List<HistoryActionConfig> actionConfigs;
    /** 组内预览区块配置。 */
    private List<HistoryPreviewBlockConfig> blockConfigs;
    /** 组内 AI 释义（句中释义）标题；空时退回全局设置。 */
    private String aiMeaningTitle;
    /** 组内 AI 释义按钮名；空时退回全局设置。 */
    private String aiMeaningName;
    /** 组内 AI 释义提示词；空时退回全局设置。 */
    private String aiMeaningPrompt;
    /** 组绑定的语言（ISO2 语言代码，如 "en"/"zh"/"ja"）；空表示未指定，按语言自动选组时跳过。 */
    private String language;

    public HistoryPreviewGroup() {
        this.id = DEFAULT_GROUP_ID;
        this.name = "";
        this.previewOrder = new ArrayList<>();
        this.actionConfigs = new ArrayList<>();
        this.blockConfigs = new ArrayList<>();
    }

    public HistoryPreviewGroup(String id, String name,
                               List<String> previewOrder,
                               List<HistoryActionConfig> actionConfigs,
                               List<HistoryPreviewBlockConfig> blockConfigs) {
        this.id = id;
        this.name = name;
        this.previewOrder = previewOrder != null ? previewOrder : new ArrayList<String>();
        this.actionConfigs = actionConfigs != null ? actionConfigs : new ArrayList<HistoryActionConfig>();
        this.blockConfigs = blockConfigs != null ? blockConfigs : new ArrayList<HistoryPreviewBlockConfig>();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public List<String> getPreviewOrder() {
        if (previewOrder == null) {
            previewOrder = new ArrayList<>();
        }
        return previewOrder;
    }
    public void setPreviewOrder(List<String> previewOrder) { this.previewOrder = previewOrder; }

    public List<HistoryActionConfig> getActionConfigs() {
        if (actionConfigs == null) {
            actionConfigs = new ArrayList<>();
        }
        return actionConfigs;
    }
    public void setActionConfigs(List<HistoryActionConfig> actionConfigs) { this.actionConfigs = actionConfigs; }

    public List<HistoryPreviewBlockConfig> getBlockConfigs() {
        if (blockConfigs == null) {
            blockConfigs = new ArrayList<>();
        }
        return blockConfigs;
    }
    public void setBlockConfigs(List<HistoryPreviewBlockConfig> blockConfigs) { this.blockConfigs = blockConfigs; }

    /** 显示名；空名退回「默认」。 */
    public String getDisplayName() {
        if (name != null && !name.trim().isEmpty()) {
            return name.trim();
        }
        return "默认";
    }

    public boolean isDefault() {
        return DEFAULT_GROUP_ID.equals(id);
    }

    public String getAiMeaningTitle() { return aiMeaningTitle; }
    public void setAiMeaningTitle(String aiMeaningTitle) { this.aiMeaningTitle = aiMeaningTitle; }

    public String getAiMeaningName() { return aiMeaningName; }
    public void setAiMeaningName(String aiMeaningName) { this.aiMeaningName = aiMeaningName; }

    public String getAiMeaningPrompt() { return aiMeaningPrompt; }
    public void setAiMeaningPrompt(String aiMeaningPrompt) { this.aiMeaningPrompt = aiMeaningPrompt; }

    public String getLanguage() {
        return language == null ? "" : language;
    }
    public void setLanguage(String language) {
        this.language = language == null ? "" : language;
    }
}
