package com.mmjang.ankihelper.ui.history;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.subtitle.IndexResult;
import com.mmjang.ankihelper.data.subtitle.IndexTrackRef;
import com.mmjang.ankihelper.data.subtitle.IndexVideoGroup;
import com.mmjang.ankihelper.data.subtitle.SubtitleIndexer;
import com.mmjang.ankihelper.data.subtitle.VideoTitleBackfill;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 视频词典：选择本地字幕并整理成「单词 → 字幕句子 → 可定位链接」索引。
 * 已整理且内容未变化的字幕轨再次整理会被跳过。
 */
public class VideoDictActivity extends AppCompatActivity {

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private VideoDictAdapter mAdapter;
    private TextView mStatus;
    private ProgressBar mProgress;
    private TextView mEmpty;
    private Button mIndexButton;
    private volatile boolean mIndexing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_dict);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.str_video_dict);

        mStatus = findViewById(R.id.tv_video_dict_status);
        mProgress = findViewById(R.id.pb_video_dict);
        mEmpty = findViewById(R.id.tv_video_dict_empty);
        mIndexButton = findViewById(R.id.btn_video_dict_index);

        mAdapter = new VideoDictAdapter(new VideoDictAdapter.Callback() {
            @Override
            public void onToggleTrack(IndexTrackRef ref, boolean checked) {
                Set<String> selected = mAdapter.getSelected();
                if (checked) {
                    // 同一分 P 只保留一条字幕轨
                    String prefix = ref.getBvid() + "|" + ref.getCid() + "|";
                    selected.removeIf(k -> k.startsWith(prefix));
                    selected.add(VideoDictAdapter.trackKey(ref));
                } else {
                    selected.remove(VideoDictAdapter.trackKey(ref));
                }
                mAdapter.notifyDataSetChanged();
            }

            @Override
            public void onToggleGroup(IndexVideoGroup group, boolean checked) {
                Set<String> selected = mAdapter.getSelected();
                for (IndexTrackRef ref : group.getTracks()) {
                    selected.remove(VideoDictAdapter.trackKey(ref));
                }
                if (checked) {
                    // 每个分 P 选一条（第一条），避免同一段内容重复整理
                    Map<Long, IndexTrackRef> firstByCid = new LinkedHashMap<>();
                    for (IndexTrackRef ref : group.getTracks()) {
                        if (!firstByCid.containsKey(ref.getCid())) {
                            firstByCid.put(ref.getCid(), ref);
                        }
                    }
                    for (IndexTrackRef ref : firstByCid.values()) {
                        selected.add(VideoDictAdapter.trackKey(ref));
                    }
                }
                mAdapter.notifyDataSetChanged();
            }
        });

        RecyclerView recycler = findViewById(R.id.rv_video_dict);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(mAdapter);

        mIndexButton.setOnClickListener(v -> startIndex());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!mIndexing) {
            reload(false);
        }
    }

    /** 后台扫描本地字幕，重建列表。 */
    private void reload(boolean keepSelection) {
        new Thread(() -> {
            List<IndexVideoGroup> groups = SubtitleIndexer.INSTANCE.listGroups(this);
            mHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                mAdapter.submit(groups, keepSelection);
                updateEmptyState();
                backfillMissingTitles(groups);
            });
        }, "video-dict-list").start();
    }

    /** 旧字幕文件没存视频标题，对没有标题的视频联网回填一次（不下载资源）。 */
    private void backfillMissingTitles(List<IndexVideoGroup> groups) {
        List<String> missing = new ArrayList<>();
        for (IndexVideoGroup g : groups) {
            if (g.getTitle().isEmpty()) {
                missing.add(g.getBvid());
            }
        }
        if (missing.isEmpty()) {
            return;
        }
        VideoTitleBackfill.INSTANCE.backfill(this, missing, resolved -> {
            if (resolved > 0 && !isFinishing() && !isDestroyed()) {
                reload(true);
            }
            return kotlin.Unit.INSTANCE;
        });
    }

    private void updateEmptyState() {
        boolean empty = mAdapter.isEmpty();
        mEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        mIndexButton.setEnabled(!empty && !mIndexing);
    }

    private void startIndex() {
        if (mIndexing) {
            return;
        }
        final List<IndexTrackRef> refs = mAdapter.selectedTracks();
        if (refs.isEmpty()) {
            Toast.makeText(this, R.string.str_video_dict_pick, Toast.LENGTH_SHORT).show();
            return;
        }
        mIndexing = true;
        mAdapter.setEnabled(false);
        mIndexButton.setEnabled(false);
        mStatus.setVisibility(View.VISIBLE);
        mProgress.setVisibility(View.VISIBLE);
        mProgress.setMax(refs.size());
        mProgress.setProgress(0);
        mStatus.setText(getString(R.string.str_video_dict_indexing, 0, refs.size()));

        new Thread(() -> {
            IndexResult result = SubtitleIndexer.INSTANCE.index(this, refs, (done, total, label) ->
                    mHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        mProgress.setMax(total);
                        mProgress.setProgress(done);
                        mStatus.setText(getString(R.string.str_video_dict_indexing, done, total));
                    }));
            mHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                mIndexing = false;
                mAdapter.setEnabled(true);
                mStatus.setVisibility(View.GONE);
                mProgress.setVisibility(View.GONE);
                Toast.makeText(
                        VideoDictActivity.this,
                        getString(R.string.str_video_dict_index_done,
                                result.getTracks(), result.getEntries(), result.getSkipped()),
                        Toast.LENGTH_LONG
                ).show();
                reload(true);
            });
        }, "video-dict-index").start();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_video_dict, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        }
        if (id == R.id.menu_item_video_dict_archive) {
            startActivity(new Intent(this, VideoDictArchiveActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
