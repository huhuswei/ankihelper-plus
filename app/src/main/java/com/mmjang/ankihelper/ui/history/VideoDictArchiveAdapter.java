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
import com.mmjang.ankihelper.data.subtitle.ArchiveTrackRef;
import com.mmjang.ankihelper.data.subtitle.ArchiveVideoGroup;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 视频词典「归档」列表：已整理过的字幕轨，按视频分组，组头勾选联动该组全部轨。
 */
public class VideoDictArchiveAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_GROUP = 0;
    private static final int TYPE_TRACK = 1;

    public interface Callback {
        void onToggleTrack(ArchiveTrackRef ref, boolean checked);

        void onToggleGroup(ArchiveVideoGroup group, boolean checked);
    }

    private final List<Object> mItems = new ArrayList<>();
    private final Set<String> mSelected = new HashSet<>();
    private final Callback mCallback;
    private boolean mEnabled = true;

    public VideoDictArchiveAdapter(Callback callback) {
        mCallback = callback;
    }

    public static String trackKey(ArchiveTrackRef ref) {
        return ref.getBvid() + "|" + ref.getCid() + "|" + ref.getTrackId();
    }

    public Set<String> getSelected() {
        return mSelected;
    }

    public void setEnabled(boolean enabled) {
        mEnabled = enabled;
    }

    public void submit(List<ArchiveVideoGroup> groups) {
        mItems.clear();
        mSelected.clear();
        for (ArchiveVideoGroup g : groups) {
            if (g.getTracks().isEmpty()) continue;
            mItems.add(g);
            mItems.addAll(g.getTracks());
        }
        notifyDataSetChanged();
    }

    public boolean isEmpty() {
        return mItems.isEmpty();
    }

    /** 全选/取消全选。 */
    public void setAllSelected(boolean selected) {
        mSelected.clear();
        if (selected) {
            for (Object o : mItems) {
                if (o instanceof ArchiveTrackRef) {
                    mSelected.add(trackKey((ArchiveTrackRef) o));
                }
            }
        }
        notifyDataSetChanged();
    }

    /** 是否已全选（列表非空且全部选中）。 */
    public boolean isAllSelected() {
        int trackCount = 0;
        for (Object o : mItems) {
            if (o instanceof ArchiveTrackRef) {
                trackCount++;
                if (!mSelected.contains(trackKey((ArchiveTrackRef) o))) {
                    return false;
                }
            }
        }
        return trackCount > 0;
    }

    public List<ArchiveTrackRef> selectedTracks() {
        List<ArchiveTrackRef> result = new ArrayList<>();
        for (Object o : mItems) {
            if (o instanceof ArchiveTrackRef) {
                ArchiveTrackRef ref = (ArchiveTrackRef) o;
                if (mSelected.contains(trackKey(ref))) {
                    result.add(ref);
                }
            }
        }
        return result;
    }

    @Override
    public int getItemViewType(int position) {
        return mItems.get(position) instanceof ArchiveVideoGroup ? TYPE_GROUP : TYPE_TRACK;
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
            bindGroup((GroupHolder) holder, (ArchiveVideoGroup) mItems.get(position));
        } else {
            bindTrack((TrackHolder) holder, (ArchiveTrackRef) mItems.get(position));
        }
    }

    private void bindGroup(GroupHolder holder, ArchiveVideoGroup group) {
        boolean hasTitle = !TextUtils.isEmpty(group.getVideoTitle());
        holder.title.setText(hasTitle ? group.getVideoTitle() : group.getBvid());
        holder.sub.setText(group.getBvid());
        holder.sub.setVisibility(hasTitle ? View.VISIBLE : View.GONE);

        boolean anySelected = false;
        for (ArchiveTrackRef t : group.getTracks()) {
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

    private void bindTrack(TrackHolder holder, ArchiveTrackRef ref) {
        Context ctx = holder.itemView.getContext();
        holder.title.setText(ref.getTitle());
        holder.sub.setText(ctx.getString(R.string.str_video_dict_cues, ref.getCueCount()));
        if (!ref.getHasSubtitles()) {
            holder.state.setText(R.string.str_video_dict_archive_deleted_sub);
        } else if (ref.getInDictionary()) {
            holder.state.setText(R.string.str_video_dict_indexed);
        } else {
            holder.state.setText(R.string.str_video_dict_archive_out_dict);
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
