package com.mmjang.ankihelper.ui.history;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NavUtils;
import androidx.viewpager.widget.ViewPager;

import android.widget.Toast;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.util.Trace;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.List;

/**
 * 历史卡片编辑页：左右滑动切换卡片，编辑内容，滑动/完成时自动保存。
 */
public class HistoryCardEditActivity extends AppCompatActivity {

    private ViewPager mPager;
    private HistoryCardEditAdapter mAdapter;
    private int mCurrentPos = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_card_edit);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.title_edit_history_card);

        mPager = findViewById(R.id.edit_pager);
        List<HistoryPOJO> list = HistoryCardActivity.buildCardList(this, getIntent());
        mAdapter = new HistoryCardEditAdapter(this, list);
        mPager.setAdapter(mAdapter);

        long initialTs = getIntent().getLongExtra(HistoryCardActivity.EXTRA_INITIAL_TIMESTAMP, -1L);
        mCurrentPos = HistoryCardActivity.findIndexByTimestamp(list, initialTs);
        mPager.setCurrentItem(mCurrentPos);

        mPager.addOnPageChangeListener(new ViewPager.OnPageChangeListener() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
            }

            @Override
            public void onPageSelected(int position) {
                if (position != mCurrentPos) {
                    // 滑走时自动保存上一页的编辑
                    mAdapter.savePage(mCurrentPos);
                    mCurrentPos = position;
                }
            }

            @Override
            public void onPageScrollStateChanged(int state) {
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_history_card_edit, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finishEditing();
            return true;
        } else if (item.getItemId() == R.id.menu_item_done) {
            finishEditing();
            return true;
        } else if (item.getItemId() == R.id.menu_item_delete_card) {
            deleteCurrentCard();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void deleteCurrentCard() {
        if (mAdapter == null || mPager == null) {
            return;
        }
        int pos = mPager.getCurrentItem();
        final HistoryPOJO history = mAdapter.getItem(pos);
        if (history == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(R.string.str_delete_history_item)
                .setPositiveButton(R.string.str_delete, (dialog, which) -> {
                    boolean deleted =
                            ExternalDatabase.getInstance().deleteHistoryByTimestamp(history.getTimeStamp());
                    if (!deleted) {
                        com.mmjang.ankihelper.util.Trace.e("HistoryDelete",
                                "delete matched 0 rows, ts=" + history.getTimeStamp());
                        Toast.makeText(this, R.string.str_delete_failed,
                                Toast.LENGTH_SHORT).show();
                    }
                    mAdapter.removeAt(pos);
                    mAdapter.notifyDataSetChanged();
                    int newCount = mAdapter.getCount();
                    if (newCount == 0) {
                        setResult(RESULT_OK);
                        finish();
                        return;
                    }
                    mCurrentPos = Math.min(pos, newCount - 1);
                    mPager.setCurrentItem(mCurrentPos);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void onBackPressed() {
        finishEditing();
    }

    private void finishEditing() {
        mAdapter.savePage(mCurrentPos);
        setResult(RESULT_OK);
        finish();
    }
}
