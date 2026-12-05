package com.mmjang.ankihelper.ui.history;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mmjang.ankihelper.data.Settings;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户可编辑的金手指池：一组「名称 → 血量配置」的条目，供血量地址配置时快速选用。
 */
public final class CheatPool {

    private static final String PREF_POOL = "cheat_pool";
    private static final String PREF_POOL_VERSION = "cheat_pool_version";
    /** 默认池版本：变化时重置为当前默认（删除旧默认内容）。 */
    private static final int POOL_VERSION = 1;

    public static class PoolEntry {
        public String name;
        public String config;

        public PoolEntry() {
        }

        public PoolEntry(String name, String config) {
            this.name = name;
            this.config = config;
        }
    }

    private CheatPool() {
    }

    /** 读取金手指池；默认池版本变化时重置为当前默认（保留同版本内用户编辑）。 */
    public static List<PoolEntry> getPool(Context context) {
        int version = Settings.getInstance(context).get(PREF_POOL_VERSION, 0);
        if (version != POOL_VERSION) {
            List<PoolEntry> list = defaults();
            savePool(context, list);
            Settings.getInstance(context).put(PREF_POOL_VERSION, POOL_VERSION);
            return list;
        }
        String json = Settings.getInstance(context).get(PREF_POOL, "");
        List<PoolEntry> list = null;
        if (!json.isEmpty()) {
            try {
                Type type = new TypeToken<List<PoolEntry>>() {
                }.getType();
                list = new Gson().fromJson(json, type);
            } catch (Exception ignored) {
            }
        }
        return list != null ? list : defaults();
    }

    public static void savePool(Context context, List<PoolEntry> list) {
        Settings.getInstance(context).put(PREF_POOL, new Gson().toJson(list));
    }

    /** 内置默认：仅保留这几条（其余旧默认已删除）。 */
    public static List<PoolEntry> defaults() {
        List<PoolEntry> list = new ArrayList<>();
        list.add(new PoolEntry("超级玛丽1代", "0x75a:3"));
        list.add(new PoolEntry("魂斗罗1", "0x32:2"));
        list.add(new PoolEntry("魂斗罗2", "0x53:2"));
        list.add(new PoolEntry("赤色要塞", "0x31:2"));
        list.add(new PoolEntry("绿色兵团", "0x22:5"));
        list.add(new PoolEntry("马戏团中文版", "0x60:3"));
        list.add(new PoolEntry("影子传说", "0x2b:2"));
        return list;
    }
}
