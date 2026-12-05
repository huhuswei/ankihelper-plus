package com.mmjang.ankihelper.data.history;

/**
 * 历史卡片预览区块配置（单词/例句/释义/笔记/链接）。
 * 标题为空时使用默认标签；分组/搜索/默认展开默认开启；内容布局默认靠左。
 */
public class HistoryPreviewBlockConfig {

    public static final String ALIGN_LEFT = "left";
    public static final String ALIGN_CENTER = "center";
    public static final String ALIGN_RIGHT = "right";

    private String blockKey;
    private String title;
    private boolean groupBy = true;
    private boolean searchBy = true;
    private boolean expanded = true;
    private String align = ALIGN_LEFT;
    /** 内容是否允许长按选择文本，默认关闭。 */
    private boolean selectable = false;
    /** 是否隐藏标题栏：勾选后卡片上不显示标题栏，内容始终展开。 */
    private boolean hideTitleBar = false;
    /** 是否显示标题栏背景色，默认显示。 */
    private boolean showTitleBarBackground = true;
    /** 是否隐藏区块底部分割线。 */
    private boolean hideDivider = false;
    /** 内容区内距（dp）：上 / 下 / 左 / 右。 */
    private int paddingTop = 0;
    private int paddingBottom = 0;
    private int paddingLeft = 0;
    private int paddingRight = 0;
    /** 句子分析：勾选后例句区块标题栏显示「句子分析/原句」切换按钮（仅英语预览项组可用）。 */
    private boolean sentenceAnalysis = false;
    /** 链接区块：是否自动搜索视频词典并展示结果（无需点「更多视频」）。 */
    private boolean autoSearchVideoDict = false;

    public HistoryPreviewBlockConfig() {
    }

    public HistoryPreviewBlockConfig(String blockKey, String title) {
        this.blockKey = blockKey;
        this.title = title;
    }

    public String getBlockKey() {
        return blockKey;
    }

    public void setBlockKey(String blockKey) {
        this.blockKey = blockKey;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public boolean isGroupBy() {
        return groupBy;
    }

    public void setGroupBy(boolean groupBy) {
        this.groupBy = groupBy;
    }

    public boolean isSearchBy() {
        return searchBy;
    }

    public void setSearchBy(boolean searchBy) {
        this.searchBy = searchBy;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void setExpanded(boolean expanded) {
        this.expanded = expanded;
    }

    public String getAlign() {
        return align == null ? ALIGN_LEFT : align;
    }

    public void setAlign(String align) {
        this.align = align == null ? ALIGN_LEFT : align;
    }

    public boolean isSelectable() {
        return selectable;
    }

    public void setSelectable(boolean selectable) {
        this.selectable = selectable;
    }

    public boolean isHideTitleBar() {
        return hideTitleBar;
    }

    public void setHideTitleBar(boolean hideTitleBar) {
        this.hideTitleBar = hideTitleBar;
    }

    public boolean isShowTitleBarBackground() {
        return showTitleBarBackground;
    }

    public void setShowTitleBarBackground(boolean showTitleBarBackground) {
        this.showTitleBarBackground = showTitleBarBackground;
    }

    public boolean isHideDivider() {
        return hideDivider;
    }

    public void setHideDivider(boolean hideDivider) {
        this.hideDivider = hideDivider;
    }

    public int getPaddingTop() { return paddingTop; }
    public void setPaddingTop(int paddingTop) { this.paddingTop = paddingTop; }

    public int getPaddingBottom() { return paddingBottom; }
    public void setPaddingBottom(int paddingBottom) { this.paddingBottom = paddingBottom; }

    public int getPaddingLeft() { return paddingLeft; }
    public void setPaddingLeft(int paddingLeft) { this.paddingLeft = paddingLeft; }

    public int getPaddingRight() { return paddingRight; }
    public void setPaddingRight(int paddingRight) { this.paddingRight = paddingRight; }

    public boolean isSentenceAnalysis() {
        return sentenceAnalysis;
    }

    public void setSentenceAnalysis(boolean sentenceAnalysis) {
        this.sentenceAnalysis = sentenceAnalysis;
    }

    public boolean isAutoSearchVideoDict() {
        return autoSearchVideoDict;
    }

    public void setAutoSearchVideoDict(boolean autoSearchVideoDict) {
        this.autoSearchVideoDict = autoSearchVideoDict;
    }
}
