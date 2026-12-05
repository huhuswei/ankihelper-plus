package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.appcompat.widget.AppCompatTextView;


import com.mmjang.ankihelper.speech.Grade;
import com.mmjang.ankihelper.speech.PhonemeScore;
import com.mmjang.ankihelper.speech.WordPhonemeScore;

import java.util.ArrayList;
import java.util.List;

/**
 * 音素评分着色视图：每词一行，词前缀按整词声学分着色，
 * 词内每个音素符号用半透明等级色块背景标注（绿=优、黄=中、红=差）。
 * <p>
 * 交互：
 * <ul>
 *   <li>点击单词 → 播放该词的标准发音区间；</li>
 *   <li>按住拖动滑过连续单词 → 高亮选中该段，松手播放整段区间。</li>
 * </ul>
 */
public class PhonemeScoreView extends AppCompatTextView {

    /** 单词点击回调（参数为该词在标准音频中的帧区间，以及是否为目标文本第一个词）。 */
    public interface OnWordClickListener {
        void onWordClick(int startFrame, int endFrame, boolean firstWord);
    }

    /** 滑动选词回调（参数为选中段在标准音频中的帧区间，以及起点是否为目标文本第一个词）。 */
    public interface OnWordRangeSelectedListener {
        void onWordRangeSelected(int startFrame, int endFrame, boolean firstWord);
    }

    private OnWordClickListener mOnWordClickListener;
    private OnWordRangeSelectedListener mOnWordRangeSelectedListener;

    /** 每个可播放词的位置与帧区间（按文本顺序，仅含有音素信息的词）。 */
    private static final class WordInfo {
        final int charStart;
        final int charEnd;
        final int frameStart;
        final int frameEnd;

        WordInfo(int charStart, int charEnd, int frameStart, int frameEnd) {
            this.charStart = charStart;
            this.charEnd = charEnd;
            this.frameStart = frameStart;
            this.frameEnd = frameEnd;
        }
    }

    private List<WordInfo> mWords = new ArrayList<>();
    private final Paint mSelectPaint = new Paint();
    /** 播放中词高亮（标准波形播放时，随播放进度滚动高亮当前词）。 */
    private final Paint mPlayPaint = new Paint();
    private int mHighlightWord = -1;
    private int mTouchSlop;
    /** 滑动选词状态：down/当前词索引、是否进入选择模式。 */
    private float mDownX = -1f;
    private float mDownY = -1f;
    private int mDownWord = -1;
    private int mCurWord = -1;
    private boolean mSelecting = false;
    private int mSelectStart = -1;
    private int mSelectEnd = -1;

    public PhonemeScoreView(Context context) {
        super(context);
        init();
    }

    public PhonemeScoreView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PhonemeScoreView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setMovementMethod(LinkMovementMethod.getInstance());
        // 禁止长按进入系统文本选择（ActionMode）：否则长按可点击单词会触发主题高亮背景，
        // 且只有点击别处才消失。这里只需点击/滑动选词，不需要系统文本选择。
        setLongClickable(false);
        // 点击 ClickableSpan 时 TextView 会用主题的 textColorHighlight 画 pressed 背景
        // （颜色常与波形背景同源），设透明以去掉这个背景。
        setHighlightColor(Color.TRANSPARENT);
        mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        mSelectPaint.setColor(0x40FFC107); // 半透明琥珀色高亮选中段
        mPlayPaint.setColor(0x4064B5F6); // 半透明蓝色高亮播放中的词
    }

    public void setOnWordClickListener(OnWordClickListener listener) {
        mOnWordClickListener = listener;
    }

    public void setOnWordRangeSelectedListener(OnWordRangeSelectedListener listener) {
        mOnWordRangeSelectedListener = listener;
    }

    /**
     * 填充逐词逐音素评分：每词一行，词前缀按整词分着色，
     * 词内每个音素以「符号 分数」块形式显示（背景按等级着色：绿/黄/红）。
     * 没有音素的词显示 "(—)"。
     */
    public void setWordPhonemeScores(List<WordPhonemeScore> words) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        mWords = new ArrayList<>();
        if (words != null) {
            for (int i = 0; i < words.size(); i++) {
                WordPhonemeScore w = words.get(i);
                int wordStart = sb.length();
                sb.append(w.word);
                recordWord(w, wordStart, sb.length());
                appendWordSpan(sb, w, wordColor(w.acousticScore),
                        wordStart, wordStart + w.word.length(), i == 0);
                if (w.hasPhonemes && w.scores != null && !w.scores.isEmpty()) {
                    sb.append(' ');
                    // 所有发音组：每组音素+分数色块，组间逗号分隔
                    List<List<PhonemeScore>> sets = (w.scoreSets != null && !w.scoreSets.isEmpty())
                            ? w.scoreSets : null;
                    if (sets != null) {
                        for (int gi = 0; gi < sets.size(); gi++) {
                            if (gi > 0) {
                                sb.append(", ");
                            }
                            appendScoreSet(sb, sets.get(gi));
                        }
                    } else {
                        appendScoreSet(sb, w.scores);
                    }
                } else {
                    sb.append("  (—) ");
                }
                sb.append('\n');
            }
        }
        // 去掉最后一个换行
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) == '\n') {
            sb.delete(sb.length() - 1, sb.length());
        }
        clearSelection();
        setText(sb);
    }

    /** 追加一组音素的「符号 分数」色块。 */
    private void appendScoreSet(SpannableStringBuilder sb, List<PhonemeScore> set) {
        if (set == null) {
            return;
        }
        for (PhonemeScore ps : set) {
            int start = sb.length();
            sb.append(ps.phoneme.symbol).append(' ').append(String.valueOf(ps.score));
            sb.setSpan(new BackgroundColorSpan(gradeColor(ps.grade)),
                    start, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append(' ');
        }
    }

    /**
     * 例句评分：显示完整例句（含标点/数字等不发音符号），
     * 已匹配到音素信息的词按整词声学分着色并支持点击/滑动；未匹配的符号保持默认黑色。
     *
     * @param sentence 完整例句文本（调用方先清理 HTML）
     * @param words    PhonemeLookup 解析出的逐词音素（按句子词序）
     */
    public void setSentenceColored(String sentence, List<WordPhonemeScore> words) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        mWords = new ArrayList<>();
        if (sentence != null && words != null) {
            String[] tokens = sentence.trim().split("\\s+");
            int wi = 0; // 下一个待匹配的 word 索引
            int matchedCount = 0;
            for (int ti = 0; ti < tokens.length; ti++) {
                if (ti > 0) {
                    sb.append(' ');
                }
                int tokenStart = sb.length();
                String token = tokens[ti];
                sb.append(token);
                WordPhonemeScore matched = null;
                if (wi < words.size()) {
                    String tt = cleanTokenForMatch(token);
                    if (!tt.isEmpty() && tt.equals(cleanTokenForMatch(words.get(wi).word))) {
                        matched = words.get(wi);
                        wi++;
                    }
                }
                if (matched != null && matched.scores != null && !matched.scores.isEmpty()) {
                    // span 只覆盖 token 的字母部分，首尾的标点/符号保持默认色
                    int letterStart = tokenStart + leadingNonLetterCount(token);
                    int letterEnd = tokenStart + token.length() - trailingNonLetterCount(token);
                    if (letterEnd > letterStart) {
                        // 已读词按评分着色；未读词保持黑色，但都支持点击朗读
                        int color = matched.userRead ? wordColor(matched.acousticScore) : 0xFF000000;
                        appendWordSpan(sb, matched, color, letterStart, letterEnd, matchedCount == 0);
                        recordWord(matched, letterStart, letterEnd);
                        matchedCount++;
                    }
                }
            }
        }
        clearSelection();
        setText(sb);
    }

    /**
     * 中文等无空格语言的逐字/逐单元着色：按文本顺序在句子中定位每个评分单元
     * （跳过中间标点/空格），已读单元按得分着色并支持点击，未读保持黑色。
     *
     * @param sentence 完整句子（含标点）
     * @param units    PhonemeLookup 按字切分出的评分单元（与句子中文字顺序一致）
     */
    public void setUnitsColored(String sentence, List<WordPhonemeScore> units) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        mWords = new ArrayList<>();
        if (sentence != null && units != null) {
            int from = 0;
            int matchedCount = 0;
            for (int wi = 0; wi < units.size(); wi++) {
                WordPhonemeScore u = units.get(wi);
                String token = u == null ? null : u.word;
                if (token == null || token.isEmpty()) {
                    continue;
                }
                int start = indexOfUnit(sentence, token, from);
                if (start < 0) {
                    continue; // 该单元在句子中找不到（如被清理的字符），跳过
                }
                int end = start + token.length();
                // 先把 start 之前的未匹配片段（标点/空格）原样加入
                sb.append(sentence, from, start);
                int wordStart = sb.length();
                sb.append(sentence, start, end);
                if (u.scores != null && !u.scores.isEmpty()) {
                    int color = u.userRead ? wordColor(u.acousticScore) : 0xFF000000;
                    appendWordSpan(sb, u, color, wordStart, sb.length(), matchedCount == 0);
                    recordWord(u, wordStart, sb.length());
                    matchedCount++;
                }
                from = end;
            }
            if (from < sentence.length()) {
                sb.append(sentence, from, sentence.length());
            }
        }
        clearSelection();
        setText(sb);
    }

    /** 从 from 起查找 token 首次出现的位置；找不到返回 -1。 */
    private static int indexOfUnit(String s, String token, int from) {
        if (s == null || token == null || from < 0 || from >= s.length()) {
            return -1;
        }
        if (token.length() == 1) {
            for (int i = from; i < s.length(); i++) {
                if (s.charAt(i) == token.charAt(0)) {
                    return i;
                }
            }
            return -1;
        }
        for (int i = from; i <= s.length() - token.length(); i++) {
            if (s.regionMatches(i, token, 0, token.length())) {
                return i;
            }
        }
        return -1;
    }

    /** 归一化 token 用于与 PhonemeLookup 输出词匹配（与 cleanToken 一致）。 */
    private static String cleanTokenForMatch(String s) {
        if (s == null) {
            return "";
        }
        return s.trim().replaceAll("[^a-zA-Z'\\-]", "").toLowerCase();
    }

    /** token 开头非字母字符数（数字/引号/括号等）。 */
    private static int leadingNonLetterCount(String s) {
        int n = 0;
        while (n < s.length() && !isLetterChar(s.charAt(n))) {
            n++;
        }
        return n;
    }

    /** token 末尾非字母字符数。 */
    private static int trailingNonLetterCount(String s) {
        int n = 0;
        while (n < s.length() && !isLetterChar(s.charAt(s.length() - 1 - n))) {
            n++;
        }
        return n;
    }

    private static boolean isLetterChar(char c) {
        return Character.isLetter(c) || c == '\'' || c == '-';
    }

    /** 记录一个词的位置与帧区间（仅含音素信息的词参与点击/滑动选词）。 */
    private void recordWord(WordPhonemeScore w, int charStart, int charEnd) {
        if (w.scores != null && !w.scores.isEmpty()) {
            int fs = w.scores.get(0).startFrameStd;
            int fe = w.scores.get(w.scores.size() - 1).endFrameStd;
            mWords.add(new WordInfo(charStart, charEnd, fs, fe));
        }
    }

    /** 单词 span：有可点击监听且能取得词帧区间时用可点击 span，否则仅着色。 */
    private void appendWordSpan(SpannableStringBuilder sb, WordPhonemeScore w, int color,
                                int start, int end, boolean firstWord) {
        if (mOnWordClickListener != null && w.scores != null && !w.scores.isEmpty()) {
            int fs = w.scores.get(0).startFrameStd;
            int fe = w.scores.get(w.scores.size() - 1).endFrameStd;
            sb.setSpan(new WordClickSpan(color, fs, fe, firstWord), start, end,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else {
            sb.setSpan(new ForegroundColorSpan(color), start, end,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    /** 可点击的单词 span：保留原色，点击回调该词在标准音频中的帧区间。 */
    private class WordClickSpan extends ClickableSpan {
        final int color;
        final int startFrame;
        final int endFrame;
        final boolean firstWord;

        WordClickSpan(int color, int startFrame, int endFrame, boolean firstWord) {
            this.color = color;
            this.startFrame = startFrame;
            this.endFrame = endFrame;
            this.firstWord = firstWord;
        }

        @Override
        public void onClick(View widget) {
            if (mOnWordClickListener != null) {
                mOnWordClickListener.onWordClick(startFrame, endFrame, firstWord);
            }
        }

        @Override
        public void updateDrawState(TextPaint ds) {
            super.updateDrawState(ds);
            ds.setColor(color);
            ds.setUnderlineText(false);
        }
    }

    // ---------------- 滑动选词交互 ----------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = event.getX();
                mDownY = event.getY();
                mDownWord = -1;
                mCurWord = -1;
                mSelecting = false;
                return super.onTouchEvent(event);
            case MotionEvent.ACTION_MOVE:
                if (!mSelecting && mDownX >= 0f
                        && (Math.abs(event.getX() - mDownX) > mTouchSlop
                        || Math.abs(event.getY() - mDownY) > mTouchSlop)) {
                    // 位移超过阈值：进入滑动选词模式，不再交给点击 span
                    mSelecting = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    mDownWord = wordAt(mDownX, mDownY);
                    mCurWord = mDownWord;
                    updateSelection(event.getX(), event.getY());
                } else if (mSelecting) {
                    updateSelection(event.getX(), event.getY());
                }
                return mSelecting || super.onTouchEvent(event);
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (mSelecting) {
                    int s = Math.min(mDownWord, mCurWord);
                    int e = Math.max(mDownWord, mCurWord);
                    if (s >= 0 && e >= 0 && mOnWordRangeSelectedListener != null
                            && s < mWords.size() && e < mWords.size()) {
                        WordInfo ws = mWords.get(s);
                        WordInfo we = mWords.get(e);
                        if (ws.frameStart >= 0 && we.frameEnd >= 0) {
                            mOnWordRangeSelectedListener.onWordRangeSelected(
                                    ws.frameStart, we.frameEnd, s == 0);
                        }
                    }
                    clearSelection();
                    mSelecting = false;
                    mDownX = -1f;
                    return true;
                }
                mDownX = -1f;
                return super.onTouchEvent(event);
        }
        return super.onTouchEvent(event);
    }

    /** 更新选中范围并重绘高亮。 */
    private void updateSelection(float x, float y) {
        int w = wordAt(x, y);
        if (w >= 0) {
            mCurWord = w;
            mSelectStart = Math.min(mDownWord, mCurWord);
            mSelectEnd = Math.max(mDownWord, mCurWord);
            invalidate();
        }
    }

    /** 找到坐标 (x, y) 所在的词索引；落在词间隙时取最近的词；无词返回 -1。 */
    private int wordAt(float x, float y) {
        Layout layout = getLayout();
        if (layout == null || mWords.isEmpty()) {
            return -1;
        }
        int line = layout.getLineForVertical((int) y);
        int offset = layout.getOffsetForHorizontal(line, x);
        int best = -1;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < mWords.size(); i++) {
            WordInfo w = mWords.get(i);
            if (w.charEnd <= w.charStart) {
                continue;
            }
            if (offset >= w.charStart && offset < w.charEnd) {
                return i;
            }
            int dist = offset < w.charStart ? w.charStart - offset : offset - (w.charEnd - 1);
            if (dist < bestDist) {
                bestDist = dist;
                best = i;
            }
        }
        return best;
    }

    private void clearSelection() {
        if (mSelectStart >= 0 || mSelectEnd >= 0) {
            mSelectStart = -1;
            mSelectEnd = -1;
            invalidate();
        }
    }

    /**
     * 根据标准音频播放帧（10ms/帧）高亮当前播放的单词；无词覆盖该帧时不高亮。
     * 传 -1 可清除。
     */
    public void setPlaybackFrame(int stdFrame) {
        int word = -1;
        if (stdFrame >= 0 && mWords != null) {
            for (int i = 0; i < mWords.size(); i++) {
                WordInfo w = mWords.get(i);
                if (stdFrame >= w.frameStart && stdFrame <= w.frameEnd) {
                    word = i;
                    break;
                }
            }
        }
        if (mHighlightWord != word) {
            mHighlightWord = word;
            invalidate();
        }
    }

    /** 清除播放中词高亮。 */
    public void clearPlaybackHighlight() {
        if (mHighlightWord >= 0) {
            mHighlightWord = -1;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // 先画高亮背景（文字下层，避免盖住音素色块与文字）
        Layout layout = getLayout();
        if (layout != null && !mWords.isEmpty()) {
            if (mHighlightWord >= 0 && mHighlightWord < mWords.size()) {
                drawWordBackground(canvas, layout, mHighlightWord, mPlayPaint);
            }
            if (mSelectStart >= 0 && mSelectEnd >= 0) {
                for (int i = mSelectStart; i <= mSelectEnd && i < mWords.size(); i++) {
                    drawWordBackground(canvas, layout, i, mSelectPaint);
                }
            }
        }
        super.onDraw(canvas);
    }

    /** 画一个词的整行/跨行背景（播放高亮与滑动选中共用）。 */
    private void drawWordBackground(Canvas canvas, Layout layout, int wordIndex, Paint paint) {
        WordInfo w = mWords.get(wordIndex);
        if (w.charEnd <= w.charStart) {
            return;
        }
        int leftPad = getTotalPaddingLeft();
        int topPad = getTotalPaddingTop();
        int lineStart = layout.getLineForOffset(w.charStart);
        int lineEnd = layout.getLineForOffset(w.charEnd - 1);
        for (int line = lineStart; line <= lineEnd; line++) {
            float left = layout.getPrimaryHorizontal(
                    line == lineStart ? w.charStart : layout.getLineStart(line));
            float right = layout.getPrimaryHorizontal(
                    line == lineEnd ? w.charEnd : layout.getLineEnd(line));
            float top = layout.getLineTop(line) + topPad;
            float bottom = layout.getLineBottom(line) + topPad;
            if (right > left) {
                canvas.drawRect(left + leftPad, top, right + leftPad, bottom, paint);
            }
        }
    }

    /** 整词声学分文本色。 */
    private static int wordColor(int score) {
        if (score >= 80) {
            return 0xFF2E7D32;
        }
        if (score >= 60) {
            return 0xFFF57F17;
        }
        return 0xFFC62828;
    }

    /** 音素等级色块（半透明背景）。 */
    private static int gradeColor(Grade grade) {
        switch (grade) {
            case GOOD:
                return 0x334CAF50;
            case MID:
                return 0x33FFB300;
            default:
                return 0x33E53935;
        }
    }
}
