package com.mmjang.ankihelper.ui.mmdx;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NavUtils;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.dict.DictLanguageType;
import com.mmjang.ankihelper.data.dict.MultiMdxConfig;
import com.mmjang.ankihelper.data.dict.mdict.MdictInformation;
import com.mmjang.ankihelper.data.dict.mdict.MdictManager;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.util.Constant;
import com.mmjang.ankihelper.util.RegexUtil;
import com.mmjang.ankihelper.util.StringUtil;

import java.util.ArrayList;
import java.util.List;

public class MultiMdxEditorActivity extends AppCompatActivity {

    private String mConfigNameToEdit;
    private MultiMdxConfig mConfigForEdit;

    // views
    private EditText dictNameEditText;
    private Spinner languageNameSpinner;
    private EditText customFieldsEditText;
    private EditText dictIntroEditText;
    private Button btnSelectMemberDicts;
    private TextView textSelectedMembers;

    // member dict data
    private List<MdictInformation> allMdicts = new ArrayList<>();
    private List<Integer> selectedMemberIds = new ArrayList<>();
    private boolean[] checkedMemberPositions;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(MultiMdxEditorActivity.this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tango_location_editor);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        setViewMember();
        loadMdictList();
        handleIntent();
        populateLanguageName();
        setupMemberSelectButton();

        if (mConfigForEdit != null) {
            customFieldsEditText.setText(mConfigForEdit.getCustomFields());
            dictIntroEditText.setText(mConfigForEdit.getDictIntro());
            selectedMemberIds = new ArrayList<>(mConfigForEdit.getMemberDictIds());
            updateSelectedMembersText();
            initCheckedPositions();
        }
    }

    private void setViewMember() {
        dictNameEditText = (EditText) findViewById(R.id.text_edit_dict_name);
        languageNameSpinner = (Spinner) findViewById(R.id.language_name_spinner);
        customFieldsEditText = (EditText) findViewById(R.id.edittext_custom_fields);
        dictIntroEditText = (EditText) findViewById(R.id.text_view_dictionary_introduction);
        btnSelectMemberDicts = (Button) findViewById(R.id.btn_select_member_dicts);
        textSelectedMembers = (TextView) findViewById(R.id.textview_selected_members);
    }

    private void loadMdictList() {
        MdictManager mm = new MdictManager(MyApplication.getContext(), "");
        allMdicts = mm.getDictInfoList();
    }

    private void handleIntent() {
        Intent intent = getIntent();
        if (intent != null) {
            String action = intent.getAction();
            if (action != null && action.equals(Intent.ACTION_SEND)) {
                mConfigNameToEdit = intent.getStringExtra(Intent.EXTRA_TEXT);
                List<MultiMdxConfig> configs = MultiMdxConfig.readAllFromSettings();
                for (MultiMdxConfig cfg : configs) {
                    if (cfg.getName().equals(mConfigNameToEdit)) {
                        mConfigForEdit = cfg;
                        dictNameEditText.setText(mConfigNameToEdit);
                        break;
                    }
                }
            }
        }
    }

    private void populateLanguageName() {
        ArrayAdapter<String> languageNameSpinnerAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, DictLanguageType.getLanguageNameList());
        languageNameSpinner.setAdapter(languageNameSpinnerAdapter);
        if (mConfigForEdit != null) {
            languageNameSpinner.setSelection(mConfigForEdit.getLangIndex());
        }
    }

    private void setupMemberSelectButton() {
        btnSelectMemberDicts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMemberDictSelector();
            }
        });
    }

    private void showMemberDictSelector() {
        // Refresh MDX dict list in case dictionaries were imported after opening this activity
        loadMdictList();
        if (allMdicts.isEmpty()) {
            Toast.makeText(this, "没有可用的MDX词典，请先导入", Toast.LENGTH_SHORT).show();
            return;
        }
        initCheckedPositions();

        String[] names = new String[allMdicts.size()];
        for (int i = 0; i < allMdicts.size(); i++) {
            String path = allMdicts.get(i).getDictName();
            names[i] = path.substring(path.lastIndexOf("/") + 1);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("选择成员词典");
        builder.setMultiChoiceItems(names, checkedMemberPositions, (dialog, which, isChecked) -> checkedMemberPositions[which] = isChecked);
        builder.setPositiveButton("确定", (dialog, which) -> {
            selectedMemberIds.clear();
            for (int i = 0; i < checkedMemberPositions.length; i++) {
                if (checkedMemberPositions[i]) {
                    selectedMemberIds.add(allMdicts.get(i).getId());
                }
            }
            updateSelectedMembersText();
        });
        builder.setNegativeButton("取消", null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void initCheckedPositions() {
        checkedMemberPositions = new boolean[allMdicts.size()];
        for (int i = 0; i < allMdicts.size(); i++) {
            checkedMemberPositions[i] = selectedMemberIds.contains(allMdicts.get(i).getId());
        }
    }

    private void updateSelectedMembersText() {
        if (selectedMemberIds.isEmpty()) {
            textSelectedMembers.setText("未选择");
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < allMdicts.size(); i++) {
                if (selectedMemberIds.contains(allMdicts.get(i).getId())) {
                    String path = allMdicts.get(i).getDictName();
                    String name = path.substring(path.lastIndexOf("/") + 1);
                    if (sb.length() > 0) sb.append("\n");
                    sb.append("• ").append(name);
                }
            }
            textSelectedMembers.setText(sb.toString());
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.activity_locator_editor_menu_entry, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_item_save_locator_edit) {
            if (saveConfig()) {
                finish();
            }
        } else if (item.getItemId() == android.R.id.home) {
            NavUtils.navigateUpFromSameTask(this);
            return true;
        }
        return true;
    }

    private boolean saveConfig() {
        String dictName = dictNameEditText.getText().toString().trim();
        String fields = customFieldsEditText.getText().toString().trim();
        String dictIntro = dictIntroEditText.getText().toString().trim();

        if (dictName.isEmpty()) {
            Toast.makeText(this, "词典名称不能为空", Toast.LENGTH_SHORT).show();
            return false;
        }

        // validate custom fields (same as MdictEditorActivity)
        String regex = "^(?!.*\\s)(?!.*@\\s|@\\s|@{2,})(?!(.*@)*\\w+\\+\\w+(@.*)*|\\+\\+)[\\w\\s@]*[+]?[\\w\\s@]*(?<!\\s)$";
        if (TextUtils.isEmpty(fields)) {
            fields = "关键字@+释义";
        }
        String[] fieldArr = fields.split("@");
        if (!RegexUtil.isMatch(regex, fields) || StringUtil.contain(fieldArr, "")) {
            Toast.makeText(this, "自定义字段格式错误", Toast.LENGTH_LONG).show();
            return false;
        }
        if (!fields.contains(Constant.MDX_ADD_TAG)) {
            Toast.makeText(this, "缺少包含+的字段", Toast.LENGTH_LONG).show();
            return false;
        }
        if (!StringUtil.contain(fieldArr, Constant.DICT_FIELD_KEYWORD)) {
            Toast.makeText(this, "缺少关键字字段", Toast.LENGTH_LONG).show();
            return false;
        }
        if (!StringUtil.hasNoDuplicates(fieldArr)) {
            Toast.makeText(this, "字段不能重复", Toast.LENGTH_LONG).show();
            return false;
        }

        // check name conflict
        if (mConfigForEdit == null) {
            List<MultiMdxConfig> configs = MultiMdxConfig.readAllFromSettings();
            for (MultiMdxConfig cfg : configs) {
                if (cfg.getName().equals(dictName)) {
                    Toast.makeText(this, "该名称已存在", Toast.LENGTH_SHORT).show();
                    return false;
                }
            }
        }

        if (selectedMemberIds.isEmpty()) {
            Toast.makeText(this, "请至少选择一个成员词典", Toast.LENGTH_SHORT).show();
            return false;
        }

        MultiMdxConfig config;
        if (mConfigForEdit != null) {
            if (!dictName.equals(mConfigNameToEdit)) {
                // remove old entry
                MultiMdxConfig.delete(mConfigNameToEdit);
            }
            config = mConfigForEdit;
        } else {
            config = new MultiMdxConfig();
        }

        config.setName(dictName);
        config.setLangIndex(languageNameSpinner.getSelectedItemPosition());
        config.setCustomFields(fields);
        config.setDictIntro(dictIntro);
        config.setMemberDictIds(new ArrayList<>(selectedMemberIds));
        config.setChecked(true);
        config.save();

        return true;
    }
}
