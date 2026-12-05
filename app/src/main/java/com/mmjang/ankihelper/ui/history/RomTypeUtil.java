package com.mmjang.ankihelper.ui.history;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/**
 * 按文件内容（魔数/头）识别 ROM 类型，不依赖文件后缀。
 */
public final class RomTypeUtil {

    public static final int TYPE_UNKNOWN = 0;
    public static final int TYPE_NES = 1;
    public static final int TYPE_GB = 2;   // GB 与 GBC 共用
    public static final int TYPE_ZIP = 3;

    /** Game Boy 卡带头 0x104 处的任天堂 logo（48 字节固定图案）。 */
    private static final byte[] GB_LOGO = new byte[]{
            (byte) 0xCE, (byte) 0xED, (byte) 0x66, (byte) 0x66, (byte) 0xCC, (byte) 0x0D,
            (byte) 0x00, (byte) 0x0B, (byte) 0x03, (byte) 0x73, (byte) 0x00, (byte) 0x83,
            (byte) 0x00, (byte) 0x0C, (byte) 0x00, (byte) 0x0D, (byte) 0x00, (byte) 0x08,
            (byte) 0x11, (byte) 0x1F, (byte) 0x88, (byte) 0x89, (byte) 0x00, (byte) 0x0E,
            (byte) 0xDC, (byte) 0xCC, (byte) 0x6E, (byte) 0xE6, (byte) 0xDD, (byte) 0xDD,
            (byte) 0xD9, (byte) 0x99, (byte) 0xBB, (byte) 0xBB, (byte) 0x67, (byte) 0x63,
            (byte) 0x6E, (byte) 0x0E, (byte) 0xEC, (byte) 0xCC, (byte) 0xDD, (byte) 0xDC,
            (byte) 0x99, (byte) 0x9F, (byte) 0xBB, (byte) 0xB9, (byte) 0x33, (byte) 0x3E
    };

    private RomTypeUtil() {
    }

    public static int detect(File file) {
        if (file == null || !file.exists()) {
            return TYPE_UNKNOWN;
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] head = new byte[0x150];
            int len = in.read(head);
            return detectHead(head, len);
        } catch (Exception e) {
            return TYPE_UNKNOWN;
        }
    }

    /** 从文件头字节检测类型。 */
    public static int detectHead(byte[] head, int len) {
        if (head == null || len < 4) {
            return TYPE_UNKNOWN;
        }
        // ZIP: PK\x03\x04
        if (head[0] == 'P' && head[1] == 'K' && head[2] == 0x03 && head[3] == 0x04) {
            return TYPE_ZIP;
        }
        // NES: NES\x1A（iNES 头）
        if (head[0] == 'N' && head[1] == 'E' && head[2] == 'S' && head[3] == 0x1A) {
            return TYPE_NES;
        }
        // GB/GBC：0x104 处任天堂 logo
        if (len >= 0x104 + 48) {
            boolean logo = true;
            for (int i = 0; i < 48; i++) {
                if (head[0x104 + i] != GB_LOGO[i]) {
                    logo = false;
                    break;
                }
            }
            if (logo) {
                return TYPE_GB;
            }
        }
        return TYPE_UNKNOWN;
    }
}
