package com.mmjang.ankihelper.util;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * FBReader Jump Intent 工具类（支持多语言分词）
 *
 * 支持语言：中文、日语、朝鲜语、泰语、俄语、英语、法语、德语、西班牙语等
 *
 * 分词规则：
 * - 拉丁字母（英法德西等）连续序列为一个 Element（单词）
 * - 西里尔字母（俄语）连续序列为一个 Element
 * - 泰文字符连续序列为一个 Element（泰语单词）
 * - 数字连续序列为一个 Element
 * - 中文字符：每个汉字单独为一个 Element
 * - 日文字符（平假名、片假名）：每个字符单独为一个 Element
 * - 朝鲜语谚文字符：每个字符单独为一个 Element
 * - 每个标点符号单独为一个 Element
 * - 连续空白字符（空格、制表符等）为一个 Element
 */
public class FBReaderJumpIntentUtil {

    private static final String TAG = "FBReaderUtil";

    // ======================== BookPosition 内部类 ========================
    public static class BookPosition {
        private final int startParagraph;
        private final int startElement;
        private final int startChar;
        private final int endParagraph;
        private final int endElement;
        private final int endChar;

        public BookPosition(int startParagraph, int startElement, int startChar,
                            int endParagraph, int endElement, int endChar) {
            this.startParagraph = startParagraph;
            this.startElement = startElement;
            this.startChar = startChar;
            this.endParagraph = endParagraph;
            this.endElement = endElement;
            this.endChar = endChar;
        }

        public int getStartParagraph() { return startParagraph; }
        public int getStartElement() { return startElement; }
        public int getStartChar() { return startChar; }
        public int getEndParagraph() { return endParagraph; }
        public int getEndElement() { return endElement; }
        public int getEndChar() { return endChar; }

        public boolean isSinglePoint() {
            return startParagraph == endParagraph &&
                    startElement == endElement &&
                    startChar == endChar;
        }

        @Override
        public String toString() {
            return startParagraph + "@" + startElement + "@" + startChar + "@" +
                    endParagraph + "@" + endElement + "@" + endChar;
        }

        public static BookPosition fromString(String positionStr) {
            if (TextUtils.isEmpty(positionStr)) return null;
            try {
                String[] parts = positionStr.split("@");
                if (parts.length != 6) return null;
                return new BookPosition(
                        Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]),
                        Integer.parseInt(parts[3]),
                        Integer.parseInt(parts[4]),
                        Integer.parseInt(parts[5])
                );
            } catch (Exception e) {
                Log.e(TAG, "Failed to parse position string: " + positionStr, e);
                return null;
            }
        }
    }

    // ======================== JumpInfo 内部类 ========================
    public static class JumpInfo {
        private final String bookId;
        private final String bookType;
        private final BookPosition position;
        private final String note;

        public JumpInfo(String bookId, String bookType, BookPosition position) {
            this(bookId, bookType, position, null);
        }

        public JumpInfo(String bookId, String bookType, BookPosition position, String note) {
            this.bookId = bookId;
            this.bookType = bookType;
            this.position = position;
            this.note = note;
        }

        public String getBookId() { return bookId; }
        public String getBookType() { return bookType; }
        public BookPosition getPosition() { return position; }
        public String getNote() { return note; }
        public boolean hasNote() { return !TextUtils.isEmpty(note); }

        public String toIntentString() {
            StringBuilder sb = new StringBuilder();
            sb.append("intent:#Intent;");
            sb.append("package=org.geometerplus.zlibrary.ui.android;");
            sb.append("action=android.intent.action.SEND;");
            sb.append("category=android.intent.category.DEFAULT;");
            sb.append("type=text/plain;");
            sb.append("component=org.geometerplus.zlibrary.ui.android/");
            sb.append("org.geometerplus.android.fbreader.FBReader;");
            sb.append("S.ID=").append(bookId).append(";");
            sb.append("S.TYPE=").append(bookType).append(";");
            sb.append("S.POSITION=").append(position).append(";");
            if (hasNote()) {
                sb.append("S.NOTE=").append(escapeNote(note)).append(";");
            }
            sb.append("end;");
            return sb.toString();
        }

        public Intent toIntent() {
            Intent intent = new Intent();
            intent.setAction(Intent.ACTION_SEND);
            intent.setPackage("org.geometerplus.zlibrary.ui.android");
            intent.setType("text/plain");
            intent.setComponent(new ComponentName(
                    "org.geometerplus.zlibrary.ui.android",
                    "org.geometerplus.android.fbreader.FBReader"
            ));
            intent.putExtra("ID", bookId);
            intent.putExtra("TYPE", bookType);
            intent.putExtra("POSITION", position.toString());
            if (hasNote()) {
                intent.putExtra("NOTE", note);
            }
            return intent;
        }

        public static JumpInfo createWithSelectedText(String bookId, String bookType,
                                                      BookPosition position,
                                                      String selectedText,
                                                      String userNote) {
            StringBuilder fullNote = new StringBuilder();
            if (!TextUtils.isEmpty(selectedText)) {
                fullNote.append("[选中文本] ").append(selectedText);
            }
            if (!TextUtils.isEmpty(userNote)) {
                if (fullNote.length() > 0) fullNote.append("\n");
                fullNote.append("[笔记] ").append(userNote);
            }
            return new JumpInfo(bookId, bookType, position, fullNote.toString());
        }
    }

    // ======================== 转义 / 反转义 ========================
    private static String escapeNote(String note) {
        if (note == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : note.toCharArray()) {
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case ';':  sb.append("\\;"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:   sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String unescapeNote(String note) {
        if (note == null) return null;
        StringBuilder result = new StringBuilder();
        boolean escaping = false;
        for (char c : note.toCharArray()) {
            if (escaping) {
                switch (c) {
                    case 'n': result.append('\n'); break;
                    case 'r': result.append('\r'); break;
                    case 't': result.append('\t'); break;
                    case ';': result.append(';'); break;
                    case '\\': result.append('\\'); break;
                    default: result.append('\\').append(c);
                }
                escaping = false;
            } else if (c == '\\') {
                escaping = true;
            } else {
                result.append(c);
            }
        }
        if (escaping) result.append('\\');
        return result.toString();
    }

    // ======================== 解析方法 ========================
    public static JumpInfo parseIntentString(String intentString) {
        if (TextUtils.isEmpty(intentString)) return null;
        try {
            String content = intentString;
            if (content.startsWith("intent:#Intent;")) {
                content = content.substring("intent:#Intent;".length());
            }
            if (content.endsWith(";end;")) {
                content = content.substring(0, content.length() - 5);
            }
            String[] params = content.split(";");
            String bookId = null, bookType = null, positionStr = null, note = null;
            for (String param : params) {
                if (param.startsWith("S.ID=")) {
                    bookId = param.substring(5);
                } else if (param.startsWith("S.TYPE=")) {
                    bookType = param.substring(7);
                } else if (param.startsWith("S.POSITION=")) {
                    positionStr = param.substring(11);
                } else if (param.startsWith("S.NOTE=")) {
                    note = unescapeNote(param.substring(7));
                }
            }
            if (bookId == null || bookType == null || positionStr == null) return null;
            BookPosition pos = BookPosition.fromString(positionStr);
            if (pos == null) return null;
            return new JumpInfo(bookId, bookType, pos, note);
        } catch (Exception e) {
            Log.e(TAG, "Failed to parse intent string", e);
            return null;
        }
    }

    public static JumpInfo parseIntent(Intent intent) {
        if (intent == null) return null;
        String bookId = intent.getStringExtra("ID");
        String bookType = intent.getStringExtra("TYPE");
        String positionStr = intent.getStringExtra("POSITION");
        String note = intent.getStringExtra("NOTE");
        if (bookId == null || bookType == null || positionStr == null) return null;
        BookPosition pos = BookPosition.fromString(positionStr);
        if (pos == null) return null;
        return new JumpInfo(bookId, bookType, pos, note);
    }

    public static JumpInfo parseFromUri(Uri uri) {
        if (uri == null) return null;
        return parseIntentString(uri.toString());
    }

    // ======================== 生成方法（便捷） ========================
    public static String generateIntentString(String bookId, String bookType,
                                              BookPosition position, String note) {
        return new JumpInfo(bookId, bookType, position, note).toIntentString();
    }

    public static String generateIntentString(String bookId, String bookType,
                                              int paragraph, int element, int charIndex,
                                              String note) {
        BookPosition pos = new BookPosition(paragraph, element, charIndex,
                paragraph, element, charIndex);
        return generateIntentString(bookId, bookType, pos, note);
    }

    // ======================== 发送方法 ========================
    public static boolean sendJumpIntent(Context context, JumpInfo jumpInfo) {
        if (context == null || jumpInfo == null) return false;
        try {
            context.startActivity(jumpInfo.toIntent());
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to send jump intent", e);
            return false;
        }
    }

    public static boolean sendJumpIntent(Context context, String intentString) {
        JumpInfo info = parseIntentString(intentString);
        return info != null && sendJumpIntent(context, info);
    }

    public static boolean isValidIntentString(String intentString) {
        return parseIntentString(intentString) != null;
    }

    // ======================== 核心：多语言分词（支持9+种语言） ========================

    /**
     * 判断是否为拉丁字母（英、法、德、西等）
     */
    private static boolean isLatinLetter(char c) {
        // 基本拉丁字母 A-Z a-z
        if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
            return true;
        }
        // 拉丁-1 补充（带重音的字母）À-ÿ
        if (c >= 0x00C0 && c <= 0x00FF) {
            return true;
        }
        // 拉丁扩展-A、拉丁扩展-B 等
        Character.UnicodeBlock ub = Character.UnicodeBlock.of(c);
        return ub == Character.UnicodeBlock.LATIN_1_SUPPLEMENT ||
                ub == Character.UnicodeBlock.LATIN_EXTENDED_A ||
                ub == Character.UnicodeBlock.LATIN_EXTENDED_B ||
                ub == Character.UnicodeBlock.LATIN_EXTENDED_ADDITIONAL;
    }

    /**
     * 判断是否为西里尔字母（俄语）
     */
    private static boolean isCyrillicLetter(char c) {
        Character.UnicodeBlock ub = Character.UnicodeBlock.of(c);
        return ub == Character.UnicodeBlock.CYRILLIC ||
                ub == Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY;
    }

    /**
     * 判断是否为泰文字符
     */
    private static boolean isThaiCharacter(char c) {
        Character.UnicodeBlock ub = Character.UnicodeBlock.of(c);
        return ub == Character.UnicodeBlock.THAI;
    }

    /**
     * 判断是否为日文平假名
     */
    private static boolean isHiragana(char c) {
        Character.UnicodeBlock ub = Character.UnicodeBlock.of(c);
        return ub == Character.UnicodeBlock.HIRAGANA;
    }

    /**
     * 判断是否为日文片假名
     */
    private static boolean isKatakana(char c) {
        Character.UnicodeBlock ub = Character.UnicodeBlock.of(c);
        return ub == Character.UnicodeBlock.KATAKANA ||
                ub == Character.UnicodeBlock.KATAKANA_PHONETIC_EXTENSIONS;
    }

    /**
     * 判断是否为朝鲜语谚文字符
     */
    private static boolean isHangul(char c) {
        Character.UnicodeBlock ub = Character.UnicodeBlock.of(c);
        return ub == Character.UnicodeBlock.HANGUL_SYLLABLES ||
                ub == Character.UnicodeBlock.HANGUL_JAMO ||
                ub == Character.UnicodeBlock.HANGUL_COMPATIBILITY_JAMO;
    }

    /**
     * 判断是否为中文字符（CJK统一表意文字）
     */
    private static boolean isChineseCharacter(char c) {
        Character.UnicodeBlock ub = Character.UnicodeBlock.of(c);
        return ub == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                ub == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
                ub == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
                ub == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
                ub == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_C ||
                ub == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_D ||
                ub == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS_SUPPLEMENT;
    }

    /**
     * 字符类型枚举
     */
    private enum CharacterType {
        LATIN,      // 拉丁字母（英、法、德、西等）
        CYRILLIC,   // 西里尔字母（俄语）
        THAI,       // 泰文字符
        HIRAGANA,   // 日文平假名（每个字符独立）
        KATAKANA,   // 日文片假名（每个字符独立）
        HANGUL,     // 朝鲜语谚文（每个字符独立）
        CHINESE,    // 中文字符（每个字符独立）
        DIGIT,      // 数字（0-9）
        SPACE,      // 空格字符（每个空格独立）
        PUNCTUATION // 标点符号
    }

    /**
     * 判断字符类型（支持多语言）
     */
    private static CharacterType getCharacterType(char c) {
        // 数字（0-9）
        if (c >= '0' && c <= '9') {
            return CharacterType.DIGIT;
        }

        // 空格字符（每个空格独立）
        if (c == ' ' || c == '\t') {
            return CharacterType.SPACE;
        }

        // 其他空白字符（换行等）单独处理
        if (Character.isWhitespace(c)) {
            return CharacterType.SPACE;
        }

        // 拉丁字母（英、法、德、西等）
        if (isLatinLetter(c)) {
            return CharacterType.LATIN;
        }

        // 西里尔字母（俄语）
        if (isCyrillicLetter(c)) {
            return CharacterType.CYRILLIC;
        }

        // 泰文字符
        if (isThaiCharacter(c)) {
            return CharacterType.THAI;
        }

        // 日文平假名
        if (isHiragana(c)) {
            return CharacterType.HIRAGANA;
        }

        // 日文片假名
        if (isKatakana(c)) {
            return CharacterType.KATAKANA;
        }

        // 朝鲜语谚文
        if (isHangul(c)) {
            return CharacterType.HANGUL;
        }

        // 中文字符（CJK统一表意文字）
        if (isChineseCharacter(c)) {
            return CharacterType.CHINESE;
        }

        // 其他字符视为标点符号
        return CharacterType.PUNCTUATION;
    }

    /**
     * 判断两个字符类型是否应该合并到同一个 Element
     *
     * 规则：
     * - 每个空格独立为一个 Element
     * - 每个标点符号独立为一个 Element
     * - 中文、日语、朝鲜语：每个字符独立
     * - 数字：连续数字合并为一个 Element
     * - 拉丁字母、西里尔字母、泰文：连续相同类型合并
     */
    private static boolean shouldMerge(CharacterType current, CharacterType next) {
        if (current == null || next == null) return false;

        // 空格：每个独立，不合并
        if (current == CharacterType.SPACE || next == CharacterType.SPACE) {
            return false;
        }

        // 标点符号合并
        if (current == CharacterType.PUNCTUATION || next == CharacterType.PUNCTUATION) {
            return true;
        }

        // 数字：连续数字合并
        if (current == CharacterType.DIGIT && next == CharacterType.DIGIT) {
            return true;
        }

        // 中文、日语、朝鲜语：每个字符独立，绝不合并
        if (current == CharacterType.CHINESE ||
                current == CharacterType.HIRAGANA ||
                current == CharacterType.KATAKANA ||
                current == CharacterType.HANGUL) {
            return false;
        }

        if (next == CharacterType.CHINESE ||
                next == CharacterType.HIRAGANA ||
                next == CharacterType.KATAKANA ||
                next == CharacterType.HANGUL) {
            return false;
        }

        // 拉丁字母（英法德西等）连续合并
        if (current == CharacterType.LATIN && next == CharacterType.LATIN) {
            return true;
        }

        // 西里尔字母（俄语）连续合并
        if (current == CharacterType.CYRILLIC && next == CharacterType.CYRILLIC) {
            return true;
        }

        // 泰文字符连续合并
        if (current == CharacterType.THAI && next == CharacterType.THAI) {
            return true;
        }

        // 其他情况不合并
        return false;
    }

    /**
     * 逐字符分词（支持多语言）
     */
    private static List<String> tokenizeByChar(String text) {
        List<String> tokens = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return tokens;

        StringBuilder currentToken = new StringBuilder();
        CharacterType lastType = null;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            CharacterType currentType = getCharacterType(c);

            if (lastType == null) {
                currentToken.append(c);
                lastType = currentType;
            } else if (shouldMerge(lastType, currentType)) {
                // 相同类型且允许合并
                currentToken.append(c);
            } else {
                // 类型变化或不允许合并，结束当前token
                if (currentToken.length() > 0) {
                    tokens.add(currentToken.toString());
                    currentToken.setLength(0);
                }
                currentToken.append(c);
                lastType = currentType;
            }
        }

        // 添加最后一个token
        if (currentToken.length() > 0) {
            tokens.add(currentToken.toString());
        }

        return tokens;
    }

    /**
     * 分词主入口
     */
    private static List<String> tokenize(String text) {
        return tokenizeByChar(text);
    }

    // ======================== 核心：校准并计算新位置 ========================

    /**
     * 根据 B 的位置信息校准偏移量，并计算出 C 的位置
     *
     * @param fullText 完整的段落文本（必须与 FBReader 中一致）
     * @param subB     原高亮文本 B（用于校准）
     * @param posB     B 在 FBReader 中的位置（从 Intent 解析得到）
     * @param subC     新的目标文本 C
     * @return C 的 BookPosition，若无法计算则返回 null
     */
    public static BookPosition calculatePositionWithCalibration(String fullText,
                                                                String subB,
                                                                BookPosition posB,
                                                                String subC) {
        if (fullText == null || subB == null || posB == null || subC == null) {
            Log.e(TAG, "calculatePositionWithCalibration: null parameter");
            return null;
        }

        // 1. 对完整文本分词
        List<String> fullElements = tokenize(fullText);
        if (fullElements.isEmpty()) {
            Log.e(TAG, "calculatePositionWithCalibration: tokenize returned empty");
            return null;
        }

        // 2. 对 subB 分词（用于校准）
        List<String> subBElements = tokenize(subB);
        // 3. 对 subC 分词
        List<String> subCElements = tokenize(subC);
        if (subCElements.isEmpty()) {
            Log.e(TAG, "calculatePositionWithCalibration: subC tokenize returned empty");
            return null;
        }

        Log.d(TAG, "=== 开始计算位置 ===");
        Log.d(TAG, "fullText: [" + fullText + "]");
        Log.d(TAG, "subB: [" + subB + "]");
        Log.d(TAG, "subC: [" + subC + "]");
        Log.d(TAG, "posB: " + posB);
        Log.d(TAG, "完整文本分词结果数量: " + fullElements.size());
        Log.d(TAG, "subB 分词结果数量: " + subBElements.size());
        Log.d(TAG, "subC 分词结果数量: " + subCElements.size());

        // 打印 subB 和 subC 的分词结果
        for (int i = 0; i < subBElements.size(); i++) {
            Log.d(TAG, "  subB[" + i + "] \"" + subBElements.get(i) + "\"");
        }
        for (int i = 0; i < subCElements.size(); i++) {
            Log.d(TAG, "  subC[" + i + "] \"" + subCElements.get(i) + "\"");
        }

        // 4. 找到 subB 在完整文本中的全局字符位置
        int bStartGlobal = fullText.indexOf(subB);
        if (bStartGlobal == -1) {
            Log.e(TAG, "calculatePositionWithCalibration: subB not found in fullText");
            return null;
        }
        int bEndGlobal = bStartGlobal + subB.length() - 1;
        Log.d(TAG, "subB 全局位置: start=" + bStartGlobal + ", end=" + bEndGlobal);

        // 5. 找到 subB 在我们分词结果中的 Element 范围
        int ourBStartElem = -1, ourBStartCharOffset = -1;
        int ourBEndElem = -1, ourBEndCharOffset = -1;
        int currentPos = 0;

        for (int i = 0; i < fullElements.size(); i++) {
            String elem = fullElements.get(i);
            int elemStart = currentPos;
            int elemEnd = currentPos + elem.length() - 1;

            Log.d(TAG, "Element[" + i + "] \"" + elem + "\": 范围[" + elemStart + "-" + elemEnd + "]");

            if (ourBStartElem == -1 && bStartGlobal >= elemStart && bStartGlobal <= elemEnd) {
                ourBStartElem = i;
                ourBStartCharOffset = bStartGlobal - elemStart;
                Log.d(TAG, "  -> B 起始位于此 Element，偏移=" + ourBStartCharOffset);
            }
            if (ourBEndElem == -1 && bEndGlobal >= elemStart && bEndGlobal <= elemEnd) {
                ourBEndElem = i;
                ourBEndCharOffset = bEndGlobal - elemStart;
                Log.d(TAG, "  -> B 结束位于此 Element，偏移=" + ourBEndCharOffset);
            }
            currentPos += elem.length();
        }

        if (ourBStartElem == -1 || ourBEndElem == -1) {
            Log.e(TAG, "calculatePositionWithCalibration: failed to locate subB in tokens");
            return null;
        }

        // 6. 计算 FBReader Element 索引与我们分词索引的对应关系
        int fbreaderStartElem = posB.getStartElement();
        int fbreaderEndElem = posB.getEndElement();

        int startElementOffset = fbreaderStartElem - ourBStartElem;
        int endElementOffset = fbreaderEndElem - ourBEndElem;

        Log.d(TAG, "Element 映射偏移:");
        Log.d(TAG, "  FBReader startElem=" + fbreaderStartElem + ", ourBStartElem=" + ourBStartElem);
        Log.d(TAG, "  startElementOffset=" + startElementOffset);
        Log.d(TAG, "  FBReader endElem=" + fbreaderEndElem + ", ourBEndElem=" + ourBEndElem);
        Log.d(TAG, "  endElementOffset=" + endElementOffset);

        // 7. 定位 subC 在完整文本中的起始位置
        int cStartGlobal = fullText.indexOf(subC);
        if (cStartGlobal == -1) {
            Log.e(TAG, "calculatePositionWithCalibration: subC not found in fullText");
            return null;
        }
        Log.d(TAG, "subC 起始全局位置: " + cStartGlobal);

        // 8. 找到 subC 的起始 Element（在完整文本分词结果中）
        int ourCStartElem = -1, ourCStartCharOffset = -1;
        currentPos = 0;

        for (int i = 0; i < fullElements.size(); i++) {
            String elem = fullElements.get(i);
            int elemStart = currentPos;
            int elemEnd = currentPos + elem.length() - 1;

            if (ourCStartElem == -1 && cStartGlobal >= elemStart && cStartGlobal <= elemEnd) {
                ourCStartElem = i;
                ourCStartCharOffset = cStartGlobal - elemStart;
                Log.d(TAG, "C 起始于 Element[" + i + "]，偏移=" + ourCStartCharOffset);
                break;
            }
            currentPos += elem.length();
        }

        if (ourCStartElem == -1) {
            Log.e(TAG, "calculatePositionWithCalibration: failed to locate subC start in tokens");
            return null;
        }

        // 9. 找到 subC 的结束位置
        // 注意：endChar 是半开区间，所以结束字符的索引是 cStartGlobal + subC.length() - 1
        int cEndGlobal = cStartGlobal + subC.length() - 1;
        Log.d(TAG, "subC 结束全局位置（最后一个字符索引）: " + cEndGlobal);

        // 10. 找到 subC 的结束 Element（在完整文本分词结果中）
        int ourCEndElem = -1, ourCEndCharOffset = -1;
        currentPos = 0;

        for (int i = 0; i < fullElements.size(); i++) {
            String elem = fullElements.get(i);
            int elemStart = currentPos;
            int elemEnd = currentPos + elem.length() - 1;

            if (ourCEndElem == -1 && cEndGlobal >= elemStart && cEndGlobal <= elemEnd) {
                ourCEndElem = i;
                // 字符偏移：最后一个字符在 Element 内的位置
                ourCEndCharOffset = cEndGlobal - elemStart;
                Log.d(TAG, "C 结束于 Element[" + i + "]，最后一个字符偏移=" + ourCEndCharOffset);
                break;
            }
            currentPos += elem.length();
        }

        if (ourCEndElem == -1) {
            Log.e(TAG, "calculatePositionWithCalibration: failed to locate subC end in tokens");
            return null;
        }

        // 11. 应用 Element 偏移映射
        int newStartElem, newEndElem;
        int newStartChar, newEndChar;

        // 起始位置：使用 B 的起始偏移量进行校准
        newStartElem = ourCStartElem + startElementOffset;
        newStartChar = ourCStartCharOffset + (posB.getStartChar() - ourBStartCharOffset);

        // 结束位置：基于 subC 自身的分词
        if (subCElements.size() == 1) {
            // C 只有一个 Element，所有字符在同一个 Element 内
            newEndElem = newStartElem;
            // endChar = startChar + 文本长度（半开区间）
            newEndChar = newStartChar + subC.length();
            Log.d(TAG, "C 为单个 Element，startChar=" + newStartChar +
                    ", length=" + subC.length() + ", endChar=" + newEndChar);
        } else {
            // C 有多个 Element
            newEndElem = ourCEndElem + endElementOffset;
            // 对于多 Element 的情况，endChar 是最后一个 Element 内的截止位置
            // 计算最后一个 Element 中应该有多少字符（偏移 + 1，因为 ourCEndCharOffset 是最后一个字符的索引）
            newEndChar = ourCEndCharOffset + 1;
            Log.d(TAG, "C 有多个 Element，最后一个 Element，最后一个字符偏移=" + ourCEndCharOffset +
                    ", endChar=" + newEndChar);
        }

        Log.d(TAG, "计算后的原始值:");
        Log.d(TAG, "  newStartElem=" + newStartElem + ", newEndElem=" + newEndElem);
        Log.d(TAG, "  newStartChar=" + newStartChar + ", newEndChar=" + newEndChar);

        // 确保字符偏移非负
        if (newStartChar < 0) {
            Log.w(TAG, "newStartChar < 0，设置为0");
            newStartChar = 0;
        }
        if (newEndChar < 0) {
            Log.w(TAG, "newEndChar < 0，设置为0");
            newEndChar = 0;
        }

        // 检查并修正 Element 索引
        if (newStartElem < 0) {
            Log.w(TAG, "newStartElem < 0，设置为0");
            newStartElem = 0;
        }
        if (newEndElem < 0) {
            Log.w(TAG, "newEndElem < 0，设置为0");
            newEndElem = 0;
        }

        // 确保结束 Element 不小于起始 Element
        if (newEndElem < newStartElem) {
            Log.w(TAG, "结束 Element (" + newEndElem + ") 小于起始 Element (" + newStartElem + ")，设置为起始 Element");
            newEndElem = newStartElem;
        }

        // 确保结束字符不小于起始字符（当在同一个 Element 内时）
        if (newEndElem == newStartElem && newEndChar < newStartChar) {
            Log.w(TAG, "结束字符 (" + newEndChar + ") 小于起始字符 (" + newStartChar + ")，设置为起始字符+1");
            newEndChar = newStartChar + 1;
        }

        Log.d(TAG, "最终位置:");
        Log.d(TAG, "  startElem=" + newStartElem + ", startChar=" + newStartChar);
        Log.d(TAG, "  endElem=" + newEndElem + ", endChar=" + newEndChar);

        // 返回新位置（段号与 B 相同）
        return new BookPosition(posB.getStartParagraph(), newStartElem, newStartChar,
                posB.getEndParagraph(), newEndElem, newEndChar);
    }

    /**
     * 便捷方法：根据原 JumpInfo 和新子串 C 生成新的 JumpInfo
     */
    public static JumpInfo createJumpInfoFromRelative(String fullText,
                                                      String subB,
                                                      JumpInfo jumpInfoB,
                                                      String subC,
                                                      String newNote) {
        if (jumpInfoB == null) {
            Log.e(TAG, "createJumpInfoFromRelative: jumpInfoB is null");
            return null;
        }
        BookPosition newPos = calculatePositionWithCalibration(fullText, subB, jumpInfoB.getPosition(), subC);
        if (newPos == null) {
            Log.e(TAG, "createJumpInfoFromRelative: failed to calculate new position");
            return null;
        }
        return new JumpInfo(jumpInfoB.getBookId(), jumpInfoB.getBookType(), newPos, newNote);
    }

    /**
     * 调试方法：打印分词结果
     */
    public static void printTokens(String text) {
        List<String> tokens = tokenize(text);
        Log.d(TAG, "分词结果 (" + tokens.size() + " 个元素):");
        for (int i = 0; i < tokens.size(); i++) {
            Log.d(TAG, "  [" + i + "] \"" + tokens.get(i) + "\" (长度=" + tokens.get(i).length() + ")");
        }
    }
}