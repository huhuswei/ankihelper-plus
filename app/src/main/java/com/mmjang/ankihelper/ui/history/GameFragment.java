package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SectionIndexer;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.documentfile.provider.DocumentFile;
import androidx.fragment.app.Fragment;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.qizhuo.fcnes.NesEmulatorActivity;
import com.qizhuo.framework.base.EmulatorActivity;
import com.qizhuo.framework.gamedata.dao.entity.GameEntity;
import com.qizhuo.framework.utils.EmuUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 查询历史 · 游戏分页：加载目录导入 FC(.nes) 游戏，按名称 A-Z 字母索引平铺展示，
 * 点击进入模拟器游玩。血量监视配置统一存到模拟器「金手指」存储，两处双向同步。
 */
public class GameFragment extends Fragment {

    private static final String PREF_GAME_LIST = "game_list";

    private android.widget.ListView mList;
    private TextView mEmptyView;
    private android.widget.EditText mSearchInput;
    private GameAdapter mAdapter;
    private List<GameInfo> mGames = new ArrayList<>();

    private final ActivityResultLauncher<Uri> mDirLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
                if (uri != null) {
                    importFromTree(uri);
                }
            });

    static class GameInfo {
        String name;       // 文件名（去扩展名）
        String title;      // 从 ROM 读取的内部标题（可空）
        String path;
        String checksum;
        String folder;     // 相对子文件夹（根目录为 ""）
        int format;        // RomTypeUtil.TYPE_*，0=未知（启动时再探测）

        GameInfo(String name, String title, String path, String checksum, String folder, int format) {
            this.name = name;
            this.title = title;
            this.path = path;
            this.checksum = checksum;
            this.folder = folder;
            this.format = format;
        }
    }

    private static class RomEntry {
        final Uri uri;
        final String fileName;
        final String relativePath;

        RomEntry(Uri uri, String fileName, String relativePath) {
            this.uri = uri;
            this.fileName = fileName;
            this.relativePath = relativePath;
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        reload();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_game, container, false);
        mList = root.findViewById(R.id.list_game);
        mEmptyView = root.findViewById(R.id.tv_game_empty);
        TextView importBtn = root.findViewById(R.id.game_import_btn);
        importBtn.setOnClickListener(v -> mDirLauncher.launch(null));
        TextView poolBtn = root.findViewById(R.id.game_pool_btn);
        poolBtn.setOnClickListener(v -> showPoolManagerDialog());
        androidx.appcompat.widget.SwitchCompat rollbackSwitch =
                root.findViewById(R.id.game_rollback_switch);
        rollbackSwitch.setChecked(Settings.getInstance(requireContext()).isGameRollbackEnabled());
        rollbackSwitch.setOnCheckedChangeListener((b, checked) ->
                Settings.getInstance(requireContext()).setGameRollbackEnabled(checked));
        androidx.appcompat.widget.SwitchCompat monitorSwitch =
                root.findViewById(R.id.game_monitor_switch);
        monitorSwitch.setChecked(Settings.getInstance(requireContext()).isShowMonitorValuesEnabled());
        monitorSwitch.setOnCheckedChangeListener((b, checked) ->
                Settings.getInstance(requireContext()).setShowMonitorValuesEnabled(checked));
        mSearchInput = root.findViewById(R.id.game_search_input);
        mSearchInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                mAdapter.setQuery(s.toString());
            }
        });
        mAdapter = new GameAdapter(requireContext());
        mAdapter.setOnItemClickListener(this::launchGame);
        mAdapter.setOnItemLongClickListener(this::showGameMenu);
        mList.setAdapter(mAdapter);
        mList.setOnItemClickListener((parent, view, position, id) -> {
            GameInfo gi = mAdapter.getItem(position);
            if (gi != null && mAdapter.mClickListener != null) {
                mAdapter.mClickListener.onItemClick(gi);
            }
        });
        mList.setOnItemLongClickListener((parent, view, position, id) -> {
            GameInfo gi = mAdapter.getItem(position);
            if (gi != null && mAdapter.mLongClickListener != null) {
                mAdapter.mLongClickListener.onItemLongClick(gi);
            }
            return true;
        });
        reload();
        return root;
    }

    public void reload() {
        if (mList == null) {
            return;
        }
        mGames = loadGames();
        mAdapter.setData(mGames);
        mEmptyView.setVisibility(mGames.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // ==================== 游戏存储 ====================

    private List<GameInfo> loadGames() {
        return loadGames(requireContext());
    }

    private List<GameInfo> loadGames(Context ctx) {
        String json = Settings.getInstance(ctx).get(PREF_GAME_LIST, "");
        if (TextUtils.isEmpty(json)) {
            return new ArrayList<>();
        }
        try {
            Type type = new TypeToken<List<GameInfo>>() {
            }.getType();
            List<GameInfo> list = new Gson().fromJson(json, type);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private void saveGames() {
        Settings.getInstance(requireContext()).put(PREF_GAME_LIST, new Gson().toJson(mGames));
    }

    /** 清空游戏列表（不删除游戏文件，不清理金手指血量配置）。 */
    public static void clearAllGames(Context ctx) {
        if (ctx == null) {
            return;
        }
        Settings.getInstance(ctx).put(PREF_GAME_LIST, "");
    }

    // ==================== 目录导入 ====================

    private File getGamesDir(Context ctx) {
        File dir = new File(ctx.getExternalFilesDir(null), "games");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private void importFromTree(Uri treeUri) {
        if (!isAdded()) {
            return;
        }
        final Context appCtx = requireContext().getApplicationContext();
        final android.app.ProgressDialog progress = new android.app.ProgressDialog(requireContext());
        progress.setMessage(getString(R.string.game_importing));
        progress.setCancelable(false);
        progress.show();
        final Uri uri = treeUri;
        new Thread(() -> {
            List<GameInfo> local = loadGames(appCtx);
            List<GameInfo> toAdd = new ArrayList<>();
            int added = 0;
            int updated = 0;
            try {
                DocumentFile root = DocumentFile.fromTreeUri(appCtx, uri);
                if (root != null) {
                    List<RomEntry> roms = new ArrayList<>();
                    scanDir(appCtx, root, "", roms);
                    File gamesDir = getGamesDir(appCtx);
                    for (RomEntry e : roms) {
                        try {
                            File dest = importRom(appCtx, e, gamesDir);
                            if (dest == null) {
                                continue;
                            }
                            int type = RomTypeUtil.detect(dest);
                            if (type == RomTypeUtil.TYPE_UNKNOWN && isBinName(dest.getName())) {
                                type = RomTypeUtil.TYPE_NES;
                            }
                            String checksum = EmuUtils.getMD5Checksum(dest);
                            String title = RomTitleUtil.extractTitle(dest, type);
                            String cleanName = EmuUtils.removeExt(dest.getName());
                            GameInfo existing = null;
                            for (GameInfo g : local) {
                                if (g.checksum != null && g.checksum.equals(checksum)) {
                                    existing = g;
                                    break;
                                }
                            }
                            if (existing != null) {
                                existing.name = cleanName;
                                existing.title = title;
                                existing.folder = e.relativePath;
                                existing.path = dest.getAbsolutePath();
                                existing.format = type;
                                updated++;
                            } else {
                                toAdd.add(new GameInfo(cleanName, title, dest.getAbsolutePath(),
                                        checksum, e.relativePath, type));
                                added++;
                            }
                            if (type == RomTypeUtil.TYPE_NES) {
                                GameHpConfig.applyBuiltinIfKnown(appCtx, dest.getAbsolutePath(), checksum);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            if (!isAdded()) {
                return;
            }
            final int fAdded = added;
            final int fUpdated = updated;
            final List<GameInfo> fToAdd = toAdd;
            requireActivity().runOnUiThread(() -> {
                if (progress.isShowing()) {
                    progress.dismiss();
                }
                mGames.addAll(fToAdd);
                saveGames();
                reload();
                Toast.makeText(requireContext(),
                        getString(R.string.game_import_done_count, fAdded, fUpdated), Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    /** 复制 ROM；按内容识别，若是 ZIP 则解压出内部可识别 ROM 作为游戏文件。 */
    private File importRom(Context ctx, RomEntry e, File gamesDir) throws Exception {
        File destDir = new File(gamesDir, e.relativePath);
        destDir.mkdirs();
        File dest = new File(destDir, e.fileName);
        copyUriToFile(ctx, e.uri, dest);
        int type = RomTypeUtil.detect(dest);
        if (type == RomTypeUtil.TYPE_ZIP) {
            File extracted = extractRomFromZip(dest);
            if (extracted != null) {
                dest.delete();   // 清理 zip
                return extracted;
            }
            dest.delete();
            return null;
        }
        return dest;
    }

    /** 从 zip 里解压出第一个可识别（NES/GB）的 ROM 到同目录。 */
    private File extractRomFromZip(File zip) {
        String base = zip.getName();
        int dot = base.lastIndexOf('.');
        if (dot >= 0) {
            base = base.substring(0, dot);
        }
        File parent = zip.getParentFile();
        try (java.util.zip.ZipInputStream zis =
                     new java.util.zip.ZipInputStream(new java.io.FileInputStream(zip))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = new File(entry.getName()).getName();
                File tmp = new File(parent, base + "_" + name);
                try (OutputStream os = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = zis.read(buf)) > 0) {
                        os.write(buf, 0, len);
                    }
                }
                int t = RomTypeUtil.detect(tmp);
                if (t == RomTypeUtil.TYPE_NES || t == RomTypeUtil.TYPE_GB) {
                    return tmp;
                }
                tmp.delete();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private boolean isBinName(String name) {
        return name != null && name.toLowerCase(Locale.getDefault()).endsWith(".bin");
    }

    /** 按内容识别文件；.bin 无标准头，按扩展名兜底（尝试 NES）。 */
    private void scanDir(Context ctx, DocumentFile dir, String relativePath, List<RomEntry> out) {
        DocumentFile[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (DocumentFile f : children) {
            if (f.isDirectory()) {
                String sub = relativePath.isEmpty()
                        ? f.getName() : relativePath + "/" + f.getName();
                scanDir(ctx, f, sub, out);
            } else if (f.isFile()) {
                int type = detectDocumentType(ctx, f.getUri());
                if (type != RomTypeUtil.TYPE_UNKNOWN || isBinName(f.getName())) {
                    out.add(new RomEntry(f.getUri(), f.getName(), relativePath));
                }
            }
        }
    }

    private int detectDocumentType(Context ctx, Uri uri) {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return RomTypeUtil.TYPE_UNKNOWN;
            }
            byte[] head = new byte[0x150];
            int len = in.read(head);
            return RomTypeUtil.detectHead(head, len);
        } catch (Exception e) {
            return RomTypeUtil.TYPE_UNKNOWN;
        }
    }

    private void copyUriToFile(Context ctx, Uri uri, File dest) throws Exception {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
        }
    }

    private GameInfo findGameByChecksum(String checksum) {
        for (GameInfo g : mGames) {
            if (g.checksum != null && g.checksum.equals(checksum)) {
                return g;
            }
        }
        return null;
    }

    // ==================== 启动模拟器 ====================

    private void launchGame(GameInfo gi) {
        int type = gi.format;
        if (type == 0 && gi.path != null) {
            type = RomTypeUtil.detect(new File(gi.path));
        }
        if (type == RomTypeUtil.TYPE_GB) {
            // GBC 模拟器尚未集成
            Toast.makeText(requireContext(), R.string.game_not_supported_gb, Toast.LENGTH_SHORT).show();
            return;
        }
        if (type == RomTypeUtil.TYPE_UNKNOWN) {
            // .bin 无标准头，先按 NES 尝试
            if (gi.path != null && isBinName(gi.path)) {
                type = RomTypeUtil.TYPE_NES;
            } else {
                Toast.makeText(requireContext(), R.string.game_unknown_format, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        GameEntity ge = new GameEntity(gi.name, gi.path, gi.checksum);
        Intent i = new Intent(requireContext(), NesEmulatorActivity.class);
        i.putExtra(EmulatorActivity.EXTRA_GAME, ge);
        String hp = GameHpConfig.getForGame(requireContext(), gi.checksum, gi.path);
        if (hp != null) {
            i.putExtra(EmulatorActivity.EXTRA_HP_CONFIG, hp);
        }
        i.putExtra(EmulatorActivity.EXTRA_ALLOW_ROLLBACK,
                Settings.getInstance(requireContext()).isGameRollbackEnabled());
        i.putExtra(EmulatorActivity.EXTRA_SHOW_MONITOR_VALUES,
                Settings.getInstance(requireContext()).isShowMonitorValuesEnabled());
        startActivity(i);
    }

    // ==================== 长按菜单 ====================

    private void showGameMenu(GameInfo gi) {
        String[] items = {
                getString(R.string.game_rename),
                getString(R.string.game_hp_config_title),
                getString(R.string.game_delete)
        };
        new AlertDialog.Builder(requireContext())
                .setTitle(gi.name)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        showRenameDialog(gi);
                    } else if (which == 1) {
                        showHpConfigDialog(gi);
                    } else if (which == 2) {
                        confirmDelete(gi);
                    }
                })
                .show();
    }

    private void showRenameDialog(GameInfo gi) {
        final EditText input = new EditText(requireContext());
        input.setText(gi.name);
        input.setSelection(gi.name == null ? 0 : gi.name.length());
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.game_rename)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) {
                        gi.name = name;
                        saveGames();
                        mAdapter.setData(mGames);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private void showHpConfigDialog(GameInfo gi) {
        Context ctx = requireContext();
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(20), dp(12), dp(20), 0);

        final EditText input = new EditText(ctx);
        input.setHint(R.string.game_hp_config_hint);
        String cur = GameHpConfig.getForGame(ctx, gi.checksum, gi.path);
        if (cur != null) {
            input.setText(cur);
        }
        container.addView(input);

        TextView btnPool = new TextView(ctx);
        btnPool.setText(R.string.game_hp_pick_from_pool);
        btnPool.setTextSize(14);
        btnPool.setTextColor(0xFF3B9465);
        btnPool.setPadding(0, dp(12), 0, 0);
        btnPool.setOnClickListener(v -> showPoolPickDialog(input));
        container.addView(btnPool);

        new AlertDialog.Builder(ctx)
                .setTitle(R.string.game_hp_config_title)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    GameHpConfig.saveForGame(ctx, gi.checksum, gi.path,
                            input.getText().toString().trim());
                    Toast.makeText(ctx, R.string.game_hp_config_saved, Toast.LENGTH_SHORT).show();
                    mAdapter.notifyDataSetChanged();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showPoolPickDialog(final EditText target) {
        List<CheatPool.PoolEntry> pool = CheatPool.getPool(requireContext());
        String[] names = new String[pool.size()];
        final String[] configs = new String[pool.size()];
        for (int i = 0; i < pool.size(); i++) {
            names[i] = pool.get(i).name + "  (" + pool.get(i).config + ")";
            configs[i] = pool.get(i).config;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.game_hp_pick_from_pool)
                .setItems(names, (dialog, which) -> target.setText(configs[which]))
                .show();
    }

    // ==================== 金手指池管理 ====================

    private void showPoolManagerDialog() {
        List<CheatPool.PoolEntry> pool = CheatPool.getPool(requireContext());
        final String[] names = new String[pool.size()];
        for (int i = 0; i < pool.size(); i++) {
            names[i] = pool.get(i).name + "  (" + pool.get(i).config + ")";
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.game_pool)
                .setItems(names, (dialog, which) -> editPoolEntry(which))
                .setPositiveButton(R.string.game_pool_add, (dialog, which) -> editPoolEntry(-1))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void editPoolEntry(final int index) {
        final List<CheatPool.PoolEntry> pool =
                new ArrayList<>(CheatPool.getPool(requireContext()));
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(20), dp(12), dp(20), 0);
        final EditText etName = new EditText(requireContext());
        etName.setHint(R.string.game_pool_name_hint);
        final EditText etConfig = new EditText(requireContext());
        etConfig.setHint(R.string.game_pool_config_hint);
        container.addView(etName);
        container.addView(etConfig);
        if (index >= 0 && index < pool.size()) {
            etName.setText(pool.get(index).name);
            etConfig.setText(pool.get(index).config);
        }
        AlertDialog dlg = new AlertDialog.Builder(requireContext())
                .setTitle(index >= 0 ? R.string.game_pool_edit : R.string.game_pool_add)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String config = etConfig.getText().toString().trim();
                    if (name.isEmpty() || config.isEmpty()) {
                        return;
                    }
                    if (index >= 0 && index < pool.size()) {
                        pool.get(index).name = name;
                        pool.get(index).config = config;
                    } else {
                        pool.add(new CheatPool.PoolEntry(name, config));
                    }
                    CheatPool.savePool(requireContext(), pool);
                })
                .setNeutralButton(R.string.game_delete, (dialog, which) -> {
                    if (index >= 0 && index < pool.size()) {
                        pool.remove(index);
                        CheatPool.savePool(requireContext(), pool);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        // 添加/编辑对话框关闭后返回金手指池列表
        dlg.setOnDismissListener(d -> {
            if (isAdded()) {
                showPoolManagerDialog();
            }
        });
        dlg.show();
    }

    private void confirmDelete(GameInfo gi) {
        new AlertDialog.Builder(requireContext())
                .setMessage(R.string.game_delete_confirm)
                .setPositiveButton(R.string.str_delete, (dialog, which) -> {
                    mGames.remove(gi);
                    saveGames();
                    mAdapter.setData(mGames);
                    mEmptyView.setVisibility(mGames.isEmpty() ? View.VISIBLE : View.GONE);
                    // 一并清理该游戏的血量配置
                    if (gi.checksum != null && !gi.checksum.isEmpty()) {
                        GameHpConfig.removeForGame(requireContext(), gi.checksum);
                    }
                    try {
                        new File(gi.path).delete();
                    } catch (Exception ignored) {
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ==================== Adapter（A-Z 字母索引） ====================

    interface OnItemClickListener {
        void onItemClick(GameInfo gi);
    }

    interface OnItemLongClickListener {
        void onItemLongClick(GameInfo gi);
    }

    private class GameAdapter extends BaseAdapter implements SectionIndexer {
        private List<GameInfo> mData = new ArrayList<>();
        private List<GameInfo> mFiltered = new ArrayList<>();
        private final HashMap<Character, Integer> mAlphaIndexer = new HashMap<>();
        private Character[] mSections = new Character[0];
        private String mQuery = "";
        private OnItemClickListener mClickListener;
        private OnItemLongClickListener mLongClickListener;
        private final LayoutInflater mInflater;

        GameAdapter(Context ctx) {
            mInflater = LayoutInflater.from(ctx);
        }

        void setOnItemClickListener(OnItemClickListener l) {
            mClickListener = l;
        }

        void setOnItemLongClickListener(OnItemLongClickListener l) {
            mLongClickListener = l;
        }

        void setData(List<GameInfo> games) {
            mData = new ArrayList<>(games);
            filter();
        }

        void setQuery(String q) {
            mQuery = q == null ? "" : q.trim().toLowerCase(Locale.getDefault());
            filter();
        }

        private void filter() {
            mFiltered.clear();
            for (GameInfo g : mData) {
                if (g.name != null && (mQuery.isEmpty()
                        || g.name.toLowerCase(Locale.getDefault()).contains(mQuery))) {
                    mFiltered.add(g);
                }
            }
            mFiltered.sort((a, b) -> a.name.toLowerCase(Locale.getDefault())
                    .compareTo(b.name.toLowerCase(Locale.getDefault())));
            mAlphaIndexer.clear();
            for (int i = 0; i < mFiltered.size(); i++) {
                String name = mFiltered.get(i).name;
                char c = name.length() > 0 ? Character.toUpperCase(name.charAt(0)) : '#';
                if (!mAlphaIndexer.containsKey(c)) {
                    mAlphaIndexer.put(c, i);
                }
            }
            Set<Character> keys = mAlphaIndexer.keySet();
            mSections = keys.toArray(new Character[0]);
            Arrays.sort(mSections, Character::compareTo);
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return mFiltered.size();
        }

        @Override
        public GameInfo getItem(int position) {
            return position >= 0 && position < mFiltered.size() ? mFiltered.get(position) : null;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = mInflater.inflate(R.layout.item_game, parent, false);
            }
            GameInfo gi = mFiltered.get(position);
            TextView tvName = convertView.findViewById(R.id.tv_game_name);
            TextView tvSub = convertView.findViewById(R.id.tv_game_sub);
            TextView tvHp = convertView.findViewById(R.id.tv_game_hp);
            tvName.setText(gi.name);
            String sub = (gi.folder == null || gi.folder.isEmpty()) ? "" : gi.folder;
            if (sub.isEmpty()) {
                tvSub.setVisibility(View.GONE);
            } else {
                tvSub.setVisibility(View.VISIBLE);
                tvSub.setText(sub);
            }
            String hp = GameHpConfig.getForGame(parent.getContext(), gi.checksum, gi.path);
            if (hp != null) {
                tvHp.setVisibility(View.VISIBLE);
                tvHp.setText(hp);   // 直接显示配置（如 0x32:2），不再标"HP"
            } else {
                tvHp.setVisibility(View.GONE);
            }
            return convertView;
        }

        // ===== SectionIndexer（字母索引条） =====

        @Override
        public Object[] getSections() {
            return mSections;
        }

        @Override
        public int getPositionForSection(int sectionIndex) {
            if (mSections == null || sectionIndex < 0 || sectionIndex >= mSections.length) {
                return 0;
            }
            Integer pos = mAlphaIndexer.get(mSections[sectionIndex]);
            return pos == null ? 0 : pos;
        }

        @Override
        public int getSectionForPosition(int position) {
            if (position < 0 || position >= mFiltered.size() || mSections == null) {
                return 0;
            }
            String name = mFiltered.get(position).name;
            char c = name.length() > 0 ? Character.toUpperCase(name.charAt(0)) : '#';
            for (int i = 0; i < mSections.length; i++) {
                if (mSections[i] != null && mSections[i].equals(c)) {
                    return i;
                }
            }
            return 0;
        }
    }
}
