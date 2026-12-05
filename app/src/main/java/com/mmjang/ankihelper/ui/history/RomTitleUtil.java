package com.mmjang.ankihelper.ui.history;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 从 ROM 里尽力提取内部标题。
 * NES：iNES 头之后首个 PRG bank 中最长的可打印 ASCII 串（启发式）。
 * GB/GBC：卡带头 0x134 处的 16 字节标题。
 */
public final class RomTitleUtil {

    private RomTitleUtil() {
    }

    /** 按类型提取标题；未知类型走 NES 启发式。 */
    public static String extractTitle(File file, int type) {
        if (type == RomTypeUtil.TYPE_GB) {
            return extractGbTitle(file);
        }
        return extractNesTitle(file);
    }

    /** GB/GBC 卡带头 0x134 处 16 字节标题。 */
    public static String extractGbTitle(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] head = new byte[0x144];
            int read = in.read(head);
            if (read < 0x134 + 16) {
                return null;
            }
            int len = 0;
            for (int i = 0x134; i < 0x134 + 16; i++) {
                if (head[i] == 0) {
                    break;
                }
                len = i - 0x134 + 1;
            }
            if (len <= 0) {
                return null;
            }
            String s = new String(head, 0x134, len, StandardCharsets.US_ASCII).trim();
            return s.isEmpty() ? null : s;
        } catch (Exception e) {
            return null;
        }
    }

    public static String extractNesTitle(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try (InputStream in = new FileInputStream(file)) {
            byte[] header = new byte[16];
            int read = in.read(header);
            if (read < 16) {
                return null;
            }
            // iNES magic: "NES\x1A"
            if (header[0] != 'N' || header[1] != 'E' || header[2] != 'S' || header[3] != 0x1A) {
                return null;
            }
            int prgSize = (header[4] & 0xFF) * 16384;
            if (prgSize <= 0) {
                return null;
            }
            byte[] prg = new byte[Math.min(prgSize, 16384)];
            int prgRead = in.read(prg);
            if (prgRead <= 0) {
                return null;
            }
            return scanTitle(prg, prgRead);
        } catch (Exception e) {
            return null;
        }
    }

    private static String scanTitle(byte[] data, int len) {
        String best = null;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < len; i++) {
            char c = (char) (data[i] & 0xFF);
            if (isTitleChar(c)) {
                cur.append(c);
            } else {
                String s = flush(cur);
                if (s != null && (best == null || s.length() > best.length())) {
                    best = s;
                }
            }
        }
        String s = flush(cur);
        if (s != null && (best == null || s.length() > best.length())) {
            best = s;
        }
        return best;
    }

    private static String flush(StringBuilder cur) {
        if (cur.length() >= 4 && looksLikeTitle(cur.toString())) {
            String s = cur.toString().trim();
            cur.setLength(0);
            return s;
        }
        cur.setLength(0);
        return null;
    }

    private static boolean isTitleChar(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                || c == ' ' || c == '.' || c == '-' || c == '(' || c == ')'
                || c == '_' || c == '\'' || c == '/';
    }

    private static boolean looksLikeTitle(String s) {
        int letters = 0;
        for (char c : s.toCharArray()) {
            if (Character.isLetter(c)) {
                letters++;
            }
        }
        return letters >= 2;
    }
}
