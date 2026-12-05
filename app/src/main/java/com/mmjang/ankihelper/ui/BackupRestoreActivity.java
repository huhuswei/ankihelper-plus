package com.mmjang.ankihelper.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.util.BackupHelper;
import com.mmjang.ankihelper.util.ColorThemeUtils;

/**
 * 备份/恢复：导出备份、导入恢复、自动备份设置。
 */
public class BackupRestoreActivity extends AppCompatActivity {

    private static final int REQUEST_BACKUP_EXPORT = 2001;
    private static final int REQUEST_BACKUP_IMPORT = 2002;
    private static final int REQUEST_BACKUP_TREE = 2003;

    private Settings mSettings;
    private TextView mAutoStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_backup_restore);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.str_backup_restore);
        mSettings = Settings.getInstance(this);

        mAutoStatus = findViewById(R.id.tv_auto_status);

        findViewById(R.id.row_export).setOnClickListener(v -> launchBackupExport());
        findViewById(R.id.row_import).setOnClickListener(v -> launchBackupImport());
        findViewById(R.id.row_auto).setOnClickListener(v -> showAutoBackupDialog());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAutoStatus();
    }

    private void updateAutoStatus() {
        boolean enabled = mSettings.isAutoBackupEnabled();
        String dir = mSettings.getAutoBackupTreeUri();
        int keep = mSettings.getAutoBackupKeepCount();
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.str_enable_auto_backup)).append(": ")
                .append(enabled ? getString(R.string.str_confirm) : getString(R.string.str_cancel));
        if (enabled) {
            sb.append("\n");
            sb.append(getString(R.string.str_auto_backup_keep)).append(": ").append(keep);
            sb.append("\n");
            sb.append(getString(R.string.str_auto_backup_notify)).append(": ")
                    .append(mSettings.getAutoBackupNotifyMode()
                            == Settings.AUTO_BACKUP_NOTIFY_ERROR_ONLY
                            ? getString(R.string.str_auto_backup_notify_error_only)
                            : getString(R.string.str_auto_backup_notify_all));
            sb.append("\n");
            sb.append(getString(R.string.str_auto_backup_interval)).append(": ");
            int intervalValue = mSettings.getAutoBackupIntervalValue();
            if (intervalValue <= 0) {
                sb.append(getString(R.string.str_auto_backup_interval_none));
            } else {
                String[] units = getResources().getStringArray(R.array.auto_backup_interval_units);
                sb.append(intervalValue).append(" ")
                        .append(units[mSettings.getAutoBackupIntervalUnit()]);
            }
        }
        if (!TextUtils.isEmpty(dir)) {
            sb.append("\n");
            sb.append(Uri.parse(dir).getLastPathSegment());
        }
        mAutoStatus.setText(sb.toString());
    }

    private void launchBackupExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE,
                "ankihelper_backup_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",
                        java.util.Locale.getDefault()).format(new java.util.Date()) + ".zip");
        startActivityForResult(intent, REQUEST_BACKUP_EXPORT);
    }

    private void launchBackupImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        startActivityForResult(intent, REQUEST_BACKUP_IMPORT);
    }

    private void showAutoBackupDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        final CheckBox enableBox = new CheckBox(this);
        enableBox.setText(R.string.str_enable_auto_backup);
        enableBox.setChecked(mSettings.isAutoBackupEnabled());
        layout.addView(enableBox);

        final CheckBox errorOnlyBox = new CheckBox(this);
        errorOnlyBox.setText(R.string.str_auto_backup_notify_error_only);
        errorOnlyBox.setChecked(mSettings.getAutoBackupNotifyMode()
                == Settings.AUTO_BACKUP_NOTIFY_ERROR_ONLY);
        layout.addView(errorOnlyBox);

        TextView hint = new TextView(this);
        hint.setText(R.string.str_auto_backup_hint);
        hint.setTextSize(12);
        hint.setTextColor(0xFF727272);
        hint.setPadding(0, 0, 0, pad / 2);
        layout.addView(hint);

        // 保留份数
        LinearLayout keepRow = new LinearLayout(this);
        keepRow.setOrientation(LinearLayout.HORIZONTAL);
        keepRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView keepLabel = new TextView(this);
        keepLabel.setText(R.string.str_auto_backup_keep);
        keepLabel.setTextSize(15);
        keepLabel.setTextColor(0xFF000000);
        keepRow.addView(keepLabel, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final EditText keepInput = new EditText(this);
        keepInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        keepInput.setText(String.valueOf(mSettings.getAutoBackupKeepCount()));
        keepRow.addView(keepInput, new LinearLayout.LayoutParams(
                (int) (70 * getResources().getDisplayMetrics().density),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        layout.addView(keepRow);

        // 备份间隔：数值 + 单位（分钟/小时/天），0 表示每次启动都备份
        LinearLayout intervalRow = new LinearLayout(this);
        intervalRow.setOrientation(LinearLayout.HORIZONTAL);
        intervalRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView intervalLabel = new TextView(this);
        intervalLabel.setText(R.string.str_auto_backup_interval);
        intervalLabel.setTextSize(15);
        intervalLabel.setTextColor(0xFF000000);
        intervalRow.addView(intervalLabel, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final EditText intervalInput = new EditText(this);
        intervalInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        intervalInput.setText(String.valueOf(mSettings.getAutoBackupIntervalValue()));
        intervalRow.addView(intervalInput, new LinearLayout.LayoutParams(
                (int) (70 * getResources().getDisplayMetrics().density),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        final Spinner intervalUnit = new Spinner(this);
        ArrayAdapter<CharSequence> unitAdapter = ArrayAdapter.createFromResource(this,
                R.array.auto_backup_interval_units, android.R.layout.simple_spinner_item);
        unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        intervalUnit.setAdapter(unitAdapter);
        intervalUnit.setSelection(mSettings.getAutoBackupIntervalUnit());
        intervalRow.addView(intervalUnit, new LinearLayout.LayoutParams(
                (int) (110 * getResources().getDisplayMetrics().density),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        layout.addView(intervalRow);

        Button chooseBtn = new Button(this);
        chooseBtn.setText(R.string.str_choose_backup_dir);
        chooseBtn.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            startActivityForResult(intent, REQUEST_BACKUP_TREE);
        });
        layout.addView(chooseBtn);

        new AlertDialog.Builder(this)
                .setTitle(R.string.str_auto_backup_setting)
                .setView(layout)
                .setPositiveButton(R.string.str_confirm, (dialog, which) -> {
                    mSettings.setAutoBackupEnabled(enableBox.isChecked());
                    mSettings.setAutoBackupNotifyMode(errorOnlyBox.isChecked()
                            ? Settings.AUTO_BACKUP_NOTIFY_ERROR_ONLY
                            : Settings.AUTO_BACKUP_NOTIFY_ALL);
                    int keep = 5;
                    try {
                        keep = Integer.parseInt(keepInput.getText().toString().trim());
                    } catch (Exception ignored) {
                    }
                    mSettings.setAutoBackupKeepCount(keep);
                    int interval = 0;
                    try {
                        interval = Integer.parseInt(intervalInput.getText().toString().trim());
                    } catch (Exception ignored) {
                    }
                    mSettings.setAutoBackupIntervalValue(interval);
                    mSettings.setAutoBackupIntervalUnit(intervalUnit.getSelectedItemPosition());
                    updateAutoStatus();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (requestCode == REQUEST_BACKUP_EXPORT && resultCode == Activity.RESULT_OK
                && intent != null && intent.getData() != null) {
            Uri uri = intent.getData();
            BackupHelper.export(this, uri, new BackupHelper.Callback() {
                @Override
                public void onSuccess(String message) {
                    Toast.makeText(BackupRestoreActivity.this, message, Toast.LENGTH_LONG).show();
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(BackupRestoreActivity.this, message, Toast.LENGTH_LONG).show();
                }
            });
        } else if (requestCode == REQUEST_BACKUP_IMPORT && resultCode == Activity.RESULT_OK
                && intent != null && intent.getData() != null) {
            final Uri uri = intent.getData();
            new AlertDialog.Builder(this)
                    .setMessage(R.string.str_restore_confirm)
                    .setPositiveButton(R.string.str_confirm, (dialog, which) ->
                            BackupHelper.importRestore(this, uri,
                                    new BackupHelper.Callback() {
                                        @Override
                                        public void onSuccess(String message) {
                                            Toast.makeText(BackupRestoreActivity.this, message, Toast.LENGTH_LONG).show();
                                        }

                                        @Override
                                        public void onError(String message) {
                                            Toast.makeText(BackupRestoreActivity.this, message, Toast.LENGTH_LONG).show();
                                        }
                                    }))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else if (requestCode == REQUEST_BACKUP_TREE && resultCode == Activity.RESULT_OK
                && intent != null && intent.getData() != null) {
            Uri treeUri = intent.getData();
            try {
                getContentResolver().takePersistableUriPermission(treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            mSettings.setAutoBackupTreeUri(treeUri.toString());
            Toast.makeText(this, R.string.str_backup_dir_selected, Toast.LENGTH_SHORT).show();
            updateAutoStatus();
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
