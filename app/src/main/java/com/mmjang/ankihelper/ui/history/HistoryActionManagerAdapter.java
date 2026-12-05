package com.mmjang.ankihelper.ui.history;

import android.app.Activity;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.ui.plan.helper.ItemTouchHelperAdapter;
import com.mmjang.ankihelper.ui.plan.helper.ItemTouchHelperViewHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * 预览项管理列表：预览区块 + 每个 AI 按钮配置项。
 * 所有项（含单词）都可长按拖动排序；仅 AI 按钮配置项支持编辑/删除。
 */
public class HistoryActionManagerAdapter extends RecyclerView.Adapter<HistoryActionManagerAdapter.RowViewHolder>
        implements ItemTouchHelperAdapter {

    interface OnActionEditListener {
        void onEdit(HistoryActionConfig config);

        void onEditBlock(String blockKey);
    }

    private static final int TYPE_BLOCK = 0;
    private static final int TYPE_CONFIG = 1;

    private final Activity mActivity;
    private final HistoryPreviewGroup mGroup;
    private final List<String> mOrder;
    private final List<HistoryActionConfig> mConfigs;
    private final OnActionEditListener mEditListener;
    private Runnable mOnMoveFinishedListener;
    private List<Row> mFlat = new ArrayList<>();

    /** 列表行：预览区块 或 AI 按钮配置项。 */
    private static class Row {
        final int type;
        final String key;
        final HistoryActionConfig config;

        Row(int type, String key, HistoryActionConfig config) {
            this.type = type;
            this.key = key;
            this.config = config;
        }
    }

    HistoryActionManagerAdapter(Activity activity, List<String> order,
                                List<HistoryActionConfig> configs,
                                HistoryPreviewGroup group,
                                OnActionEditListener editListener) {
        mActivity = activity;
        mOrder = order;
        mConfigs = configs;
        mGroup = group;
        mEditListener = editListener;
        rebuildFlat();
    }

    /** 重建展示列表：顺序即 {@code mOrder}，AI 按钮配置项按 id 找到对应配置。 */
    private void rebuildFlat() {
        mFlat.clear();
        for (String key : mOrder) {
            if (Settings.isPreviewConfigKey(key)) {
                HistoryActionConfig config = findConfig(Settings.previewConfigId(key));
                if (config != null) {
                    mFlat.add(new Row(TYPE_CONFIG, key, config));
                }
            } else {
                mFlat.add(new Row(TYPE_BLOCK, key, null));
            }
        }
    }

    /** 数据变化（增删改 AI 按钮）后刷新列表。 */
    void refreshData() {
        rebuildFlat();
        notifyDataSetChanged();
    }

    private HistoryActionConfig findConfig(String id) {
        if (id == null) {
            return null;
        }
        for (HistoryActionConfig c : mConfigs) {
            if (id.equals(c.getId())) {
                return c;
            }
        }
        return null;
    }

    @Override
    public int getItemCount() {
        return mFlat.size();
    }

    @NonNull
    @Override
    public RowViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_history_action_manager, parent, false);
        return new RowViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RowViewHolder holder, int position) {
        Row row = mFlat.get(position);
        if (row.type == TYPE_BLOCK) {
            bindBlock(holder, row);
        } else {
            bindConfig(holder, row);
        }
    }

    // ==================== 预览区块行 ====================

    private void bindBlock(RowViewHolder holder, Row row) {
        String key = row.key;
        holder.actionTitle.setText(blockName(key));
        holder.actionName.setText(blockSubtitle(key));
        holder.actionPromptPreview.setText("");
        // 区块也支持分组/搜索标记
        HistoryPreviewBlockConfig blockConfig = Settings.getInstance(mActivity)
                .getPreviewBlockConfig(mGroup.getId(), key);
        holder.badgeGroupBy.setVisibility(blockConfig.isGroupBy() ? View.VISIBLE : View.GONE);
        holder.badgeSearchBy.setVisibility(blockConfig.isSearchBy() ? View.VISIBLE : View.GONE);
        // 固有项标记：灰色「固定」徽章，表示固定区块；固有项不涉及「全组」
        holder.badgeType.setVisibility(View.VISIBLE);
        holder.badgeType.setText(R.string.badge_builtin);
        holder.badgeType.setTextColor(0xFF9E9E9E);
        holder.badgeType.setBackgroundResource(R.drawable.badge_builtin_bg);
        holder.badgeAllGroups.setVisibility(View.GONE);
        // 所有区块都提供编辑；编辑图标显式定位到与配置行相同的位置（距右 56dp），
        // 避免依赖 GONE 的删除按钮导致 RelativeLayout 布局异常、标题不显示
        holder.layoutEdit.setVisibility(View.VISIBLE);
        holder.layoutEdit.setOnClickListener(v -> {
            if (mEditListener != null) {
                mEditListener.onEditBlock(key);
            }
        });
        alignEditIconRight(holder);
        holder.layoutDelete.setVisibility(View.GONE);
    }

    private String blockName(String key) {
        HistoryPreviewBlockConfig cfg = Settings.getInstance(mActivity)
                .getPreviewBlockConfig(mGroup.getId(), key);
        if (cfg != null && !TextUtils.isEmpty(cfg.getTitle())) {
            return cfg.getTitle();
        }
        if (Settings.PREVIEW_BLOCK_WORD.equals(key)) {
            return mActivity.getString(R.string.search_scope_word);
        }
        if (Settings.PREVIEW_BLOCK_SENTENCE.equals(key)) {
            return mActivity.getString(R.string.search_scope_sentence);
        }
        if (Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            String title = Settings.getInstance(mActivity).getAiMeaningTitle(mGroup.getId());
            return TextUtils.isEmpty(title)
                    ? mActivity.getString(R.string.str_ai_meaning) : title;
        }
        if (Settings.PREVIEW_BLOCK_NOTE.equals(key)) {
            return mActivity.getString(R.string.search_scope_note);
        }
        if (Settings.PREVIEW_BLOCK_URL.equals(key)) {
            return mActivity.getString(R.string.search_scope_url);
        }
        return key;
    }

    private String blockSubtitle(String key) {
        if (Settings.PREVIEW_BLOCK_DEFINITION.equals(key)) {
            String name = Settings.getInstance(mActivity).getAiMeaningName(mGroup.getId());
            if (TextUtils.isEmpty(name)) {
                return mActivity.getString(R.string.str_ai_def_btn);
            }
            return name;
        }
        return "";
    }

    /** 列表行都没有删除按钮：把编辑图标放在原删除图标位置（靠右，距右 8dp）。 */
    private void alignEditIconRight(RowViewHolder holder) {
        RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) holder.layoutEdit.getLayoutParams();
        lp.removeRule(RelativeLayout.LEFT_OF);
        lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        lp.setMargins(0, 0, dp(8), 0);
        holder.layoutEdit.setLayoutParams(lp);
    }

    private int dp(int value) {
        return Math.round(mActivity.getResources().getDisplayMetrics().density * value);
    }

    // ==================== AI 按钮配置行 ====================

    private void bindConfig(RowViewHolder holder, Row row) {
        HistoryActionConfig config = row.config;

        String title = TextUtils.isEmpty(config.getTitle()) ? config.getDisplayName() : config.getTitle();
        holder.actionTitle.setText(title);
        holder.actionName.setText(config.getDisplayName());
        String prompt = config.getPrompt();
        if (prompt != null && !prompt.isEmpty()) {
            holder.actionPromptPreview.setText(prompt.length() > 50 ? prompt.substring(0, 50) + "…" : prompt);
        } else {
            holder.actionPromptPreview.setText("");
        }
        holder.badgeGroupBy.setVisibility(config.isGroupBy() ? View.VISIBLE : View.GONE);
        holder.badgeSearchBy.setVisibility(config.isSearchBy() ? View.VISIBLE : View.GONE);
        // 分享项标记：有共享条件 → 绿色「共享」徽章；未分享项不显示类型徽章
        if (!TextUtils.isEmpty(config.getShareKey())) {
            holder.badgeType.setVisibility(View.VISIBLE);
            holder.badgeType.setText(R.string.badge_shared);
            holder.badgeType.setTextColor(0xFF4CAF50);
            holder.badgeType.setBackgroundResource(R.drawable.badge_shared_bg);
        } else {
            holder.badgeType.setVisibility(View.GONE);
        }
        // 全组徽章：勾选了「显示在所有组」时显示
        holder.badgeAllGroups.setVisibility(config.isAllGroups() ? View.VISIBLE : View.GONE);

        holder.layoutEdit.setVisibility(View.VISIBLE);
        holder.layoutEdit.setOnClickListener(v -> {
            if (mEditListener != null) {
                mEditListener.onEdit(config);
            }
        });
        // 删除移到编辑页右上角，列表里不再显示删除图标
        holder.layoutDelete.setVisibility(View.GONE);
        alignEditIconRight(holder);
    }

    // ==================== 拖动排序 ====================

    @Override
    public void onItemMove(int fromPosition, int toPosition) {
        if (fromPosition < 0 || fromPosition >= mFlat.size()) {
            return;
        }
        Row moved = mFlat.remove(fromPosition);
        mFlat.add(Math.min(toPosition, mFlat.size()), moved);
        applyFlatToData();
        notifyItemMoved(fromPosition, toPosition);
    }

    @Override
    public void onMoveFinished() {
        rebuildFlat();
        // 不在 RecyclerView 布局/滚动期间调用 notifyDataSetChanged，否则会抛
        // IllegalStateException；拖动过程中的 notifyItemMoved 已保持列表显示同步
        if (mOnMoveFinishedListener != null) {
            mOnMoveFinishedListener.run();
        }
    }

    /** 从当前展示列表反推完整顺序与按钮顺序并写回。 */
    private void applyFlatToData() {
        List<String> newOrder = new ArrayList<>();
        List<HistoryActionConfig> newConfigs = new ArrayList<>();
        for (Row r : mFlat) {
            newOrder.add(r.key);
            if (r.type == TYPE_CONFIG) {
                newConfigs.add(r.config);
            }
        }
        mOrder.clear();
        mOrder.addAll(newOrder);
        mConfigs.clear();
        mConfigs.addAll(newConfigs);
    }

    void setOnMoveFinishedListener(Runnable listener) {
        mOnMoveFinishedListener = listener;
    }

    // ==================== ViewHolder ====================

    static class RowViewHolder extends RecyclerView.ViewHolder implements ItemTouchHelperViewHolder {
        final RelativeLayout container;
        final TextView actionTitle;
        final TextView actionName;
        final TextView actionPromptPreview;
        final TextView badgeType;
        final TextView badgeAllGroups;
        final TextView badgeGroupBy;
        final TextView badgeSearchBy;
        final LinearLayout layoutEdit;
        final LinearLayout layoutDelete;

        RowViewHolder(@NonNull View itemView) {
            super(itemView);
            container = itemView.findViewById(R.id.action_item);
            actionTitle = itemView.findViewById(R.id.action_title);
            actionName = itemView.findViewById(R.id.action_name);
            actionPromptPreview = itemView.findViewById(R.id.action_prompt_preview);
            badgeType = itemView.findViewById(R.id.badge_type);
            badgeAllGroups = itemView.findViewById(R.id.badge_all_groups);
            badgeGroupBy = itemView.findViewById(R.id.badge_group_by);
            badgeSearchBy = itemView.findViewById(R.id.badge_search_by);
            layoutEdit = itemView.findViewById(R.id.layout_edit);
            layoutDelete = itemView.findViewById(R.id.layout_delete);
        }

        @Override
        public void onItemSelected() {
            container.setBackgroundColor(Color.LTGRAY);
        }

        @Override
        public void onItemClear() {
            container.setBackgroundColor(0);
        }
    }
}
