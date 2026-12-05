package com.mmjang.ankihelper.ui.history;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.method.MovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.data.ai.LLMBackend;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.database.SubtitleWordHit;
import com.mmjang.ankihelper.data.dict.LanguageCatalog;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.data.history.LanguageResolver;
import com.mmjang.ankihelper.data.language.LanguageProfiles;
import com.mmjang.ankihelper.data.subtitle.SubtitleWordSearch;
import com.mmjang.ankihelper.ui.translation.TranslateBuilder;

import org.apmem.tools.layouts.FlowLayout;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.html.HtmlPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 历史卡片适配器：左右滑动逐张查看查询记录。
 * 每张卡片展示单词、例句、释义；有 AI 句中释义时可通过按钮在词典释义与 AI 释义之间切换。
 */
public class HistoryCardAdapter extends RecyclerView.Adapter<HistoryCardAdapter.CardViewHolder> {

    public interface SpeakListener {
        void speak(String text);
        void showVoicePicker(String text);
    }

    private final Activity mActivity;
    private final Context mContext;
    private final List<HistoryPOJO> mList;
    private final SpeakListener mSpeakListener;
    private final Set<Long> mAiLoading = new HashSet<>();
    /** 用户手动折叠过的区块/配置项（key=时间戳_区块或配置id），展开状态与默认值异或。 */
    private final Set<String> mCollapsedKeys = new HashSet<>();
    /** 追加对话历史：key=时间戳_configId，value=[用户, 助手, 用户, 助手, ...]。 */
    private final Map<String, List<String>> mChatHistory = new HashMap<>();
    /** 追加对话输入区是否展开：key=时间戳_configId。 */
    private final Set<String> mChatActiveKeys = new HashSet<>();
    /** 正在流式生成的 AI 按钮内容：key=时间戳_configId，value=累积文本。 */
    private final Map<String, String> mStreamingActions = new HashMap<>();
    /** 流式生成中对应区块的内容 TextView：key=时间戳_configId。 */
    private final Map<String, TextView> mStreamingTextViews = new HashMap<>();
    /** 流式渲染节流标记：key=时间戳_configId，value=是否已排队渲染任务（避免高频 chunk 反复渲染）。 */
    private final Map<String, Boolean> mStreamRenderPending = new HashMap<>();
    /** 例句 → (单词小写 → 卡片时间戳) 跳转索引，懒加载。例句里点击某单词可跳转到该单词的卡片。 */
    private Map<String, Map<String, Long>> mSentenceWordJumpMap;
    /** 处于「句子分析」模式的卡片（key=时间戳）：例句区块标题栏切换按钮按下时展示 AI 分析标注版。 */
    private final Set<Long> mAnalysisCards = new HashSet<>();
    /** 句子分析请求进行中的卡片（key=时间戳），防止重复请求。 */
    private final Set<Long> mAnalysisLoading = new HashSet<>();

    // ==================== 视频词典：卡片「更多视频」搜索 ====================

    /** 卡片「更多视频」搜索结果缓存（key=时间戳）。 */
    private final Map<Long, List<SubtitleWordHit>> mMoreVideoResults = new HashMap<>();
    /** 卡片「更多视频」结果区是否展开（key=时间戳）。 */
    private final Set<Long> mMoreVideoExpanded = new HashSet<>();
    /** 卡片「更多视频」搜索进行中（key=时间戳）。 */
    private final Set<Long> mMoreVideoLoading = new HashSet<>();
    /** 词典索引是否为空（key=时间戳），用于区分「没索引」与「没匹配」。 */
    private final Set<Long> mMoreVideoNoIndex = new HashSet<>();
    /** 卡片数据变化时的刷新回调；RecyclerView 用 notifyItemChanged，经典 ViewPager 用 notifyDataSetChanged。 */
    private java.util.function.Consumer<Integer> mRefreshCallback;

    /** 主线程 Handler，用于 AI 流式请求的 UI 层超时兜底。 */
    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    /** AI 流式请求超过该时长仍无结束回调(onComplete/onError)时，强制解锁 UI 状态。 */
    private static final long AI_STREAM_UI_TIMEOUT_MS = 45 * 1000L;
    /** 划卡后首次自动获取的延迟：等划卡动画结束再启动流式生成，避免滑动卡顿。 */
    private static final long AUTO_FETCH_DELAY_MS = 600L;
    /** 流式渲染最小间隔：合并高频 chunk，减少主线程 markdown 渲染次数。 */
    private static final long STREAM_RENDER_INTERVAL_MS = 80L;

    // ==================== 句子分析（AI 例句成分分析） ====================

    /** 谓语蓝色。 */
    private static final int ANALYSIS_COLOR_PREDICATE = 0xFF1565C0;
    /** 非谓语/并列连词/先行词 it/通假字红色。 */
    private static final int ANALYSIS_COLOR_RED = 0xFFD32F2F;
    /** 比较结构/特殊结构/文言特殊句式绿色。 */
    private static final int ANALYSIS_COLOR_GREEN = 0xFF2E7D32;
    /** 词类活用/炼字橙色。 */
    private static final int ANALYSIS_COLOR_ORANGE = 0xFFEF6C00;
    /** 修辞手法紫色。 */
    private static final int ANALYSIS_COLOR_PURPLE = 0xFF8E24AA;
    /** 意象青色。 */
    private static final int ANALYSIS_COLOR_CYAN = 0xFF00838F;
    /** 虚词/分隔符号/括号符号灰。 */
    private static final int ANALYSIS_COLOR_SEP = 0xFF9E9E9E;

    public HistoryCardAdapter(Activity activity, List<HistoryPOJO> list, SpeakListener speakListener) {
        mActivity = activity;
        mContext = activity;
        mList = list;
        mSpeakListener = speakListener;
    }

    void setRefreshCallback(java.util.function.Consumer<Integer> callback) {
        mRefreshCallback = callback;
    }

    HistoryPOJO getItem(int position) {
        return mList.get(position);
    }

    void removeItem(int position) {
        if (mList != null && position >= 0 && position < mList.size()) {
            mList.remove(position);
        }
    }

    private void notifyCardChanged(int position) {
        if (mRefreshCallback != null) {
            mRefreshCallback.accept(position);
        } else {
            notifyItemChanged(position);
        }
    }

    @NonNull
    @Override
    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_history_card, parent, false);
        return new CardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        bindCard(holder, position);
    }

    /**
     * 绑定一张历史卡片。RecyclerView 和经典 ViewPager 共用。
     */
    void bindCard(CardViewHolder holder, int position) {
        HistoryPOJO history = mList.get(position);
        holder.mBoundTimestamp = history.getTimeStamp();
        holder.bind(history);
        bindSentenceJump(holder, history);
        // 例句「句子分析」：勾选后标题栏显示切换按钮，分析模式下渲染 AI 标注版
        bindSentenceAnalysisButton(holder, history, position);

        // 记忆保留率：复习次数达到阈值后显示百分比，否则显示「—」
        ExternalDatabase db = ExternalDatabase.getInstance();
        String word = history.getWord();
        int reviewCount = db.getWordReviewCount(word);
        if (reviewCount < RetentionModel.EXPLICIT_THRESHOLD) {
            holder.tvWordRetention.setText("—");
        } else {
            int stage = db.getWordReviewStage(word);
            long last = db.getWordReviewLastReview(word);
            int success = db.getWordReviewSuccessCount(word);
            double r = RetentionModel.retention(stage, last, reviewCount, success,
                    System.currentTimeMillis());
            holder.tvWordRetention.setText(Math.round(r * 100) + "%");
        }

        final int pos = position;
        holder.btnAi.setOnClickListener(v -> onAiButtonClick(holder, pos));
        holder.btnAi.setOnLongClickListener(v -> onAiButtonLongClick(holder, pos));
        holder.btnToggleTranslation.setOnClickListener(v -> onToggleTranslation(holder, pos));
        holder.btnMoreVideos.setOnClickListener(v -> onMoreVideosClick(holder, pos));
        bindMoreVideos(holder, history);

        // 有 AI 释义且当前选择 AI 时，显示 AI 句中释义；否则默认显示词典释义
        if (!TextUtils.isEmpty(history.getAiDefinition())
                && ExternalDatabase.getInstance().getWordReviewUseAi(history.getWord()) == 1) {
            holder.showAiDefinition(history.getAiDefinition());
        }

        // 按「预览项管理」配置的顺序重排卡片区块与 AI 按钮配置项，
        // 并处理相邻单词项的区块分割线
        applyPreviewOrder(holder, history, pos);
    }

    /** 弹出预览项组选择：切换当前卡片所属组，并刷新卡片渲染。 */
    void showSwitchGroupDialog(HistoryPOJO history, int position) {
        List<HistoryPreviewGroup> groups = Settings.getInstance(mContext).getPreviewGroups();
        if (groups == null || groups.isEmpty()) {
            return;
        }
        final String[] ids = new String[groups.size()];
        String[] names = new String[groups.size()];
        int checked = 0;
        for (int i = 0; i < groups.size(); i++) {
            HistoryPreviewGroup g = groups.get(i);
            ids[i] = g.getId();
            names[i] = g.getDisplayName();
            if (g.getId().equals(history.getPreviewGroupId())) {
                checked = i;
            }
        }
        new AlertDialog.Builder(mActivity)
                .setTitle(R.string.str_switch_preview_group)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    dialog.dismiss();
                    String newId = ids[which];
                    if (newId == null || newId.equals(history.getPreviewGroupId())) {
                        return;
                    }
                    history.setPreviewGroupId(newId);
                    ExternalDatabase.getInstance()
                            .updateHistoryPreviewGroup(history.getTimeStamp(), newId);
                    Settings.getInstance(mContext).recordPreviewGroupUsed(newId);
                    notifyCardChanged(position);
                    notifyGroupNameChanged();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * 按 {@link Settings#getPreviewItemOrder()} 重排卡片区块与各 AI 按钮配置项。
     * 规则：最顶部项无标题栏、内容始终展开；其余区块/配置项都有可折叠的标题栏，
     * 点击标题栏展开/收起；区块之间无分割线，只有底部「AI按钮」区上方保留一条分割线。
     */
    private void applyPreviewOrder(CardViewHolder holder, HistoryPOJO history, int position) {
        if (holder.cardContent == null) {
            return;
        }
        String groupId = history.getPreviewGroupId();
        List<String> order = Settings.getInstance(mContext).getPreviewItemOrder(groupId);
        List<HistoryActionConfig> configs = Settings.getInstance(mContext).getHistoryActionConfigs(groupId);
        Map<String, View> blockViews = new HashMap<>();
        blockViews.put(Settings.PREVIEW_BLOCK_WORD, holder.blockWord);
        blockViews.put(Settings.PREVIEW_BLOCK_SENTENCE, holder.blockSentence);
        blockViews.put(Settings.PREVIEW_BLOCK_DEFINITION, holder.blockDefinition);
        blockViews.put(Settings.PREVIEW_BLOCK_NOTE, holder.noteSection);
        blockViews.put(Settings.PREVIEW_BLOCK_URL, holder.urlSection);
        Map<String, LinearLayout> headerViews = new HashMap<>();
        headerViews.put(Settings.PREVIEW_BLOCK_WORD, holder.headerWord);
        headerViews.put(Settings.PREVIEW_BLOCK_SENTENCE, holder.headerSentence);
        headerViews.put(Settings.PREVIEW_BLOCK_DEFINITION, holder.headerDefinition);
        headerViews.put(Settings.PREVIEW_BLOCK_NOTE, holder.headerNote);
        headerViews.put(Settings.PREVIEW_BLOCK_URL, holder.headerUrl);
        Map<String, LinearLayout> contentViews = new HashMap<>();
        contentViews.put(Settings.PREVIEW_BLOCK_WORD, holder.contentWord);
        contentViews.put(Settings.PREVIEW_BLOCK_SENTENCE, holder.contentSentence);
        contentViews.put(Settings.PREVIEW_BLOCK_DEFINITION, holder.contentDefinition);
        contentViews.put(Settings.PREVIEW_BLOCK_NOTE, holder.contentNote);
        contentViews.put(Settings.PREVIEW_BLOCK_URL, holder.contentUrl);

        holder.cardContent.removeAllViews();
        Map<String, String> aiResults = parseAiActions(history.getAiActionsJson());
        List<HistoryActionConfig> pendingButtons = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            String key = order.get(i);
            if (Settings.isPreviewConfigKey(key)) {
                HistoryActionConfig config = findConfig(configs, Settings.previewConfigId(key));
                if (config == null) {
                    continue;
                }
                String content = resolveEffectiveContent(aiResults, config, history);
                String streamKey = history.getTimeStamp() + "_" + config.getId();
                boolean streaming = mStreamingActions.containsKey(streamKey);
                if (streaming) {
                    // 流式生成中：提前成块，显示已累积的内容
                    content = mStreamingActions.get(streamKey);
                }
                if ((content == null || content.trim().isEmpty()) && !streaming) {
                    // 没有内容（含空白）：不单独成块，收到底部「AI按钮」区重新显示按钮
                    pendingButtons.add(config);
                    continue;
                }
                View block = createConfigBlock(holder, history, config, position);
                if (block == null) {
                    continue;
                }
                holder.cardContent.addView(block);
                LinearLayout header = block.findViewById(R.id.config_header);
                LinearLayout contentContainer = block.findViewById(R.id.config_content);
                bindSectionHeader(header, contentContainer, history,
                        "config_" + config.getId(), position, config);
                // 配置项内容布局
                TextView configText = block.findViewById(R.id.config_text);
                if (configText != null) {
                    configText.setGravity(alignGravity(config.getAlign()));
                }
                // 分割线与内容区内距（编辑按钮里配置）
                View divConfig = block.findViewById(R.id.div_config);
                if (divConfig != null) {
                    divConfig.setVisibility(config.isHideDivider() ? View.GONE : View.VISIBLE);
                }
                if (contentContainer != null) {
                    float density = mContext.getResources().getDisplayMetrics().density;
                    contentContainer.setPadding(
                            Math.round(config.getPaddingLeft() * density),
                            Math.round(config.getPaddingTop() * density),
                            Math.round(config.getPaddingRight() * density),
                            Math.round(config.getPaddingBottom() * density));
                }
            } else {
                View view = blockViews.get(key);
                if (view == null || !hasBlockContent(history, key)) {
                    continue; // 空区块不渲染
                }
                LinearLayout header = headerViews.get(key);
                LinearLayout contentContainer = contentViews.get(key);
                if (header == null || contentContainer == null) {
                    continue;
                }
                holder.cardContent.addView(view);
                bindSectionHeader(header, contentContainer, history,
                        "block_" + key, position, null);
                // 区块标题（自定义标题名）与内容布局
                applyBlockTitle(holder, key, groupId);
                HistoryPreviewBlockConfig blockConfig =
                        Settings.getInstance(mContext).getPreviewBlockConfig(groupId, key);
                String align = blockConfig != null ? blockConfig.getAlign() : "left";
                applyBlockContentAlign(holder, key, align);
                // 分割线与内容区内距（编辑预览项里配置）
                if (blockConfig != null) {
                    View div = getBlockDivider(holder, key);
                    if (div != null) {
                        div.setVisibility(blockConfig.isHideDivider() ? View.GONE : View.VISIBLE);
                    }
                    applyBlockContentPadding(holder, key, blockConfig);
                }
            }
        }
        // 底部「AI按钮」区：没有内容的 AI 按钮集中显示
        if (!pendingButtons.isEmpty()) {
            holder.cardContent.addView(
                    createPendingButtonsArea(holder, history, pendingButtons, position));
        }
    }

    /** 单击快速切换：在当前组与最近使用的另一个组之间来回切换。 */
    void quickSwitchGroup(HistoryPOJO history, int position) {
        Settings s = Settings.getInstance(mContext);
        String current = history.getPreviewGroupId();
        String target = s.findQuickSwitchGroupId(current);
        if (target == null || target.equals(current)) {
            return;
        }
        history.setPreviewGroupId(target);
        ExternalDatabase.getInstance().updateHistoryPreviewGroup(history.getTimeStamp(), target);
        s.recordPreviewGroupUsed(target);
        notifyCardChanged(position);
        notifyGroupNameChanged();
    }

    /** 切换组后刷新工具栏组名（不经过 onPageSelected，需显式通知）。 */
    private void notifyGroupNameChanged() {
        if (mActivity instanceof HistoryCardActivity) {
            ((HistoryCardActivity) mActivity).refreshGroupName();
        }
    }

    /**
     * 弹出「指定语言」选择：设置该卡片显式指定的语言。
     * 选「自动」则清除指定，回到「跟随预览项组 → 文本识别」的推导链。
     * 语言分组、卡片渲染、TTS、音素评分都会随之一致变化。
     */
    void showLanguageDialog(HistoryPOJO history, int position) {
        final LanguageCatalog.Entry[] entries = LanguageCatalog.entries();
        final String[] names = new String[entries.length];
        for (int i = 0; i < entries.length; i++) {
            names[i] = entries[i].isUnspecified()
                    ? mContext.getString(R.string.str_language_follow_group)
                    : entries[i].displayName;
        }
        final String current = LanguageResolver.normalize(history.getLanguage());
        int checked = LanguageCatalog.indexOf(current);
        new AlertDialog.Builder(mActivity)
                .setTitle(R.string.str_set_card_language)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    dialog.dismiss();
                    String code = entries[which].iso2;
                    if (code.equals(current == null ? "" : current)) {
                        return;
                    }
                    history.setLanguage(code);
                    ExternalDatabase.getInstance()
                            .updateHistoryLanguage(history.getTimeStamp(), code);
                    notifyCardChanged(position);
                    if (mActivity instanceof HistoryCardActivity) {
                        ((HistoryCardActivity) mActivity).refreshCardLanguage();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 是否显示标题栏背景色（未配置时默认显示）。 */
    private boolean shouldShowTitleBarBackground(HistoryPOJO history, String sectionKey,
                                                 HistoryActionConfig config) {
        if (config != null) {
            return config.isShowTitleBarBackground();
        }
        if (sectionKey != null && sectionKey.startsWith("block_")) {
            String blockKey = sectionKey.substring("block_".length());
            HistoryPreviewBlockConfig bc = Settings.getInstance(mContext)
                    .getPreviewBlockConfig(history.getPreviewGroupId(), blockKey);
            return bc == null || bc.isShowTitleBarBackground();
        }
        return true;
    }

    /** 是否隐藏该区块/配置项的标题栏（勾选后标题栏隐藏、内容始终展开）。 */
    private boolean isHideTitleBar(HistoryPOJO history, String sectionKey, HistoryActionConfig config) {
        if (config != null) {
            return config.isHideTitleBar();
        }
        if (sectionKey != null && sectionKey.startsWith("block_")) {
            String blockKey = sectionKey.substring("block_".length());
            HistoryPreviewBlockConfig bc = Settings.getInstance(mContext)
                    .getPreviewBlockConfig(history.getPreviewGroupId(), blockKey);
            return bc != null && bc.isHideTitleBar();
        }
        return false;
    }

    /** 绑定一个区块/配置项的标题栏：所有项都有标题栏，点击可折叠/展开。 */
    private void bindSectionHeader(LinearLayout header,
                                   LinearLayout contentContainer, HistoryPOJO history,
                                   String sectionKey, int position,
                                   HistoryActionConfig config) {
        // 勾选了「隐藏标题栏」：不显示标题栏，内容始终展开
        if (isHideTitleBar(history, sectionKey, config)) {
            header.setVisibility(View.GONE);
            header.setOnClickListener(null);
            header.setOnTouchListener(null);
            contentContainer.setVisibility(View.VISIBLE);
            return;
        }
        header.setVisibility(View.VISIBLE);
        header.setPadding(dp(12), dp(8), dp(12), dp(8));
        // 所有标题栏统一高度，避免有按钮的比没按钮的高
        header.setMinimumHeight(dp(40));
        if (shouldShowTitleBarBackground(history, sectionKey, config)) {
            applyTitleBarBackground(mContext, header);
        } else {
            header.setBackgroundColor(0x00000000); // 不显示背景色，保持透明
        }
        boolean collapsed = isSectionCollapsed(history, sectionKey, config);
        // 整条标题栏可点击折叠/展开；点击按钮及周边一定范围时不折叠（按钮自己处理点击）
        header.setOnClickListener(v -> {
            toggleSectionCollapsed(history, sectionKey);
            // 就地更新折叠状态，避免 notifyDataSetChanged 重建页面导致滚动回顶部
            applySectionCollapsedStyle(header, contentContainer,
                    isSectionCollapsed(history, sectionKey, config));
        });
        header.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    && isNearTitleBarButton(header, event)) {
                return true; // 消费掉，避免触发折叠/展开
            }
            return false;
        });
        applySectionCollapsedStyle(header, contentContainer, collapsed);
    }

    /** 应用折叠/展开样式：内容显隐 + 标题/按钮文字淡色与加粗。 */
    private void applySectionCollapsedStyle(LinearLayout header,
                                            LinearLayout contentContainer, boolean collapsed) {
        contentContainer.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        int secondary = mContext.getResources().getColor(R.color.secondary_text);
        List<TextView> textViews = new ArrayList<>();
        collectTextViews(header, textViews);
        for (int i = 0; i < textViews.size(); i++) {
            TextView tv = textViews.get(i);
            if (i == 0) {
                // 标题文字：折叠时变淡不加粗，展开时恢复主题色加粗
                if (collapsed) {
                    int primary = resolveThemeColor(mContext, android.R.attr.colorPrimary);
                    tv.setTextColor((primary & 0x00FFFFFF) | 0x80000000);
                    tv.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
                } else {
                    tv.setTextColor(resolveThemeColor(mContext, android.R.attr.colorPrimary));
                    tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                }
            } else {
                // 右侧按钮：折叠时与标题一起变淡，展开时恢复
                tv.setTextColor(collapsed
                        ? (secondary & 0x00FFFFFF) | 0x80000000
                        : secondary);
            }
        }
    }

    /** 内容布局字符串 → TextView gravity。 */
    private static int alignGravity(String align) {
        if ("center".equals(align)) {
            return Gravity.CENTER;
        }
        if ("right".equals(align)) {
            return Gravity.END;
        }
        return Gravity.START;
    }

    /** 应用区块自定义标题名（未设置时保持默认标签）。 */
    private void applyBlockTitle(CardViewHolder holder, String key, String groupId) {
        HistoryPreviewBlockConfig cfg = Settings.getInstance(mContext)
                .getPreviewBlockConfig(groupId, key);
        if (cfg == null || TextUtils.isEmpty(cfg.getTitle())) {
            return;
        }
        String title = cfg.getTitle();
        if (Settings.PREVIEW_BLOCK_WORD.equals(key)) {
            holder.labelWord.setText(title);
        } else if (Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            holder.tvLabelSentence.setText(title);
        } else if (Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            holder.tvLabelDefinition.setText(title);
        } else if (Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            holder.tvLabelNote.setText(title);
        } else if (Settings.PREVIEW_BLOCK_URL.equals(key)) {
            holder.tvLabelUrl.setText(title);
        }
    }

    /** 应用区块内容布局（靠左/居中/靠右）。 */
    private void applyBlockContentAlign(CardViewHolder holder, String key, String align) {
        int gravity = alignGravity(align);
        if (Settings.PREVIEW_BLOCK_WORD.equals(key)) {
            holder.tvWord.setGravity(gravity);
        } else if (Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            holder.tvSentence.setGravity(gravity);
        } else if (Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            holder.tvDefinition.setGravity(gravity);
        } else if (Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            holder.tvNote.setGravity(gravity);
        } else if (Settings.PREVIEW_BLOCK_URL.equals(key)) {
            holder.tvUrl.setGravity(gravity);
            // 「更多视频」结果区跟随链接区块的对齐设置
            holder.tvUrlMore.setGravity(gravity);
        }
    }

    /** 获取区块底部分割线 View。 */
    private View getBlockDivider(CardViewHolder holder, String key) {
        if (Settings.PREVIEW_BLOCK_WORD.equals(key)) {
            return holder.divWord;
        }
        if (Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            return holder.divSentence;
        }
        if (Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            return holder.divDefinition;
        }
        if (Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            return holder.divNote;
        }
        if (Settings.PREVIEW_BLOCK_URL.equals(key)) {
            return holder.divUrl;
        }
        return null;
    }

    /** 按配置设置区块内容区的内距（dp → px），未配置则重置为 0。 */
    private void applyBlockContentPadding(CardViewHolder holder, String key,
                                          HistoryPreviewBlockConfig cfg) {
        LinearLayout content = getContentContainer(holder, key);
        if (content == null) {
            return;
        }
        float density = mContext.getResources().getDisplayMetrics().density;
        int top = Math.round((cfg != null ? cfg.getPaddingTop() : 0) * density);
        int bottom = Math.round((cfg != null ? cfg.getPaddingBottom() : 0) * density);
        int left = Math.round((cfg != null ? cfg.getPaddingLeft() : 0) * density);
        int right = Math.round((cfg != null ? cfg.getPaddingRight() : 0) * density);
        content.setPadding(left, top, right, bottom);
    }

    private LinearLayout getContentContainer(CardViewHolder holder, String key) {
        if (Settings.PREVIEW_BLOCK_WORD.equals(key)) {
            return holder.contentWord;
        }
        if (Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            return holder.contentSentence;
        }
        if (Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            return holder.contentDefinition;
        }
        if (Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            return holder.contentNote;
        }
        if (Settings.PREVIEW_BLOCK_URL.equals(key)) {
            return holder.contentUrl;
        }
        return null;
    }

    /** 递归收集容器内所有 TextView（标题 + 右侧按钮）。 */
    private static void collectTextViews(ViewGroup root, List<TextView> out) {
        if (root == null) {
            return;
        }
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof TextView) {
                out.add((TextView) child);
            } else if (child instanceof ViewGroup) {
                collectTextViews((ViewGroup) child, out);
            }
        }
    }

    /** 点击是否落在标题栏右侧按钮及其周边死区内（避免误触折叠/展开）。 */
    private static boolean isNearTitleBarButton(ViewGroup header, MotionEvent event) {
        int deadZone = Math.round(
                header.getContext().getResources().getDisplayMetrics().density * 16);
        for (int i = 0; i < header.getChildCount(); i++) {
            View child = header.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            // 跳过标题文字本身
            if (i == 0 && child instanceof TextView) {
                continue;
            }
            Rect rect = new Rect();
            child.getGlobalVisibleRect(rect);
            rect.inset(-deadZone, -deadZone);
            if (rect.contains((int) event.getRawX(), (int) event.getRawY())) {
                return true;
            }
        }
        return false;
    }

    /** 该区块/配置项是否处于折叠状态：默认状态与用户手动操作异或。 */
    private boolean isSectionCollapsed(HistoryPOJO history, String sectionKey,
                                       HistoryActionConfig config) {
        boolean defaultCollapsed;
        if (config != null) {
            // AI 按钮：默认折叠由配置决定
            defaultCollapsed = !config.isExpanded();
        } else if (sectionKey.startsWith("block_")) {
            // 预览区块：默认折叠由区块配置决定
            String blockKey = sectionKey.substring("block_".length());
            HistoryPreviewBlockConfig bc = Settings.getInstance(mContext)
                    .getPreviewBlockConfig(history.getPreviewGroupId(), blockKey);
            defaultCollapsed = bc != null && !bc.isExpanded();
        } else {
            defaultCollapsed = false;
        }
        boolean manual = mCollapsedKeys.contains(history.getTimeStamp() + "_" + sectionKey);
        return defaultCollapsed != manual;
    }

    private void toggleSectionCollapsed(HistoryPOJO history, String sectionKey) {
        String key = history.getTimeStamp() + "_" + sectionKey;
        if (mCollapsedKeys.contains(key)) {
            mCollapsedKeys.remove(key);
        } else {
            mCollapsedKeys.add(key);
        }
    }

    /** 标题栏背景：主题主色加低透明度，带按压反馈，与整体风格协调。 */
    private static void applyTitleBarBackground(Context context, View header) {
        int primary = resolveThemeColor(context, android.R.attr.colorPrimary);
        int normal = (primary & 0x00FFFFFF) | 0x14000000; // ~8% 主色
        int pressed = (primary & 0x00FFFFFF) | 0x2A000000; // ~16% 主色
        float radius = 4f * context.getResources().getDisplayMetrics().density;
        GradientDrawable normalDrawable = new GradientDrawable();
        normalDrawable.setColor(normal);
        normalDrawable.setCornerRadius(radius);
        GradientDrawable pressedDrawable = new GradientDrawable();
        pressedDrawable.setColor(pressed);
        pressedDrawable.setCornerRadius(radius);
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, pressedDrawable);
        sld.addState(new int[]{}, normalDrawable);
        header.setBackground(sld);
    }

    static int resolveThemeColor(Context context, int attr) {
        android.util.TypedValue tv = new android.util.TypedValue();
        if (context.getTheme().resolveAttribute(attr, tv, true)) {
            return tv.data;
        }
        return 0xFF000000;
    }

    /** 区块是否实际有内容（空区块不渲染）。 */
    private static boolean hasBlockContent(HistoryPOJO history, String key) {
        if (Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            return !TextUtils.isEmpty(history.getSentence());
        }
        if (Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            return !TextUtils.isEmpty(history.getNote());
        }
        if (Settings.PREVIEW_BLOCK_URL.equals(key)) {
            // 链接为空时，只要卡片有单词也渲染该区块：用于「更多视频」搜索视频词典
            return !TextUtils.isEmpty(history.getUrl()) || !TextUtils.isEmpty(history.getWord());
        }
        return true;
    }

    // ==================== 单个 AI 按钮配置项区块 ====================

    private View createConfigBlock(CardViewHolder holder, HistoryPOJO history,
                                   HistoryActionConfig config, int position) {
        View block = LayoutInflater.from(mContext)
                .inflate(R.layout.item_history_card_config, holder.cardContent, false);
        bindConfigBlock(block, holder, history, config, position);
        return block;
    }

    /** 底部「AI按钮」区：把没有内容的 AI 按钮集中成一行小按钮。 */
    private View createPendingButtonsArea(CardViewHolder holder, HistoryPOJO history,
                                          List<HistoryActionConfig> pendingButtons, int position) {
        View area = LayoutInflater.from(mContext)
                .inflate(R.layout.item_history_card_pending_buttons, holder.cardContent, false);
        FlowLayout container = area.findViewById(R.id.pending_buttons_container);
        for (HistoryActionConfig config : pendingButtons) {
            TextView btn = new TextView(mContext);
            btn.setText(config.getDisplayName());
            btn.setTextColor(0xFF727272); // secondary_text，低调不抢内容
            btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
            btn.setBackgroundResource(R.drawable.history_card_btn_subtle);
            btn.setPadding(dp(12), dp(4), dp(12), dp(4));
            FlowLayout.LayoutParams lp = new FlowLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v ->
                    onActionButtonClick(holder, history, config, position, btn));
            container.addView(btn);
        }
        return area;
    }

    /** 绑定一个 AI 按钮配置项区块的内容（标题栏/折叠由 applyPreviewOrder 统一处理）。 */
    private void bindConfigBlock(View block, CardViewHolder holder, HistoryPOJO history,
                                 HistoryActionConfig config, int position) {
        Map<String, String> results = parseAiActions(history.getAiActionsJson());
        String content = resolveEffectiveContent(results, config, history);
        String streamKey = history.getTimeStamp() + "_" + config.getId();
        boolean streaming = mStreamingActions.containsKey(streamKey);
        if (streaming) {
            // 流式生成中：显示已累积的内容
            content = mStreamingActions.get(streamKey);
        }

        TextView label = block.findViewById(R.id.config_label);
        TextView tv = block.findViewById(R.id.config_text);

        // 标题（与「例句」「释义」标题一致），无标题时退回按钮名
        String title = TextUtils.isEmpty(config.getTitle())
                ? config.getDisplayName() : config.getTitle();
        label.setText(title);
        setRichText(mContext, tv, content);
        // 按该按钮配置的「允许选择文本」决定生成的内容是否可长按选中
        tv.setTextIsSelectable(config != null && config.isSelectable());
        if (streaming) {
            // 记录流式区块的内容视图，供 onChunk 实时更新
            mStreamingTextViews.put(streamKey, tv);
            if (TextUtils.isEmpty(content)) {
                tv.setText(R.string.str_ai_querying);
            }
        } else {
            mStreamingTextViews.remove(streamKey);
        }
        // 勾选「追加」的区块：标题栏右侧显示「对话」按钮，支持追加对话
        setupChatControls(block, history, config, position);
    }

    /** 追加对话控件：勾选「追加」的区块标题栏右侧显示「对话」按钮，可多轮对话并把 AI 回复追加到内容区。 */
    private void setupChatControls(View block, HistoryPOJO history,
                                   HistoryActionConfig config, int position) {
        if (config.isHideTitleBar()) {
            return; // 标题栏隐藏，追加对话入口在标题栏上，直接不提供
        }
        TextView chatBtn = block.findViewById(R.id.config_btn_chat);
        View inputArea = block.findViewById(R.id.config_chat_input_area);
        TextView saveBtn = block.findViewById(R.id.config_btn_chat_save);
        if (chatBtn == null || inputArea == null || saveBtn == null) {
            return;
        }
        if (!config.isAppend()) {
            chatBtn.setVisibility(View.GONE);
            inputArea.setVisibility(View.GONE);
            saveBtn.setVisibility(View.GONE);
            return;
        }
        chatBtn.setVisibility(View.VISIBLE);
        final String chatKey = history.getTimeStamp() + "_" + config.getId();
        final boolean active = mChatActiveKeys.contains(chatKey);
        chatBtn.setText(active ? R.string.str_end_chat : R.string.str_chat);
        inputArea.setVisibility(active ? View.VISIBLE : View.GONE);
        // 保存对话按钮仅在对话期间显示
        saveBtn.setVisibility(active ? View.VISIBLE : View.GONE);

        final EditText input = block.findViewById(R.id.config_chat_input);
        final TextView sendBtn = block.findViewById(R.id.config_chat_send);
        chatBtn.setOnClickListener(v -> {
            if (mChatActiveKeys.contains(chatKey)) {
                mChatActiveKeys.remove(chatKey);
                chatBtn.setText(R.string.str_chat);
                inputArea.setVisibility(View.GONE);
                saveBtn.setVisibility(View.GONE);
                hideChatKeyboard();
            } else {
                mChatActiveKeys.add(chatKey);
                chatBtn.setText(R.string.str_end_chat);
                inputArea.setVisibility(View.VISIBLE);
                saveBtn.setVisibility(View.VISIBLE);
                // 区块处于折叠状态时先展开，确保内容区与输入区都可见
                String sectionKey = "config_" + config.getId();
                if (isSectionCollapsed(history, sectionKey, config)) {
                    toggleSectionCollapsed(history, sectionKey);
                    LinearLayout header = block.findViewById(R.id.config_header);
                    LinearLayout contentContainer = block.findViewById(R.id.config_content);
                    applySectionCollapsedStyle(header, contentContainer,
                            isSectionCollapsed(history, sectionKey, config));
                }
                // 聚焦输入框并弹出输入法
                if (input != null) {
                    showChatKeyboard(input);
                }
            }
        });
        saveBtn.setOnClickListener(v ->
                saveChatContent(block, history, config, chatKey, position));
        if (sendBtn != null) {
            sendBtn.setOnClickListener(v -> {
                String msg = input != null ? input.getText().toString().trim() : "";
                if (msg.isEmpty()) {
                    return;
                }
                sendChatMessage(block, history, config, chatKey, msg, input, sendBtn, position);
            });
        }
        // 视图重建后恢复本次会话已追加的内容
        restoreChatAppended(block, chatKey);
    }

    /** 聚焦输入框并弹出输入法。 */
    private void showChatKeyboard(View input) {
        input.requestFocus();
        input.post(() -> {
            InputMethodManager imm = (InputMethodManager)
                    mContext.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    /** 收起输入法。 */
    private void hideChatKeyboard() {
        View current = mActivity.getCurrentFocus();
        if (current != null) {
            InputMethodManager imm = (InputMethodManager)
                    mContext.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(current.getWindowToken(), 0);
            }
        }
    }

    /** 保存本次追加对话：把已有内容与追加的 Q/A（带 --- 分隔）合并写入该记录的 ai_actions，持久化到内容区。 */
    private void saveChatContent(View block, HistoryPOJO history, HistoryActionConfig config,
                                 String chatKey, int position) {
        List<String> chat = mChatHistory.get(chatKey);
        if (chat == null || chat.isEmpty()) {
            Toast.makeText(mContext, R.string.toast_no_chat_to_save, Toast.LENGTH_SHORT).show();
            return;
        }
        // 已有内容（AI 按钮生成的内容）
        Map<String, String> results = parseAiActions(history.getAiActionsJson());
        String content = resolveEffectiveContent(results, config, history);
        boolean hasExisting = content != null && !content.isEmpty();
        StringBuilder sb = new StringBuilder();
        if (hasExisting) {
            sb.append(content);
        }
        // 每轮问题前用 --- 分隔（问题用三级标题，问题与答案之间仅空行）
        for (int i = 0; i < chat.size(); i += 2) {
            String q = chat.get(i);
            String a = (i + 1 < chat.size()) ? chat.get(i + 1) : "";
            if (sb.length() > 0) {
                if (i == 0 && hasExisting) {
                    // 已有内容后：1 空行 + --- + 2 空行
                    sb.append("\n\n---\n\n\n");
                } else {
                    // 上一轮答案后：2 空行 + --- + 2 空行
                    sb.append("\n\n\n---\n\n\n");
                }
            }
            sb.append("### Q: ").append(q);
            if (!a.isEmpty()) {
                sb.append("\n\n").append(a);
            }
        }
        String merged = sb.toString().trim();
        if (!TextUtils.isEmpty(config.getShareKey())) {
            // 共享按钮：只写共享缓存，不在本卡片重复保存
            String shareKeyValue = "word".equals(config.getShareKey())
                    ? history.getWord() : history.getSentence();
            ExternalDatabase.getInstance()
                    .saveAiSharedContent(config.getId(), shareKeyValue, merged);
            // 清理本卡片 ai_actions 中该按钮的旧内容，确保始终走共享缓存
            Map<String, String> map = parseAiActions(history.getAiActionsJson());
            if (map.containsKey(config.getId())) {
                map.remove(config.getId());
                history.setAiActionsJson(new Gson().toJson(map));
                ExternalDatabase.getInstance()
                        .updateHistoryAiActions(history.getTimeStamp(), map);
            }
        } else {
            // 非共享按钮：写本卡片 ai_actions，内容区域随即显示合并后的完整内容
            ExternalDatabase.getInstance()
                    .updateHistoryAiAction(history.getTimeStamp(), config.getId(), merged);
            results.put(config.getId(), merged);
            history.setAiActionsJson(new Gson().toJson(results));
        }
        // 已合并保存，清空本次临时对话，避免下次保存重复
        mChatHistory.remove(chatKey);
        notifyCardChanged(position);
        Toast.makeText(mContext, R.string.toast_chat_saved, Toast.LENGTH_SHORT).show();
    }

    /** 发送一条追加对话消息：先追加用户问题，再流式调用 AI（携带多轮上下文），回复边生成边追加到内容区。 */
    private void sendChatMessage(View block, HistoryPOJO history, HistoryActionConfig config,
                                 String chatKey, String message,
                                 EditText input, TextView sendBtn, int position) {
        // 提示词为空：不调用 AI（即使点击对话发送也不调用）
        if (config == null || TextUtils.isEmpty(config.getPrompt())) {
            Toast.makeText(mContext, R.string.str_prompt_empty_no_ai, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AIServiceManager.getInstance().isReady()) {
            Toast.makeText(mContext, R.string.str_ai_not_configured, Toast.LENGTH_SHORT).show();
            return;
        }
        // 先追加用户问题到内容区
        appendChatLine(block, message, false);
        input.setText("");
        input.setEnabled(false);
        sendBtn.setEnabled(false);

        // 创建流式回复的占位视图，随输出逐步填充
        final TextView replyTv = appendChatStreamLine(block);
        final List<String> historySoFar = mChatHistory.get(chatKey);
        final StringBuilder acc = new StringBuilder();
        final Thread[] threadOut = new Thread[1];
        // UI 层超时兜底：请求长时间无结束回调时恢复输入框，避免永久禁用无法重试
        final Runnable timeoutRunnable = () -> {
            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                return;
            }
            input.setEnabled(true);
            sendBtn.setEnabled(true);
            LinearLayout content = block.findViewById(R.id.config_content);
            if (acc.length() == 0 && content != null && replyTv.getParent() != null) {
                content.removeView(replyTv);
            }
            Toast.makeText(mContext, R.string.str_ai_query_timeout, Toast.LENGTH_SHORT).show();
        };
        mUiHandler.postDelayed(timeoutRunnable, AI_STREAM_UI_TIMEOUT_MS);
        AIServiceManager.getInstance().chatStream(
                history.getWord(), history.getSentence(), config.getPrompt(),
                historySoFar, message,
                new LLMBackend.StreamCallback() {
                    @Override
                    public void onChunk(String delta) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            acc.append(delta);
                            setRichText(mContext, replyTv, acc.toString());
                        });
                    }

                    @Override
                    public void onComplete(String fullContent) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            mUiHandler.removeCallbacks(timeoutRunnable);
                            finishChatMessage(block, chatKey, message, fullContent, replyTv,
                                    input, sendBtn, position);
                        });
                    }

                    @Override
                    public void onError(IOException error) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            mUiHandler.removeCallbacks(timeoutRunnable);
                            input.setEnabled(true);
                            sendBtn.setEnabled(true);
                            LinearLayout content = block.findViewById(R.id.config_content);
                            if (acc.length() == 0 && content != null && replyTv.getParent() != null) {
                                content.removeView(replyTv);
                            }
                            Toast.makeText(mContext, R.string.str_ai_query_failed, Toast.LENGTH_SHORT).show();
                        });
                    }
                }, threadOut);
    }

    /** 在内容区末尾追加一个空的 AI 回复占位视图（流式输出逐步填充）。 */
    private TextView appendChatStreamLine(View block) {
        LinearLayout content = block.findViewById(R.id.config_content);
        TextView tv = new TextView(mContext);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setLineSpacing(3, 1f);
        tv.setTextIsSelectable(true);
        tv.setBackgroundResource(R.drawable.popup_content_background);
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        tv.setText(R.string.str_ai_querying);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        tv.setLayoutParams(lp);
        content.addView(tv);
        return tv;
    }

    /** 流式回复完成后收尾：加入对话历史并最终渲染，或处理失败/空回复。 */
    private void finishChatMessage(View block, String chatKey, String message, String reply,
                                   TextView replyTv, EditText input, TextView sendBtn, int position) {
        input.setEnabled(true);
        sendBtn.setEnabled(true);
        if (reply != null && !reply.isEmpty()) {
            List<String> list = mChatHistory.get(chatKey);
            if (list == null) {
                list = new ArrayList<>();
                mChatHistory.put(chatKey, list);
            }
            list.add(message);
            list.add(reply);
            if (replyTv.getParent() != null) {
                // 视图未被重建：最终渲染一次，避免流式中间态的 markdown 残留
                setRichText(mContext, replyTv, reply);
            } else {
                // 视图已被重建：刷新卡片，让内容区从对话历史恢复完整回复
                notifyCardChanged(position);
            }
        } else {
            LinearLayout content = block.findViewById(R.id.config_content);
            if (content != null && replyTv.getParent() != null) {
                content.removeView(replyTv);
            }
            Toast.makeText(mContext, R.string.str_ai_query_failed, Toast.LENGTH_SHORT).show();
        }
    }

    /** 在内容区末尾追加一行对话内容（问题前加分隔线，问题用三级标题，AI 回复用富文本渲染）。 */
    private void appendChatLine(View block, String text, boolean isAi) {
        LinearLayout content = block.findViewById(R.id.config_content);
        if (content == null) {
            return;
        }
        if (!isAi) {
            // 问题前追加 markdown 分隔符 ---，分隔不同轮次；问题与答案之间无分隔线
            TextView divider = new TextView(mContext);
            divider.setText("---");
            divider.setTextColor(mContext.getResources().getColor(R.color.secondary_text));
            divider.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            divider.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(6);
            dlp.bottomMargin = dp(2);
            divider.setLayoutParams(dlp);
            content.addView(divider);
        }
        TextView tv = new TextView(mContext);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setLineSpacing(3, 1f);
        tv.setTextIsSelectable(true);
        if (isAi) {
            setRichText(mContext, tv, text);
            tv.setBackgroundResource(R.drawable.popup_content_background);
            tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        } else {
            // 用户问题以 markdown 三级标题显示
            setRichText(mContext, tv, "### Q: " + text);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        tv.setLayoutParams(lp);
        content.addView(tv);
    }

    /** 视图重建后，根据对话历史恢复已追加到内容区的对话内容。 */
    private void restoreChatAppended(View block, String chatKey) {
        List<String> history = mChatHistory.get(chatKey);
        if (history == null) {
            return;
        }
        for (int i = 0; i < history.size(); i++) {
            boolean isAi = (i % 2) == 1;
            appendChatLine(block, history.get(i), isAi);
        }
    }

    private static HistoryActionConfig findConfig(List<HistoryActionConfig> configs, String id) {
        if (configs == null || id == null) {
            return null;
        }
        for (HistoryActionConfig config : configs) {
            if (id.equals(config.getId())) {
                return config;
            }
        }
        return null;
    }

    // ==================== AI 按钮生成/重新生成 ====================

    private void onActionButtonClick(CardViewHolder holder, HistoryPOJO history,
                                     HistoryActionConfig config, int position, TextView btn) {
        if (!btn.isEnabled() || config == null) {
            return;
        }
        // 启用了本地音素词典：手动点击先查本地音标，命中直接显示并写入数据库
        if (config.isPhonemeDictEnabled()) {
            String local = PhonemeActionResolver.localPhonemeContent(mContext, history, config);
            if (local != null) {
                PhonemeActionResolver.persistLocalPhonemeContent(history, config, local);
                notifyCardChanged(position);
                return;
            }
            // 本地音标未命中且提示词为空：即使点击也不调用 AI
            if (TextUtils.isEmpty(config.getPrompt())) {
                Toast.makeText(mContext, R.string.str_phoneme_not_found_no_prompt, Toast.LENGTH_SHORT).show();
                return;
            }
        } else if (TextUtils.isEmpty(config.getPrompt())) {
            // 提示词为空：不调用 AI
            Toast.makeText(mContext, R.string.str_prompt_empty_no_ai, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AIServiceManager.getInstance().isReady()) {
            Toast.makeText(mContext, R.string.str_ai_not_configured, Toast.LENGTH_SHORT).show();
            return;
        }
        btn.setEnabled(false);
        btn.setText(R.string.str_ai_querying);
        startStreamingAction(history, config, position);
    }

    /** 启动一次流式生成：标记流式中、强制展开、重建并逐步填充内容。 */
    private void startStreamingAction(HistoryPOJO history, HistoryActionConfig config, int position) {
        // 提示词为空（如只配置了本地音素词典但未命中音标）：不请求 AI
        if (config == null || TextUtils.isEmpty(config.getPrompt())) {
            return;
        }
        final String streamKey = history.getTimeStamp() + "_" + config.getId();
        // 标记为流式生成中：重建后即使无内容也提前成块，显示累积内容
        mStreamingActions.put(streamKey, "");
        // 触发生成后强制展开该配置区块（无论是否默认展开）
        forceExpandConfig(history, config);
        notifyCardChanged(position);
        // 重建后滚动到该按钮的内容区块，避免页面回到顶部
        scrollToStreamingBlock(streamKey);
        final StringBuilder acc = new StringBuilder();
        // UI 层超时兜底：请求长时间无结束回调时清理流式状态，恢复按钮，避免永久"查询中"
        final Runnable timeoutRunnable = () -> {
            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                return;
            }
            mStreamingActions.remove(streamKey);
            mStreamingTextViews.remove(streamKey);
            notifyCardChanged(position);
            Toast.makeText(mContext, R.string.str_ai_query_timeout, Toast.LENGTH_SHORT).show();
        };
        mUiHandler.postDelayed(timeoutRunnable, AI_STREAM_UI_TIMEOUT_MS);
        AIServiceManager.getInstance().generateWithPromptStream(
                history.getWord(), history.getSentence(), config.getPrompt(),
                new LLMBackend.StreamCallback() {
                    @Override
                    public void onChunk(String delta) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            acc.append(delta);
                            mStreamingActions.put(streamKey, acc.toString());
                            // 节流渲染：合并高频 chunk，避免主线程被 markdown 渲染占满
                            scheduleStreamRender(streamKey);
                        });
                    }

                    @Override
                    public void onComplete(String fullContent) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            mUiHandler.removeCallbacks(timeoutRunnable);
                            mStreamingActions.remove(streamKey);
                            TextView streamTv = mStreamingTextViews.remove(streamKey);
                            String result = (fullContent != null && !fullContent.isEmpty())
                                    ? fullContent : null;
                            if (result != null) {
                                if (!TextUtils.isEmpty(config.getShareKey())) {
                                    // 共享按钮：只写共享缓存，不在本卡片重复保存
                                    String shareKeyValue = "word".equals(config.getShareKey())
                                            ? history.getWord() : history.getSentence();
                                    ExternalDatabase.getInstance()
                                            .saveAiSharedContent(config.getId(), shareKeyValue, result);
                                    // 清理本卡片 ai_actions 中该按钮的旧内容，确保始终走共享缓存
                                    Map<String, String> map = parseAiActions(history.getAiActionsJson());
                                    if (map.containsKey(config.getId())) {
                                        map.remove(config.getId());
                                        history.setAiActionsJson(new Gson().toJson(map));
                                        ExternalDatabase.getInstance()
                                                .updateHistoryAiActions(history.getTimeStamp(), map);
                                    }
                                } else {
                                    // 非共享按钮：写本卡片 ai_actions，避免中途退出丢失
                                    ExternalDatabase.getInstance()
                                            .updateHistoryAiAction(history.getTimeStamp(),
                                                    config.getId(), result);
                                    Map<String, String> map = parseAiActions(history.getAiActionsJson());
                                    map.put(config.getId(), result);
                                    history.setAiActionsJson(new Gson().toJson(map));
                                }
                                // 就地最终渲染一次，不重建视图，保持当前滚动位置
                                if (streamTv != null && streamTv.getParent() != null) {
                                    setRichText(mContext, streamTv, result);
                                }
                            } else {
                                // 失败/空回复：重建，让配置回到底部按钮区
                                notifyCardChanged(position);
                                Toast.makeText(mContext, R.string.str_ai_query_failed,
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
                    }

                    @Override
                    public void onError(IOException error) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            mUiHandler.removeCallbacks(timeoutRunnable);
                            mStreamingActions.remove(streamKey);
                            mStreamingTextViews.remove(streamKey);
                            notifyCardChanged(position);
                            Toast.makeText(mContext, R.string.str_ai_query_failed,
                                    Toast.LENGTH_SHORT).show();
                        });
                    }
                }, new Thread[1]);
    }

    /** 流式渲染节流：合并高频 chunk，按固定间隔批量渲染，避免主线程被 markdown 渲染占满。 */
    private void scheduleStreamRender(final String streamKey) {
        if (Boolean.TRUE.equals(mStreamRenderPending.get(streamKey))) {
            return;
        }
        mStreamRenderPending.put(streamKey, Boolean.TRUE);
        mUiHandler.postDelayed(() -> {
            mStreamRenderPending.remove(streamKey);
            String text = mStreamingActions.get(streamKey);
            TextView tv = mStreamingTextViews.get(streamKey);
            if (text != null && tv != null && tv.getParent() != null) {
                setRichText(mContext, tv, text);
            }
        }, STREAM_RENDER_INTERVAL_MS);
    }

    /** 重建完成后滚动到指定流式内容区块，避免点击 AI 按钮后页面回到顶部。 */
    private void scrollToStreamingBlock(final String streamKey) {
        mUiHandler.postDelayed(() -> {
            TextView tv = mStreamingTextViews.get(streamKey);
            if (tv == null || tv.getParent() == null) {
                return;
            }
            NestedScrollView scrollView = findNestedScrollView(tv);
            if (scrollView == null) {
                return;
            }
            int top = relativeTop(tv, scrollView);
            scrollView.smoothScrollTo(0, Math.max(top - dp(8), 0));
        }, 120L);
    }

    private static NestedScrollView findNestedScrollView(View v) {
        View p = v;
        while (p != null) {
            if (p instanceof NestedScrollView) {
                return (NestedScrollView) p;
            }
            p = (View) p.getParent();
        }
        return null;
    }

    private static int relativeTop(View v, View ancestor) {
        int top = 0;
        View p = v;
        while (p != null && p != ancestor) {
            top += p.getTop();
            p = (View) p.getParent();
        }
        return top;
    }

    /** 卡片显示时触发：勾选了「首次自动获取」且尚未标记、且无内容的按钮自动生成内容（仅一次，无论成败）。 */
    void onCardShown(int position) {
        if (position < 0 || position >= mList.size()) {
            return;
        }
        HistoryPOJO history = mList.get(position);
        Settings s = Settings.getInstance(mContext);
        List<HistoryActionConfig> configs = s.getHistoryActionConfigs(history.getPreviewGroupId());
        if (configs.isEmpty()) {
            return;
        }
        long ts = history.getTimeStamp();
        Map<String, String> aiResults = parseAiActions(history.getAiActionsJson());
        for (HistoryActionConfig config : configs) {
            if (!config.isAutoFetch() || s.isAutoFetched(ts, config.getId())) {
                continue;
            }
            // 先标记已自动获取：无论本次是否成功，以后进入此卡片都不再自动获取
            s.markAutoFetched(ts, config.getId());
            // 已有内容则无需自动获取（含本地音素词典命中的音标）
            String content = resolveEffectiveContent(aiResults, config, history);
            if (content != null && !content.trim().isEmpty()) {
                continue;
            }
            // 提示词为空：本地资源未命中时不请求 AI
            if (TextUtils.isEmpty(config.getPrompt())) {
                continue;
            }
            // AI 未配置：静默跳过（已标记，不再重试），避免弹错误提示
            if (!AIServiceManager.getInstance().isReady()) {
                continue;
            }
            // 延迟到划卡动画结束后再启动，避免滑动时触发网络 + 重建造成的卡顿
            scheduleAutoFetch(history.getTimeStamp(), config, position);
        }
    }

    /** 延迟触发首次自动获取：等划卡动画结束、且仍停留在同一张卡片时再启动流式生成。 */
    private void scheduleAutoFetch(final long ts, final HistoryActionConfig config, final int position) {
        mUiHandler.postDelayed(() -> {
            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                return;
            }
            if (mList == null || position < 0 || position >= mList.size()) {
                return;
            }
            HistoryPOJO current = mList.get(position);
            if (current == null || current.getTimeStamp() != ts) {
                return; // 已滑到别的卡片，跳过旧卡片的自动获取
            }
            startStreamingAction(current, config, position);
        }, AUTO_FETCH_DELAY_MS);
    }

    /** 点击 AI 按钮后强制展开该配置区块（无论该配置是否默认展开）。 */
    private void forceExpandConfig(HistoryPOJO history, HistoryActionConfig config) {
        String collapseKey = history.getTimeStamp() + "_config_" + config.getId();
        if (config.isExpanded()) {
            // 默认展开：清除手动折叠，保持展开
            mCollapsedKeys.remove(collapseKey);
        } else {
            // 默认折叠：标记为手动展开，使其展开
            mCollapsedKeys.add(collapseKey);
        }
    }

    private static Map<String, String> parseAiActions(String json) {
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

    /**
     * 取某个按钮的显示内容：与卡片编辑页共用 {@link PhonemeActionResolver} 的解析逻辑。
     * 已持久化的内容（本地音标或 AI 内容）直接使用；无持久化内容时，
     * 仅当勾选了「首次进入自动获取内容」才自动查本地音标并写入卡片数据库。
     */
    private String resolveEffectiveContent(Map<String, String> results,
                                           HistoryActionConfig config, HistoryPOJO history) {
        return PhonemeActionResolver.resolveEffectiveContent(mContext, results, config, history);
    }

    /** AI释义按钮的显示名（按预览项组读取，可在预览项管理里改名）。 */
    private static String aiMeaningLabel(Context context, String groupId) {
        String name = Settings.getInstance(context).getAiMeaningName(groupId);
        return TextUtils.isEmpty(name) ? context.getString(R.string.str_ai_def_btn) : name;
    }

    /** AI 句中释义区块的标题（按预览项组读取，可在预览项管理里的 AI 释义编辑器中修改）。 */
    private static String definitionTitle(Context context, String groupId) {
        String title = Settings.getInstance(context).getAiMeaningTitle(groupId);
        return TextUtils.isEmpty(title)
                ? context.getString(R.string.str_ai_meaning) : title;
    }

    private int dp(int value) {
        return Math.round(mContext.getResources().getDisplayMetrics().density * value);
    }

    @Override
    public int getItemCount() {
        return mList == null ? 0 : mList.size();
    }

    /** 合并的 AI 释义按钮：已有 AI 释义则切换词典/AI；没有则先查询再显示。 */
    private void onAiButtonClick(CardViewHolder holder, int position) {
        HistoryPOJO history = mList.get(position);
        // 已有 AI 释义：切换显示词典释义 / AI 释义
        if (!TextUtils.isEmpty(history.getAiDefinition())) {
            boolean newUseAi = ExternalDatabase.getInstance().getWordReviewUseAi(history.getWord()) == 0;
            ExternalDatabase.getInstance().setWordReviewUseAi(history.getWord(), newUseAi ? 1 : 0);
            notifyCardChanged(position);
            return;
        }
        queryAiDefinition(holder, position, history);
    }

    /** 长按 AI 释义按钮：重新执行 AI 查询并更新 AI 释义。 */
    private boolean onAiButtonLongClick(CardViewHolder holder, int position) {
        HistoryPOJO history = mList.get(position);
        queryAiDefinition(holder, position, history);
        return true;
    }

    /** 执行 AI 句中释义查询，成功后保存并显示（切到 AI 释义）。 */
    private void queryAiDefinition(CardViewHolder holder, int position, HistoryPOJO history) {
        long ts = history.getTimeStamp();
        if (mAiLoading.contains(ts)) {
            return;
        }
        if (!AIServiceManager.getInstance().isReady()) {
            Toast.makeText(mContext, R.string.str_ai_not_configured, Toast.LENGTH_SHORT).show();
            return;
        }
        mAiLoading.add(ts);
        holder.setAiLoading(true);
        // 流式占位：先显示"查询中…"，随输出逐步填充
        holder.tvAiResult.setText(R.string.str_ai_querying);
        holder.tvAiResult.setVisibility(View.VISIBLE);
        final StringBuilder acc = new StringBuilder();
        // UI 层超时兜底：请求长时间无结束回调时清理 mAiLoading，避免后续点击永久无反应
        final Runnable timeoutRunnable = () -> {
            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                return;
            }
            if (mAiLoading.remove(ts)) {
                if (holder.mBoundTimestamp == ts && holder.itemView.getParent() != null) {
                    holder.setAiLoading(false);
                    holder.showAiError();
                }
                Toast.makeText(mContext, R.string.str_ai_query_timeout, Toast.LENGTH_SHORT).show();
            }
        };
        mUiHandler.postDelayed(timeoutRunnable, AI_STREAM_UI_TIMEOUT_MS);
        // 按预览项组取 AI 释义提示词，避免不同组共享同一提示词
        String prompt = Settings.getInstance(mContext)
                .getAiContextualSystemPrompt(history.getPreviewGroupId());
        AIServiceManager.getInstance().contextualMeaningStream(
                history.getWord(), history.getSentence(), prompt,
                new LLMBackend.StreamCallback() {
                    @Override
                    public void onChunk(String delta) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            // holder 已被复用到别的卡片时不写入，等 onComplete 重建恢复
                            if (holder.mBoundTimestamp != ts) {
                                return;
                            }
                            acc.append(delta);
                            holder.tvAiResult.setText(acc.toString());
                            holder.tvAiResult.setVisibility(View.VISIBLE);
                        });
                    }

                    @Override
                    public void onComplete(String fullContent) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            mUiHandler.removeCallbacks(timeoutRunnable);
                            mAiLoading.remove(ts);
                            if (fullContent != null && !fullContent.isEmpty()) {
                                String clean = stripLabels(fullContent);
                                history.setAiDefinition(clean);
                                ExternalDatabase.getInstance().updateHistoryAiDefinition(ts, clean);
                                // 更新后切到 AI 释义显示
                                ExternalDatabase.getInstance().setWordReviewUseAi(history.getWord(), 1);
                                if (holder.mBoundTimestamp == ts && holder.itemView.getParent() != null) {
                                    holder.showAiDefinition(clean);
                                } else {
                                    notifyCardChanged(position);
                                }
                            } else {
                                // 卡片仍在该位置时才更新界面
                                if (holder.mBoundTimestamp == ts && holder.itemView.getParent() != null) {
                                    holder.setAiLoading(false);
                                    holder.showAiError();
                                }
                            }
                        });
                    }

                    @Override
                    public void onError(IOException error) {
                        mActivity.runOnUiThread(() -> {
                            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                                return;
                            }
                            mUiHandler.removeCallbacks(timeoutRunnable);
                            mAiLoading.remove(ts);
                            if (holder.mBoundTimestamp == ts && holder.itemView.getParent() != null) {
                                holder.setAiLoading(false);
                                holder.showAiError();
                            }
                        });
                    }
                }, new Thread[1]);
    }

    /** 显示/隐藏例句翻译；无翻译时先调用翻译接口再显示。 */
    private void onToggleTranslation(CardViewHolder holder, int position) {
        HistoryPOJO history = mList.get(position);
        // 正在显示 -> 隐藏
        if (holder.tvTranslation.getVisibility() == View.VISIBLE) {
            holder.setTranslationVisible(false, null);
            return;
        }
        String sentence = history.getSentence();
        // 1) 该记录自己的翻译
        String translation = history.getTranslation();
        // 2) 没有则按例句查共享缓存，命中后回填到记录，其它同句卡片也受益
        if (TextUtils.isEmpty(translation) && !TextUtils.isEmpty(sentence)) {
            translation = ExternalDatabase.getInstance().getSentenceTranslation(sentence);
            if (!TextUtils.isEmpty(translation)) {
                history.setTranslation(translation);
                ExternalDatabase.getInstance().updateHistoryTranslation(history.getTimeStamp(), translation);
            }
        }
        if (!TextUtils.isEmpty(translation)) {
            holder.setTranslationVisible(true, translation);
            return;
        }
        // 3) 无翻译，先翻译再显示，并写入共享缓存
        holder.setTranslationLoading(true);
        new Thread(() -> {
            String result = null;
            try {
                int index = Settings.getInstance(mContext).getTranslatorCheckedIndex();
                result = new TranslateBuilder(index).translate(sentence);
            } catch (Exception e) {
                result = null;
            }
            final String finalResult = result;
            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                return;
            }
            mActivity.runOnUiThread(() -> {
                holder.setTranslationLoading(false);
                if (finalResult != null && !finalResult.isEmpty()) {
                    history.setTranslation(finalResult);
                    ExternalDatabase.getInstance().updateHistoryTranslation(history.getTimeStamp(), finalResult);
                    // 共享：按例句缓存，同句其它卡片直接复用
                    ExternalDatabase.getInstance().saveSentenceTranslation(sentence, finalResult);
                    holder.setTranslationVisible(true, finalResult);
                } else {
                    Toast.makeText(mContext, R.string.str_translate_failed, Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    /**
     * 去掉 AI 返回内容中的「词性：」「母语释义：」「中文释义：」等标签，只保留内容本身。
     */
    private static String stripLabels(String aiResult) {
        if (aiResult == null) {
            return "";
        }
        String[] lines = aiResult.split("\n");
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String t = line.trim();
            int idx = indexOfFirstColon(t);
            if (idx >= 0 && idx <= 8) {
                t = t.substring(idx + 1).trim();
            }
            if (!t.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append(t);
            }
        }
        return sb.toString();
    }

    private static int indexOfFirstColon(String s) {
        int i1 = s.indexOf('：');
        int i2 = s.indexOf(':');
        if (i1 < 0) {
            return i2;
        }
        if (i2 < 0) {
            return i1;
        }
        return Math.min(i1, i2);
    }

    // ==================== 链接显示与点击 ====================

    // 只匹配可打印 ASCII，避免吞掉 URL 后面紧跟的中文/全角标点/emoji（那些不是链接却可被点开）
    private static final Pattern URL_PATTERN = Pattern.compile("https?://[\\x21-\\x7E]+");
    private static final Pattern INTENT_PATTERN = Pattern.compile("intent:#Intent;[\\x21-\\x7E]+");

    /** 笔记：渲染 HTML，并把其中的链接（&lt;a&gt; 或纯文本 URL/intent）变为可点击。 */
    static void bindNote(View section, TextView label, TextView tv, Context context, String note) {
        boolean has = !TextUtils.isEmpty(note);
        section.setVisibility(has ? View.VISIBLE : View.GONE);
        label.setVisibility(has ? View.VISIBLE : View.GONE);
        tv.setVisibility(has ? View.VISIBLE : View.GONE);
        if (!has) {
            return;
        }
        CharSequence base = Html.fromHtml(note, Html.FROM_HTML_MODE_LEGACY);
        makeLinksClickable(tv, context, base);
    }

    /** 链接：显示 from &lt;i&gt;域名&lt;/i&gt; / 打开，点击打开；B 站视频链接才是「打开视频」。 */
    static void bindUrl(View section, TextView label, TextView tv, Context context, String url) {
        boolean has = !TextUtils.isEmpty(url);
        section.setVisibility(has ? View.VISIBLE : View.GONE);
        label.setVisibility(has ? View.VISIBLE : View.GONE);
        tv.setVisibility(has ? View.VISIBLE : View.GONE);
        if (!has) {
            return;
        }
        String escapedUrl = url.replace("&", "&amp;").replace("\"", "&quot;")
                .replace("<", "&lt;").replace(">", "&gt;");
        String html;
        if (isBilibiliVideoLink(url)) {
            // B 站视频链接：只显示「打开视频」
            html = "<a href=\"" + escapedUrl + "\">"
                    + context.getString(R.string.str_jump_to_source) + "</a>";
        } else {
            // 其他链接：保留「来自 域名 打开链接」，同一行显示
            String domain = extractDomain(context, url);
            html = context.getString(R.string.str_url_from) + " <i>" + domain + "</i> "
                    + "<a href=\"" + escapedUrl + "\">"
                    + context.getString(R.string.str_open_link) + "</a>";
        }
        makeLinksClickable(tv, context, Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY));
    }

    // ==================== 视频词典：链接标题栏「更多视频」 ====================

    /** 解析 B 站视频链接；不是 B 站视频链接返回 null。 */
    private static com.bilibili.pure.ui.player.BiliVideoRef biliRefOf(String url) {
        if (TextUtils.isEmpty(url)) {
            return null;
        }
        try {
            return com.bilibili.pure.ui.player.BiliUrlParser.INSTANCE.parse(Uri.parse(url));
        } catch (Exception e) {
            return null;
        }
    }

    /** 从链接里取 bvid；不是 B 站视频链接返回 null。 */
    private static String bvidOf(String url) {
        com.bilibili.pure.ui.player.BiliVideoRef ref = biliRefOf(url);
        return ref == null ? null : ref.getBvid();
    }

    /** 去掉与卡片自身链接重复的命中（同一视频、同一时间点或同一句）。 */
    static List<SubtitleWordHit> removeCardOwnLink(
            List<SubtitleWordHit> hits, String cardBvid, long cardFromMs, String cardSentence) {
        List<SubtitleWordHit> result = new ArrayList<>();
        for (SubtitleWordHit hit : hits) {
            if (cardBvid.equals(hit.getBvid())) {
                boolean sameTime = cardFromMs >= 0 && Math.abs(hit.getFromMs() - cardFromMs) < 1000;
                boolean sameSentence = !cardSentence.isEmpty()
                        && cardSentence.equals(hit.getSentence().trim());
                if (sameTime || sameSentence) {
                    continue;
                }
            }
            result.add(hit);
        }
        return result;
    }

    /** 恢复「更多视频」按钮与结果区的状态（卡片回收/刷新后仍保持展开）。 */
    private void bindMoreVideos(CardViewHolder holder, HistoryPOJO history) {
        Settings settings = Settings.getInstance(mContext);
        HistoryPreviewBlockConfig urlCfg = settings.getPreviewBlockConfig(
                holder.mGroupId, Settings.PREVIEW_BLOCK_URL);
        boolean auto = urlCfg != null && urlCfg.isAutoSearchVideoDict();
        String word = history.getWord();
        long ts = history.getTimeStamp();
        boolean hasUrl = !TextUtils.isEmpty(history.getUrl());

        if (auto) {
            // 自动搜索模式：不显示「更多视频」按钮，进卡片即搜索并展示
            holder.btnMoreVideos.setVisibility(View.GONE);
            if (TextUtils.isEmpty(word)) {
                holder.tvUrlMore.setVisibility(View.GONE);
                return;
            }
            List<SubtitleWordHit> hits = mMoreVideoResults.get(ts);
            if (hits == null) {
                holder.tvUrlMore.setVisibility(View.GONE);
                startMoreVideosSearch(holder, history, ts, word, bvidOf(history.getUrl()), true, hasUrl);
            } else {
                applyAutoMoreVideos(holder, ts, hits, hasUrl);
            }
            return;
        }

        // 即使链接没有内容，只要卡片有单词就允许搜索视频词典
        boolean canSearch = !TextUtils.isEmpty(word);
        holder.btnMoreVideos.setVisibility(canSearch ? View.VISIBLE : View.GONE);
        if (!canSearch) {
            holder.tvUrlMore.setVisibility(View.GONE);
            return;
        }
        if (!hasUrl) {
            // 没有链接时链接区块本来会被隐藏，这里显示出来承载「更多视频」按钮与结果
            holder.urlSection.setVisibility(View.VISIBLE);
            holder.tvLabelUrl.setVisibility(View.VISIBLE);
            holder.tvUrl.setVisibility(View.GONE);
        }
        if (!mMoreVideoExpanded.contains(ts)) {
            holder.tvUrlMore.setVisibility(View.GONE);
            return;
        }
        List<SubtitleWordHit> hits = mMoreVideoResults.get(ts);
        if (hits == null) {
            holder.tvUrlMore.setText(R.string.str_more_videos_searching);
            holder.tvUrlMore.setVisibility(View.VISIBLE);
        } else {
            renderMoreVideos(holder.tvUrlMore, hits, mMoreVideoNoIndex.contains(ts));
        }
    }

    /** 点击「更多视频」：展开/收起，或在其他视频的字幕里搜索该单词。 */
    private void onMoreVideosClick(CardViewHolder holder, int position) {
        if (position < 0 || position >= mList.size()) {
            return;
        }
        HistoryPOJO history = mList.get(position);
        final long ts = history.getTimeStamp();
        final String word = history.getWord();
        final String bvid = bvidOf(history.getUrl());
        if (TextUtils.isEmpty(word)) {
            return;
        }

        if (mMoreVideoExpanded.contains(ts)) {
            mMoreVideoExpanded.remove(ts);
            holder.tvUrlMore.setVisibility(View.GONE);
            return;
        }
        mMoreVideoExpanded.add(ts);
        if (mMoreVideoResults.containsKey(ts)) {
            renderMoreVideos(holder.tvUrlMore, mMoreVideoResults.get(ts), mMoreVideoNoIndex.contains(ts));
            return;
        }
        holder.tvUrlMore.setText(R.string.str_more_videos_searching);
        holder.tvUrlMore.setVisibility(View.VISIBLE);
        startMoreVideosSearch(holder, history, ts, word, bvid, false,
                !TextUtils.isEmpty(history.getUrl()));
    }

    /** 后台搜索视频词典；结果回来后按模式（自动 / 点按钮展开）展示。 */
    private void startMoreVideosSearch(CardViewHolder holder, HistoryPOJO history, long ts,
                                       String word, String bvid, boolean auto, boolean hasUrl) {
        if (!mMoreVideoLoading.add(ts)) {
            return;
        }
        com.bilibili.pure.ui.player.BiliVideoRef ref = biliRefOf(history.getUrl());
        final long cardFromMs = ref == null || ref.getStartMs() == null ? -1L : ref.getStartMs();
        final String cardSentence = history.getSentence() == null ? "" : history.getSentence().trim();
        final String excludeBvid = bvid == null ? "" : bvid;

        new Thread(() -> {
            List<SubtitleWordHit> hits = new ArrayList<>();
            boolean noIndex = false;
            try {
                ExternalDatabase db = ExternalDatabase.getInstance();
                noIndex = db.getSubtitleIndexFingerprints().isEmpty();
                // 先找其它视频；只有本视频建过索引时，退回显示本视频里的句子，
                // 否则「更多视频」在只有一个视频的词典里永远搜不到东西。
                // 检索内部是「粗筛词元 + 整句精筛」，全部候选都会参与精筛。
                hits = dedupeMoreVideoHits(
                        SubtitleWordSearch.INSTANCE.search(mContext, word, excludeBvid, 50));
                if (hits.isEmpty()) {
                    hits = dedupeMoreVideoHits(
                            SubtitleWordSearch.INSTANCE.search(mContext, word, null, 50));
                }
                // 不要与卡片自身的链接重复（同一视频同一时间点/同一句）
                hits = removeCardOwnLink(hits, excludeBvid, cardFromMs, cardSentence);
            } catch (Exception e) {
                noIndex = false;
            }
            final List<SubtitleWordHit> finalHits = hits;
            final boolean finalNoIndex = noIndex;
            mUiHandler.post(() -> {
                mMoreVideoLoading.remove(ts);
                mMoreVideoResults.put(ts, finalHits);
                if (finalNoIndex) {
                    mMoreVideoNoIndex.add(ts);
                } else {
                    mMoreVideoNoIndex.remove(ts);
                }
                if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                    return;
                }
                if (holder.mBoundTimestamp != ts) {
                    return;
                }
                if (auto) {
                    applyAutoMoreVideos(holder, ts, finalHits, hasUrl);
                } else if (mMoreVideoExpanded.contains(ts)) {
                    renderMoreVideos(holder.tvUrlMore, finalHits, finalNoIndex);
                }
            });
        }, "more-videos-search").start();
    }

    /**
     * 自动搜索模式的结果落位：有命中就显示（没有链接时区块也照常显示），
     * 词典没有命中的内容且链接也不存在时，整个链接区块不显示。
     */
    private void applyAutoMoreVideos(CardViewHolder holder, long ts,
                                     List<SubtitleWordHit> hits, boolean hasUrl) {
        if (hits.isEmpty()) {
            holder.tvUrlMore.setVisibility(View.GONE);
            holder.urlSection.setVisibility(hasUrl ? View.VISIBLE : View.GONE);
            holder.tvLabelUrl.setVisibility(hasUrl ? View.VISIBLE : View.GONE);
            holder.tvUrl.setVisibility(hasUrl ? View.VISIBLE : View.GONE);
            return;
        }
        holder.urlSection.setVisibility(View.VISIBLE);
        holder.tvLabelUrl.setVisibility(View.VISIBLE);
        renderMoreVideos(holder.tvUrlMore, hits, mMoreVideoNoIndex.contains(ts));
    }

    /** 同一句可能因多个词元命中而重复，按 (bvid, cid, 起始时间) 去重。 */
    static List<SubtitleWordHit> dedupeMoreVideoHits(List<SubtitleWordHit> hits) {
        List<SubtitleWordHit> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (SubtitleWordHit hit : hits) {
            String key = hit.getBvid() + "|" + hit.getCid() + "|" + hit.getFromMs();
            if (seen.add(key)) {
                result.add(hit);
            }
        }
        return result;
    }

    /** 每行一个链接，链接文字为匹配到的字幕句子（过长省略），点击定位到该句。 */
    private void renderMoreVideos(TextView tv, List<SubtitleWordHit> hits, boolean noIndex) {
        if (hits.isEmpty()) {
            if (noIndex) {
                // 还没建索引时给一句可操作的提示；有索引但没命中则不显示任何内容
                tv.setText(R.string.str_more_videos_no_index);
                tv.setVisibility(View.VISIBLE);
            } else {
                tv.setText("");
                tv.setVisibility(View.GONE);
            }
            return;
        }
        StringBuilder html = new StringBuilder();
        for (SubtitleWordHit hit : hits) {
            String link = com.bilibili.pure.ui.player.BiliUrlParser.INSTANCE
                    .buildCidLink(hit.getBvid(), hit.getCid(), hit.getFromMs());
            if (html.length() > 0) {
                html.append("<br/>");
            }
            html.append("<a href=\"").append(escapeHtml(link)).append("\">")
                    .append(escapeHtml(ellipsizeSentence(hit.getSentence()))).append("</a>");
        }
        makeLinksClickable(tv, mContext, Html.fromHtml(html.toString(), Html.FROM_HTML_MODE_LEGACY));
        tv.setVisibility(View.VISIBLE);
    }

    static String ellipsizeSentence(String sentence) {
        if (sentence == null) {
            return "";
        }
        String text = sentence.trim().replace('\n', ' ');
        return text.length() <= 40 ? text : text.substring(0, 40) + "…";
    }

    private static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** 纯文本区块按「允许选择文本」配置决定是否可长按选择文本。 */
    private static void applyBlockSelectable(TextView tv, HistoryPreviewBlockConfig cfg) {
        tv.setTextIsSelectable(cfg != null && cfg.isSelectable());
    }

    /** 例句：单击单词跳转到同例句下查询过该单词的卡片；保留长按选择能力。 */
    private void bindSentenceJump(CardViewHolder holder, HistoryPOJO history) {
        HistoryPreviewBlockConfig sentenceCfg = Settings.getInstance(mContext)
                .getPreviewBlockConfig(history.getPreviewGroupId(), Settings.PREVIEW_BLOCK_SENTENCE);
        TextView tv = holder.tvSentence;
        // 先重置选择态（卡片回收复用后内部选择状态残留）
        tv.setTextIsSelectable(false);
        bindSentenceWithJump(tv, history, history.getSentence(), sentenceCfg);
        applyBlockSelectable(tv, sentenceCfg);
        // setTextIsSelectable 会重置 MovementMethod，这里按是否可跳转统一恢复 LinkMovementMethod，
        // 保证 ClickableSpan 可点击（长按选择由 TextView 内部处理，不受影响）
        if (hasJumpableWords(history.getSentence())) {
            tv.setMovementMethod(LinkMovementMethod.getInstance());
        }
    }

    // ==================== 例句「句子分析」 ====================

    /** 绑定例句区块标题栏的「句子分析/原句」切换按钮；分析模式下渲染 AI 标注版例句。 */
    private void bindSentenceAnalysisButton(CardViewHolder holder, HistoryPOJO history, int position) {
        TextView btn = holder.btnSentenceAnalysis;
        if (btn == null) {
            return;
        }
        long ts = history.getTimeStamp();
        String sentence = history.getSentence();
        HistoryPreviewBlockConfig sentenceCfg = Settings.getInstance(mContext)
                .getPreviewBlockConfig(history.getPreviewGroupId(), Settings.PREVIEW_BLOCK_SENTENCE);
        boolean enabled = sentenceCfg != null && sentenceCfg.isSentenceAnalysis()
                && !TextUtils.isEmpty(sentence)
                && isSupportedAnalysisGroup(history.getPreviewGroupId());
        if (!enabled) {
            btn.setVisibility(View.GONE);
            // 组切换/配置变更后自动回退原句
            mAnalysisCards.remove(ts);
            return;
        }
        btn.setVisibility(View.VISIBLE);
        final boolean analysisMode = mAnalysisCards.contains(ts);
        btn.setText(analysisMode ? R.string.str_original_sentence : R.string.str_sentence_analysis);
        btn.setOnClickListener(v -> {
            if (analysisMode) {
                mAnalysisCards.remove(ts);
                notifyCardChanged(position);
            } else if (!mAnalysisLoading.contains(ts)) {
                mAnalysisCards.add(ts);
                notifyCardChanged(position);
            }
        });
        if (analysisMode) {
            bindSentenceAnalysisContent(holder, history);
        }
    }

    /** 分析模式下渲染例句内容：优先共享缓存，未命中则显示「分析中…」并发起请求。 */
    private void bindSentenceAnalysisContent(CardViewHolder holder, HistoryPOJO history) {
        long ts = history.getTimeStamp();
        String sentence = history.getSentence();
        TextView tv = holder.tvSentence;
        if (TextUtils.isEmpty(sentence)) {
            tv.setText("");
            return;
        }
        final String shareId = sentenceAnalysisShareId(history.getPreviewGroupId());
        String json = ExternalDatabase.getInstance().getAiSharedContent(shareId, sentence);
        if (!TextUtils.isEmpty(json)) {
            List<SentenceSegment> segments = parseAnalysisSegments(json);
            if (segments != null) {
                // 先关闭选择模式再设置文本，最后设 LinkMovementMethod，
                // 避免 setTextIsSelectable(false) 在已进入过选择模式时把 movement 清掉
                tv.setTextIsSelectable(false);
                tv.setText(buildAnalysisSpannable(sentence, segments));
                tv.setMovementMethod(LinkMovementMethod.getInstance());
                return;
            }
            // 坏缓存：删除，避免反复命中
            ExternalDatabase.getInstance().deleteAiSharedContent(shareId, sentence);
        }
        tv.setTextIsSelectable(false);
        tv.setText(R.string.str_sentence_analysis_loading);
        tv.setMovementMethod(null);
        if (!mAnalysisLoading.contains(ts)) {
            startSentenceAnalysis(holder, history);
        }
    }

    /** 后台线程调用 AI 获取句子分析 JSON，成功后写入共享缓存并渲染。 */
    private void startSentenceAnalysis(CardViewHolder holder, HistoryPOJO history) {
        final long ts = history.getTimeStamp();
        final String sentence = history.getSentence();
        final String shareId = sentenceAnalysisShareId(history.getPreviewGroupId());
        final String prompt = sentenceAnalysisPrompt(history.getPreviewGroupId());
        if (!AIServiceManager.getInstance().isReady()) {
            Toast.makeText(mContext, R.string.str_ai_not_configured, Toast.LENGTH_SHORT).show();
            mAnalysisCards.remove(ts);
            int pos = findPositionByTimestamp(ts);
            if (pos >= 0) {
                notifyCardChanged(pos);
            }
            return;
        }
        mAnalysisLoading.add(ts);
        Thread thread = new Thread(() -> {
            String result;
            try {
                result = AIServiceManager.getInstance()
                        .generateWithPrompt("", sentence, prompt);
            } catch (Exception e) {
                result = null;
            }
            final String finalResult = result;
            if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                return;
            }
            mActivity.runOnUiThread(() -> {
                mAnalysisLoading.remove(ts);
                if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                    return;
                }
                if (!mAnalysisCards.contains(ts)) {
                    return; // 已切回原句，丢弃结果
                }
                if (finalResult == null || finalResult.trim().isEmpty()) {
                    failAnalysis(ts, R.string.str_ai_query_failed);
                    return;
                }
                List<SentenceSegment> segments = parseAnalysisSegments(finalResult);
                if (segments == null) {
                    // 解析失败：删除坏缓存，回退原句
                    ExternalDatabase.getInstance()
                            .deleteAiSharedContent(shareId, sentence);
                    failAnalysis(ts, R.string.str_sentence_analysis_failed);
                    return;
                }
                ExternalDatabase.getInstance()
                        .saveAiSharedContent(shareId, sentence, finalResult);
                if (holder.mBoundTimestamp == ts && holder.itemView.getParent() != null) {
                    TextView tv = holder.tvSentence;
                    // 先关闭选择模式再设置文本，最后设 LinkMovementMethod，保证可点击
                    tv.setTextIsSelectable(false);
                    tv.setText(buildAnalysisSpannable(sentence, segments));
                    tv.setMovementMethod(LinkMovementMethod.getInstance());
                } else {
                    int pos = findPositionByTimestamp(ts);
                    if (pos >= 0) {
                        notifyCardChanged(pos);
                    }
                }
            });
        });
        thread.start();
    }

    /** 分析失败：关闭分析模式并回退原句。 */
    private void failAnalysis(long ts, int msgRes) {
        mAnalysisCards.remove(ts);
        Toast.makeText(mContext, msgRes, Toast.LENGTH_SHORT).show();
        int pos = findPositionByTimestamp(ts);
        if (pos >= 0) {
            notifyCardChanged(pos);
        }
    }

    /**
     * 解析 AI 返回的句子分析 JSON。只做结构校验（合法的 segments 数组），
     * 不再强制 text 拼接与原句逐字符一致——渲染时以原句为基准重建文本并映射区间，
     * AI 分词的空格误差不会导致整句分析失败。
     */
    private static List<SentenceSegment> parseAnalysisSegments(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        String cleaned = stripJsonFences(json);
        try {
            AnalysisJson parsed = new Gson().fromJson(cleaned, AnalysisJson.class);
            if (parsed == null || parsed.segments == null || parsed.segments.isEmpty()) {
                return null;
            }
            List<SentenceSegment> result = new ArrayList<>();
            for (SentenceSegment seg : parsed.segments) {
                if (seg == null) {
                    continue;
                }
                // 过滤掉 text 为空的非 sep 段（无法匹配原句）
                if (!"sep".equals(seg.type)
                        && (seg.text == null || seg.text.trim().isEmpty())) {
                    continue;
                }
                result.add(seg);
            }
            return result.isEmpty() ? null : result;
        } catch (Exception e) {
            return null;
        }
    }

    /** 去掉 AI 返回内容中的 Markdown 代码块围栏，并截取首 { 到末 }。 */
    private static String stripJsonFences(String s) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        if (s.startsWith("```")) {
            int nl = s.indexOf('\n');
            if (nl >= 0) {
                s = s.substring(nl + 1);
            }
            int last = s.lastIndexOf("```");
            if (last >= 0) {
                s = s.substring(0, last);
            }
            s = s.trim();
        }
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return s.substring(start, end + 1);
        }
        return s;
    }

    /** 压缩所有空白后比较，用于校验 AI 分段与原句一致。 */
    private static String compact(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "").trim();
    }

    /**
     * 以原句为基准重建带标注的文本：把每个分析片段映射到原句的字符区间，
     * 应用颜色/粗体/下划线/括号/停顿符号。直接以原句原文显示，保留原句空格与标点，
     * 避免 AI 分词的空格误差导致单词粘连。
     */
    private CharSequence buildAnalysisSpannable(String sentence, List<SentenceSegment> segments) {
        int n = segments.size();
        int[] s = new int[n];
        int[] e = new int[n];
        java.util.Arrays.fill(s, -1);
        int cursor = 0;
        for (int i = 0; i < n; i++) {
            SentenceSegment seg = segments.get(i);
            if (seg == null || "sep".equals(seg.type)) {
                continue;
            }
            int[] r = findRangeIgnoreWhitespace(sentence, seg.text, cursor);
            if (r == null) {
                continue; // 无法匹配原句的片段跳过（不标注），不影响整句显示
            }
            s[i] = r[0];
            e[i] = r[1];
            cursor = r[1];
        }
        SpannableStringBuilder sb = new SpannableStringBuilder();
        List<int[]> sepIntervals = new ArrayList<>();   // {sbStart, sbEnd, segIndex}
        List<int[]> braceIntervals = new ArrayList<>(); // {sbStart, sbEnd}
        int[] ns = new int[n];
        int[] ne = new int[n];
        java.util.Arrays.fill(ns, -1);
        int src = 0;
        int out = 0;
        for (int i = 0; i < n; i++) {
            if (s[i] < 0) {
                continue;
            }
            int start = s[i];
            int end = e[i];
            // 复制 [src, start)
            while (src < start) {
                sb.append(sentence.charAt(src));
                src++;
                out++;
            }
            // 插入紧跟在该片段前面的停顿分隔符（sep 位于其后面第一个匹配片段之前）
            for (int k = 0; k < i; k++) {
                if (!"sep".equals(segments.get(k).type)) {
                    continue;
                }
                for (int j = k + 1; j < n; j++) {
                    if (s[j] < 0) {
                        continue;
                    }
                    if (j == i) {
                        String sym = ("||".equals(segments.get(k).sep) ? "||" : "|") + " ";
                        int ss = out;
                        sb.append(sym);
                        out += sym.length();
                        sepIntervals.add(new int[]{ss, out, k});
                    }
                    break;
                }
            }
            // 插入开括号符号
            String open = openSymbol(segments.get(i).type);
            if (open != null) {
                int bs = out;
                sb.append(open);
                out += open.length();
                braceIntervals.add(new int[]{bs, out});
            }
            // 片段文本
            ns[i] = out;
            while (src < end) {
                sb.append(sentence.charAt(src));
                src++;
                out++;
            }
            ne[i] = out;
            // 插入闭括号符号
            String close = closeSymbol(segments.get(i).type);
            if (close != null) {
                int bs = out;
                sb.append(close);
                out += close.length();
                braceIntervals.add(new int[]{bs, out});
            }
        }
        // 复制剩余文本
        while (src < sentence.length()) {
            sb.append(sentence.charAt(src));
            src++;
            out++;
        }
        // 应用片段样式
        for (int i = 0; i < n; i++) {
            if (ns[i] < 0) {
                continue;
            }
            applySegmentStyle(sb, segments.get(i), ns[i], ne[i]);
        }
        // 应用停顿分隔符样式（灰色可点击）
        for (int[] sp : sepIntervals) {
            sb.setSpan(makeAnalysisClickable(segments.get(sp[2]), ANALYSIS_COLOR_SEP),
                    sp[0], sp[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        // 应用括号符号样式（灰色）
        for (int[] bp : braceIntervals) {
            sb.setSpan(new ForegroundColorSpan(ANALYSIS_COLOR_SEP),
                    bp[0], bp[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    /** 在原句中从 cursor 起查找 text（忽略空白差异、忽略大小写），返回不含首尾空白的字符区间；找不到返回 null。 */
    private static int[] findRangeIgnoreWhitespace(String sentence, String text, int cursor) {
        if (sentence == null || text == null) {
            return null;
        }
        String compactText = compact(text).toLowerCase();
        if (compactText.isEmpty()) {
            return new int[]{cursor, cursor};
        }
        int len = sentence.length();
        for (int i = Math.max(cursor, 0); i < len; i++) {
            int j = i;
            int k = 0;
            while (j < len && k < compactText.length()) {
                char c = sentence.charAt(j);
                if (Character.isWhitespace(c)) {
                    j++;
                    continue;
                }
                if (Character.toLowerCase(c) != compactText.charAt(k)) {
                    break;
                }
                j++;
                k++;
            }
            if (k == compactText.length()) {
                int start = i;
                int end = j;
                while (start < end && Character.isWhitespace(sentence.charAt(start))) {
                    start++;
                }
                while (end > start && Character.isWhitespace(sentence.charAt(end - 1))) {
                    end--;
                }
                return new int[]{start, end};
            }
        }
        return null;
    }

    /** 给一个片段区间应用颜色/粗体/下划线/可点击样式。 */
    private void applySegmentStyle(SpannableStringBuilder sb, SentenceSegment seg,
                                   int start, int end) {
        int color = styleColor(seg.type);
        sb.setSpan(makeAnalysisClickable(seg, color),
                start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (isBoldType(seg.type)) {
            sb.setSpan(new StyleSpan(Typeface.BOLD),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (isUnderlineType(seg.type)) {
            sb.setSpan(new UnderlineSpan(),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    /** 创建可点击的句子成分 span：点击弹窗展示成分类型与说明。 */
    private ClickableSpan makeAnalysisClickable(final SentenceSegment seg, final int color) {
        return new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                if (mActivity.isFinishing() || mActivity.isDestroyed()) {
                    return;
                }
                String title = typeName(seg.type);
                String msg = seg.note;
                new AlertDialog.Builder(mActivity)
                        .setTitle(title)
                        .setMessage(TextUtils.isEmpty(msg) ? title : msg)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            }

            @Override
            public void updateDrawState(TextPaint ds) {
                // 不调用 super：避免套用默认链接蓝色/下划线；按成分类型设色
                if (color != 0) {
                    ds.setColor(color);
                }
                ds.setUnderlineText(false);
            }
        };
    }

    /** 成分文本颜色（0 表示保持默认文本色）。 */
    private static int styleColor(String type) {
        if ("predicate".equals(type)) {
            return ANALYSIS_COLOR_PREDICATE;
        }
        if ("nonfinite".equals(type) || "conjunction".equals(type)
                || "it".equals(type) || "tongjia".equals(type)) {
            return ANALYSIS_COLOR_RED;
        }
        if ("comparative".equals(type) || "structure".equals(type)
                || "special_sentence".equals(type)) {
            return ANALYSIS_COLOR_GREEN;
        }
        if ("flexion".equals(type) || "key_word".equals(type)) {
            return ANALYSIS_COLOR_ORANGE;
        }
        if ("rhetoric".equals(type)) {
            return ANALYSIS_COLOR_PURPLE;
        }
        if ("imagery".equals(type)) {
            return ANALYSIS_COLOR_CYAN;
        }
        if ("empty_word".equals(type)) {
            return ANALYSIS_COLOR_SEP;
        }
        return 0;
    }

    /** 是否需要加粗（主要成分/重点字词）。 */
    private static boolean isBoldType(String type) {
        return "predicate".equals(type) || "subject".equals(type) || "object".equals(type)
                || "predicative".equals(type) || "complement".equals(type)
                || "attribute".equals(type) || "postpositive".equals(type)
                || "center".equals(type) || "flexion".equals(type) || "key_word".equals(type);
    }

    /** 是否需要红色下划线（英语非谓语动词/中文通假字）。 */
    private static boolean isUnderlineType(String type) {
        return "nonfinite".equals(type) || "tongjia".equals(type);
    }

    /** 类型对应的开括号符号；无则返回 null。 */
    private static String openSymbol(String type) {
        if ("postpositive".equals(type)) {
            return "(";
        }
        if ("adverbial".equals(type)) {
            return "[";
        }
        if ("parenthesis".equals(type)) {
            return "<";
        }
        if ("object_clause".equals(type)) {
            return "{";
        }
        return null;
    }

    /** 类型对应的闭括号符号；无则返回 null。 */
    private static String closeSymbol(String type) {
        if ("postpositive".equals(type)) {
            return ")";
        }
        if ("adverbial".equals(type)) {
            return "]";
        }
        if ("parenthesis".equals(type)) {
            return ">";
        }
        if ("object_clause".equals(type)) {
            return "}";
        }
        return null;
    }

    /** 成分类型的中文显示名。 */
    private static String typeName(String type) {
        if (type == null) {
            return "成分";
        }
        switch (type) {
            case "subject": return "主语";
            case "predicate": return "谓语";
            case "object": return "宾语";
            case "predicative": return "表语";
            case "complement": return "补语";
            case "attribute": return "定语";
            case "postpositive": return "后置定语";
            case "adverbial": return "状语";
            case "parenthesis": return "插入成分";
            case "object_clause": return "宾语从句";
            case "nonfinite": return "非谓语动词";
            case "conjunction": return "并列连词";
            case "it": return "先行词 it";
            case "comparative": return "比较结构";
            case "structure": return "特殊结构";
            case "center": return "中心语";
            case "flexion": return "词类活用";
            case "empty_word": return "虚词";
            case "tongjia": return "通假字";
            case "special_sentence": return "特殊句式";
            case "rhetoric": return "修辞手法";
            case "imagery": return "意象";
            case "key_word": return "炼字/关键词";
            case "sep": return "停顿分隔";
            case "normal": return "普通成分";
            default: return type;
        }
    }

    /**
     * 预览项组语言是否支持句子分析。能力由 {@link LanguageProfiles} 按语言声明，
     * 新增语言只注册一个 Profile，不必改这里。
     */
    private boolean isSupportedAnalysisGroup(String groupId) {
        return LanguageProfiles.supportsSentenceAnalysis(LanguageResolver.ofGroup(groupId));
    }

    /** 按组语言取句子分析缓存用的按钮 id（各语言分开，避免串缓存）。 */
    private String sentenceAnalysisShareId(String groupId) {
        return LanguageProfiles.sentenceAnalysisShareId(LanguageResolver.ofGroup(groupId));
    }

    /** 按组语言取句子分析提示词。 */
    private String sentenceAnalysisPrompt(String groupId) {
        return LanguageProfiles.sentenceAnalysisPrompt(LanguageResolver.ofGroup(groupId));
    }

    /** 句子分析 JSON 中的单个片段。 */
    static class SentenceSegment {
        String text;
        String type;
        String sep;
        String note;
    }

    /** 句子分析 JSON 根。 */
    private static class AnalysisJson {
        List<SentenceSegment> segments;
    }

    /** 例句绑定：若该例句有可跳转单词则构建可点击例句（单击跳转到该单词的卡片），否则按普通文本。 */
    private void bindSentenceWithJump(TextView tv, HistoryPOJO history, String sentence,
                                      HistoryPreviewBlockConfig sentenceCfg) {
        String text = sentence == null ? "" : sentence.trim();
        if (TextUtils.isEmpty(text) || !hasJumpableWords(text)) {
            tv.setText(text);
            return;
        }
        tv.setText(buildJumpableSentence(history, text));
        tv.setMovementMethod(LinkMovementMethod.getInstance());
    }

    /** 该例句是否含可跳转单词（历史里存在同例句下查询过的其他单词）。 */
    private boolean hasJumpableWords(String sentence) {
        if (TextUtils.isEmpty(sentence)) {
            return false;
        }
        Map<String, Long> words = getSentenceWordJumpMap().get(sentence.trim());
        return words != null && !words.isEmpty();
    }

    /** 构建可点击例句：优先短语、其次单词（短语优先，先占位避免被单词覆盖）；单击跳转到该词条对应卡片。 */
    private SpannableStringBuilder buildJumpableSentence(HistoryPOJO history, String sentence) {
        SpannableStringBuilder sb = new SpannableStringBuilder(sentence);
        Map<String, Long> wordMap = getSentenceWordJumpMap().get(sentence);
        if (wordMap == null) {
            return sb;
        }
        String currentWord = history.getWord();
        // 按长度降序：短语（更长）优先处理并占位，避免单词把短语里的位置抢走
        List<String> keys = new ArrayList<>(wordMap.keySet());
        keys.sort((a, b) -> Integer.compare(b.length(), a.length()));
        boolean[] covered = new boolean[sentence.length()];
        // 波浪线使用主题色；文字仍保持例句文本色
        final int linkColor = resolveThemeColor(mContext, android.R.attr.colorPrimary);
        final float density = mContext.getResources().getDisplayMetrics().density;
        // 可点击词下划线样式：波浪线/直线（菜单里切换）
        final int underlineStyle = Settings.getInstance(mContext).getHistoryLinkUnderlineStyle();
        final boolean straight = underlineStyle == Settings.LINK_UNDERLINE_STRAIGHT;
        String lowerSentence = sentence.toLowerCase();
        for (String key : keys) {
            if (key == null || key.isEmpty() || key.equalsIgnoreCase(currentWord)) {
                continue; // 跳过本卡片词条
            }
            final Long targetTs = wordMap.get(key);
            if (targetTs == null) {
                continue;
            }
            final long ts = targetTs;
            String lowerKey = key.toLowerCase();
            int from = 0;
            while (true) {
                int idx = lowerSentence.indexOf(lowerKey, from);
                if (idx < 0) {
                    break;
                }
                int end = idx + key.length();
                boolean allFree = true;
                for (int i = idx; i < end; i++) {
                    if (covered[i]) {
                        allFree = false;
                        break;
                    }
                }
                if (allFree && isWordBoundary(sentence, idx, end)) {
                    for (int i = idx; i < end; i++) {
                        covered[i] = true;
                    }
                    // 可点击词：文字保持文本色，仅靠下划线区分。
                    // 直线样式用系统直线下划线；波浪线用 WavyUnderlineSpan 绘制（主题色）。
                    sb.setSpan(new ClickableSpan() {
                        @Override
                        public void onClick(View widget) {
                            if (mActivity instanceof HistoryCardActivity) {
                                ((HistoryCardActivity) mActivity).jumpToCard(ts);
                            }
                        }

                        @Override
                        public void updateDrawState(TextPaint ds) {
                            // 不调用 super，避免套用默认的 linkColor 蓝色；保持文本色
                            ds.setUnderlineText(straight);
                        }
                    }, idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    // 波浪线样式：额外用 ReplacementSpan 画主题色波浪线
                    if (underlineStyle == Settings.LINK_UNDERLINE_WAVY) {
                        sb.setSpan(new WavyUnderlineSpan(linkColor, density),
                                idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    // style == STRAIGHT 时无额外 span，直线由 ClickableSpan 的 underline 提供
                }
                from = idx + 1;
            }
        }
        return sb;
    }

    /** 判断匹配片段首尾是否词边界（避免匹配到更长单词内部，如 "art" 匹配进 "party"）。 */
    private static boolean isWordBoundary(String sentence, int start, int end) {
        if (start > 0) {
            char c = Character.toLowerCase(sentence.charAt(start - 1));
            if (Character.isLetterOrDigit(c) || c == '-' || c == '\'') {
                return false;
            }
        }
        if (end < sentence.length()) {
            char c = Character.toLowerCase(sentence.charAt(end));
            if (Character.isLetterOrDigit(c) || c == '-' || c == '\'') {
                return false;
            }
        }
        return true;
    }

    /** 懒加载例句 → (单词小写 → 卡片时间戳) 跳转索引。 */
    private Map<String, Map<String, Long>> getSentenceWordJumpMap() {
        if (mSentenceWordJumpMap == null) {
            mSentenceWordJumpMap = new HashMap<>();
            List<HistoryPOJO> all = ExternalDatabase.getInstance().getWordLookupHistory();
            for (HistoryPOJO h : all) {
                String s = h.getSentence();
                String w = h.getWord();
                if (TextUtils.isEmpty(s) || TextUtils.isEmpty(w)) {
                    continue;
                }
                String sKey = s.trim();
                Map<String, Long> words = mSentenceWordJumpMap.get(sKey);
                if (words == null) {
                    words = new HashMap<>();
                    mSentenceWordJumpMap.put(sKey, words);
                }
                String wKey = w.toLowerCase();
                Long existing = words.get(wKey);
                if (existing == null || h.getTimeStamp() > existing) {
                    words.put(wKey, h.getTimeStamp());
                }
            }
        }
        return mSentenceWordJumpMap;
    }

    /** 按时间戳找卡片在列表中的位置，找不到返回 -1。 */
    int findPositionByTimestamp(long timestamp) {
        if (mList == null) {
            return -1;
        }
        for (int i = 0; i < mList.size(); i++) {
            if (mList.get(i).getTimeStamp() == timestamp) {
                return i;
            }
        }
        return -1;
    }

    /** 含链接的区块：勾选「允许选择文本」时可选中；否则关闭选择态并恢复 SAFE_LINK_MOVEMENT。 */
    private static void applyLinkBlockSelectable(TextView tv, HistoryPreviewBlockConfig cfg) {
        if (cfg != null && cfg.isSelectable()) {
            tv.setTextIsSelectable(true);
        } else {
            tv.setTextIsSelectable(false);
            tv.setMovementMethod(SAFE_LINK_MOVEMENT);
        }
    }

    /**
     * 把渲染后的文本设为可点击：把 Html.fromHtml 生成的 URLSpan 统一换成
     * 能处理 intent 链接的 ClickableSpan，并为纯文本 http/intent 链接添加可点击 span。
     */
    private static void makeLinksClickable(TextView tv, Context context, CharSequence base) {
        SpannableString ss = new SpannableString(base);
        URLSpan[] urlSpans = ss.getSpans(0, ss.length(), URLSpan.class);
        for (URLSpan span : urlSpans) {
            int start = ss.getSpanStart(span);
            int end = ss.getSpanEnd(span);
            ss.removeSpan(span);
            final String url = span.getURL();
            ss.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    openLink(context, url);
                }
            }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        String plain = base.toString();
        addLinkSpans(ss, context, URL_PATTERN, plain, true);
        addLinkSpans(ss, context, INTENT_PATTERN, plain, false);
        tv.setText(ss);
        tv.setMovementMethod(SAFE_LINK_MOVEMENT);
    }

    /**
     * 点击链接右侧/下方的空白区域时，LinkMovementMethod 会把坐标映射到行尾字符，
     * 导致明明点到空白处也触发链接。这里在触发前检查点击位置是否落在文字实际范围内。
     */
    private static final MovementMethod SAFE_LINK_MOVEMENT = new SafeLinkMovementMethod();

    private static class SafeLinkMovementMethod extends LinkMovementMethod {
        @Override
        public boolean onTouchEvent(TextView widget, Spannable buffer, MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
                int x = (int) event.getX() - widget.getTotalPaddingLeft() + widget.getScrollX();
                int y = (int) event.getY() - widget.getTotalPaddingTop() + widget.getScrollY();
                Layout layout = widget.getLayout();
                if (layout != null) {
                    int line = layout.getLineForVertical(y);
                    boolean inText = y >= 0 && y <= layout.getHeight()
                            && x >= layout.getLineLeft(line) && x <= layout.getLineRight(line);
                    int off = inText ? layout.getOffsetForHorizontal(line, x) : -1;
                    ClickableSpan[] spans = off >= 0
                            ? buffer.getSpans(off, off, ClickableSpan.class) : new ClickableSpan[0];
                    if (spans.length > 0) {
                        // 点到链接：抬手时触发打开，但完全不修改文本选择，
                        // 这样不会触发 TYPE_VIEW_TEXT_SELECTION_CHANGED，划词服务不会弹 CustomToast
                        if (action == MotionEvent.ACTION_UP) {
                            spans[0].onClick(widget);
                        }
                        return true;
                    }
                    // 非链接（含空白区）：不消费、不改选择，父容器可正常滚动
                    return false;
                }
            }
            return false;
        }
    }

    private static void addLinkSpans(SpannableString ss, Context context, Pattern pattern, String text, boolean trimTrailing) {
        Matcher m = pattern.matcher(text);
        while (m.find()) {
            int start = m.start();
            int end = m.end();
            String link = text.substring(start, end);
            if (trimTrailing) {
                // 去掉 URL 尾部常见标点，避免把 , . ) 等带进链接
                while (link.length() > 0
                        && ".,;:!?)]}\"'".indexOf(link.charAt(link.length() - 1)) >= 0) {
                    link = link.substring(0, link.length() - 1);
                    end--;
                }
            }
            if (end > start) {
                final String finalLink = link;
                ss.setSpan(new ClickableSpan() {
                    @Override
                    public void onClick(View widget) {
                        openLink(context, finalLink);
                    }
                }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    private static void openLink(Context context, String link) {
        try {
            if (link.startsWith("intent:")) {
                context.startActivity(Intent.parseUri(link, Intent.URI_INTENT_SCHEME));
            } else if (isBilibiliVideoLink(link)) {
                // B 站视频链接：不弹「选择打开方式」，直接进站内播放页，
                // 并按链接里的 ?t= 秒定位到该句、开启跟读的单句重复。
                Intent intent = new Intent(context,
                        com.bilibili.pure.ui.player.BiliPlayerActivity.class)
                        .setData(Uri.parse(link));
                try {
                    com.bilibili.pure.ui.player.BiliVideoRef ref =
                            com.bilibili.pure.ui.player.BiliUrlParser.INSTANCE.parse(Uri.parse(link));
                    if (ref != null && ref.getStartMs() != null) {
                        intent.putExtra(
                                com.bilibili.pure.ui.player.BiliPlayerActivity.EXTRA_AUTO_REPEAT,
                                true);
                    }
                } catch (Exception ignored) {
                }
                if (!(context instanceof android.app.Activity)) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                context.startActivity(intent);
            } else {
                context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
            }
        } catch (Exception e) {
            Toast.makeText(context, R.string.str_open_link_failed, Toast.LENGTH_SHORT).show();
        }
    }

    /** 是否为 B 站视频链接（用于走站内播放页而非系统选择器）。 */
    static boolean isBilibiliVideoLink(String link) {
        try {
            Uri uri = Uri.parse(link);
            String host = uri.getHost();
            String path = uri.getPath();
            return host != null && host.endsWith("bilibili.com")
                    && path != null && path.startsWith("/video/");
        } catch (Exception e) {
            return false;
        }
    }

    /** 去掉 HTML 末尾的换行标签与空白，避免文本下方/右侧出现多余空隙。 */
    private static String stripTrailingHtml(String html) {
        if (html == null) {
            return "";
        }
        return html.replaceAll("(?i)(?:<br\\s*/?>|</?p>|\\s|&nbsp;)+$", "");
    }

    /** 移除不支持渲染的 style/script 块（CSS 样式 Html.fromHtml 不支持，直接去掉以免显示原文）。 */
    private static String stripStyleAndScript(String html) {
        if (html == null) {
            return "";
        }
        return html
                .replaceAll("(?is)<style\\b[^>]*>.*?</style>", "")
                .replaceAll("(?is)<script\\b[^>]*>.*?</script>", "");
    }

    /** Markdown→HTML 转换器（启用 GFM 表格），用于渲染「HTML+Markdown 混排」内容。 */
    private static final Parser MD_PARSER = Parser.builder()
            .extensions(java.util.Collections.singletonList(TablesExtension.create()))
            .build();
    private static final HtmlRenderer MD_HTML_RENDERER = HtmlRenderer.builder()
            .extensions(java.util.Collections.singletonList(TablesExtension.create()))
            .build();

    /** 把 Markdown 安全地转成 HTML；转换失败（如含无法渲染的节点）时退回原文，避免渲染崩溃。 */
    private static String markdownToHtmlSafe(String md) {
        try {
            return MD_HTML_RENDERER.render(MD_PARSER.parse(md == null ? "" : md));
        } catch (Exception e) {
            return md;
        }
    }

    private static Markwon sMarkwon;

    /** 懒加载 Markwon（启用 GFM 表格 + 内联 HTML）。 */
    private static Markwon markwon(Context context) {
        if (sMarkwon == null) {
            sMarkwon = Markwon.builder(context.getApplicationContext())
                    .usePlugin(TablePlugin.create(context.getApplicationContext()))
                    .usePlugin(HtmlPlugin.create())
                    .build();
        }
        return sMarkwon;
    }

    /**
     * 把内容设置到 TextView：
     * 内容本身是 HTML 时用 Html.fromHtml（避免 Markwon 二次转义破坏标签）；
     * 纯 Markdown / 纯文本时用 Markwon 的 setParsedMarkdown 渲染（支持表格，
     * 并触发表格绘制的 beforeSetText/afterSetText 调度，避免错位/堆叠）。
     *
     * <p>AI 按要求给文字加颜色时常在 Markdown 中夹带 &lt;font color&gt;/&lt;span
     * style&gt; 等标签：若按含标签直接判成 HTML 整段渲染，Markdown 语法会全部按字面显示。
     * 因此当 HTML 分支里还能识别出 Markdown 特征时，先经 CommonMark 把 Markdown 转成 HTML
     * （内联标签原样透传），再做 HTML 渲染，保证结构与颜色同时成立。</p>
     */
    private static void setRichText(Context context, TextView tv, String content) {
        if (TextUtils.isEmpty(content)) {
            tv.setText("");
            return;
        }
        content = stripStyleAndScript(content);
        // 旧数据可能把 WebView 的 style 内容存成了纯文本，一并去掉
        String css = AIServiceManager.getWebViewCss();
        if (!TextUtils.isEmpty(css)) {
            content = content.replace(css, "");
        }
        if (looksLikeHtml(content)) {
            String html = content;
            if (looksLikeMarkdown(content)) {
                // HTML+Markdown 混排：先把 Markdown 转成 HTML，内联颜色标签由 CommonMark 原样透传
                html = markdownToHtmlSafe(content);
            }
            // Html.fromHtml 不解析 style 属性，把 <span style="color:..."> 等归一成 <font color="...">
            html = normalizeColorStyle(html);
            CharSequence rendered = Html.fromHtml(flattenTables(stripTrailingHtml(html)),
                    Html.FROM_HTML_MODE_LEGACY);
            tv.setText(trimTrailingWhitespace(rendered));
        } else {
            Markwon mw = markwon(context);
            mw.setParsedMarkdown(tv, trimTrailing(mw.toMarkdown(content)));
        }
    }

    /** 是否含 Markdown 语法标记（用于把「HTML+Markdown 混排」与「纯 HTML」区分开）。 */
    private static boolean looksLikeMarkdown(String s) {
        if (s == null) {
            return false;
        }
        // ATX 标题：# 标题
        if (s.matches("(?m)^\\s{0,3}#{1,6}(?:\\s|$).*")) {
            return true;
        }
        // 引用块：> 内容
        if (s.matches("(?m)^\\s{0,3}>\\s?.*")) {
            return true;
        }
        // 无序/有序列表
        if (s.matches("(?m)^\\s{0,3}[-+*]\\s+.*")
                || s.matches("(?m)^\\s{0,3}\\d{1,9}[.)]\\s+.*")) {
            return true;
        }
        // 围栏代码块
        if (s.contains("```") || s.contains("~~~")) {
            return true;
        }
        // 粗体/斜体/删除线/行内代码
        if (s.contains("**") || s.contains("__") || s.contains("~~")
                || s.contains("`")) {
            return true;
        }
        // GFM 表格分隔行：| --- | :---: |
        if (s.matches("(?m)^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)+\\|?\\s*$")) {
            return true;
        }
        return false;
    }

    /**
     * Html.fromHtml 只认 color 属性、不解析 style 属性。把 AI 输出常见的
     * &lt;span style="color:..."&gt;/&lt;font style="color:..."&gt; 归一成原生支持的
     * &lt;font color="..."&gt;，颜色才能真正渲染；无颜色的 span 降级为无属性的 font，无副作用。
     */
    private static String normalizeColorStyle(String html) {
        if (html == null || !html.contains("style")) {
            return html;
        }
        Pattern p = Pattern.compile(
                "(?is)<(span|font)\\b[^>]*?\\bstyle\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)[^>]*>");
        Matcher m = p.matcher(html);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String style = m.group(2);
            if (style.length() >= 2
                    && (style.charAt(0) == '"' || style.charAt(0) == '\'')) {
                style = style.substring(1, style.length() - 1);
            }
            String color = extractCssColor(style);
            m.appendReplacement(sb, Matcher.quoteReplacement(color != null
                    ? "<font color=\"" + color + "\">" : "<font>"));
        }
        m.appendTail(sb);
        // span 已归一成 font，闭合标签同步替换（不改变原始嵌套顺序）
        return sb.toString().replace("</span>", "</font>");
    }

    /** 从 CSS style 值中提取可被 Html.fromHtml 解析的颜色（hex/命名色/rgb()），取不到返回 null。 */
    private static String extractCssColor(String style) {
        if (style == null) {
            return null;
        }
        Matcher cm = Pattern.compile("(?i)(?:^|;)\\s*color\\s*:\\s*([^;]+)").matcher(style);
        if (!cm.find()) {
            return null;
        }
        String color = cm.group(1).replaceAll("(?i)!important", "").trim();
        if (color.startsWith("#")) {
            String hex = color.substring(1);
            // #RGB/#RGBA 展开成 #RRGGBB/#AARRGGBB（Html.fromHtml 只认 6/8 位）
            if (hex.length() == 3 || hex.length() == 4) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < hex.length(); i++) {
                    char c = hex.charAt(i);
                    sb.append(c).append(c);
                }
                hex = sb.toString();
            }
            if (hex.length() == 6) {
                return "#" + hex;
            }
            if (hex.length() == 8) {
                // CSS #RRGGBBAA -> Android #AARRGGBB
                return "#" + hex.substring(6, 8) + hex.substring(0, 6);
            }
            return null;
        }
        // 命名色（Html.getHtmlColor 会经 Color.parseColor 兜底）
        if (color.matches("(?i)[a-z]+")) {
            return color.toLowerCase(java.util.Locale.ROOT);
        }
        // rgb()/rgba()
        Matcher rm = Pattern.compile(
                "(?i)rgba?\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})(?:\\s*,\\s*([0-9.]+))?\\s*\\)")
                .matcher(color);
        if (rm.matches()) {
            try {
                int r = Integer.parseInt(rm.group(1));
                int g = Integer.parseInt(rm.group(2));
                int b = Integer.parseInt(rm.group(3));
                if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) {
                    return null;
                }
                String rgbHex = String.format(java.util.Locale.ROOT, "#%02x%02x%02x", r, g, b);
                if (rm.group(4) == null) {
                    return rgbHex;
                }
                float a = Float.parseFloat(rm.group(4));
                int alpha = Math.round(Math.max(0f, Math.min(1f, a)) * 255f);
                if (alpha == 255) {
                    return rgbHex;
                }
                String alphaHex = String.format(java.util.Locale.ROOT, "%02x", alpha);
                return "#" + alphaHex + rgbHex.substring(1);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** 去掉 Spanned 末尾的换行/空白（保留 &nbsp;），避免内容下方多出空行，同时保留 spans。 */
    private static Spanned trimTrailing(Spanned spanned) {
        int end = spanned.length();
        while (end > 0 && Character.isWhitespace(spanned.charAt(end - 1))) {
            end--;
        }
        if (end == spanned.length()) {
            return spanned;
        }
        if (end == 0) {
            return new SpannableString("");
        }
        return (Spanned) spanned.subSequence(0, end);
    }

    /**
     * Android 的 {@link Html#fromHtml} 不支持 &lt;table&gt; 标签，会把表格内容整段丢弃。
     * 这里把 CommonMark / HTML 渲染出的表格逐行逐格取出，转成 TextView 能显示的文本行
     * （每行一行，单元格用 | 分隔）。
     */
    private static String flattenTables(String html) {
        if (html == null || !html.contains("<table")) {
            return html;
        }
        Matcher matcher = Pattern.compile("(?is)<table\\b[^>]*>(.*?)</table>").matcher(html);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String inner = matcher.group(1);
            StringBuilder text = new StringBuilder();
            Matcher rowMatcher = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>").matcher(inner);
            while (rowMatcher.find()) {
                String rowHtml = rowMatcher.group(1);
                Matcher cellMatcher = Pattern.compile("(?is)<t[dh]\\b[^>]*>(.*?)</t[dh]>")
                        .matcher(rowHtml);
                StringBuilder row = new StringBuilder();
                while (cellMatcher.find()) {
                    String cell = Html.fromHtml(cellMatcher.group(1), Html.FROM_HTML_MODE_LEGACY)
                            .toString().trim();
                    if (row.length() > 0) {
                        row.append(" | ");
                    }
                    row.append(cell);
                }
                if (row.length() > 0) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(row);
                }
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(text.toString()));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /** 去掉渲染结果末尾的换行/空白，避免内容与按钮之间出现多余空行。 */
    private static CharSequence trimTrailingWhitespace(CharSequence text) {
        if (text == null || text.length() == 0) {
            return text;
        }
        int end = text.length();
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        if (end == text.length()) {
            return text;
        }
        if (end == 0) {
            return "";
        }
        CharSequence trimmed = text.subSequence(0, end);
        if (text instanceof Spanned) {
            return new SpannableString(trimmed);
        }
        return trimmed;
    }

    private static boolean looksLikeHtml(String s) {
        return s != null && s.matches("(?s).*<[a-zA-Z][a-zA-Z0-9]*([^>]*)>.*");
    }

    /** 提取链接域名；intent 链接取 package 作为来源标识。 */
    static String extractDomain(Context context, String url) {
        if (url.startsWith("intent:")) {
            Matcher m = Pattern.compile("package=([^;]+)").matcher(url);
            if (m.find()) {
                return m.group(1);
            }
            return context.getString(R.string.str_history_detail_url);
        }
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            if (host != null) {
                return host;
            }
        } catch (Exception ignored) {
        }
        return url;
    }

    static class CardViewHolder extends RecyclerView.ViewHolder {
        /** 当前卡片所属预览项组 id，用于按组读取 AI 释义标题/按钮名。 */
        String mGroupId = com.mmjang.ankihelper.data.history.HistoryPreviewGroup.DEFAULT_GROUP_ID;
        /** 当前绑定的历史记录时间戳：异步回调用它判断该 holder 是否仍显示这条卡片。
         *  经典 ViewPager 下 holder 不经 RecyclerView 创建，getBindingAdapterPosition() 恒为 -1，
         *  不能用来判断「是否仍对应当前卡片」。 */
        long mBoundTimestamp = -1L;
        final LinearLayout cardContent;
        final LinearLayout blockWord;
        final LinearLayout blockSentence;
        final LinearLayout blockDefinition;
        final LinearLayout headerWord;
        final TextView labelWord;
        final TextView tvWordRetention;
        final LinearLayout contentWord;
        final LinearLayout headerSentence;
        final LinearLayout contentSentence;
        final LinearLayout headerDefinition;
        final LinearLayout contentDefinition;
        final LinearLayout headerNote;
        final LinearLayout contentNote;
        final LinearLayout headerUrl;
        final LinearLayout contentUrl;
        final TextView tvWord;
        final TextView tvSentence;
        final TextView tvDefinition;
        final TextView tvLabelSentence;
        final TextView tvLabelDefinition;
        final TextView tvAiResult;
        final TextView tvLabelNote;
        final TextView tvNote;
        final TextView tvLabelUrl;
        final TextView tvUrl;
        final TextView tvTranslation;
        final TextView btnToggleTranslation;
        final TextView btnSentenceAnalysis;
        final TextView btnAi;
        final TextView btnMoreVideos;
        final TextView tvUrlMore;
        final View noteSection;
        final View urlSection;
        final View divWord;
        final View divSentence;
        final View divDefinition;
        final View divNote;
        final View divUrl;

        CardViewHolder(@NonNull View itemView) {
            super(itemView);
            cardContent = itemView.findViewById(R.id.card_content);
            blockWord = itemView.findViewById(R.id.block_word);
            blockSentence = itemView.findViewById(R.id.block_sentence);
            blockDefinition = itemView.findViewById(R.id.block_definition);
            headerWord = itemView.findViewById(R.id.header_word);
            labelWord = itemView.findViewById(R.id.label_word);
            tvWordRetention = itemView.findViewById(R.id.tv_word_retention);
            contentWord = itemView.findViewById(R.id.content_word);
            headerSentence = itemView.findViewById(R.id.header_sentence);
            contentSentence = itemView.findViewById(R.id.content_sentence);
            headerDefinition = itemView.findViewById(R.id.header_definition);
            contentDefinition = itemView.findViewById(R.id.content_definition);
            headerNote = itemView.findViewById(R.id.header_note);
            contentNote = itemView.findViewById(R.id.content_note);
            headerUrl = itemView.findViewById(R.id.header_url);
            contentUrl = itemView.findViewById(R.id.content_url);
            tvWord = itemView.findViewById(R.id.tv_card_word);
            tvSentence = itemView.findViewById(R.id.tv_card_sentence);
            tvDefinition = itemView.findViewById(R.id.tv_card_definition);
            tvLabelSentence = itemView.findViewById(R.id.tv_label_card_sentence);
            tvLabelDefinition = itemView.findViewById(R.id.tv_label_card_definition);
            tvAiResult = itemView.findViewById(R.id.tv_card_ai_result);
            tvLabelNote = itemView.findViewById(R.id.tv_label_card_note);
            tvNote = itemView.findViewById(R.id.tv_card_note);
            tvLabelUrl = itemView.findViewById(R.id.tv_label_card_url);
            tvUrl = itemView.findViewById(R.id.tv_card_url);
            tvTranslation = itemView.findViewById(R.id.tv_card_translation);
            btnToggleTranslation = itemView.findViewById(R.id.btn_card_toggle_translation);
            btnSentenceAnalysis = itemView.findViewById(R.id.btn_card_sentence_analysis);
            btnAi = itemView.findViewById(R.id.btn_card_ai);
            btnMoreVideos = itemView.findViewById(R.id.btn_card_more_videos);
            tvUrlMore = itemView.findViewById(R.id.tv_card_url_more);
            noteSection = itemView.findViewById(R.id.note_section);
            urlSection = itemView.findViewById(R.id.url_section);
            divWord = itemView.findViewById(R.id.div_word);
            divSentence = itemView.findViewById(R.id.div_sentence);
            divDefinition = itemView.findViewById(R.id.div_definition);
            divNote = itemView.findViewById(R.id.div_note);
            divUrl = itemView.findViewById(R.id.div_url);
        }

        /** 重置为词典释义，显示「AI释义」按钮（有 AI 释义时 onBind 会切到 AI）。 */
        void bind(HistoryPOJO history) {
            mGroupId = history != null && history.getPreviewGroupId() != null
                    ? history.getPreviewGroupId()
                    : com.mmjang.ankihelper.data.history.HistoryPreviewGroup.DEFAULT_GROUP_ID;
            Settings settings = Settings.getInstance(itemView.getContext());
            // 固定项配置按卡片所属预览项组读取，否则非默认组的「允许选择文本」等设置不生效
            HistoryPreviewBlockConfig wordCfg =
                    settings.getPreviewBlockConfig(mGroupId, Settings.PREVIEW_BLOCK_WORD);
            HistoryPreviewBlockConfig sentenceCfg =
                    settings.getPreviewBlockConfig(mGroupId, Settings.PREVIEW_BLOCK_SENTENCE);
            HistoryPreviewBlockConfig definitionCfg =
                    settings.getPreviewBlockConfig(mGroupId, Settings.PREVIEW_BLOCK_DEFINITION);
            HistoryPreviewBlockConfig noteCfg =
                    settings.getPreviewBlockConfig(mGroupId, Settings.PREVIEW_BLOCK_NOTE);
            HistoryPreviewBlockConfig urlCfg =
                    settings.getPreviewBlockConfig(mGroupId, Settings.PREVIEW_BLOCK_URL);

            tvWord.setText(history.getWord());
            applyBlockSelectable(tvWord, wordCfg);

            String sentence = history.getSentence();
            boolean hasSentence = !TextUtils.isEmpty(sentence);
            tvLabelSentence.setVisibility(hasSentence ? View.VISIBLE : View.GONE);
            tvSentence.setVisibility(hasSentence ? View.VISIBLE : View.GONE);
            // 卡片回收复用后，mTextIsSelectable 仍为 true，直接 setTextIsSelectable(true) 是空操作，
            // 无法重置内部选择状态。必须先置 false 再置 true 触发重置，再按区块设置决定最终值。
            // 例句的可点击单词跳转在 bindCard 中统一处理（这里只放普通文本）
            tvSentence.setTextIsSelectable(false);
            tvSentence.setText(sentence == null ? "" : sentence.trim());
            applyBlockSelectable(tvSentence, sentenceCfg);

            tvLabelDefinition.setText(R.string.str_history_detail_definition);
            tvLabelDefinition.setVisibility(View.VISIBLE);
            tvDefinition.setVisibility(View.VISIBLE);
            setRichText(itemView.getContext(), tvDefinition, history.getDefinition());
            applyBlockSelectable(tvDefinition, definitionCfg);

            // 笔记 / 链接：有内容才显示，链接可点击（含调用 FBReader 的 intent 链接）。
            // 未勾选「允许选择文本」时保持 SAFE_LINK_MOVEMENT，链接仍可点。
            bindNote(noteSection, tvLabelNote, tvNote, itemView.getContext(), history.getNote());
            bindUrl(urlSection, tvLabelUrl, tvUrl, itemView.getContext(), history.getUrl());
            applyLinkBlockSelectable(tvNote, noteCfg);
            applyLinkBlockSelectable(tvUrl, urlCfg);
            // 「更多视频」结果区跟随链接区块的「允许选择文本」设置；展开状态由 bindCard 恢复
            tvUrlMore.setVisibility(View.GONE);
            applyLinkBlockSelectable(tvUrlMore, urlCfg);

            // 例句翻译：默认隐藏
            tvTranslation.setVisibility(View.GONE);
            btnToggleTranslation.setText(R.string.str_show_translation);
            btnToggleTranslation.setEnabled(true);

            tvAiResult.setVisibility(View.GONE);
            btnAi.setVisibility(View.VISIBLE);
            btnAi.setText(aiMeaningLabel(itemView.getContext(), mGroupId));
            btnAi.setEnabled(true);
        }

        void setTranslationVisible(boolean visible, String text) {
            if (visible) {
                tvTranslation.setText(TextUtils.isEmpty(text) ? "" : Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY));
                tvTranslation.setVisibility(View.VISIBLE);
                btnToggleTranslation.setText(R.string.str_hide_translation);
            } else {
                tvTranslation.setVisibility(View.GONE);
                btnToggleTranslation.setText(R.string.str_show_translation);
            }
            btnToggleTranslation.setEnabled(true);
        }

        void setTranslationLoading(boolean loading) {
            btnToggleTranslation.setEnabled(!loading);
            btnToggleTranslation.setText(loading ? R.string.str_translating : R.string.str_show_translation);
        }

        /** 显示词典释义，按钮为「AI释义」（无 AI 时点击查询，有 AI 时点击切换到 AI）。 */
        void showDictionaryDefinition(String dictDefinition) {
            tvLabelDefinition.setText(R.string.str_history_detail_definition);
            setRichText(itemView.getContext(), tvDefinition, dictDefinition);
            tvDefinition.setVisibility(View.VISIBLE);
            tvAiResult.setVisibility(View.GONE);
            btnAi.setVisibility(View.VISIBLE);
            btnAi.setText(aiMeaningLabel(itemView.getContext(), mGroupId));
            btnAi.setEnabled(true);
        }

        /** 显示 AI 句中释义，按钮为「词典释义」（点击切回词典释义）。 */
        void showAiDefinition(String aiResult) {
            tvLabelDefinition.setText(definitionTitle(itemView.getContext(), mGroupId));
            setRichText(itemView.getContext(), tvDefinition, aiResult);
            tvDefinition.setVisibility(View.VISIBLE);
            tvAiResult.setVisibility(View.GONE);
            btnAi.setVisibility(View.VISIBLE);
            btnAi.setText(R.string.str_dict_def_btn);
            btnAi.setEnabled(true);
        }

        void setAiLoading(boolean loading) {
            btnAi.setEnabled(!loading);
            btnAi.setText(loading ? itemView.getContext().getString(R.string.str_ai_querying)
                    : aiMeaningLabel(itemView.getContext(), mGroupId));
        }

        /** AI 查询失败时，在下方显示错误信息，按钮保留以便重试。 */
        void showAiError() {
            tvAiResult.setText(R.string.str_ai_query_failed);
            tvAiResult.setVisibility(View.VISIBLE);
            btnAi.setVisibility(View.VISIBLE);
            btnAi.setText(aiMeaningLabel(itemView.getContext(), mGroupId));
            btnAi.setEnabled(true);
        }
    }
}
