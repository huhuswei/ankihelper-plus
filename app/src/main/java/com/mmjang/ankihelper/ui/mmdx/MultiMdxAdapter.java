package com.mmjang.ankihelper.ui.mmdx;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.data.dict.MultiMdxConfig;
import com.mmjang.ankihelper.data.dict.DictLanguageType;
import com.mmjang.ankihelper.ui.mmdx.helper.ItemTouchHelperAdapter;
import com.mmjang.ankihelper.ui.mmdx.helper.ItemTouchHelperViewHolder;

import java.util.List;

public class MultiMdxAdapter extends RecyclerView.Adapter<MultiMdxAdapter.ViewHolder> implements ItemTouchHelperAdapter {
    private List<MultiMdxConfig> mConfigList;
    private Activity mActivity;
    private Settings settings;

    static class ViewHolder extends RecyclerView.ViewHolder implements ItemTouchHelperViewHolder {
        RelativeLayout countainer;
        TextView dictName;
        TextView langName;
        CheckBox cbCheck;
        LinearLayout layoutEdit;
        LinearLayout layoutDelete;

        public ViewHolder(View view) {
            super(view);
            countainer = view.findViewById(R.id.locator_item);
            dictName = (TextView) view.findViewById(R.id.locator_dict_name);
            langName = (TextView) view.findViewById(R.id.locator_lang_name);
            cbCheck = (CheckBox) view.findViewById(R.id.layout_locator_check);
            layoutEdit = (LinearLayout) view.findViewById(R.id.layout_locator_edit);
            layoutDelete = (LinearLayout) view.findViewById(R.id.layout_locator_delete);
        }

        @Override
        public void onItemSelected() {
            countainer.setBackgroundColor(Color.LTGRAY);
        }

        @Override
        public void onItemClear() {
            countainer.setBackgroundColor(0);
        }
    }

    public MultiMdxAdapter(
            Activity activity,
            List<MultiMdxConfig> configList) {
        mConfigList = configList;
        mActivity = activity;
        settings = Settings.getInstance(MyApplication.getContext());
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_locators, parent, false);
        ViewHolder holder = new ViewHolder(view);
        return holder;
    }

    @Override
    public void onBindViewHolder(final ViewHolder holder, final int position) {
        mConfigList.get(position).setOrder(position);
        MultiMdxConfig config = mConfigList.get(position);
        holder.cbCheck.setChecked(config.isChecked());
        holder.dictName.setText(config.getName());
        String[] langNames = DictLanguageType.getLanguageNameList();
        String langName = config.getLangIndex() >= 0 && config.getLangIndex() < langNames.length
                ? langNames[config.getLangIndex()] : "全部语言";
        String subtitle = langName + " · " + config.getMemberDictIds().size() + "个成员";
        holder.langName.setText(subtitle);

        holder.cbCheck.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        mConfigList.get(holder.getAdapterPosition()).setChecked(holder.cbCheck.isChecked());
                        mConfigList.get(holder.getAdapterPosition()).save();
                    }
                }
        );
        holder.layoutDelete.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        ColorThemeUtils.applyThemeToDialog(new AlertDialog.Builder(mActivity)
                                .setTitle(R.string.confirm_deletion)
                                .setIcon(android.R.drawable.ic_dialog_alert)
                                .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface dialog, int whichButton) {
                                        int pos = holder.getAdapterPosition();
                                        MultiMdxConfig.delete(mConfigList.get(pos).getName());
                                        mConfigList.remove(pos);
                                        notifyItemRemoved(pos);
                                    }
                                })
                                .setNegativeButton(android.R.string.no, null).show());
                    }
                }
        );

        holder.layoutEdit.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int pos = holder.getAdapterPosition();
                        String configName = mConfigList.get(pos).getName();
                        Intent intent = new Intent(mActivity, MultiMdxEditorActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        intent.setAction(Intent.ACTION_SEND);
                        intent.putExtra(Intent.EXTRA_TEXT, configName);
                        MyApplication.getContext().startActivity(intent);
                    }
                }
        );
    }

    @Override
    public void onItemMove(int fromPosition, int toPosition) {
        MultiMdxConfig from = mConfigList.get(fromPosition);
        if(toPosition - fromPosition < 0)
            mConfigList.get(toPosition).setOrder(toPosition+1);
        else if((toPosition - fromPosition > 0))
            mConfigList.get(toPosition).setOrder(toPosition-1);

        from.setOrder(toPosition);
        mConfigList.remove(fromPosition);
        mConfigList.add(toPosition, from);
        notifyItemMoved(fromPosition, toPosition);
    }

    @Override
    public int getItemViewType(int position) {
        return super.getItemViewType(position);
    }

    @Override
    public void onMoveFinished() {
        MultiMdxConfig.saveAllToSettings(mConfigList);
    }

    @Override
    public int getItemCount() {
        return mConfigList.size();
    }
}
