package com.mmjang.ankihelper.ui.history;

import android.content.Context;

import com.mmjang.ankihelper.data.Settings;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 游戏血量(RAM地址)配置：独立存于 app 设置（按游戏 checksum），与模拟器金手指存储无关。
 * <p>配置格式："地址:最大值"，多个用逗号分隔，地址为16进制，如 "0x50:8,0x31:3"。</p>
 */
public final class GameHpConfig {

    private static final String PREF_HP = "game_hp_config_";
    private static final String PREF_LEGACY = "game_hp_config_";

    /** 内置金手指池（按 MD5 → 血量配置）。导入时自动应用。 */
    private static final Map<String, String> CHEAT_POOL = new LinkedHashMap<>();

    /** 内置血量地址表（按文件名关键字 → 配置）兜底。注意：不同 ROM 版本地址可能不同，仅供参考。 */
    private static final Map<String, String> BUILTIN = new LinkedHashMap<>();

    static {
//        BUILTIN.put("contra", "0x32:2");                 // 魂斗罗：生命数
        BUILTIN.put("魂斗罗1", "0x32:2");     // 魂斗罗1（中文名）
        BUILTIN.put("魂斗罗2", "0x32:2");     // 魂斗罗2（中文名）
//        BUILTIN.put("super mario bros", "0x075a:3");     // 超级马里奥：生命数
//        BUILTIN.put("mario", "0x075a:3");
//        BUILTIN.put("\u9a6c\u91cc\u5965", "0x075a:3");   // 马里奥（中文）
        BUILTIN.put("\u8d85\u7ea7\u739b\u4e3d", "0x075a:3"); // 超级玛丽
//        BUILTIN.put("rockman", "0x0300:28");             // 洛克人：HP 能量条（示例）
//        BUILTIN.put("mega man", "0x0300:28");            // 美版名
//        BUILTIN.put("\u6d1b\u514b\u4eba", "0x0300:28");  // 洛克人（中文）
//        BUILTIN.put("adventure island", "0x0318:10");    // 冒险岛：生命（示例）
        // 更多游戏需要玩家实测后长按配置，或补充到 CHEAT_POOL
    }

    private GameHpConfig() {
    }

    /** 读取该游戏当前血量配置（独立设置存储，按 checksum）；无则 null。 */
    public static String getForGame(Context context, String checksum, String path) {
        if (context == null || checksum == null || checksum.isEmpty()) {
            return null;
        }
        String config = Settings.getInstance(context).get(PREF_HP + checksum, "");
        if (!config.trim().isEmpty()) {
            return config.trim();
        }
        // 迁移旧版本（按 path 存）的配置
        if (path != null) {
            String legacy = Settings.getInstance(context).get(PREF_LEGACY + path.hashCode(), "");
            if (!legacy.trim().isEmpty()) {
                Settings.getInstance(context).put(PREF_HP + checksum, legacy.trim());
                Settings.getInstance(context).put(PREF_LEGACY + path.hashCode(), "");
                return legacy.trim();
            }
        }
        return null;
    }

    /** 保存该游戏血量配置（独立设置存储）；传空则移除。 */
    public static void saveForGame(Context context, String checksum, String path, String config) {
        if (context == null || checksum == null || checksum.isEmpty()) {
            return;
        }
        Settings.getInstance(context).put(PREF_HP + checksum,
                config == null ? "" : config.trim());
        if (path != null) {
            Settings.getInstance(context).put(PREF_LEGACY + path.hashCode(), "");
        }
    }

    /** 移除该游戏血量配置。 */
    public static void removeForGame(Context context, String checksum) {
        if (context == null || checksum == null || checksum.isEmpty()) {
            return;
        }
        Settings.getInstance(context).put(PREF_HP + checksum, "");
    }

    /** 内置池解析：先按 MD5，再按文件名关键字。 */
    public static String resolveBuiltin(String path, String checksum) {
        if (checksum != null && !checksum.isEmpty()) {
            String byHash = CHEAT_POOL.get(checksum);
            if (byHash != null) {
                return byHash;
            }
        }
        if (path != null) {
            String name = new File(path).getName().toLowerCase(Locale.getDefault());
            for (Map.Entry<String, String> e : BUILTIN.entrySet()) {
                if (name.contains(e.getKey())) {
                    return e.getValue();
                }
            }
        }
        return null;
    }

    /** 导入游戏时自动应用内置池：已有自定义配置则不覆盖。 */
    public static void applyBuiltinIfKnown(Context context, String path, String checksum) {
        if (context == null || checksum == null || checksum.isEmpty()) {
            return;
        }
        if (getForGame(context, checksum, path) != null) {
            return;   // 已有配置（用户自定义或之前导入），不覆盖
        }
        String config = resolveBuiltin(path, checksum);
        if (config != null) {
            saveForGame(context, checksum, path, config);
        }
    }

}
