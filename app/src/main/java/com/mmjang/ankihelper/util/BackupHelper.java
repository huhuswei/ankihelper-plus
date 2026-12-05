package com.mmjang.ankihelper.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.documentfile.provider.DocumentFile;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.database.ExternalDatabase;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 备份/恢复：把 SharedPreferences 配置 + SQLite 数据库打包成一个 zip，
 * 通过 SAF 保存到用户选择的位置；恢复时读回并覆盖。
 */
public class BackupHelper {

    private static final String PREFS_NAME = "settings";
    private static final String DB_ENTRY = "ankihelper.db";
    private static final String SETTINGS_ENTRY = "settings.json";

    public interface Callback {
        void onSuccess(String message);

        void onError(String message);
    }

    /** 导出备份到 destUri（SAF 选择的 zip 位置）。 */
    public static void export(Context context, Uri destUri, Callback cb) {
        try {
            File tempDir = new File(context.getCacheDir(), "backup_tmp");
            if (tempDir.exists()) {
                deleteRecursively(tempDir);
            }
            tempDir.mkdirs();

            // 1. 备份数据库：先 checkpoint WAL 到主库，再复制主库（及 wal/shm 若存在）
            File dbBackup = new File(tempDir, DB_ENTRY);
            SQLiteDatabase db = ExternalDatabase.getInstance().getDatabase();
            if (db != null && db.isOpen()) {
                try (android.database.Cursor c = db.rawQuery("PRAGMA wal_checkpoint(FULL)", null)) {
                    c.moveToFirst();
                } catch (Exception ignored) {
                }
                File dbFile = new File(db.getPath());
                if (dbFile.exists()) {
                    copyStream(new FileInputStream(dbFile), dbBackup);
                }
                File wal = new File(db.getPath() + "-wal");
                if (wal.exists()) {
                    copyStream(new FileInputStream(wal), new File(tempDir, DB_ENTRY + "-wal"));
                }
                File shm = new File(db.getPath() + "-shm");
                if (shm.exists()) {
                    copyStream(new FileInputStream(shm), new File(tempDir, DB_ENTRY + "-shm"));
                }
            }

            // 2. 导出配置
            String settingsJson = exportSettings(context);

            // 3. 打包 zip
            try (ZipOutputStream zos = new ZipOutputStream(
                    context.getContentResolver().openOutputStream(destUri))) {
                if (dbBackup.exists()) {
                    writeFileEntry(zos, DB_ENTRY, dbBackup);
                }
                File walBackup = new File(tempDir, DB_ENTRY + "-wal");
                if (walBackup.exists()) {
                    writeFileEntry(zos, DB_ENTRY + "-wal", walBackup);
                }
                File shmBackup = new File(tempDir, DB_ENTRY + "-shm");
                if (shmBackup.exists()) {
                    writeFileEntry(zos, DB_ENTRY + "-shm", shmBackup);
                }
                writeStringEntry(zos, SETTINGS_ENTRY, settingsJson);
            }
            deleteRecursively(tempDir);
            cb.onSuccess(context.getString(
                    com.mmjang.ankihelper.R.string.str_backup_success));
        } catch (Exception e) {
            Trace.e("Backup", "export failed", e);
            cb.onError(context.getString(com.mmjang.ankihelper.R.string.str_backup_failed));
        }
    }

    /** 从 srcUri（SAF 选择的 zip）导入恢复。 */
    public static void importRestore(Context context, Uri srcUri, Callback cb) {
        try {
            File tempDir = new File(context.getCacheDir(), "backup_tmp");
            if (tempDir.exists()) {
                deleteRecursively(tempDir);
            }
            tempDir.mkdirs();

            // 解压 zip
            try (ZipInputStream zis = new ZipInputStream(
                    context.getContentResolver().openInputStream(srcUri))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (DB_ENTRY.equals(entry.getName())
                            || (DB_ENTRY + "-wal").equals(entry.getName())
                            || (DB_ENTRY + "-shm").equals(entry.getName())) {
                        copyStream(zis, new File(tempDir, entry.getName()));
                    } else if (SETTINGS_ENTRY.equals(entry.getName())) {
                        copyStream(zis, new File(tempDir, SETTINGS_ENTRY));
                    }
                    zis.closeEntry();
                }
            }

            // 关闭数据库，覆盖还原（先删旧的 db/wal/shm）
            ExternalDatabase.closeForRestore();
            String dbPath = context.getApplicationInfo().dataDir + "/databases/";
            File dbFile = new File(dbPath, DB_ENTRY);
            if (dbFile.getParentFile() != null) {
                dbFile.getParentFile().mkdirs();
            }
            deleteFileIfExists(dbFile);
            deleteFileIfExists(new File(dbPath, DB_ENTRY + "-wal"));
            deleteFileIfExists(new File(dbPath, DB_ENTRY + "-shm"));
            File dbBackup = new File(tempDir, DB_ENTRY);
            if (dbBackup.exists()) {
                copyStream(new FileInputStream(dbBackup), dbFile);
            }
            File walBackup = new File(tempDir, DB_ENTRY + "-wal");
            if (walBackup.exists()) {
                copyStream(new FileInputStream(walBackup), new File(dbPath, DB_ENTRY + "-wal"));
            }
            File shmBackup = new File(tempDir, DB_ENTRY + "-shm");
            if (shmBackup.exists()) {
                copyStream(new FileInputStream(shmBackup), new File(dbPath, DB_ENTRY + "-shm"));
            }

            // 还原配置
            File settingsFile = new File(tempDir, SETTINGS_ENTRY);
            if (settingsFile.exists()) {
                importSettings(context, settingsFile);
            }

            deleteRecursively(tempDir);
            cb.onSuccess(context.getString(
                    com.mmjang.ankihelper.R.string.str_restore_success));
        } catch (Exception e) {
            Trace.e("Backup", "import failed", e);
            cb.onError(context.getString(com.mmjang.ankihelper.R.string.str_restore_failed));
        }
    }

    // ==================== 配置导出/导入 ====================

    private static String exportSettings(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        Map<String, Map<String, Object>> export = new HashMap<>();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            Object v = e.getValue();
            Map<String, Object> item = new HashMap<>();
            if (v instanceof String) {
                item.put("t", "s");
                item.put("v", v);
            } else if (v instanceof Boolean) {
                item.put("t", "b");
                item.put("v", v);
            } else if (v instanceof Integer) {
                item.put("t", "i");
                item.put("v", v);
            } else if (v instanceof Long) {
                item.put("t", "l");
                item.put("v", v);
            } else if (v instanceof Float) {
                item.put("t", "f");
                item.put("v", v);
            } else if (v instanceof Set) {
                item.put("t", "ss");
                item.put("v", new ArrayList<>((Set<?>) v));
            } else {
                continue;
            }
            export.put(e.getKey(), item);
        }
        return new Gson().toJson(export);
    }

    private static void importSettings(Context context, File settingsFile) throws Exception {
        String json = readFile(settingsFile);
        Type type = new TypeToken<Map<String, Map<String, Object>>>() {}.getType();
        Map<String, Map<String, Object>> map = new Gson().fromJson(json, type);
        if (map == null) {
            return;
        }
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = sp.edit().clear();
        for (Map.Entry<String, Map<String, Object>> e : map.entrySet()) {
            Map<String, Object> item = e.getValue();
            if (item == null) {
                continue;
            }
            Object t = item.get("t");
            Object v = item.get("v");
            String key = e.getKey();
            if ("s".equals(t) && v instanceof String) {
                ed.putString(key, (String) v);
            } else if ("b".equals(t) && v instanceof Boolean) {
                ed.putBoolean(key, (Boolean) v);
            } else if ("i".equals(t) && v instanceof Number) {
                ed.putInt(key, ((Number) v).intValue());
            } else if ("l".equals(t) && v instanceof Number) {
                ed.putLong(key, ((Number) v).longValue());
            } else if ("f".equals(t) && v instanceof Number) {
                ed.putFloat(key, ((Number) v).floatValue());
            } else if ("ss".equals(t) && v instanceof List) {
                Set<String> set = new HashSet<>();
                for (Object s : (List<?>) v) {
                    set.add(String.valueOf(s));
                }
                ed.putStringSet(key, set);
            }
        }
        ed.apply();
    }

    // ==================== 工具 ====================

    private static void writeFileEntry(ZipOutputStream zos, String name, File file)
            throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        try (FileInputStream fis = new FileInputStream(file)) {
            copyStream(fis, zos);
        }
        zos.closeEntry();
    }

    private static void writeStringEntry(ZipOutputStream zos, String name, String content)
            throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        byte[] bytes = content.getBytes("UTF-8");
        zos.write(bytes);
        zos.closeEntry();
    }

    private static void copyStream(InputStream in, OutputStream out) throws Exception {
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }
    }

    private static void copyStream(InputStream in, File out) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(out)) {
            copyStream(in, fos);
        }
    }

    private static String readFile(File file) throws Exception {
        byte[] all = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0;
            int n;
            while (offset < all.length && (n = fis.read(all, offset, all.length - offset)) != -1) {
                offset += n;
            }
        }
        return new String(all, 0, all.length, "UTF-8");
    }

    // ==================== 自动备份 ====================

    /** 后台线程触发自动备份（在启用且已选目录时执行）。 */
    public static void autoBackupAsync(Context context) {
        new Thread(() -> {
            try {
                autoBackup(context);
            } catch (Exception ignored) {
            }
        }).start();
    }

    /** 自动备份到用户选择的目录（SAF 持久化权限目录）。 */
    public static void autoBackup(Context context) {
        Settings settings = Settings.getInstance(context);
        if (!settings.isAutoBackupEnabled()) {
            return;
        }
        String treeStr = settings.getAutoBackupTreeUri();
        if (TextUtils.isEmpty(treeStr)) {
            return;
        }
        Uri treeUri;
        try {
            treeUri = Uri.parse(treeStr);
        } catch (Exception e) {
            return;
        }
        DocumentFile dir = DocumentFile.fromTreeUri(context, treeUri);
        if (dir == null || !dir.canWrite()) {
            return;
        }
        // 间隔时间：距离上次备份不足设定间隔时跳过，避免频繁备份
        long lastTime = settings.getAutoBackupLastTime();
        long intervalMillis = settings.getAutoBackupIntervalMillis();
        if (lastTime > 0 && intervalMillis > 0
                && System.currentTimeMillis() - lastTime < intervalMillis) {
            return;
        }
        String name = "ankihelper_backup_" + new java.text.SimpleDateFormat(
                "yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(new java.util.Date()) + ".zip";
        DocumentFile file = dir.createFile("application/zip", name);
        if (file == null) {
            return;
        }
        Handler handler = new Handler(Looper.getMainLooper());
        export(context, file.getUri(), new Callback() {
            @Override
            public void onSuccess(String message) {
                cleanupOldBackups(context, dir);
                // 记录本次成功时间，作为下次间隔判断的依据
                settings.setAutoBackupLastTime(System.currentTimeMillis());
                // 仅失败提示模式下，成功时不再弹出提示
                if (settings.getAutoBackupNotifyMode() == Settings.AUTO_BACKUP_NOTIFY_ALL) {
                    handler.post(() -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show());
                }
            }

            @Override
            public void onError(String message) {
                handler.post(() -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show());
            }
        });
    }

    /** 只保留用户设置的最近 N 份自动备份文件。 */
    private static void cleanupOldBackups(Context context, DocumentFile dir) {
        int keep = Settings.getInstance(context).getAutoBackupKeepCount();
        List<DocumentFile> backups = new ArrayList<>();
        for (DocumentFile f : dir.listFiles()) {
            String n = f.getName();
            if (f.isFile() && n != null && n.startsWith("ankihelper_backup_") && n.endsWith(".zip")) {
                backups.add(f);
            }
        }
        if (backups.size() > keep) {
            backups.sort((a, b) -> {
                String na = a.getName() != null ? a.getName() : "";
                String nb = b.getName() != null ? b.getName() : "";
                return na.compareTo(nb);
            });
            for (int i = 0; i < backups.size() - keep; i++) {
                backups.get(i).delete();
            }
        }
    }

    private static void deleteFileIfExists(File file) {
        if (file != null && file.exists()) {
            file.delete();
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        file.delete();
    }
}
