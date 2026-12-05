package com.mmjang.ankihelper.ui.history;

import android.animation.ValueAnimator;
import android.graphics.drawable.GradientDrawable;
import android.Manifest;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.app.ProgressDialog;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NavUtils;
import androidx.core.content.ContextCompat;
import androidx.viewpager.widget.ViewPager;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.asr.sherpa.SherpaModelManager;
import com.mmjang.ankihelper.data.ai.asr.sherpa.SherpaTextScore;
import com.mmjang.ankihelper.data.ai.asr.WhisperModelManager;
import com.mmjang.ankihelper.data.ai.asr.WhisperRecognizer;
import com.mmjang.ankihelper.data.ai.asr.WhisperResultListener;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.dict.Collins;
import com.mmjang.ankihelper.data.dict.LanguageCatalog;
import com.mmjang.ankihelper.data.dict.Ode2;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig;
import com.mmjang.ankihelper.data.history.HistoryPreviewGroup;
import com.mmjang.ankihelper.data.history.LanguageResolver;
import com.mmjang.ankihelper.data.language.LanguageProfiles;
import com.mmjang.ankihelper.speech.LangDetector;
import com.mmjang.ankihelper.speech.CtcPhonemeScorer;
import com.mmjang.ankihelper.speech.NoiseReducer;
import com.mmjang.ankihelper.speech.PhonemeDictManager;
import com.mmjang.ankihelper.speech.ScoreResult;
import com.mmjang.ankihelper.speech.VAD;
import com.mmjang.ankihelper.speech.PhonemeCtcModelManager;
import com.mmjang.ankihelper.speech.WavReader;
import com.mmjang.ankihelper.speech.WordPhonemes;
import com.mmjang.ankihelper.domain.PlayAudioManager;
import com.mmjang.ankihelper.domain.PronounceManager;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.util.Constant;
import com.mmjang.ankihelper.util.DarkModeUtils;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 历史卡片浏览页：左右滑动逐张查看查询记录，支持朗读与 AI 查询句中释义。
 * 朗读时自动识别单词/句子语言选择语音；长按朗读按钮可切换该语言的 TTS 语音。
 */
public class HistoryCardActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_TIMESTAMP = "extra_initial_timestamp";
    public static final String EXTRA_SEARCH_QUERY = "extra_search_query";
    public static final String EXTRA_SEARCH_SCOPE = "extra_search_scope";
    public static final String EXTRA_SEARCH_AI_BUTTON_ID = "extra_search_ai_button_id";
    private static final String SETTINGS_TTS_VOICE_PREFIX = "history_card_tts_voice_";

    private TextToSpeech mTts;
    private boolean mTtsReady = false;
    private String mTtsPending = null;
    /** TTS 初始化完成前长按播放按钮时挂起的语音选择请求。 */
    private String mPendingVoicePicker = null;
    /** TTS 初始化完成前挂起的自动朗读队列。 */
    private final List<String> mPendingAutoReadQueue = new ArrayList<>();
    /** 合成变速：utteranceId -> 临时 wav 文件路径。 */
    private final Map<String, String> mTtsPlaybackMap = new HashMap<>();
    /** 自动朗读队列（串行播放）。 */
    private final List<String> mSpeakQueue = new ArrayList<>();
    private int mSpeakQueueIndex = 0;
    /** 队列代次：每次重新开始队列时 +1，用于隔离被中断的旧队列回调。 */
    private long mQueueGeneration = 0;
    /** TTS 连续调用失败计数；达到阈值说明引擎连接可能失效，需要重建。 */
    private int mTtsConsecutiveFailures = 0;
    private static final int TTS_FAIL_THRESHOLD = 2;
    /** 第一次失败后的延迟重试间隔，避免把引擎短暂忙碌误报为「发音失败」。 */
    private static final long TTS_RETRY_DELAY_MS = 300L;
    private final Handler mTtsRetryHandler = new Handler(Looper.getMainLooper());
    /** 是否处于「重建 TTS 后的补读」状态：此期间失败只提示，不再递归重建。 */
    private boolean mTtsRecoverMode = false;
    private Settings mSettings;
    private List<Voice> mAllVoices = new ArrayList<>();
    private final Map<String, Voice> mDefaultVoiceByLang = new HashMap<>();
    private final Map<String, Voice> mSelectedVoiceByLang = new HashMap<>();
    private ViewPager mViewPager;
    private HistoryCardPagerAdapter mAdapter;
    private TextView mBtnPlayLeft;
    private TextView mBtnPlayRight;
    /** 中间录音按钮（单击）。 */
    private ImageButton mBtnRecord;
    private static final int REQUEST_RECORD_AUDIO = 2001;
    private static final int SAMPLE_RATE = 16000;
    /** 自动停止：低于该 RMS（约 -36dBFS）视为静音。 */
    private static final float SILENCE_RMS_THRESHOLD = 0.012f;
    /** 自动停止：检测到语音后连续静音超过该时长（ms）自动结束录音。 */
    private static final long AUTO_STOP_SILENCE_MS = 2000;

    private AudioRecord mAudioRecord;
    private Thread mRecordThread;
    private volatile boolean mRecording = false;
    private ByteArrayOutputStream mPcmBuffer;

    private WhisperRecognizer mWhisper;
    private boolean mWhisperInitializing = false;
    private boolean mRecognizing = false;
    /** 评分/识别会话号：开始新一轮评分或主动取消时递增，用于让在途的 Whisper/TTS 合成/声学评分回调过期。 */
    private int mScoringSession = 0;
    private boolean mDownloadingModels = false;
    private boolean mPendingRecordAfterPermission = false;
    private File mRecordWavFile;
    /** 录音按钮呼吸灯动画列表（主界面 + 评分对话框两个录音按钮）。 */
    private final List<ValueAnimator> mRecordBreathAnimators = new ArrayList<>();
    /** 停止录音时平滑收尾动画（避免突然跳回静止态）。 */
    private final List<ValueAnimator> mRecordSettleAnimators = new ArrayList<>();
    /** 标准发音 TTS 合成：utteranceId -> 目标波形 View。 */
    private final Map<String, WaveformView> mStandardPronViews = new HashMap<>();
    /** 标准发音 TTS 合成：utteranceId -> wav 路径。 */
    private final Map<String, String> mStandardPronFiles = new HashMap<>();
    /** 标准发音 TTS 合成：utteranceId -> 所属评分会话号（重录时用于丢弃过期合成回调）。 */
    private final Map<String, Integer> mStandardPronSessions = new HashMap<>();
    /** TTS 就绪前挂起的标准发音合成请求。 */
    private String mPendingStandardSynthText;
    private WaveformView mPendingStandardSynthView;
    /** 最近一次合成的标准发音 wav（点击标准波形播放用）。 */
    private File mLastStandardPronWav;
    /**
     * 标准发音合成结果缓存：key=语言|语音|文本 -> 已合成的 wav。
     * 同一目标重录、或单词/例句来回切换时直接复用，避免重复占用 TTS 引擎。
     * LRU 上限 {@link #STANDARD_PRON_CACHE_MAX}，淘汰即删文件；Activity 销毁时统一清理。
     * 只在主线程访问。
     */
    private final Map<String, File> mStandardPronCache =
            new LinkedHashMap<String, File>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, File> eldest) {
                    if (size() <= STANDARD_PRON_CACHE_MAX) {
                        return false;
                    }
                    deleteQuietly(eldest.getValue());
                    return true;
                }
            };
    /** 缓存条数上限（每条是一句标准发音 wav，约几十 KB）。 */
    private static final int STANDARD_PRON_CACHE_MAX = 20;
    /** standard_pron_ utteranceId -> 缓存 key（合成完成回调里回填缓存用；回调在 TTS 线程）。 */
    private final Map<String, String> mStandardPronKeys = new ConcurrentHashMap<>();
    /** 上一次按钮选择的播放内容：true=标准发音，false=用户录音（点击波形时据此播放）。 */
    private boolean mLastPlayedStandard = true;
    /** 录音播放定位换算：原始录音时长(ms)、trimSilence 裁剪起点(ms)与波形平移量(点)。 */
    private float mRecOrigMs;
    private float mRecTrimStartMs;
    private float mRecShiftPoints;
    /** 是否正在播放 A-B 区间（到 B 停止，只朗读一遍）。 */
    private boolean mPlayingRange = false;
    /** 点击单词播放的结束进度（0~1），到该位置停止；<=0 表示未启用。 */
    private float mWordPlayEnd = -1f;
    /** 正在播放进度指针的波形 View。 */
    private WaveformView mPlayingWaveformView;
    /** 当前评分对话框中的标准/用户波形视图（用于播放滚动联动）。 */
    private WaveformView mCurrentStandardWave;
    private WaveformView mCurrentUserWave;
    /** 当前评分对话框中的音素评分视图（播放标准发音时随进度高亮当前词）。 */
    private PhonemeScoreView mPhonemeScoreView;
    /** 标准发音音频总时长（ms），播放标准波形时缓存，用于把播放进度换算成音素帧。 */
    private long mStdDurationMs;
    /** 当前评分对话框中的录音按钮（录音状态图标与主界面按钮同步）。 */
    private ImageButton mDialogRecordBtn;
    /** 录音中实时累积的振幅包络（每 10ms 一个峰值），用于从左往右画实时波形。 */
    private final List<Float> mLiveAmplitudes = new ArrayList<>();
    /** 当前评分对话框（用于重录时原地更新内容，而非重新弹窗）。 */
    private BottomSheetDialog mRecordDialog;
    private View mRecordDialogContent;
    /** 当前录音 wav（跟读按钮播放；对话框关闭时删除）。 */
    private File mLastRecordWav;
    private final Handler mWaveformProgressHandler = new Handler(Looper.getMainLooper());

    /** 声学音素评分后台执行器（单线程，避免阻塞 UI）。 */
    private final ExecutorService mAcousticExecutor = Executors.newSingleThreadExecutor();
    /** 标准发音合成完成后待执行的评分上下文。 */
    private AcousticContext mPendingAcousticContext;
    /**
     * 当前卡片用于「语言判断」的参考文本（优先取整句例句）。语言只由它判定一次，
     * 单词本身不再单独判语言——短单词判语言不可靠。
     */
    private String mCurrentLangRef;
    /** 用户录音副本前缀（评分读取，原文件在对话框关闭时删除）。 */
    private static final String USER_COPY_PREFIX = "pronunciation_score_user_";
    private Collins mCollins;
    private Ode2 mOde2;
    private final Runnable mWaveformProgressRunnable = new Runnable() {
        @Override
        public void run() {
            float p = PlayAudioManager.getPlaybackProgress();
            if (p >= 0f) {
                // 点击单词播放：到达该词结束位置即停止，并清除波形指针
                if (mWordPlayEnd > 0f && p >= mWordPlayEnd) {
                    mWordPlayEnd = -1f;
                    PlayAudioManager.stop();
                    if (mPlayingWaveformView != null) {
                        mPlayingWaveformView.clearProgress();
                        mPlayingWaveformView = null;
                    }
                    if (mPhonemeScoreView != null) {
                        mPhonemeScoreView.clearPlaybackHighlight();
                    }
                    mPlayingRange = false;
                    return;
                }
                if (mPlayingWaveformView != null) {
                    float displayP = p;
                    if (mPlayingWaveformView == mCurrentUserWave && mRecOrigMs > 0f) {
                        // 播放录音：把原始录音时间轴进度映射回波形数据坐标，使指针跟随波形位置
                        float tMs = p * mRecOrigMs;
                        float clickData = (tMs - mRecTrimStartMs) / 2f + mRecShiftPoints;
                        float eff = mCurrentUserWave.getEffectiveData();
                        if (eff > 0f) {
                            displayP = clickData / eff;
                        }
                    }
                    mPlayingWaveformView.setProgress(displayP);
                    // 播放标准发音时同步高亮音素评分中当前词；播放录音时清除
                    if (mPhonemeScoreView != null) {
                        if (mPlayingWaveformView == mCurrentStandardWave && mStdDurationMs > 0) {
                            mPhonemeScoreView.setPlaybackFrame((int) (p * mStdDurationMs / 10f));
                        } else {
                            mPhonemeScoreView.clearPlaybackHighlight();
                        }
                    }
                    // A-B 区间：播放到 B 位置时停止（只朗读一遍）
                    checkABEnd(mPlayingWaveformView, p, displayP);
                    // 播放滚动联动：叠加的另一个波形视图同步滚动，避免错位
                    WaveformView other = (mPlayingWaveformView == mCurrentStandardWave)
                            ? mCurrentUserWave : mCurrentStandardWave;
                    if (other != null) {
                        other.syncScrollOffset(mPlayingWaveformView.getScrollOffset());
                    }
                }
                mWaveformProgressHandler.postDelayed(this, 16);
            } else if (PlayAudioManager.isPlaying()) {
                // 播放器已就绪但 duration 尚未可取：指针停在 0，继续等
                mWaveformProgressHandler.postDelayed(this, 16);
            } else {
                if (mPhonemeScoreView != null) {
                    mPhonemeScoreView.clearPlaybackHighlight();
                }
                if (mPlayingWaveformView != null) {
                    mPlayingWaveformView.clearProgress();
                    mPlayingWaveformView = null;
                }
                mPlayingRange = false;
            }
        }
    };
    /** 工具栏组名：右上角菜单第一项，单击快速切换、长按打开组选择。 */
    private TextView mMenuGroupNameText;
    /** 组名菜单项（用于同步 title，溢出菜单时仍显示组名）。 */
    private MenuItem mGroupMenuItem;
    /** 自动划卡定时器：自动朗读完成后延时切换卡片。 */
    private final Handler mAutoSwipeHandler = new Handler(Looper.getMainLooper());
    private final Runnable mAutoSwipeRunnable = this::doAutoSwipe;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.initColorTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history_card);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(R.string.title_history_review);
        mSettings = Settings.getInstance(this);

        long initialTs = getIntent().getLongExtra(EXTRA_INITIAL_TIMESTAMP, -1L);

        mViewPager = findViewById(R.id.pager);

        // 卡片集合与顺序跟随历史列表的分组方式 + 搜索条件
        List<HistoryPOJO> list = buildCardList(this, getIntent());
        HistoryCardPagerAdapter adapter = new HistoryCardPagerAdapter(this, list, new HistoryCardAdapter.SpeakListener() {
            @Override
            public void speak(String text) {
                HistoryCardActivity.this.speak(text);
            }

            @Override
            public void showVoicePicker(String text) {
                HistoryCardActivity.this.showVoicePicker(text);
            }
        });
        mAdapter = adapter;
        mViewPager.setAdapter(adapter);

        mBtnPlayLeft = findViewById(R.id.btn_play_left);
        mBtnPlayRight = findViewById(R.id.btn_play_right);
        mBtnRecord = findViewById(R.id.btn_record);
        setupRecordButton();
        mViewPager.addOnPageChangeListener(new ViewPager.OnPageChangeListener() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
            }

            @Override
            public void onPageSelected(int position) {
                // 页面变化（手动或自动）时取消待执行的自动划卡，待新卡片朗读完成后重新调度
                cancelAutoSwipe();
                // 翻页时若正在录音则丢弃本次录音
                if (mRecording) {
                    stopRecordingAndDiscard();
                }
                if (mAdapter != null) {
                    mAdapter.onCardShown(position);
                }
                updateBottomButtons();
            }

            @Override
            public void onPageScrollStateChanged(int state) {
            }
        });

        int initial = findIndexByTimestamp(list, initialTs);
        mViewPager.setCurrentItem(initial);
        // 首次显示卡片时显式触发（setCurrentItem 在位置相同(如初始第0页)时不会回调 onPageSelected）
        if (mAdapter != null) {
            mAdapter.onCardShown(initial);
        }
        updateBottomButtons();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从设置返回时刷新右上角自动划卡开关（可能已关闭自动朗读等）
        invalidateOptionsMenu();
    }

    /** 底部固定区域：默认左例句、右单词；左手模式下互换。 */
    private void updateBottomButtons() {
        if (mViewPager == null || mAdapter == null || mBtnPlayLeft == null || mBtnPlayRight == null) {
            return;
        }
        int pos = mViewPager.getCurrentItem();
        HistoryPOJO history = mAdapter.getItem(pos);
        if (history == null) {
            return;
        }
        applyPlayButtonLabels(history);
        // 进入卡片时发音评分目标默认单词（点击例句/单词播放按钮会切换）
        mSettings.setHistoryPronunciationTarget("word");
        // 显示卡片时按设置自动朗读单词/例句
        autoRead(history);
        // 同步工具栏预览项组名
        updateMenuGroupName();
    }

    /** 按当前卡片的预览项组设置底部播放按钮文本（单词/例句的标题名）。 */
    private void applyPlayButtonLabels(HistoryPOJO history) {
        String word = history.getWord();
        String sentence = history.getSentence();
        String wordLabel = blockPlayLabel(Settings.PREVIEW_BLOCK_WORD, history.getPreviewGroupId());
        String sentenceLabel = blockPlayLabel(Settings.PREVIEW_BLOCK_SENTENCE, history.getPreviewGroupId());
        boolean leftHand = mSettings.getLeftHandModeQ();
        if (leftHand) {
            bindPlayButton(mBtnPlayLeft, word, wordLabel, true);
            bindPlayButton(mBtnPlayRight, sentence, sentenceLabel, false);
        } else {
            bindPlayButton(mBtnPlayLeft, sentence, sentenceLabel, false);
            bindPlayButton(mBtnPlayRight, word, wordLabel, true);
        }
    }

    /** 工具栏组名文本颜色：墨水屏主题为黑色（白色 ActionBar），其余主题为白色（深色 ActionBar）。 */
    private int resolveGroupNameTextColor() {
        int index = mSettings.get(Settings.THEME_COLOR_INDEX, 0);
        Constant.ThemeColor[] colors = Constant.ThemeColor.values();
        if (index >= 0 && index < colors.length
                && colors[index] == Constant.ThemeColor.THEME_COLOR_INK) {
            return 0xFF000000;
        }
        return 0xFFFFFFFF;
    }

    /** 更新工具栏预览项组名（颜色与标题栏折叠时一致，半透明主题色）。 */
    private void updateMenuGroupName() {
        if (mViewPager == null || mAdapter == null) {
            return;
        }
        int pos = mViewPager.getCurrentItem();
        HistoryPOJO history = mAdapter.getItem(pos);
        if (history == null || mMenuGroupNameText == null) {
            return;
        }
        HistoryPreviewGroup group = Settings.getInstance(this)
                .getPreviewGroup(history.getPreviewGroupId());
        String name = group != null ? group.getDisplayName() : "";
        if (mMenuGroupNameText != null) {
            mMenuGroupNameText.setText(name);
            // 颜色跟随 ActionBar 标题色：深色 ActionBar 用白色，墨水屏（白色 ActionBar）用黑色
            mMenuGroupNameText.setTextColor(resolveGroupNameTextColor());
        }
        // 同步菜单项 title：即使 actionView 异常，溢出菜单里也能看到组名
        if (mGroupMenuItem != null) {
            mGroupMenuItem.setTitle(name);
        }
    }

    /** 供适配器在切换预览项组后刷新工具栏组名与底部播放按钮标签（切换不经过 onPageSelected，需显式刷新）。 */
    void refreshGroupName() {
        updateMenuGroupName();
        if (mViewPager != null && mAdapter != null) {
            int pos = mViewPager.getCurrentItem();
            HistoryPOJO history = mAdapter.getItem(pos);
            if (history != null) {
                applyPlayButtonLabels(history);
            }
        }
    }

    /** 例句内单词点击：跳转到指定时间戳的卡片（平滑滚动）。 */
    void jumpToCard(long timestamp) {
        if (mAdapter == null || mViewPager == null) {
            return;
        }
        int pos = mAdapter.findPositionByTimestamp(timestamp);
        if (pos >= 0 && pos != mViewPager.getCurrentItem()) {
            mViewPager.setCurrentItem(pos, true);
        }
    }

    /** 播放按钮文本：优先使用当前预览项组里单词/例句区块的自定义标题，未设置则退回默认标签。 */
    private String blockPlayLabel(String blockKey, String groupId) {
        com.mmjang.ankihelper.data.history.HistoryPreviewBlockConfig bc =
                mSettings.getPreviewBlockConfig(groupId, blockKey);
        if (bc != null && !TextUtils.isEmpty(bc.getTitle())) {
            return bc.getTitle();
        }
        if (Settings.PREVIEW_BLOCK_WORD.equals(blockKey)) {
            return getString(R.string.search_scope_word);
        }
        if (Settings.PREVIEW_BLOCK_SENTENCE.equals(blockKey)) {
            return getString(R.string.str_history_detail_sentence);
        }
        return "";
    }

    private void bindPlayButton(TextView btn, String text, String label, boolean isWord) {
        btn.setText(label);
        boolean has = !TextUtils.isEmpty(text);
        btn.setEnabled(has);
        btn.setAlpha(has ? 1f : 0.4f);
        btn.setOnClickListener(v -> {
            // 点击播放按钮同步切换发音评分目标
            mSettings.setHistoryPronunciationTarget(isWord ? "word" : "sentence");
            speak(text);
        });
        btn.setOnLongClickListener(v -> {
            if (has) {
                showVoicePicker(text);
            }
            return true;
        });
    }

    // ==================== 录音发音评分 ====================

    /** 绑定中间录音按钮：单击开始/停止录音，长按切换默认录音选项（例句<->单词）。 */
    private void setupRecordButton() {
        mBtnRecord.setOnClickListener(v -> onRecordButtonClick());
        mBtnRecord.setOnLongClickListener(v -> {
            onRecordTargetSwitch();
            return true;
        });
        // 模型已就绪时提前后台初始化 Whisper，避免首次录音时等待
        prepareWhisperIfReady();
    }

    /** 模型就绪则懒加载并后台初始化 Whisper（只在未创建时执行）。 */
    private void prepareWhisperIfReady() {
        if (mWhisper != null || mWhisperInitializing) {
            return;
        }
        if (!isWhisperTextScore(currentCardLanguage())) {
            return; // 当前卡片语言不用 Whisper 做文本分：不加载模型
        }
        if (!WhisperModelManager.areModelsReady(this)) {
            return;
        }
        mWhisperInitializing = true;
        final String modelDir = WhisperModelManager.getModelDir(this).getPath();
        mWhisper = new WhisperRecognizer(this, modelDir, new WhisperRecognizer.InitListener() {
            @Override
            public void onInitializationFinished() {
                mWhisperInitializing = false;
            }

            @Override
            public void onError(String errorMessage) {
                mWhisperInitializing = false;
                mWhisper = null;
                runOnUiThread(() -> Toast.makeText(HistoryCardActivity.this,
                        errorMessage, Toast.LENGTH_LONG).show());
            }
        });
    }

    /** 单击录音按钮：未在录则开始录音，正在录则结束录音。 */
    private void onRecordButtonClick() {
        if (mRecording) {
            stopRecording();
        } else {
            onRecordDown();
        }
    }

    /** 长按录音按钮：切换默认录音选项（例句 <-> 单词），并用预览项管理的标签名提示。 */
    private void onRecordTargetSwitch() {
        String current = mSettings.getHistoryPronunciationTarget();
        String target = "sentence".equals(current) ? "word" : "sentence";
        mSettings.setHistoryPronunciationTarget(target);
        Toast.makeText(this, getRecordTargetDisplayName(target), Toast.LENGTH_SHORT).show();
    }

    /**
     * 录音目标类型的显示名：优先用预览项管理里用户自定义的区块标题（例句/单词可能被改名），
     * 标题为空时用默认标签。
     */
    private String getRecordTargetDisplayName(String target) {
        boolean sentence = "sentence".equals(target);
        String blockKey = sentence
                ? Settings.PREVIEW_BLOCK_SENTENCE : Settings.PREVIEW_BLOCK_WORD;
        HistoryPreviewBlockConfig cfg = mSettings.getPreviewBlockConfig(blockKey);
        if (cfg != null && cfg.getTitle() != null && !cfg.getTitle().trim().isEmpty()) {
            return cfg.getTitle().trim();
        }
        return getString(sentence
                ? R.string.str_record_target_sentence : R.string.str_record_target_word);
    }

    /**
     * 点击录音按钮：检查权限/模型/初始化后，先弹出评分面板再开始录音；
     * 评分未完成时点击会先中断当前识别再录。
     */
    private void onRecordDown() {
        if (mRecording) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            mPendingRecordAfterPermission = true;
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO);
            return;
        }
        if (isWhisperTextScore(currentCardLanguage())) {
            if (!WhisperModelManager.areModelsReady(this)) {
                promptDownloadModels();
                return;
            }
            if (mWhisper == null || !mWhisper.isInitialized()) {
                prepareWhisperIfReady();
                Toast.makeText(this, R.string.str_record_model_loading, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        // 发音/音素评分尚未完成时点录音：中断在途的 Whisper/TTS/声学评分，立即进入新一轮录音
        if (mRecognizing) {
            cancelPendingScoring();
        }
        // 停掉正在播放的 TTS/音频，避免把标准发音录进去。
        // 必须在面板发起标准发音合成之前：TextToSpeech.stop() 会中断在途的「合成到文件」，
        // 放到 startRecording 里会把面板刚发起的预合成打断，导致缓存永远建不起来。
        if (mTts != null) {
            try {
                mTts.stop();
            } catch (Exception ignored) {
            }
        }
        PlayAudioManager.stop();
        // 先弹出评分面板（标准发音走缓存，可立即显示标准波形）再开始录音：
        // 录音与识别都在面板内进行，退出面板即停止录音并取消识别（见 setOnDismissListener）
        showScoreResult(currentRecordTarget(), isRecordTargetSentence(), null);
        startRecording();
    }

    /** 当前录音目标文本（按设置取单词或例句；无卡片时为 ""）。 */
    private String currentRecordTarget() {
        HistoryPOJO history = mAdapter != null
                ? mAdapter.getItem(mViewPager.getCurrentItem()) : null;
        if (history == null) {
            return "";
        }
        return isRecordTargetSentence() ? history.getSentence() : history.getWord();
    }

    /** 当前录音目标是否是例句（否则为单词）。 */
    private boolean isRecordTargetSentence() {
        return "sentence".equals(mSettings.getHistoryPronunciationTarget());
    }

    /**
     * 放弃当前尚未完成的评分/识别（重录时调用）：递增会话号让在途的 Whisper 结果、
     * 标准发音 TTS 合成回调与声学评分结果全部过期，并清理待消费的评分上下文、恢复录音按钮。
     * 主线程调用。
     */
    private void cancelPendingScoring() {
        mScoringSession++;
        if (mPendingAcousticContext != null) {
            AcousticContext old = mPendingAcousticContext;
            mPendingAcousticContext = null;
            if (old.userWavCopy != null) {
                //noinspection ResultOfMethodCallIgnored
                old.userWavCopy.delete();
            }
        }
        // 丢弃在途的 sherpa 文本分识别
        SherpaTextScore.INSTANCE.cancel();
        // 丢弃尚未开始/待补合成的标准发音，避免其 onDone 误触发新一轮评分
        mPendingStandardSynthText = null;
        mPendingStandardSynthView = null;
        mRecognizing = false;
        if (mBtnRecord != null) {
            mBtnRecord.setEnabled(true);
            mBtnRecord.setAlpha(1f);
        }
        if (mDialogRecordBtn != null) {
            mDialogRecordBtn.setEnabled(true);
            mDialogRecordBtn.setAlpha(1f);
        }
    }

    /** 录音开始/结束时同步主界面与评分对话框两个录音按钮的图标颜色（红=录音中）。 */
    private void setRecordButtonTint(boolean recording) {
        int tint = recording ? 0xFFE53935
                : getResources().getColor(R.color.secondary_text);
        if (mBtnRecord != null) {
            mBtnRecord.setImageTintList(ColorStateList.valueOf(tint));
        }
        if (mDialogRecordBtn != null) {
            mDialogRecordBtn.setImageTintList(ColorStateList.valueOf(tint));
        }
    }

    /** 开始录音（须在主线程调用）。 */
    private void startRecording() {
        final int minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuf <= 0) {
            Toast.makeText(this, R.string.str_record_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            mAudioRecord = new AudioRecord(MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, minBuf * 2);
        } catch (Exception e) {
            Toast.makeText(this, R.string.str_record_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        if (mAudioRecord == null || mAudioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
            if (mAudioRecord != null) {
                mAudioRecord.release();
                mAudioRecord = null;
            }
            Toast.makeText(this, R.string.str_record_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        mRecording = true;
        mPcmBuffer = new ByteArrayOutputStream();
        mAudioRecord.startRecording();
        setRecordButtonTint(true);
        mBtnRecord.setAlpha(1f);
        startRecordBreath();
        // 录音中：用户波形实时从左往右画，清空累积包络
        mLiveAmplitudes.clear();
        if (mCurrentUserWave != null) {
            mCurrentUserWave.setVisibility(View.VISIBLE);
            mCurrentUserWave.setAmplitudes(new float[0]);
        }
        final boolean autoStop = isAutoStopRecordEnabled();
        mRecordThread = new Thread(() -> {
            short[] buf = new short[minBuf / 2];
            long totalSamples = 0;
            long lastVoiceSamples = -1; // 未检测到语音时为 -1（避免开头静音就自动停）
            while (mRecording && !Thread.currentThread().isInterrupted()) {
                int read = mAudioRecord.read(buf, 0, buf.length);
                if (read > 0) {
                    byte[] bytes = new byte[read * 2];
                    ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                    for (int i = 0; i < read; i++) {
                        bb.putShort(buf[i]);
                    }
                    mPcmBuffer.write(bytes, 0, bytes.length);
                    appendLiveAmplitudes(buf, read);
                    if (autoStop) {
                        totalSamples += read;
                        float rms = rmsOf(buf, read);
                        if (rms >= SILENCE_RMS_THRESHOLD) {
                            lastVoiceSamples = totalSamples;
                        } else if (lastVoiceSamples >= 0
                                && (totalSamples - lastVoiceSamples) * 1000L / SAMPLE_RATE
                                >= AUTO_STOP_SILENCE_MS) {
                            // 说完后静音超时：自动结束录音（切回主线程执行停止）
                            runOnUiThread(() -> {
                                if (mRecording) {
                                    stopRecording();
                                }
                            });
                            break;
                        }
                    }
                }
            }
        }, "pronunciation-record");
        mRecordThread.start();
    }

    /** 把当前录音块按 10ms 分段取峰值，追加到实时波形包络并更新用户波形（录音线程调用）。 */
    private void appendLiveAmplitudes(short[] buf, int read) {
        int step = SAMPLE_RATE / 100; // 10ms
        for (int i = 0; i < read; i += step) {
            int end = Math.min(i + step, read);
            float peak = 0f;
            for (int j = i; j < end; j++) {
                float a = Math.abs(buf[j]) / 32768f;
                if (a > peak) {
                    peak = a;
                }
            }
            mLiveAmplitudes.add(peak);
        }
        if (mCurrentUserWave == null) {
            return;
        }
        final float[] arr = new float[mLiveAmplitudes.size()];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = mLiveAmplitudes.get(i);
        }
        runOnUiThread(() -> {
            if (mCurrentUserWave != null) {
                mCurrentUserWave.setAmplitudes(arr);
            }
        });
    }

    /** 计算一段 16bit PCM 的 RMS（归一化到 [-1,1]）。 */
    private static float rmsOf(short[] buf, int len) {
        if (buf == null || len <= 0) {
            return 0f;
        }
        double sumSq = 0.0;
        int n = Math.min(len, buf.length);
        for (int i = 0; i < n; i++) {
            float s = buf[i] / 32768f;
            sumSq += s * s;
        }
        return (float) Math.sqrt(sumSq / n);
    }

    /** 当前录音目标类型是否启用自动停止（静音自动结束）。 */
    private boolean isAutoStopRecordEnabled() {
        String target = mSettings.getHistoryPronunciationTarget();
        return "sentence".equals(target)
                ? mSettings.getHistoryRecordAutoStopSentence()
                : mSettings.getHistoryRecordAutoStopWord();
    }

    /** 停止录音并识别评分（松手时调用）。 */
    private void stopRecording() {
        mRecording = false;
        if (mRecordThread != null) {
            try {
                mRecordThread.join(1000);
            } catch (InterruptedException ignored) {
            }
            mRecordThread = null;
        }
        if (mAudioRecord != null) {
            try {
                mAudioRecord.stop();
            } catch (Exception ignored) {
            }
            mAudioRecord.release();
            mAudioRecord = null;
        }
        stopRecordBreath();
        setRecordButtonTint(false);
        byte[] pcm = mPcmBuffer != null ? mPcmBuffer.toByteArray() : new byte[0];
        mPcmBuffer = null;
        // 少于约 0.1 秒视为没有声音
        if (pcm.length < (SAMPLE_RATE / 10) * 2) {
            restoreRecordWaveImmediately();
            Toast.makeText(this, R.string.str_record_no_voice, Toast.LENGTH_SHORT).show();
            return;
        }
        // 静音/无语音检测：没朗读时不应进入识别评分
        if (!hasVoiceSignal(pcm)) {
            restoreRecordWaveImmediately();
            Toast.makeText(this, R.string.str_record_no_voice, Toast.LENGTH_SHORT).show();
            return;
        }
        File wav = new File(getCacheDir(), "pronunciation_" + System.currentTimeMillis() + ".wav");
        try {
            // 背景降噪 + 剪切多余静音（保留适当静音边距）：
            // 生成的 wav 用于波形显示、回放与声学评分，播放的就是后期剪辑过的录音
            float[] audio = pcmToFloat(pcm);
            float[] clean = NoiseReducer.reduce(audio, SAMPLE_RATE);
            float[] cut = VAD.trimSilence(clean, SAMPLE_RATE);
            writeWavFile(wav, cut, SAMPLE_RATE);
        } catch (IOException e) {
            restoreRecordWaveImmediately();
            Toast.makeText(this, R.string.str_record_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        mRecordWavFile = wav;
        // 录音结束：直接恢复用户波形（录音中已实时绘制，识别完成后会重新填充）
        restoreRecordWaveImmediately();
        recognizeAndScore(pcm, wav);
    }

    /** 恢复用户波形显示（录音中已实时绘制；无有效录音/异常时调用）。 */
    private void restoreRecordWaveImmediately() {
        if (mCurrentUserWave != null) {
            mCurrentUserWave.setVisibility(View.VISIBLE);
            mCurrentUserWave.setAlpha(1f);
        }
    }

    /** 检测 PCM（16bit 单声道小端）是否含实质语音：峰值或 RMS 超过阈值。 */
    private boolean hasVoiceSignal(byte[] pcm) {
        int n = pcm.length / 2;
        if (n <= 0) {
            return false;
        }
        long peakAbs = 0;
        long sumSq = 0;
        for (int i = 0; i < n; i++) {
            short s = (short) ((pcm[i * 2] & 0xFF) | (pcm[i * 2 + 1] << 8));
            int abs = Math.abs(s);
            if (abs > peakAbs) {
                peakAbs = abs;
            }
            sumSq += (long) s * s;
        }
        double peakNorm = (double) peakAbs / 32768.0;
        double rms = Math.sqrt((double) sumSq / n) / 32768.0;
        // 阈值：有明显峰值（约 -20dBFS）或整体 RMS（约 -34dBFS）视为有语音
        return peakNorm > 0.1 || rms > 0.02;
    }

    /** 翻页时停止录音，丢弃本次内容并删除临时文件。 */
    private void stopRecordingAndDiscard() {
        mRecording = false;
        if (mRecordThread != null) {
            try {
                mRecordThread.join(500);
            } catch (InterruptedException ignored) {
            }
            mRecordThread = null;
        }
        if (mAudioRecord != null) {
            try {
                mAudioRecord.stop();
            } catch (Exception ignored) {
            }
            mAudioRecord.release();
            mAudioRecord = null;
        }
        mPcmBuffer = null;
        stopRecordBreath();
        restoreRecordWaveImmediately();
        mBtnRecord.setImageTintList(
                ColorStateList.valueOf(getResources().getColor(R.color.secondary_text)));
        if (mRecordWavFile != null && mRecordWavFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            mRecordWavFile.delete();
            mRecordWavFile = null;
        }
    }

    /** 录音中让两个录音按钮做呼吸灯动画（缩放+明暗），替代原屏幕中间红点脉冲。 */
    private void startRecordBreath() {
        cancelRecordAnimations();
        addRecordBreath(mBtnRecord);
        addRecordBreath(mDialogRecordBtn);
    }

    private void addRecordBreath(View v) {
        if (v == null) {
            return;
        }
        v.setScaleX(1f);
        v.setScaleY(1f);
        // 呼吸灯：快速放大（忽大）+ 慢速张弛还原，模拟呼吸节奏
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(2600);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.addUpdateListener(anim -> {
            float t = anim.getAnimatedFraction();
            float scale;
            if (t < 0.35f) {
                // 快速放大（约占 35% 周期，easeOutCubic 先快后慢）
                float p = t / 0.35f;
                float e = 1f - (float) Math.pow(1f - p, 3f);
                scale = 1f + 0.25f * e;
            } else {
                // 慢速还原（约占 65% 周期，easeInOut 张弛）
                float p = (t - 0.35f) / 0.65f;
                float e = p < 0.5f
                        ? 2f * p * p
                        : 1f - (float) Math.pow(-2f * p + 2f, 2f) / 2f;
                scale = 1.25f - 0.25f * e;
            }
            v.setScaleX(scale);
            v.setScaleY(scale);
            // 暗明交错：放大时变明，还原时变暗（alpha 随缩放线性映射）
            float alpha = 0.45f + (scale - 1f) / 0.25f * 0.55f;
            v.setAlpha(Math.min(1f, Math.max(0f, alpha)));
        });
        a.start();
        mRecordBreathAnimators.add(a);
    }

    /** 停止录音：取消呼吸动画，从当前状态平滑收尾到静止（避免画面仓促）。 */
    private void stopRecordBreath() {
        for (ValueAnimator a : mRecordBreathAnimators) {
            a.cancel();
        }
        mRecordBreathAnimators.clear();
        settleBreath(mBtnRecord);
        settleBreath(mDialogRecordBtn);
    }

    /** 从当前缩放/透明度平滑过渡到静止（300ms easeOut）。 */
    private void settleBreath(final View v) {
        if (v == null) {
            return;
        }
        final float startScale = v.getScaleX();
        final float startAlpha = v.getAlpha();
        if (startScale == 1f && startAlpha == 1f) {
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(300);
        a.addUpdateListener(anim -> {
            float t = anim.getAnimatedFraction();
            float ease = 1f - (1f - t) * (1f - t); // easeOut
            float scale = startScale + (1f - startScale) * ease;
            v.setScaleX(scale);
            v.setScaleY(scale);
            v.setAlpha(startAlpha + (1f - startAlpha) * ease);
        });
        a.start();
        mRecordSettleAnimators.add(a);
    }

    /** 立即取消所有录音动画并恢复按钮（用于重新开始或页面销毁）。 */
    private void cancelRecordAnimations() {
        for (ValueAnimator a : mRecordBreathAnimators) {
            a.cancel();
        }
        mRecordBreathAnimators.clear();
        for (ValueAnimator a : mRecordSettleAnimators) {
            a.cancel();
        }
        mRecordSettleAnimators.clear();
        resetRecordButton(mBtnRecord);
        resetRecordButton(mDialogRecordBtn);
    }

    private void resetRecordButton(View v) {
        if (v == null) {
            return;
        }
        v.setAlpha(1f);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

    /** 识别并评分（后台线程）。 */
    private void recognizeAndScore(byte[] pcm, final File wavFile) {
        HistoryPOJO history = mAdapter != null
                ? mAdapter.getItem(mViewPager.getCurrentItem()) : null;
        final boolean targetSentence = isRecordTargetSentence();
        final String target = history == null ? ""
                : (targetSentence ? history.getSentence() : history.getWord());
        // 语言判断只依据整句例句，不依据单词（单词判语言不可靠）。例句为空时才退回目标文本。
        final String sentence = history != null ? history.getSentence() : null;
        mCurrentLangRef = (sentence != null && !sentence.trim().isEmpty()) ? sentence
                : ((target != null && !target.trim().isEmpty()) ? target : null);
        // 语言口径与卡片一致（显式指定 → 组语言 → 文本识别），
        // 否则改了卡片语言，Whisper/文本分仍按旧语言跑
        final String lang = currentCardLanguage();
        // 新一轮评分会话：所有异步回调携带本号，重录/取消时递增使其过期
        final int session = ++mScoringSession;

        // 评分进行中：禁用录音按钮，避免重录竞态（声学评分与 Whisper 并行完成后恢复）
        mRecognizing = true;
        mBtnRecord.setEnabled(false);
        mBtnRecord.setAlpha(0.5f);

        // 立即弹出评分对话框并启动 TTS 合成（与 Whisper 识别并行，减少等待）
        showScoreResult(target, targetSentence, wavFile);

        // 用户录音副本复制失败等导致无法评分：立即恢复录音可用
        if (mPendingAcousticContext == null) {
            mRecognizing = false;
            mBtnRecord.setEnabled(true);
            mBtnRecord.setAlpha(1f);
            return;
        }

        // 文本分识别来源：关闭（不做文本分）/ Whisper（内置）/ 该语言的 sherpa 模型
        final String textScoreChoice = mSettings.getHistoryTextScoreChoice(lang);
        if (Settings.TEXT_SCORE_WHISPER.equals(textScoreChoice)
                && mWhisper != null && mWhisper.isInitialized()) {
            final float[] audio = new float[pcm.length / 2];
            ByteBuffer bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < audio.length; i++) {
                audio[i] = bb.getShort() / 32768f;
            }
            mWhisper.recognize(audio, lang, new WhisperResultListener() {
                @Override
                public void onResult(String text, double confidenceScore) {
                    runOnUiThread(() -> {
                        // 会话已取消/重录：丢弃过期结果，避免旧识别污染新一轮评分 UI
                        if (isFinishing() || isDestroyed() || session != mScoringSession) {
                            return;
                        }
                        applyRecognizedText(text, target, targetSentence);
                    });
                }

                @Override
                public void onError(String errorMessage) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed() || session != mScoringSession) {
                            return;
                        }
                        onTextScoreFailed();
                    });
                }
            });
        } else if (isSherpaTextScore(textScoreChoice)) {
            SherpaTextScore.INSTANCE.recognize(this, textScoreChoice, pcm,
                    new SherpaTextScore.Callback() {
                        @Override
                        public void onResult(String text) {
                            // SherpaTextScore 已在主线程回调
                            if (isFinishing() || isDestroyed() || session != mScoringSession) {
                                return;
                            }
                            applyRecognizedText(text, target, targetSentence);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            if (isFinishing() || isDestroyed() || session != mScoringSession) {
                                return;
                            }
                            onTextScoreFailed();
                        }
                    });
        } else {
            // 关闭文本分（或 Whisper 不可用）：标记文本分不可得，避免「等待识别」状态卡住录音按钮
            AcousticContext ctx = mPendingAcousticContext;
            if (ctx != null) {
                ctx.recognized = "";
                ctx.textScore = -1;
                scoringFinishedIfDone(ctx);
            }
        }
    }

    /** 该语言的文本分来源是否是内置 Whisper。 */
    private boolean isWhisperTextScore(String lang) {
        return Settings.TEXT_SCORE_WHISPER.equals(mSettings.getHistoryTextScoreChoice(lang));
    }

    /** 文本分来源是否是 sherpa 模型（既不是关闭也不是 Whisper，值即模型 id）。 */
    private static boolean isSherpaTextScore(String choice) {
        return choice != null && !Settings.TEXT_SCORE_OFF.equals(choice)
                && !Settings.TEXT_SCORE_WHISPER.equals(choice);
    }

    /** 识别失败：放弃文本分但保留声学音素分。 */
    private void onTextScoreFailed() {
        AcousticContext ctx = mPendingAcousticContext;
        if (ctx != null) {
            ctx.recognized = "";
            ctx.textScore = -1;
            refreshScoreText(ctx);
            scoringFinishedIfDone(ctx);
        }
        Toast.makeText(HistoryCardActivity.this,
                R.string.str_record_failed, Toast.LENGTH_SHORT).show();
    }

    /** 识别结果（Whisper 或 sherpa）到达：写入 ctx 并刷新分数文本（不触发评分链，评分已并行进行）。 */
    private void applyRecognizedText(String text, String target, boolean targetSentence) {
        AcousticContext ctx = mPendingAcousticContext;
        if (ctx == null) {
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            // 识别为空：视为未朗读，但保留已进行的声学音素评分
            ctx.recognized = "";
            ctx.textScore = -1;
        } else {
            ctx.recognized = text;
            ctx.textScore = PronunciationScorer.score(text, target,
                    targetSentence ? PronunciationScorer.TARGET_SENTENCE
                            : PronunciationScorer.TARGET_WORD);
        }
        refreshScoreText(ctx);
        scoringFinishedIfDone(ctx);
    }

    /**
     * 声学评分与（可选的）Whisper 文本分都完成后恢复录音可用（评分期间禁用以避免重录竞态）。
     * 主线程调用。
     */
    private void scoringFinishedIfDone(AcousticContext ctx) {
        if (ctx == null) {
            return;
        }
        boolean textDone = !ctx.wantTextScore || ctx.recognized != null;
        if (mRecognizing && ctx.acousticScore >= 0 && textDone) {
            mRecognizing = false;
            mBtnRecord.setEnabled(true);
            mBtnRecord.setAlpha(1f);
        }
    }

    /**
     * 展示评分结果：若无对话框则创建；若已有评分对话框（重录）则复用其内容原地更新。
     */
    private void showScoreResult(String target, boolean targetSentence, final File wavFile) {
        if (mRecordDialog == null || !mRecordDialog.isShowing()) {
            final View content = getLayoutInflater().inflate(R.layout.dialog_record_result, null);
            BottomSheetDialog dialog = new BottomSheetDialog(this);
            dialog.setContentView(content);
            dialog.setOnDismissListener(d -> {
                // 退出面板：立即停止并丢弃正在进行的录音，同时取消在途的识别/声学评分
                if (mRecording) {
                    stopRecordingAndDiscard();
                }
                cancelPendingScoring();
                // 原录音文件保留到对话框关闭再删除
                if (mLastRecordWav != null && mLastRecordWav.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    mLastRecordWav.delete();
                }
                mLastRecordWav = null;
                mRecordDialog = null;
                mRecordDialogContent = null;
            });
            mRecordDialog = dialog;
            mRecordDialogContent = content;
            bindRecordDialogButtons(content, dialog);
            dialog.show();
        }
        populateRecordContent(mRecordDialogContent, target, targetSentence, wavFile);
    }

    /** 绑定对话框底部按钮：标准(播放标准)/录音(长按录音)/跟读(播放录音)。 */
    private void bindRecordDialogButtons(final View content, final BottomSheetDialog dialog) {
        final WaveformView wfUser = content.findViewById(R.id.waveform_user);
        final WaveformView wfStandard = content.findViewById(R.id.waveform_standard);
        mCurrentStandardWave = wfStandard;
        mCurrentUserWave = wfUser;

        // 音素评分中的单词点击朗读；滑动选择连续词后整段朗读
        PhonemeScoreView phonemeView = content.findViewById(R.id.phoneme_score);
        if (phonemeView != null) {
            mPhonemeScoreView = phonemeView;
            phonemeView.setOnWordClickListener(this::playWordRange);
            phonemeView.setOnWordRangeSelectedListener(this::playWordRange);
        }

        TextView btnStandard = content.findViewById(R.id.btn_wave_standard);
        if (btnStandard != null) {
            btnStandard.setOnClickListener(v -> {
                if (mLastStandardPronWav != null && mLastStandardPronWav.exists()) {
                    mLastPlayedStandard = true;
                    wfStandard.resetScrollMode();
                    // 滑标显示且有 A-B 区间时只朗读区间内容；波形内容不在区间内则不朗读
                    float aData = wfStandard.getRepeatA();
                    float bData = wfStandard.getRepeatB();
                    float eff = wfStandard.getEffectiveData();
                    if (bData > aData && eff > 0f && wfStandard.isRepeatVisible()) {
                        if (aData >= eff) {
                            mPlayingRange = false;
                            return; // 标准波形有效内容不在 A-B 区间内，不朗读、不刷新
                        }
                        mPlayingRange = true;
                        playWaveform(wfStandard, mLastStandardPronWav, aData / eff);
                    } else {
                        mPlayingRange = false;
                        playWaveform(wfStandard, mLastStandardPronWav);
                    }
                } else {
                    Toast.makeText(this, R.string.str_record_failed, Toast.LENGTH_SHORT).show();
                }
            });
        }

        ImageButton btnRecord = content.findViewById(R.id.btn_wave_record);
        if (btnRecord != null) {
            mDialogRecordBtn = btnRecord;
            btnRecord.setOnClickListener(v -> onRecordButtonClick());
            btnRecord.setOnLongClickListener(v -> {
                onRecordTargetSwitch();
                return true;
            });
        }

        TextView btnReplay = content.findViewById(R.id.btn_wave_replay);
        if (btnReplay != null) {
            btnReplay.setOnClickListener(v -> {
                if (mLastRecordWav != null && mLastRecordWav.exists()) {
                    mLastPlayedStandard = false;
                    wfUser.resetScrollMode();
                    // 滑标显示且有 A-B 区间时只朗读区间内容；波形内容不在区间内则不朗读
                    float aData = wfUser.getRepeatA();
                    float bData = wfUser.getRepeatB();
                    float eff = wfUser.getEffectiveData();
                    if (bData > aData && eff > 0f && wfUser.isRepeatVisible()) {
                        if (aData >= eff) {
                            mPlayingRange = false;
                            return; // 录音波形有效内容不在 A-B 区间内，不朗读、不刷新
                        }
                        mPlayingRange = true;
                        playWaveform(wfUser, mLastRecordWav,
                                recordSeekProgress(aData / eff, eff));
                    } else {
                        mPlayingRange = false;
                        playWaveform(wfUser, mLastRecordWav);
                    }
                } else {
                    Toast.makeText(this, R.string.str_record_no_voice, Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    /** 填充评分对话框内容（分数、主题、波形、评分上下文、标准发音合成）。 */
    private void populateRecordContent(View content, String target,
                                       boolean targetSentence, final File wavFile) {
        // 文本分开启（Whisper 或 sherpa）时文本/音素两行占位同现，后续由识别结果或声学评分逐行刷新
        boolean textScoreOn = !Settings.TEXT_SCORE_OFF
                .equals(mSettings.getHistoryTextScoreChoice(currentCardLanguage()));
        ((TextView) content.findViewById(R.id.tv_record_score)).setText(
                textScoreOn
                        ? getString(R.string.str_record_text_label) + ": "
                            + getString(R.string.str_record_recognizing) + "\n"
                            + getString(R.string.str_record_phoneme_label) + ": "
                            + getString(R.string.str_record_phoneme_analyzing)
                        : getString(R.string.str_record_phoneme_analyzing));

        // 波形区配色：背景不再用主题色。
        // 浅色：珊瑚红/薄荷绿 + 70%~85% 透明度，叠加处自然融合出橙黄色调；
        // 深色：亮洋红/青 + 高透明度 + 白色外发光，避免暗底浑浊。
        boolean dark = DarkModeUtils.isDarkMode(this);
        int standardColor;
        int userColor;
        if (isInkTheme()) {
            // 墨水屏：颜色唯一表达是灰度（明暗）。标准=浅灰、用户=深灰，
            // 用户波形降低透明度，让下层的浅灰透出，叠加处呈现中间灰（三种明度）。
            if (dark) {
                standardColor = 0xE6E0E0E0; // 亮灰（标准，更实）
                userColor = 0x8C707070;     // 暗灰（用户，半透明让叠加呈中灰）
            } else {
                standardColor = 0xD9B8B8B8; // 浅灰（标准，更实）
                userColor = 0x8C404040;     // 深灰（用户，半透明让叠加呈中灰）
            }
        } else {
            // 浅色/深色统一用白天配色（薄荷绿/珊瑚红），暗黑由系统/页面背景自动转暗，克制专业
            standardColor = 0xC24DB6AC; // 薄荷绿/蓝绿（76% 透明度）
            userColor = 0xC2E0524F;     // 珊瑚红/朱红（76% 透明度）
        }
        View waveBg = content.findViewById(R.id.wave_bg_container);
        if (waveBg != null) {
            // 非墨水屏不设背景框，波形直接浮在页面背景上（浅色为白、深色为深，系统自动适配）
            waveBg.setBackground(isInkTheme() ? createInkBg(dark) : null);
        }
        final WaveformView wfUser = content.findViewById(R.id.waveform_user);
        final WaveformView wfStandard = content.findViewById(R.id.waveform_standard);
        wfUser.setWaveColor(userColor);
        wfUser.setAmplitudes(extractAmplitudes(wavFile, 64));
        wfStandard.setWaveColor(standardColor);
        // 不使用外发光，保持克制；墨水屏画极细虚线网格（时间轴）
        if (isInkTheme()) {
            int gridColor = dark ? 0x40FFFFFF : 0x26888888;
            wfStandard.setShowGrid(true, gridColor);
            wfUser.setShowGrid(false, 0);
        } else {
            wfStandard.setShowGrid(false, 0);
            wfUser.setShowGrid(false, 0);
        }
        mCurrentStandardWave = wfStandard;
        mCurrentUserWave = wfUser;

        // 底部按钮文字颜色与各自波形一致
        TextView btnStandard = content.findViewById(R.id.btn_wave_standard);
        if (btnStandard != null) {
            btnStandard.setTextColor(0xFF000000 | (standardColor & 0x00FFFFFF));
        }
        TextView btnReplay = content.findViewById(R.id.btn_wave_replay);
        if (btnReplay != null) {
            btnReplay.setTextColor(0xFF000000 | (userColor & 0x00FFFFFF));
        }

        // 更新当前录音文件引用（跟读按钮用）；重录时删除上一次录音文件
        if (mLastRecordWav != null && mLastRecordWav != wavFile && mLastRecordWav.exists()) {
            //noinspection ResultOfMethodCallIgnored
            mLastRecordWav.delete();
        }
        mLastRecordWav = wavFile;

        // 为声学音素评分准备用户录音副本（原文件在对话框关闭时删除）；同时丢弃上一次未消费的评分上下文
        if (mPendingAcousticContext != null && mPendingAcousticContext.userWavCopy != null) {
            //noinspection ResultOfMethodCallIgnored
            mPendingAcousticContext.userWavCopy.delete();
        }
        mPendingAcousticContext = null;
        if (wavFile != null && wavFile.exists()) {
            File userCopy = new File(getCacheDir(),
                    USER_COPY_PREFIX + System.currentTimeMillis() + ".wav");
            if (copyFile(wavFile, userCopy)) {
                mPendingAcousticContext = new AcousticContext(userCopy, target, mCurrentLangRef,
                        !targetSentence,
                        textScoreOn,
                        (TextView) content.findViewById(R.id.tv_record_score),
                        (PhonemeScoreView) content.findViewById(R.id.phoneme_score),
                        wfStandard, wfUser);
            }
        }

        // TTS 合成标准发音，完成后填充标准波形（TTS 未就绪则等就绪后补合成）
        initTtsIfNeeded();
        if (mTtsReady) {
            synthesizeStandardPronunciation(target, wfStandard);
        } else {
            mPendingStandardSynthText = target;
            mPendingStandardSynthView = wfStandard;
        }
    }

    /**
     * 后台执行 CTC 音素评分：用 CTC 声学模型（wav2vec2）分别对标准发音与用户录音
     * 做强制对齐，在音素片段上计算置信度得分。标准发音合成完成后触发。
     * 仅支持配置了 CTC 音素模型 + 音素词典的语言，否则降级为文本分。
     */
    private void runAcousticScoring(final String standardWavPath, final AcousticContext ctx,
                                    final int session) {
        if (ctx == null || ctx.userWavCopy == null || standardWavPath == null) {
            return;
        }
        mAcousticExecutor.execute(() -> {
            if (isFinishing() || isDestroyed() || session != mScoringSession) {
                deleteQuietly(ctx.userWavCopy);
                return;
            }
            ScoreResult result = null;
            try {
                // 实际评分语言：以例句为语言判定参考（短单词判语言不可靠，不参与判定）。
                // 若该语言当前无法评分（模型/词典未就绪），回退到其它已就绪的评分语言。
                String langRefText = (ctx.langRef != null && !ctx.langRef.trim().isEmpty())
                        ? ctx.langRef : ctx.target;
                String lang = resolveScoringLang(langRefText);
                ctx.phonemeLang = lang;
                // 有 CTC 音素模型才做音素评分；中文字级评分不需要音素词典，其余语言需词典
                boolean hasModel = PhonemeCtcModelManager.getModelsForLang(lang).size() > 0;
                boolean needDict = LanguageProfiles.requiresPhonemeDict(lang);
                boolean supported = hasModel
                        && (!needDict || PhonemeDictManager.getDictsForLang(lang).size() > 0);
                if (ctx.target == null || ctx.target.trim().isEmpty() || !supported) {
                    // 无模型/无词典的语言：不查音素，降级为纯文本分（若有）
                    int t = Math.max(0, ctx.textScore);
                    result = new ScoreResult(t, t, t, false, null);
                } else {
                    if (mCollins == null) {
                        mCollins = new Collins(HistoryCardActivity.this);
                    }
                    if (mOde2 == null) {
                        mOde2 = new Ode2(HistoryCardActivity.this);
                    }
                    // 按当前语言选择音素词典（用户可通过卡片菜单切换；未选择则默认该语言第一本）
                    String dictKey = currentDictKey(lang);
                    Map<String, String> extDict = null;
                    if (dictKey != null
                            && PhonemeDictManager.isDictReady(HistoryCardActivity.this, dictKey)) {
                        extDict = PhonemeDictManager.loadDict(HistoryCardActivity.this, dictKey);
                    }
                    // 用 cleanText 后的目标做解析：去掉 HTML 标签，避免中文逐字切分被标签字符污染
                    List<WordPhonemes> words = PhonemeLookup.resolve(
                            cleanText(ctx.target), mCollins, mOde2, extDict,
                            LanguageProfiles.usesBuiltinPhonemeDict(lang));
                    if (words.isEmpty()) {
                        int text = Math.max(0, ctx.textScore);
                        String reason = null;
                        if (LanguageProfiles.requiresPhonemeDict(lang)) {
                            String dk = currentDictKey(lang);
                            if (dk == null || !PhonemeDictManager.isDictReady(
                                    HistoryCardActivity.this, dk)) {
                                reason = getString(R.string.str_record_phoneme_dict_missing,
                                        phonemeLangName(lang));
                            }
                        }
                        result = new ScoreResult(text, text, text, false, null,
                                null, null, reason);
                    } else {
                        WavReader.WavData standard = WavReader.read(new File(standardWavPath));
                        WavReader.WavData user = WavReader.read(ctx.userWavCopy);
                        // CTC 强制对齐音素评分（神经网络声学模型）
                        result = CtcPhonemeScorer.score(
                                HistoryCardActivity.this, lang, standard, user,
                                words, ctx.isWord, ctx.textScore);
                    }
                }
            } catch (Exception ignored) {
                // 任何异常都降级为文本分
                int text = Math.max(0, ctx.textScore);
                result = new ScoreResult(text, text, text, false, null);
            } finally {
                deleteQuietly(ctx.userWavCopy);
            }
            final ScoreResult finalResult = result;
            runOnUiThread(() -> {
                // 已重录/取消：过期结果不更新 UI，也不碰新的评分上下文
                if (isFinishing() || isDestroyed() || finalResult == null
                        || session != mScoringSession || ctx != mPendingAcousticContext) {
                    return;
                }
                updateScoreUi(finalResult, ctx);
            });
        });
    }

    /**
     * 声学评分完成：把结果写入 ctx 并着色音素；分数文本统一由 {@link #refreshScoreText} 刷新
     * （若文本分尚未到达，总分稍后由 {@link #applyRecognizedText} 补全）。
     */
    private void updateScoreUi(ScoreResult result, AcousticContext ctx) {
        ctx.result = result;
        ctx.acousticScore = result.acousticScore;
        boolean available = result.available && result.words != null && !result.words.isEmpty();
        if (ctx.phonemeView != null) {
            if (available) {
                String sentence = ctx.target == null ? "" : cleanText(ctx.target);
                String lang = resolveCtxLang(ctx);
                if (LanguageProfiles.tokenizeByCharacter(lang)) {
                    // 中文：单词与例句统一按字/单元着色（无空格分词）
                    ctx.phonemeView.setUnitsColored(sentence, result.words);
                } else if (ctx.isWord) {
                    // 英文单词评分：逐词逐音素展示
                    ctx.phonemeView.setWordPhonemeScores(result.words);
                } else {
                    // 英文例句评分：显示完整例句（含标点），逐词着色
                    ctx.phonemeView.setSentenceColored(sentence, result.words);
                }
                ctx.phonemeView.setVisibility(View.VISIBLE);
            } else {
                ctx.phonemeView.setVisibility(View.GONE);
            }
        }
        refreshScoreText(ctx);
        scoringFinishedIfDone(ctx);
    }

    /**
     * 刷新分数文本。Whisper 启用时，「发音评分」与「音素评分」两行始终并排展示，
     * 各自按自身状态占位（识别中/分析中/不可用），避免只显示其中一行造成“评分已完成”的错觉，
     * 用户误以为可重录时录音键其实仍被禁用。禁用 Whisper 时只展示音素分。
     */
    private void refreshScoreText(AcousticContext ctx) {
        if (ctx == null || ctx.scoreView == null) {
            return;
        }
        ScoreResult result = ctx.result;
        boolean available = result != null && result.available
                && result.words != null && !result.words.isEmpty();
        String msg;
        if (ctx.wantTextScore) {
            String scoreTitle = getString(R.string.str_record_text_label);
            String phonemeTitle = getString(R.string.str_record_phoneme_label);

            // 文本分与音素分各打各的：识别未返回时占位“识别中”；返回但为空时占位“—”
            String scoreValue;
            if (ctx.recognized != null && ctx.hasTextScore()) {
                scoreValue = String.valueOf(ctx.textScore);
            } else if (ctx.recognized != null) {
                scoreValue = "—";
            } else {
                scoreValue = getString(R.string.str_record_recognizing);
            }

            // 音素评分：声学仍在分析时占位“分析中”；模型缺失/降级时给出明确状态
            String phonemeValue;
            if (available) {
                phonemeValue = String.valueOf(ctx.acousticScore);
            } else if (result == null && ctx.acousticScore < 0) {
                phonemeValue = getString(R.string.str_record_phoneme_analyzing);
            } else if (!PhonemeCtcModelManager.isModelReady(this, resolveCtxLang(ctx))) {
                phonemeValue = getString(R.string.str_record_phoneme_model_missing);
            } else {
                phonemeValue = "—";
            }

            msg = scoreTitle + ": " + scoreValue;
            if (ctx.recognized != null && !ctx.recognized.isEmpty()) {
                // 识别结果插在文本分与音素分之间
                msg += "\n" + getString(R.string.str_record_recognized) + ": "
                        + ctx.recognized;
            }
            msg += "\n" + phonemeTitle + ": " + phonemeValue;
            if (ctx.recognized != null && ctx.recognized.isEmpty()) {
                // 识别为空：仍保留文本/音素两行，末行提示未识别到语音
                msg += "\n" + getString(R.string.str_record_no_voice);
            }
        } else {
            // 禁用 Whisper：只展示音素分
            if (available) {
                msg = getString(R.string.str_record_phoneme_label)
                        + ": " + ctx.acousticScore;
            } else if (!PhonemeCtcModelManager.isModelReady(this, resolveCtxLang(ctx))) {
                msg = getString(R.string.str_record_phoneme_model_missing);
            } else {
                msg = getString(R.string.str_record_phoneme_analyzing);
            }
        }
        if (result != null && result.reason != null) {
            msg += "\n" + result.reason;
        }
        ctx.scoreView.setText(msg);
    }

    /**
     * TTS 无法合成标准发音时：放弃音素评分，但保留 ctx 与在途的文本识别（须在主线程调用）。
     * 不能在这里丢弃 mPendingAcousticContext——文本识别通常比 TTS 慢，丢弃会让随后到达的识别结果
     * 在 applyRecognizedText 里被当成过期数据无视，scoringFinishedIfDone 再也不会被调用，
     * 录音按钮就永久停在禁用态。ctx 改由重录/新会话/面板关闭统一清理。
     */
    private void abortPendingAcoustic() {
        AcousticContext ctx = mPendingAcousticContext;
        if (ctx == null) {
            return;
        }
        ctx.acousticScore = 0;
        ctx.result = new ScoreResult(0, 0, 0, false, null, null, null,
                getString(R.string.str_record_failed));
        updateScoreUi(ctx.result, ctx);
    }

    /** 波形中第一个有声帧的起始时间（毫秒）；无语音段返回 0。 */
    private static int leadSilenceMs(float[] samples, int sampleRate) {
        if (samples == null || sampleRate <= 0) {
            return 0;
        }
        int[][] segs = VAD.wordSegments(samples, sampleRate);
        if (segs.length == 0) {
            return 0;
        }
        int shift = (int) (sampleRate * 0.010);
        return segs[0][0] * shift * 1000 / sampleRate;
    }

    /** 下采样时域采样到 n 点，每段取绝对值最大的样本（带符号），保留真实震荡。 */
    private static float[] downsampleSamples(float[] samples, int n) {
        if (samples == null || samples.length == 0 || n <= 0) {
            return new float[0];
        }
        if (samples.length <= n) {
            return samples.clone();
        }
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            int start = (int) ((long) i * samples.length / n);
            int end = (int) ((long) (i + 1) * samples.length / n);
            if (end <= start) {
                end = start + 1;
            }
            float maxAbs = 0f;
            float peakVal = 0f;
            for (int k = start; k < end && k < samples.length; k++) {
                float a = Math.abs(samples[k]);
                if (a > maxAbs) {
                    maxAbs = a;
                    peakVal = samples[k];
                }
            }
            out[i] = peakVal;
        }
        return out;
    }

    /** 去除直流偏置（DC offset）：减去整体均值，使波形围绕零轴对称。 */
    private static float[] removeDcOffset(float[] samples) {
        if (samples == null || samples.length < 2) {
            return samples;
        }
        double mean = 0d;
        for (float v : samples) {
            mean += v;
        }
        mean /= samples.length;
        if (Math.abs(mean) < 0.0001) {
            return samples;
        }
        float[] out = new float[samples.length];
        for (int i = 0; i < samples.length; i++) {
            out[i] = samples[i] - (float) mean;
        }
        return out;
    }

    /** 时域采样归一化到 -1~1（峰值=1）。 */
    private static float[] normalizeSamples(float[] samples) {
        if (samples == null || samples.length == 0) {
            return samples;
        }
        float max = 0f;
        for (float v : samples) {
            float a = Math.abs(v);
            if (a > max) {
                max = a;
            }
        }
        if (max <= 0.01f) {
            return samples;
        }
        float[] out = new float[samples.length];
        for (int i = 0; i < samples.length; i++) {
            out[i] = samples[i] / max;
        }
        return out;
    }

    /** TTS 合成完成后，先按标准时间轴做线性对齐显示波形（评分失败也保底对齐）。 */
    private void displayAlignedWaveforms(final String standardWavPath, final AcousticContext ctx) {
        if (ctx == null || standardWavPath == null) {
            return;
        }
        mAcousticExecutor.execute(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            try {
                WavReader.WavData std = WavReader.read(new File(standardWavPath));
                WavReader.WavData user = WavReader.read(ctx.userWavCopy);
                // 以 TTS 波形为标准（保留原样）；用户录音剪切多余静音但保留静音边距。
                // 去除直流偏置，避免波形整体偏上/偏下导致上下显示不完整（标准与录音统一处理）
                float[] stdSamples = removeDcOffset(std.samples);
                float[] usrSamples = removeDcOffset(VAD.trimSilence(user.samples, user.sampleRate));
                // 固定时间分辨率生成波形点（每 2ms 一个点），长例句波形自然变长可滚动、不压缩
                int stdMs = (int) (stdSamples.length * 1000L / std.sampleRate);
                int usrMs = (int) (usrSamples.length * 1000L / user.sampleRate);
                if (stdMs <= 0) {
                    return;
                }
                int stdPoints = Math.max(4, (int) (stdMs / 2f));
                int usrPointsEff = Math.max(1, (int) (usrMs / 2f));
                float[] stdDown = downsampleSamples(stdSamples, stdPoints);
                float[] usrDown = downsampleSamples(usrSamples, usrPointsEff);
                // 开头静音以标准波形为准：把录音波形第一个音素平移到与标准波形第一个音素对齐
                int stdLeadMs = leadSilenceMs(stdSamples, std.sampleRate);
                int usrLeadMs = leadSilenceMs(usrSamples, user.sampleRate);
                final int shift = (stdLeadMs - usrLeadMs) / 2; // 波形点（正=右移）
                float[] usrWave = new float[stdPoints];
                int usrEndPoints;
                if (shift >= 0) {
                    int copyLen = Math.min(usrPointsEff, stdPoints - shift);
                    if (copyLen > 0) {
                        System.arraycopy(usrDown, 0, usrWave, shift, copyLen);
                    }
                    usrEndPoints = shift + copyLen;
                } else {
                    int srcOffset = -shift;
                    int copyLen = Math.min(usrPointsEff - srcOffset, stdPoints);
                    if (copyLen > 0) {
                        System.arraycopy(usrDown, srcOffset, usrWave, 0, copyLen);
                    }
                    usrEndPoints = Math.max(0, copyLen);
                }
                final float[] fStd = normalizeSamples(stdDown);
                final float[] fUser = normalizeSamples(usrWave);
                final float usrRatio = Math.max(0f, Math.min(1f, (float) usrEndPoints / stdPoints));
                final int stdPointsFinal = stdPoints;
                // 录音播放定位换算：原始录音时长与 trimSilence 裁剪起点（波形开头=原始录音的该时刻）
                final int recOrigMs = (int) (user.samples.length * 1000L / user.sampleRate);
                final int recTrimStartMs = Math.max(0,
                        leadSilenceMs(user.samples, user.sampleRate) - 100);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    mRecOrigMs = recOrigMs;
                    mRecTrimStartMs = recTrimStartMs;
                    mRecShiftPoints = shift;
                    if (ctx.standardWave != null) {
                        ctx.standardWave.setSamples(fStd);
                        ctx.standardWave.setActiveRatio(1f);
                    }
                    if (ctx.userWave != null) {
                        ctx.userWave.setSamples(fUser);
                        ctx.userWave.setActiveRatio(usrRatio);
                    }
                    setupWaveInteractions(ctx.standardWave, ctx.userWave, stdPointsFinal);
                });
            } catch (Exception ignored) {
            }
        });
    }

    /** 设置波形交互：滚动联动、点击定位跳跃播放、自适应缩放（短波形铺满、长波形可滚动）。 */
    private void setupWaveInteractions(final WaveformView standard, final WaveformView user, final int stdPoints) {
        if (standard == null || user == null) {
            return;
        }
        standard.setOnSeekListener(progress -> onWaveSeek(standard, progress));
        user.setOnSeekListener(progress -> onWaveSeek(user, progress));
        standard.setOnScrollListener(user::syncScrollOffset);
        user.setOnScrollListener(standard::syncScrollOffset);
        // A-B 复读：滑标范围取标准与录音中较长者；默认 a=0（左）、b=范围末尾（右）
        float abMax = Math.max(standard.getEffectiveData(), user.getEffectiveData());
        if (abMax > 0f) {
            standard.setRepeatRange(abMax);
            user.setRepeatRange(abMax);
            standard.setRepeatAB(0f, abMax, false, false);
            user.setRepeatAB(0f, abMax, false, false);
        }
        standard.setOnRepeatChangeListener((a, b, en, vis) -> user.setRepeatAB(a, b, en, vis));
        user.setOnRepeatChangeListener((a, b, en, vis) -> standard.setRepeatAB(a, b, en, vis));
        standard.post(() -> {
            int w = standard.getWidth();
            if (w > 0) {
                // 波形长度不超过视口 1.3 倍时缩放铺满，避免轻微超出还需左右滚动；
                // 明显更长的波形保持 1 点/像素，超出部分可滚动（不压缩）
                float ppp;
                float ratio = (float) stdPoints / w;
                if (ratio <= 1.3f) {
                    ppp = (float) stdPoints / w;
                } else {
                    ppp = 1f;
                }
                standard.setPointsPerPixel(ppp);
                user.setPointsPerPixel(ppp);
            }
        });
    }

    /** 点击波形：正在播放该波形时定位；否则按上一次按钮选择的类型（标准/跟读）从点击位置播放。 */
    private void onWaveSeek(WaveformView view, float progress) {
        // 滑标显示且点击落在 A-B 区间内：只朗读一遍，到 B 停止；
        // 点击在区间外：不朗读、不刷新波形
        mPlayingRange = false;
        if (view.isRepeatVisible() && view.getRepeatB() > view.getRepeatA()) {
            float effClick = view.getEffectiveData();
            float clickData = progress * effClick;
            if (clickData >= view.getRepeatA() && clickData <= view.getRepeatB()) {
                mPlayingRange = true;
            } else {
                PlayAudioManager.stop();
                return;
            }
        }
        if (mPlayingWaveformView == view) {
            float seek = (view == mCurrentUserWave)
                    ? recordSeekProgress(progress, view.getEffectiveData())
                    : progress;
            PlayAudioManager.seekTo(seek);
            view.setProgress(progress);
            view.setFollowPlayback(true);
            return;
        }
        File src = mLastPlayedStandard ? mLastStandardPronWav : mLastRecordWav;
        WaveformView targetView = mLastPlayedStandard ? mCurrentStandardWave : mCurrentUserWave;
        if (src == null || !src.exists() || targetView == null) {
            Toast.makeText(this,
                    mLastPlayedStandard ? R.string.str_record_failed : R.string.str_record_no_voice,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // 进度基于触发视图的有效长度计算，目标视图有效长度可能不同，需重新映射
        // （如录音波形较短而目标为标准波形，直接使用会使定位向右偏移）
        float effView = view.getEffectiveData();
        float effTarget = targetView.getEffectiveData();
        if (effView > 0f && effTarget > 0f) {
            progress = progress * effView / effTarget;
        }
        // 显示进度：目标波形坐标系下的点击位置（指针应显示在点击处）
        float displayProgress = Math.max(0f, Math.min(1f, progress));
        // 把触发视图的点击滚动模式（左半居中 / 右半锚点）复制给实际播放的视图，
        // 否则播放标准波形时用的是标准视图的默认状态，左右逻辑不会生效
        targetView.adoptScrollMode(view);
        if (!mLastPlayedStandard) {
            // 播放原始录音：seek 需换算到原始录音时间轴，与显示进度分离
            progress = recordSeekProgress(progress, effTarget);
        }
        progress = Math.max(0f, Math.min(1f, progress));
        playWaveform(targetView, src, progress);
        if (!mLastPlayedStandard) {
            // 播放录音时指针按波形坐标系显示（点击位置），seek 已按原始录音时间轴换算
            targetView.setProgress(displayProgress);
        }
    }

    /** A-B 区间检查：区间播放到达 B 时停止（只朗读一遍）。 */
    private void checkABEnd(WaveformView view, float rawP, float displayP) {
        if (!mPlayingRange || view == null) {
            return;
        }
        float aData = view.getRepeatA();
        float bData = view.getRepeatB();
        if (bData <= aData) {
            return;
        }
        float eff = view.getEffectiveData();
        if (eff <= 0f) {
            return;
        }
        // 当前播放位置的数据坐标：标准用原始比例，录音用映射后的显示坐标
        float playData = (view == mCurrentStandardWave) ? rawP * eff : displayP * eff;
        if (playData >= bData) {
            PlayAudioManager.stop();
            mPlayingRange = false;
        }
    }

    /** 点击音素评分中的单词：播放标准音频中该词的区间。 */
    private void playWordRange(int startFrame, int endFrame, boolean firstWord) {
        if (mLastStandardPronWav == null || !mLastStandardPronWav.exists()) {
            return;
        }
        // 复制到临时文件播放：playWavFileExo 播完会删除文件，直接传标准文件会把它删掉
        File copy = new File(getCacheDir(), "wordplay_" + System.currentTimeMillis() + ".wav");
        if (!copyFile(mLastStandardPronWav, copy)) {
            return;
        }
        try {
            WavReader.WavData wav = WavReader.read(copy);
            long durationMs = wav.samples.length * 1000L / wav.sampleRate;
            if (durationMs <= 0) {
                //noinspection ResultOfMethodCallIgnored
                copy.delete();
                return;
            }
            mStdDurationMs = durationMs; // 供播放进度→音素帧换算（高亮当前词）
            // MFCC 帧步长 10ms，换算词的起止进度；
            // 第一个词从音频开头（0s）开始播放，避免 TTS 开头静音/弱辅音被词边界切掉
            float startMs = startFrame * 10f;
            float endMs = (endFrame + 1) * 10f;
            float startProgress = firstWord ? 0f
                    : Math.max(0f, Math.min(1f, startMs / durationMs));
            float endProgress = Math.max(startProgress, Math.min(1f, endMs / durationMs));
            PlayAudioManager.stop();
            mWordPlayEnd = endProgress;
            mPlayingRange = false; // 词播放不受 A-B 复读区间限制
            // 波形联动：标准波形显示进度指针并从词起始位置滚动跟随
            WaveformView wf = mCurrentStandardWave;
            if (wf != null) {
                if (mPlayingWaveformView != null && mPlayingWaveformView != wf) {
                    mPlayingWaveformView.clearProgress();
                }
                mPlayingWaveformView = wf;
                wf.setFollowPlayback(true);
                wf.resetScrollMode();
                wf.setProgress(startProgress);
            }
            PlayAudioManager.playWavFileExo(this, copy.getPath(), 1.0f,
                    startProgress, null);
            mWaveformProgressHandler.removeCallbacks(mWaveformProgressRunnable);
            mWaveformProgressHandler.postDelayed(mWaveformProgressRunnable, 16);
        } catch (Exception ignored) {
            //noinspection ResultOfMethodCallIgnored
            copy.delete();
        }
    }

    /** 把波形坐标系进度换算为播放原始录音的进度（波形为裁剪+平移后的录音）。 */
    private float recordSeekProgress(float waveProgress, float effViewPoints) {
        if (mRecOrigMs <= 0f || effViewPoints <= 0f) {
            return waveProgress;
        }
        float clickData = waveProgress * effViewPoints;
        float clickMs = (clickData - mRecShiftPoints) * 2f; // 波形每点 2ms
        float orig = (clickMs + mRecTrimStartMs) / mRecOrigMs;
        return Math.max(0f, Math.min(1f, orig));
    }

    /** 当前主题色是否为墨水屏主题。 */
    private boolean isInkTheme() {
        int index = mSettings.get(Settings.THEME_COLOR_INDEX, 0);
        Constant.ThemeColor[] values = Constant.ThemeColor.values();
        if (index < 0 || index >= values.length) {
            return false;
        }
        return values[index] == Constant.ThemeColor.THEME_COLOR_INK;
    }

    /** 墨水屏波形背景：浅色用浅灰，深色用深灰透光渐变（灰阶水墨感）。 */
    private static GradientDrawable createInkBg(boolean dark) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        if (dark) {
            bg.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            bg.setColors(new int[]{0x44333333, 0x00000000}); // 深灰透光渐变
        } else {
            bg.setColor(0x1AB8B8B8); // 浅灰
        }
        return bg;
    }

    private static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    /** 读取 wav（16bit 单声道）振幅，按 bars 分段取峰值并归一化到 0~1。 */
    private float[] extractAmplitudes(File wavFile, int bars) {
        if (wavFile == null || !wavFile.exists() || bars <= 0) {
            return new float[0];
        }
        try {
            byte[] data = new byte[(int) wavFile.length()];
            try (FileInputStream in = new FileInputStream(wavFile)) {
                int read = 0;
                while (read < data.length) {
                    int n = in.read(data, read, data.length - read);
                    if (n <= 0) {
                        break;
                    }
                    read += n;
                }
            }
            int offset = findWavDataOffset(data);
            if (data.length <= offset) {
                return new float[0];
            }
            int sampleCount = (data.length - offset) / 2;
            if (sampleCount <= 0) {
                return new float[0];
            }
            float[] result = new float[bars];
            int samplesPerBar = Math.max(1, sampleCount / bars);
            for (int b = 0; b < bars; b++) {
                float peak = 0f;
                int start = offset + b * samplesPerBar * 2;
                int end = Math.min(offset + (b + 1) * samplesPerBar * 2, data.length);
                for (int i = start; i + 1 < end; i += 2) {
                    short s = (short) ((data[i] & 0xFF) | (data[i + 1] << 8));
                    float amp = Math.abs(s) / 32768f;
                    if (amp > peak) {
                        peak = amp;
                    }
                }
                result[b] = peak;
            }
            return result;
        } catch (Exception e) {
            return new float[0];
        }
    }

    /** 解析 wav 头，返回 data chunk 的起始偏移（兼容 TTS 引擎可能附加的扩展 chunk）。 */
    private int findWavDataOffset(byte[] data) {
        if (data.length < 12
                || !new String(data, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                || !new String(data, 8, 4, StandardCharsets.US_ASCII).equals("WAVE")) {
            return 44; // 兜底：标准 16bit PCM wav 头
        }
        int offset = 12;
        while (offset + 8 <= data.length) {
            String id = new String(data, offset, 4, StandardCharsets.US_ASCII);
            int size = (data[offset + 4] & 0xFF)
                    | ((data[offset + 5] & 0xFF) << 8)
                    | ((data[offset + 6] & 0xFF) << 16)
                    | ((data[offset + 7] & 0xFF) << 24);
            if (id.equals("data")) {
                return offset + 8;
            }
            offset += 8 + size + (size & 1);
        }
        return 44;
    }

    /** TTS 合成目标文本的标准发音到临时 wav，完成后填充对应波形 View。 */
    private void synthesizeStandardPronunciation(String text, WaveformView view) {
        if (TextUtils.isEmpty(text) || view == null || mTts == null || !mTtsReady) {
            abortPendingAcoustic();
            return;
        }
        String lang = ttsVoiceLang(text);
        Voice voice = mSelectedVoiceByLang.get(lang);
        if (voice == null) {
            voice = mDefaultVoiceByLang.get(lang);
        }
        String clean = cleanText(text);
        String cacheKey = standardPronCacheKey(lang, voice, clean);
        // 同一目标（同文本+语言+语音）已合成过：直接复用，不再占用 TTS 引擎
        File cached = mStandardPronCache.get(cacheKey);
        if (cached != null && cached.exists()) {
            applyStandardPronunciation(cached, view, mScoringSession);
            return;
        }
        int result = TextToSpeech.ERROR;
        if (voice != null) {
            result = mTts.setVoice(voice);
        }
        if (result != TextToSpeech.SUCCESS) {
            result = mTts.setLanguage(new Locale(lang));
        }
        if (result != TextToSpeech.SUCCESS) {
            abortPendingAcoustic();
            return;
        }
        File out = new File(getCacheDir(),
                "standard_pron_" + System.currentTimeMillis() + ".wav");
        mLastStandardPronWav = out;
        String utteranceId = "standard_pron_" + System.nanoTime();
        mStandardPronViews.put(utteranceId, view);
        mStandardPronFiles.put(utteranceId, out.getAbsolutePath());
        mStandardPronSessions.put(utteranceId, mScoringSession);
        mStandardPronKeys.put(utteranceId, cacheKey);
        mTts.synthesizeToFile(clean, null, out, utteranceId);
    }

    /** 标准发音缓存 key：文本、语言、语音任一变化都视为不同目标，需重新合成。 */
    private static String standardPronCacheKey(String lang, Voice voice, String text) {
        String voiceName = (voice == null || voice.getName() == null) ? "" : voice.getName();
        return lang + "|" + voiceName + "|" + text;
    }

    /**
     * 标准发音 wav 就绪（命中缓存或 TTS 合成完成）：更新可播放的标准发音文件、填充标准波形，
     * 并按当前评分上下文触发波形对齐与声学评分（主线程调用）。
     */
    private void applyStandardPronunciation(File wav, WaveformView view, int session) {
        if (wav == null || !wav.exists()) {
            return;
        }
        AcousticContext ctx = mPendingAcousticContext;
        mLastStandardPronWav = wav;
        if (view != null) {
            // 对称包络填充：按原始峰值绘制（不归一化）。归一化会把波形顶到视图上下边缘，
            // 看起来像被截断；TTS 输出音量偏低时留白多，观感反而更好
            view.setAmplitudes(extractAmplitudes(wav, 64));
        }
        if (ctx != null) {
            displayAlignedWaveforms(wav.getAbsolutePath(), ctx);
            runAcousticScoring(wav.getAbsolutePath(), ctx, session);
        }
    }

    /** 播放波形对应音频（复制副本播放），并在波形上显示播放进度指针。 */
    private void playWaveform(final WaveformView view, final File src) {
        playWaveform(view, src, 0f);
    }

    /** 播放波形对应音频，可选起始进度（0~1，播放器就绪后定位）。 */
    private void playWaveform(final WaveformView view, final File src, final float startProgress) {
        if (view == null || src == null || !src.exists()) {
            return;
        }
        mWordPlayEnd = -1f; // 单词点击播放的结束标记与常规播放隔离
        File copy = new File(getCacheDir(),
                "waveform_play_" + System.currentTimeMillis() + ".wav");
        if (!copyFile(src, copy)) {
            return;
        }
        // 切换播放时先清除上一个波形的指针
        if (mPlayingWaveformView != null && mPlayingWaveformView != view) {
            mPlayingWaveformView.clearProgress();
        }
        PlayAudioManager.stop();
        mPlayingWaveformView = view;
        view.setProgress(startProgress);
        view.setFollowPlayback(true);
        // 播放标准发音时缓存时长，用于播放进度→音素帧换算（音素评分高亮当前词）
        if (view == mCurrentStandardWave) {
            mStdDurationMs = wavDurationMs(copy);
        }
        PlayAudioManager.playWavFileExo(this, copy.getPath(), 1.0f, startProgress, () ->
                runOnUiThread(() -> {
                    if (mPlayingWaveformView == view) {
                        view.clearProgress();
                        mPlayingWaveformView = null;
                    }
                }));
        mWaveformProgressHandler.removeCallbacks(mWaveformProgressRunnable);
        // 延迟启动进度轮询，等 ExoPlayer 进入 READY/BUFFERING，避免刚 play 就被判为"未播放"而清掉指针
        mWaveformProgressHandler.postDelayed(mWaveformProgressRunnable, 150);
    }

    /** 读取 wav 时长（毫秒）；失败返回 0。 */
    private long wavDurationMs(File f) {
        try {
            WavReader.WavData d = WavReader.read(f);
            return d.sampleRate > 0 ? d.samples.length * 1000L / d.sampleRate : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    /** 写 16bit 单声道 wav 文件。 */
    /** 把归一化 float 采样写为 16bit 单声道 wav。 */
    private void writeWavFile(File file, float[] samples, int sampleRate) throws IOException {
        byte[] pcm = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            float v = samples[i];
            if (v > 1f) {
                v = 1f;
            } else if (v < -1f) {
                v = -1f;
            }
            short s = (short) (v * 32767f);
            pcm[i * 2] = (byte) (s & 0xFF);
            pcm[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        writeWavFile(file, pcm, sampleRate);
    }

    /** 16bit 单声道小端 PCM 转归一化 float。 */
    private static float[] pcmToFloat(byte[] pcm) {
        int n = pcm.length / 2;
        float[] audio = new float[n];
        for (int i = 0; i < n; i++) {
            short s = (short) ((pcm[i * 2] & 0xFF) | (pcm[i * 2 + 1] << 8));
            audio[i] = s / 32768f;
        }
        return audio;
    }

    private void writeWavFile(File file, byte[] pcm, int sampleRate) throws IOException {
        int dataSize = pcm.length;
        int byteRate = sampleRate * 2;
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(file))) {
            out.writeBytes("RIFF");
            out.writeInt(Integer.reverseBytes(36 + dataSize));
            out.writeBytes("WAVE");
            out.writeBytes("fmt ");
            out.writeInt(Integer.reverseBytes(16));
            out.writeShort(Short.reverseBytes((short) 1));   // PCM
            out.writeShort(Short.reverseBytes((short) 1));   // mono
            out.writeInt(Integer.reverseBytes(sampleRate));
            out.writeInt(Integer.reverseBytes(byteRate));
            out.writeShort(Short.reverseBytes((short) 2));   // block align
            out.writeShort(Short.reverseBytes((short) 16));  // bits per sample
            out.writeBytes("data");
            out.writeInt(Integer.reverseBytes(dataSize));
            out.write(pcm);
        }
    }

    /** 复制文件（回放用副本，避免原文件被播放逻辑提前删除）。 */
    private boolean copyFile(File src, File dst) {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** 模型缺失时提示下载。 */
    private void promptDownloadModels() {
        long sizeMb = WhisperModelManager.missingTotalSizeKb(this) / 1024;
        new AlertDialog.Builder(this)
                .setTitle(R.string.str_record_pronunciation)
                .setMessage(getString(R.string.str_record_need_model, sizeMb))
                .setPositiveButton(android.R.string.ok, (d, w) -> downloadModels())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 串行下载缺失模型，进度用 ProgressDialog 展示。 */
    private void downloadModels() {
        if (mDownloadingModels) {
            return;
        }
        mDownloadingModels = true;
        final int totalCount = WhisperModelManager.missingModels(this).size();
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle(R.string.str_record_pronunciation);
        pd.setMessage(getString(R.string.str_record_downloading, "", 0, totalCount));
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setCancelable(false);
        pd.show();
        WhisperModelManager.downloadMissingModels(this,
                new WhisperModelManager.DownloadListener() {
                    @Override
                    public void onFileStart(String fileName, int index, int total) {
                        runOnUiThread(() -> pd.setMessage(getString(
                                R.string.str_record_downloading, fileName, index, total)));
                    }

                    @Override
                    public void onFileProgress(String fileName, int percent,
                                               long soFarBytes, long totalBytes) {
                        runOnUiThread(() -> pd.setProgress(percent));
                    }

                    @Override
                    public void onFileCompleted(String fileName, int completedCount,
                                                int totalCount) {
                    }

                    @Override
                    public void onAllCompleted() {
                        runOnUiThread(() -> {
                            pd.dismiss();
                            mDownloadingModels = false;
                            Toast.makeText(HistoryCardActivity.this,
                                    R.string.str_record_download_complete, Toast.LENGTH_SHORT).show();
                            prepareWhisperIfReady();
                        });
                    }

                    @Override
                    public void onError(String fileName, Throwable throwable) {
                        runOnUiThread(() -> {
                            pd.dismiss();
                            mDownloadingModels = false;
                            Toast.makeText(HistoryCardActivity.this,
                                    getString(R.string.str_record_download_failed, fileName),
                                    Toast.LENGTH_SHORT).show();
                        });
                    }
                });
    }

    /** 按分组方式 + 搜索条件计算卡片列表（预览页和编辑页共用）。 */
    static List<HistoryPOJO> buildCardList(Context context, Intent intent) {
        int groupMode = Settings.getInstance(context).getHistoryGroupMode();
        String groupAiButtonId = Settings.getInstance(context).getHistoryGroupAiButtonId();
        String searchQuery = intent.getStringExtra(EXTRA_SEARCH_QUERY);
        if (searchQuery == null) {
            searchQuery = "";
        }
        int searchScope = intent.getIntExtra(EXTRA_SEARCH_SCOPE, HistoryFragment.SCOPE_WORD);
        String searchAiButtonId = intent.getStringExtra(EXTRA_SEARCH_AI_BUTTON_ID);
        if (searchAiButtonId == null) {
            searchAiButtonId = "";
        }
        List<HistoryPOJO> all = ExternalDatabase.getInstance().getWordLookupHistory();
        List<HistoryPOJO> filtered = new ArrayList<>();
        for (HistoryPOJO history : all) {
            if (HistoryFragment.matches(context, history, searchScope, searchAiButtonId, searchQuery)) {
                filtered.add(history);
            }
        }
        int wordSort = Settings.getInstance(context).getHistoryGroupWordSort();
        return HistoryFragment.orderForGroupMode(filtered, groupMode, groupAiButtonId, wordSort);
    }

    static int findIndexByTimestamp(List<HistoryPOJO> list, long ts) {
        if (list == null) {
            return 0;
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getTimeStamp() == ts) {
                return i;
            }
        }
        return 0;
    }

    // ==================== 朗读 ====================

    private void speak(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        String clean = cleanText(text);
        initTtsIfNeeded();
        if (mTtsReady) {
            doSpeak(clean);
        } else {
            mTtsPending = clean;
        }
    }

    private void initTtsIfNeeded() {
        if (mTts != null) {
            return;
        }
        mTts = new TextToSpeech(this, status -> {
            mTtsReady = (status == TextToSpeech.SUCCESS);
            // 无论初始化成败都退出「重建补读」恢复模式
            mTtsRecoverMode = false;
            if (!mTtsReady) {
                // 初始化失败：释放实例并置空，允许下次 initTtsIfNeeded 重新初始化，
                // 避免引擎连接失效后永久卡在 mTtsReady=false 无法恢复。
                try {
                    mTts.shutdown();
                } catch (Exception ignored) {
                }
                mTts = null;
                return;
            }
            // 合成变速：合成完成回调里播放 wav，队列模式播完推进下一句
            mTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {
                }

                @Override
                public void onDone(String utteranceId) {
                    if (utteranceId == null) {
                        return;
                    }
                    // 标准发音合成完成：先按标准时间轴线性对齐显示波形，再触发评分（评分后覆盖为 DTW 精确对齐）。
                    // mPendingAcousticContext 保留到评分结束/重录/对话框关闭（Whisper 结果可能稍后到达并刷新 UI）。
                    if (utteranceId.startsWith("standard_pron_")) {
                        final WaveformView view = mStandardPronViews.remove(utteranceId);
                        final String path = mStandardPronFiles.remove(utteranceId);
                        final Integer sid = mStandardPronSessions.remove(utteranceId);
                        final String cacheKey = mStandardPronKeys.remove(utteranceId);
                        runOnUiThread(() -> {
                            final File wav = (path != null && cacheKey != null)
                                    ? new File(path) : null;
                            // 标准音只与文本/语言/语音有关，与会话无关：即使本轮会话已过期
                            // （弹面板时预合成、录音结束后已开启新会话）也回填缓存供下次复用
                            if (wav != null && wav.exists()) {
                                mStandardPronCache.put(cacheKey, wav);
                            }
                            // 已重录/取消：过期合成的标准音不刷新波形、不触发评分（文件留给缓存/onDestroy）
                            if (sid == null || sid.intValue() != mScoringSession) {
                                return;
                            }
                            applyStandardPronunciation(wav, view, sid);
                        });
                        return;
                    }
                    final String filePath = mTtsPlaybackMap.remove(utteranceId);
                    if (filePath != null) {
                        // 合成完成：单句只播放；队列（索引匹配当前句）播完推进下一句
                        final float speed = mSettings.get(Settings.PRONOUNCE_SPEED, 1.0f);
                        final boolean isCurrentQueue =
                                queueIndexOf(utteranceId) == mSpeakQueueIndex;
                        runOnUiThread(() -> {
                            if (utteranceId.startsWith("single_")) {
                                PlayAudioManager.playWavFileExo(
                                        HistoryCardActivity.this, filePath, speed);
                            } else if (isCurrentQueue) {
                                PlayAudioManager.playWavFileExo(
                                        HistoryCardActivity.this, filePath, speed,
                                        HistoryCardActivity.this::playNextInQueue);
                            } else {
                                // 旧队列被打断后残留的合成：只清理文件，不推进新队列
                                new File(filePath).delete();
                            }
                        });
                    } else if (queueIndexOf(utteranceId) == mSpeakQueueIndex) {
                        // 1x 队列：直接用 TTS 朗读，onDone 推进下一句
                        playNextInQueue();
                    }
                }

                @Override
                public void onError(String utteranceId) {
                    // 标准发音合成失败：清理挂起状态并提示评分不可用
                    if (utteranceId != null && utteranceId.startsWith("standard_pron_")) {
                        final String pronPath = mStandardPronFiles.remove(utteranceId);
                        final Integer sid = mStandardPronSessions.remove(utteranceId);
                        mStandardPronViews.remove(utteranceId);
                        mStandardPronKeys.remove(utteranceId);
                        // 与 onDone 一致：UI 更新与上下文清理放回主线程
                        runOnUiThread(() -> {
                            // 仅当前会话的标准音合成失败才放弃评分；过期（已重录）则只清理文件
                            if (sid != null && sid.intValue() == mScoringSession) {
                                abortPendingAcoustic();
                            } else if (pronPath != null) {
                                //noinspection ResultOfMethodCallIgnored
                                new File(pronPath).delete();
                            }
                        });
                        return;
                    }
                    // 仅当是当前队列的句子才推进，避免旧队列回调干扰新队列
                    if (queueIndexOf(utteranceId) == mSpeakQueueIndex) {
                        playNextInQueue();
                    }
                }
            });
            // 构建每种语言的默认语音（与 PopupActivity 一致的优先级：en-US, zh-CN 等）
            PronounceManager.initDefaultVoicePerLanguageWithPriority(mTts.getVoices());
            PronounceManager.initAllTtsVoices(mTts.getVoices());
            mAllVoices = new ArrayList<>(mTts.getVoices());
            mDefaultVoiceByLang.clear();
            for (Voice v : PronounceManager.getDefaultVoiceList()) {
                if (v.getLocale() != null) {
                    mDefaultVoiceByLang.put(v.getLocale().getLanguage(), v);
                }
            }
            // 加载用户为该语言保存的语音选择
            for (Voice v : mAllVoices) {
                if (v.getLocale() == null) {
                    continue;
                }
                String lang = v.getLocale().getLanguage();
                String savedName = mSettings.get(SETTINGS_TTS_VOICE_PREFIX + lang, "");
                if (!savedName.isEmpty() && savedName.equals(v.getName())) {
                    mSelectedVoiceByLang.put(lang, v);
                }
            }
            if (mTtsPending != null) {
                // 重建后的补读：只尝试一次，失败由 doSpeak 内直接提示，不递归重建
                mTtsRecoverMode = true;
                String pending = mTtsPending;
                mTtsPending = null;
                doSpeak(pending);
                mTtsRecoverMode = false;
            }
            // 初始化前长按播放按钮：初始化完成后补弹语音选择对话框
            if (mPendingVoicePicker != null) {
                String pending = mPendingVoicePicker;
                mPendingVoicePicker = null;
                showVoicePickerDialog(pending);
            }
            // 初始化前自动朗读：初始化完成后补读
            if (!mPendingAutoReadQueue.isEmpty()) {
                List<String> queue = new ArrayList<>(mPendingAutoReadQueue);
                mPendingAutoReadQueue.clear();
                speakQueue(queue);
            }
            // 初始化前挂起的标准发音合成：补合成
            if (mPendingStandardSynthText != null && mPendingStandardSynthView != null) {
                String pendingText = mPendingStandardSynthText;
                WaveformView pendingView = mPendingStandardSynthView;
                mPendingStandardSynthText = null;
                mPendingStandardSynthView = null;
                synthesizeStandardPronunciation(pendingText, pendingView);
            }
        });
    }

    private void doSpeak(String text) {
        // 手动点播放：打断并清空自动朗读队列，避免旧队列回调继续占用引擎，
        // 否则引擎会被自动朗读持续占用，setVoice 反复失败。
        mTts.stop();
        if (!mSpeakQueue.isEmpty()) {
            mSpeakQueue.clear();
            mQueueGeneration++;
        }
        String lang = ttsVoiceLang(text);
        Voice voice = mSelectedVoiceByLang.get(lang);
        if (voice == null) {
            voice = mDefaultVoiceByLang.get(lang);
        }
        int result = TextToSpeech.ERROR;
        if (voice != null) {
            result = mTts.setVoice(voice);
        }
        if (result != TextToSpeech.SUCCESS) {
            result = mTts.setLanguage(new Locale(lang));
        }
        if (result != TextToSpeech.SUCCESS) {
            handleTtsFailure(text);
            return;
        }
        // 成功：清除可能 pending 的延迟重试，避免旧重试再次触发造成重复播放
        mTtsRetryHandler.removeCallbacksAndMessages(null);
        mTtsConsecutiveFailures = 0;
        float speed = mSettings.get(Settings.PRONOUNCE_SPEED, 1.0f);
        if (speed == 1.0f) {
            mTts.setSpeechRate(1.0f);
            int speakResult = mTts.speak(text, TextToSpeech.QUEUE_FLUSH, null,
                    "history_card_single_" + System.nanoTime());
            if (speakResult != TextToSpeech.SUCCESS) {
                handleTtsFailure(text);
            }
        } else {
            // 非 1x：合成到临时文件，再由 ExoPlayer 变速播放（保留原音高）
            synthesizeToFile(text, "single_", 0, 0);
        }
    }

    /** 处理一次 TTS 调用失败：重建补读期直接提示；连续失败达阈值重建引擎；否则延迟重试一次。 */
    private void handleTtsFailure(String text) {
        if (mTtsRecoverMode) {
            // 重建后的补读仍失败：只提示，不再递归重建
            mTtsRecoverMode = false;
            mTtsConsecutiveFailures = 0;
            Toast.makeText(this, R.string.play_pronounciation_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        mTtsConsecutiveFailures++;
        if (mTtsConsecutiveFailures >= TTS_FAIL_THRESHOLD) {
            mTtsPending = text;
            rebuildTts();
            return;
        }
        scheduleTtsRetry(text);
    }

    /** 第一次失败：延迟重试一次，避免把引擎短暂忙碌误报为「发音失败」。 */
    private void scheduleTtsRetry(String text) {
        mTtsRetryHandler.removeCallbacksAndMessages(null);
        mTtsRetryHandler.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (mTtsReady) {
                doSpeak(text);
            }
        }, TTS_RETRY_DELAY_MS);
    }

    /** 重建 TTS 引擎：shutdown 旧实例并重新初始化（引擎连接失效后的恢复）。 */
    private void rebuildTts() {
        mTtsRecoverMode = true;
        if (mTts != null) {
            try {
                mTts.shutdown();
            } catch (Exception ignored) {
            }
            mTts = null;
        }
        mTtsReady = false;
        mAllVoices.clear();
        mDefaultVoiceByLang.clear();
        mSelectedVoiceByLang.clear();
        mTtsConsecutiveFailures = 0;
        initTtsIfNeeded();
    }

    /** 按设置自动朗读当前卡片的单词/例句（各自可设次数）。 */
    private void autoRead(HistoryPOJO history) {
        if (history == null) {
            return;
        }
        List<String> queue = new ArrayList<>();
        if (mSettings.getHistoryAutoReadWord() && !TextUtils.isEmpty(history.getWord())) {
            int c = Math.max(1, mSettings.getHistoryAutoReadWordCount());
            for (int i = 0; i < c; i++) {
                queue.add(cleanText(history.getWord()));
            }
        }
        if (mSettings.getHistoryAutoReadSentence() && !TextUtils.isEmpty(history.getSentence())) {
            int c = Math.max(1, mSettings.getHistoryAutoReadSentenceCount());
            for (int i = 0; i < c; i++) {
                queue.add(cleanText(history.getSentence()));
            }
        }
        if (queue.isEmpty()) {
            return;
        }
        initTtsIfNeeded();
        if (mTtsReady) {
            speakQueue(queue);
        } else {
            mPendingAutoReadQueue.clear();
            mPendingAutoReadQueue.addAll(queue);
        }
    }

    /** 依次朗读队列（串行播放，1x 直接 TTS 朗读，非 1x 合成变速）。 */
    private void speakQueue(List<String> queue) {
        mTtsRetryHandler.removeCallbacksAndMessages(null); // 手动点播失败挂起的重试不再干扰新队列
        mTts.stop(); // 打断可能还在播放的旧队列
        PlayAudioManager.stop(); // 停掉变速播放遗留的 wav，避免旧播放回调干扰新队列
        mQueueGeneration++;
        mSpeakQueue.clear();
        if (queue != null) {
            mSpeakQueue.addAll(queue);
        }
        mSpeakQueueIndex = 0;
        speakNextFromQueue();
    }

    /** 播放队列中的下一句；队列播完则清空。 */
    private void speakNextFromQueue() {
        if (mSpeakQueueIndex >= mSpeakQueue.size()) {
            mSpeakQueue.clear();
            // 自动朗读完成：若开启自动划卡则延时切换卡片
            scheduleAutoSwipe();
            return;
        }
        String text = mSpeakQueue.get(mSpeakQueueIndex);
        String lang = ttsVoiceLang(text);
        Voice voice = mSelectedVoiceByLang.get(lang);
        if (voice == null) {
            voice = mDefaultVoiceByLang.get(lang);
        }
        int result = TextToSpeech.ERROR;
        if (voice != null) {
            result = mTts.setVoice(voice);
        }
        if (result != TextToSpeech.SUCCESS) {
            result = mTts.setLanguage(new Locale(lang));
        }
        if (result != TextToSpeech.SUCCESS) {
            // 自动朗读：短暂失败静默跳过；连续失败说明引擎失效，重建并停止队列
            mTtsConsecutiveFailures++;
            if (mTtsConsecutiveFailures >= TTS_FAIL_THRESHOLD) {
                rebuildTts();
                mSpeakQueue.clear();
                return;
            }
            mSpeakQueueIndex++;
            speakNextFromQueue();
            return;
        }
        mTtsConsecutiveFailures = 0;
        float speed = mSettings.get(Settings.PRONOUNCE_SPEED, 1.0f);
        if (speed == 1.0f) {
            mTts.setSpeechRate(1.0f);
            mTts.speak(text, TextToSpeech.QUEUE_FLUSH, null,
                    "history_card_queue_" + mQueueGeneration + "_" + mSpeakQueueIndex);
            // onDone 推进下一句
        } else {
            mTts.stop();
            synthesizeToFile(text, "tts_play_", mSpeakQueueIndex, mQueueGeneration);
        }
    }

    // ==================== 自动划卡 ====================

    /** 自动朗读完成后调度自动划卡：延时指定秒数后切换卡片。 */
    private void scheduleAutoSwipe() {
        if (!mSettings.getHistoryAutoSwipeEnabled()) {
            return;
        }
        mAutoSwipeHandler.removeCallbacks(mAutoSwipeRunnable);
        long delayMs = Math.max(1, mSettings.getHistoryAutoSwipeDelaySeconds()) * 1000L;
        mAutoSwipeHandler.postDelayed(mAutoSwipeRunnable, delayMs);
    }

    /** 取消待执行的自动划卡。 */
    private void cancelAutoSwipe() {
        mAutoSwipeHandler.removeCallbacks(mAutoSwipeRunnable);
    }

    /** 按方向与循环模式切换卡片（左划=下一页，右划=上一页）。 */
    private void doAutoSwipe() {
        if (mViewPager == null || mAdapter == null || mAdapter.getCount() <= 1) {
            return;
        }
        int current = mViewPager.getCurrentItem();
        int count = mAdapter.getCount();
        boolean loop = mSettings.getHistoryAutoSwipeLoop();
        boolean next = !"right".equals(mSettings.getHistoryAutoSwipeDirection());
        int target = current;
        if (next) {
            if (current + 1 < count) {
                target = current + 1;
            } else if (loop) {
                target = 0;
            }
        } else {
            if (current - 1 >= 0) {
                target = current - 1;
            } else if (loop) {
                target = count - 1;
            }
        }
        if (target != current) {
            mViewPager.setCurrentItem(target);
        }
    }

    /** 当前句播放完成后推进队列（由 TTS onDone / wav 播完回调调用）。 */
    private void playNextInQueue() {
        mSpeakQueueIndex++;
        speakNextFromQueue();
    }

    /** 把文本合成到临时 wav 文件；utteranceId 前缀区分单句(single_)与队列(tts_play_)。 */
    private void synthesizeToFile(String text, String prefix, int index, long generation) {
        File cacheDir = getCacheDir();
        File[] oldFiles = cacheDir.listFiles((dir, name) ->
                (name.startsWith("tts_play_") || name.startsWith("single_")) && name.endsWith(".wav"));
        if (oldFiles != null) {
            for (File f : oldFiles) {
                f.delete();
            }
        }
        String utteranceId = prefix + generation + "_" + index + "_" + System.nanoTime();
        File tempFile = new File(cacheDir, utteranceId + ".wav");
        mTtsPlaybackMap.put(utteranceId, tempFile.getAbsolutePath());
        mTts.synthesizeToFile(text, null, tempFile, utteranceId);
    }

    /** 从队列/合成的 utteranceId 中解析当前代次的队列索引；非当前队列返回 -1。 */
    private int queueIndexOf(String utteranceId) {
        String s = utteranceId;
        if (s == null) {
            return -1;
        }
        if (s.startsWith("tts_play_")) {
            s = s.substring("tts_play_".length());
        } else if (s.startsWith("history_card_queue_")) {
            s = s.substring("history_card_queue_".length());
        } else {
            return -1;
        }
        // 格式：<generation>_<index>_<nano>
        int first = s.indexOf('_');
        if (first < 0) {
            return -1;
        }
        int second = s.indexOf('_', first + 1);
        String genStr = s.substring(0, first);
        String idxStr = (second < 0) ? s.substring(first + 1) : s.substring(first + 1, second);
        try {
            if (Long.parseLong(genStr) != mQueueGeneration) {
                return -1;
            }
            return Integer.parseInt(idxStr);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** 长按朗读按钮：弹出该语言的可选 TTS 语音，选择后立即用新语音朗读。 */
    private void showVoicePicker(final String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        initTtsIfNeeded();
        if (mTtsReady) {
            // 已就绪：直接弹（无可用语音时内部会提示）
            showVoicePickerDialog(text);
        } else {
            // TTS 尚未初始化完成：先挂起，等 onInit 完成后补弹
            mPendingVoicePicker = text;
        }
    }

    /** 实际弹出语音选择对话框（要求 TTS 已初始化、语音列表已就绪）。 */
    private void showVoicePickerDialog(final String text) {
        final String lang = ttsVoiceLang(text);
        final List<Voice> candidates = new ArrayList<>();
        for (Voice v : mAllVoices) {
            if (v.getLocale() != null && lang.equals(v.getLocale().getLanguage())) {
                candidates.add(v);
            }
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, R.string.str_no_available_voice, Toast.LENGTH_SHORT).show();
            return;
        }
        Voice currentVoice = mSelectedVoiceByLang.get(lang);
        if (currentVoice == null) {
            currentVoice = mDefaultVoiceByLang.get(lang);
        }
        // 复用公共语音选择对话框：单选勾选、预勾选当前语音、速度调节、勾选不自动退出
        VoicePickerDialog.show(this, candidates, currentVoice, chosen -> {
            mSelectedVoiceByLang.put(lang, chosen);
            mSettings.put(SETTINGS_TTS_VOICE_PREFIX + lang, chosen.getName());
            doSpeak(cleanText(text));
        });
    }

    private String cleanText(String text) {
        return text
                .replaceAll("<[^>]*>", "")
                .replaceAll("&nbsp;", " ")
                .replaceAll("&amp;", "&")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** 文本语言识别；统一走 {@link LanguageResolver#detect(String)}（带缓存）。 */
    private String detectLanguage(String text) {
        return LanguageResolver.detect(text);
    }

    /**
     * TTS 朗读、标准发音合成、语音选择列表选用的语言：即该卡片的语言
     * （显式指定 → 所属组语言 → 例句优先/单词兜底的文本识别，见 {@link LanguageResolver}）。
     * 卡片语言变化后语音语言随之变化；卡片不存在时才退回文本检测。
     */
    private String ttsVoiceLang(String fallbackText) {
        HistoryPOJO h = mAdapter != null
                ? mAdapter.getItem(mViewPager.getCurrentItem()) : null;
        return h == null ? detectLanguage(fallbackText) : LanguageResolver.of(h);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_history_card, menu);
        MenuItem autoSwipe = menu.findItem(R.id.menu_item_auto_swipe);
        if (autoSwipe != null) {
            autoSwipe.setTitle(mSettings.getHistoryAutoSwipeEnabled()
                    ? R.string.str_auto_swipe_on : R.string.str_auto_swipe_off);
            // 只有卡片允许自动播放（自动朗读单词/例句任一开启）时才能使用自动划卡
            autoSwipe.setEnabled(isAutoPlayAllowed());
        }
        MenuItem whisper = menu.findItem(R.id.menu_item_text_score);
        if (whisper != null) {
            updateTextScoreMenuItem(whisper);
        }
        updatePhonemeDictMenuItem(menu);
        updatePhonemeScoreMenuItem(menu);
        // 组名菜单项：actionViewClass=TextView（由系统 inflate，显示组名）；单击快速切换、长按打开组选择
        MenuItem groupItem = menu.findItem(R.id.menu_item_group_name);
        mGroupMenuItem = groupItem;
        if (groupItem != null) {
            TextView tv = null;
            View actionView = groupItem.getActionView();
            if (actionView instanceof TextView) {
                tv = (TextView) actionView;
            } else {
                // 兜底：actionViewClass 未生效时手动创建
                tv = new TextView(this);
                groupItem.setActionView(tv);
            }
            tv.setGravity(Gravity.CENTER_VERTICAL);
            tv.setTextSize(14);
            tv.setTextColor(resolveGroupNameTextColor());
            int pad = Math.round(8 * getResources().getDisplayMetrics().density);
            tv.setPadding(pad, 0, pad, 0);
            tv.setSingleLine(true);
            mMenuGroupNameText = tv;
            tv.setOnClickListener(v -> {
                if (mAdapter != null) {
                    mAdapter.quickSwitchGroup(mViewPager.getCurrentItem());
                }
            });
            tv.setOnLongClickListener(v -> {
                if (mAdapter != null) {
                    mAdapter.showSwitchGroupDialog(mViewPager.getCurrentItem());
                }
                return true;
            });
        }
        // 菜单创建后立即同步组名（onCreate 阶段 updateMenuGroupName 时该 View 尚未存在）
        updateMenuGroupName();
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem autoSwipe = menu.findItem(R.id.menu_item_auto_swipe);
        if (autoSwipe != null) {
            autoSwipe.setTitle(mSettings.getHistoryAutoSwipeEnabled()
                    ? R.string.str_auto_swipe_on : R.string.str_auto_swipe_off);
            autoSwipe.setEnabled(isAutoPlayAllowed());
        }
        MenuItem whisper = menu.findItem(R.id.menu_item_text_score);
        if (whisper != null) {
            updateTextScoreMenuItem(whisper);
        }
        updatePhonemeDictMenuItem(menu);
        updatePhonemeScoreMenuItem(menu);
        MenuItem langItem = menu.findItem(R.id.menu_item_card_language);
        if (langItem != null) {
            langItem.setTitle(getString(R.string.str_menu_card_language_colon,
                    LanguageResolver.label(currentCardLanguage())));
        }
        return super.onPrepareOptionsMenu(menu);
    }

    /** 指定卡片语言后刷新菜单项标题（对话框关闭不经过 onPrepareOptionsMenu）。 */
    void refreshCardLanguage() {
        invalidateOptionsMenu();
    }

    /** 打分模型菜单项：未选模型时只显示「打分模型」，选了则显示「打分模型：模型名」。 */
    private void updateTextScoreMenuItem(MenuItem item) {
        String choice = mSettings.getHistoryTextScoreChoice(currentCardLanguage());
        if (Settings.TEXT_SCORE_OFF.equals(choice)) {
            item.setTitle(R.string.str_menu_text_score);
            return;
        }
        String label;
        if (Settings.TEXT_SCORE_WHISPER.equals(choice)) {
            label = getString(R.string.str_text_score_whisper);
        } else {
            SherpaModelManager.Model model = SherpaModelManager.INSTANCE.model(choice);
            label = model == null ? choice : model.getDisplayName();
        }
        item.setTitle(getString(R.string.str_menu_text_score_colon, label));
    }

    /**
     * 文本分识别来源对话框：关闭 / Whisper（内置）/ 已下载且与当前卡片语言相同的 sherpa 模型。
     * 语言由卡片自动判定，这里不提供语言选择。
     */
    private void showTextScoreDialog() {
        final String lang = currentCardLanguage();
        final String current = mSettings.getHistoryTextScoreChoice(lang);

        final List<String> values = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        values.add(Settings.TEXT_SCORE_OFF);
        labels.add(getString(R.string.str_text_score_off));
        values.add(Settings.TEXT_SCORE_WHISPER);
        labels.add(getString(R.string.str_text_score_whisper)
                + (WhisperModelManager.areModelsReady(this)
                    ? "" : getString(R.string.str_text_score_not_downloaded)));
        int sameLangCount = 0;
        for (SherpaModelManager.Model model : SherpaModelManager.INSTANCE.asrModels()) {
            if (!lang.equals(model.getLang())) {
                continue;
            }
            if (!SherpaModelManager.INSTANCE.isReady(this, model.getId())) {
                continue;
            }
            sameLangCount++;
            values.add(model.getId());
            labels.add(model.getDisplayName());
        }

        int checked = values.indexOf(current);
        if (checked < 0) {
            checked = 0;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.str_menu_text_score) + " · " + phonemeLangName(lang))
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (dialog, which) -> {
                    String choice = values.get(which);
                    mSettings.setHistoryTextScoreChoice(lang, choice);
                    dialog.dismiss();
                    invalidateOptionsMenu();
                    Toast.makeText(this,
                            Settings.TEXT_SCORE_OFF.equals(choice)
                                ? getString(R.string.str_menu_text_score)
                                : getString(R.string.str_menu_text_score_colon, labels.get(which)),
                            Toast.LENGTH_SHORT).show();
                    if (Settings.TEXT_SCORE_WHISPER.equals(choice)
                            && !WhisperModelManager.areModelsReady(this)) {
                        promptDownloadModels();
                    }
                });
        if (sameLangCount == 0) {
            builder.setMessage(getString(R.string.str_text_score_no_sherpa_model, phonemeLangName(lang)));
        }
        builder.show();
    }

    /**
     * 菜单项：显示当前语言的音素评分模型名。
     * 该语言「已下载」的模型多于一个时可点击切换；只有一个或没有则禁用。
     */
    private void updatePhonemeScoreMenuItem(Menu menu) {
        MenuItem item = menu.findItem(R.id.menu_item_phoneme_score);
        if (item == null) {
            return;
        }
        String lang = currentCardLanguage();
        List<PhonemeCtcModelManager.Model> ready =
                PhonemeCtcModelManager.getReadyModelsForLang(this, lang);
        if (ready.isEmpty()) {
            item.setTitle(R.string.str_menu_phoneme_score);
            item.setEnabled(false);
            return;
        }
        if (ready.size() == 1) {
            item.setTitle(ready.get(0).displayName);
            item.setEnabled(false);
            return;
        }
        // 保存的 name 可能指向已删除的模型，此时展示实际生效的那个
        PhonemeCtcModelManager.Model active = PhonemeCtcModelManager.getSelectedModel(this, lang);
        item.setTitle(getString(R.string.str_menu_phoneme_score_colon,
                (active == null ? ready.get(0) : active).displayName));
        item.setEnabled(true);
    }

    /**
     * 音素评分模型选择对话框：当前语言「已下载」的发音评分（CTC）模型。
     * 未下载的模型不参与选择（先去历史设置的发音评分区下载）；
     * 语言由卡片自动判定，这里不提供语言选择。
     */
    private void showPhonemeScoreDialog() {
        final String lang = currentCardLanguage();
        final List<PhonemeCtcModelManager.Model> models =
                PhonemeCtcModelManager.getReadyModelsForLang(this, lang);
        final List<String> labels = new ArrayList<>();
        for (PhonemeCtcModelManager.Model m : models) {
            labels.add(m.displayName);
        }
        int checked = models.indexOf(PhonemeCtcModelManager.getSelectedModel(this, lang));
        if (checked < 0 && !models.isEmpty()) {
            checked = 0;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.str_menu_phoneme_score) + " · " + phonemeLangName(lang))
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (dialog, which) -> {
                    PhonemeCtcModelManager.Model model = models.get(which);
                    mSettings.setPhonemeCtcModel(lang, model.name);
                    dialog.dismiss();
                    invalidateOptionsMenu();
                    Toast.makeText(this, getString(R.string.str_menu_phoneme_score_colon,
                            model.displayName), Toast.LENGTH_SHORT).show();
                });
        if (models.isEmpty()) {
            builder.setMessage(getString(R.string.str_phoneme_score_no_model,
                    phonemeLangName(lang)));
        }
        builder.show();
    }

    /**
     * 当前卡片的语言（用于确定音素词典、打分模型与音量语言）。
     * 统一走 {@link LanguageResolver}：记录显式指定 → 所属组语言 → 例句/单词文本识别，
     * 与历史页「按语言分组」、卡片渲染保持同一口径。
     */
    private String currentCardLanguage() {
        HistoryPOJO history = mAdapter != null
                ? mAdapter.getItem(mViewPager.getCurrentItem()) : null;
        return LanguageResolver.of(history);
    }

    /**
     * 决定本次声学评分的语言：
     * 先按文本检测；若检测语言当前不能评分（CTC 模型/词典未就绪），
     * 则在已就绪的评分语言中回退一个。对 CJK 等字符区间可靠语言不回退。
     */
    private String resolveScoringLang(String target) {
        if (target == null || target.trim().isEmpty()) {
            return "en";
        }
        String detected = detectLanguage(target);
        if (scoringLangReady(detected) || hasStrongLangFeature(target)) {
            return detected;
        }
        String alt = fallbackScoringLang(detected);
        return alt == null ? detected : alt;
    }

    /** 读取评分上下文实际使用的语言（未设置时按例句参考文本检测，避免对单词判语言）。 */
    private String resolveCtxLang(AcousticContext ctx) {
        String lang = ctx == null ? null : ctx.phonemeLang;
        if (lang == null) {
            if (ctx == null) {
                lang = "en";
            } else {
                String ref = (ctx.langRef != null && !ctx.langRef.trim().isEmpty())
                        ? ctx.langRef : ctx.target;
                lang = ref == null ? "en" : detectLanguage(ref);
            }
        }
        return lang;
    }

    /** 该语言当前能否真正做音素评分：CTC 模型已下载；非中文还需有已下载的音素词典。 */
    private boolean scoringLangReady(String lang) {
        if (lang == null) {
            return false;
        }
        // 与实际评分入口一致：用户选中的模型未下载时回退到其它就绪模型
        PhonemeCtcModelManager.Model model = PhonemeCtcModelManager.getSelectedModel(this, lang);
        if (model == null || !PhonemeCtcModelManager.isModelReady(this, model)) {
            return false;
        }
        if (!LanguageProfiles.requiresPhonemeDict(lang)) {
            return true;
        }
        for (PhonemeDictManager.DictInfo d : PhonemeDictManager.getDictsForLang(lang)) {
            if (PhonemeDictManager.isDictReady(this, d.key)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 目标语言不能评分时，按模型清单顺序找第一个已就绪的评分语言。
     * 跳过不需要音素词典的语言（如中文）：它们按字评分，跨语言回退没有意义。
     */
    private String fallbackScoringLang(String detected) {
        for (String cand : PhonemeCtcModelManager.getSupportedLangs()) {
            if (cand.equals(detected) || !LanguageProfiles.requiresPhonemeDict(cand)) {
                continue;
            }
            if (scoringLangReady(cand)) {
                return cand;
            }
        }
        return null;
    }

    /**
     * 目标文本是否携带「强语言特征」，命中则回退逻辑绝不把它交给其它语言。
     * 判定规则与语言识别共用一套（见 {@link LangDetector#hasStrongLanguageFeature(String)}）。
     */
    private boolean hasStrongLangFeature(String target) {
        return LangDetector.hasStrongLanguageFeature(target);
    }

    /** 语言代码 → 界面可读名（用于提示文案）；名称表见 {@link LanguageCatalog}。 */
    private static String phonemeLangName(String lang) {
        return LanguageCatalog.englishNameOf(lang);
    }

    /** 指定语言的当前音素词典 key（未选择则默认该语言第一本；无词典返回 null）。 */
    private String currentDictKey(String lang) {
        String saved = mSettings.getPhonemeDictKey(lang);
        List<PhonemeDictManager.DictInfo> dicts = PhonemeDictManager.getDictsForLang(lang);
        for (PhonemeDictManager.DictInfo d : dicts) {
            if (d.key.equals(saved)) {
                return d.key;
            }
        }
        return dicts.isEmpty() ? null : dicts.get(0).key;
    }

    /**
     * 菜单项：显示当前词典名。该语言「已下载」词典多本时可点击切换；
     * 单本已下载或无已下载词典则禁用（灰色），避免选择未下载的词典。
     */
    private void updatePhonemeDictMenuItem(Menu menu) {
        MenuItem item = menu.findItem(R.id.menu_item_phonetic_style);
        if (item == null) {
            return;
        }
        String lang = currentCardLanguage();
        List<PhonemeDictManager.DictInfo> ready = readyDictsForLang(lang);
        if (ready.isEmpty()) {
            item.setTitle(R.string.str_phoneme_dict_none);
            item.setEnabled(false);
            return;
        }
        if (ready.size() == 1) {
            item.setTitle(ready.get(0).displayName);
            item.setEnabled(false);
            return;
        }
        // 保存的 key 可能指向已删除/未下载的词典，此时展示第一本已下载的
        String currentKey = mSettings.getPhonemeDictKey(lang);
        String currentName = ready.get(0).displayName;
        for (PhonemeDictManager.DictInfo d : ready) {
            if (d.key.equals(currentKey)) {
                currentName = d.displayName;
                break;
            }
        }
        item.setTitle(currentName);
        item.setEnabled(true);
    }

    /** 当前语言已下载就绪的词典（未下载的不参与菜单选择）。 */
    private List<PhonemeDictManager.DictInfo> readyDictsForLang(String lang) {
        List<PhonemeDictManager.DictInfo> result = new ArrayList<>();
        for (PhonemeDictManager.DictInfo d : PhonemeDictManager.getDictsForLang(lang)) {
            if (PhonemeDictManager.isDictReady(this, d.key)) {
                result.add(d);
            }
        }
        return result;
    }

    /** 切换到当前语言的下一个「已下载」音素词典（多本时循环）。 */
    private void switchPhonemeDict() {
        String lang = currentCardLanguage();
        List<PhonemeDictManager.DictInfo> dicts = readyDictsForLang(lang);
        if (dicts.size() <= 1) {
            return;
        }
        String currentKey = mSettings.getPhonemeDictKey(lang);
        int idx = 0;
        for (int i = 0; i < dicts.size(); i++) {
            if (dicts.get(i).key.equals(currentKey)) {
                idx = i;
                break;
            }
        }
        int next = (idx + 1) % dicts.size();
        mSettings.setPhonemeDictKey(lang, dicts.get(next).key);
        invalidateOptionsMenu();
        Toast.makeText(this, dicts.get(next).displayName, Toast.LENGTH_SHORT).show();
    }

    /** 卡片是否允许自动播放：自动朗读单词或例句任一开启即允许（自动划卡依赖朗读完成后触发）。 */
    private boolean isAutoPlayAllowed() {
        return mSettings.getHistoryAutoReadWord() || mSettings.getHistoryAutoReadSentence();
    }

    /** 弹窗设置单词/例句的录音自动停止（检测静音自动结束）。 */
    private void showRecordAutoStopDialog() {
        final boolean[] cur = new boolean[]{
                mSettings.getHistoryRecordAutoStopWord(),
                mSettings.getHistoryRecordAutoStopSentence()};
        new AlertDialog.Builder(this)
                .setTitle(R.string.str_record_auto_stop_menu)
                .setMultiChoiceItems(
                        new String[]{getString(R.string.str_menu_auto_stop_word),
                                getString(R.string.str_menu_auto_stop_sentence)},
                        cur,
                        (dialog, which, isChecked) -> {
                            if (which == 0) {
                                mSettings.setHistoryRecordAutoStopWord(isChecked);
                            } else if (which == 1) {
                                mSettings.setHistoryRecordAutoStopSentence(isChecked);
                            }
                        })
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            NavUtils.navigateUpFromSameTask(this);
            return true;
        } else if (item.getItemId() == R.id.menu_item_group_name) {
            // 组名被挤进溢出菜单时：单击仍然切换最近两个组
            if (mAdapter != null) {
                mAdapter.quickSwitchGroup(mViewPager.getCurrentItem());
            }
            return true;
        } else if (item.getItemId() == R.id.menu_item_edit_card) {
            openEditActivity();
            return true;
        } else if (item.getItemId() == R.id.menu_item_card_language) {
            if (mAdapter != null) {
                mAdapter.showLanguageDialog(mViewPager.getCurrentItem());
            }
            return true;
        } else if (item.getItemId() == R.id.menu_item_auto_read) {
            showAutoReadDialog();
            return true;
        } else if (item.getItemId() == R.id.menu_item_auto_swipe) {
            if (!isAutoPlayAllowed()) {
                return true; // 不允许自动播放时不可用
            }
            boolean on = !mSettings.getHistoryAutoSwipeEnabled();
            mSettings.setHistoryAutoSwipeEnabled(on);
            if (!on) {
                cancelAutoSwipe();
            }
            invalidateOptionsMenu();
            Toast.makeText(this, on ? R.string.str_auto_swipe_on : R.string.str_auto_swipe_off,
                    Toast.LENGTH_SHORT).show();
            return true;
        } else if (item.getItemId() == R.id.menu_item_link_underline) {
            showLinkUnderlineStyleDialog();
            return true;
        } else if (item.getItemId() == R.id.menu_item_phonetic_style) {
            switchPhonemeDict();
            return true;
        } else if (item.getItemId() == R.id.menu_item_text_score) {
            showTextScoreDialog();
            return true;
        } else if (item.getItemId() == R.id.menu_item_phoneme_score) {
            showPhonemeScoreDialog();
            return true;
        } else if (item.getItemId() == R.id.menu_item_auto_stop) {
            showRecordAutoStopDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** 弹出例句可点击词下划线样式选择（波浪线/直线），切换后立即刷新当前卡片。 */
    private void showLinkUnderlineStyleDialog() {
        final int current = mSettings.getHistoryLinkUnderlineStyle();
        String[] items = {
                getString(R.string.str_link_underline_wavy),
                getString(R.string.str_link_underline_straight)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.str_link_underline_style)
                .setSingleChoiceItems(items, current, (dialog, which) -> {
                    mSettings.setHistoryLinkUnderlineStyle(which);
                    // 刷新卡片，应用新的下划线样式
                    if (mAdapter != null) {
                        mAdapter.notifyDataSetChanged();
                    }
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * 「自动朗读」快捷设置：单词/例句的开关与朗读次数，与历史记录设置页共用同一份配置。
     * 改动即时保存；确认后刷新菜单（「自动划卡」的可用性依赖自动朗读开关）。
     */
    private void showAutoReadDialog() {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.dialog_history_auto_read, null);
        SwitchCompat wordSwitch = view.findViewById(R.id.switch_dialog_auto_read_word);
        EditText wordCount = view.findViewById(R.id.et_dialog_auto_read_word_count);
        SwitchCompat sentenceSwitch = view.findViewById(R.id.switch_dialog_auto_read_sentence);
        EditText sentenceCount = view.findViewById(R.id.et_dialog_auto_read_sentence_count);

        wordSwitch.setChecked(mSettings.getHistoryAutoReadWord());
        wordCount.setText(String.valueOf(mSettings.getHistoryAutoReadWordCount()));
        wordSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryAutoReadWord(isChecked));
        bindAutoReadCountInput(wordCount, mSettings::setHistoryAutoReadWordCount);

        sentenceSwitch.setChecked(mSettings.getHistoryAutoReadSentence());
        sentenceCount.setText(String.valueOf(mSettings.getHistoryAutoReadSentenceCount()));
        sentenceSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                mSettings.setHistoryAutoReadSentence(isChecked));
        bindAutoReadCountInput(sentenceCount, mSettings::setHistoryAutoReadSentenceCount);

        new AlertDialog.Builder(this)
                .setTitle(R.string.str_auto_read_section)
                .setView(view)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> invalidateOptionsMenu())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 朗读次数输入框：解析为不小于 1 的整数并保存（与设置页行为一致）。 */
    private void bindAutoReadCountInput(EditText et, java.util.function.IntConsumer saver) {
        et.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                int value = 1;
                try {
                    value = Integer.parseInt(s.toString().trim());
                } catch (Exception ignored) {
                }
                saver.accept(Math.max(1, value));
            }
        });
    }

    // ==================== 编辑卡片 ====================

    private static final int REQUEST_EDIT = 1001;

    private void openEditActivity() {
        if (mViewPager == null) {
            return;
        }
        int pos = mViewPager.getCurrentItem();
        long ts = -1;
        if (mAdapter != null && pos >= 0 && pos < mAdapter.getCount()) {
            HistoryPOJO h = mAdapter.getItem(pos);
            if (h != null) {
                ts = h.getTimeStamp();
            }
        }
        Intent intent = new Intent(this, HistoryCardEditActivity.class);
        intent.putExtra(EXTRA_INITIAL_TIMESTAMP, ts);
        intent.putExtra(EXTRA_SEARCH_QUERY, getIntent().getStringExtra(EXTRA_SEARCH_QUERY));
        intent.putExtra(EXTRA_SEARCH_SCOPE,
                getIntent().getIntExtra(EXTRA_SEARCH_SCOPE, HistoryFragment.SCOPE_WORD));
        intent.putExtra(EXTRA_SEARCH_AI_BUTTON_ID, getIntent().getStringExtra(EXTRA_SEARCH_AI_BUTTON_ID));
        startActivityForResult(intent, REQUEST_EDIT);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && mPendingRecordAfterPermission) {
                mPendingRecordAfterPermission = false;
                onRecordDown();
            } else {
                mPendingRecordAfterPermission = false;
                Toast.makeText(this, R.string.str_record_mic_permission, Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EDIT && resultCode == RESULT_OK) {
            reloadCards();
        }
    }

    /** 从编辑页返回后，按最新数据重建卡片列表并保持当前卡片。 */
    private void reloadCards() {
        if (mViewPager == null) {
            return;
        }
        int pos = mViewPager.getCurrentItem();
        long currentTs = -1;
        if (mAdapter != null && pos >= 0 && pos < mAdapter.getCount()) {
            HistoryPOJO h = mAdapter.getItem(pos);
            if (h != null) {
                currentTs = h.getTimeStamp();
            }
        }
        List<HistoryPOJO> list = buildCardList(this, getIntent());
        HistoryCardPagerAdapter adapter = new HistoryCardPagerAdapter(this, list, new HistoryCardAdapter.SpeakListener() {
            @Override
            public void speak(String text) {
                HistoryCardActivity.this.speak(text);
            }

            @Override
            public void showVoicePicker(String text) {
                HistoryCardActivity.this.showVoicePicker(text);
            }
        });
        mAdapter = adapter;
        mViewPager.setAdapter(adapter);
        int initial = findIndexByTimestamp(list, currentTs);
        mViewPager.setCurrentItem(initial);
    }

    @Override
    protected void onDestroy() {
        cancelAutoSwipe();
        SherpaTextScore.INSTANCE.cancel();
        mTtsRetryHandler.removeCallbacksAndMessages(null);
        PlayAudioManager.killAll();
        cancelRecordAnimations();
        mWaveformProgressHandler.removeCallbacksAndMessages(null);
        mPlayingWaveformView = null;
        // 声学音素评分执行器
        mAcousticExecutor.shutdown();
        mPendingAcousticContext = null;
        // 停止录音
        mRecording = false;
        if (mRecordThread != null) {
            try {
                mRecordThread.interrupt();
                mRecordThread.join(500);
            } catch (InterruptedException ignored) {
            }
            mRecordThread = null;
        }
        if (mAudioRecord != null) {
            try {
                mAudioRecord.stop();
            } catch (Exception ignored) {
            }
            mAudioRecord.release();
            mAudioRecord = null;
        }
        // 释放 Whisper 会话
        if (mWhisper != null) {
            mWhisper.destroy();
            mWhisper = null;
        }
        // 清理临时录音文件
        File[] wavs = getCacheDir().listFiles((dir, name) ->
                name.startsWith("pronunciation_") || name.startsWith("standard_pron_")
                        || name.startsWith("waveform_play_")
                        || name.startsWith(USER_COPY_PREFIX));
        if (wavs != null) {
            for (File f : wavs) {
                f.delete();
            }
        }
        mStandardPronViews.clear();
        mStandardPronFiles.clear();
        // 缓存文件同为 standard_pron_ 前缀，已随上面的临时文件一并删除
        mStandardPronCache.clear();
        mStandardPronKeys.clear();
        mSpeakQueue.clear();
        for (String path : mTtsPlaybackMap.values()) {
            File f = new File(path);
            if (f.exists()) {
                f.delete();
            }
        }
        mTtsPlaybackMap.clear();
        if (mTts != null) {
            mTts.stop();
            mTts.shutdown();
            mTts = null;
        }
        super.onDestroy();
    }

    /** 声学音素评分的待执行上下文（标准发音合成完成后消费）。 */
    private static final class AcousticContext {
        final File userWavCopy;
        final String target;
        /** 语言判定参考文本（优先该卡片的整句例句）；为空时回退用 target 判定。 */
        final String langRef;
        final boolean isWord;
        final TextView scoreView;
        final PhonemeScoreView phonemeView;
        final WaveformView standardWave;
        final WaveformView userWave;
        /** 是否启用了 Whisper 文本分（禁用时文本分永远不存在）。 */
        final boolean wantTextScore;

        // —— 以下字段在阶段并行下由不同线程/回调先后写入 ——
        /** Whisper 识别文本；null 表示尚未识别或未启用。 */
        volatile String recognized;
        /** 文本分 0~100；-1 表示尚不可用（Whisper 未完成或未启用）。 */
        volatile int textScore = -1;
        /** 声学音素分（CtcPhonemeScorer 完成后写入）；-1 表示未完成。 */
        volatile int acousticScore = -1;
        /** 声学评分完整结果（含词音素分），完成后写入。 */
        volatile ScoreResult result;
        /** 实际用于声学评分的语言（runAcousticScoring 选出后写入；未写入时为 null）。 */
        volatile String phonemeLang;

        AcousticContext(File userWavCopy, String target, String langRef, boolean isWord,
                        boolean wantTextScore,
                        TextView scoreView, PhonemeScoreView phonemeView,
                        WaveformView standardWave, WaveformView userWave) {
            this.userWavCopy = userWavCopy;
            this.target = target;
            this.langRef = langRef;
            this.isWord = isWord;
            this.wantTextScore = wantTextScore;
            this.scoreView = scoreView;
            this.phonemeView = phonemeView;
            this.standardWave = standardWave;
            this.userWave = userWave;
            this.recognized = null;
        }

        /** 是否已具备可融合的文本分。 */
        boolean hasTextScore() {
            return textScore >= 0;
        }
    }
}
