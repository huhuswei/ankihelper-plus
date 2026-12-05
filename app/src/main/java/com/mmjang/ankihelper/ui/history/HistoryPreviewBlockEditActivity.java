package com.mmjang.ankihelper.ui.history;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.gson.Gson;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.util.ColorThemeUtils;

/**
 * 编辑预览区块配置（标题名/分组/搜索/默认展开/内容布局）。全屏滚动。
 */
public class HistoryPreviewBlockEditActivity extends AppCompatActivity {

    public static final String EXTRA_CONFIG_JSON = "config_json";
    public static final String EXTRA_EXISTING_TITLES = "existing_titles";
    public static final String EXTRA_GROUP_ID = "extra_preview_group_id";
    public static final String RESULT_CONFIG_JSON = "result_config_json";

    private HistoryPreviewBlockConfig mConfig;
    private java.util.List<String> mExistingTitles = new java.util.ArrayList<>();
    private String mGroupId;
    private boolean mIsDefinition;
    private EditText mTitle;
    private EditText mName;
    private EditText mPrompt;
    private CheckBox mGroupBy;
    private CheckBox mSearchBy;
    private CheckBox mHideTitleBar;
    private CheckBox mShowTitleBarBg;
    private CheckBox mExpand;
    private CheckBox mSelectable;
    private CheckBox mHideDivider;
    private CheckBox mSentenceAnalysis;
    private CheckBox mAutoVideoDict;
    private EditText mPaddingTop;
    private EditText mPaddingBottom;
    private EditText mPaddingLeft;
    private EditText mPaddingRight;
    private Spinner mAlign;
    /** 当前编辑的是否为例句区块：只有例句区块才显示「句子分析」设置。 */
    private boolean mIsSentence;
    /** 当前编辑的是否为链接区块：只有链接区块才显示「自动搜索视频词典」设置。 */
    private boolean mIsUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_preview_block_edit);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.title_edit_preview_block);

        String json = getIntent().getStringExtra(EXTRA_CONFIG_JSON);
        if (!TextUtils.isEmpty(json)) {
            mConfig = new Gson().fromJson(json, HistoryPreviewBlockConfig.class);
        }
        if (mConfig == null) {
            mConfig = new HistoryPreviewBlockConfig();
        }
        mGroupId = getIntent().getStringExtra(EXTRA_GROUP_ID);
        if (mGroupId == null || mGroupId.isEmpty()) {
            mGroupId = com.mmjang.ankihelper.data.history.HistoryPreviewGroup.DEFAULT_GROUP_ID;
        }
        mIsDefinition = com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_DEFINITION
                .equals(mConfig.getBlockKey());
        mIsSentence = com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_SENTENCE
                .equals(mConfig.getBlockKey());
        mIsUrl = com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_URL
                .equals(mConfig.getBlockKey());
        java.util.ArrayList<String> existing =
                getIntent().getStringArrayListExtra(EXTRA_EXISTING_TITLES);
        if (existing != null) {
            mExistingTitles = existing;
        }

        mTitle = findViewById(R.id.edit_title);
        mName = findViewById(R.id.edit_name);
        mPrompt = findViewById(R.id.edit_prompt);
        mGroupBy = findViewById(R.id.cb_group_by);
        mSearchBy = findViewById(R.id.cb_search_by);
        mHideTitleBar = findViewById(R.id.cb_hide_title_bar);
        mShowTitleBarBg = findViewById(R.id.cb_show_title_bar_bg);
        mExpand = findViewById(R.id.cb_expand);
        mSelectable = findViewById(R.id.cb_selectable);
        mHideDivider = findViewById(R.id.cb_hide_divider);
        mSentenceAnalysis = findViewById(R.id.cb_sentence_analysis);
        if (mSentenceAnalysis != null) {
            if (!mIsSentence) {
                // 只有例句区块提供「句子分析」设置
                mSentenceAnalysis.setVisibility(View.GONE);
            } else {
                mSentenceAnalysis.setVisibility(View.VISIBLE);
                mSentenceAnalysis.setChecked(mConfig.isSentenceAnalysis());
                // 能力由 LanguageProfiles 按组语言声明（英语/中文支持，新增语言只需注册 Profile）
                boolean supported = com.mmjang.ankihelper.data.language.LanguageProfiles
                        .supportsSentenceAnalysis(
                                com.mmjang.ankihelper.data.history.LanguageResolver.ofGroup(mGroupId));
                if (!supported) {
                    mSentenceAnalysis.setEnabled(false);
                    mSentenceAnalysis.setOnClickListener(v -> {
                        // disabled 的 CheckBox 不会触发点击，这里仅作兜底提示
                        android.widget.Toast.makeText(this,
                                R.string.str_sentence_analysis_only_supported,
                                android.widget.Toast.LENGTH_SHORT).show();
                    });
                }
            }
        }
        mAutoVideoDict = findViewById(R.id.cb_auto_video_dict);
        if (mAutoVideoDict != null) {
            if (mIsUrl) {
                mAutoVideoDict.setVisibility(View.VISIBLE);
                mAutoVideoDict.setChecked(mConfig.isAutoSearchVideoDict());
            } else {
                mAutoVideoDict.setVisibility(View.GONE);
            }
        }
        mPaddingTop = findViewById(R.id.et_padding_top);
        mPaddingBottom = findViewById(R.id.et_padding_bottom);
        mPaddingLeft = findViewById(R.id.et_padding_left);
        mPaddingRight = findViewById(R.id.et_padding_right);
        mAlign = findViewById(R.id.sp_align);

        if (mIsDefinition) {
            // AI 释义：标题使用 aiMeaningTitle，并显示按钮名/提示词（按预览项组独立配置）
            findViewById(R.id.label_name).setVisibility(View.VISIBLE);
            findViewById(R.id.edit_name).setVisibility(View.VISIBLE);
            findViewById(R.id.label_prompt).setVisibility(View.VISIBLE);
            findViewById(R.id.edit_prompt).setVisibility(View.VISIBLE);
            mTitle.setText(defaultBlockTitle());
            String name = com.mmjang.ankihelper.data.Settings.getInstance(this)
                    .getAiMeaningName(mGroupId);
            mName.setText(TextUtils.isEmpty(name) ? getString(R.string.str_ai_def_btn) : name);
            mPrompt.setText(com.mmjang.ankihelper.data.Settings.getInstance(this)
                    .getAiContextualSystemPrompt(mGroupId));
        } else {
            // 其它区块：标题框预填当前生效标题（自定义标题为空时用默认标签）
            String effectiveTitle = !TextUtils.isEmpty(mConfig.getTitle())
                    ? mConfig.getTitle() : defaultBlockTitle();
            mTitle.setText(effectiveTitle);
        }
        mGroupBy.setChecked(mConfig.isGroupBy());
        mSearchBy.setChecked(mConfig.isSearchBy());
        mHideTitleBar.setChecked(mConfig.isHideTitleBar());
        mShowTitleBarBg.setChecked(mConfig.isShowTitleBarBackground());
        mExpand.setChecked(mConfig.isExpanded());
        mSelectable.setChecked(mConfig.isSelectable());
        mHideDivider.setChecked(mConfig.isHideDivider());
        mPaddingTop.setText(String.valueOf(mConfig.getPaddingTop()));
        mPaddingBottom.setText(String.valueOf(mConfig.getPaddingBottom()));
        mPaddingLeft.setText(String.valueOf(mConfig.getPaddingLeft()));
        mPaddingRight.setText(String.valueOf(mConfig.getPaddingRight()));
        // 勾选「隐藏标题栏」时，默认展开置灰
        mHideTitleBar.setOnCheckedChangeListener((b, checked) -> updateDependentOptions());
        updateDependentOptions();

        String[] alignOptions = {
                getString(R.string.align_left),
                getString(R.string.align_center),
                getString(R.string.align_right)
        };
        ArrayAdapter<String> alignAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, alignOptions);
        alignAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mAlign.setAdapter(alignAdapter);
        String align = mConfig.getAlign();
        mAlign.setSelection("center".equals(align) ? 1 : "right".equals(align) ? 2 : 0);

        findViewById(R.id.btn_save).setOnClickListener(v -> save());
    }

    private void save() {
        String title = mTitle.getText().toString().trim();
        // 显示标题：自定义标题为空时退回默认标签
        String effective = !title.isEmpty() ? title : defaultBlockTitle();
        if (mExistingTitles.contains(effective)) {
            android.widget.Toast.makeText(this, R.string.toast_duplicate_title,
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (mIsDefinition) {
            // 释义：标题/按钮名/提示词写入该预览项组的 AI 释义设置；区块标题留空（显示时用 aiMeaningTitle）
            com.mmjang.ankihelper.data.Settings s = com.mmjang.ankihelper.data.Settings.getInstance(this);
            s.setAiMeaningTitle(mGroupId, title);
            s.setAiMeaningName(mGroupId, mName.getText().toString().trim());
            s.setAiContextualSystemPrompt(mGroupId, mPrompt.getText().toString().trim());
            mConfig.setTitle("");
        } else {
            mConfig.setTitle(title);
        }
        mConfig.setGroupBy(mGroupBy.isChecked());
        mConfig.setSearchBy(mSearchBy.isChecked());
        mConfig.setHideTitleBar(mHideTitleBar.isChecked());
        mConfig.setShowTitleBarBackground(mShowTitleBarBg.isChecked());
        mConfig.setExpanded(mExpand.isChecked());
        mConfig.setSelectable(mSelectable.isChecked());
        mConfig.setHideDivider(mHideDivider.isChecked());
        if (mSentenceAnalysis != null) {
            mConfig.setSentenceAnalysis(mSentenceAnalysis.isChecked());
        }
        if (mAutoVideoDict != null) {
            mConfig.setAutoSearchVideoDict(mAutoVideoDict.isChecked());
        }
        mConfig.setPaddingTop(parsePadding(mPaddingTop));
        mConfig.setPaddingBottom(parsePadding(mPaddingBottom));
        mConfig.setPaddingLeft(parsePadding(mPaddingLeft));
        mConfig.setPaddingRight(parsePadding(mPaddingRight));
        mConfig.setAlign(mAlign.getSelectedItemPosition() == 1 ? "center"
                : mAlign.getSelectedItemPosition() == 2 ? "right" : "left");

        android.content.Intent data = new android.content.Intent();
        data.putExtra(RESULT_CONFIG_JSON, new Gson().toJson(mConfig));
        setResult(RESULT_OK, data);
        finish();
    }

    /** 勾选隐藏标题栏后，默认展开无意义，置灰。 */
    private void updateDependentOptions() {
        mExpand.setEnabled(!mHideTitleBar.isChecked());
    }

    /** 解析内距输入（dp）；空或非法返回 0。 */
    private int parsePadding(EditText et) {
        try {
            return Integer.parseInt(et.getText().toString().trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private String defaultBlockTitle() {
        String key = mConfig.getBlockKey();
        if (com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_WORD.equals(key)) {
            return getString(R.string.search_scope_word);
        }
        if (com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            return getString(R.string.str_history_detail_sentence);
        }
        if (com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            String title = com.mmjang.ankihelper.data.Settings.getInstance(this)
                    .getAiMeaningTitle(mGroupId);
            return TextUtils.isEmpty(title)
                    ? getString(R.string.str_ai_meaning) : title;
        }
        if (com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            return getString(R.string.str_history_detail_note);
        }
        if (com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_URL.equals(key)) {
            return getString(R.string.str_history_detail_url);
        }
        return key;
    }

    @Override
    public boolean onCreateOptionsMenu(@NonNull android.view.Menu menu) {
        getMenuInflater().inflate(R.menu.menu_history_preview_block_edit, menu);
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        }
        if (id == R.id.menu_item_save) {
            save();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
