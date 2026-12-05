package com.mmjang.ankihelper.ui.ai;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.PromptConfig;
import com.mmjang.ankihelper.ui.plan.helper.SimpleItemTouchHelperCallback;
import com.mmjang.ankihelper.util.ActivityUtil;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.ArrayList;
import java.util.List;

public class PromptManagerActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT_TYPE = "prompt_type";
    public static final int TYPE_LOOKUP = 0;
    public static final int TYPE_ENHANCE = 1;

    private Settings settings;
    private RecyclerView promptListView;
    private PromptAdapter mAdapter;
    private List<PromptConfig> mPromptList;
    private int promptType = TYPE_LOOKUP;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        settings = Settings.getInstance(MyApplication.getContext());
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        ActivityUtil.checkAndStartAnkiDroid(this);
        setContentView(R.layout.activity_prompt_manager);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        promptType = getIntent().getIntExtra(EXTRA_PROMPT_TYPE, TYPE_LOOKUP);
        if (promptType == TYPE_LOOKUP) {
            setTitle(R.string.label_ai_lookup_prompt);
        } else {
            setTitle(R.string.label_ai_enhance_prompt);
        }

        initViews();
        initPromptList();
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPromptList();
        ActivityUtil.checkAndStartAnkiDroid(this);
    }

    private void initViews() {
        promptListView = findViewById(R.id.prompt_list);
        LinearLayoutManager llm = new LinearLayoutManager(this);
        promptListView.setLayoutManager(llm);

        FloatingActionButton fab = findViewById(R.id.add_prompt);
        fab.setOnClickListener(v -> addNewPrompt());
    }

    private void initPromptList() {
        mPromptList = new ArrayList<>();
        mPromptList.addAll(getPromptsFromSettings());
        mAdapter = new PromptAdapter(this, mPromptList,
                (prompt, position) -> {
                    Intent intent = new Intent(PromptManagerActivity.this, PromptEditorActivity.class);
                    intent.putExtra(PromptEditorActivity.EXTRA_PROMPT_ID, prompt.getId());
                    intent.putExtra(PromptEditorActivity.EXTRA_PROMPT_TYPE, promptType);
                    intent.putExtra(PromptEditorActivity.EXTRA_PROMPT_NAME, prompt.getDisplayName());
                    startActivity(intent);
                },
                position -> savePromptsToSettings());
        mAdapter.setOnMoveFinishedListener(() -> savePromptsToSettings());
        promptListView.setAdapter(mAdapter);

        ItemTouchHelper.Callback callback = new SimpleItemTouchHelperCallback(mAdapter);
        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(callback);
        itemTouchHelper.attachToRecyclerView(promptListView);
    }

    private void refreshPromptList() {
        mPromptList.clear();
        mPromptList.addAll(getPromptsFromSettings());
        mAdapter.notifyDataSetChanged();
    }

    private List<PromptConfig> getPromptsFromSettings() {
        if (promptType == TYPE_LOOKUP) {
            return settings.getAiLookupPrompts();
        } else {
            return settings.getAiEnhancePrompts();
        }
    }

    private void savePromptsToSettings() {
        if (promptType == TYPE_LOOKUP) {
            settings.setAiLookupPrompts(mPromptList);
        } else {
            settings.setAiEnhancePrompts(mPromptList);
        }
    }

    private void addNewPrompt() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText input = new EditText(this);
        input.setHint(R.string.dialog_ai_prompt_name_hint);
        input.setBackgroundResource(com.mmjang.ankihelper.R.drawable.edit_background);
        layout.addView(input);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.dialog_ai_prompt_name_title);
        builder.setView(layout);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            String name = input.getText().toString().trim();
            PromptConfig pc = new PromptConfig();
            if (!name.isEmpty()) {
                pc.setName(name);
            }
            mPromptList.add(pc);
            savePromptsToSettings();
            if (promptType == TYPE_LOOKUP) {
                settings.setAiCurrentLookupPromptId(pc.getId());
            } else {
                settings.setAiCurrentEnhancePromptId(pc.getId());
            }
            mAdapter.notifyItemInserted(mPromptList.size() - 1);
            Toast.makeText(PromptManagerActivity.this,
                    R.string.toast_ai_prompt_added, Toast.LENGTH_SHORT).show();
            // Open editor for the new prompt
            Intent intent = new Intent(PromptManagerActivity.this, PromptEditorActivity.class);
            intent.putExtra(PromptEditorActivity.EXTRA_PROMPT_ID, pc.getId());
            intent.putExtra(PromptEditorActivity.EXTRA_PROMPT_TYPE, promptType);
            intent.putExtra(PromptEditorActivity.EXTRA_PROMPT_NAME, pc.getDisplayName());
            startActivity(intent);
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }
}
