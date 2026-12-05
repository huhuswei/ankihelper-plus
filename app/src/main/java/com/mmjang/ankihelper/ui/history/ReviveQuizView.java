package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.qizhuo.framework.base.ReviveQuizBridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.html.HtmlPlugin;

/**
 * 失血/死亡中断后的单词测验（弹出在模拟器之上，游戏保持暂停）。
 *
 * <p>复用与「单词测试」完全相同的答题界面布局（{@code quiz_take_layout}）与抽题算法、
 * 测试模式、朗读、听力默写、HTML/Markdown 渲染、答后自动下一题。全对才回血/复活，答错重新测验直到全对。</p>
 */
public class ReviveQuizView extends LinearLayout {

    private static final int OPTION_COUNT = 4;

    private static final int MODE_WORD_TO_MEANING = 0;
    private static final int MODE_MEANING_TO_WORD = 1;
    private static final int MODE_SENTENCE_TO_MEANING = 2;
    private static final int MODE_LISTENING_SPELL = 3;
    private static final int MODE_CLOZE = 4;

    private static final String SETTINGS_AUTO_READ_W2M = "quiz_auto_read_w2m";
    private static final String SETTINGS_AUTO_READ_S2M = "quiz_auto_read_s2m";

    private static final int COLOR_CORRECT = Color.parseColor("#66BB6A");
    private static final int COLOR_WRONG = Color.parseColor("#E57373");

    private final int mEvent;
    private final ReviveQuizBridge.QuizCallback mCallback;
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private TextView mTvProgress;
    private TextView mTvPrompt;
    private TextView mTvDefinition;
    private LinearLayout mOptionsLayout;
    private final Button[] mOptionButtons = new Button[OPTION_COUNT];
    private EditText mEtAnswer;
    private Button mBtnSubmit;
    private Button mBtnReplay;
    private Button mBtnNext;
    private Button mBtnExit;

    private TtsSpeaker mTts;
    private final Runnable mAutoNextRunnable = new Runnable() {
        @Override
        public void run() {
            nextQuestion();
        }
    };

    private List<WordEntry> mWordList = new ArrayList<>();
    private List<QuizQuestion> mQuestions = new ArrayList<>();
    private int mMode = MODE_WORD_TO_MEANING;
    private int mCurrentIndex = 0;
    private int mQuestionCount = Settings.QUIZ_QUESTION_COUNT_MIN;
    private boolean mAnswered = false;
    private boolean mFinished = false;

    private static class WordEntry {
        final String word;
        final String definition;
        final String sentence;
        final String translation;

        WordEntry(String word, String definition, String sentence, String translation) {
            this.word = word;
            this.definition = definition;
            this.sentence = sentence;
            this.translation = translation;
        }
    }

    private static class QuizQuestion {
        final String word;
        final String sentence;
        final String definition;
        final String translation;
        final CharSequence prompt;
        final String[] options;
        final int correctIndex;

        QuizQuestion(String word, String sentence, String definition, String translation,
                     CharSequence prompt, String[] options, int correctIndex) {
            this.word = word;
            this.sentence = sentence;
            this.definition = definition;
            this.translation = translation;
            this.prompt = prompt;
            this.options = options;
            this.correctIndex = correctIndex;
        }
    }

    /** 注册测验视图提供者（进程内静态，供模拟器调用）。 */
    public static void register() {
        ReviveQuizBridge.setQuizViewProvider((context, event, callback) -> {
            android.widget.ScrollView sv = new android.widget.ScrollView(context);
            sv.setFillViewport(true);
            sv.addView(new ReviveQuizView(context, event, callback));
            return sv;
        });
    }

    public ReviveQuizView(Context context, int event, ReviveQuizBridge.QuizCallback callback) {
        super(context);
        mEvent = event;
        mCallback = callback;
        mMode = Settings.getInstance(context).getQuizMode();
        mQuestionCount = Settings.getInstance(context).getQuizQuestionCount();
        mTts = new TtsSpeaker(context);

        inflate(context, R.layout.quiz_take_layout, this);

        mTvProgress = findViewById(R.id.tv_quiz_progress);
        mTvPrompt = findViewById(R.id.tv_quiz_prompt);
        mTvDefinition = findViewById(R.id.tv_quiz_definition);
        mOptionsLayout = findViewById(R.id.quiz_options_layout);
        mOptionButtons[0] = findViewById(R.id.opt_0);
        mOptionButtons[1] = findViewById(R.id.opt_1);
        mOptionButtons[2] = findViewById(R.id.opt_2);
        mOptionButtons[3] = findViewById(R.id.opt_3);
        mEtAnswer = findViewById(R.id.et_quiz_answer);
        mBtnSubmit = findViewById(R.id.btn_quiz_submit);
        mBtnReplay = findViewById(R.id.btn_quiz_replay);
        mBtnNext = findViewById(R.id.btn_quiz_next);
        mBtnExit = findViewById(R.id.btn_quiz_exit);

        // 游戏场景：退出按钮退出游戏
        mBtnExit.setText(R.string.quiz_revive_exit_game);
        mBtnExit.setOnClickListener(v -> {
            if (mCallback != null) {
                mCallback.onQuizExit();
            }
        });

        mBtnNext.setOnClickListener(v -> {
            mHandler.removeCallbacks(mAutoNextRunnable);
            nextQuestion();
        });
        mBtnSubmit.setOnClickListener(v -> onSubmit());
        mBtnReplay.setOnClickListener(v -> {
            if (!mQuestions.isEmpty()) {
                speakWord(getReplayText(mQuestions.get(mCurrentIndex)));
            }
        });
        mBtnReplay.setOnLongClickListener(v -> {
            if (!mQuestions.isEmpty()) {
                showVoicePicker(getReplayText(mQuestions.get(mCurrentIndex)));
            }
            return true;
        });
        for (int i = 0; i < OPTION_COUNT; i++) {
            final int index = i;
            mOptionButtons[i].setOnClickListener(v -> onOptionClick(index));
        }

        applyDarkTheme(com.mmjang.ankihelper.util.DarkModeUtils.isDarkMode(context));

        loadWords();
    }

    /** 暗黑/日间模式适配（游戏测验对话框跟随应用的暗黑设置）。 */
    private void applyDarkTheme(boolean dark) {
        int bg = dark ? 0xFF252526 : 0xFFFFFFFF;
        int text = dark ? 0xFFEEEEEE : 0xFF212121;
        int secondary = dark ? 0xFFBBBBBB : 0xFF727272;
        int fieldBg = dark ? 0xFF3A3A3C : 0xFFF5F5F5;

        setBackgroundColor(bg);
        mTvProgress.setTextColor(secondary);
        mTvPrompt.setTextColor(text);
        mTvDefinition.setTextColor(dark ? 0xFFDDDDDD : 0xFF212121);
        mEtAnswer.setTextColor(text);
        mEtAnswer.setHintTextColor(secondary);
        mEtAnswer.setBackgroundColor(fieldBg);

        for (Button b : mOptionButtons) {
            b.setTextColor(text);
            b.setBackgroundColor(fieldBg);
        }
        mBtnNext.setTextColor(dark ? 0xFFEEEEEE : 0xFF212121);
        mBtnSubmit.setTextColor(dark ? 0xFFEEEEEE : 0xFF212121);
        mBtnReplay.setTextColor(dark ? 0xFFEEEEEE : 0xFF212121);
        mBtnExit.setTextColor(secondary);
        if (dark) {
            mBtnNext.setBackgroundColor(fieldBg);
            mBtnSubmit.setBackgroundColor(fieldBg);
            mBtnReplay.setBackgroundColor(fieldBg);
        }
    }

    // ==================== 数据加载 ====================

    private void loadWords() {
        mTvProgress.setVisibility(View.VISIBLE);
        mTvProgress.setText(R.string.quiz_revive_loading);
        new Thread(() -> {
            List<WordEntry> entries = new ArrayList<>();
            try {
                List<HistoryPOJO> list = ExternalDatabase.getInstance().getWordLookupHistory();
                Map<String, long[]> reviews = ExternalDatabase.getInstance().getAllWordReviews();
                Set<String> seen = new HashSet<>();
                for (HistoryPOJO h : list) {
                    String word = h.getWord();
                    long[] r = reviews.get(word);
                    boolean useAi = r == null || r.length <= 2 || r[2] == 1;
                    String def;
                    if (useAi && !TextUtils.isEmpty(h.getAiDefinition())) {
                        def = h.getAiDefinition();
                    } else {
                        def = h.getDefinition();
                    }
                    def = cleanDefinition(def);
                    if (word == null || word.isEmpty() || def == null || def.isEmpty()) {
                        continue;
                    }
                    if (seen.add(word)) {
                        entries.add(new WordEntry(word, def, h.getSentence(), h.getTranslation()));
                    }
                }
            } catch (Exception ignored) {
            }
            if (entries.isEmpty()) {
                entries = fallbackWords();
            }
            final List<WordEntry> finalEntries = entries;
            mHandler.post(() -> {
                mWordList = finalEntries;
                mQuestions = buildQuestions();
                if (mQuestions.isEmpty()) {
                    Toast.makeText(getContext(), R.string.quiz_revive_no_words, Toast.LENGTH_LONG).show();
                    if (mCallback != null) {
                        mCallback.onQuizExit();
                    }
                    return;
                }
                showQuestion();
            });
        }).start();
    }

    // ==================== 出题（与单词测试一致） ====================

    private List<QuizQuestion> buildQuestions() {
        List<WordEntry> fullPool = new ArrayList<>(mWordList);
        if (mMode == MODE_SENTENCE_TO_MEANING || mMode == MODE_CLOZE) {
            fullPool.removeIf(e -> TextUtils.isEmpty(e.sentence));
        }
        List<WordEntry> ordered = orderByForgettingCurve(fullPool);
        int count = Math.min(ordered.size(), mQuestionCount);
        List<QuizQuestion> questions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            WordEntry target = ordered.get(i);
            if (mMode == MODE_LISTENING_SPELL) {
                questions.add(new QuizQuestion(target.word, target.sentence, target.definition, target.translation,
                        getContext().getString(R.string.str_quiz_listen_hint), new String[0], -1));
            } else if (mMode == MODE_CLOZE) {
                questions.add(buildClozeQuestion(target, fullPool));
            } else {
                questions.add(buildQuestion(target, mMode, fullPool));
            }
        }
        return questions;
    }

    private QuizQuestion buildQuestion(WordEntry target, int mode, List<WordEntry> pool) {
        List<WordEntry> distractors = new ArrayList<>();
        for (WordEntry e : pool) {
            if (!e.word.equals(target.word)) {
                distractors.add(e);
            }
        }
        Collections.shuffle(distractors);
        List<WordEntry> optionEntries = new ArrayList<>();
        optionEntries.add(target);
        for (int i = 0; i < Math.min(OPTION_COUNT - 1, distractors.size()); i++) {
            optionEntries.add(distractors.get(i));
        }
        Collections.shuffle(optionEntries);
        int correctIndex = optionEntries.indexOf(target);
        String[] options = new String[optionEntries.size()];
        for (int i = 0; i < optionEntries.size(); i++) {
            if (mode == MODE_MEANING_TO_WORD) {
                options[i] = optionEntries.get(i).word;
            } else {
                options[i] = optionEntries.get(i).definition;
            }
        }
        CharSequence prompt;
        if (mode == MODE_SENTENCE_TO_MEANING) {
            prompt = boldWordInSentence(target.sentence, target.word);
        } else if (mode == MODE_MEANING_TO_WORD) {
            prompt = target.definition;
        } else {
            prompt = target.word;
        }
        return new QuizQuestion(target.word, target.sentence, target.definition, target.translation,
                prompt, options, correctIndex);
    }

    private QuizQuestion buildClozeQuestion(WordEntry target, List<WordEntry> pool) {
        List<WordEntry> distractors = new ArrayList<>();
        for (WordEntry e : pool) {
            if (!e.word.equals(target.word)) {
                distractors.add(e);
            }
        }
        Collections.shuffle(distractors);
        List<WordEntry> optionEntries = new ArrayList<>();
        optionEntries.add(target);
        for (int i = 0; i < Math.min(OPTION_COUNT - 1, distractors.size()); i++) {
            optionEntries.add(distractors.get(i));
        }
        Collections.shuffle(optionEntries);
        int correctIndex = optionEntries.indexOf(target);
        String[] options = new String[optionEntries.size()];
        for (int i = 0; i < optionEntries.size(); i++) {
            options[i] = optionEntries.get(i).word;
        }
        return new QuizQuestion(target.word, target.sentence, target.definition, target.translation,
                makeClozePrompt(target.sentence, target.word), options, correctIndex);
    }

    private CharSequence makeClozePrompt(String sentence, String word) {
        if (sentence == null || word == null || word.isEmpty()) {
            return sentence == null ? "" : sentence;
        }
        int idx = sentence.toLowerCase(Locale.getDefault())
                .indexOf(word.toLowerCase(Locale.getDefault()));
        if (idx < 0) {
            return sentence;
        }
        return sentence.substring(0, idx) + "________" + sentence.substring(idx + word.length());
    }

    private CharSequence boldWordInSentence(String sentence, String word) {
        if (sentence == null) {
            return "";
        }
        SpannableString ss = new SpannableString(sentence);
        if (word != null && !word.isEmpty()) {
            int idx = sentence.toLowerCase(Locale.getDefault())
                    .indexOf(word.toLowerCase(Locale.getDefault()));
            if (idx >= 0) {
                ss.setSpan(new StyleSpan(Typeface.BOLD), idx, idx + word.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return ss;
    }

    /** 抽题紧迫值排序（与单词测试一致）。 */
    private List<WordEntry> orderByForgettingCurve(List<WordEntry> pool) {
        Map<String, long[]> reviews = ExternalDatabase.getInstance().getAllWordReviews();
        long now = System.currentTimeMillis();
        List<WordEntry> ordered = new ArrayList<>(pool);
        ordered.sort((a, b) -> Double.compare(
                urgencyOf(b, reviews, now), urgencyOf(a, reviews, now)));
        return ordered;
    }

    private double urgencyOf(WordEntry e, Map<String, long[]> reviews, long now) {
        long[] r = reviews.get(e.word);
        int stage = r != null ? (int) r[0] : 0;
        long last = r != null ? r[1] : 0;
        int count = r != null ? (int) r[3] : 0;
        int intervalDays = RetentionModel.intervalDays(stage);
        long nextReview;
        if (last > 0) {
            nextReview = last + (long) intervalDays * RetentionModel.DAY_MILLIS;
        } else {
            nextReview = now;
        }
        double halflifeMs = Math.max(intervalDays, 1) * (double) RetentionModel.DAY_MILLIS;
        double urgency = (now - nextReview) / halflifeMs;
        if (count < RetentionModel.EXPLICIT_THRESHOLD) {
            urgency += 0.5;
        }
        return urgency;
    }

    // ==================== 展示题目（与单词测试一致） ====================

    private boolean isTypingMode() {
        return mMode == MODE_LISTENING_SPELL;
    }

    private void showQuestion() {
        if (mQuestions.isEmpty()) {
            return;
        }
        QuizQuestion q = mQuestions.get(mCurrentIndex);
        mTvProgress.setVisibility(View.VISIBLE);
        mTvProgress.setText(getContext().getString(R.string.str_quiz_progress,
                mCurrentIndex + 1, mQuestions.size()));
        mTvDefinition.setVisibility(View.GONE);
        mTvPrompt.setVisibility(View.VISIBLE);
        mBtnExit.setVisibility(View.VISIBLE);
        mAnswered = false;
        boolean last = mCurrentIndex == mQuestions.size() - 1;
        mBtnNext.setText(last ? R.string.str_quiz_show_result : R.string.str_quiz_next);
        mBtnNext.setVisibility(View.GONE);
        mBtnSubmit.setVisibility(View.GONE);

        setPromptText(mTvPrompt, q.prompt);
        mTvPrompt.setGravity(mMode == MODE_WORD_TO_MEANING ? Gravity.CENTER : Gravity.START);

        if (isTypingMode()) {
            mOptionsLayout.setVisibility(View.GONE);
            mEtAnswer.setVisibility(View.VISIBLE);
            mEtAnswer.setEnabled(true);
            mEtAnswer.setText("");
            mBtnSubmit.setVisibility(View.VISIBLE);
            mEtAnswer.requestFocus();
            mEtAnswer.post(() -> {
                InputMethodManager imm = (InputMethodManager) getContext()
                        .getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(mEtAnswer, InputMethodManager.SHOW_IMPLICIT);
                }
            });
        } else {
            mEtAnswer.setVisibility(View.GONE);
            mOptionsLayout.setVisibility(View.VISIBLE);
            for (int i = 0; i < mOptionButtons.length; i++) {
                if (i < q.options.length) {
                    mOptionButtons[i].setVisibility(View.VISIBLE);
                    setRichText(mOptionButtons[i], q.options[i]);
                    mOptionButtons[i].setEnabled(true);
                    mOptionButtons[i].setBackgroundTintList(null);
                } else {
                    mOptionButtons[i].setVisibility(View.GONE);
                }
            }
        }
        mBtnReplay.setVisibility(isReplayableMode() ? View.VISIBLE : View.GONE);

        if (mMode == MODE_LISTENING_SPELL) {
            speakWord(q.word);
        } else if (mMode == MODE_WORD_TO_MEANING
                && Settings.getInstance(getContext()).get(SETTINGS_AUTO_READ_W2M, false)) {
            speakWord(q.word);
        } else if (mMode == MODE_SENTENCE_TO_MEANING
                && Settings.getInstance(getContext()).get(SETTINGS_AUTO_READ_S2M, false)) {
            speakWord(q.sentence);
        }
    }

    private boolean isReplayableMode() {
        return mMode == MODE_WORD_TO_MEANING || mMode == MODE_SENTENCE_TO_MEANING
                || mMode == MODE_LISTENING_SPELL;
    }

    private String getReplayText(QuizQuestion q) {
        if (mMode == MODE_SENTENCE_TO_MEANING) {
            return q.sentence;
        }
        return q.word;
    }

    // ==================== 作答（与单词测试一致） ====================

    private void onOptionClick(int index) {
        if (mAnswered || mQuestions.isEmpty()) {
            return;
        }
        mAnswered = true;
        QuizQuestion q = mQuestions.get(mCurrentIndex);
        boolean correct = index == q.correctIndex;
        if (!correct) {
            appendWrongQuestion(q);   // 答错：临时追加到队尾，直到答对为止
        }
        recordReview(q.word, correct);
        for (int i = 0; i < q.options.length; i++) {
            if (i == q.correctIndex) {
                mOptionButtons[i].setBackgroundTintList(ColorStateList.valueOf(COLOR_CORRECT));
            } else if (i == index) {
                mOptionButtons[i].setBackgroundTintList(ColorStateList.valueOf(COLOR_WRONG));
            }
        }
        if ((mMode == MODE_SENTENCE_TO_MEANING || mMode == MODE_CLOZE)
                && !TextUtils.isEmpty(q.translation)) {
            setRichText(mTvDefinition, q.translation);
            mTvDefinition.setVisibility(View.VISIBLE);
        }
        mBtnNext.setVisibility(View.VISIBLE);
        scheduleAutoNext();
    }

    private void onSubmit() {
        if (mAnswered || mQuestions.isEmpty()) {
            return;
        }
        mAnswered = true;
        QuizQuestion q = mQuestions.get(mCurrentIndex);
        String answer = mEtAnswer.getText().toString().trim();
        boolean correct = answer.equalsIgnoreCase(q.word);
        if (!correct) {
            appendWrongQuestion(q);   // 答错：临时追加到队尾，直到答对为止
        }
        recordReview(q.word, correct);
        mEtAnswer.setEnabled(false);
        mEtAnswer.setText(highlightSpellingDiff(answer, q.word));
        if (!TextUtils.isEmpty(q.definition)) {
            setRichText(mTvDefinition, q.definition);
            mTvDefinition.setVisibility(View.VISIBLE);
        }
        mBtnSubmit.setVisibility(View.GONE);
        mBtnNext.setVisibility(View.VISIBLE);
        scheduleAutoNext();
    }

    private CharSequence highlightSpellingDiff(String input, String correct) {
        SpannableString ss = new SpannableString(correct);
        int minLen = Math.min(input.length(), correct.length());
        for (int i = 0; i < minLen; i++) {
            boolean match = Character.toLowerCase(input.charAt(i))
                    == Character.toLowerCase(correct.charAt(i));
            ss.setSpan(new ForegroundColorSpan(match ? COLOR_CORRECT : COLOR_WRONG),
                    i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (correct.length() > minLen) {
            ss.setSpan(new ForegroundColorSpan(COLOR_WRONG),
                    minLen, correct.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return ss;
    }

    /**
     * 记录本次答题（与单词测试一致）：累计次数 +1、答对次数 +1；
     * stage 答对 +1（间隔拉长），答错重置为 0。复习前按旧状态计算留存率写入 lastretention。
     */
    private void recordReview(String word, boolean correct) {
        if (word == null || word.isEmpty()) {
            return;
        }
        ExternalDatabase db = ExternalDatabase.getInstance();
        int oldStage = db.getWordReviewStage(word);
        long oldLast = db.getWordReviewLastReview(word);
        int oldCount = db.getWordReviewCount(word);
        int oldSuccess = db.getWordReviewSuccessCount(word);
        long now = System.currentTimeMillis();
        int lastRetention = -1; // -1 表示无「上次留存率」（首次复习）
        if (oldCount > 0) {
            double ret = RetentionModel.retention(oldStage, oldLast, oldCount, oldSuccess, now);
            lastRetention = (int) Math.round(ret * 100);
        }
        int stage;
        if (correct) {
            stage = Math.min(oldStage + 1, RetentionModel.MAX_STAGE);
        } else {
            stage = 0;
        }
        db.upsertWordReview(word, stage, now, oldCount + 1,
                oldSuccess + (correct ? 1 : 0), lastRetention);
    }

    private void scheduleAutoNext() {
        mHandler.removeCallbacks(mAutoNextRunnable);
        Settings s = Settings.getInstance(getContext());
        if (s.getQuizAutoNext()) {
            mHandler.postDelayed(mAutoNextRunnable,
                    s.getQuizAutoNextDelaySeconds() * 1000L);
        }
    }

    private void nextQuestion() {
        if (mCurrentIndex < mQuestions.size() - 1) {
            mCurrentIndex++;
            showQuestion();
        } else {
            finishQuiz();
        }
    }

    // ==================== 结束：所有题（含错题）都答对才通过 ====================

    private void finishQuiz() {
        // 走到这里说明最后一题已答对，且错题都已被追加重答并答对
        mFinished = true;
        if (mCallback != null) {
            mCallback.onQuizSuccess();
        }
    }

    /** 答错的题临时追加到队尾（选项打乱），直到答对为止。 */
    private void appendWrongQuestion(QuizQuestion q) {
        if (mMode == MODE_LISTENING_SPELL) {
            mQuestions.add(new QuizQuestion(q.word, q.sentence, q.definition, q.translation,
                    q.prompt, new String[0], -1));
            return;
        }
        List<String> optList = new ArrayList<>(java.util.Arrays.asList(q.options));
        Collections.shuffle(optList);
        String correctText = q.options[q.correctIndex];
        int correctIndex = 0;
        for (int i = 0; i < optList.size(); i++) {
            if (optList.get(i).equals(correctText)) {
                correctIndex = i;
                break;
            }
        }
        mQuestions.add(new QuizQuestion(q.word, q.sentence, q.definition, q.translation,
                q.prompt, optList.toArray(new String[0]), correctIndex));
    }

    // ==================== 朗读 ====================

    private void speakWord(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        mTts.speak(text);
    }

    /** 长按朗读：弹出该语言的语音选择对话框（复用公共组件），勾选试听、不自动退出。 */
    private void showVoicePicker(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        String lang = TtsSpeaker.detectLanguage(text);
        List<android.speech.tts.Voice> candidates = mTts.getVoicesForLanguage(lang);
        if (candidates.isEmpty()) {
            Toast.makeText(getContext(), R.string.str_no_available_voice, Toast.LENGTH_SHORT).show();
            return;
        }
        android.speech.tts.Voice currentVoice = mTts.getSelectedVoiceForLanguage(lang);
        // 复用公共语音选择对话框：单选勾选、预勾选当前语音、速度调节、勾选不自动退出
        VoicePickerDialog.show(getContext(), candidates, currentVoice, chosen -> {
            mTts.setVoiceForLanguage(lang, chosen.getName());
            mTts.speak(text);
        });
    }

    // ==================== 富文本（与单词测试一致） ====================

    private void setPromptText(TextView tv, CharSequence prompt) {
        if (prompt instanceof Spanned) {
            tv.setText(prompt);
        } else {
            setRichText(tv, prompt.toString());
        }
    }

    private static Markwon sMarkwon;

    private static Markwon markwon(Context context) {
        if (sMarkwon == null) {
            sMarkwon = Markwon.builder(context.getApplicationContext())
                    .usePlugin(TablePlugin.create(context.getApplicationContext()))
                    .usePlugin(HtmlPlugin.create())
                    .build();
        }
        return sMarkwon;
    }

    private void setRichText(TextView tv, String content) {
        if (TextUtils.isEmpty(content)) {
            tv.setText("");
            return;
        }
        content = content
                .replaceAll("(?is)<style\\b[^>]*>.*?</style>", "")
                .replaceAll("(?is)<script\\b[^>]*>.*?</script>", "");
        String css = AIServiceManager.getWebViewCss();
        if (!TextUtils.isEmpty(css)) {
            content = content.replace(css, "");
        }
        if (looksLikeHtml(content)) {
            tv.setText(Html.fromHtml(content, Html.FROM_HTML_MODE_LEGACY));
            return;
        }
        Context context = getContext();
        if (context == null) {
            tv.setText(content);
            return;
        }
        Markwon mw = markwon(context);
        mw.setParsedMarkdown(tv, mw.toMarkdown(content));
    }

    private static boolean looksLikeHtml(String s) {
        return s != null && s.matches("(?s).*<[a-zA-Z][a-zA-Z0-9]*([^>]*)>.*");
    }

    // ==================== 兜底词表 ====================

    private static List<WordEntry> fallbackWords() {
        List<WordEntry> list = new ArrayList<>();
        list.add(new WordEntry("apple", "苹果", "An apple a day keeps the doctor away.", "一天一苹果，医生远离我。"));
        list.add(new WordEntry("book", "书", "I read a book every night.", "我每晚读一本书。"));
        list.add(new WordEntry("cat", "猫", "The cat is sleeping.", "猫在睡觉。"));
        list.add(new WordEntry("dog", "狗", "The dog is barking.", "狗在叫。"));
        list.add(new WordEntry("egg", "鸡蛋", "I eat an egg for breakfast.", "我早餐吃一个鸡蛋。"));
        list.add(new WordEntry("fish", "鱼", "Fish can swim.", "鱼会游泳。"));
        return list;
    }

    private static String cleanDefinition(@Nullable String def) {
        if (def == null) {
            return "";
        }
        return def.replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    @Override
    protected void onDetachedFromWindow() {
        mHandler.removeCallbacksAndMessages(null);
        mTts.shutdown();
        super.onDetachedFromWindow();
    }
}
