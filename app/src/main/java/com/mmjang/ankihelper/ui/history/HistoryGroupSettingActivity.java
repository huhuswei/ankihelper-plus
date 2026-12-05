package com.mmjang.ankihelper.ui.history;

import android.app.ProgressDialog;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.bilibili.pure.data.local.AppSettings;
import com.mmjang.ankihelper.data.ai.asr.WhisperModelManager;
import com.mmjang.ankihelper.data.dict.LanguageCatalog;
import com.mmjang.ankihelper.data.ai.asr.sherpa.SherpaAsrEngine;
import com.mmjang.ankihelper.data.ai.asr.sherpa.SherpaModelManager;
import com.mmjang.ankihelper.speech.CtcPhonemeScorer;
import com.mmjang.ankihelper.speech.PhonemeCtcModelManager;
import com.mmjang.ankihelper.speech.PhonemeDictManager;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.history.HistoryActionConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 历史分组设置：选择分组方式（按日期/单词/例句/语言/AI按钮内容），
 * 并可选择「按AI按钮内容」时具体按哪个按钮，以及是否隐藏分组标题。
 */
public class HistoryGroupSettingActivity extends AppCompatActivity {

    private Settings mSettings;
    private RadioButton mRbDate;
    private RadioButton mRbWord;
    private RadioButton mRbSentence;
    private RadioButton mRbLanguage;
    private RadioButton mRbChar;
    private RadioButton mRbAi;
    private View mAiRow;
    private Spinner mAiSpinner;
    private final List<HistoryActionConfig> mAiButtons = new ArrayList<>();
    private int mPrevMode;
    private boolean mDownloadingModels = false;
    /** 正在下载的音素打分模型 name（无下载时为 null），用于行内按钮显示「下载中…」并禁用。 */
    private String mDownloadingCtcModelKey;
    /** 音素打分模型行容器（按语言分组，每语言含 CTC 模型行 + 音素词典行）。 */
    private LinearLayout mPhonemeCtcContainer;
    /** 当前选择的内容语言（发音评分 + 语音识别模型共用），持久化在 Settings。 */
    private String mModelLang = "en";

    // ============ sherpa-onnx 识别模型（B站离线字幕用） ============
    private LinearLayout mSherpaModelContainer;
    private final Map<String, TextView> mSherpaStatusViews = new HashMap<>();
    private final Map<String, TextView> mSherpaButtonViews = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_group_setting);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.title_history_settings);

        mSettings = Settings.getInstance(this);
        RadioGroup group = findViewById(R.id.rg_group_mode);
        mRbDate = findViewById(R.id.rb_group_date);
        mRbWord = findViewById(R.id.rb_group_word);
        mRbSentence = findViewById(R.id.rb_group_sentence);
        mRbLanguage = findViewById(R.id.rb_group_language);
        mRbChar = findViewById(R.id.rb_group_char);
        mRbAi = findViewById(R.id.rb_group_ai);
        mAiRow = findViewById(R.id.ai_row);
        mAiSpinner = findViewById(R.id.spinner_ai_button);
        SwitchCompat hideTitleSwitch = findViewById(R.id.switch_hide_title);
        SwitchCompat hideDividerSwitch = findViewById(R.id.switch_hide_divider);

        // 按区块配置决定「按单词/按例句/按首字符」是否可选（首字符同样取单词首字）
        if (!blockGroupByEnabled(Settings.PREVIEW_BLOCK_WORD)) {
            mRbWord.setVisibility(View.GONE);
            mRbChar.setVisibility(View.GONE);
        }
        if (!blockGroupByEnabled(Settings.PREVIEW_BLOCK_SENTENCE)) {
            mRbSentence.setVisibility(View.GONE);
        }

        // 可用的 AI 分组按钮（勾选了「作为分组条件」）
        for (HistoryActionConfig config : mSettings.getHistoryActionConfigs()) {
            if (config.isGroupBy()) {
                mAiButtons.add(config);
            }
        }

        int mode = mSettings.getHistoryGroupMode();
        // 旧数据可能残留「按AI按钮内容」但已没有可用按钮，修复为按日期
        if (mode == Settings.GROUP_MODE_AI_CONTENT && mAiButtons.isEmpty()) {
            mode = Settings.GROUP_MODE_DATE;
            mSettings.setHistoryGroupMode(mode);
        }
        mPrevMode = mode;
        checkMode(mode);
        if (mode == Settings.GROUP_MODE_AI_CONTENT) {
            mAiRow.setVisibility(View.VISIBLE);
            setupAiSpinner();
        }

        // 开关语义为「显示」：勾选=显示，未勾选=隐藏
        hideTitleSwitch.setChecked(!mSettings.getHistoryGroupHideTitle());
        hideTitleSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryGroupHideTitle(!isChecked));

        hideDividerSwitch.setChecked(!mSettings.getHistoryHideDivider());
        hideDividerSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryHideDivider(!isChecked));

        Spinner retentionWaveSpinner = findViewById(R.id.spinner_retention_wave);
        String[] waveNames = getResources().getStringArray(R.array.retention_wave_options);
        ArrayAdapter<String> waveAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, waveNames);
        waveAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        retentionWaveSpinner.setAdapter(waveAdapter);
        retentionWaveSpinner.setSelection(mSettings.getHistoryRetentionWave());
        retentionWaveSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view,
                                       int position, long id) {
                mSettings.setHistoryRetentionWave(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        // 开关语义为「显示波形线条」：勾选=显示，未勾选=隐藏
        SwitchCompat hideWaveLineSwitch = findViewById(R.id.switch_hide_wave_line);
        hideWaveLineSwitch.setChecked(!mSettings.getHistoryWaveHideLine());
        hideWaveLineSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryWaveHideLine(!isChecked));

        // 开关语义为「显示上次记忆曲线」（红色参考线）：勾选=显示，未勾选=隐藏
        SwitchCompat showReferenceSwitch = findViewById(R.id.switch_wave_show_reference);
        showReferenceSwitch.setChecked(mSettings.getHistoryWaveShowReference());
        showReferenceSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryWaveShowReference(isChecked));

        // 开关语义为「显示当前记忆填充」（曲线下方区域）：勾选=显示，未勾选=隐藏
        SwitchCompat showFillSwitch = findViewById(R.id.switch_wave_show_fill);
        showFillSwitch.setChecked(mSettings.getHistoryWaveShowFill());
        showFillSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryWaveShowFill(isChecked));

        Spinner waveAnimSpinner = findViewById(R.id.spinner_wave_anim);
        String[] animNames = getResources().getStringArray(R.array.wave_anim_options);
        ArrayAdapter<String> animAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, animNames);
        animAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        waveAnimSpinner.setAdapter(animAdapter);
        waveAnimSpinner.setSelection(mSettings.getHistoryWaveAnimMode());
        waveAnimSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view,
                                       int position, long id) {
                mSettings.setHistoryWaveAnimMode(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        SwitchCompat animEnableSwitch = findViewById(R.id.switch_wave_anim_enable);
        animEnableSwitch.setChecked(mSettings.getHistoryWaveAnimEnable());
        animEnableSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryWaveAnimEnable(isChecked));

        // 自动朗读单词
        SwitchCompat autoReadWordSwitch = findViewById(R.id.switch_auto_read_word);
        EditText autoReadWordCount = findViewById(R.id.et_auto_read_word_count);
        autoReadWordSwitch.setChecked(mSettings.getHistoryAutoReadWord());
        autoReadWordCount.setText(String.valueOf(mSettings.getHistoryAutoReadWordCount()));
        autoReadWordSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryAutoReadWord(isChecked));
        bindCountInput(autoReadWordCount, mSettings::setHistoryAutoReadWordCount);

        // 自动朗读例句
        SwitchCompat autoReadSentenceSwitch = findViewById(R.id.switch_auto_read_sentence);
        EditText autoReadSentenceCount = findViewById(R.id.et_auto_read_sentence_count);
        autoReadSentenceSwitch.setChecked(mSettings.getHistoryAutoReadSentence());
        autoReadSentenceCount.setText(String.valueOf(mSettings.getHistoryAutoReadSentenceCount()));
        autoReadSentenceSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryAutoReadSentence(isChecked));
        bindCountInput(autoReadSentenceCount, mSettings::setHistoryAutoReadSentenceCount);

        // 搜索历史：启用开关 + 保留条数（默认 6，最多 100）
        SwitchCompat searchHistorySwitch = findViewById(R.id.switch_search_history);
        EditText searchHistoryCount = findViewById(R.id.et_search_history_max_count);
        searchHistorySwitch.setChecked(mSettings.getSearchHistoryEnabled());
        searchHistoryCount.setText(String.valueOf(mSettings.getSearchHistoryMaxCount()));
        searchHistorySwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setSearchHistoryEnabled(isChecked));
        bindRangeCountInput(searchHistoryCount, 1, 100, mSettings::setSearchHistoryMaxCount);

        // 自动划卡：开关 + 间隔秒数 + 切换方式(顺序/循环) + 滑动方向(左划/右划)
        SwitchCompat autoSwipeSwitch = findViewById(R.id.switch_auto_swipe);
        EditText autoSwipeDelay = findViewById(R.id.et_auto_swipe_delay);
        autoSwipeSwitch.setChecked(mSettings.getHistoryAutoSwipeEnabled());
        autoSwipeDelay.setText(String.valueOf(mSettings.getHistoryAutoSwipeDelaySeconds()));
        autoSwipeSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryAutoSwipeEnabled(isChecked));
        bindRangeCountInput(autoSwipeDelay, 1, 60, mSettings::setHistoryAutoSwipeDelaySeconds);

        Spinner autoSwipeMode = findViewById(R.id.spinner_auto_swipe_mode);
        String[] modeNames = getResources().getStringArray(R.array.auto_swipe_mode_options);
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, modeNames);
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        autoSwipeMode.setAdapter(modeAdapter);
        autoSwipeMode.setSelection(mSettings.getHistoryAutoSwipeLoop() ? 1 : 0);
        autoSwipeMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                mSettings.setHistoryAutoSwipeLoop(position == 1);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        Spinner autoSwipeDirection = findViewById(R.id.spinner_auto_swipe_direction);
        String[] dirNames = getResources().getStringArray(R.array.auto_swipe_direction_options);
        ArrayAdapter<String> dirAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, dirNames);
        dirAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        autoSwipeDirection.setAdapter(dirAdapter);
        autoSwipeDirection.setSelection("right".equals(mSettings.getHistoryAutoSwipeDirection()) ? 1 : 0);
        autoSwipeDirection.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                mSettings.setHistoryAutoSwipeDirection(position == 1 ? "right" : "left");
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        // ============ 发音评分：音素打分模型（选语言，含该语言的 CTC 模型 + 音素词典） ============
        mPhonemeCtcContainer = findViewById(R.id.ctc_lang_container);
        setupModelLang(findViewById(R.id.spinner_model_lang));

        // ============ Whisper 语音识别模型（下载/删除） ============
        final TextView modelStatus = findViewById(R.id.tv_pronunciation_model_status);
        final TextView modelBtn = findViewById(R.id.btn_pronunciation_download);
        refreshWhisperModelRow(modelStatus, modelBtn);
        modelBtn.setOnClickListener(v -> onWhisperModelAction(modelStatus, modelBtn));

        // ============ sherpa-onnx 识别模型（B站离线字幕，下载/删除） ============
        mSherpaModelContainer = findViewById(R.id.ll_sherpa_models);
        buildSherpaModelRows();
        handleSherpaIntentExtras();

        group.setOnCheckedChangeListener((radioGroup, checkedId) -> {
            if (checkedId == mRbAi.getId()) {
                if (mAiButtons.isEmpty()) {
                    Toast.makeText(this, R.string.toast_no_group_by_button, Toast.LENGTH_SHORT).show();
                    checkMode(mPrevMode);
                    return;
                }
                mSettings.setHistoryGroupMode(Settings.GROUP_MODE_AI_CONTENT);
                mAiRow.setVisibility(View.VISIBLE);
                setupAiSpinner();
            } else {
                mSettings.setHistoryGroupMode(modeOf(checkedId));
                mAiRow.setVisibility(View.GONE);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 返回本页时刷新音素打分模型/音素词典的「已下载」状态
        if (mPhonemeCtcContainer != null) {
            refreshPhonemeCtcModelRows();
        }
        refreshSherpaModelRows();
    }

    // ==================== sherpa-onnx 识别模型（B站离线字幕） ====================

    private void buildSherpaModelRows() {
        if (mSherpaModelContainer == null) {
            return;
        }
        mSherpaModelContainer.removeAllViews();
        mSherpaStatusViews.clear();
        mSherpaButtonViews.clear();
        boolean any = false;
        for (SherpaModelManager.Model model : SherpaModelManager.INSTANCE.asrModels()) {
            if (!mModelLang.equals(normalizeLang(model.getLang()))) {
                continue;
            }
            any = true;
            addSherpaModelRow(model);
        }
        if (!any) {
            mSherpaModelContainer.addView(hintText(getString(R.string.str_asr_none_for_lang)));
        }
        // 标点模型与语言无关（中英通用），始终显示
        SherpaModelManager.Model punct = SherpaModelManager.INSTANCE.punctuationModel();
        if (punct != null) {
            addSherpaModelRow(punct);
        }
        addSherpaMoreRow();
    }

    private void addSherpaModelRow(final SherpaModelManager.Model model) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(6);
        row.setPadding(0, pad, 0, pad);

        TextView status = new TextView(this);
        status.setTextColor(getResources().getColor(R.color.secondary_text));
        status.setTextSize(14);
        status.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = new TextView(this);
        btn.setBackgroundResource(R.drawable.history_card_btn_subtle);
        btn.setPadding(dp(14), dp(5), dp(14), dp(5));
        btn.setTextColor(getResources().getColor(R.color.secondary_text));
        btn.setTextSize(13);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        row.addView(status);
        row.addView(btn);
        mSherpaModelContainer.addView(row);

        mSherpaStatusViews.put(model.getId(), status);
        mSherpaButtonViews.put(model.getId(), btn);
        btn.setOnClickListener(v -> onSherpaModelAction(model, status, btn));
        refreshSherpaModelRow(model, status, btn);
    }

    private void addSherpaMoreRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView status = new TextView(this);
        status.setText(R.string.str_sherpa_more_models);
        status.setTextColor(getResources().getColor(R.color.secondary_text));
        status.setTextSize(14);
        status.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = new TextView(this);
        btn.setText(R.string.str_pronunciation_download_btn);
        btn.setBackgroundResource(R.drawable.history_card_btn_subtle);
        btn.setPadding(dp(14), dp(5), dp(14), dp(5));
        btn.setTextColor(getResources().getColor(R.color.secondary_text));
        btn.setTextSize(13);
        btn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(SherpaModelManager.MORE_MODELS_URL)));
            } catch (Exception e) {
                Toast.makeText(this, R.string.str_sherpa_more_models, Toast.LENGTH_SHORT).show();
            }
        });

        row.addView(status);
        row.addView(btn);
        mSherpaModelContainer.addView(row);
    }

    private void refreshSherpaModelRows() {
        for (SherpaModelManager.Model model : SherpaModelManager.INSTANCE.allModels()) {
            TextView status = mSherpaStatusViews.get(model.getId());
            TextView btn = mSherpaButtonViews.get(model.getId());
            if (status != null && btn != null) {
                refreshSherpaModelRow(model, status, btn);
            }
        }
    }

    private void refreshSherpaModelRow(SherpaModelManager.Model model,
                                       TextView status, TextView btn) {
        boolean downloading = model.getId().equals(SherpaModelManager.INSTANCE.downloadingModelId());
        if (SherpaModelManager.INSTANCE.isReady(this, model.getId())) {
            status.setText(model.getDisplayName());
            btn.setText(R.string.str_delete_btn);
            btn.setEnabled(!downloading);
        } else if (downloading) {
            status.setText(getString(R.string.str_sherpa_downloading,
                    (int) (SherpaModelManager.INSTANCE.installedBytes(this, model.getId())
                            * 100 / Math.max(1L, model.getSizeBytes()))));
            btn.setText(R.string.str_sherpa_cancel);
            btn.setEnabled(true);
        } else {
            status.setText(model.getDisplayName());
            btn.setText(R.string.str_pronunciation_download_btn);
            btn.setEnabled(!SherpaModelManager.INSTANCE.isDownloading());
        }
    }

    private void onSherpaModelAction(final SherpaModelManager.Model model,
                                     final TextView status, final TextView btn) {
        boolean downloading = model.getId().equals(SherpaModelManager.INSTANCE.downloadingModelId());
        if (downloading) {
            SherpaModelManager.INSTANCE.cancelDownload();
            return;
        }
        if (SherpaModelManager.INSTANCE.isReady(this, model.getId())) {
            confirmDelete(getString(R.string.str_sherpa_section), model.getDisplayName(), () -> {
                if (!SherpaModelManager.INSTANCE.deleteModel(this, model.getId())) {
                    Toast.makeText(this, R.string.str_sherpa_in_use, Toast.LENGTH_SHORT).show();
                }
                refreshSherpaModelRow(model, status, btn);
            });
        } else {
            startSherpaDownload(model, status, btn);
        }
    }

    private void startSherpaDownload(final SherpaModelManager.Model model,
                                     final TextView status, final TextView btn) {
        if (SherpaModelManager.INSTANCE.isDownloading()) {
            Toast.makeText(this, R.string.str_sherpa_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        if (AppSettings.INSTANCE.getWifiOnlyDownload()
                && !AppSettings.INSTANCE.isWifiConnected(this)) {
            Toast.makeText(this, R.string.str_sherpa_wifi_only, Toast.LENGTH_SHORT).show();
            return;
        }
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle(R.string.str_sherpa_section);
        pd.setMessage(getString(R.string.str_sherpa_downloading, 0));
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setCancelable(true);
        pd.setOnCancelListener(d -> SherpaModelManager.INSTANCE.cancelDownload());
        pd.show();
        boolean started = SherpaModelManager.INSTANCE.startDownload(this, model.getId(),
                new SherpaModelManager.DownloadListener() {
                    @Override
                    public void onProgress(String id, int percent, long soFar, long total) {
                        runOnUiThread(() -> {
                            pd.setProgress(percent);
                            pd.setMessage(getString(R.string.str_sherpa_downloading, percent));
                        });
                    }

                    @Override
                    public void onCompleted(String id) {
                        runOnUiThread(() -> {
                            if (pd.isShowing()) {
                                pd.dismiss();
                            }
                            Toast.makeText(HistoryGroupSettingActivity.this,
                                    R.string.str_record_download_complete, Toast.LENGTH_SHORT).show();
                            refreshSherpaModelRow(model, status, btn);
                        });
                    }

                    @Override
                    public void onError(String id, Throwable error) {
                        runOnUiThread(() -> {
                            if (pd.isShowing()) {
                                pd.dismiss();
                            }
                            refreshSherpaModelRow(model, status, btn);
                            Toast.makeText(HistoryGroupSettingActivity.this,
                                    getString(R.string.str_record_download_failed,
                                            error != null ? error.getMessage() : id),
                                    Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onCancelled(String id) {
                        runOnUiThread(() -> {
                            if (pd.isShowing()) {
                                pd.dismiss();
                            }
                            refreshSherpaModelRow(model, status, btn);
                        });
                    }
                });
        if (!started) {
            pd.dismiss();
            refreshSherpaModelRow(model, status, btn);
        }
    }

    /** 从 B 站播放页跳转过来时定位到模型区块，并给出提示。 */
    private void handleSherpaIntentExtras() {
        Intent intent = getIntent();
        if (intent == null || mSherpaModelContainer == null) {
            return;
        }
        String section = intent.getStringExtra("com.mmjang.ankihelper.extra.HIGHLIGHT_SECTION");
        if (!"sherpa_asr".equals(section)) {
            return;
        }
        final String focus = intent.getStringExtra("com.mmjang.ankihelper.extra.FOCUS_MODEL");
        mSherpaModelContainer.post(() -> {
            mSherpaModelContainer.requestRectangleOnScreen(new Rect(0, 0, 1, 1));
            if (focus != null) {
                Toast.makeText(this, R.string.str_sherpa_focus_hint, Toast.LENGTH_LONG).show();
            }
        });
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setupAiSpinner() {
        String[] names = new String[mAiButtons.size()];
        int selected = 0;
        String currentId = mSettings.getHistoryGroupAiButtonId();
        for (int i = 0; i < mAiButtons.size(); i++) {
            names[i] = mAiButtons.get(i).getDisplayName();
            if (currentId.equals(mAiButtons.get(i).getId())) {
                selected = i;
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mAiSpinner.setAdapter(adapter);
        mAiSpinner.setSelection(selected);
        // 确保设置与当前显示一致（保存可能为空或已失效的旧 id）
        mSettings.setHistoryGroupAiButtonId(mAiButtons.get(selected).getId());
        mAiSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view,
                                       int position, long id) {
                if (position >= 0 && position < mAiButtons.size()) {
                    mSettings.setHistoryGroupAiButtonId(mAiButtons.get(position).getId());
                    mSettings.setHistoryGroupMode(Settings.GROUP_MODE_AI_CONTENT);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void checkMode(int mode) {
        mRbDate.setChecked(mode == Settings.GROUP_MODE_DATE);
        mRbWord.setChecked(mode == Settings.GROUP_MODE_WORD);
        mRbSentence.setChecked(mode == Settings.GROUP_MODE_SENTENCE);
        mRbLanguage.setChecked(mode == Settings.GROUP_MODE_LANGUAGE);
        mRbChar.setChecked(mode == Settings.GROUP_MODE_CHAR);
        mRbAi.setChecked(mode == Settings.GROUP_MODE_AI_CONTENT);
    }

    private int modeOf(int checkedId) {
        if (checkedId == mRbWord.getId()) {
            return Settings.GROUP_MODE_WORD;
        }
        if (checkedId == mRbSentence.getId()) {
            return Settings.GROUP_MODE_SENTENCE;
        }
        if (checkedId == mRbLanguage.getId()) {
            return Settings.GROUP_MODE_LANGUAGE;
        }
        if (checkedId == mRbChar.getId()) {
            return Settings.GROUP_MODE_CHAR;
        }
        if (checkedId == mRbAi.getId()) {
            return Settings.GROUP_MODE_AI_CONTENT;
        }
        return Settings.GROUP_MODE_DATE;
    }

    private boolean blockGroupByEnabled(String blockKey) {
        HistoryPreviewBlockConfig bc = mSettings.getPreviewBlockConfig(blockKey);
        return bc == null || bc.isGroupBy();
    }

    /** 朗读次数输入框：解析为不小于 1 的整数并保存。 */
    private void bindCountInput(EditText et, java.util.function.IntConsumer saver) {
        bindRangeCountInput(et, 1, Integer.MAX_VALUE, saver);
    }

    /** 条数输入框：解析为 [min, max] 范围内的整数并保存。 */
    private void bindRangeCountInput(EditText et, int min, int max,
                                     java.util.function.IntConsumer saver) {
        et.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                int v = min;
                try {
                    v = Integer.parseInt(s.toString().trim());
                } catch (Exception ignored) {
                }
                if (v < min) {
                    v = min;
                }
                if (v > max) {
                    v = max;
                }
                saver.accept(v);
            }
        });
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** 创建一个词典行：状态 TextView + 下载按钮。 */
    private View createDictRow(final LinearLayout container, final PhonemeDictManager.DictInfo info) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.setPadding(0, dp(6), 0, dp(6));   // 与「语音识别模型」区行距一致

        TextView status = new TextView(this);
        status.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        status.setTextSize(14);
        status.setTextColor(getResources().getColor(R.color.secondary_text));
        row.addView(status);

        TextView btn = new TextView(this);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.leftMargin = (int) (8 * density);
        btn.setLayoutParams(btnLp);
        btn.setBackground(getResources().getDrawable(R.drawable.history_card_btn_subtle));
        btn.setPadding((int) (14 * density), (int) (5 * density),
                (int) (14 * density), (int) (5 * density));
        btn.setTextSize(13);
        btn.setTextColor(getResources().getColor(R.color.secondary_text));
        row.addView(btn);

        refreshDictRowStatus(info, status, btn);
        btn.setOnClickListener(v -> onDictRowAction(info, status, btn));
        return row;
    }

    /** 刷新单个词典行：已下载显示删除按钮，未下载显示下载按钮。 */
    private void refreshDictRowStatus(final PhonemeDictManager.DictInfo info,
                                      TextView status, TextView btn) {
        btn.setVisibility(View.VISIBLE);
        btn.setEnabled(true);
        if (PhonemeDictManager.isDictReady(this, info.key)) {
            status.setText(info.displayName);
            btn.setText(R.string.str_delete_btn);
        } else {
            status.setText(info.displayName);
            btn.setText(R.string.str_pronunciation_download_btn);
        }
    }

    /** 词典行操作：已下载 → 删除；未下载 → 下载。 */
    private void onDictRowAction(final PhonemeDictManager.DictInfo info,
                                 final TextView status, final TextView btn) {
        if (PhonemeDictManager.isDictReady(this, info.key)) {
            confirmDelete(getString(R.string.str_phoneme_dict_section), info.displayName,
                    () -> {
                        PhonemeDictManager.deleteDict(this, info.key);
                        refreshDictRowStatus(info, status, btn);
                    });
        } else {
            downloadPhonemeDict(info, status, btn);
        }
    }

    /** 下载指定音素词典，进度用 ProgressDialog 展示。 */
    private void downloadPhonemeDict(final PhonemeDictManager.DictInfo info,
                                     final TextView status, final TextView btn) {
        if (PhonemeDictManager.isDownloading()) {
            return;
        }
        btn.setEnabled(false);
        btn.setText(R.string.str_pronunciation_model_downloading);
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle(R.string.str_phoneme_dict_section);
        pd.setMessage(getString(R.string.str_phoneme_dict_downloading, info.displayName));
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setCancelable(false);
        pd.show();
        PhonemeDictManager.downloadIfMissing(this, info.key, new PhonemeDictManager.DownloadListener() {
            @Override
            public void onProgress(int percent, long soFarBytes, long totalBytes) {
                runOnUiThread(() -> {
                    if (percent < 0) {
                        // 总大小未知（chunked 无 Content-Length）：用不确定进度动画，避免静止
                        if (!pd.isIndeterminate()) {
                            pd.setIndeterminate(true);
                        }
                    } else {
                        if (pd.isIndeterminate()) {
                            pd.setIndeterminate(false);
                        }
                        pd.setProgress(percent);
                    }
                });
            }

            @Override
            public void onCompleted() {
                runOnUiThread(() -> {
                    pd.dismiss();
                    Toast.makeText(HistoryGroupSettingActivity.this,
                            R.string.str_record_download_complete, Toast.LENGTH_SHORT).show();
                    refreshDictRowStatus(info, status, btn);
                });
            }

            @Override
            public void onError(Throwable throwable) {
                runOnUiThread(() -> {
                    pd.dismiss();
                    refreshDictRowStatus(info, status, btn);
                    Toast.makeText(HistoryGroupSettingActivity.this,
                            getString(R.string.str_phoneme_dict_download_failed,
                                    throwable != null ? throwable.getMessage() : info.key),
                            Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    /** 刷新 Whisper 识别模型行：已下载显示删除按钮，未下载显示大小 + 下载按钮。 */
    private void refreshWhisperModelRow(TextView status, TextView downloadBtn) {
        downloadBtn.setVisibility(View.VISIBLE);
        downloadBtn.setEnabled(true);
        if (WhisperModelManager.areModelsReady(this)) {
            status.setText(getString(R.string.str_whisper_section));
            downloadBtn.setText(R.string.str_delete_btn);
        } else {
            long mb = WhisperModelManager.missingTotalSizeKb(this) / 1024;
            status.setText(getString(R.string.str_whisper_section) + " · " + mb + " MB");
            downloadBtn.setText(R.string.str_pronunciation_download_btn);
        }
    }

    /** Whisper 模型行操作：已下载 → 删除；未下载 → 下载。 */
    private void onWhisperModelAction(final TextView status, final TextView downloadBtn) {
        if (WhisperModelManager.areModelsReady(this)) {
            confirmDelete(getString(R.string.str_whisper_section),
                    getString(R.string.str_whisper_section), () -> {
                        WhisperModelManager.deleteAllModels(this);
                        refreshWhisperModelRow(status, downloadBtn);
                    });
        } else {
            downloadPronModels(status, downloadBtn);
        }
    }

    /** 串行下载缺失的语音识别模型。 */
    private void downloadPronModels(final TextView status, final TextView downloadBtn) {
        if (mDownloadingModels) {
            return;
        }
        mDownloadingModels = true;
        downloadBtn.setEnabled(false);
        downloadBtn.setText(R.string.str_pronunciation_model_downloading);
        final int total = WhisperModelManager.missingModels(this).size();
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle(R.string.str_pronunciation_section);
        pd.setMessage(getString(R.string.str_record_downloading, "", 0, total));
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setCancelable(false);
        pd.show();
        WhisperModelManager.downloadMissingModels(this,
                new WhisperModelManager.DownloadListener() {
                    @Override
                    public void onFileStart(String fileName, int index, int totalCount) {
                        runOnUiThread(() -> pd.setMessage(getString(
                                R.string.str_record_downloading, fileName, index, totalCount)));
                    }

                    @Override
                    public void onFileProgress(String fileName, int percent,
                                               long soFarBytes, long totalBytes) {
                        runOnUiThread(() -> pd.setProgress(percent));
                    }

                    @Override
                    public void onFileCompleted(String fileName, int completedCount,
                                                int totalCount) {
                    }

                    @Override
                    public void onAllCompleted() {
                        runOnUiThread(() -> {
                            pd.dismiss();
                            mDownloadingModels = false;
                            Toast.makeText(HistoryGroupSettingActivity.this,
                                    R.string.str_record_download_complete,
                                    Toast.LENGTH_SHORT).show();
                            refreshWhisperModelRow(status, downloadBtn);
                        });
                    }

                    @Override
                    public void onError(String fileName, Throwable throwable) {
                        runOnUiThread(() -> {
                            pd.dismiss();
                            mDownloadingModels = false;
                            refreshWhisperModelRow(status, downloadBtn);
                            Toast.makeText(HistoryGroupSettingActivity.this,
                                    getString(R.string.str_record_download_failed, fileName),
                                    Toast.LENGTH_SHORT).show();
                        });
                    }
                });
    }

    /**
     * 语言选择：可选语言 = 发音评分（CTC 模型 ∪ 音素词典）∪ 语音识别模型；
     * 选定后「发音评分」与「语音识别模型」两区都只展示该语言的内容。选择会被记住。
     */
    private void setupModelLang(Spinner spinner) {
        final List<String> langs = modelSectionLangs();
        if (langs.isEmpty()) {
            return;
        }
        mModelLang = normalizeLang(mSettings.getHistoryModelLang());
        String[] names = new String[langs.size()];
        int sel = 0;
        for (int i = 0; i < langs.size(); i++) {
            names[i] = langDisplayName(langs.get(i));
            if (langs.get(i).equals(mModelLang)) {
                sel = i;
            }
        }
        if (!langs.contains(mModelLang)) {
            // 记住的语言当前没有对应内容：退回第一项并同步设置
            mModelLang = langs.get(0);
            mSettings.setHistoryModelLang(mModelLang);
            sel = 0;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(sel);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < langs.size()
                        && !langs.get(position).equals(mModelLang)) {
                    mModelLang = langs.get(position);
                    mSettings.setHistoryModelLang(mModelLang);
                    refreshPhonemeCtcModelRows();
                    buildSherpaModelRows();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        refreshPhonemeCtcModelRows();
    }

    private void refreshPhonemeCtcModelRows() {
        if (mPhonemeCtcContainer == null) {
            return;
        }
        mPhonemeCtcContainer.removeAllViews();
        List<PhonemeCtcModelManager.Model> ctcModels =
                PhonemeCtcModelManager.getModelsForLang(mModelLang);
        boolean hasDict = !PhonemeDictManager.getDictsForLang(mModelLang).isEmpty();
        if (ctcModels.isEmpty() && !hasDict) {
            mPhonemeCtcContainer.addView(hintText(getString(R.string.str_phoneme_none_for_lang)));
            return;
        }
        // 与「语音识别模型」区保持同一套行样式：一行一个模型（名称/状态 + 右侧按钮）；
        // 语言由上面的语言选择器决定，行内不再重复语言小标题。
        // 同一语言可有多个打分模型（如 base-960h / XLSR-53），各自一行独立下载与删除
        for (PhonemeCtcModelManager.Model model : ctcModels) {
            mPhonemeCtcContainer.addView(createPhonemeCtcRow(mPhonemeCtcContainer, model));
        }
        for (PhonemeDictManager.DictInfo info : PhonemeDictManager.getDictsForLang(mModelLang)) {
            mPhonemeCtcContainer.addView(createDictRow(mPhonemeCtcContainer, info));
        }
    }

    /** 语言选择器涉及的语言：发音评分语言 ∪ 语音识别模型语言（按出现顺序去重）。 */
    private List<String> modelSectionLangs() {
        List<String> langs = new ArrayList<>();
        for (String lang : phonemeSectionLangs()) {
            if (!langs.contains(lang)) {
                langs.add(lang);
            }
        }
        for (SherpaModelManager.Model model : SherpaModelManager.INSTANCE.asrModels()) {
            String lang = normalizeLang(model.getLang());
            if (!lang.isEmpty() && !langs.contains(lang)) {
                langs.add(lang);
            }
        }
        return langs;
    }

    /** 语言代码统一：忽略大小写，中英双语归到 zh_en。 */
    private static String normalizeLang(String lang) {
        if (lang == null) {
            return "";
        }
        return lang.trim().toLowerCase();
    }

    private TextView hintText(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(getResources().getColor(R.color.secondary_text));
        tv.setTextSize(13);
        float density = getResources().getDisplayMetrics().density;
        tv.setPadding(0, (int) (4 * density), 0, (int) (4 * density));
        return tv;
    }

    /** 音素打分模型区涉及的语言：CTC 模型语言 ∪ 音素词典语言（按出现顺序去重）。 */
    private List<String> phonemeSectionLangs() {
        List<String> langs = new ArrayList<>();
        for (String lang : PhonemeCtcModelManager.getSupportedLangs()) {
            if (!langs.contains(lang)) {
                langs.add(lang);
            }
        }
        for (PhonemeDictManager.DictInfo d : PhonemeDictManager.getDicts()) {
            if (!langs.contains(d.lang)) {
                langs.add(d.lang);
            }
        }
        return langs;
    }

    /** 通用删除确认对话框：确认后执行 action。 */
    private void confirmDelete(String title, String what, Runnable action) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(getString(R.string.str_delete_confirm, what))
                .setPositiveButton(R.string.str_delete_btn, (d, w) -> {
                    if (action != null) {
                        action.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 语言代码 → 显示名（名称表见 {@link LanguageCatalog}）。 */
    private static String langDisplayName(String lang) {
        return LanguageCatalog.englishNameOf(lang);
    }

    /** 创建一个音素打分模型行：状态文字 + 单个操作按钮（下载 / 删除切换）。 */
    private View createPhonemeCtcRow(final LinearLayout container,
                                     final PhonemeCtcModelManager.Model model) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.setPadding(0, dp(6), 0, dp(6));   // 与「语音识别模型」区行距一致

        TextView status = new TextView(this);
        status.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        status.setTextSize(14);
        status.setTextColor(getResources().getColor(R.color.secondary_text));
        row.addView(status);

        TextView btn = new TextView(this);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.leftMargin = (int) (8 * density);
        btn.setLayoutParams(btnLp);
        btn.setBackground(getResources().getDrawable(R.drawable.history_card_btn_subtle));
        btn.setPadding((int) (14 * density), (int) (5 * density),
                (int) (14 * density), (int) (5 * density));
        btn.setTextSize(13);
        btn.setTextColor(getResources().getColor(R.color.secondary_text));
        row.addView(btn);

        refreshPhonemeCtcRowStatus(model, status, btn);
        btn.setOnClickListener(v -> onPhonemeCtcModelAction(model));
        return row;
    }

    /**
     * 刷新单个音素打分模型行：已下载显示删除按钮（并标注是否为当前使用的模型），
     * 未下载显示大小 + 下载按钮。
     */
    private void refreshPhonemeCtcRowStatus(PhonemeCtcModelManager.Model model,
                                            TextView status, TextView btn) {
        btn.setVisibility(View.VISIBLE);
        boolean downloading = model.name.equals(mDownloadingCtcModelKey);
        btn.setEnabled(!downloading);
        if (PhonemeCtcModelManager.isModelReady(this, model)) {
            // 标注「当前使用」：用户选中的模型未下载时会回退到其它就绪模型，故以实际生效的为准
            PhonemeCtcModelManager.Model active =
                    PhonemeCtcModelManager.getSelectedModel(this, model.lang);
            status.setText(active == model
                    ? model.displayName + " " + getString(R.string.str_phoneme_ctc_in_use)
                    : model.displayName);
            btn.setText(R.string.str_delete_btn);
        } else {
            status.setText(model.displayName + " · " + (model.sizeKb / 1024) + " MB");
            btn.setText(downloading ? R.string.str_pronunciation_model_downloading
                    : R.string.str_pronunciation_download_btn);
        }
    }

    /** 模型行操作：已下载 → 删除；未下载 → 下载。 */
    private void onPhonemeCtcModelAction(final PhonemeCtcModelManager.Model model) {
        if (PhonemeCtcModelManager.isModelReady(this, model)) {
            confirmDelete(getString(R.string.str_phoneme_ctc_section), model.displayName,
                    () -> {
                        PhonemeCtcModelManager.deleteModel(this, model);
                        // 释放已加载的推理会话，避免删除后 OrtSession 仍常驻内存
                        CtcPhonemeScorer.releaseSession(this, model);
                        // 整表重建：「当前使用」标记可能因删除而转移到其它模型
                        refreshPhonemeCtcModelRows();
                    });
        } else {
            downloadPhonemeCtcModel(model);
        }
    }

    /** 串行下载指定的音素打分模型（进度样式同 Whisper 模型下载）。 */
    private void downloadPhonemeCtcModel(final PhonemeCtcModelManager.Model model) {
        if (mDownloadingModels) {
            return;
        }
        mDownloadingModels = true;
        mDownloadingCtcModelKey = model.name;
        refreshPhonemeCtcModelRows();

        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle(R.string.str_phoneme_ctc_section);
        pd.setMessage(getString(R.string.str_record_downloading, model.displayName, 0, 1));
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setCancelable(false);
        pd.show();
        PhonemeCtcModelManager.downloadModel(this, model,
                new PhonemeCtcModelManager.DownloadListener() {
                    @Override
                    public void onFileStart(String fileName, int index, int totalCount) {
                        runOnUiThread(() -> pd.setMessage(getString(
                                R.string.str_record_downloading, fileName, index, totalCount)));
                    }

                    @Override
                    public void onFileProgress(String fileName, int percent,
                                               long soFarBytes, long totalBytes) {
                        runOnUiThread(() -> pd.setProgress(percent));
                    }

                    @Override
                    public void onFileCompleted(String fileName, int completedCount,
                                                int totalCount) {
                    }

                    @Override
                    public void onAllCompleted() {
                        finishCtcDownload(pd, R.string.str_record_download_complete, null);
                    }

                    @Override
                    public void onError(String fileName, Throwable throwable) {
                        finishCtcDownload(pd, R.string.str_phoneme_ctc_download_failed, fileName);
                    }
                });
    }

    /**
     * 结束一次音素模型下载：收起进度框、清并发标志并整表重建（行 view 在下载期间可能被重建过）。
     *
     * @param msgRes 提示文案资源 id
     * @param arg    文案参数；为 null 时按无参文案处理
     */
    private void finishCtcDownload(final ProgressDialog pd, final int msgRes, final String arg) {
        runOnUiThread(() -> {
            mDownloadingModels = false;
            mDownloadingCtcModelKey = null;
            if (isFinishing() || isDestroyed()) {
                return;
            }
            pd.dismiss();
            refreshPhonemeCtcModelRows();
            String msg = arg == null ? getString(msgRes) : getString(msgRes, arg);
            Toast.makeText(HistoryGroupSettingActivity.this, msg, Toast.LENGTH_SHORT).show();
        });
    }
}
