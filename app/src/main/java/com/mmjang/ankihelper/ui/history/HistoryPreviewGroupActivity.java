package com.mmjang.ankihelper.ui.history;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.dict.LanguageCatalog;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.ui.plan.helper.ItemTouchHelperAdapter;
import com.mmjang.ankihelper.ui.plan.helper.ItemTouchHelperViewHolder;
import com.mmjang.ankihelper.ui.plan.helper.SimpleItemTouchHelperCallback;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 预览项组管理：列出全部预览项组，支持新增/重命名/删除。
 * 点击某个组进入该组的预览项管理（{@link HistoryActionManagerActivity}）。
 */
public class HistoryPreviewGroupActivity extends AppCompatActivity {

    private Settings mSettings;
    private RecyclerView mList;
    private GroupAdapter mAdapter;
    private List<HistoryPreviewGroup> mGroups = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        mSettings = Settings.getInstance(this);
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_preview_group);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.title_manage_preview_groups);

        mList = findViewById(R.id.group_list);
        mList.setLayoutManager(new LinearLayoutManager(this));
        mAdapter = new GroupAdapter();
        mList.setAdapter(mAdapter);
        // 长按上下拖动排序
        ItemTouchHelper.Callback callback = new SimpleItemTouchHelperCallback(mAdapter);
        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(callback);
        itemTouchHelper.attachToRecyclerView(mList);
        reload();

        FloatingActionButton fab = findViewById(R.id.add_group);
        fab.setOnClickListener(v -> showAddGroupDialog());
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // 从某个组的预览项管理返回后刷新列表（组名可能被重命名）
        reload();
    }

    private void reload() {
        mGroups = new ArrayList<>(mSettings.getPreviewGroups());
        mAdapter.notifyDataSetChanged();
    }

    // ==================== 新增 / 重命名 / 删除 ====================

    private void showAddGroupDialog() {
        showNameDialog(null);
    }

    private void showNameDialog(final HistoryPreviewGroup existing) {
        final EditText input = new EditText(this);
        input.setHint(R.string.str_input_group_name);
        if (existing != null) {
            input.setText(existing.getName());
            input.setSelection(input.getText().length());
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing != null ? R.string.str_rename_preview_group : R.string.str_new_preview_group)
                .setView(input)
                .setPositiveButton(R.string.str_confirm, (d, which) -> {
                    String name = input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        Toast.makeText(this, R.string.str_input_group_name, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (existing != null) {
                        existing.setName(name);
                        mSettings.savePreviewGroup(existing);
                    } else {
                        mSettings.addPreviewGroup(name);
                    }
                    reload();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();
    }

    private void showGroupMenu(final HistoryPreviewGroup group) {
        List<CharSequence> items = new ArrayList<>();
        items.add(getString(R.string.str_manage_preview_items));
        items.add(getString(R.string.str_set_preview_group_language));
        items.add(getString(R.string.str_rename_preview_group));
        if (!group.isDefault()) {
            items.add(getString(R.string.str_delete_preview_group));
        }
        new AlertDialog.Builder(this)
                .setTitle(group.getDisplayName())
                .setItems(items.toArray(new CharSequence[0]), (dialog, which) -> {
                    String item = items.get(which).toString();
                    if (item.equals(getString(R.string.str_manage_preview_items))) {
                        openGroupManager(group);
                    } else if (item.equals(getString(R.string.str_set_preview_group_language))) {
                        showLanguageDialog(group);
                    } else if (item.equals(getString(R.string.str_rename_preview_group))) {
                        showNameDialog(group);
                    } else if (item.equals(getString(R.string.str_delete_preview_group))) {
                        confirmDeleteGroup(group);
                    }
                })
                .show();
    }

    /** 给预览项组设置语言：查询后按例句语言自动选择该组。末位「未指定」清除设置。 */
    private void showLanguageDialog(final HistoryPreviewGroup group) {
        final LanguageCatalog.Entry[] entries = LanguageCatalog.entries();
        final String[] names = LanguageCatalog.displayNames();
        int checked = LanguageCatalog.indexOf(group.getLanguage());
        new AlertDialog.Builder(this)
                .setTitle(R.string.str_set_preview_group_language)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    group.setLanguage(entries[which].iso2);
                    mSettings.savePreviewGroup(group);
                    reload();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 语言代码对应的显示名（带国旗）；未指定返回空串。 */
    private String languageDisplayName(String code) {
        if (code == null || code.isEmpty()) {
            return "";
        }
        return LanguageCatalog.displayNameOf(code);
    }

    /** 进入某个预览项组的预览项管理。 */
    private void openGroupManager(HistoryPreviewGroup group) {
        Intent intent = new Intent(HistoryPreviewGroupActivity.this,
                HistoryActionManagerActivity.class);
        intent.putExtra(HistoryActionManagerActivity.EXTRA_GROUP_ID, group.getId());
        startActivityForResult(intent, 1);
    }

    private void confirmDeleteGroup(final HistoryPreviewGroup group) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.str_confirm_delete_preview_group, group.getDisplayName()))
                .setPositiveButton(R.string.str_delete, (dialog, which) -> {
                    boolean ok = mSettings.deletePreviewGroup(group.getId());
                    if (ok) {
                        // 引用该组的卡片回退到默认组
                        ExternalDatabase.getInstance().updateHistoryPreviewGroupByOldGroup(
                                group.getId(), HistoryPreviewGroup.DEFAULT_GROUP_ID);
                    }
                    reload();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ==================== Adapter ====================

    private class GroupAdapter extends RecyclerView.Adapter<GroupAdapter.VH>
            implements ItemTouchHelperAdapter {

        class VH extends RecyclerView.ViewHolder implements ItemTouchHelperViewHolder {
            final TextView name;
            final TextView hint;
            VH(@NonNull View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.group_name);
                hint = itemView.findViewById(R.id.group_hint);
            }

            @Override
            public void onItemSelected() {
                itemView.setBackgroundColor(Color.LTGRAY);
            }

            @Override
            public void onItemClear() {
                itemView.setBackgroundResource(R.drawable.history_card_btn_subtle);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(HistoryPreviewGroupActivity.this)
                    .inflate(R.layout.item_history_preview_group, parent, false);
            return new VH(view);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            final HistoryPreviewGroup group = mGroups.get(position);
            holder.name.setText(group.getDisplayName());
            String hint = group.isDefault()
                    ? getString(R.string.str_preview_group_default_hint)
                    : getString(R.string.str_preview_group_hint);
            String lang = group.getLanguage();
            if (!TextUtils.isEmpty(lang)) {
                hint = hint + "\n" + getString(R.string.str_preview_group_language,
                        languageDisplayName(lang));
            }
            holder.hint.setText(hint);
            // 单击弹出操作菜单（管理预览项/重命名/删除）；长按由 ItemTouchHelper 接管做拖动排序
            holder.itemView.setOnClickListener(v -> showGroupMenu(group));
        }

        @Override
        public int getItemCount() {
            return mGroups.size();
        }

        @Override
        public void onItemMove(int fromPosition, int toPosition) {
            if (fromPosition < 0 || fromPosition >= mGroups.size()
                    || toPosition < 0 || toPosition >= mGroups.size()) {
                return;
            }
            HistoryPreviewGroup moved = mGroups.remove(fromPosition);
            mGroups.add(toPosition, moved);
            notifyItemMoved(fromPosition, toPosition);
        }

        @Override
        public void onMoveFinished() {
            mSettings.savePreviewGroups(mGroups);
        }
    }
}
