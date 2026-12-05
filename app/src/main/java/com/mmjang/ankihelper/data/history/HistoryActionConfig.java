package com.mmjang.ankihelper.data.history;

import java.util.ArrayList;
import java.util.List;

/**
 * 历史卡片底部的 AI 文字按钮配置。
 * 标题用于归组展示，按钮名显示在卡片底部按钮及结果右下角标签上，提示词决定 AI 生成内容。
 */
public class HistoryActionConfig {
    private String id;
    private String title;
    private String name;
    private String prompt;
    private boolean groupBy;
    private boolean searchBy;
    private boolean expanded;
    private String shareKey;
    /** 内容布局：left / center / right。 */
    private String align;
    /** 生成的内容是否允许长按选择文本，默认关闭。 */
    private boolean selectable = false;
    /** 是否支持追加对话：区块标题栏显示「对话」按钮，可多轮对话并把 AI 回复追加到当前内容区。 */
    private boolean append = false;
    /** 是否首次进入新历史卡片时自动获取内容（无论成败，之后不再自动获取）。 */
    private boolean autoFetch = false;
    /** 是否隐藏标题栏：勾选后卡片上不显示标题栏，内容始终展开。 */
    private boolean hideTitleBar = false;
    /** 是否显示标题栏背景色，默认显示。 */
    private boolean showTitleBarBackground = true;
    /** 是否显示在所有预览项组（勾选后该按钮会出现在每个组里）。 */
    private boolean allGroups = false;
    /** 是否隐藏底部分割线。 */
    private boolean hideDivider = false;
    /** 内容区内距（dp）：上 / 下 / 左 / 右。 */
    private int paddingTop = 0;
    private int paddingBottom = 0;
    private int paddingLeft = 0;
    private int paddingRight = 0;
    /** 是否启用本地资源「音素词典」（查询对象：单词）。 */
    private boolean phonemeDictEnabled = false;
    /** 选中的音素词典 key 列表（多选）。 */
    private List<String> phonemeDictKeys = new ArrayList<>();

    public HistoryActionConfig() {
        this.id = String.valueOf(System.currentTimeMillis());
        this.title = "";
        this.name = "";
        this.prompt = "";
        this.groupBy = false;
        this.searchBy = true;
        this.expanded = true;
        this.shareKey = "";
        this.align = "left";
    }

    public HistoryActionConfig(String id, String title, String name, String prompt) {
        this.id = id;
        this.title = title;
        this.name = name;
        this.prompt = prompt;
        this.groupBy = false;
        this.searchBy = true;
        this.expanded = true;
        this.shareKey = "";
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }

    /** 是否作为历史记录的分组条件（在「分组方式」里显示）。 */
    public boolean isGroupBy() { return groupBy; }
    public void setGroupBy(boolean groupBy) { this.groupBy = groupBy; }

    /** 是否作为搜索条件（在历史搜索的范围里显示）。 */
    public boolean isSearchBy() { return searchBy; }
    public void setSearchBy(boolean searchBy) { this.searchBy = searchBy; }

    /** 有内容时是否默认展开；false 时折叠，点标题栏展开。 */
    public boolean isExpanded() { return expanded; }
    public void setExpanded(boolean expanded) { this.expanded = expanded; }

    /** 共享条件：""=不共享，word=按单词，sentence=按例句。 */
    public String getShareKey() { return shareKey; }
    public void setShareKey(String shareKey) { this.shareKey = shareKey == null ? "" : shareKey; }

    /** 内容布局：left / center / right。 */
    public String getAlign() { return align == null ? "left" : align; }
    public void setAlign(String align) { this.align = align == null ? "left" : align; }

    /** 生成的内容是否允许长按选择文本。 */
    public boolean isSelectable() { return selectable; }
    public void setSelectable(boolean selectable) { this.selectable = selectable; }

    /** 是否支持追加对话（区块标题栏显示「对话」按钮，可多轮对话并把 AI 回复追加到当前内容区）。 */
    public boolean isAppend() { return append; }
    public void setAppend(boolean append) { this.append = append; }

    /** 是否首次进入新历史卡片时自动获取内容（无论成败，之后不再自动获取）。 */
    public boolean isAutoFetch() { return autoFetch; }
    public void setAutoFetch(boolean autoFetch) { this.autoFetch = autoFetch; }

    /** 是否隐藏标题栏。 */
    public boolean isHideTitleBar() { return hideTitleBar; }
    public void setHideTitleBar(boolean hideTitleBar) { this.hideTitleBar = hideTitleBar; }

    /** 是否显示标题栏背景色。 */
    public boolean isShowTitleBarBackground() { return showTitleBarBackground; }
    public void setShowTitleBarBackground(boolean showTitleBarBackground) { this.showTitleBarBackground = showTitleBarBackground; }

    /** 是否显示在所有预览项组。 */
    public boolean isAllGroups() { return allGroups; }
    public void setAllGroups(boolean allGroups) { this.allGroups = allGroups; }

    /** 是否隐藏底部分割线。 */
    public boolean isHideDivider() { return hideDivider; }
    public void setHideDivider(boolean hideDivider) { this.hideDivider = hideDivider; }

    public int getPaddingTop() { return paddingTop; }
    public void setPaddingTop(int paddingTop) { this.paddingTop = paddingTop; }

    public int getPaddingBottom() { return paddingBottom; }
    public void setPaddingBottom(int paddingBottom) { this.paddingBottom = paddingBottom; }

    public int getPaddingLeft() { return paddingLeft; }
    public void setPaddingLeft(int paddingLeft) { this.paddingLeft = paddingLeft; }

    public int getPaddingRight() { return paddingRight; }
    public void setPaddingRight(int paddingRight) { this.paddingRight = paddingRight; }

    public boolean isPhonemeDictEnabled() { return phonemeDictEnabled; }
    public void setPhonemeDictEnabled(boolean phonemeDictEnabled) {
        this.phonemeDictEnabled = phonemeDictEnabled;
    }

    public List<String> getPhonemeDictKeys() {
        return phonemeDictKeys != null ? phonemeDictKeys : new ArrayList<String>();
    }
    public void setPhonemeDictKeys(List<String> phonemeDictKeys) {
        this.phonemeDictKeys = phonemeDictKeys != null ? phonemeDictKeys : new ArrayList<String>();
    }

    /** 按钮显示名；为空时退回标题。 */
    public String getDisplayName() {
        if (name != null && !name.trim().isEmpty()) {
            return name.trim();
        }
        if (title != null && !title.trim().isEmpty()) {
            return title.trim();
        }
        return "AI";
    }
}
