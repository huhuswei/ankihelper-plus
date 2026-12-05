package com.mmjang.ankihelper.ui.history;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.subtitle.ArchiveTrackRef;
import com.mmjang.ankihelper.data.subtitle.ArchiveVideoGroup;
import com.mmjang.ankihelper.data.subtitle.SubtitleIndexer;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.List;

/**
 * 视频词典「归档」：已整理过的视频列表。
 * 勾选后可以：删除词典内容并移出视频词典列表，或删除词典内容但保留在列表里（回到待整理）。
 */
public class VideoDictArchiveActivity extends AppCompatActivity {

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private VideoDictArchiveAdapter mAdapter;
    private TextView mEmpty;
    private Button mDeleteRemove;
    private Button mDeleteKeep;
    private volatile boolean mBusy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_dict_archive);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.str_video_dict_archive);

        mEmpty = findViewById(R.id.tv_video_dict_archive_empty);
        mDeleteRemove = findViewById(R.id.btn_archive_delete_remove);
        mDeleteKeep = findViewById(R.id.btn_archive_delete_keep);

        mAdapter = new VideoDictArchiveAdapter(new VideoDictArchiveAdapter.Callback() {
            @Override
            public void onToggleTrack(ArchiveTrackRef ref, boolean checked) {
                if (checked) {
                    mAdapter.getSelected().add(VideoDictArchiveAdapter.trackKey(ref));
                } else {
                    mAdapter.getSelected().remove(VideoDictArchiveAdapter.trackKey(ref));
                }
                mAdapter.notifyDataSetChanged();
                updateButtons();
            }

            @Override
            public void onToggleGroup(ArchiveVideoGroup group, boolean checked) {
                for (ArchiveTrackRef ref : group.getTracks()) {
                    if (checked) {
                        mAdapter.getSelected().add(VideoDictArchiveAdapter.trackKey(ref));
                    } else {
                        mAdapter.getSelected().remove(VideoDictArchiveAdapter.trackKey(ref));
                    }
                }
                mAdapter.notifyDataSetChanged();
                updateButtons();
            }
        });

        RecyclerView recycler = findViewById(R.id.rv_video_dict_archive);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(mAdapter);

        mDeleteRemove.setOnClickListener(v -> confirmDelete(false));
        mDeleteKeep.setOnClickListener(v -> confirmDelete(true));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!mBusy) reload();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_video_dict_archive, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem item = menu.findItem(R.id.menu_item_archive_select_all);
        if (item != null) {
            boolean allSelected = mAdapter.isAllSelected();
            item.setChecked(allSelected);
            item.setTitle(allSelected
                    ? R.string.str_video_dict_archive_deselect_all
                    : R.string.str_video_dict_archive_select_all);
            item.setEnabled(!mAdapter.isEmpty() && !mBusy);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        }
        if (id == R.id.menu_item_archive_select_all) {
            if (mBusy || mAdapter.isEmpty()) {
                return true;
            }
            mAdapter.setAllSelected(!mAdapter.isAllSelected());
            updateButtons();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void reload() {
        new Thread(() -> {
            List<ArchiveVideoGroup> groups = SubtitleIndexer.INSTANCE.listArchived(this);
            mHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                mAdapter.submit(groups);
                boolean empty = mAdapter.isEmpty();
                mEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
                updateButtons();
            });
        }, "video-dict-archive").start();
    }

    private void updateButtons() {
        boolean enabled = !mAdapter.isEmpty() && !mBusy;
        mDeleteRemove.setEnabled(enabled);
        mDeleteKeep.setEnabled(enabled);
        invalidateOptionsMenu();
    }

    /** [keepInDictionary] 为 true：只删词典内容，视频保留在整理列表（待整理）。 */
    private void confirmDelete(boolean keepInDictionary) {
        List<ArchiveTrackRef> refs = mAdapter.selectedTracks();
        if (refs.isEmpty()) {
            Toast.makeText(this, R.string.str_video_dict_archive_pick, Toast.LENGTH_SHORT).show();
            return;
        }
        int message = keepInDictionary
                ? R.string.str_video_dict_archive_confirm_keep
                : R.string.str_video_dict_archive_confirm_remove;
        new AlertDialog.Builder(this)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, (d, w) -> doDelete(refs, keepInDictionary))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void doDelete(List<ArchiveTrackRef> refs, boolean keepInDictionary) {
        mBusy = true;
        mAdapter.setEnabled(false);
        updateButtons();
        new Thread(() -> {
            SubtitleIndexer.INSTANCE.deleteArchived(this, refs, keepInDictionary);
            mHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                mBusy = false;
                mAdapter.setEnabled(true);
                Toast.makeText(
                        VideoDictArchiveActivity.this,
                        getString(R.string.str_video_dict_archive_done, refs.size()),
                        Toast.LENGTH_LONG).show();
                reload();
            });
        }, "video-dict-archive-delete").start();
    }
}
