package com.mmjang.ankihelper.ui.history;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NavUtils;
import androidx.fragment.app.Fragment;

import com.google.android.material.tabs.TabLayout;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.util.ColorThemeUtils;

/**
 * 查询历史 · 复习测试（仿欧路词典）。
 * 两个页签：历史记录 / 单词测试。
 */
public class HistoryReviewActivity extends AppCompatActivity {

    private final HistoryFragment mHistoryFragment = new HistoryFragment();
    private final QuizFragment mQuizFragment = new QuizFragment();
    private final GameFragment mGameFragment = new GameFragment();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_review);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.title_history_review);

        TabLayout tabLayout = findViewById(R.id.tab_layout);
        tabLayout.addTab(tabLayout.newTab().setText(R.string.tab_history));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.tab_quiz));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.tab_game));
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int position = tab.getPosition();
                // 测试进行中切到「历史记录」时，提示是否结束测试
                if (position == 0 && mQuizFragment.isQuizInProgress()) {
                    new AlertDialog.Builder(HistoryReviewActivity.this)
                            .setMessage(R.string.str_quiz_exit_confirm)
                            .setPositiveButton(R.string.str_confirm, (dialog, which) -> {
                                mQuizFragment.endTest();
                                switchToTab(0);
                            })
                            .setNegativeButton(android.R.string.cancel, (dialog, which) ->
                                    tabLayout.getTabAt(1).select())
                            .show();
                    return;
                }
                switchToTab(position);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        // 默认显示历史记录页
        switchToTab(0);
    }

    private void switchToTab(int position) {
        Fragment fragment;
        if (position == 0) {
            fragment = mHistoryFragment;
        } else if (position == 1) {
            fragment = mQuizFragment;
        } else {
            fragment = mGameFragment;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_history_review, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            NavUtils.navigateUpFromSameTask(this);
            return true;
        } else if (id == R.id.menu_item_clear_history) {
            confirmClearHistory();
            return true;
        } else if (id == R.id.menu_item_manage_actions) {
            showActionButtonsManager();
            return true;
        } else if (id == R.id.menu_item_group_history) {
            startActivity(new Intent(this, HistoryGroupSettingActivity.class));
            return true;
        } else if (id == R.id.menu_item_clear_games) {
            confirmClearGames();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ==================== 历史卡片 AI 文字按钮管理 ====================

    private void showActionButtonsManager() {
        startActivity(new Intent(this, HistoryPreviewGroupActivity.class));
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.str_clear_history_confirm)
                .setPositiveButton(R.string.str_delete, (dialog, which) -> {
                    ExternalDatabase.getInstance().clearHistory();
                    mHistoryFragment.reload();
                    mQuizFragment.reload();
                    Toast.makeText(this, R.string.cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmClearGames() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.str_clear_games_confirm)
                .setPositiveButton(R.string.str_delete, (dialog, which) -> {
                    GameFragment.clearAllGames(this);
                    mGameFragment.reload();
                    Toast.makeText(this, R.string.cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
