package com.mmjang.ankihelper.ui.history;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.InputMethodManager;
import android.speech.tts.Voice;
import android.text.Html;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.history.HistoryPOJO;

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.html.HtmlPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 单词测试页：基于历史查询单词做选择题测试（看词选义 / 看义选词 / 例句选义）。
 */
public class QuizFragment extends Fragment {

    private static final int OPTION_COUNT = 4;

    private static final int MODE_WORD_TO_MEANING = 0;
    private static final int MODE_MEANING_TO_WORD = 1;
    private static final int MODE_SENTENCE_TO_MEANING = 2;
    private static final int MODE_LISTENING_SPELL = 3;
    private static final int MODE_CLOZE = 4;

    private static final String SETTINGS_AUTO_READ_W2M = "quiz_auto_read_w2m";
    private static final String SETTINGS_AUTO_READ_S2M = "quiz_auto_read_s2m";

    private static boolean isTypingMode(int mode) {
        return mode == MODE_LISTENING_SPELL;
    }

    private static final int COLOR_CORRECT = Color.parseColor("#66BB6A");
    private static final int COLOR_WRONG = Color.parseColor("#E57373");

    private ViewGroup mModeGroup;
    private TextView mTvGlobalSection;
    private View mGlobalRow;
    private EditText mEtQuestionCount;
    private int mQuestionCount = Settings.QUIZ_QUESTION_COUNT_MIN;
    private RadioButton mRbW2M;
    private RadioButton mRbM2W;
    private RadioButton mRbS2M;
    private RadioButton mRbListening;
    private RadioButton mRbCloze;
    private CheckBox mChkAutoReadW2M;
    private CheckBox mChkAutoReadS2M;
    private Button mBtnStart;
    private TextView mTvNotEnough;
    private TextView mTvProgress;
    private TextView mTvPrompt;
    private TextView mTvQuizDefinition;
    private ViewGroup mOptionsLayout;
    private final Button[] mOptionButtons = new Button[OPTION_COUNT];
    private Button mBtnNext;
    private EditText mEtAnswer;
    private Button mBtnSubmit;
    private Button mBtnReplay;
    private Button mBtnExit;
    private TtsSpeaker mTts;
    private SwitchCompat mSwitchAutoNext;
    private EditText mEtAutoNextDelay;
    private final Handler mAutoNextHandler = new Handler(Looper.getMainLooper());
    private final Runnable mAutoNextRunnable = new Runnable() {
        @Override
        public void run() {
            nextQuestion();
        }
    };

    private List<WordEntry> mWordList = new ArrayList<>();
    private List<QuizQuestion> mQuestions = new ArrayList<>();
    private int mCurrentIndex = 0;
    private int mScore = 0;
    private boolean mAnswered = false;
    private int mMode = MODE_WORD_TO_MEANING;

    static class WordEntry {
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

    static class QuizQuestion {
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

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 测试进行中按返回键/滑动返回时，提示是否退出测试
        requireActivity().getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isQuizInProgress()) {
                    confirmExitQuiz();
                } else {
                    setEnabled(false);
                    requireActivity().getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        // 不在测试进行中时，从查词弹窗返回后刷新测试词表
        if (mModeGroup != null && mQuestions.isEmpty()) {
            reload();
        }
    }

    @Override
    public void onDestroyView() {
        mAutoNextHandler.removeCallbacks(mAutoNextRunnable);
        if (mTts != null) {
            mTts.shutdown();
            mTts = null;
        }
        super.onDestroyView();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_quiz, container, false);
        mModeGroup = root.findViewById(R.id.quiz_mode_group);
        mTvGlobalSection = root.findViewById(R.id.tv_quiz_global_section);
        mGlobalRow = root.findViewById(R.id.quiz_global_row);
        mEtQuestionCount = root.findViewById(R.id.et_quiz_question_count);
        mBtnStart = root.findViewById(R.id.btn_quiz_start);
        mTvNotEnough = root.findViewById(R.id.tv_quiz_not_enough);
        mTvProgress = root.findViewById(R.id.tv_quiz_progress);
        mTvPrompt = root.findViewById(R.id.tv_quiz_prompt);
        mTvQuizDefinition = root.findViewById(R.id.tv_quiz_definition);
        mOptionsLayout = root.findViewById(R.id.quiz_options_layout);
        mOptionButtons[0] = root.findViewById(R.id.opt_0);
        mOptionButtons[1] = root.findViewById(R.id.opt_1);
        mOptionButtons[2] = root.findViewById(R.id.opt_2);
        mOptionButtons[3] = root.findViewById(R.id.opt_3);
        mBtnNext = root.findViewById(R.id.btn_quiz_next);
        mEtAnswer = root.findViewById(R.id.et_quiz_answer);
        mBtnSubmit = root.findViewById(R.id.btn_quiz_submit);
        mBtnReplay = root.findViewById(R.id.btn_quiz_replay);
        mBtnExit = root.findViewById(R.id.btn_quiz_exit);
        mRbW2M = root.findViewById(R.id.quiz_mode_w2m);
        mRbM2W = root.findViewById(R.id.quiz_mode_m2w);
        mRbS2M = root.findViewById(R.id.quiz_mode_s2m);
        mRbListening = root.findViewById(R.id.quiz_mode_listening);
        mRbCloze = root.findViewById(R.id.quiz_mode_cloze);
        mChkAutoReadW2M = root.findViewById(R.id.chk_auto_read_w2m);
        mChkAutoReadS2M = root.findViewById(R.id.chk_auto_read_s2m);

        // 模式单选互斥（RadioGroup 改为手动管理）
        mRbW2M.setOnClickListener(v -> {
            selectMode(MODE_WORD_TO_MEANING);
            updateStartAvailability();
        });
        mRbM2W.setOnClickListener(v -> {
            selectMode(MODE_MEANING_TO_WORD);
            updateStartAvailability();
        });
        mRbS2M.setOnClickListener(v -> {
            selectMode(MODE_SENTENCE_TO_MEANING);
            updateStartAvailability();
        });
        mRbListening.setOnClickListener(v -> {
            selectMode(MODE_LISTENING_SPELL);
            updateStartAvailability();
        });
        mRbCloze.setOnClickListener(v -> {
            selectMode(MODE_CLOZE);
            updateStartAvailability();
        });

        // 恢复上次选择的测试模式（游戏测验对话框也读取该设置）
        selectMode(Settings.getInstance(requireContext()).getQuizMode());

        // 自动朗读选项记忆到设置
        mChkAutoReadW2M.setChecked(Settings.getInstance(requireContext()).get(SETTINGS_AUTO_READ_W2M, false));
        mChkAutoReadW2M.setOnCheckedChangeListener((b, c) ->
                Settings.getInstance(requireContext()).put(SETTINGS_AUTO_READ_W2M, c));
        mChkAutoReadS2M.setChecked(Settings.getInstance(requireContext()).get(SETTINGS_AUTO_READ_S2M, false));
        mChkAutoReadS2M.setOnCheckedChangeListener((b, c) ->
                Settings.getInstance(requireContext()).put(SETTINGS_AUTO_READ_S2M, c));

        // 选题个数：显示已保存的全局设置
        mEtQuestionCount.setText(String.valueOf(Settings.getInstance(requireContext())
                .getQuizQuestionCount()));
        // 编辑后失焦即保存，保证游戏测验也能读到最新个数
        mEtQuestionCount.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                saveQuestionCountFromInput();
            }
        });

        // 答后自动下一题：开关 + 等待时间（秒）
        mSwitchAutoNext = root.findViewById(R.id.switch_quiz_auto_next);
        mEtAutoNextDelay = root.findViewById(R.id.et_quiz_auto_next_delay);
        View delayRow = root.findViewById(R.id.quiz_auto_next_delay_row);
        Settings settings = Settings.getInstance(requireContext());
        mSwitchAutoNext.setChecked(settings.getQuizAutoNext());
        mEtAutoNextDelay.setText(String.valueOf(settings.getQuizAutoNextDelaySeconds()));
        delayRow.setVisibility(mSwitchAutoNext.isChecked() ? View.VISIBLE : View.GONE);
        mSwitchAutoNext.setOnCheckedChangeListener((b, checked) -> {
            Settings.getInstance(requireContext()).setQuizAutoNext(checked);
            delayRow.setVisibility(checked ? View.VISIBLE : View.GONE);
        });
        mEtAutoNextDelay.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                saveAutoNextDelay();
            }
        });

        mBtnStart.setOnClickListener(v -> startQuiz());
        mBtnNext.setOnClickListener(v -> {
            mAutoNextHandler.removeCallbacks(mAutoNextRunnable);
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
        mBtnExit.setOnClickListener(v -> confirmExitQuiz());
        for (int i = 0; i < OPTION_COUNT; i++) {
            final int index = i;
            mOptionButtons[i].setOnClickListener(v -> onOptionClick(index));
        }

        reload();
        return root;
    }

    /** 手动设置当前选中模式，保证互斥。 */
    private void selectMode(int mode) {
        mRbW2M.setChecked(mode == MODE_WORD_TO_MEANING);
        mRbM2W.setChecked(mode == MODE_MEANING_TO_WORD);
        mRbS2M.setChecked(mode == MODE_SENTENCE_TO_MEANING);
        mRbListening.setChecked(mode == MODE_LISTENING_SPELL);
        mRbCloze.setChecked(mode == MODE_CLOZE);
        // 记住模式，供游戏测验对话框复用
        Settings.getInstance(requireContext()).setQuizMode(mode);
    }

    /**
     * 重新加载测试词表（切换到本页 / 清空历史后调用）。
     */
    public void reload() {
        if (mModeGroup == null) {
            return;
        }
        resetToSetupState();
        // 读取历史记录页当前的搜索筛选条件：测试单词只取筛选后的历史记录（测试算法不变）
        final Context ctx = getContext();
        final Settings searchSettings = Settings.getInstance(requireContext());
        final String query = searchSettings.getSearchInputText();
        final int baseScope = searchSettings.getHistorySearchBaseScope();
        final String aiButtonId = searchSettings.getHistorySearchAiButtonId();
        new Thread(() -> {
            List<HistoryPOJO> all = ExternalDatabase.getInstance().getWordLookupHistory();
            List<HistoryPOJO> list = filterByHistorySearch(ctx, all, query, baseScope, aiButtonId);
            Map<String, long[]> reviews = ExternalDatabase.getInstance().getAllWordReviews();
            List<WordEntry> entries = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (HistoryPOJO h : list) {
                String word = h.getWord();
                // 按卡片上「当前切换的释义」取词：useAi=1 且存在 AI 释义时用 AI 释义，否则用词典释义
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
            if (getActivity() == null) {
                return;
            }
            getActivity().runOnUiThread(() -> {
                mWordList = entries;
                updateStartAvailability();
            });
        }).start();
    }

    /** 按历史记录页当前的搜索筛选条件过滤单词池：query 为空时不过滤（保持全量）。 */
    private List<HistoryPOJO> filterByHistorySearch(Context ctx, List<HistoryPOJO> all,
                                                    String query, int baseScope, String aiButtonId) {
        if (all == null || all.isEmpty() || TextUtils.isEmpty(query)) {
            return all;
        }
        List<HistoryPOJO> result = new ArrayList<>();
        for (HistoryPOJO h : all) {
            if (HistoryFragment.matches(ctx, h, baseScope, aiButtonId, query)) {
                result.add(h);
            }
        }
        return result;
    }

    private void resetToSetupState() {
        mAutoNextHandler.removeCallbacks(mAutoNextRunnable);
        mQuestions.clear();
        mCurrentIndex = 0;
        mScore = 0;
        mAnswered = false;
        mTvProgress.setVisibility(View.GONE);
        mTvPrompt.setVisibility(View.GONE);
        mTvQuizDefinition.setVisibility(View.GONE);
        mOptionsLayout.setVisibility(View.GONE);
        mBtnNext.setVisibility(View.GONE);
        mEtAnswer.setVisibility(View.GONE);
        mBtnSubmit.setVisibility(View.GONE);
        mBtnReplay.setVisibility(View.GONE);
        mBtnExit.setVisibility(View.GONE);
        mBtnStart.setVisibility(View.VISIBLE);
        mModeGroup.setVisibility(View.VISIBLE);
        mModeGroup.setEnabled(true);
        mTvGlobalSection.setVisibility(View.VISIBLE);
        mGlobalRow.setVisibility(View.VISIBLE);
        if (mTts != null) {
            mTts.stop();
        }
    }

    /** 是否正处于测试中（有未结束的题目）。 */
    public boolean isQuizInProgress() {
        return !mQuestions.isEmpty();
    }

    /** 结束当前测试，回到设置界面。 */
    public void endTest() {
        resetToSetupState();
    }

    private void confirmExitQuiz() {
        new AlertDialog.Builder(requireContext())
                .setMessage(R.string.str_quiz_exit_confirm)
                .setPositiveButton(R.string.str_confirm, (dialog, which) -> endTest())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private int getMode() {
        if (mRbM2W.isChecked()) {
            return MODE_MEANING_TO_WORD;
        }
        if (mRbS2M.isChecked()) {
            return MODE_SENTENCE_TO_MEANING;
        }
        if (mRbListening.isChecked()) {
            return MODE_LISTENING_SPELL;
        }
        if (mRbCloze.isChecked()) {
            return MODE_CLOZE;
        }
        return MODE_WORD_TO_MEANING;
    }

    private void updateStartAvailability() {
        boolean enough;
        int mode = getMode();
        if (mode == MODE_SENTENCE_TO_MEANING || mode == MODE_CLOZE) {
            int withSentence = 0;
            for (WordEntry e : mWordList) {
                if (!TextUtils.isEmpty(e.sentence)) {
                    withSentence++;
                }
            }
            enough = withSentence >= OPTION_COUNT;
            mTvNotEnough.setText(R.string.str_quiz_not_enough_sentence);
        } else {
            enough = mWordList.size() >= OPTION_COUNT;
            mTvNotEnough.setText(R.string.str_quiz_not_enough);
        }
        mBtnStart.setEnabled(enough);
        mTvNotEnough.setVisibility(enough ? View.GONE : View.VISIBLE);
    }

    /** 读取输入框的选题个数并保存到设置（不少于最小值），返回规范化后的个数。 */
    private int saveQuestionCountFromInput() {
        int count = Settings.QUIZ_QUESTION_COUNT_MIN;
        try {
            count = Integer.parseInt(mEtQuestionCount.getText().toString().trim());
        } catch (Exception ignored) {
        }
        if (count < Settings.QUIZ_QUESTION_COUNT_MIN) {
            count = Settings.QUIZ_QUESTION_COUNT_MIN;
            mEtQuestionCount.setText(String.valueOf(count));
        }
        Settings.getInstance(requireContext()).setQuizQuestionCount(count);
        return count;
    }

    private void startQuiz() {
        mMode = getMode();
        mScore = 0;
        mCurrentIndex = 0;
        mAnswered = false;
        // 读取选题个数：自定义，不少于最小值
        mQuestionCount = saveQuestionCountFromInput();
        mQuestions = buildQuestions(mMode);

        mBtnStart.setVisibility(View.GONE);
        mModeGroup.setVisibility(View.GONE);
        mTvNotEnough.setVisibility(View.GONE);
        mTvGlobalSection.setVisibility(View.GONE);
        mGlobalRow.setVisibility(View.GONE);
        mTvProgress.setVisibility(View.VISIBLE);
        mTvPrompt.setVisibility(View.VISIBLE);
        mBtnExit.setVisibility(View.VISIBLE);
        showQuestion();
    }

    private List<QuizQuestion> buildQuestions(int mode) {
        List<WordEntry> fullPool = new ArrayList<>(mWordList);
        if (mode == MODE_SENTENCE_TO_MEANING || mode == MODE_CLOZE) {
            fullPool.removeIf(e -> TextUtils.isEmpty(e.sentence));
        }
        // 按抽题紧迫值排序，取用户设置的选题个数
        List<WordEntry> ordered = orderByForgettingCurve(fullPool);
        int count = Math.min(ordered.size(), mQuestionCount);
        List<QuizQuestion> questions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            WordEntry target = ordered.get(i);
            if (mode == MODE_LISTENING_SPELL) {
                questions.add(new QuizQuestion(target.word, target.sentence, target.definition, target.translation,
                        getString(R.string.str_quiz_listen_hint), new String[0], -1));
            } else if (mode == MODE_CLOZE) {
                questions.add(buildClozeQuestion(target, fullPool));
            } else {
                questions.add(buildQuestion(target, mode, fullPool));
            }
        }
        return questions;
    }

    /** 把句子里的目标单词替换成下划线，做成完形填空。 */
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

    /** 完形填空：题目是挖空句子，选项是 4 个单词（正确单词 + 干扰项）。 */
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

    /**
     * 纯时间驱动抽题：
     * 所有卡片按抽题紧迫值降序参与竞争——到了复习时间的到期卡自然排前面，
     * 未到期的卡补在后面（避免无题可做）；唯一基于复习次数的调整是
     * 新词（复习次数 &lt; {@link RetentionModel#EXPLICIT_THRESHOLD}）额外 +0.5 偏移，
     * 取消分层池、饥饿因子与成熟词上限。
     */
    private List<WordEntry> orderByForgettingCurve(List<WordEntry> pool) {
        Map<String, long[]> reviews = ExternalDatabase.getInstance().getAllWordReviews();
        long now = System.currentTimeMillis();
        List<WordEntry> ordered = new ArrayList<>(pool);
        ordered.sort((a, b) -> Double.compare(
                urgencyOf(b, reviews, now), urgencyOf(a, reviews, now)));
        return ordered;
    }

    /** 抽题紧迫值 = 逾期程度/半衰期；新词（复习次数 &lt; 5）额外 +0.5。 */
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
            // 从未复习：按「现在到期」处理，不产生巨额逾期，仅靠 +0.5 偏移参与竞争
            nextReview = now;
        }
        double halflifeMs = Math.max(intervalDays, 1) * (double) RetentionModel.DAY_MILLIS;
        double urgency = (now - nextReview) / halflifeMs;
        if (count < RetentionModel.EXPLICIT_THRESHOLD) {
            urgency += 0.5;
        }
        return urgency;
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

    private void showQuestion() {
        QuizQuestion question = mQuestions.get(mCurrentIndex);
        // 只有单词（看词选义的词）才居中，例句/释义等靠左显示
        mTvPrompt.setGravity(mMode == MODE_WORD_TO_MEANING ? Gravity.CENTER : Gravity.START);
        setPromptText(mTvPrompt, question.prompt);
        mTvQuizDefinition.setVisibility(View.GONE);
        mTvProgress.setText(getString(R.string.str_quiz_progress, mCurrentIndex + 1, mQuestions.size()));

        if (isTypingMode(mMode)) {
            mOptionsLayout.setVisibility(View.GONE);
            mEtAnswer.setVisibility(View.VISIBLE);
            mEtAnswer.setEnabled(true);
            mEtAnswer.setText("");
            mBtnSubmit.setVisibility(View.VISIBLE);
            // 听力默写：自动聚焦输入框并弹出键盘
            mEtAnswer.requestFocus();
            mEtAnswer.post(() -> {
                InputMethodManager imm = (InputMethodManager) requireContext()
                        .getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(mEtAnswer, InputMethodManager.SHOW_IMPLICIT);
                }
            });
        } else {
            mEtAnswer.setVisibility(View.GONE);
            mBtnSubmit.setVisibility(View.GONE);
            mOptionsLayout.setVisibility(View.VISIBLE);
            for (int i = 0; i < mOptionButtons.length; i++) {
                if (i < question.options.length) {
                    mOptionButtons[i].setVisibility(View.VISIBLE);
                    setRichText(mOptionButtons[i], question.options[i]);
                    mOptionButtons[i].setEnabled(true);
                    mOptionButtons[i].setBackgroundTintList(null);
                } else {
                    mOptionButtons[i].setVisibility(View.GONE);
                }
            }
        }
        // 「朗读」按钮：看词选义/例句选义/听力默写显示
        mBtnReplay.setVisibility(isReplayableMode(mMode) ? View.VISIBLE : View.GONE);
        boolean last = mCurrentIndex == mQuestions.size() - 1;
        mBtnNext.setText(last ? R.string.str_quiz_show_result : R.string.str_quiz_next);
        mBtnNext.setVisibility(View.GONE);
        mAnswered = false;

        if (mMode == MODE_LISTENING_SPELL) {
            speakWord(question.word);
        } else if (mMode == MODE_WORD_TO_MEANING && mChkAutoReadW2M.isChecked()) {
            speakWord(question.word);
        } else if (mMode == MODE_SENTENCE_TO_MEANING && mChkAutoReadS2M.isChecked()) {
            speakWord(question.sentence);
        }
    }

    private void onSubmit() {
        if (mAnswered || mQuestions.isEmpty()) {
            return;
        }
        mAnswered = true;
        QuizQuestion question = mQuestions.get(mCurrentIndex);
        String answer = mEtAnswer.getText().toString().trim();
        boolean correct = answer.equalsIgnoreCase(question.word);
        if (correct) {
            mScore++;
        }
        recordReview(question.word, correct);
        mEtAnswer.setEnabled(false);
        // 用颜色标出拼写差异：正确的字母绿色，错误/缺失的字母红色
        mEtAnswer.setText(highlightSpellingDiff(answer, question.word));
        // 提交后显示释义（15sp）
        if (mMode == MODE_LISTENING_SPELL && !TextUtils.isEmpty(question.definition)) {
            setRichText(mTvQuizDefinition, question.definition);
            mTvQuizDefinition.setVisibility(View.VISIBLE);
        }
        mBtnSubmit.setVisibility(View.GONE);
        // 保留「朗读」按钮，提交后仍可重听单词
        mBtnNext.setVisibility(View.VISIBLE);
        scheduleAutoNext();
    }

    /**
     * 对比听写答案与正确单词，逐字母标注颜色（忽略大小写）。
     */
    private CharSequence highlightSpellingDiff(String input, String correct) {
        SpannableString ss = new SpannableString(correct);
        int minLen = Math.min(input.length(), correct.length());
        for (int i = 0; i < minLen; i++) {
            boolean match = Character.toLowerCase(input.charAt(i))
                    == Character.toLowerCase(correct.charAt(i));
            ss.setSpan(new ForegroundColorSpan(match ? COLOR_CORRECT : COLOR_WRONG),
                    i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        // 输入比正确答案短/长出的部分标红（缺失的字母）
        if (correct.length() > minLen) {
            ss.setSpan(new ForegroundColorSpan(COLOR_WRONG),
                    minLen, correct.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return ss;
    }

    private void speakWord(String word) {
        if (mTts == null) {
            mTts = new TtsSpeaker(requireContext());
        }
        mTts.speak(word);
    }

    /** 哪些模式的重听按钮可用：看词选义听单词、例句选义听例句、听力默写听单词。 */
    private boolean isReplayableMode(int mode) {
        return mode == MODE_WORD_TO_MEANING || mode == MODE_SENTENCE_TO_MEANING
                || mode == MODE_LISTENING_SPELL;
    }

    /** 重听时朗读的文本：看词选义/听力默写读单词，例句选义读原句。 */
    private String getReplayText(QuizQuestion q) {
        if (mMode == MODE_SENTENCE_TO_MEANING) {
            return q.sentence;
        }
        return q.word;
    }

    /** 长按重听：弹出该语言的语音选择对话框（复用公共组件），勾选试听、不自动退出。 */
    private void showVoicePicker(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        if (mTts == null) {
            mTts = new TtsSpeaker(requireContext());
        }
        String lang = TtsSpeaker.detectLanguage(text);
        List<Voice> candidates = mTts.getVoicesForLanguage(lang);
        if (candidates.isEmpty()) {
            Toast.makeText(requireContext(), R.string.str_no_available_voice, Toast.LENGTH_SHORT).show();
            return;
        }
        Voice currentVoice = mTts.getSelectedVoiceForLanguage(lang);
        // 复用公共语音选择对话框：单选勾选、预勾选当前语音、速度调节、勾选不自动退出
        VoicePickerDialog.show(requireContext(), candidates, currentVoice, chosen -> {
            mTts.setVoiceForLanguage(lang, chosen.getName());
            mTts.speak(text);
        });
    }

    private void onOptionClick(int index) {
        if (mAnswered || mQuestions.isEmpty()) {
            return;
        }
        mAnswered = true;
        QuizQuestion question = mQuestions.get(mCurrentIndex);
        boolean correct = index == question.correctIndex;
        if (correct) {
            mScore++;
        }
        recordReview(question.word, correct);
        // 不禁用按钮（禁用会淡化文字颜色），用 mAnswered 阻止重复作答
        for (int i = 0; i < question.options.length; i++) {
            if (i == question.correctIndex) {
                mOptionButtons[i].setBackgroundTintList(ColorStateList.valueOf(COLOR_CORRECT));
            } else if (i == index) {
                mOptionButtons[i].setBackgroundTintList(ColorStateList.valueOf(COLOR_WRONG));
            }
        }
        // 例句选义 / 完形填空：作答后在例句下面显示翻译（与答案同字号 15sp）
        if ((mMode == MODE_SENTENCE_TO_MEANING || mMode == MODE_CLOZE)
                && !TextUtils.isEmpty(question.translation)) {
            setRichText(mTvQuizDefinition, question.translation);
            mTvQuizDefinition.setVisibility(View.VISIBLE);
        }
        mBtnNext.setVisibility(View.VISIBLE);
        scheduleAutoNext();
    }

    /**
     * 遗忘曲线 + 二项式保留率统计：
     * 累计复习次数 +1、答对次数 +1；stage 答对 +1（间隔拉长），答错重置为 0（明天再复习）。
     * 复习前一刻按旧状态计算留存率百分比，写入 lastretention 供历史列表参考线使用。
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

    /** 答完后按设置自动进入下一题；手动点「下一题」会取消定时。 */
    private void scheduleAutoNext() {
        mAutoNextHandler.removeCallbacks(mAutoNextRunnable);
        Settings s = Settings.getInstance(requireContext());
        if (s.getQuizAutoNext()) {
            mAutoNextHandler.postDelayed(mAutoNextRunnable,
                    s.getQuizAutoNextDelaySeconds() * 1000L);
        }
    }

    /** 保存并回写规范化后的等待秒数。 */
    private void saveAutoNextDelay() {
        String text = mEtAutoNextDelay.getText().toString().trim();
        int seconds = Settings.QUIZ_AUTO_NEXT_DELAY_DEFAULT;
        if (!text.isEmpty()) {
            try {
                seconds = Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
            }
        }
        Settings.getInstance(requireContext()).setQuizAutoNextDelaySeconds(seconds);
        mEtAutoNextDelay.setText(String.valueOf(Settings.getInstance(requireContext())
                .getQuizAutoNextDelaySeconds()));
    }

    private void nextQuestion() {
        if (mCurrentIndex < mQuestions.size() - 1) {
            mCurrentIndex++;
            showQuestion();
        } else {
            showResult();
        }
    }

    private void showResult() {
        int percent = Math.round(100f * mScore / mQuestions.size());
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.str_quiz_result_title)
                .setMessage(getString(R.string.str_quiz_result, mScore, mQuestions.size(), percent))
                .setPositiveButton(R.string.str_quiz_again, (dialog, which) -> startQuiz())
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> resetToSetupState())
                .show();
    }

    private String cleanDefinition(String def) {
        if (def == null) {
            return "";
        }
        // 保留换行（Markdown 结构依赖换行），只统一换行符并去掉首尾空白
        return def.replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    /**
     * 题目渲染：例句选义模式的题目已是带加粗的 SpannableString，直接使用；
     * 其余按字符串渲染（可能含 HTML 和 Markdown）。
     */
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

    /** 渲染 HTML + Markdown 文本并设置到 TextView（支持表格）。 */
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
}
