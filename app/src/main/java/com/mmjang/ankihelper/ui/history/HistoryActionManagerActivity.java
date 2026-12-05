package com.mmjang.ankihelper.ui.history;

import android.os.Bundle;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.gson.Gson;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.ui.plan.helper.SimpleItemTouchHelperCallback;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 预览项管理（某个预览项组内）：预览区块（单词置顶不可移动、其余可拖动排序）+ AI 按钮配置（新增/编辑/删除）。
 * 通过 {@link #EXTRA_GROUP_ID} 指定操作哪个预览项组，缺省为默认组。
 */
public class HistoryActionManagerActivity extends AppCompatActivity {

    public static final String EXTRA_GROUP_ID = "extra_preview_group_id";

    private Settings mSettings;
    private HistoryPreviewGroup mGroup;
    private RecyclerView mList;
    private HistoryActionManagerAdapter mAdapter;
    private List<HistoryActionConfig> mConfigs;
    private List<String> mPreviewOrder;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        mSettings = Settings.getInstance(this);
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_action_manager);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        String groupId = getIntent().getStringExtra(EXTRA_GROUP_ID);
        if (groupId == null || groupId.isEmpty()) {
            groupId = HistoryPreviewGroup.DEFAULT_GROUP_ID;
        }
        mGroup = mSettings.getPreviewGroup(groupId);
        if (mGroup == null) {
            mGroup = mSettings.getDefaultPreviewGroup();
        }
        setTitle(getString(R.string.title_manage_action_buttons) + " · " + mGroup.getDisplayName());

        mConfigs = mGroup.getActionConfigs();
        mPreviewOrder = mGroup.getPreviewOrder();

        mList = findViewById(R.id.action_list);
        mList.setLayoutManager(new LinearLayoutManager(this));
        mAdapter = new HistoryActionManagerAdapter(this, mPreviewOrder, mConfigs, mGroup,
                new HistoryActionManagerAdapter.OnActionEditListener() {
                    @Override
                    public void onEdit(HistoryActionConfig config) {
                        showEditor(config);
                    }

                    @Override
                    public void onEditBlock(String blockKey) {
                        showBlockEditor(blockKey);
                    }
                });
        mAdapter.setOnMoveFinishedListener(() -> saveConfigs());
        mList.setAdapter(mAdapter);

        // 所有项（含单词）均可长按拖动排序
        ItemTouchHelper.Callback callback = new SimpleItemTouchHelperCallback(mAdapter);
        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(callback);
        itemTouchHelper.attachToRecyclerView(mList);

        FloatingActionButton fab = findViewById(R.id.add_action);
        fab.setOnClickListener(v -> showEditor(null));
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void saveConfigs() {
        mSettings.savePreviewGroup(mGroup);
    }

    private static final int REQUEST_EDIT_ACTION = 2001;
    private static final int REQUEST_EDIT_BLOCK = 2002;

    /** 新增（config==null）或编辑一个按钮配置：跳转全屏编辑页。 */
    private void showEditor(final HistoryActionConfig existing) {
        android.content.Intent intent = new android.content.Intent(this, HistoryActionEditActivity.class);
        java.util.ArrayList<String> existingTitles = new java.util.ArrayList<>();
        for (HistoryPreviewBlockConfig bc : mSettings.getPreviewBlockConfigs(mGroup.getId())) {
            existingTitles.add(blockDisplayTitle(bc));
        }
        for (HistoryActionConfig c : mConfigs) {
            if (existing != null && c == existing) {
                continue;
            }
            existingTitles.add(c.getDisplayName());
        }
        if (existing != null) {
            intent.putExtra(HistoryActionEditActivity.EXTRA_CONFIG_JSON, new Gson().toJson(existing));
            intent.putExtra(HistoryActionEditActivity.EXTRA_INDEX, mConfigs.indexOf(existing));
        } else {
            intent.putExtra(HistoryActionEditActivity.EXTRA_INDEX, -1);
        }
        intent.putStringArrayListExtra(HistoryActionEditActivity.EXTRA_EXISTING_TITLES, existingTitles);
        startActivityForResult(intent, REQUEST_EDIT_ACTION);
    }

    /** 编辑预览区块：跳转全屏编辑页。 */
    private void showBlockEditor(String blockKey) {
        HistoryPreviewBlockConfig config = mSettings.getPreviewBlockConfig(mGroup.getId(), blockKey);
        if (config == null) {
            return;
        }
        android.content.Intent intent = new android.content.Intent(this, HistoryPreviewBlockEditActivity.class);
        intent.putExtra(HistoryPreviewBlockEditActivity.EXTRA_CONFIG_JSON, new Gson().toJson(config));
        intent.putExtra(HistoryPreviewBlockEditActivity.EXTRA_GROUP_ID, mGroup.getId());
        java.util.ArrayList<String> existingTitles = new java.util.ArrayList<>();
        for (HistoryPreviewBlockConfig bc : mSettings.getPreviewBlockConfigs(mGroup.getId())) {
            if (bc.getBlockKey().equals(blockKey)) {
                continue;
            }
            existingTitles.add(blockDisplayTitle(bc));
        }
        for (HistoryActionConfig c : mConfigs) {
            existingTitles.add(c.getDisplayName());
        }
        intent.putStringArrayListExtra(HistoryPreviewBlockEditActivity.EXTRA_EXISTING_TITLES, existingTitles);
        startActivityForResult(intent, REQUEST_EDIT_BLOCK);
    }

    /** 区块显示标题：自定义标题为空时退回默认标签。 */
    private String blockDisplayTitle(HistoryPreviewBlockConfig bc) {
        if (bc != null && !TextUtils.isEmpty(bc.getTitle())) {
            return bc.getTitle();
        }
        String key = bc != null ? bc.getBlockKey() : "";
        if (Settings.PREVIEW_BLOCK_WORD.equals(key)) {
            return getString(R.string.search_scope_word);
        }
        if (Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            return getString(R.string.str_history_detail_sentence);
        }
        if (Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            String title = mSettings.getAiMeaningTitle(mGroup.getId());
            return TextUtils.isEmpty(title)
                    ? getString(R.string.str_ai_meaning) : title;
        }
        if (Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            return getString(R.string.str_history_detail_note);
        }
        if (Settings.PREVIEW_BLOCK_URL.equals(key)) {
            return getString(R.string.str_history_detail_url);
        }
        return key;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        if (requestCode == REQUEST_EDIT_ACTION) {
            if (data.getBooleanExtra(HistoryActionEditActivity.RESULT_DELETED, false)) {
                int index = data.getIntExtra(HistoryActionEditActivity.EXTRA_INDEX, -1);
                if (index >= 0 && index < mConfigs.size()) {
                    HistoryActionConfig removed = mConfigs.remove(index);
                    mPreviewOrder.remove(Settings.previewConfigKey(removed.getId()));
                    // 全组共享按钮：删除时从所有组移除
                    if (removed.isAllGroups()) {
                        mSettings.removeConfigFromAllGroups(removed.getId());
                    }
                }
                saveConfigs();
                mAdapter.refreshData();
                return;
            }
            String json = data.getStringExtra(HistoryActionEditActivity.RESULT_CONFIG_JSON);
            int index = data.getIntExtra(HistoryActionEditActivity.EXTRA_INDEX, -1);
            HistoryActionConfig config = new Gson().fromJson(json, HistoryActionConfig.class);
            if (config == null) {
                return;
            }
            if (index >= 0 && index < mConfigs.size()) {
                HistoryActionConfig oldConfig = mConfigs.get(index);
                mConfigs.set(index, config);
                // 之前是全组共享、现在取消：从其他组移除（当前组保留）
                if (oldConfig.isAllGroups() && !config.isAllGroups()) {
                    mSettings.removeConfigFromOtherGroups(config.getId(), mGroup.getId());
                }
            } else {
                mConfigs.add(config);
                mPreviewOrder.add(Settings.previewConfigKey(config.getId()));
            }
            // 全组共享：同步该按钮到所有预览项组
            if (config.isAllGroups()) {
                mSettings.syncConfigToAllGroups(config);
            }
            saveConfigs();
            mAdapter.refreshData();
        } else if (requestCode == REQUEST_EDIT_BLOCK) {
            String json = data.getStringExtra(HistoryPreviewBlockEditActivity.RESULT_CONFIG_JSON);
            HistoryPreviewBlockConfig config = new Gson().fromJson(json, HistoryPreviewBlockConfig.class);
            if (config != null) {
                saveBlockConfig(config);
                mAdapter.refreshData();
            }
        }
    }

    private void saveBlockConfig(HistoryPreviewBlockConfig modified) {
        List<HistoryPreviewBlockConfig> all = mSettings.getPreviewBlockConfigs(mGroup.getId());
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getBlockKey().equals(modified.getBlockKey())) {
                all.set(i, modified);
                break;
            }
        }
        mSettings.setPreviewBlockConfigs(mGroup.getId(), all);
    }
}
