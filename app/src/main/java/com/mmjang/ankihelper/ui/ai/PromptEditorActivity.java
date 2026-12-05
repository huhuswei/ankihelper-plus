package com.mmjang.ankihelper.ui.ai;

import android.app.AlertDialog;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.data.ai.PromptConfig;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.util.Constant;
import com.mmjang.ankihelper.util.DarkModeUtils;
import com.mmjang.ankihelper.util.ScreenUtils;
import com.mmjang.ankihelper.widget.NoteEditText;
import com.mmjang.ankihelper.widget.button.MLLabel;
import com.mmjang.ankihelper.widget.button.MLLabelButton;

import java.util.List;

public class PromptEditorActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT_ID = "prompt_id";
    public static final String EXTRA_PROMPT_TYPE = "prompt_type";
    public static final String EXTRA_PROMPT_NAME = "prompt_name";

    private Settings settings;
    private AIServiceManager aiManager;
    private NoteEditText editor;
    private WebView webView;
    private PromptConfig currentPrompt;
    private List<PromptConfig> promptList;
    private int promptType;
    private String defaultPrompt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.setColorTheme(this, Constant.StyleBaseTheme.AppThemeNoActionBar);
        super.onCreate(savedInstanceState);
        settings = Settings.getInstance(MyApplication.getContext());
        setContentView(R.layout.activity_prompt_editor);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        aiManager = AIServiceManager.getInstance();

        String promptId = getIntent().getStringExtra(EXTRA_PROMPT_ID);
        promptType = getIntent().getIntExtra(EXTRA_PROMPT_TYPE, PromptManagerActivity.TYPE_LOOKUP);
        String promptName = getIntent().getStringExtra(EXTRA_PROMPT_NAME);
        if (promptName != null && !promptName.isEmpty()) {
            setTitle(promptName);
        } else {
            setTitle(promptType == PromptManagerActivity.TYPE_LOOKUP ?
                    R.string.label_ai_lookup_prompt : R.string.label_ai_enhance_prompt);
        }

        if (promptType == PromptManagerActivity.TYPE_LOOKUP) {
            defaultPrompt = AIServiceManager.DEFAULT_LOOKUP_SYSTEM_PROMPT;
        } else {
            defaultPrompt = AIServiceManager.DEFAULT_ENHANCE_SYSTEM_PROMPT;
        }

        currentPrompt = findPromptById(promptId);
        if (currentPrompt == null) {
            Toast.makeText(this, R.string.toast_ai_prompt_at_least_one, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initEditor();
    }

    private PromptConfig findPromptById(String id) {
        if (promptType == PromptManagerActivity.TYPE_LOOKUP) {
            promptList = settings.getAiLookupPrompts();
        } else {
            promptList = settings.getAiEnhancePrompts();
        }
        for (PromptConfig pc : promptList) {
            if (pc.getId().equals(id)) {
                return pc;
            }
        }
        // fallback to first
        if (!promptList.isEmpty()) {
            return promptList.get(0);
        }
        return null;
    }

    private void savePrompt() {
        String text = editor.getText().toString().trim();
        currentPrompt.setContent(text);
        if (promptType == PromptManagerActivity.TYPE_LOOKUP) {
            settings.setAiLookupPrompts(promptList);
        } else {
            settings.setAiEnhancePrompts(promptList);
        }
    }

    private void initEditor() {
        editor = findViewById(R.id.result_net);
        webView = findViewById(R.id.webview_preview);
        LinearLayout tagLayout = findViewById(R.id.layout_tag_buttons);

        String currentContent = currentPrompt.getContent();
        final String initialText = currentContent.isEmpty() ? defaultPrompt : currentContent;
        editor.setText(initialText);
        editor.requestFocus();

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        webView.setBackgroundColor(0);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                DarkModeUtils.isDarkMode(this)) {
            ws.setForceDark(WebSettings.FORCE_DARK_ON);
            TypedValue typedValue = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.windowBackground, typedValue, true);
            webView.setBackgroundColor(typedValue.data);
        }

        MLLabel[] promptTags = new MLLabel[] {
                new MLLabel("单词", "{{单词}}", ""),
                new MLLabel("上下文", "{{上下文}}", ""),
                new MLLabel("Bold", "**", "**"),
                new MLLabel(" H3 ", "### ", ""),
                new MLLabel(" > ", "> ", ""),
                new MLLabel(" - ", "- ", ""),
                new MLLabel("---", "\n---\n", ""),
                new MLLabel("Code", "`", "`"),
                new MLLabel("Italic", "*", "*"),
                new MLLabel("Link", "[", "](url)")
        };
        for (MLLabel tag : promptTags) {
            final MLLabelButton btn = new MLLabelButton(this);
            btn.setupHtmlTag(editor, tag);
            Paint p = btn.getPaint();
            p.setTypeface(btn.getTypeface());
            p.setTextSize(btn.getTextSize());
            float needWidth = btn.getPaddingLeft() + btn.getPaddingRight()
                    + p.measureText(btn.getText().toString());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
            );
            params.gravity = Gravity.CENTER_HORIZONTAL;
            params.leftMargin = ScreenUtils.dp2px(this, 2);
            params.rightMargin = ScreenUtils.dp2px(this, 2);
            params.height = ScreenUtils.dp2px(this, 28);
            params.width = ScreenUtils.dp2px(this, 28);
            if (params.width < needWidth)
                params.width = (int) (needWidth + 10);
            tagLayout.addView(btn, params);
        }

        editor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String md = s.toString();
                String html = aiManager.markdownToHtml(md);
                String wrapped = aiManager.wrapHtmlContent(html);
                webView.loadDataWithBaseURL(null, wrapped, "text/html", "UTF-8", null);
            }
        });

        String initialHtml = aiManager.markdownToHtml(initialText);
        String initialWrapped = aiManager.wrapHtmlContent(initialHtml);
        webView.loadDataWithBaseURL(null, initialWrapped, "text/html", "UTF-8", null);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.activity_prompt_editor_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        } else if (id == R.id.menu_save_prompt) {
            savePrompt();
            Toast.makeText(this, R.string.toast_ai_prompt_saved, Toast.LENGTH_SHORT).show();
            finish();
            return true;
        } else if (id == R.id.menu_rename_prompt) {
            showRenameDialog();
            return true;
        } else if (id == R.id.menu_reset_prompt) {
            showResetDefaultDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showRenameDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText input = new EditText(this);
        input.setText(currentPrompt.getName());
        input.setSelection(input.getText().length());
        input.setHint(R.string.dialog_ai_prompt_name_hint);
        input.setBackgroundResource(com.mmjang.ankihelper.R.drawable.edit_background);
        layout.addView(input);

        ColorThemeUtils.applyThemeToDialog(new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_ai_prompt_name_title)
                .setView(layout)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) {
                        currentPrompt.setName(name);
                        savePrompt();
                        setTitle(name);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    private void showResetDefaultDialog() {
        ColorThemeUtils.applyThemeToDialog(new AlertDialog.Builder(this)
                .setTitle("确认恢复默认")
                .setMessage("将恢复为内置默认提示词，当前编辑的内容将会丢失。")
                .setPositiveButton(android.R.string.ok, (confirmDialog, confirmWhich) -> {
                    currentPrompt.setContent("");
                    savePrompt();
                    editor.setText(defaultPrompt);
                    Toast.makeText(this, "已恢复默认提示词", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }
}
