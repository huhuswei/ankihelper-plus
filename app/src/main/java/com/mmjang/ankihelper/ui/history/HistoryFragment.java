package com.mmjang.ankihelper.ui.history;

import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Html;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.ichi2.anki.api.AddContentApi;
import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.anki.AnkiDroidHelper;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.data.history.LanguageResolver;
import com.mmjang.ankihelper.data.plan.DefaultPlan;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.util.Trace;

import org.threeten.bp.Instant;
import org.threeten.bp.LocalDate;
import org.threeten.bp.ZoneId;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * 历史记录页：按日期分组展示查询过的单词。
 */
public class HistoryFragment extends Fragment {

    static final int SCOPE_WORD = 0;
    static final int SCOPE_SENTENCE = 1;
    static final int SCOPE_DEFINITION = 2;
    static final int SCOPE_NOTE = 3;
    static final int SCOPE_URL = 4;

    /** 搜索范围：基础字段 + 每个 AI 按钮各一项。 */
    private static class ScopeOption {
        final int baseScope;      // -1 表示按 AI 按钮内容搜
        final String aiButtonId;  // baseScope 为 -1 时的按钮 id
        final String label;
        ScopeOption(int baseScope, String aiButtonId, String label) {
            this.baseScope = baseScope;
            this.aiButtonId = aiButtonId;
            this.label = label;
        }
    }

    private RecyclerView mRecyclerView;
    private TextView mEmptyView;
    private HistoryAdapter mAdapter;
    /** 已折叠的分组（按 mode+header 标记，供刷新/重进页面保持展开状态）。 */
    private final Set<String> mCollapsedGroups = new HashSet<>();
    private DividerItemDecoration mDividerDecoration;
    private Spinner mSearchScope;
    private EditText mSearchInput;
    private TextView mSearchClear;
    private ImageButton mBtnGroupToggle;
    private PopupWindow mSearchHistoryPopup;
    private final List<ScopeOption> mScopeOptions = new ArrayList<>();

    // ==================== 多选制作 Anki 卡片 ====================

    private static final int REQUEST_ANKI_PERMISSION = 4001;
    private TextView mBtnSelectHistory;
    private LinearLayout mSelectionBar;
    private TextView mTvSelectionCount;
    private TextView mBtnSelectionAll;
    private TextView mBtnMakeCards;
    private boolean mSelectionMode = false;
    /** 权限授予后继续打开「制作卡片」的音频选择。 */
    private boolean mPendingMakeCards = false;
    /** 本地 TTS 初始化中：此时禁用再次发起制卡。 */
    private boolean mInitializingTts = false;
    private volatile boolean mExporting = false;
    /** 正在后台读取牌组列表，避免重复点击「制作卡片」。 */
    private boolean mLoadingDeckOptions = false;
    /** 牌组读取任务代号：销毁视图后旧任务不再弹对话框。 */
    private int mDeckLoadGeneration = 0;
    private ProgressDialog mExportProgressDialog;
    /** View 重建/任务切换时递增，避免旧后台任务回写新界面。 */
    private volatile int mExportGeneration = 0;

    /** 最近一次加载的全量记录（时间倒序），供搜索/分组在内存中过滤。 */
    private List<HistoryPOJO> mAllRecords = new ArrayList<>();
    private String mTodayStr = "";
    private String mYesterdayStr = "";
    private String mBeforeYesterdayStr = "";
    private LocalDate mToday = LocalDate.now();
    /** 搜索输入防抖：避免每敲一个字都全量过滤。 */
    private final Handler mSearchHandler = new Handler(Looper.getMainLooper());
    private final Runnable mSearchDebounceRunnable = this::applyFilterAndGroup;
    /** 按钮名 → 同名按钮配置（跨组汇总），懒加载缓存，供 AI 按钮搜索匹配。 */
    private static volatile Map<String, List<HistoryActionConfig>> sConfigsByName;

    /** 过滤/分组/Diff 计算放在单线程后台执行，保证顺序并避免线程风暴。 */
    private ExecutorService mBuildExecutor;
    /** 构建任务代号：只有最新一次提交的结果允许应用到列表。 */
    private final Object mBuildLock = new Object();
    private int mBuildGeneration;
    /** 加载任务代号：避免多次 reload 乱序覆盖。 */
    private int mReloadGeneration;

    @Nullable
    @Override
    public void onResume() {
        super.onResume();
        // 从查词弹窗/预览项管理返回时刷新历史列表与搜索范围
        buildScopeOptions();
        reload();
    }

    @Override
    public void onDestroyView() {
        dismissSearchHistoryPopup();
        mSearchHandler.removeCallbacks(mSearchDebounceRunnable);
        ExecutorService executor = mBuildExecutor;
        mBuildExecutor = null;
        if (executor != null) {
            executor.shutdownNow();
        }
        // 让所有在途构建失效，避免销毁后回写已不存在的 View
        synchronized (mBuildLock) {
            mBuildGeneration++;
        }
        mReloadGeneration++;
        // 让在途的 TTS 初始化/制卡任务不再更新旧界面；制卡线程本身会继续把已选记录处理完
        mExportGeneration++;
        mDeckLoadGeneration++;
        mPendingMakeCards = false;
        mLoadingDeckOptions = false;
        mInitializingTts = false;
        mSelectionMode = false;
        dismissProgressDialog(mExportProgressDialog);
        mExportProgressDialog = null;
        mBtnSelectHistory = null;
        mSelectionBar = null;
        mTvSelectionCount = null;
        mBtnSelectionAll = null;
        mBtnMakeCards = null;
        super.onDestroyView();
    }

    private static void dismissProgressDialog(ProgressDialog dialog) {
        if (dialog != null && dialog.isShowing()) {
            try {
                dialog.dismiss();
            } catch (Exception ignored) {
            }
        }
    }

    /** 重建搜索范围下拉（单词/例句/释义/笔记/链接/每个勾选了搜索的AI按钮），恢复上次保存的选择。 */
    private void buildScopeOptions() {
        // 总是从 Settings 恢复上次保存的搜索范围，不要依赖当前 Spinner 位置或旧的 mScopeOptions：
        // Fragment View 重建后新 Spinner 默认位置是 0，且 mScopeOptions 是保留旧数据的成员变量，
        // 若取 mScopeOptions.get(0) 会误判成「单词」，导致记住的「例句」等范围被还原成单词。
        Settings s = Settings.getInstance(requireContext());
        ScopeOption prev = new ScopeOption(
                s.getHistorySearchBaseScope(), s.getHistorySearchAiButtonId(), "");

        mScopeOptions.clear();
        addBlockScope(SCOPE_WORD, Settings.PREVIEW_BLOCK_WORD, R.string.search_scope_word);
        addBlockScope(SCOPE_SENTENCE, Settings.PREVIEW_BLOCK_SENTENCE, R.string.search_scope_sentence);
        addBlockScope(SCOPE_DEFINITION, Settings.PREVIEW_BLOCK_DEFINITION, R.string.search_scope_definition);
        addBlockScope(SCOPE_NOTE, Settings.PREVIEW_BLOCK_NOTE, R.string.search_scope_note);
        addBlockScope(SCOPE_URL, Settings.PREVIEW_BLOCK_URL, R.string.search_scope_url);
        // 汇总所有预览项组里勾选了「作为搜索条件」的 AI 按钮；同名按钮合并为一项
        Settings settings = Settings.getInstance(requireContext());
        java.util.Set<String> seenNames = new java.util.HashSet<>();
        for (HistoryPreviewGroup group : settings.getPreviewGroups()) {
            for (HistoryActionConfig config : group.getActionConfigs()) {
                String name = config.getDisplayName();
                if (config.isSearchBy() && seenNames.add(name)) {
                    mScopeOptions.add(new ScopeOption(-1, name, name));
                }
            }
        }
        String[] labels = new String[mScopeOptions.size()];
        for (int i = 0; i < mScopeOptions.size(); i++) {
            labels[i] = mScopeOptions.get(i).label;
        }
        ArrayAdapter<String> scopeAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, labels);
        scopeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mSearchScope.setAdapter(scopeAdapter);

        // 尽量恢复之前选中的范围；若被取消勾选导致消失，则回落到「单词」
        int newPos = 0;
        if (prev != null) {
            for (int i = 0; i < mScopeOptions.size(); i++) {
                ScopeOption option = mScopeOptions.get(i);
                boolean sameBase = option.baseScope == prev.baseScope;
                boolean sameId = option.aiButtonId == null
                        ? prev.aiButtonId == null : option.aiButtonId.equals(prev.aiButtonId);
                if (sameBase && sameId) {
                    newPos = i;
                    break;
                }
            }
        }
        mSearchScope.setSelection(newPos);
    }

    /** 保存当前选择的搜索范围（下次进入历史页时恢复）。 */
    private void saveSearchScope(int position) {
        ScopeOption scope = (position >= 0 && position < mScopeOptions.size())
                ? mScopeOptions.get(position) : null;
        if (scope == null) {
            return;
        }
        Settings s = Settings.getInstance(requireContext());
        s.setHistorySearchBaseScope(scope.baseScope);
        s.setHistorySearchAiButtonId(scope.aiButtonId == null ? "" : scope.aiButtonId);
    }

    // ==================== 搜索历史 ====================

    /** 记录本次搜索文本（进入历史卡片或按搜索键时调用）。 */
    private void saveCurrentSearch() {
        String text = mSearchInput.getText().toString().trim();
        if (!text.isEmpty()) {
            Settings.getInstance(requireContext()).addSearchHistory(text);
        }
    }

    /** 点击搜索框：弹出最近搜索历史（可点击填入、单条删除、清空）。 */
    private void showSearchHistoryPopup() {
        List<String> history = Settings.getInstance(requireContext()).getSearchHistory();
        if (history.isEmpty()) {
            return;
        }
        dismissSearchHistoryPopup();
        Context ctx = requireContext();
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);

        int primaryText = ctx.getResources().getColor(R.color.primary_text);
        int secondaryText = ctx.getResources().getColor(R.color.secondary_text);
        int dividerColor = 0x14000000;

        for (int i = 0; i < history.size(); i++) {
            final String item = history.get(i);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(8), dp(10), dp(8));
            row.setBackgroundResource(android.R.drawable.list_selector_background);

            // 历史时钟图标
            ImageView icon = new ImageView(ctx);
            icon.setImageResource(R.drawable.ic_search_history);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(16), dp(16));
            iconLp.rightMargin = dp(10);
            icon.setLayoutParams(iconLp);
            row.addView(icon);

            TextView text = new TextView(ctx);
            text.setText(item);
            text.setTextSize(14);
            text.setTextColor(primaryText);
            text.setSingleLine(true);
            text.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(text, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // 删除按钮：小圆角图标按钮
            TextView delete = new TextView(ctx);
            delete.setText("✕");
            delete.setTextSize(12);
            delete.setTextColor(secondaryText);
            delete.setGravity(Gravity.CENTER);
            delete.setBackgroundResource(R.drawable.history_card_btn_subtle);
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(dp(26), dp(26));
            delLp.leftMargin = dp(10);
            delete.setLayoutParams(delLp);
            row.addView(delete);

            row.setOnClickListener(v -> {
                mSearchInput.setText(item);
                mSearchInput.setSelection(item.length());
                dismissSearchHistoryPopup();
                applyFilterAndGroup();
            });
            delete.setOnClickListener(v -> {
                Settings.getInstance(ctx).removeSearchHistory(item);
                if (Settings.getInstance(ctx).getSearchHistory().isEmpty()) {
                    dismissSearchHistoryPopup();
                } else {
                    showSearchHistoryPopup();
                }
            });
            container.addView(row);

            // 项之间细分割线（最后一项与清空按钮之间保留）
            if (i < history.size() - 1) {
                View divider = new View(ctx);
                divider.setBackgroundColor(dividerColor);
                LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                divLp.leftMargin = dp(14);
                divLp.rightMargin = dp(14);
                container.addView(divider, divLp);
            }
        }

        TextView clear = new TextView(ctx);
        clear.setText(R.string.clear_search_history);
        clear.setGravity(Gravity.CENTER);
        clear.setTextSize(13);
        clear.setTextColor(secondaryText);
        clear.setPadding(dp(12), dp(12), dp(12), dp(12));
        clear.setBackgroundResource(android.R.drawable.list_selector_background);
        clear.setOnClickListener(v -> {
            Settings.getInstance(ctx).clearSearchHistory();
            dismissSearchHistoryPopup();
        });
        container.addView(clear);

        // 内容过多时限制高度，支持上下滚动；背景固定在滚动区域
        int maxHeight = (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.45);
        int estimated = history.size() * dp(46) + dp(56);
        int popupHeight = Math.min(estimated, maxHeight);
        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundResource(R.drawable.search_history_popup_background);
        scroll.setElevation(dp(8));
        scroll.setPadding(dp(6), dp(6), dp(6), dp(6));
        scroll.addView(container, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mSearchHistoryPopup = new PopupWindow(scroll,
                Math.max(mSearchInput.getWidth(), dp(240)), popupHeight);
        // 不抢窗口焦点：输入框保持可输入状态，同时弹窗内部仍可点击
        mSearchHistoryPopup.setFocusable(false);
        mSearchHistoryPopup.setTouchable(true);
        mSearchHistoryPopup.setOutsideTouchable(true);
        mSearchHistoryPopup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        mSearchHistoryPopup.showAsDropDown(mSearchInput);
    }

    private void dismissSearchHistoryPopup() {
        if (mSearchHistoryPopup != null && mSearchHistoryPopup.isShowing()) {
            mSearchHistoryPopup.dismiss();
        }
        mSearchHistoryPopup = null;
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    /** 加入一个区块搜索范围；区块配置里关闭「作为搜索条件」则跳过。 */
    private void addBlockScope(int baseScope, String blockKey, int labelRes) {
        com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig bc =
                Settings.getInstance(requireContext()).getPreviewBlockConfig(blockKey);
        if (bc == null || bc.isSearchBy()) {
            mScopeOptions.add(new ScopeOption(baseScope, null, getString(labelRes)));
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_history, container, false);
        mRecyclerView = root.findViewById(R.id.recycler_history);
        mEmptyView = root.findViewById(R.id.tv_history_empty);
        mSearchScope = root.findViewById(R.id.search_scope_spinner);
        mSearchInput = root.findViewById(R.id.search_input);
        mSearchClear = root.findViewById(R.id.search_clear);
        mBtnGroupToggle = root.findViewById(R.id.btn_toggle_groups);
        if (mBtnGroupToggle != null) {
            mBtnGroupToggle.setOnClickListener(v -> toggleAllGroups());
        }

        // 多选制作卡片：入口按钮 + 底部操作栏
        mBtnSelectHistory = root.findViewById(R.id.btn_select_history);
        mSelectionBar = root.findViewById(R.id.selection_bar);
        mTvSelectionCount = root.findViewById(R.id.tv_selection_count);
        mBtnSelectionAll = root.findViewById(R.id.btn_selection_all);
        mBtnMakeCards = root.findViewById(R.id.btn_make_cards);
        mSelectionMode = false;
        if (mSelectionBar != null) {
            mSelectionBar.setVisibility(View.GONE);
        }
        if (mBtnSelectHistory != null) {
            mBtnSelectHistory.setText(R.string.str_select_history);
            mBtnSelectHistory.setContentDescription(getString(R.string.str_select_history));
            mBtnSelectHistory.setTextColor(resolveThemeColor(android.R.attr.colorPrimary));
            mBtnSelectHistory.setOnClickListener(v -> toggleSelectionMode());
        }
        if (mBtnSelectionAll != null) {
            mBtnSelectionAll.setOnClickListener(v -> toggleSelectAllVisible());
        }
        if (mBtnMakeCards != null) {
            mBtnMakeCards.setEnabled(false);
            mBtnMakeCards.setAlpha(0.4f);
            mBtnMakeCards.setOnClickListener(v -> makeCardsFromSelection());
        }
        // 搜索范围初始化会触发 applyFilterAndGroup，执行器必须先就绪
        mBuildExecutor = Executors.newSingleThreadExecutor();
        mRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        // 列表尺寸不随内容变化，跳过每帧的 requestLayout 测量
        mRecyclerView.setHasFixedSize(true);
        mDividerDecoration = new DividerItemDecoration(requireContext(),
                LinearLayoutManager.VERTICAL);
        mDividerDecoration.setDrawable(ContextCompat.getDrawable(requireContext(),
                R.drawable.history_list_divider));

        // 搜索范围：单词 / 例句 / 释义 / 笔记 / 链接 / 每个AI按钮内容
        buildScopeOptions();
        mSearchScope.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                saveSearchScope(position);
                applyFilterAndGroup();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        mSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                mSearchClear.setVisibility(TextUtils.isEmpty(s) ? View.GONE : View.VISIBLE);
                // 保存搜索框内容：非空下次进入保留，清空则下次为空
                Settings.getInstance(requireContext()).setSearchInputText(s.toString());
                // 开始输入时收起搜索历史弹窗，避免遮挡
                dismissSearchHistoryPopup();
                // 防抖：延迟过滤，避免每敲一个字都全量遍历
                mSearchHandler.removeCallbacks(mSearchDebounceRunnable);
                mSearchHandler.postDelayed(mSearchDebounceRunnable, 150);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        mSearchClear.setOnClickListener(v -> {
            mSearchInput.setText("");
            mSearchClear.setVisibility(View.GONE);
            applyFilterAndGroup();
        });
        // 触摸搜索框（ACTION_UP）：弹出/收起最近搜索历史
        // 用 onTouch 而非 onClick，避免 EditText 首次点击只获焦不触发 click 导致要点两次
        mSearchInput.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                if (mSearchHistoryPopup != null && mSearchHistoryPopup.isShowing()) {
                    dismissSearchHistoryPopup();
                } else {
                    showSearchHistoryPopup();
                }
            }
            return false;
        });
        // 键盘搜索键：记录本次搜索
        mSearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                saveCurrentSearch();
                return true;
            }
            return false;
        });

        mAdapter = new HistoryAdapter(new HistoryAdapter.Callback() {
            @Override
            public void onItemClick(HistoryPOJO history) {
                saveCurrentSearch();
                Intent intent = new Intent(requireContext(), HistoryCardActivity.class);
                intent.putExtra(HistoryCardActivity.EXTRA_INITIAL_TIMESTAMP, history.getTimeStamp());
                // 把当前搜索条件带过去，卡片集合与顺序跟随搜索
                intent.putExtra(HistoryCardActivity.EXTRA_SEARCH_QUERY, mSearchInput.getText().toString().trim());
                int pos = mSearchScope.getSelectedItemPosition();
                ScopeOption scope = (pos >= 0 && pos < mScopeOptions.size()) ? mScopeOptions.get(pos) : null;
                if (scope != null) {
                    intent.putExtra(HistoryCardActivity.EXTRA_SEARCH_SCOPE, scope.baseScope);
                    intent.putExtra(HistoryCardActivity.EXTRA_SEARCH_AI_BUTTON_ID,
                            scope.aiButtonId == null ? "" : scope.aiButtonId);
                } else {
                    intent.putExtra(HistoryCardActivity.EXTRA_SEARCH_SCOPE, SCOPE_WORD);
                    intent.putExtra(HistoryCardActivity.EXTRA_SEARCH_AI_BUTTON_ID, "");
                }
                startActivity(intent);
            }

            @Override
            public void onItemLongClick(HistoryPOJO history) {
                confirmDelete(history);
            }
        });
        mAdapter.setSelectionListener(count -> updateSelectionBar());
        mRecyclerView.setAdapter(mAdapter);
        // 单击分组标题：折叠/展开该组；长按分组标题：时间 → 单词升序 → 单词降序 循环切换
        mAdapter.setOnHeaderClickListener(this::toggleGroupCollapse);
        mAdapter.setOnHeaderLongClickListener(header -> toggleGroupWordSort());
        // 滚动中不播放波形动画（进场/首次绑定播放一次）
        mRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                super.onScrollStateChanged(recyclerView, newState);
                mAdapter.setScrolling(newState != RecyclerView.SCROLL_STATE_IDLE);
            }
        });
        // 恢复上次搜索输入框内容（非空则保留，清空则下次为空）
        String savedSearch = Settings.getInstance(requireContext()).getSearchInputText();
        if (!savedSearch.isEmpty()) {
            mSearchInput.setText(savedSearch);
            mSearchInput.setSelection(savedSearch.length());
        }
        // 不在这里 reload：紧随其后的 onResume 会加载，否则首次进入会白跑两次全量查询 + 两次列表构建
        return root;
    }

    // ==================== 多选制作 Anki 卡片 ====================

    private void toggleSelectionMode() {
        if (mSelectionMode) {
            exitSelectionMode();
        } else {
            enterSelectionMode();
        }
    }

    private void enterSelectionMode() {
        if (mAdapter == null) {
            return;
        }
        dismissSearchHistoryPopup();
        hideKeyboardForSelection();
        mSelectionMode = true;
        mAdapter.setSelectionMode(true);
        if (mSelectionBar != null) {
            mSelectionBar.setVisibility(View.VISIBLE);
        }
        if (mBtnSelectHistory != null) {
            mBtnSelectHistory.setText(R.string.str_cancel_selection);
            mBtnSelectHistory.setContentDescription(getString(R.string.str_cancel_selection));
            mBtnSelectHistory.setTextColor(resolveThemeColor(android.R.attr.colorPrimary));
        }
        updateSelectionBar();
    }

    private void hideKeyboardForSelection() {
        if (mSearchInput == null) {
            return;
        }
        mSearchInput.clearFocus();
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) requireContext()
                        .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(mSearchInput.getWindowToken(), 0);
        }
    }

    private void exitSelectionMode() {
        if (!mSelectionMode) {
            return;
        }
        mSelectionMode = false;
        if (mAdapter != null) {
            mAdapter.setSelectionMode(false);
        }
        if (mSelectionBar != null) {
            mSelectionBar.setVisibility(View.GONE);
        }
        if (mBtnSelectHistory != null) {
            mBtnSelectHistory.setText(R.string.str_select_history);
            mBtnSelectHistory.setContentDescription(getString(R.string.str_select_history));
            mBtnSelectHistory.setTextColor(resolveThemeColor(android.R.attr.colorPrimary));
        }
    }

    private int resolveThemeColor(int attr) {
        android.util.TypedValue value = new android.util.TypedValue();
        if (requireContext().getTheme().resolveAttribute(attr, value, true)) {
            return value.data;
        }
        return ContextCompat.getColor(requireContext(), R.color.colorPrimary);
    }

    /** 解析主题的文字颜色（可能是 ColorStateList，不能直接当 color int 用）。 */
    private ColorStateList resolveThemeTextColor(int attr) {
        android.util.TypedValue value = new android.util.TypedValue();
        if (requireContext().getTheme().resolveAttribute(attr, value, true)) {
            if (value.resourceId != 0) {
                try {
                    ColorStateList csl = AppCompatResources.getColorStateList(
                            requireContext(), value.resourceId);
                    if (csl != null) {
                        return csl;
                    }
                } catch (Exception ignored) {
                }
            }
            if (value.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                    && value.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) {
                return ColorStateList.valueOf(value.data);
            }
        }
        return ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.primary_text));
    }

    private void updateSelectionBar() {
        if (!mSelectionMode || mAdapter == null) {
            return;
        }
        int count = mAdapter.getSelectedCount();
        if (mTvSelectionCount != null) {
            mTvSelectionCount.setText(getString(R.string.str_selected_count, count));
        }
        boolean idle = !mExporting && !mInitializingTts && !mLoadingDeckOptions;
        if (mBtnMakeCards != null) {
            boolean enabled = idle && count > 0;
            mBtnMakeCards.setEnabled(enabled);
            mBtnMakeCards.setAlpha(enabled ? 1f : 0.4f);
        }
        if (mBtnSelectionAll != null) {
            boolean hasVisible = !mAdapter.getVisibleRecords().isEmpty();
            boolean enabled = idle && hasVisible;
            mBtnSelectionAll.setEnabled(enabled);
            mBtnSelectionAll.setAlpha(enabled ? 1f : 0.4f);
            mBtnSelectionAll.setText(mAdapter.areAllVisibleSelected()
                    ? R.string.str_clear_selection : R.string.str_select_all);
        }
    }

    private void toggleSelectAllVisible() {
        if (mAdapter == null || mExporting) {
            return;
        }
        if (mAdapter.areAllVisibleSelected()) {
            mAdapter.clearSelection();
        } else {
            mAdapter.selectAllVisible();
        }
        updateSelectionBar();
    }

    private List<HistoryPOJO> selectedRecordsInOrder() {
        List<HistoryPOJO> result = new ArrayList<>();
        if (mAdapter == null) {
            return result;
        }
        Set<Long> selected = mAdapter.getSelectedTimestamps();
        for (HistoryPOJO history : mAllRecords) {
            if (selected.contains(history.getTimeStamp())) {
                result.add(history);
            }
        }
        return result;
    }

    private void makeCardsFromSelection() {
        if (mExporting || mInitializingTts || mLoadingDeckOptions) {
            return;
        }
        if (mAdapter == null || mAdapter.getSelectedCount() == 0) {
            Toast.makeText(requireContext(), R.string.str_no_records_selected,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!AnkiDroidHelper.isApiAvailable(requireContext())) {
            Toast.makeText(requireContext(), R.string.str_ankidroid_unavailable,
                    Toast.LENGTH_LONG).show();
            return;
        }
        AnkiDroidHelper helper = MyApplication.getAnkiDroid();
        if (helper.shouldRequestPermission()) {
            mPendingMakeCards = true;
            requestPermissions(new String[]{AddContentApi.READ_WRITE_PERMISSION},
                    REQUEST_ANKI_PERMISSION);
            return;
        }
        if (!isAnkiDroidRunning(helper)) {
            return;
        }
        loadDeckOptionsAndShowDialog();
    }

    private boolean isAnkiDroidRunning(AnkiDroidHelper helper) {
        try {
            if (helper.isAnkiDroidRunning()) {
                return true;
            }
        } catch (Exception ignored) {
        }
        Toast.makeText(requireContext(), R.string.str_ankidroid_unavailable,
                Toast.LENGTH_LONG).show();
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_ANKI_PERMISSION) {
            return;
        }
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (mPendingMakeCards) {
                mPendingMakeCards = false;
                if (isAdded()) {
                    loadDeckOptionsAndShowDialog();
                }
            }
        } else {
            mPendingMakeCards = false;
            if (isAdded()) {
                Toast.makeText(requireContext(), R.string.str_ankidroid_permission_needed,
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /** 先读取 AnkiDroid 的牌组列表，再打开制作卡片设置对话框。 */
    private void loadDeckOptionsAndShowDialog() {
        if (!isAdded() || mLoadingDeckOptions || mExporting || mInitializingTts) {
            return;
        }
        mLoadingDeckOptions = true;
        final int deckGeneration = ++mDeckLoadGeneration;
        updateSelectionBar();

        ProgressDialog progress = new ProgressDialog(requireContext());
        progress.setMessage(getString(R.string.str_history_deck_loading));
        progress.setCancelable(false);
        ColorThemeUtils.applyThemeToDialog(progress);
        progress.show();
        mExportProgressDialog = progress;

        new Thread(() -> {
            List<HistoryAnkiModel.DeckInfo> options = null;
            String error = null;
            try {
                AddContentApi api = MyApplication.getAnkiDroid().getApi();
                options = HistoryAnkiModel.loadDeckOptions(api);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final List<HistoryAnkiModel.DeckInfo> finalOptions = options;
            final String finalError = error;
            mSearchHandler.post(() -> {
                if (!isAdded() || deckGeneration != mDeckLoadGeneration) {
                    return;
                }
                mLoadingDeckOptions = false;
                dismissProgressDialog(mExportProgressDialog);
                mExportProgressDialog = null;
                updateSelectionBar();
                if (finalOptions == null || finalOptions.isEmpty()) {
                    String message = getString(R.string.str_history_deck_load_failed);
                    if (!TextUtils.isEmpty(finalError)) {
                        message += "\n" + finalError;
                    }
                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                    return;
                }
                showAudioModeDialog(finalOptions);
            });
        }, "history-deck-list").start();
    }

    /** 制作卡片设置：目标牌组 + 音频方式 + 对已保存卡片的处理方式。 */
    private void showAudioModeDialog(List<HistoryAnkiModel.DeckInfo> deckOptions) {
        if (!isAdded() || mAdapter == null || mAdapter.getSelectedCount() == 0
                || mExporting || mInitializingTts || deckOptions == null
                || deckOptions.isEmpty()) {
            return;
        }
        List<HistoryPOJO> selectedRecords = selectedRecordsInOrder();
        final int count = selectedRecords.size();
        int recorded = 0;
        for (HistoryPOJO history : selectedRecords) {
            if (history.getNoteId() > 0) {
                recorded++;
            }
        }
        final String[] audioItems = new String[]{
                getString(R.string.str_history_audio_sound),
                getString(R.string.str_history_audio_tts),
                getString(R.string.str_history_audio_none)
        };
        final String[] saveItems = new String[]{
                getString(R.string.str_history_save_new),
                getString(R.string.str_history_save_overwrite),
                getString(R.string.str_history_save_ignore)
        };
        final int[] selectedAudio = {0};
        // 默认覆盖，避免用户重复点击时产生重复卡片；没有 note id 时覆盖会自动按新增处理。
        final int[] selectedSave = {1};
        final int[] selectedDeck = {0};
        float density = getResources().getDisplayMetrics().density;
        int horizontal = (int) (20 * density);

        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(horizontal, (int) (6 * density), horizontal, 0);

        TextView message = new TextView(requireContext());
        message.setText(getString(R.string.str_history_audio_dialog_message,
                count, HistoryAnkiModel.MODEL_NAME)
                + "\n" + getString(R.string.str_history_saved_summary,
                recorded, Math.max(0, count - recorded)));
        message.setTextSize(14);
        message.setTextColor(resolveThemeTextColor(android.R.attr.textColorSecondary));
        message.setLineSpacing(0, 1.2f);
        content.addView(message, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        addDeckSelector(content, deckOptions, selectedDeck, density);
        addRadioGroup(content, R.string.str_history_audio_mode, audioItems, 0,
                selectedAudio, density);
        addRadioGroup(content, R.string.str_history_save_mode, saveItems, 1,
                selectedSave, density);

        ScrollView scroll = new ScrollView(requireContext());
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.str_history_audio_dialog_title)
                .setView(scroll)
                .setPositiveButton(R.string.str_history_audio_confirm, (d, which) -> {
                    HistoryAnkiExporter.AudioMode[] audioModes =
                            HistoryAnkiExporter.AudioMode.values();
                    HistoryAnkiExporter.SaveMode[] saveModes =
                            HistoryAnkiExporter.SaveMode.values();
                    if (selectedAudio[0] >= 0 && selectedAudio[0] < audioModes.length
                            && selectedSave[0] >= 0 && selectedSave[0] < saveModes.length
                            && selectedDeck[0] >= 0 && selectedDeck[0] < deckOptions.size()) {
                        HistoryAnkiModel.DeckInfo deck = deckOptions.get(selectedDeck[0]);
                        Settings.getInstance(requireContext()).setHistoryCardDeckId(deck.id);
                        beginExport(audioModes[selectedAudio[0]], saveModes[selectedSave[0]], deck);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        ColorThemeUtils.applyThemeToDialog(dialog);
        dialog.show();
    }

    /** 牌组选择：默认牌组排第一，恢复上次制作时选择的牌组。 */
    private void addDeckSelector(LinearLayout parent,
                                 List<HistoryAnkiModel.DeckInfo> deckOptions,
                                 int[] selected, float density) {
        TextView label = new TextView(requireContext());
        label.setText(R.string.str_history_deck);
        label.setTextSize(12);
        label.setTextColor(resolveThemeTextColor(android.R.attr.textColorSecondary));
        label.setPadding(0, (int) (12 * density), 0, 0);
        parent.addView(label);

        String[] names = new String[deckOptions.size()];
        int selectedIndex = 0;
        long savedDeckId = Settings.getInstance(requireContext()).getHistoryCardDeckId();
        for (int i = 0; i < deckOptions.size(); i++) {
            HistoryAnkiModel.DeckInfo deck = deckOptions.get(i);
            names[i] = deck.name;
            if (deck.id == savedDeckId) {
                selectedIndex = i;
            }
        }
        if (savedDeckId < 0) {
            for (int i = 0; i < deckOptions.size(); i++) {
                if (DefaultPlan.DEFAULT_DECK_NAME.equals(deckOptions.get(i).name)) {
                    selectedIndex = i;
                    break;
                }
            }
        }

        Spinner spinner = new Spinner(requireContext());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                R.layout.support_simple_spinner_dropdown_item, names);
        adapter.setDropDownViewResource(R.layout.support_simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selectedIndex, false);
        spinner.setPadding(0, (int) (4 * density), 0, (int) (4 * density));
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        spinnerParams.topMargin = (int) (4 * density);
        parent.addView(spinner, spinnerParams);
        selected[0] = selectedIndex;
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selected[0] = position;
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        TextView hint = new TextView(requireContext());
        hint.setText(R.string.str_history_deck_hint);
        hint.setTextSize(11);
        hint.setTextColor(resolveThemeTextColor(android.R.attr.textColorSecondary));
        hint.setPadding(0, (int) (4 * density), 0, 0);
        parent.addView(hint, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void addRadioGroup(LinearLayout parent, int labelRes, String[] items,
                               int defaultIndex, int[] selected, float density) {
        TextView label = new TextView(requireContext());
        label.setText(labelRes);
        label.setTextSize(12);
        label.setTextColor(resolveThemeTextColor(android.R.attr.textColorSecondary));
        label.setPadding(0, (int) (12 * density), 0, 0);
        parent.addView(label);

        RadioGroup group = new RadioGroup(requireContext());
        group.setOrientation(RadioGroup.VERTICAL);
        LinearLayout.LayoutParams groupParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        groupParams.topMargin = (int) (4 * density);
        parent.addView(group, groupParams);

        RadioButton[] buttons = new RadioButton[items.length];
        for (int i = 0; i < items.length; i++) {
            RadioButton button = new RadioButton(requireContext());
            button.setId(android.view.View.generateViewId());
            button.setText(items[i]);
            button.setTextSize(15);
            button.setTextColor(resolveThemeTextColor(android.R.attr.textColorPrimary));
            button.setPadding(0, (int) (6 * density), 0, (int) (6 * density));
            final int index = i;
            button.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    selected[0] = index;
                }
            });
            group.addView(button, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            buttons[i] = button;
        }
        selected[0] = defaultIndex;
        if (defaultIndex >= 0 && defaultIndex < buttons.length) {
            group.check(buttons[defaultIndex].getId());
        }
    }

    private void beginExport(HistoryAnkiExporter.AudioMode mode,
                             HistoryAnkiExporter.SaveMode saveMode,
                             HistoryAnkiModel.DeckInfo deck) {
        if (!isAdded() || mExporting || mInitializingTts || mode == null || saveMode == null
                || deck == null) {
            return;
        }
        List<HistoryPOJO> selected = selectedRecordsInOrder();
        if (selected.isEmpty()) {
            Toast.makeText(requireContext(), R.string.str_no_records_selected,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (mode == HistoryAnkiExporter.AudioMode.SOUND) {
            startTtsInit(selected, saveMode, deck);
        } else {
            startExportThread(selected, mode, saveMode, deck, null);
        }
    }

    /** 本地音频模式：先在 UI 线程初始化 TTS，再开始后台批量合成/制卡。 */
    private void startTtsInit(List<HistoryPOJO> selected,
                              HistoryAnkiExporter.SaveMode saveMode,
                              HistoryAnkiModel.DeckInfo deck) {
        if (!isAdded() || mExporting || mInitializingTts) {
            return;
        }
        mInitializingTts = true;
        updateSelectionBar();
        final int generation = ++mExportGeneration;

        ProgressDialog progress = new ProgressDialog(requireContext());
        progress.setMessage(getString(R.string.str_history_tts_init));
        progress.setCancelable(false);
        ColorThemeUtils.applyThemeToDialog(progress);
        progress.show();
        mExportProgressDialog = progress;

        final android.content.Context appContext =
                requireContext().getApplicationContext();
        final HistoryTtsAudio.InitCallback callback = new HistoryTtsAudio.InitCallback() {
            @Override
            public void onReady(HistoryTtsAudio audio) {
                mSearchHandler.post(() -> {
                    if (generation != mExportGeneration || !isAdded()) {
                        audio.shutdown();
                        return;
                    }
                    mInitializingTts = false;
                    dismissProgressDialog(mExportProgressDialog);
                    mExportProgressDialog = null;
                    startExportThread(selected, HistoryAnkiExporter.AudioMode.SOUND,
                            saveMode, deck, audio);
                });
            }

            @Override
            public void onFailed(HistoryTtsAudio audio) {
                audio.shutdown();
                mSearchHandler.post(() -> {
                    if (generation != mExportGeneration || !isAdded()) {
                        return;
                    }
                    mInitializingTts = false;
                    updateSelectionBar();
                    dismissProgressDialog(mExportProgressDialog);
                    mExportProgressDialog = null;
                    showTtsFallbackDialog(selected, saveMode, deck);
                });
            }
        };
        try {
            new HistoryTtsAudio(appContext, callback);
        } catch (Exception e) {
            mInitializingTts = false;
            updateSelectionBar();
            dismissProgressDialog(mExportProgressDialog);
            mExportProgressDialog = null;
            showTtsFallbackDialog(selected, saveMode, deck);
        }
    }

    private void showTtsFallbackDialog(List<HistoryPOJO> selected,
                                       HistoryAnkiExporter.SaveMode saveMode,
                                       HistoryAnkiModel.DeckInfo deck) {
        if (!isAdded()) {
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.str_history_audio_init_failed_title)
                .setMessage(R.string.str_history_audio_init_failed_message)
                .setPositiveButton(R.string.str_history_audio_use_tts,
                        (dialog, which) -> startExportThread(selected,
                                HistoryAnkiExporter.AudioMode.TTS, saveMode, deck, null))
                .setNegativeButton(android.R.string.cancel, (dialog, which) ->
                        updateSelectionBar())
                .show();
    }

    private void startExportThread(List<HistoryPOJO> selected,
                                   HistoryAnkiExporter.AudioMode mode,
                                   HistoryAnkiExporter.SaveMode saveMode,
                                   HistoryAnkiModel.DeckInfo deck,
                                   HistoryTtsAudio tts) {
        if (!isAdded() || mExporting || selected == null || selected.isEmpty()) {
            if (tts != null) {
                tts.shutdown();
            }
            return;
        }
        mInitializingTts = false;
        mExporting = true;
        updateSelectionBar();
        final int generation = ++mExportGeneration;
        final int total = selected.size();
        final boolean withLocalAudio = mode == HistoryAnkiExporter.AudioMode.SOUND;

        ProgressDialog progress = new ProgressDialog(requireContext());
        progress.setMessage(getString(withLocalAudio
                ? R.string.str_history_creating_with_audio : R.string.str_creating_cards));
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(total);
        progress.setProgress(0);
        progress.setCancelable(false);
        ColorThemeUtils.applyThemeToDialog(progress);
        progress.show();
        mExportProgressDialog = progress;

        final android.content.Context appContext =
                requireContext().getApplicationContext();
        new Thread(() -> {
            HistoryAnkiExporter.ExportResult result;
            try {
                result = HistoryAnkiExporter.export(appContext, selected, mode, saveMode, deck, tts,
                        (done, count) -> {
                            if (generation != mExportGeneration) {
                                return;
                            }
                            if (done != count && count > 20 && done % 5 != 0) {
                                return;
                            }
                            mSearchHandler.post(() -> {
                                if (generation != mExportGeneration || !isAdded()
                                        || mExportProgressDialog == null) {
                                    return;
                                }
                                mExportProgressDialog.setProgress(done);
                                mExportProgressDialog.setMessage(getString(withLocalAudio
                                        ? R.string.str_history_creating_with_audio_progress
                                        : R.string.str_creating_cards_progress, done, count));
                            });
                        });
            } catch (Exception e) {
                result = new HistoryAnkiExporter.ExportResult(0, 0, 0, selected.size(), 0,
                        e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(),
                        new HashSet<Long>());
            } finally {
                if (tts != null) {
                    tts.shutdown();
                }
            }
            HistoryAnkiExporter.ExportResult finalResult = result;
            mSearchHandler.post(() -> finishExport(generation, finalResult));
        }, "history-anki-export").start();
    }

    private void finishExport(int generation, HistoryAnkiExporter.ExportResult result) {
        if (generation != mExportGeneration || !isAdded()) {
            mExporting = false;
            if (isAdded() && mSelectionMode) {
                updateSelectionBar();
            }
            return;
        }
        dismissProgressDialog(mExportProgressDialog);
        mExportProgressDialog = null;
        mExporting = false;

        if (result != null && mAdapter != null && !result.handledTimestamps.isEmpty()) {
            mAdapter.removeSelections(result.handledTimestamps);
            // note id 已回写到这些记录：刷新列表项，立即显示「已添加到 Anki」标识
            mAdapter.notifyRecordsChanged(result.handledTimestamps);
        }
        if (result == null) {
            Toast.makeText(requireContext(), R.string.str_card_create_failed,
                    Toast.LENGTH_LONG).show();
            updateSelectionBar();
            return;
        }

        int handled = result.added + result.overwritten + result.ignored;
        if (handled > 0) {
            StringBuilder message = new StringBuilder(getString(
                    R.string.str_cards_saved_summary,
                    result.added, result.overwritten, result.ignored));
            if (result.failed > 0) {
                message.append(getString(R.string.str_cards_failed_suffix, result.failed));
            }
            if (result.audioFailed > 0) {
                message.append(getString(R.string.str_cards_audio_failed_suffix,
                        result.audioFailed));
            }
            Toast.makeText(requireContext(), message.toString(), Toast.LENGTH_LONG).show();
        } else {
            String message = getString(R.string.str_card_create_failed);
            if (!TextUtils.isEmpty(result.firstError)) {
                message += "\n" + result.firstError;
            }
            new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.str_card_create_failed)
                    .setMessage(message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        }

        if (mAdapter != null && mAdapter.getSelectedCount() == 0) {
            exitSelectionMode();
        } else {
            updateSelectionBar();
        }
    }

    /**
     * 重新加载历史数据（切换到本页 / 清空 / 删除 / 切换分组后调用）。
     */
    public void reload() {
        if (mRecyclerView == null) {
            return;
        }
        // 在 UI 线程预取文案，避免在后台线程调用 getString()
        mTodayStr = getString(R.string.str_today);
        mYesterdayStr = getString(R.string.str_yesterday);
        mBeforeYesterdayStr = getString(R.string.str_before_yesterday);
        mToday = LocalDate.now();
        // 只允许最后一次 reload 的结果落地（多次 onResume/清空可能并发加载）
        final int reloadGen = ++mReloadGeneration;
        new Thread(() -> {
            List<HistoryPOJO> list = ExternalDatabase.getInstance().getWordLookupHistory();
            // 复习数据也在这里一次取完：此前在 setData() 里查，等于每次搜索/折叠都在 UI 线程扫全表
            Map<String, long[]> reviews = ExternalDatabase.getInstance().getAllWordReviews();
            if (getActivity() == null) {
                return;
            }
            getActivity().runOnUiThread(() -> {
                if (reloadGen != mReloadGeneration || mRecyclerView == null) {
                    return;
                }
                mAllRecords = list;
                if (mAdapter != null) {
                    mAdapter.setWordReviews(reviews);
                    // 整页重新加载：允许卡片重新播放入场动画（搜索/折叠等增量更新不再重播）
                    mAdapter.resetAnimationSeen();
                    if (mAdapter.isSelectionMode()) {
                        Set<Long> validTimestamps = new HashSet<>();
                        for (HistoryPOJO history : list) {
                            validTimestamps.add(history.getTimeStamp());
                        }
                        mAdapter.retainSelections(validTimestamps);
                    }
                }
                if (list.isEmpty() && mSelectionMode) {
                    exitSelectionMode();
                }
                applyFilterAndGroup();
            });
        }).start();
    }

    /**
     * 按搜索 + 分组方式生成列表并刷新。
     * <p>
     * 过滤、分组（含按语言的文本识别）和 Diff 计算都在后台执行器里完成，
     * 主线程只负责最后的 dispatchUpdates，避免打开/输入搜索时卡列表。
     */
    private void applyFilterAndGroup() {
        ExecutorService executor = mBuildExecutor;
        if (mRecyclerView == null || mAdapter == null || executor == null || executor.isShutdown()) {
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        final Settings settings = Settings.getInstance(appContext);
        final int mode = settings.getHistoryGroupMode();
        final String aiButtonId = settings.getHistoryGroupAiButtonId();
        final boolean hideTitle = settings.getHistoryGroupHideTitle();
        final boolean allCollapsed = !hideTitle && settings.getHistoryGroupsAllCollapsed();
        final int wordSort = settings.getHistoryGroupWordSort();
        final String query = mSearchInput.getText().toString().trim();
        final int pos = mSearchScope.getSelectedItemPosition();
        final ScopeOption scope = (pos >= 0 && pos < mScopeOptions.size())
                ? mScopeOptions.get(pos) : mScopeOptions.isEmpty() ? null : mScopeOptions.get(SCOPE_WORD);
        // 快照：以下字段会在主线程被后续操作改写，后台任务只读快照
        final List<HistoryPOJO> records = mAllRecords;
        final Set<String> collapsedGroups = new HashSet<>(mCollapsedGroups);
        final LocalDate today = mToday;
        final String todayStr = mTodayStr;
        final String yesterdayStr = mYesterdayStr;
        final String beforeYesterdayStr = mBeforeYesterdayStr;
        final List<Object> oldItems = mAdapter.snapshotData();

        final int generation;
        synchronized (mBuildLock) {
            generation = ++mBuildGeneration;
        }
        try {
            executor.execute(() -> {
                if (isBuildStale(generation)) {
                    return;
                }
                // AI 按钮搜索：重建按钮名→配置缓存，保证配置最新（懒加载在首次匹配时生成）
                if (scope != null && scope.baseScope < 0) {
                    sConfigsByName = null;
                }
                List<HistoryPOJO> filtered = new ArrayList<>();
                for (HistoryPOJO history : records) {
                    if (scope == null
                            || matches(appContext, history,
                                    scope.baseScope, scope.aiButtonId, query)) {
                        filtered.add(history);
                    }
                }
                List<Object> items = buildGroupedItems(filtered, mode, aiButtonId, hideTitle,
                        allCollapsed, collapsedGroups,
                        today, todayStr, yesterdayStr, beforeYesterdayStr, wordSort);
                DiffUtil.DiffResult diff = HistoryAdapter.calculateDiff(oldItems, items);
                // 新一轮请求已提交：丢弃本次结果
                if (isBuildStale(generation)) {
                    return;
                }
                mRecyclerView.post(() -> {
                    if (isBuildStale(generation) || mRecyclerView == null
                            || mAdapter == null || !isAdded()) {
                        return;
                    }
                    // 非日期分组时右侧显示日期，日期分组时显示时间
                    mAdapter.setShowDate(mode != Settings.GROUP_MODE_DATE);
                    mAdapter.applyData(items, diff);
                    mEmptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                    applyDividerDecoration();
                    updateGroupToggleIcon();
                    updateSelectionBar();
                });
            });
        } catch (RejectedExecutionException ignored) {
            // 视图已销毁、执行器已关闭：本次结果无需应用
        }
    }

    /** 是否已有更新的一次构建请求（旧结果必须丢弃）。 */
    private boolean isBuildStale(int generation) {
        synchronized (mBuildLock) {
            return generation != mBuildGeneration;
        }
    }

    /** 点击分组标题：时间 → 单词升序 → 单词降序 → 时间 循环切换组内排序并刷新列表。 */
    private void toggleGroupWordSort() {
        Settings s = Settings.getInstance(requireContext());
        int next = (s.getHistoryGroupWordSort() + 1) % 3;
        s.setHistoryGroupWordSort(next);
        String label;
        switch (next) {
            case 1:
                label = getString(R.string.str_group_sort_word_asc);
                break;
            case 2:
                label = getString(R.string.str_group_sort_word_desc);
                break;
            default:
                label = getString(R.string.str_group_sort_time);
                break;
        }
        Toast.makeText(requireContext(), label, Toast.LENGTH_SHORT).show();
        applyFilterAndGroup();
    }

    /** 工具栏按钮：全部折叠/展开切换（状态持久化到 Settings）。 */
    private void toggleAllGroups() {
        Settings s = Settings.getInstance(requireContext());
        boolean all = s.getHistoryGroupsAllCollapsed();
        s.setHistoryGroupsAllCollapsed(!all);
        mCollapsedGroups.clear(); // 全部切换时清空单组折叠，进入统一的“全部”状态
        applyFilterAndGroup();
    }

    /** 工具栏按钮图标随“全部折叠”状态切换；false=展开态显示折叠图标，true=折叠态显示展开图标。 */
    private void updateGroupToggleIcon() {
        if (mBtnGroupToggle == null) {
            return;
        }
        boolean all = Settings.getInstance(requireContext()).getHistoryGroupsAllCollapsed();
        mBtnGroupToggle.setImageResource(all
                ? R.drawable.ic_ali_arrow_down
                : R.drawable.ic_ali_arrow_up);
        mBtnGroupToggle.setContentDescription(getString(all
                ? R.string.str_group_expand_all
                : R.string.str_group_collapse_all));
    }

    /** 单击分组标题：折叠/展开该分组并刷新列表。 */
    private void toggleGroupCollapse(String header) {
        Settings s = Settings.getInstance(requireContext());
        int mode = s.getHistoryGroupMode();
        if (s.getHistoryGroupsAllCollapsed()) {
            // 当前是“全部折叠”：点某一个展开，其余当前可见组保持折叠
            s.setHistoryGroupsAllCollapsed(false);
            mCollapsedGroups.clear();
            for (String other : currentGroupKeys()) {
                if (!other.equals(header)) {
                    mCollapsedGroups.add(collapseKey(mode, other));
                }
            }
        } else {
            String key = collapseKey(mode, header);
            if (!mCollapsedGroups.remove(key)) {
                mCollapsedGroups.add(key);
            }
        }
        applyFilterAndGroup();
    }

    /** 折叠标记键：按「分组方式 + 组头」区分，避免切换分组方式后误折叠。 */
    private static String collapseKey(int mode, String header) {
        return mode + "\u0000" + (header == null ? "" : header);
    }

    /**
     * 渲染时的折叠判定（纯函数，可在后台线程调用）：
     * 隐藏标题时永不折叠；“全部折叠”开启时一律折叠，否则查单组折叠。
     */
    private static boolean isCollapsedNow(boolean hideTitle, boolean allCollapsed, int mode,
                                          String key, Set<String> collapsedGroups) {
        if (hideTitle || key == null) {
            return false;
        }
        if (allCollapsed) {
            return true;
        }
        return collapsedGroups.contains(collapseKey(mode, key));
    }

    /** 当前搜索条件下可见分组的原始键列表（日期分组返回日期标题，其余返回分组键）。 */
    private List<String> currentGroupKeys() {
        Context context = requireContext();
        Settings s = Settings.getInstance(context);
        int mode = s.getHistoryGroupMode();
        String aiButtonId = s.getHistoryGroupAiButtonId();
        String query = mSearchInput.getText().toString().trim();
        int pos = mSearchScope.getSelectedItemPosition();
        ScopeOption scope = (pos >= 0 && pos < mScopeOptions.size())
                ? mScopeOptions.get(pos) : null;
        List<String> keys = new ArrayList<>();
        for (HistoryPOJO h : mAllRecords) {
            if (scope != null
                    && !matches(context, h, scope.baseScope, scope.aiButtonId, query)) {
                continue;
            }
            String k;
            if (mode == Settings.GROUP_MODE_DATE) {
                k = formatDateHeader(dateOf(h), mToday, mTodayStr, mYesterdayStr,
                        mBeforeYesterdayStr);
            } else {
                k = groupKeyOf(h, mode, aiButtonId);
            }
            if (!TextUtils.isEmpty(k) && !keys.contains(k)) {
                keys.add(k);
            }
        }
        return keys;
    }

    /** 项间分割线：开启「隐藏分割线」时移除，否则保留。 */
    private void applyDividerDecoration() {
        if (mRecyclerView == null || mDividerDecoration == null) {
            return;
        }
        mRecyclerView.removeItemDecoration(mDividerDecoration);
        if (!Settings.getInstance(requireContext()).getHistoryHideDivider()) {
            mRecyclerView.addItemDecoration(mDividerDecoration);
        }
    }

    /** 搜索匹配（历史卡片页也用同一套逻辑）。scopeBase<0 表示按某个 AI 按钮的内容搜。 */
    static boolean matches(Context context, HistoryPOJO history, int scopeBase, String aiButtonId, String query) {
        if (TextUtils.isEmpty(query)) {
            return true;
        }
        String field;
        if (scopeBase < 0) {
            // aiButtonId 此时是按钮名称（同名按钮在搜索范围里已合并）：
            // 在所有预览项组里找同名的按钮，任一按钮的内容匹配即命中
            if (context != null) {
                return matchesNamedButton(context, history, aiButtonId, query);
            }
            Map<String, String> actions = parseAiActions(history.getAiActionsJson());
            field = actions.get(aiButtonId);
        } else {
            switch (scopeBase) {
                case SCOPE_SENTENCE:
                    field = history.getSentence();
                    break;
                case SCOPE_DEFINITION:
                    // 释义搜索包含词典释义和 AI 句中释义
                    field = (history.getDefinition() == null ? "" : history.getDefinition())
                            + " " + (history.getAiDefinition() == null ? "" : history.getAiDefinition());
                    break;
                case SCOPE_NOTE:
                    field = history.getNote();
                    break;
                case SCOPE_URL:
                    field = history.getUrl();
                    break;
                case SCOPE_WORD:
                default:
                    field = history.getWord();
                    break;
            }
        }
        return field != null && field.toLowerCase().contains(query.toLowerCase());
    }

    /** 按按钮名称在所有预览项组里找同名按钮，任一按钮的内容匹配查询即命中。 */
    private static boolean matchesNamedButton(Context context, HistoryPOJO history,
                                              String buttonName, String query) {
        String lowerQuery = query.toLowerCase();
        List<HistoryActionConfig> configs = configsByName(context).get(buttonName);
        if (configs == null || configs.isEmpty()) {
            return false;
        }
        // 每条记录只解析一次 ai_actions，避免逐按钮重复反序列化
        Map<String, String> actions = parseAiActions(history.getAiActionsJson());
        for (HistoryActionConfig config : configs) {
            String content = actions.get(config.getId());
            if (TextUtils.isEmpty(content)) {
                content = resolveSharedAiContent(history, config);
            }
            if (content != null && content.toLowerCase().contains(lowerQuery)) {
                return true;
            }
        }
        return false;
    }

    /** 跨所有预览项组汇总的「按钮名 → 同名按钮配置」，懒加载缓存，供搜索匹配复用。 */
    private static Map<String, List<HistoryActionConfig>> configsByName(Context context) {
        if (sConfigsByName == null) {
            sConfigsByName = new HashMap<>();
            for (HistoryPreviewGroup group : Settings.getInstance(context).getPreviewGroups()) {
                for (HistoryActionConfig c : group.getActionConfigs()) {
                    List<HistoryActionConfig> list = sConfigsByName.get(c.getDisplayName());
                    if (list == null) {
                        list = new ArrayList<>();
                        sConfigsByName.put(c.getDisplayName(), list);
                    }
                    list.add(c);
                }
            }
        }
        return sConfigsByName;
    }

    /** 按 AI 按钮的共享条件从共享缓存读取内容（供搜索匹配）。 */
    private static String resolveSharedAiContent(HistoryPOJO history, HistoryActionConfig config) {
        if (config != null && !TextUtils.isEmpty(config.getShareKey())) {
            String shareKeyValue = "word".equals(config.getShareKey())
                    ? history.getWord() : history.getSentence();
            return ExternalDatabase.getInstance().getAiSharedContent(config.getId(), shareKeyValue);
        }
        return null;
    }

    private List<Object> buildGroupedItems(List<HistoryPOJO> list, int mode, String aiButtonId,
                                           boolean hideTitle, boolean allCollapsed,
                                           Set<String> collapsedGroups,
                                           LocalDate today, String todayStr, String yesterdayStr,
                                           String beforeYesterdayStr,
                                           int wordSort) {
        if (mode == Settings.GROUP_MODE_DATE) {
            return buildDateGrouped(list, hideTitle, allCollapsed, collapsedGroups,
                    today, todayStr, yesterdayStr, beforeYesterdayStr, wordSort);
        }
        // 按所选字段分组：组头=字段值，组按最新时间倒序；组内按 wordSort（时间/单词升/降序）
        // 分组键（尤其按语言时要跑文本识别）每张卡片只算一次，避免下面两轮重复计算
        Map<HistoryPOJO, String> keyByRecord = new HashMap<>();
        List<HistoryPOJO> ordered = orderForGroupMode(
                list, mode, aiButtonId, wordSort, keyByRecord);
        // 每组的卡片数（折叠时仍显示总数，取自未折叠前的全量记录）
        Map<String, Integer> groupCounts = new HashMap<>();
        for (HistoryPOJO history : ordered) {
            String k = keyByRecord.get(history);
            if (k != null) {
                groupCounts.put(k, groupCounts.getOrDefault(k, 0) + 1);
            }
        }
        List<Object> items = new ArrayList<>();
        String lastKey = null;
        for (HistoryPOJO history : ordered) {
            String key = keyByRecord.get(history);
            boolean collapsed = isCollapsedNow(hideTitle, allCollapsed, mode, key, collapsedGroups);
            if (!hideTitle && !key.equals(lastKey)) {
                items.add(new HistoryAdapter.Header(cleanHeader(key, 40), key,
                        groupCounts.getOrDefault(key, 0), collapsed));
                lastKey = key;
            }
            if (!collapsed) {
                items.add(history);
            }
        }
        return items;
    }

    /**
     * 按分组方式返回记录的滑动顺序：
     * 日期模式 = 时间倒序；字段模式 = 相同字段值排在一起，组按组内最新时间倒序；
     * 组内顺序可按单词升/降序调整（wordSort：0 时间，1 升序，2 降序）。
     * 历史卡片页也用这个顺序。
     */
    static List<HistoryPOJO> orderForGroupMode(List<HistoryPOJO> list, int mode, String aiButtonId,
                                               int wordSort) {
        return orderForGroupMode(list, mode, aiButtonId, wordSort, null);
    }

    /**
     * 同上；{@code keyOut} 非空时顺带返回每条记录的分组键，供调用方避免重复计算
     * （按语言分组时的分组键包含文本识别，重复计算代价明显）。
     */
    static List<HistoryPOJO> orderForGroupMode(List<HistoryPOJO> list, int mode, String aiButtonId,
                                               int wordSort, Map<HistoryPOJO, String> keyOut) {
        if (mode == Settings.GROUP_MODE_DATE) {
            return new ArrayList<>(list);
        }
        LinkedHashMap<String, List<HistoryPOJO>> groups = new LinkedHashMap<>();
        for (HistoryPOJO history : list) {
            String key = groupKeyOf(history, mode, aiButtonId);
            if (keyOut != null) {
                keyOut.put(history, key);
            }
            if (TextUtils.isEmpty(key)) {
                continue;
            }
            List<HistoryPOJO> group = groups.get(key);
            if (group == null) {
                group = new ArrayList<>();
                groups.put(key, group);
            }
            group.add(history);
        }
        // 组间顺序固定按「组内最新时间」倒序，需在组内重排前记录，避免组内换序影响组间顺序
        Map<String, Long> groupMaxTime = new HashMap<>();
        for (Map.Entry<String, List<HistoryPOJO>> e : groups.entrySet()) {
            long max = 0;
            for (HistoryPOJO h : e.getValue()) {
                max = Math.max(max, h.getTimeStamp());
            }
            groupMaxTime.put(e.getKey(), max);
        }
        for (List<HistoryPOJO> group : groups.values()) {
            sortGroupByWord(group, wordSort);
        }
        List<Map.Entry<String, List<HistoryPOJO>>> entries = new ArrayList<>(groups.entrySet());
        entries.sort((a, b) -> Long.compare(
                groupMaxTime.get(b.getKey()), groupMaxTime.get(a.getKey())));
        List<HistoryPOJO> result = new ArrayList<>();
        for (Map.Entry<String, List<HistoryPOJO>> entry : entries) {
            result.addAll(entry.getValue());
        }
        return result;
    }

    private List<Object> buildDateGrouped(List<HistoryPOJO> list, boolean hideTitle,
                                          boolean allCollapsed, Set<String> collapsedGroups,
                                          LocalDate today,
                                          String todayStr, String yesterdayStr,
                                          String beforeYesterdayStr,
                                          int wordSort) {
        List<Object> items = new ArrayList<>();
        if (list.isEmpty()) {
            return items;
        }
        // 按日期分桶（保持原时间倒序插入顺序）；单词升/降序时桶内再排
        LinkedHashMap<String, List<HistoryPOJO>> byDay = new LinkedHashMap<>();
        for (HistoryPOJO history : list) {
            String header = formatDateHeader(dateOf(history), today, todayStr,
                    yesterdayStr, beforeYesterdayStr);
            List<HistoryPOJO> day = byDay.get(header);
            if (day == null) {
                day = new ArrayList<>();
                byDay.put(header, day);
            }
            day.add(history);
        }
        for (Map.Entry<String, List<HistoryPOJO>> entry : byDay.entrySet()) {
            String header = entry.getKey();
            List<HistoryPOJO> day = entry.getValue();
            sortGroupByWord(day, wordSort);
            boolean collapsed = isCollapsedNow(hideTitle, allCollapsed,
                    Settings.GROUP_MODE_DATE, header, collapsedGroups);
            if (!hideTitle) {
                items.add(new HistoryAdapter.Header(header, header, day.size(), collapsed));
            }
            if (!collapsed) {
                items.addAll(day);
            }
        }
        return items;
    }

    private static LocalDate dateOf(HistoryPOJO history) {
        return Instant.ofEpochMilli(history.getTimeStamp())
                .atZone(ZoneId.systemDefault())
                .toLocalDate();
    }

    /** 组内按单词（去 HTML 后）升/降序排序；wordSort=0 时不改顺序。 */
    private static void sortGroupByWord(List<HistoryPOJO> group, int wordSort) {
        if (wordSort != 1 && wordSort != 2) {
            return;
        }
        group.sort((a, b) -> cleanSortWord(a.getWord()).compareTo(cleanSortWord(b.getWord())));
        if (wordSort == 2) {
            java.util.Collections.reverse(group);
        }
    }

    /** 用于单词排序的清洗：去 HTML、去首尾空白、转小写。 */
    private static String cleanSortWord(String word) {
        if (TextUtils.isEmpty(word)) {
            return "";
        }
        String s = word;
        try {
            s = Html.fromHtml(word, Html.FROM_HTML_MODE_LEGACY).toString();
        } catch (Exception ignored) {
        }
        return s.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static String groupKeyOf(HistoryPOJO history, int mode, String aiButtonId) {
        switch (mode) {
            case Settings.GROUP_MODE_WORD:
                return history.getWord();
            case Settings.GROUP_MODE_SENTENCE:
                return history.getSentence();
            case Settings.GROUP_MODE_LANGUAGE:
                return historyLangLabel(history);
            case Settings.GROUP_MODE_CHAR:
                return firstCharKey(history);
            case Settings.GROUP_MODE_AI_CONTENT: {
                Map<String, String> actions = parseAiActions(history.getAiActionsJson());
                return actions.get(aiButtonId);
            }
            default:
                return null;
        }
    }

    // ---------------- 按语言分组 ----------------

    /**
     * 卡片语言的可读组名。语言口径统一由 {@link LanguageResolver} 决定：
     * 记录显式语言 → 所属组语言 → 例句/单词文本识别 → 兜底，
     * 与卡片渲染、TTS、音素评分保持同一来源。
     */
    private static String historyLangLabel(HistoryPOJO history) {
        return LanguageResolver.label(LanguageResolver.of(history));
    }

    /**
     * 卡片首个字符分组键：取单词去掉 HTML/首尾空白后的首字符；字母统一大写（a/A 同组）。
     * 空词条返回 null（会被 orderForGroupMode 跳过）。
     */
    private static String firstCharKey(HistoryPOJO history) {
        if (history == null) {
            return null;
        }
        String w = history.getWord();
        if (TextUtils.isEmpty(w)) {
            return null;
        }
        String plain = w;
        try {
            plain = Html.fromHtml(w, Html.FROM_HTML_MODE_LEGACY).toString();
        } catch (Exception ignored) {
        }
        plain = plain.trim();
        if (plain.isEmpty()) {
            return null;
        }
        String first = plain.substring(0, 1);
        char c = first.charAt(0);
        if (Character.isLetter(c)) {
            first = String.valueOf(Character.toUpperCase(c));
        }
        return first;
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

    /** 组头文案：去掉 HTML/多余空白并截断，避免句子/释义太长占满整行。 */
    private static String cleanHeader(String raw, int maxLen) {
        if (TextUtils.isEmpty(raw)) {
            return "";
        }
        String s = raw;
        try {
            s = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString();
        } catch (Exception ignored) {
        }
        s = s.replaceAll("\\s+", " ").trim();
        if (s.length() > maxLen) {
            s = s.substring(0, maxLen) + "…";
        }
        return s;
    }

    private String formatDateHeader(LocalDate date, LocalDate today,
                                    String todayStr, String yesterdayStr,
                                    String beforeYesterdayStr) {
        if (date.equals(today)) {
            return todayStr;
        }
        if (date.equals(today.minusDays(1))) {
            return yesterdayStr;
        }
        if (date.equals(today.minusDays(2))) {
            return beforeYesterdayStr;
        }
        return date.format(org.threeten.bp.format.DateTimeFormatter
                .ofLocalizedDate(org.threeten.bp.format.FormatStyle.MEDIUM));
    }

    private void confirmDelete(HistoryPOJO history) {
        new AlertDialog.Builder(requireContext())
                .setMessage(R.string.str_delete_history_item)
                .setPositiveButton(R.string.str_delete, (dialog, which) -> {
                    boolean deleted =
                            ExternalDatabase.getInstance().deleteHistoryByTimestamp(history.getTimeStamp());
                    if (!deleted) {
                        // 一行都没删掉：说明时间戳对不上（或该记录已不存在），
                        // 把结果显式提示出来，避免"看起来删了其实没删"
                        Trace.e("HistoryDelete", "delete matched 0 rows, ts=" + history.getTimeStamp());
                        Toast.makeText(requireContext(), R.string.str_delete_failed,
                                Toast.LENGTH_SHORT).show();
                    }
                    reload();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
