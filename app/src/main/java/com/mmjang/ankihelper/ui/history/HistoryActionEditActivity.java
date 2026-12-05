package com.mmjang.ankihelper.ui.history;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.gson.Gson;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.speech.PhonemeDictManager;
import com.mmjang.ankihelper.util.ColorThemeUtils;

/**
 * 编辑/新增 AI 按钮配置。全屏滚动，避免对话框内容被挤出。
 */
public class HistoryActionEditActivity extends AppCompatActivity {

    public static final String EXTRA_CONFIG_JSON = "config_json"; // null 表示新增
    public static final String EXTRA_INDEX = "index";             // -1 表示新增
    public static final String EXTRA_EXISTING_TITLES = "existing_titles";
    public static final String RESULT_CONFIG_JSON = "result_config_json";
    public static final String RESULT_DELETED = "result_deleted";

    private HistoryActionConfig mExisting;
    private java.util.List<String> mExistingTitles = new java.util.ArrayList<>();
    private EditText mTitle;
    private EditText mName;
    private EditText mPrompt;
    private CheckBox mGroupBy;
    private CheckBox mSearchBy;
    private CheckBox mHideTitleBar;
    private CheckBox mShowTitleBarBg;
    private CheckBox mExpand;
    private CheckBox mSelectable;
    private CheckBox mAppend;
    private CheckBox mAutoFetch;
    private CheckBox mHideDivider;
    private CheckBox mShowInAllGroups;
    private EditText mPaddingTop;
    private EditText mPaddingBottom;
    private EditText mPaddingLeft;
    private EditText mPaddingRight;
    private Spinner mShare;
    private Spinner mAlign;
    private CheckBox mPhonemeDict;
    private LinearLayout mPhonemeDictContainer;
    private final java.util.List<String> mSelectedDictKeys = new java.util.ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_action_edit);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(getIntent().getIntExtra(EXTRA_INDEX, -1) < 0
                ? R.string.title_add_action_button : R.string.title_edit_action_button);

        String json = getIntent().getStringExtra(EXTRA_CONFIG_JSON);
        if (!TextUtils.isEmpty(json)) {
            mExisting = new Gson().fromJson(json, HistoryActionConfig.class);
        }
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
        mAppend = findViewById(R.id.cb_append);
        mAutoFetch = findViewById(R.id.cb_auto_fetch);
        mHideDivider = findViewById(R.id.cb_hide_divider);
        mShowInAllGroups = findViewById(R.id.cb_show_in_all_groups);
        mPaddingTop = findViewById(R.id.et_padding_top);
        mPaddingBottom = findViewById(R.id.et_padding_bottom);
        mPaddingLeft = findViewById(R.id.et_padding_left);
        mPaddingRight = findViewById(R.id.et_padding_right);
        mShare = findViewById(R.id.sp_share);
        mAlign = findViewById(R.id.sp_align);
        mPhonemeDict = findViewById(R.id.cb_local_phoneme);
        mPhonemeDictContainer = findViewById(R.id.local_phoneme_dicts_container);
        mPhonemeDict.setChecked(mExisting != null && mExisting.isPhonemeDictEnabled());
        if (mExisting != null && mExisting.getPhonemeDictKeys() != null) {
            mSelectedDictKeys.addAll(mExisting.getPhonemeDictKeys());
        }
        mPhonemeDict.setOnCheckedChangeListener((b, checked) -> refreshPhonemeDictContainer());
        refreshPhonemeDictContainer();

        mTitle.setText(mExisting != null ? mExisting.getTitle() : "");
        mName.setText(mExisting != null ? mExisting.getName() : "");
        mPrompt.setText(mExisting != null ? mExisting.getPrompt() : "");
        mGroupBy.setChecked(mExisting != null && mExisting.isGroupBy());
        mSearchBy.setChecked(mExisting == null || mExisting.isSearchBy());
        mHideTitleBar.setChecked(mExisting != null && mExisting.isHideTitleBar());
        mShowTitleBarBg.setChecked(mExisting == null || mExisting.isShowTitleBarBackground());
        mExpand.setChecked(mExisting == null || mExisting.isExpanded());
        mSelectable.setChecked(mExisting != null && mExisting.isSelectable());
        mAppend.setChecked(mExisting != null && mExisting.isAppend());
        mAutoFetch.setChecked(mExisting != null && mExisting.isAutoFetch());
        mHideDivider.setChecked(mExisting != null && mExisting.isHideDivider());
        mShowInAllGroups.setChecked(mExisting != null && mExisting.isAllGroups());
        mPaddingTop.setText(String.valueOf(mExisting != null ? mExisting.getPaddingTop() : 0));
        mPaddingBottom.setText(String.valueOf(mExisting != null ? mExisting.getPaddingBottom() : 0));
        mPaddingLeft.setText(String.valueOf(mExisting != null ? mExisting.getPaddingLeft() : 0));
        mPaddingRight.setText(String.valueOf(mExisting != null ? mExisting.getPaddingRight() : 0));
        // 勾选「隐藏标题栏」时，默认展开/追加对话置灰
        mHideTitleBar.setOnCheckedChangeListener((b, checked) -> updateDependentOptions());
        updateDependentOptions();

        // 共享条件名称跟随单词/例句的自定义标题
        String[] shareOptions = {
                getString(R.string.share_none),
                getString(R.string.share_by_word, blockTitle(com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_WORD)),
                getString(R.string.share_by_sentence, blockTitle(com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_SENTENCE))
        };
        ArrayAdapter<String> shareAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, shareOptions);
        shareAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mShare.setAdapter(shareAdapter);
        String shareKey = mExisting != null ? mExisting.getShareKey() : "";
        mShare.setSelection("word".equals(shareKey) ? 1 : "sentence".equals(shareKey) ? 2 : 0);

        String[] alignOptions = {
                getString(R.string.align_left),
                getString(R.string.align_center),
                getString(R.string.align_right)
        };
        ArrayAdapter<String> alignAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, alignOptions);
        alignAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mAlign.setAdapter(alignAdapter);
        String align = mExisting != null ? mExisting.getAlign() : "left";
        mAlign.setSelection("center".equals(align) ? 1 : "right".equals(align) ? 2 : 0);

        findViewById(R.id.btn_save).setOnClickListener(v -> save());
    }

    /** 勾选隐藏标题栏后，默认展开/追加对话无意义，置灰。 */
    private void updateDependentOptions() {
        boolean hidden = mHideTitleBar.isChecked();
        mExpand.setEnabled(!hidden);
        mAppend.setEnabled(!hidden);
    }

    /** 勾选「音素词典」后列出已下载的音素词典（多选），未勾选时隐藏。 */
    private void refreshPhonemeDictContainer() {
        mPhonemeDictContainer.removeAllViews();
        if (!mPhonemeDict.isChecked()) {
            mPhonemeDictContainer.setVisibility(View.GONE);
            return;
        }
        java.util.List<PhonemeDictManager.DictInfo> downloaded = new java.util.ArrayList<>();
        for (PhonemeDictManager.DictInfo info : PhonemeDictManager.getDicts()) {
            if (PhonemeDictManager.isDictReady(this, info.key)) {
                downloaded.add(info);
            }
        }
        if (downloaded.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText(R.string.str_phoneme_dict_missing);
            tv.setTextColor(getResources().getColor(R.color.secondary_text));
            tv.setTextSize(13);
            mPhonemeDictContainer.addView(tv);
            mPhonemeDictContainer.setVisibility(View.VISIBLE);
            return;
        }
        for (PhonemeDictManager.DictInfo info : downloaded) {
            CheckBox cb = new CheckBox(this);
            cb.setText(info.displayName);
            cb.setTag(info.key);
            cb.setChecked(mSelectedDictKeys.contains(info.key));
            mPhonemeDictContainer.addView(cb);
        }
        mPhonemeDictContainer.setVisibility(View.VISIBLE);
    }


    /** 解析内距输入（dp）；空或非法返回 0。 */
    private int parsePadding(EditText et) {
        try {
            return Integer.parseInt(et.getText().toString().trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private void save() {
        String prompt = mPrompt.getText().toString().trim();
        // 启用了本地资源（音素词典）时允许提示词为空：卡片未命中音标且提示词为空时不会请求 AI
        if (prompt.isEmpty() && !mPhonemeDict.isChecked()) {
            Toast.makeText(this, R.string.toast_action_prompt_required, Toast.LENGTH_SHORT).show();
            return;
        }
        String title = mTitle.getText().toString().trim();
        String name = mName.getText().toString().trim();
        // 显示标题：标题为空时退回按钮名
        String effective = !title.isEmpty() ? title : (!name.isEmpty() ? name : "AI");
        if (mExistingTitles.contains(effective)) {
            Toast.makeText(this, R.string.toast_duplicate_title, Toast.LENGTH_SHORT).show();
            return;
        }
        // 勾选「显示在所有组」时，检查所有预览项组是否已有同名项，避免跨组重名
        if (mShowInAllGroups.isChecked()
                && com.mmjang.ankihelper.data.Settings.getInstance(this)
                        .hasActionConfigName(effective, mExisting != null ? mExisting.getId() : null)) {
            Toast.makeText(this, R.string.toast_duplicate_title, Toast.LENGTH_SHORT).show();
            return;
        }
        HistoryActionConfig config = mExisting != null ? mExisting : new HistoryActionConfig();
        config.setTitle(title);
        config.setName(name);
        config.setPrompt(prompt);
        config.setGroupBy(mGroupBy.isChecked());
        config.setSearchBy(mSearchBy.isChecked());
        config.setHideTitleBar(mHideTitleBar.isChecked());
        config.setShowTitleBarBackground(mShowTitleBarBg.isChecked());
        config.setExpanded(mExpand.isChecked());
        config.setSelectable(mSelectable.isChecked());
        config.setAppend(mAppend.isChecked());
        config.setAutoFetch(mAutoFetch.isChecked());
        config.setHideDivider(mHideDivider.isChecked());
        config.setAllGroups(mShowInAllGroups.isChecked());
        config.setPaddingTop(parsePadding(mPaddingTop));
        config.setPaddingBottom(parsePadding(mPaddingBottom));
        config.setPaddingLeft(parsePadding(mPaddingLeft));
        config.setPaddingRight(parsePadding(mPaddingRight));
        config.setShareKey(mShare.getSelectedItemPosition() == 1 ? "word"
                : mShare.getSelectedItemPosition() == 2 ? "sentence" : "");
        config.setAlign(mAlign.getSelectedItemPosition() == 1 ? "center"
                : mAlign.getSelectedItemPosition() == 2 ? "right" : "left");
        config.setPhonemeDictEnabled(mPhonemeDict.isChecked());
        java.util.List<String> dictKeys = new java.util.ArrayList<>();
        for (int i = 0; i < mPhonemeDictContainer.getChildCount(); i++) {
            View child = mPhonemeDictContainer.getChildAt(i);
            if (child instanceof CheckBox) {
                CheckBox cb = (CheckBox) child;
                if (cb.isChecked() && cb.getTag() instanceof String) {
                    dictKeys.add((String) cb.getTag());
                }
            }
        }
        config.setPhonemeDictKeys(dictKeys);

        android.content.Intent data = new android.content.Intent();
        data.putExtra(RESULT_CONFIG_JSON, new Gson().toJson(config));
        data.putExtra(EXTRA_INDEX, getIntent().getIntExtra(EXTRA_INDEX, -1));
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    public boolean onCreateOptionsMenu(@NonNull android.view.Menu menu) {
        getMenuInflater().inflate(R.menu.menu_history_action_edit, menu);
        // 删除按钮仅编辑已有配置时显示（新增没有可删的）
        android.view.MenuItem delete = menu.findItem(R.id.action_delete);
        if (delete != null) {
            delete.setVisible(mExisting != null);
        }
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
        if (id == R.id.action_delete) {
            confirmDelete();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** 区块标题：自定义标题为空时退回默认标签。 */
    private String blockTitle(String blockKey) {
        com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig bc =
                com.mmjang.ankihelper.data.Settings.getInstance(this).getPreviewBlockConfig(blockKey);
        if (bc != null && !TextUtils.isEmpty(bc.getTitle())) {
            return bc.getTitle();
        }
        if (com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_WORD.equals(blockKey)) {
            return getString(R.string.search_scope_word);
        }
        if (com.mmjang.ankihelper.data.Settings.PREVIEW_BLOCK_SENTENCE.equals(blockKey)) {
            return getString(R.string.str_history_detail_sentence);
        }
        return "";
    }

    private void confirmDelete() {
        String name = mExisting != null ? mExisting.getDisplayName() : "";
        String message;
        if (mExisting != null && mExisting.isAllGroups()) {
            // 全组共享按钮：删除会影响所有预览项组，提示影响范围
            message = getString(R.string.confirm_delete_all_groups);
        } else {
            message = getString(R.string.confirm_delete_action_button, name);
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.str_delete)
                .setMessage(message)
                .setPositiveButton(R.string.str_delete, (dialog, which) -> {
                    android.content.Intent data = new android.content.Intent();
                    data.putExtra(RESULT_DELETED, true);
                    data.putExtra(EXTRA_INDEX, getIntent().getIntExtra(EXTRA_INDEX, -1));
                    setResult(RESULT_OK, data);
                    finish();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
