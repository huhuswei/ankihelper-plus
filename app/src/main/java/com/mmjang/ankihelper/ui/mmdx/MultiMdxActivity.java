package com.mmjang.ankihelper.ui.mmdx;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NavUtils;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.data.dict.MultiMdxConfig;
import com.mmjang.ankihelper.ui.mmdx.helper.SimpleItemTouchHelperCallback;

import java.util.ArrayList;
import java.util.List;

public class MultiMdxActivity extends AppCompatActivity {
    private List<MultiMdxConfig> mConfigList;
    RecyclerView locatorListView;
    MultiMdxAdapter mLocatorAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(MultiMdxActivity.this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tango_manager);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        setTitle(R.string.title_mmdx_str);


        FloatingActionButton fab = (FloatingActionButton) findViewById(R.id.add_locator);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(MultiMdxActivity.this, MultiMdxEditorActivity.class);
                startActivity(intent);
            }
        });
        initLocatorList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        List<MultiMdxConfig> newList = MultiMdxConfig.readAllFromSettings();
        mConfigList.clear();
        mConfigList.addAll(newList);
        mLocatorAdapter.notifyDataSetChanged();
    }

    private void initLocatorList() {
        mConfigList = new ArrayList<>();
        locatorListView = (RecyclerView) findViewById(R.id.locator_list);
        LinearLayoutManager llm = new LinearLayoutManager(this);
        locatorListView.setLayoutManager(llm);
        mLocatorAdapter = new MultiMdxAdapter(MultiMdxActivity.this, mConfigList);
        locatorListView.setAdapter(mLocatorAdapter);

        ItemTouchHelper.Callback callback = new SimpleItemTouchHelperCallback(mLocatorAdapter);
        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(callback);
        itemTouchHelper.attachToRecyclerView(locatorListView);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.activity_tango_manager_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_item_export_locator) {
            exportConfigs();
        } else if (item.getItemId() == R.id.menu_item_import_locator) {
            importConfigs();
        } else if (item.getItemId() == android.R.id.home) {
            NavUtils.navigateUpFromSameTask(this);
            return true;
        }
        return true;
    }

    private void importConfigs() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if(clipboard.hasPrimaryClip()){
            if(clipboard.getText()!=null){
                String configsString = clipboard.getText().toString();
                List<MultiMdxConfig> imported = parseConfigsString(configsString);
                if(imported != null) {
                    for (MultiMdxConfig cfg : imported) {
                        cfg.save();
                    }
                    onResume();
                }
            }
        }else{
            Toast.makeText(this, "剪贴板为空！", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportConfigs() {
        StringBuilder sb = new StringBuilder();
        for (MultiMdxConfig cfg : mConfigList) {
            sb.append("multimdx|||").append(cfg.getName()).append("|||")
                    .append(cfg.getLangIndex()).append("|||")
                    .append(cfg.getOrder()).append("|||")
                    .append(cfg.isChecked()).append("|||")
                    .append(cfg.getCustomFields()).append("|||");
            List<Integer> ids = cfg.getMemberDictIds();
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(ids.get(i));
            }
            sb.append("\n");
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("multimdx configs", sb.toString());
        clipboard.setPrimaryClip(clip);
        Toast.makeText(this, "已导出到剪贴板", Toast.LENGTH_SHORT).show();
    }

    private List<MultiMdxConfig> parseConfigsString(String raw) {
        List<MultiMdxConfig> configs = new ArrayList<>();
        String[] lines = raw.split("\n");
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] items = line.split("\\|\\|\\|");
            if (items.length < 6 || !items[0].equals("multimdx")) {
                Toast.makeText(this, "格式错误：" + line, Toast.LENGTH_SHORT).show();
                return null;
            }
            try {
                String name = items[1].trim();
                int langIndex = Integer.parseInt(items[2].trim());
                int order = Integer.parseInt(items[3].trim());
                boolean checked = Boolean.parseBoolean(items[4].trim());
                String customFields = items[5].trim();
                List<Integer> ids = new ArrayList<>();
                if (items.length >= 7 && !items[6].trim().isEmpty()) {
                    String[] idStrs = items[6].trim().split(",");
                    for (String idStr : idStrs) {
                        ids.add(Integer.parseInt(idStr.trim()));
                    }
                }
                configs.add(new MultiMdxConfig(name, langIndex, order, checked, customFields, ids));
            } catch (Exception e) {
                Toast.makeText(this, "解析错误：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                return null;
            }
        }
        return configs;
    }
}
