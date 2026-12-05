package com.mmjang.ankihelper.ui.ai;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.textfield.TextInputEditText;
import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServerConfig;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.util.ActivityUtil;
import com.mmjang.ankihelper.util.ColorThemeUtils;

import java.util.ArrayList;
import java.util.List;

public class AISettingsActivity extends AppCompatActivity {

    private Settings settings;
    private AIServiceManager aiManager;
    private AIServerConfig currentConfig;

    private SwitchCompat switchEnable;
    private SwitchCompat switchAutoEnhance;
    private SwitchCompat switchCacheEnable;
    private EditText editBaseUrl;
    private TextInputEditText editApiKey;
    private TextView textViewModel;
    private TextView btnFetchModels;
    private TextView btnClearCache;
    private TextView btnFieldAlias;
    private TextView btnAiLookupPrompt;
    private TextView btnAiEnhancePrompt;

    private List<AIServerConfig> allConfigs;
    private boolean isSwitchingConfig = false;

    private TextView textviewAiConfigName;
    private TextView btnAddConfig;
    private TextView btnDeleteConfig;
    private TextView btnAiAddModel;
    private TextView btnAiDeleteModel;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        settings = Settings.getInstance(MyApplication.getContext());
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        ActivityUtil.checkAndStartAnkiDroid(this);
        setContentView(R.layout.activity_ai_settings);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        aiManager = AIServiceManager.getInstance();
        currentConfig = aiManager.getCurrentConfig();
        if (currentConfig == null) {
            currentConfig = new AIServerConfig();
        }

        initViews();
        loadValues();
        setupListeners();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ActivityUtil.checkAndStartAnkiDroid(this);
    }

    private void initViews() {
        switchEnable = findViewById(R.id.switch_ai_enable);
        switchAutoEnhance = findViewById(R.id.switch_ai_auto_enhance);
        switchCacheEnable = findViewById(R.id.switch_ai_cache_enable);
        editBaseUrl = findViewById(R.id.edittext_ai_base_url);
        editApiKey = findViewById(R.id.edittext_ai_api_key);
        textViewModel = findViewById(R.id.textview_ai_model);
        btnFetchModels = findViewById(R.id.btn_ai_fetch_models);
        btnAiAddModel = findViewById(R.id.btn_ai_add_model);
        btnAiDeleteModel = findViewById(R.id.btn_ai_delete_model);
        btnClearCache = findViewById(R.id.btn_ai_clear_cache);
        btnFieldAlias = findViewById(R.id.btn_ai_field_alias);
        btnAiLookupPrompt = findViewById(R.id.btn_ai_lookup_prompt);
        btnAiEnhancePrompt = findViewById(R.id.btn_ai_enhance_prompt);
        textviewAiConfigName = findViewById(R.id.textview_ai_config_name);
        btnAddConfig = findViewById(R.id.btn_ai_add_config);
        btnDeleteConfig = findViewById(R.id.btn_ai_delete_config);

    }

    private void loadValues() {
        switchEnable.setChecked(settings.getAiEnable());
        switchAutoEnhance.setChecked(settings.getAiAutoEnhance());
        switchCacheEnable.setChecked(settings.getAiCacheEnable());

        if (currentConfig != null) {
            editBaseUrl.setText(currentConfig.getBaseUrl());
            editApiKey.setText(currentConfig.getApiKey());
            updateModelDisplay(currentConfig.getModel());
        }
        refreshConfigList();
    }

    private void setupListeners() {
        switchEnable.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setAiEnable(isChecked);
        });

        switchAutoEnhance.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setAiAutoEnhance(isChecked);
        });

        switchCacheEnable.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.setAiCacheEnable(isChecked);
        });

        editBaseUrl.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (isSwitchingConfig) return;
                currentConfig.setBaseUrl(s.toString().trim());
                saveCurrentConfig();
                refreshConfigList();
            }
        });

        editApiKey.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (isSwitchingConfig) return;
                currentConfig.setApiKey(s.toString().trim());
                saveCurrentConfig();
                refreshConfigList();
            }
        });

        textViewModel.setOnClickListener(v -> showModelSelectionDialog());

        btnFetchModels.setOnClickListener(v -> fetchModels());
        btnAiAddModel.setOnClickListener(v -> addModelManually());
        btnAiDeleteModel.setOnClickListener(v -> deleteModel());

        textviewAiConfigName.setOnClickListener(v -> showConfigSelectorDialog());
        textviewAiConfigName.setOnLongClickListener(v -> {
            showConfigRenameDialog();
            return true;
        });
        btnAddConfig.setOnClickListener(v -> addNewConfig());
        btnDeleteConfig.setOnClickListener(v -> deleteCurrentConfig());

        btnClearCache.setOnClickListener(v -> {
            aiManager.clearCache();
            Toast.makeText(this, R.string.toast_ai_cache_cleared, Toast.LENGTH_SHORT).show();
        });

        btnFieldAlias.setOnClickListener(v -> showFieldAliasDialog());

        btnAiLookupPrompt.setOnClickListener(v -> {
            Intent intent = new Intent(AISettingsActivity.this, PromptManagerActivity.class);
            intent.putExtra(PromptManagerActivity.EXTRA_PROMPT_TYPE, PromptManagerActivity.TYPE_LOOKUP);
            startActivity(intent);
        });
        btnAiEnhancePrompt.setOnClickListener(v -> {
            Intent intent = new Intent(AISettingsActivity.this, PromptManagerActivity.class);
            intent.putExtra(PromptManagerActivity.EXTRA_PROMPT_TYPE, PromptManagerActivity.TYPE_ENHANCE);
            startActivity(intent);
        });
    }

    private void saveCurrentConfig() {
        if (currentConfig != null) {
            aiManager.saveCurrentConfig(currentConfig);
        }
    }

    private void updateModelDisplay(String model) {
        if (model != null && !model.isEmpty()) {
            textViewModel.setText(model);
        } else {
            textViewModel.setText(getString(R.string.label_ai_model) + ": " + getString(R.string.toast_ai_config_incomplete));
        }
    }

    private void fetchModels() {
        String baseUrl = editBaseUrl.getText().toString().trim();
        String apiKey = editApiKey.getText().toString().trim();

        if (baseUrl.isEmpty() || apiKey.isEmpty()) {
            Toast.makeText(this, R.string.toast_ai_config_incomplete, Toast.LENGTH_SHORT).show();
            return;
        }

        btnFetchModels.setEnabled(false);
        btnFetchModels.setText(R.string.btn_ai_fetch_models);

        new Thread(() -> {
            try {
                com.mmjang.ankihelper.data.ai.LLMBackend tempBackend =
                        new com.mmjang.ankihelper.data.ai.LLMBackend(baseUrl, apiKey);
                List<String> fetchedModels = tempBackend.fetchModels();

                runOnUiThread(() -> {
                    btnFetchModels.setEnabled(true);
                    btnFetchModels.setText(R.string.btn_ai_fetch_models);

                    if (fetchedModels != null && !fetchedModels.isEmpty()) {
                        if (currentConfig != null) {
                            List<String> existingModels = currentConfig.getModels();
                            for (String m : fetchedModels) {
                                if (!existingModels.contains(m)) {
                                    existingModels.add(m);
                                }
                            }
                            saveCurrentConfig();
                        }
                        Toast.makeText(AISettingsActivity.this,
                                getString(R.string.toast_ai_models_fetched, fetchedModels.size()),
                                Toast.LENGTH_SHORT).show();
                        showModelSelectionDialog();
                    } else {
                        Toast.makeText(AISettingsActivity.this,
                                R.string.toast_ai_models_failed, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    btnFetchModels.setEnabled(true);
                    btnFetchModels.setText(R.string.btn_ai_fetch_models);
                    Toast.makeText(AISettingsActivity.this,
                            R.string.toast_ai_models_failed, Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private void showModelSelectionDialog() {
        if (currentConfig == null) return;
        List<String> models = currentConfig.getModels();
        if (models == null || models.isEmpty()) {
            Toast.makeText(this, R.string.toast_model_add_first, Toast.LENGTH_SHORT).show();
            return;
        }

        // Auto-select first model when current model is empty
        String currentModel = currentConfig.getModel();
        if (currentModel == null || currentModel.isEmpty()) {
            currentModel = models.get(0);
            currentConfig.setModel(currentModel);
            saveCurrentConfig();
            updateModelDisplay(currentModel);
        }

        String[] modelArray = models.toArray(new String[0]);
        int checkedIndex = 0;
        for (int i = 0; i < modelArray.length; i++) {
            if (modelArray[i].equals(currentModel)) {
                checkedIndex = i;
                break;
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.label_ai_model);
        builder.setSingleChoiceItems(modelArray, checkedIndex, (dialog, which) -> {
            String selected = modelArray[which];
            currentConfig.setModel(selected);
            saveCurrentConfig();
            updateModelDisplay(selected);
            dialog.dismiss();
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void refreshConfigList() {
        allConfigs = aiManager.getAllConfigs();
        if (allConfigs == null) allConfigs = new ArrayList<>();
        // Find the current config in the list and update display
        String currentId = currentConfig != null ? currentConfig.getId() : null;
        AIServerConfig displayConfig = null;
        for (AIServerConfig c : allConfigs) {
            if (c.getId().equals(currentId)) {
                displayConfig = c;
                break;
            }
        }
        if (displayConfig == null && !allConfigs.isEmpty()) {
            displayConfig = allConfigs.get(0);
        }
        if (displayConfig != null && !displayConfig.getId().equals(currentId)) {
            switchToConfig(displayConfig);
        } else if (displayConfig != null) {
            textviewAiConfigName.setText(displayConfig.getDisplayName());
        }
    }

    private void switchToConfig(AIServerConfig config) {
        if (config == null) return;
        isSwitchingConfig = true;
        currentConfig = config;
        editBaseUrl.setText(config.getBaseUrl());
        editApiKey.setText(config.getApiKey());
        updateModelDisplay(config.getModel());
        isSwitchingConfig = false;
        textviewAiConfigName.setText(config.getDisplayName());
        // Ensure the config is saved/updated in the list
        aiManager.saveCurrentConfig(config);
    }

    private void showConfigSelectorDialog() {
        if (allConfigs == null || allConfigs.size() <= 1) {
            Toast.makeText(this, R.string.toast_ai_config_at_least_one, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[allConfigs.size()];
        int checkedIndex = 0;
        String currentId = currentConfig != null ? currentConfig.getId() : "";
        for (int i = 0; i < allConfigs.size(); i++) {
            names[i] = allConfigs.get(i).getDisplayName();
            if (allConfigs.get(i).getId().equals(currentId)) {
                checkedIndex = i;
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.tv_ai_server_config);
        builder.setSingleChoiceItems(names, checkedIndex, (dialog, which) -> {
            AIServerConfig selected = allConfigs.get(which);
            if (!selected.getId().equals(currentId)) {
                switchToConfig(selected);
            }
            dialog.dismiss();
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void addModelManually() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText input = new EditText(this);
        input.setHint(R.string.dialog_add_model_hint);
        input.setBackgroundResource(com.mmjang.ankihelper.R.drawable.edit_background);
        layout.addView(input);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.dialog_add_model_title);
        builder.setView(layout);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            String model = input.getText().toString().trim();
            if (!model.isEmpty() && currentConfig != null) {
                List<String> models = currentConfig.getModels();
                if (!models.contains(model)) {
                    models.add(model);
                    saveCurrentConfig();
                    Toast.makeText(this, getString(R.string.toast_model_added, model), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, R.string.toast_model_exists, Toast.LENGTH_SHORT).show();
                }
            }
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void deleteModel() {
        if (currentConfig == null) return;
        List<String> models = currentConfig.getModels();
        if (models == null || models.isEmpty()) {
            Toast.makeText(this, R.string.toast_model_no_models, Toast.LENGTH_SHORT).show();
            return;
        }

        String[] modelArray = models.toArray(new String[0]);
        boolean[] checked = new boolean[modelArray.length];

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.toast_model_select_delete);
        builder.setMultiChoiceItems(modelArray, checked, (dialog, which, isChecked) -> {
            checked[which] = isChecked;
        });
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            List<String> toRemove = new ArrayList<>();
            for (int i = 0; i < modelArray.length; i++) {
                if (checked[i]) {
                    toRemove.add(modelArray[i]);
                }
            }
            if (toRemove.isEmpty()) {
                Toast.makeText(this, R.string.toast_model_none_selected, Toast.LENGTH_SHORT).show();
                return;
            }
            models.removeAll(toRemove);
            if (toRemove.contains(currentConfig.getModel())) {
                currentConfig.setModel("");
                updateModelDisplay("");
            }
            saveCurrentConfig();
            Toast.makeText(this, getString(R.string.toast_model_deleted, toRemove.size()), Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void addNewConfig() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText input = new EditText(this);
        input.setHint(R.string.dialog_ai_config_name_hint);
        input.setBackgroundResource(com.mmjang.ankihelper.R.drawable.edit_background);
        layout.addView(input);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.dialog_ai_config_name_title);
        builder.setView(layout);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            String name = input.getText().toString().trim();
            AIServerConfig newConfig = new AIServerConfig();
            if (!name.isEmpty()) {
                newConfig.setName(name);
            }
            aiManager.saveCurrentConfig(newConfig);
            switchToConfig(newConfig);
            refreshConfigList();
            Toast.makeText(AISettingsActivity.this,
                    getString(R.string.toast_ai_config_switched, newConfig.getDisplayName()),
                    Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void showConfigRenameDialog() {
        if (currentConfig == null) return;
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText input = new EditText(this);
        input.setHint(R.string.dialog_ai_config_name_hint);
        input.setText(currentConfig.getName());
        input.setSelection(input.getText().length());
        input.setBackgroundResource(com.mmjang.ankihelper.R.drawable.edit_background);
        layout.addView(input);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.dialog_ai_config_name_title);
        builder.setView(layout);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            String name = input.getText().toString().trim();
            if (!name.isEmpty()) {
                currentConfig.setName(name);
                saveCurrentConfig();
                refreshConfigList();
            }
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void deleteCurrentConfig() {
        if (allConfigs == null || allConfigs.isEmpty()) return;
        if (currentConfig == null) return;

        String configName = currentConfig.getDisplayName();
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.toast_ai_config_delete_confirm, configName))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    aiManager.deleteConfig(currentConfig.getId());
                    allConfigs = aiManager.getAllConfigs();
                    if (allConfigs != null && !allConfigs.isEmpty()) {
                        switchToConfig(allConfigs.get(0));
                    } else {
                        currentConfig = new AIServerConfig();
                        isSwitchingConfig = true;
                        editBaseUrl.setText("");
                        editApiKey.setText("");
                        updateModelDisplay("");
                        textviewAiConfigName.setText("");
                        isSwitchingConfig = false;
                    }
                    refreshConfigList();
                    Toast.makeText(AISettingsActivity.this,
                            R.string.toast_ai_config_deleted, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showFieldAliasDialog() {
        // Canonical field names and their current aliases
        String[][] fields = {
                {"AI 内容", ""},
                {"AI 笔记", ""}
        };

        // Load existing aliases
        try {
            String aliasJson = settings.getAiFieldAliases();
            if (aliasJson != null && !aliasJson.isEmpty()) {
                org.json.JSONObject obj = new org.json.JSONObject(aliasJson);
                for (int i = 0; i < fields.length; i++) {
                    if (obj.has(fields[i][0])) {
                        fields[i][1] = obj.getString(fields[i][0]);
                    }
                }
            }
        } catch (Exception ignored) {}

        // Build dialog
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final EditText[] editTexts = new EditText[fields.length];
        for (int i = 0; i < fields.length; i++) {
            TextView label = new TextView(this);
            label.setText(fields[i][0]);
            label.setTextSize(14);
            label.setPadding(0, 16, 0, 4);

            EditText input = new EditText(this);
            input.setHint(fields[i][0]);
            input.setText(fields[i][1]);
            input.setBackgroundResource(com.mmjang.ankihelper.R.drawable.edit_background);
            editTexts[i] = input;

            layout.addView(label);
            layout.addView(input);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.tv_ai_field_alias);
        builder.setView(layout);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
            try {
                org.json.JSONObject obj = new org.json.JSONObject();
                for (int i = 0; i < fields.length; i++) {
                    String alias = editTexts[i].getText().toString().trim();
                    if (!alias.isEmpty() && !alias.equals(fields[i][0])) {
                        obj.put(fields[i][0], alias);
                    }
                }
                settings.setAiFieldAliases(obj.toString());
            } catch (Exception ignored) {}
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private static abstract class SimpleTextWatcher implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void afterTextChanged(Editable s) {}
    }
}
