package com.mmjang.ankihelper.ui.ai;

import android.app.Activity;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.ai.PromptConfig;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.ui.plan.helper.ItemTouchHelperAdapter;
import com.mmjang.ankihelper.ui.plan.helper.ItemTouchHelperViewHolder;

import java.util.List;

public class PromptAdapter extends RecyclerView.Adapter<PromptAdapter.ViewHolder> implements ItemTouchHelperAdapter {
    private List<PromptConfig> mPromptList;
    private Activity mActivity;
    private OnPromptEditListener mEditListener;
    private OnPromptDeletedListener mDeleteListener;
    private Runnable onMoveFinishedListener;

    interface OnPromptEditListener {
        void onEdit(PromptConfig prompt, int position);
    }

    interface OnPromptDeletedListener {
        void onDeleted(int position);
    }

    static class ViewHolder extends RecyclerView.ViewHolder implements ItemTouchHelperViewHolder {
        RelativeLayout container;
        TextView promptName;
        TextView promptPreview;
        LinearLayout layoutEdit;
        LinearLayout layoutDelete;

        public ViewHolder(View view) {
            super(view);
            container = view.findViewById(R.id.prompt_item);
            promptName = view.findViewById(R.id.prompt_name);
            promptPreview = view.findViewById(R.id.prompt_preview);
            layoutEdit = view.findViewById(R.id.layout_edit);
            layoutDelete = view.findViewById(R.id.layout_delete);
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

    public PromptAdapter(
            Activity activity,
            List<PromptConfig> promptList,
            OnPromptEditListener editListener,
            OnPromptDeletedListener deleteListener) {
        mPromptList = promptList;
        mActivity = activity;
        mEditListener = editListener;
        mDeleteListener = deleteListener;
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_prompt, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(final ViewHolder holder, final int position) {
        PromptConfig prompt = mPromptList.get(position);
        holder.promptName.setText(prompt.getDisplayName());
        String content = prompt.getContent();
        if (content != null && !content.isEmpty()) {
            String preview = content.length() > 50 ? content.substring(0, 50) + "..." : content;
            holder.promptPreview.setText(preview);
        } else {
            holder.promptPreview.setText("");
        }

        holder.layoutDelete.setOnClickListener(v -> {
            ColorThemeUtils.applyThemeToDialog(new AlertDialog.Builder(mActivity)
                    .setTitle(R.string.confirm_deletion)
                    .setIcon(android.R.drawable.ic_dialog_alert)
                    .setPositiveButton(android.R.string.yes, (dialog, whichButton) -> {
                        int pos = holder.getBindingAdapterPosition();
                        if (pos != RecyclerView.NO_POSITION) {
                            mPromptList.remove(pos);
                            notifyItemRemoved(pos);
                            if (mDeleteListener != null) {
                                mDeleteListener.onDeleted(pos);
                            }
                        }
                    })
                    .setNegativeButton(android.R.string.no, null).show());
        });

        holder.layoutEdit.setOnClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && mEditListener != null) {
                mEditListener.onEdit(mPromptList.get(pos), pos);
            }
        });
    }

    @Override
    public void onItemMove(int fromPosition, int toPosition) {
        PromptConfig from = mPromptList.get(fromPosition);
        mPromptList.remove(fromPosition);
        mPromptList.add(toPosition, from);
        notifyItemMoved(fromPosition, toPosition);
    }

    @Override
    public void onMoveFinished() {
        if (onMoveFinishedListener != null) {
            onMoveFinishedListener.run();
        }
    }

    @Override
    public int getItemCount() {
        return mPromptList.size();
    }

    public void setOnMoveFinishedListener(Runnable listener) {
        onMoveFinishedListener = listener;
    }

    public void refresh(List<PromptConfig> newList) {
        mPromptList.clear();
        mPromptList.addAll(newList);
        notifyDataSetChanged();
    }
}
