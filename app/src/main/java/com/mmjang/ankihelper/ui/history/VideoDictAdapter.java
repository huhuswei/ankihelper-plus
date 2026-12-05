package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.subtitle.IndexTrackRef;
import com.mmjang.ankihelper.data.subtitle.IndexVideoGroup;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 视频词典页的列表：按视频（bvid）分组，组内是各条本地字幕轨。
 * 同一个分 P 只允许选中一条字幕轨（避免同一段内容被重复整理）。
 */
public class VideoDictAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_GROUP = 0;
    private static final int TYPE_TRACK = 1;

    public interface Callback {
        void onToggleTrack(IndexTrackRef ref, boolean checked);

        void onToggleGroup(IndexVideoGroup group, boolean checked);
    }

    private final List<Object> mItems = new ArrayList<>();
    private final Set<String> mSelected = new HashSet<>();
    private final Callback mCallback;
    private boolean mEnabled = true;

    public VideoDictAdapter(Callback callback) {
        mCallback = callback;
    }

    public static String trackKey(IndexTrackRef ref) {
        return ref.getBvid() + "|" + ref.getCid() + "|" + ref.getTrackId();
    }

    public Set<String> getSelected() {
        return mSelected;
    }

    public void setEnabled(boolean enabled) {
        mEnabled = enabled;
    }

    /** 用新数据重建列表；[keepSelection] 为 false 时清空选择（默认不选中，由用户自己选）。 */
    public void submit(List<IndexVideoGroup> groups, boolean keepSelection) {
        mItems.clear();
        if (!keepSelection) {
            mSelected.clear();
        }
        for (IndexVideoGroup g : groups) {
            if (g.getTracks().isEmpty()) continue;
            mItems.add(g);
            mItems.addAll(g.getTracks());
        }
        notifyDataSetChanged();
    }

    public boolean isEmpty() {
        return mItems.isEmpty();
    }

    public List<IndexTrackRef> selectedTracks() {
        List<IndexTrackRef> result = new ArrayList<>();
        for (Object o : mItems) {
            if (o instanceof IndexTrackRef) {
                IndexTrackRef ref = (IndexTrackRef) o;
                if (mSelected.contains(trackKey(ref))) {
                    result.add(ref);
                }
            }
        }
        return result;
    }

    @Override
    public int getItemViewType(int position) {
        return mItems.get(position) instanceof IndexVideoGroup ? TYPE_GROUP : TYPE_TRACK;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_GROUP) {
            return new GroupHolder(inflater.inflate(R.layout.item_video_dict_group, parent, false));
        }
        return new TrackHolder(inflater.inflate(R.layout.item_video_dict_track, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof GroupHolder) {
            bindGroup((GroupHolder) holder, (IndexVideoGroup) mItems.get(position));
        } else {
            bindTrack((TrackHolder) holder, (IndexTrackRef) mItems.get(position));
        }
    }

    private void bindGroup(GroupHolder holder, IndexVideoGroup group) {
        boolean hasTitle = !TextUtils.isEmpty(group.getTitle());
        holder.title.setText(hasTitle ? group.getTitle() : group.getBvid());
        holder.sub.setText(group.getBvid());
        holder.sub.setVisibility(hasTitle ? View.VISIBLE : View.GONE);

        boolean anySelected = false;
        for (IndexTrackRef t : group.getTracks()) {
            if (mSelected.contains(trackKey(t))) {
                anySelected = true;
                break;
            }
        }
        holder.check.setChecked(anySelected);
        holder.itemView.setEnabled(mEnabled);
        final boolean selectGroup = !anySelected;
        holder.itemView.setOnClickListener(v -> {
            if (!mEnabled) return;
            mCallback.onToggleGroup(group, selectGroup);
        });
    }

    private void bindTrack(TrackHolder holder, IndexTrackRef ref) {
        Context ctx = holder.itemView.getContext();
        holder.title.setText(ref.getTitle());
        holder.sub.setText(ctx.getString(R.string.str_video_dict_cues, ref.getCueCount()));
        if (ref.getChanged()) {
            holder.state.setText(R.string.str_video_dict_changed);
        } else if (ref.getIndexed()) {
            holder.state.setText(R.string.str_video_dict_indexed);
        } else {
            holder.state.setText(R.string.str_video_dict_pending);
        }
        holder.check.setChecked(mSelected.contains(trackKey(ref)));
        holder.itemView.setEnabled(mEnabled);
        holder.itemView.setOnClickListener(v -> {
            if (!mEnabled) return;
            mCallback.onToggleTrack(ref, !mSelected.contains(trackKey(ref)));
        });
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    static class GroupHolder extends RecyclerView.ViewHolder {
        final CheckBox check;
        final TextView title;
        final TextView sub;

        GroupHolder(View itemView) {
            super(itemView);
            check = itemView.findViewById(R.id.cb_video_dict_group);
            title = itemView.findViewById(R.id.tv_video_dict_group_title);
            sub = itemView.findViewById(R.id.tv_video_dict_group_sub);
        }
    }

    static class TrackHolder extends RecyclerView.ViewHolder {
        final CheckBox check;
        final TextView title;
        final TextView sub;
        final TextView state;

        TrackHolder(View itemView) {
            super(itemView);
            check = itemView.findViewById(R.id.cb_video_dict_track);
            title = itemView.findViewById(R.id.tv_video_dict_track_title);
            sub = itemView.findViewById(R.id.tv_video_dict_track_sub);
            state = itemView.findViewById(R.id.tv_video_dict_track_state);
        }
    }
}
