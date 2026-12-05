
package com.mmjang.ankihelper.ui.popup;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.os.SystemClock;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.Editable;
import android.text.Html;
import android.text.Selection;
import android.text.Spannable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.util.SparseBooleanArray;
import android.view.ActionMode;
import android.view.Display;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import androidx.core.widget.NestedScrollView;
import android.widget.SeekBar;
import android.widget.SimpleCursorAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.danikula.videocache.HttpProxyCacheServer;
import com.danikula.videocache.file.Md5FileNameGenerator;
import com.google.android.gms.common.util.ArrayUtils;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.ichi2.anki.api.NoteInfo;
import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.R;
import com.mmjang.ankihelper.anki.AnkiDroidHelper;
import com.mmjang.ankihelper.data.Settings;
import com.mmjang.ankihelper.data.ai.AIServiceManager;
import com.mmjang.ankihelper.data.ai.AIServerConfig;
import com.mmjang.ankihelper.data.ai.AiDefinitionAnnotator;
import com.mmjang.ankihelper.data.ai.LLMBackend;
import com.mmjang.ankihelper.data.ai.PromptConfig;
import com.mmjang.ankihelper.data.database.ExternalDatabase;
import com.mmjang.ankihelper.data.dict.BatchClip;
import com.mmjang.ankihelper.data.dict.BingOxford;
import com.mmjang.ankihelper.data.dict.Cloze;
import com.mmjang.ankihelper.data.dict.Collins;
import com.mmjang.ankihelper.data.dict.CollinsEnEn;
import com.mmjang.ankihelper.data.dict.CustomDictionary;
import com.mmjang.ankihelper.data.dict.Definition;
import com.mmjang.ankihelper.data.dict.DictLanguageType;
import com.mmjang.ankihelper.data.dict.DictionaryDotCom;
import com.mmjang.ankihelper.data.dict.DictionaryRegister;
import com.mmjang.ankihelper.data.dict.Dub91Sentence;
import com.mmjang.ankihelper.data.dict.EnglishSentenceSet;
import com.mmjang.ankihelper.data.dict.EudicSentence;
import com.mmjang.ankihelper.data.dict.Getyarn;
import com.mmjang.ankihelper.data.dict.Handian;
import com.mmjang.ankihelper.data.dict.IDictionary;
import com.mmjang.ankihelper.data.dict.IdiomDict;
import com.mmjang.ankihelper.data.dict.AIDict;
import com.mmjang.ankihelper.data.dict.Mdict;
import com.mmjang.ankihelper.data.dict.MultiMdx;
import com.mmjang.ankihelper.data.dict.Mnemonic;
import com.mmjang.ankihelper.data.dict.MultiMdxConfig;
import com.mmjang.ankihelper.data.dict.mdict.MdictInformation;
import com.mmjang.ankihelper.data.dict.mdict.MdictManager;
import com.mmjang.ankihelper.data.dict.Ode2;
import com.mmjang.ankihelper.data.dict.RenRenCiDianSentence;
import com.mmjang.ankihelper.data.dict.UrbanAutoCompleteAdapter;
import com.mmjang.ankihelper.data.dict.VocabCom;
import com.mmjang.ankihelper.data.dict.WebsterLearners;
import com.mmjang.ankihelper.data.history.HistoryUtil;
import com.mmjang.ankihelper.data.model.UserTag;
import com.mmjang.ankihelper.data.plan.OutputPlanPOJO;
import com.mmjang.ankihelper.domain.CBWatcherService;
import com.mmjang.ankihelper.domain.FinishActivityManager;
import com.mmjang.ankihelper.domain.PlayAudioManager;
import com.mmjang.ankihelper.domain.PronounceManager;
import com.mmjang.ankihelper.ui.plan.ComplexElement;
import com.mmjang.ankihelper.ui.share.SharePopupWindow;
import com.mmjang.ankihelper.ui.translation.TranslateBuilder;
import com.mmjang.ankihelper.util.ActivityUtil;
import com.mmjang.ankihelper.util.DarkModeUtils;
import com.mmjang.ankihelper.util.FBReaderJumpIntentUtil;
import com.mmjang.ankihelper.util.FileUtils;
import com.mmjang.ankihelper.widget.BigBangLayout;
import com.mmjang.ankihelper.widget.BigBangLayoutWrapper;
import com.mmjang.ankihelper.widget.MathxView;
import com.mmjang.ankihelper.widget.MultiSpinner;
import com.mmjang.ankihelper.widget.button.MLLabel;
import com.mmjang.ankihelper.widget.button.MLLabelButton;
import com.mmjang.ankihelper.widget.NoteEditText;
import com.mmjang.ankihelper.widget.button.PerformEditButton;
import com.mmjang.ankihelper.util.BuildConfig;
import com.mmjang.ankihelper.util.ClipboardUtils;
import com.mmjang.ankihelper.util.ColorThemeUtils;
import com.mmjang.ankihelper.util.Constant;
import com.mmjang.ankihelper.util.CrashManager;
import com.mmjang.ankihelper.util.DialogUtil;
import com.mmjang.ankihelper.util.FieldUtil;
import com.mmjang.ankihelper.util.PerformEdit;
import com.mmjang.ankihelper.util.PunctuationUtil;
import com.mmjang.ankihelper.util.RegexUtil;
import com.mmjang.ankihelper.util.ScreenUtils;
import com.mmjang.ankihelper.util.StringUtil;
import com.mmjang.ankihelper.util.TextSplitter;
import com.mmjang.ankihelper.util.ToastUtil;
import com.mmjang.ankihelper.util.Trace;
import com.mmjang.ankihelper.util.Utils;
import com.mmjang.ankihelper.util.StorageUtils;
import com.tonyodev.fetch2.Download;
import com.tonyodev.fetch2.Error;
import com.tonyodev.fetch2.Fetch;
import com.tonyodev.fetch2.FetchConfiguration;
import com.tonyodev.fetch2.FetchListener;
import com.tonyodev.fetch2.NetworkType;
import com.tonyodev.fetch2.Priority;
import com.tonyodev.fetch2.Request;
import com.tonyodev.fetch2core.DownloadBlock;
import com.tonyodev.fetch2core.Func;

import org.apache.commons.lang.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.litepal.crud.DataSupport;


import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;


import static com.mmjang.ankihelper.util.FieldUtil.getBlankSentence;
import static com.mmjang.ankihelper.util.FieldUtil.getBoldSentence;
import static com.mmjang.ankihelper.util.FieldUtil.getNormalSentence;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;

public class PopupActivity extends AppCompatActivity implements BigBangLayoutWrapper.ActionListener, TextToSpeech.OnInitListener {
    List<IDictionary> dictionaryList;
    IDictionary currentDictionary;
    List<OutputPlanPOJO> outputPlanList;
    OutputPlanPOJO currentOutputPlan;
    String tempPlan = "";
    Settings settings;
    String mTextToProcess;
    String mPlanNameFromIntent;
    String mCurrentKeyWord="";
    String mLastSearchedWord = "";
    // 通过「查询历史」打开时，不重复记录历史
    boolean mFromHistory = false;
    String mHistoryViewWord = "";
    String mNoteEditedByUser = "";
    String originInentStr = "";
    String originKey = "";
    Set<String> mTagEditedByUser = new HashSet<>();
    //posiblle pre set target word
    String mTargetWord;
    //possible url from dedicated borwser
    String mUrl = "";
    //possible specific note id to update
    Long mUpdateNoteId = 0L;
    Long mPreNoteId = 0L;
    //!!!!!!!!!!!important!!! boolean, if the plan spinner is during init, forbid asyncsearch;
    boolean isDuringPlanSpinnerInit = false;
    //update action   replace/append    append is the default action, to prevent data loss;
    String mUpdateAction;
    //possible bookmark id from fbreader
    String mFbReaderBookmarkId;
    //translation
    String mTranslatedResult = "";
    boolean needTranslation = false;
    boolean isRefreshedBigBang  = false;
    int preTranslationEngineIndex = 0;
    //views
    AutoCompleteTextView acTextView;
    Button btnSearch;
    ImageButton btnSetMMdxDict;
    ImageButton btnSetAIDict;
    ImageButton btnPronounce;
    Spinner planSpinner;
    Spinner pronounceLanguageSpinner;
    private int pickedSentencePronouceLanguageIndex;
    // MultiMdx 成员 Mdict 实例缓存（用于 WebView 资源加载）
    private Map<Integer, com.cy.mdict.Mdict> mMultiMdxMemberCache = null;
    private AnkiDroidHelper mAnkiDroid;
    private Map<Long, String> deckList;
    private long currentDeckId;
    Spinner deckSpinner;

    //RecyclerView recyclerViewDefinitionList;
    CardView mCvPopupToolbar;
    ImageButton mBtnEditNote;
    ImageButton mBtnEditTag;
    ImageButton mBtnTranslation;
    ImageButton mBtnFooterRotateLeft;
    ImageButton mBtnFooterRotateRight;
    ImageButton mBtnFooterScrollTop;
    ImageButton mBtnFooterScrollBottom;
    ImageButton mBtnFooterShare;
    ImageButton mBtnFooterAIAnnotate;
    ImageButton mBtnFooterSearch;
    ImageButton mBtnFooterCopy;
    ProgressBar progressBar;
    ProgressBar mMediaProgress;

    CardView mCardViewTranslation;
    EditText mEditTextTranslation;

    //SurfaceView
    SurfaceView mSurfaceView;
    SurfaceHolder surfaceHolder;

    //fab
    //FloatingActionButton mFab;
    NestedScrollView scrollView;
    View spinnerBar;
    int spinnerBarNaturalTop = -1;
    //plan b
    LinearLayout viewDefinitionList;
    List<Definition> mDefinitionList;

    // WebView lazy loading
    private static final int WEBVIEW_BUFFER_CARDS = 2;
    private SparseBooleanArray mWebViewLoaded;
    private boolean mWebViewScrollSetupDone;
    private int mImmediateLoadLimit = 4; // 根据内容动态调整 1~4

    // 缓存 cacheDir 避免每次在 UI 线程调用 StorageUtils.getIndividualCacheDirectory
    private String mCacheDir;

    // MDD 资源缓存: foundKey → byte[], 避免反复查 MDD
    private final ConcurrentHashMap<String, byte[]> mMddCache = new ConcurrentHashMap<>();
    private final HashSet<String> mMddNotFound = new HashSet<>(); // 已知不存在的 key
    // MDD 音频文件名收集器，用于 MDD🔊 导出字段
    private final LinkedHashSet<String> mMddAudioCollector = new LinkedHashSet<>();

    /**
     * Read all bytes from an InputStream.
     */
    private byte[] readAllBytes(InputStream is) throws IOException {
        try (is) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(Math.max(8192, is.available()));
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) != -1) {
                buffer.write(buf, 0, len);
            }
            return buffer.toByteArray();
        }
    }

    /**
     * 构建 MDD 缓存 key（作用域到 mdict 实例），避免不同词典间 key 冲突。
     */
    private static String mddCacheKey(com.cy.mdict.Mdict mdict, String key) {
        return Integer.toHexString(System.identityHashCode(mdict)) + "|" + key;
    }

    /**
     * 从 MDD 获取资源，优先走缓存。小文件（≤256KB）缓存字节，每次返回新 stream。
     */
    private InputStream getCachedMddResource(com.cy.mdict.Mdict mdict, String key) {
        if (key == null) return null;
        String ck = mddCacheKey(mdict, key);
        if (mMddNotFound.contains(ck)) return null;

        byte[] cached = mMddCache.get(ck);
        if (cached != null) {
            return new ByteArrayInputStream(cached);
        }

        InputStream is = mdict.getResourceByKey(key);
        if (is == null) {
            mMddNotFound.add(ck);
            return null;
        }

        try {
            byte[] bytes = readAllBytes(is);
            if (bytes.length <= 256 * 1024) { // ≤256KB 才缓存
                mMddCache.put(ck, bytes);
            }
            return new ByteArrayInputStream(bytes);
        } catch (IOException e) {
            return null;
        } finally {
            try { is.close(); } catch (Exception ignored) {}
        }
    }


    //media
//    MediaPlayer mAudioMediaPlayer;
    MediaPlayer mVideoMediaPlayer;

    //tts
    TextToSpeech mTts;

    HashMap<String, String> recordsMap;
    final ConcurrentHashMap<String, String> ttsPlaybackMap = new ConcurrentHashMap<>();
    int mTtsStatus = TextToSpeech.STOPPED;
    boolean toLoadTTS = false;

    boolean hasPlusItemBeenClicked = false;
    //save thread running.
    Thread mPreThread;
    private volatile int mSearchGeneration = 0;  // incremented each asyncSearch to cancel stale streams
    private final List<MdxCustomActionWebView> mActiveWebViews = new ArrayList<>();  // tracked for proper cleanup
    private Thread[] mCurrentAiStreamThread = new Thread[1];  // current AI lookup stream thread
    private boolean mStreamUserScrolled = false;              // user manually scrolled during AI stream
    private AiStreamSession mAiStreamSession;                 // 当前 AI 词典查询会话（含卡死看门狗）
    private Runnable mAiStreamWatchdog;                       // 当前会话的看门狗任务

    // ==================== AI 标注（非 AI 词典的语境释义高亮） ====================
    /** 底部 AI 标注按钮是否处于高亮（开启）状态。 */
    private boolean mAiAnnotationEnabled = false;
    /** 每次查词/切换开关都会递增，用来丢弃过期的标注结果。 */
    private volatile int mAiAnnotationGeneration = 0;
    /** 本次标注请求是否已经结束（成功或失败）。 */
    private boolean mAiAnnotationDone = false;
    /** 标注失败时的提示；null 表示成功。 */
    private String mAiAnnotationError = null;
    /** 卡片位置 → 匹配到的释义项。 */
    private final Map<Integer, List<AiDefinitionAnnotator.Match>> mAiAnnotationMatches = new HashMap<>();
    /** 本次请求中实际包含候选释义项的卡片位置。 */
    private final Set<Integer> mAiAnnotationIncludedCards = new HashSet<>();
    /** 已把高亮结果写入 WebView 的卡片位置，避免重复执行。 */
    private final Set<Integer> mAiAnnotationAppliedCards = new HashSet<>();
    private Thread mAiAnnotationThread;
    /** MDX 词典内容可能由页面脚本延迟渲染，未定位到元素时最多重试次数。 */
    private static final int AI_ANNOTATION_MAX_RETRY = 5;

    //cacheAudio
    HttpProxyCacheServer mProxy;

    //downloader
    Fetch fetch;
    FetchListener fetchListener;

    boolean isClicked = false;
    int heightDpChanged = 0;
    int widthDpChanged = 0;
    private static final int NORMAL_HEIGHT = 2280;

    boolean isFetchDownloading = false;
    boolean isRedrawing = false;

    boolean hasInit = false;
    boolean ankiDroidIsOk = true;
//    String selectedTextMdx = "";
    //async event
    private static final int PROCESS_DEFINITION_LIST = 1;
    private static final int ASYNC_SEARCH_FAILED = 2;
    private static final int TRANSLATION_DONE = 3;
    private static final int TRANSLATIOn_FAILED = 4;
    //view tag
    private static final int TAG_NOTE_ID_LONG = 5;

    //streaming lookup
    private static final int PROCESS_SINGLE_DEFINITION = 10;
    private static final int PROCESS_STREAM_COMPLETE = 11;

    private static final String MODE_CREATE = "create";
    private static final String MODE_APPEND = "append";
    private static final String MODE_REPLACE = "replace";
    private static final String MODE_NOTEID = "noteid";
    //async
    @SuppressLint("HandlerLeak")
    final Handler mHandler = new Handler() {
        @Override
        public void handleMessage(Message msg) {
            switch (msg.what) {
                case PROCESS_DEFINITION_LIST:
                    showSearchButton();
                    mDefinitionList = (List<Definition>) msg.obj;
                    if(!PopupActivity.this.isDestroyed()) {
                        processDefinitionList(mDefinitionList);
                    }
                    break;
                case PROCESS_SINGLE_DEFINITION:
                    if(!PopupActivity.this.isDestroyed()) {
                        Definition def = (Definition) msg.obj;
                        mDefinitionList.add(def);
                        int pos = mDefinitionList.size() - 1;
                        viewDefinitionList.addView(getCardFromDefinition(def, pos));
                        // 根据第一条内容长度决定立即加载个数
//                        if (pos == 0) {
//                            int len = def.getDisplayHtml() != null ? def.getDisplayHtml().length() : 0;
//                            if (len >= 16000) {
//                                mImmediateLoadLimit = 1;
//                            } else if (len >= 8000) {
//                                mImmediateLoadLimit = 2;
//                            } else {
//                                mImmediateLoadLimit = 4;
//                            }
//                        }
                        // 初始可见区域的卡片立即加载 WebView
                        if (pos < mImmediateLoadLimit) {
                            View card = viewDefinitionList.getChildAt(pos);
                            if (card != null && !mWebViewLoaded.get(pos)) {
                                loadWebViewForCard(card, pos);
                                mWebViewLoaded.put(pos, true);
                            }
                        }
                    }
                    break;
                case PROCESS_STREAM_COMPLETE:
                    Trace.i("StreamScroll", "PROCESS_STREAM_COMPLETE arg1=" + msg.arg1 + " mStreamUserScrolled=" + mStreamUserScrolled);
                    showSearchButton();
                    if(mDefinitionList.isEmpty()) {
                        viewDefinitionList.setMinimumHeight(viewDefinitionList.getMinimumHeight());
                    }
                    loadVisibleWebViews();
                    backfillHistoryDefinition();
                    requestAiAnnotationForAllCards();
                    // Only scroll to card top if the user wasn't reading the stream content
                    // (arg1=1 means user had manually scrolled, skip auto-scroll)
                    if (msg.arg1 != 1) {
                        scrollView.scrollTo(bigBangLayout.getScrollX(), bigBangLayout.getHeight()-ScreenUtils.getAvailableScreenHeight(PopupActivity.this)/2);
                    }
                    break;
                case ASYNC_SEARCH_FAILED:
                    showSearchButton();
                    ToastUtil.show( (String) msg.obj);
                    break;
                case TRANSLATION_DONE:
                    String result = (String) msg.obj;
                    String[] splitted = result.split("\n");
                    if (splitted.length > 0 && splitted[0].equals("error")) {
                        ToastUtil.show( result);
                        break;
                    }
                    mEditTextTranslation.setText((result));
                    showTranslateDone();
                    showTranslationCardView(true);
                    // 保存例句翻译到历史记录（回填该单词最新一条查词记录）
                    if (!mFromHistory && !TextUtils.isEmpty(mLastSearchedWord) && !TextUtils.isEmpty(result)) {
                        HistoryUtil.updateWordLookupTranslation(mLastSearchedWord, result);
                    }
                    // 保存例句翻译到共享缓存，历史卡片（同例句）可通过例句匹配显示
                    if (!TextUtils.isEmpty(mTextToProcess) && !TextUtils.isEmpty(result)) {
                        ExternalDatabase.getInstance().saveSentenceTranslation(mTextToProcess, result);
                    }
                    break;
                default:
                    showTranslateNormal();
                    ToastUtil.show( (String) msg.obj);
                    break;
            }
        }
    };
    private BigBangLayout bigBangLayout;
    private BigBangLayoutWrapper bigBangLayoutWrapper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ColorThemeUtils.setColorTheme(PopupActivity.this, Constant.StyleBaseTheme.Transparent);
        super.onCreate(savedInstanceState);
        settings = Settings.getInstance(MyApplication.getContext());
        settings.put(Settings.POPUP_DISPLAY_STATE, true);
        FinishActivityManager.getManager().addActivity(this);
//        StorageUtils.generateCachePath();
        //初始化 错误日志系统
        CrashManager.getInstance(this);
        ankiDroidIsOk = ActivityUtil.checkAndStartAnkiDroid(PopupActivity.this);
        mCacheDir = StorageUtils.getIndividualCacheDirectory(getApplicationContext()).getAbsolutePath();
        setStatusBarColor();
        setContentView(R.layout.activity_popup);
        initAnkiApi();
//        getActionBar().hide();
        //set animation
        overridePendingTransition(R.anim.slide_in, R.anim.slide_out);
        scrollView = (NestedScrollView) findViewById(R.id.scrollView);
        spinnerBar = findViewById(R.id.spinner_bar);
        scrollView.setOnScrollChangeListener((NestedScrollView v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) -> {
            loadVisibleWebViews();

            if (spinnerBarNaturalTop < 0) return;
            if (scrollY >= spinnerBarNaturalTop) {
                float translation = scrollY - spinnerBarNaturalTop;
                spinnerBar.setTranslationY(translation);
                spinnerBar.setZ(10f);
                if (spinnerBar.getBackground() == null) {
                    spinnerBar.setBackgroundResource(R.drawable.gradient_popup_background);
                }
            } else {
                spinnerBar.setTranslationY(0);
                spinnerBar.setZ(0f);
                if (spinnerBar.getBackground() != null) {
                    spinnerBar.setBackground(null);
                }
            }
        });
        scrollView.post(() -> {
            spinnerBarNaturalTop = spinnerBar.getTop();
            View v = spinnerBar;
            while (v.getParent() != scrollView) {
                v = (View) v.getParent();
                spinnerBarNaturalTop += v.getTop();
            }
        });
        //
        assignViews();
        initBigBangLayout();
        loadData(); //dictionaryList;
//        populatePlanSpinner();
        setEventListener();
        initVisible();
        reorderToolbar();
        initFetch();

        if (settings.getMoniteClipboardQ()) {
            startCBService();
        } else {
            stopCBService();
        }

//        handleIntent();
//        handleIntent();

//        getIntent().putExtra(Constant.INTENT_ANKIHELPER_ACTION, false);
//        processTextFromFxService();
        //async invoke droid
        asyncInvokeDroid();

        //tts init
        //初始化语音。这是一个异步操作。初始化完成后调用oninitListener(第二个参数)。
        if(mTts != null) {
            mTts.stop();
            mTts.shutdown();
        }
        mTts = new TextToSpeech(getApplicationContext(), this);
        recordsMap = new HashMap<>();
        //cache
        mProxy = new HttpProxyCacheServer.Builder(PopupActivity.this).maxCacheSize(Constant.DEFAULT_MAX_SIZE).build();


        if(!hasInit) {
            if (savedInstanceState != null && savedInstanceState.containsKey("savedText")) {
                mTextToProcess = savedInstanceState.getString("savedText", "");
                if (mUpdateAction == null) {
                    mUpdateAction = MODE_CREATE;
                }
                if (!TextUtils.isEmpty(mTextToProcess)) {
                    populateWordSelectBox();
                    bigBangLayout.post(() -> {
                        setTargetWord();
                        if (Utils.containsTranslationField(currentOutputPlan, mUpdateAction) && settings.getPopupToolbarAutomaticTranslationEnable()) {
                            asyncTranslate(mTextToProcess);
                        }
                    });
                }
            } else {
                handleIntent();
                processTextFromFxService();
            }
            //没有内容时隐藏空白BigBang
            if (TextUtils.isEmpty(mTextToProcess)) {
                bigBangLayoutWrapper.setVisibility(View.GONE);
                mEditTextTranslation.setVisibility(View.GONE);
            }
            hasInit = true;
            //复位标志位，防止 onWindowFocusChanged 重复触发重新读取剪贴板
            isFromFxService = false;
            isFromClipboardByWatcherService = false;
            isFromClipboardByFloating = false;
            isFromClipboard = false;
        }
        populatePlanSpinner();
        ToastUtil.show(Constant.NoteMode.values()[settings.get(Settings.NOTE_MODE, 0)].getNameResId(),
                Gravity.TOP);

    }

    @Override
    protected void onResume() {
        super.onResume();
        // 标记弹窗在前台，划词助手在弹窗内不弹自定义 Toast
        MyApplication.popupInForeground = true;

        Intent intent = getIntent();
        if (intent == null) {
            return;
        }

        String process = intent.getStringExtra(Intent.EXTRA_TEXT);
        boolean isAction = intent.getBooleanExtra(Constant.INTENT_ANKIHELPER_ACTION, false);
        if(hasInit && !TextUtils.isEmpty(process) &&
                (
                    process.equals(Constant.FLOATING_USE_CLIPBOARD_CONTENT_FLAG) ||
                    process.equals(Constant.USE_CLIPBOARD_CONTENT_FLAG) ||
                    process.equals(Constant.USE_FX_SERVICE_CB_FLAG)
                            || isAction
                )) {
            // 已有内容时，悬浮按钮不产生任何影响
            if(!TextUtils.isEmpty(mTextToProcess)) {
                return;
            }
            String preResumeText = mTextToProcess;
            handleIntent();
            processTextFromFxService();
            if (TextUtils.isEmpty(mTextToProcess) && !TextUtils.isEmpty(preResumeText)) {
                mTextToProcess = preResumeText;
                mEditTextTranslation.setVisibility(View.VISIBLE);
                bigBangLayoutWrapper.setVisibility(View.VISIBLE);
            }
        }
//        }
//        processTextFromFxService();
    }

    private void setTransparent(float alpha) {
        Window window=getWindow();
        WindowManager.LayoutParams wl = window.getAttributes();
        wl.flags=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        wl.alpha=alpha;//这句就是设置窗口里崆件的透明度的．０.０全透明．１.０不透明．
        window.setAttributes(wl);
    }

    private boolean isTransparent() {
        Window window=getWindow();
        WindowManager.LayoutParams wl = window.getAttributes();
        if(wl.alpha > 0.0f) {
            return false;
        }
        return true;
    }

    private void asyncInvokeDroid() {
        new Thread(
                new Runnable() {
                    @Override
                    public void run() {
                        try {
                            MyApplication.getAnkiDroid().getApi().getDeckList();
                        } catch (Exception e) {
                        }
                    }
                }
        ).start();
    }

    //ed

    private void setTargetWord() {
        setTargetWord(settings.get(Settings.POPUP_SWITCH_AUTO_SEARCH, false));
    }
    private void setTargetWord(boolean isAutomaticSearch) {

//        String word = "";
//        if (!TextUtils.isEmpty(mTargetWord)) {
//            word = mTargetWord;
//        } else {
//            word = mTextToProcess;
//        }
//
//        for (BigBangLayout.Line line : bigBangLayout.getLines()) {
//            List<BigBangLayout.Item> items = line.getItems();
//            for (BigBangLayout.Item item : items) {
//                if (item.getText().equals(word)) {
//                    item.setSelected(true);
//                }
//            }
//        }
//        acTextView.setText(word);
//        asyncSearch(word);

        if (!TextUtils.isEmpty(mTargetWord)) {
//            for (BigBangLayout.Line line : bigBangLayout.getLines()) {
//                List<BigBangLayout.Item> items = line.getItems();
//                for (BigBangLayout.Item item : items) {
//                    if (item.getText().equals(mTargetWord)) {
//                        item.setSelected(true);
//                    }
//                }
//            }

            bigBangLayout.selectTargetText(mTargetWord);

            acTextView.setText(mTargetWord);
            if(isAutomaticSearch) {
                asyncSearch(mTargetWord);
            }
//        } else if (mTextToProcess.matches("[a-zA-Z\\-]*") || mTextToProcess.length() == 1) {
        } else if (RegexUtil.isEnglish(mTextToProcess) ||
                RegexUtil.isRussian(mTextToProcess) ||
                RegexUtil.isSpecialWord(mTextToProcess) ||
                mTextToProcess.length() == 1) {
            //bug
            for (BigBangLayout.Line line : bigBangLayout.getLines()) {
                List<BigBangLayout.Item> items = line.getItems();
                for (BigBangLayout.Item item : items) {
                    if (item.getText().equals(mTextToProcess)) {
                        item.setSelected(true);
                    }
                }
            }
            acTextView.setText(mTextToProcess);
            if(isAutomaticSearch)
                asyncSearch(mTextToProcess);
        }
    }

    private void setStatusBarColor() {
        int statusBarColor = 0;
        if (Build.VERSION.SDK_INT >= 21) {
            statusBarColor = getWindow().getStatusBarColor();
        }
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(statusBarColor);
        }
    }

    private void assignViews() {
        acTextView = (AutoCompleteTextView) findViewById(R.id.edit_text_hwd);
        btnSearch = (Button) findViewById(settings.getLeftHandModeQ() ? R.id.btn_search_left : R.id.btn_search);
        progressBar = (ProgressBar) findViewById(settings.getLeftHandModeQ() ? R.id.progress_bar_left : R.id.progress_bar);
        btnSetMMdxDict = (ImageButton) findViewById(R.id.btn_set_mmdx_dict);
        btnSetAIDict = (ImageButton) findViewById(R.id.btn_set_aidict);
        btnPronounce = ((ImageButton) findViewById(R.id.btn_pronounce));
        planSpinner = (Spinner) findViewById(R.id.plan_spinner);
        deckSpinner = (Spinner) findViewById(R.id.deck_spinner);
        pronounceLanguageSpinner = (Spinner) findViewById(R.id.language_spinner);
        //recyclerViewDefinitionList = (RecyclerView) findViewById(R.id.recycler_view_definition_list);
        viewDefinitionList = (LinearLayout) findViewById(R.id.view_definition_list);
        mCvPopupToolbar = (CardView) findViewById(R.id.cv_popup_toolbar);
        mBtnEditNote = (ImageButton) findViewById(R.id.footer_note);
        mBtnEditTag = (ImageButton) findViewById(R.id.footer_tag);
        bigBangLayout = (BigBangLayout) findViewById(R.id.bigbang_layout);
        bigBangLayoutWrapper = (BigBangLayoutWrapper) findViewById(R.id.bigbang_wrapper);
        mCardViewTranslation = (CardView) findViewById(R.id.cardview_translation);
        mBtnTranslation = (ImageButton) findViewById(R.id.footer_translate);
        mEditTextTranslation = (EditText) findViewById(R.id.edittext_translation);
        mEditTextTranslation.setTextSize(settings.getPopupFontSize());
        mSurfaceView = (SurfaceView) findViewById(R.id.sv_surface);
        //mFab = (FloatingActionButton) findViewById(R.id.fab);
        mBtnFooterRotateLeft = (ImageButton) findViewById(R.id.footer_rotate_left);
        mBtnFooterRotateRight = (ImageButton) findViewById(R.id.footer_rotate_right);
        mBtnFooterScrollTop = (ImageButton) findViewById(R.id.footer_scroll_top);
        mBtnFooterScrollBottom = (ImageButton) findViewById(R.id.footer_scroll_bottom);
        mBtnFooterShare = (ImageButton) findViewById(R.id.footer_share);
        mBtnFooterAIAnnotate = (ImageButton) findViewById(R.id.send_aianki);
        mBtnFooterSearch = (ImageButton) findViewById(R.id.footer_search);
        mBtnFooterCopy = (ImageButton) findViewById(R.id.footer_copy);
        mMediaProgress = findViewById(R.id.audio_progress);

    }

    private void initVisible() {
        int visible;

        if(settings.get(Settings.POPUP_SWITCH_SCROLL_BOTTOM, false))
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnFooterScrollBottom.setVisibility(visible);

        if(settings.getPopupToolbarSearchEnable())
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnFooterSearch.setVisibility(visible);

        if(settings.getPopupToolbarNoteEnable())
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnEditNote.setVisibility(visible);

        if(settings.getPopupToolbarTagEnable())
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnEditTag.setVisibility(visible);

        if(settings.get(Settings.POPUP_SWITCH_COPY, false))
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnFooterCopy.setVisibility(visible);

        if(settings.getPopupToolbarRotateLeftEnable())
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnFooterRotateLeft.setVisibility(visible);

        if(settings.getPopupToolbarRotateRightEnable())
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnFooterRotateRight.setVisibility(visible);

        if(settings.getPopupToolbarShareEnable())
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnFooterShare.setVisibility(visible);

//        if(settings.getLeftHandModeQ() || !settings.get(Settings.POPUP_SWITCH_AUTO_SEARCH, true))
        btnSearch.setVisibility(View.VISIBLE);

        if(settings.getPopupToolbarAIAnnotateEnable())
            visible = View.VISIBLE;
        else
            visible = View.GONE;
        mBtnFooterAIAnnotate.setVisibility(visible);

        // 「AI 标注」按钮状态持久化；按钮被弹窗设置隐藏时不自动执行标注。
        mAiAnnotationEnabled = settings.getPopupAiAnnotationEnable()
                && settings.getPopupToolbarAIAnnotateEnable();
        updateAiAnnotationButtonState();

    }

    private void reorderToolbar() {
        LinearLayout toolbar = findViewById(R.id.toolbar_layout);
        List<String> order = Settings.getInstance(MyApplication.getContext()).getToolbarButtonOrder();
        if (order == null || order.isEmpty()) return;

        Map<String, View> viewMap = new HashMap<>();
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            View child = toolbar.getChildAt(i);
            if (child.getId() != View.NO_ID) {
                viewMap.put(getResources().getResourceEntryName(child.getId()), child);
            }
        }

        toolbar.removeAllViews();

        for (String id : order) {
            View v = viewMap.remove(id);
            if (v != null) {
                toolbar.addView(v);
            }
        }

        for (View v : viewMap.values()) {
            toolbar.addView(v);
        }
    }

    private void loadData() {
        dictionaryList = DictionaryRegister.getDictionaryObjectList();
        outputPlanList = planListSelected();//ExternalDatabase.getInstance().getAllPlan();

        //设置一些控件
        deckSpinner.setEnabled(settings.getPopupSpinnerDeckEnable());
//        已被Mdict.class已调用
//        List<OutputLocatorPOJO> newList = OutputLocatorPOJO.readOutputLocatorPOJOListFromSettings();

        //load tag
        boolean loadQ = settings.getSetAsDefaultTag();
        if (loadQ) {
            mTagEditedByUser = Utils.fromStringToTagSet(settings.getDefaulTag());
        }
        //check if outputPlanList is empty
        if (outputPlanList.size() == 0) {
            //ToastUtil.show();
            AlertDialog dialog = Utils.showMessage(this, getResources().getString(R.string.toast_no_available_plan));
            dialog.setButton(DialogInterface.BUTTON_POSITIVE, "message", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    PopupActivity.this.finish();
                }
            });
        }
    }

    private void populatePlanSpinner() {
        if (outputPlanList.size() == 0) {
            return;
        }

        if(!TextUtils.isEmpty(getIntent().getStringExtra(Constant.INTENT_ANKIHELPER_PLAN_NAME))) {
            mPlanNameFromIntent = getIntent().getStringExtra(Constant.INTENT_ANKIHELPER_PLAN_NAME);
        } else if(Intent.ACTION_VIEW.equals(getIntent().getAction()) && getIntent().getData().getQueryParameter("plan") != null) {
            mPlanNameFromIntent = getIntent().getData().getQueryParameter("plan");
        }

        //set plan to last selected plan
        String lastSelectedPlan = settings.getLastSelectedPlan();

        final String[] planNameArr = new String[outputPlanList.size()];
        for (int i = 0; i < outputPlanList.size(); i++) {
            planNameArr[i] = outputPlanList.get(i).getPlanName();

            if(planNameArr[i].equals(mPlanNameFromIntent)) {
                lastSelectedPlan = mPlanNameFromIntent;
            }
        }

        ArrayAdapter<String> planSpinnerAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, planNameArr);
        planSpinner.setAdapter(planSpinnerAdapter);
        planSpinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        if (lastSelectedPlan.isEmpty()) //first use, set default plan to first one if any
        {
            if (outputPlanList.size() > 0) {
                settings.setLastSelectedPlan(outputPlanList.get(0).getPlanName());
                currentOutputPlan = outputPlanList.get(0);
                currentDictionary = getDictionaryFromOutputPlan(currentOutputPlan);
                if (currentDictionary == null) {
                    String message = String.format(getResources().getString(R.string.str_no_dictionary_in_solution),
                            currentOutputPlan.getPlanName(),
                            currentOutputPlan.getDictionaryKey());
                    Utils.showMessage(PopupActivity.this, message);
                    return;
                } else {
                    setActAdapter(currentDictionary);
                }
            } else {
                return;
            }
        }

        ///////////////if user add intent parameter to control which plan to use
//        mPlanNameFromIntent = getIntent().getStringExtra(Constant.INTENT_ANKIHELPER_PLAN_NAME);
//        if (mPlanNameFromIntent != null && !mPlanNameFromIntent.isEmpty()) {
//            lastSelectedPlan = mPlanNameFromIntent;
//        }
//        mPlanNameFromIntent = intent.getData().getQueryParameter("plan");

//        if(!TextUtils.isEmpty(getIntent().getStringExtra(Constant.INTENT_ANKIHELPER_PLAN_NAME))) {
//            tempPlan = lastSelectedPlan;
//            mPlanNameFromIntent = getIntent().getStringExtra(Constant.INTENT_ANKIHELPER_PLAN_NAME);
//            lastSelectedPlan = mPlanNameFromIntent;
//        } else if(Intent.ACTION_VIEW.equals(getIntent().getAction()) && getIntent().getData().getQueryParameter("plan") != null) {
//            tempPlan = lastSelectedPlan;
//            mPlanNameFromIntent = getIntent().getData().getQueryParameter("plan");
//            lastSelectedPlan = mPlanNameFromIntent;
//        } else if(!TextUtils.isEmpty(tempPlan)) {
//            tempPlan = "";
//        }

//        tempPlan = lastSelectedPlan;



        ///////////////
        int i = 0;
        boolean find = false;
        for (OutputPlanPOJO plan : outputPlanList) {
            if (plan.getPlanName().equals(lastSelectedPlan)) {
                isDuringPlanSpinnerInit = true;
                planSpinner.setSelection(i);
                currentOutputPlan = outputPlanList.get(i);
                currentDictionary = getDictionaryFromOutputPlan(currentOutputPlan);
                if (currentDictionary == null) {
                    String message = String.format(getResources().getString(R.string.str_no_dictionary_in_solution),
                            currentOutputPlan.getPlanName(),
                            currentOutputPlan.getDictionaryKey());
                    Utils.showMessage(PopupActivity.this, message);
                    break;
                } else {
                    setActAdapter(currentDictionary);
                }
                find = true;
                break;
            }
            //if not equal, compare next
            i++;
        }
        if (!find) //if the saved last plan no longer in the plan list, reset to first one
        {
            if (outputPlanList.size() > 0 && TextUtils.isEmpty(tempPlan)) {
                settings.setLastSelectedPlan(outputPlanList.get(0).getPlanName());
                currentOutputPlan = outputPlanList.get(0);
                currentDictionary = getDictionaryFromOutputPlan(currentOutputPlan);
                if (currentDictionary == null) {
                    String message = String.format(getResources().getString(R.string.str_no_dictionary_in_solution),
                            currentOutputPlan.getPlanName(),
                            currentOutputPlan.getDictionaryKey());
                    Utils.showMessage(PopupActivity.this, message);
                    return;
                } else {
                    setActAdapter(currentDictionary);
                }
            }
        } else {
            //if find, then current plan and dictionary must have been set above.
        }

//        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
//            scrollView.setOnScrollChangeListener(
//                    new View.OnScrollChangeListener() {
//                        @Override
//                        public void onScrollChange(View view, int i, int i1, int i2, int i3) {
//                            if(i1 > i3){
//                                mFab.hide();
//                            }else{
//                                mFab.show();
//                                //mFab.setAlpha(Constant.FLOAT_ACTION_BUTTON_ALPHA);
//                            }
//                        }
//                    }
//            );
//        }
    }

    private void populateLanguageSpinner() {
        toLoadTTS = false;
        if (mTtsStatus == TextToSpeech.SUCCESS) {
            for (String exportedFieldKeys : currentOutputPlan.getFieldsMap().values()) {
                ComplexElement ce = new ComplexElement(exportedFieldKeys);
                if (mUpdateNoteId > 0 && mUpdateAction.equals(MODE_APPEND)) {
                    exportedFieldKeys = ce.getElementAppending();
                } else {
                    exportedFieldKeys = ce.getElementNormal();
                }

                String[] exportedFieldKeyArr = exportedFieldKeys.split(MultiSpinner.DELIMITER);
                for (String exportedFieldKey : exportedFieldKeyArr) {
                    if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_LINK) ||
                            exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_VIDEOTAG) ||
                            exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_SOUNDTAG) ||
                            exportedFieldKey.equals(Constant.DICT_FIELD_KEY_TTS_SOUNDTAG) ||
                            exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_LINK) ||
                            exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_SOUNDTAG) ||
                            exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_TTS_SOUNDTAG)
//                    || exportedFieldKey.equals(Constant.DICT_FIELD_COMPLEX_OFFLINE)
                    ) {
                        toLoadTTS = true;
                        break;
                    }
                }
                if (toLoadTTS == true) {
                    break;
                }
            }
        }

        if(currentDictionary instanceof MultiMdx) {
            btnSetMMdxDict.setVisibility(View.VISIBLE);
            // memberDictIds 已通过 MultiMdxConfig.initFromConfig() 加载，无需额外初始化
            MultiMdx multiMdx = (MultiMdx) currentDictionary;
            clearMultiMdxMemberCache();
            // 将 config 中的 memberDictIds 同步到运行时 mMemberDictIds
            MultiMdxConfig config = multiMdx.getMConfig();
            if (config != null && !config.getMemberDictIds().isEmpty()) {
                multiMdx.setMemberDictIds(new ArrayList<>(config.getMemberDictIds()));
            }
            multiMdx.setSpinnerLang(0);
        } else {
            btnSetMMdxDict.setVisibility(View.GONE);
        }
        if(currentDictionary instanceof AIDict) {
            btnSetAIDict.setVisibility(View.VISIBLE);
        } else {
            btnSetAIDict.setVisibility(View.GONE);
        }
        String[] languages = PronounceManager.getAvailablePronounceLanguage(currentDictionary, toLoadTTS);
        ArrayAdapter<String> languagesSpinnerAdapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_spinner_item, languages);
        languagesSpinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        pronounceLanguageSpinner.setAdapter(languagesSpinnerAdapter);

        int type = getTypeCurrentDictionary();
        int index = settings.getRestorePronounceSpinnerIndex(Settings.ACTION_CLICK, type, currentDictionary.isExistAudioUrl(), toLoadTTS);
        if(index == -1 || index >= languages.length) {
            index = toLoadTTS && currentDictionary.isExistAudioUrl() ? languages.length - 1 : PronounceManager.getSoundInforIndexByList(type);
        }
        pronounceLanguageSpinner.setSelection(index);
        pickedSentencePronouceLanguageIndex = settings.getRestorePronounceSpinnerIndex(Settings.ACTION_LONGCLICK, type, currentDictionary.isExistAudioUrl(), toLoadTTS);
        if(pickedSentencePronouceLanguageIndex == -1 || pickedSentencePronouceLanguageIndex >= languages.length) {
            pickedSentencePronouceLanguageIndex = PronounceManager.getSoundInforIndexByList(type) != -1 ? PronounceManager.getSoundInforIndexByList(type) : 0;
            settings.setRestorePronounceSpinnerIndex(Settings.ACTION_LONGCLICK, pickedSentencePronouceLanguageIndex, type, currentDictionary.isExistAudioUrl(), toLoadTTS);
        }
        // 根据句子文本语种覆盖句子发音索引（与搜索词语种可能不同）
        autoDetectSentencePronounceIndex();
    }

    // ==================== AI Dict Settings Dialog ====================

    private void showAIDictSettingsDialog() {
        final AIServiceManager aiManager = AIServiceManager.getInstance();
        final List<AIServerConfig> allConfigs = aiManager.getAllConfigs();

        if (allConfigs == null || allConfigs.isEmpty()) {
            ToastUtil.show(R.string.toast_ai_config_incomplete);
            return;
        }

        View view = LayoutInflater.from(this).inflate(R.layout.dialog_ai_settings, null);
        Spinner spinnerServer = view.findViewById(R.id.spinner_ai_server);
        Spinner spinnerModel = view.findViewById(R.id.spinner_ai_model);

        // 准备服务器列表
        final String[] serverNames = new String[allConfigs.size()];
        for (int i = 0; i < allConfigs.size(); i++) {
            serverNames[i] = allConfigs.get(i).getDisplayName();
        }
        ArrayAdapter<String> serverAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, serverNames);
        serverAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerServer.setAdapter(serverAdapter);

        // 定位当前服务器
        AIServerConfig currentConfig = aiManager.getCurrentConfig();
        int currentServerIndex = 0;
        String currentId = currentConfig != null ? currentConfig.getId() : "";
        for (int i = 0; i < allConfigs.size(); i++) {
            if (allConfigs.get(i).getId().equals(currentId)) {
                currentServerIndex = i;
                break;
            }
        }

        // 填充模型下拉
        final Runnable updateModelSpinner = new Runnable() {
            @Override
            public void run() {
                int pos = spinnerServer.getSelectedItemPosition();
                if (pos < 0 || pos >= allConfigs.size()) return;
                AIServerConfig config = allConfigs.get(pos);
                List<String> models = config.getModels();
                if (models == null) models = new ArrayList<>();

                String currentModel = config.getModel();

                ArrayAdapter<String> modelAdapter = new ArrayAdapter<>(PopupActivity.this,
                        android.R.layout.simple_spinner_item, models);
                modelAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinnerModel.setAdapter(modelAdapter);

                if (currentModel != null && !currentModel.isEmpty()) {
                    for (int i = 0; i < models.size(); i++) {
                        if (models.get(i).equals(currentModel)) {
                            spinnerModel.setSelection(i);
                            break;
                        }
                    }
                }
            }
        };

        // 标记初始化中，避免初始 setSelection 触发保存
        final boolean[] isInitializing = {true};

        // 服务器切换时立即保存，并更新模型下拉
        spinnerServer.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view1, int position, long id) {
                if (!isInitializing[0]) {
                    aiManager.saveCurrentConfig(allConfigs.get(position));
                }
                updateModelSpinner.run();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // 模型切换时立即保存
        spinnerModel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view1, int position, long id) {
                if (!isInitializing[0]) {
                    int serverPos = spinnerServer.getSelectedItemPosition();
                    if (serverPos >= 0 && serverPos < allConfigs.size()) {
                        AIServerConfig config = allConfigs.get(serverPos);
                        String model = spinnerModel.getSelectedItem() != null
                                ? spinnerModel.getSelectedItem().toString() : null;
                        if (model != null && !model.isEmpty()) {
                            config.setModel(model);
                        }
                        aiManager.saveCurrentConfig(config);
                    }
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // ===== 提示词下拉 =====
        Spinner spinnerPrompt = view.findViewById(R.id.spinner_ai_prompt);
        final List<PromptConfig> lookupPrompts = settings.getAiLookupPrompts();
        final String[] promptNames = new String[lookupPrompts.size()];
        for (int i = 0; i < lookupPrompts.size(); i++) {
            promptNames[i] = lookupPrompts.get(i).getDisplayName();
        }
        ArrayAdapter<String> promptAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, promptNames);
        promptAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPrompt.setAdapter(promptAdapter);

        // 定位当前提示词
        String currentPromptId = settings.getAiCurrentLookupPromptId();
        int currentPromptIndex = 0;
        for (int i = 0; i < lookupPrompts.size(); i++) {
            if (lookupPrompts.get(i).getId().equals(currentPromptId)) {
                currentPromptIndex = i;
                break;
            }
        }

        // 提示词切换时保存
        spinnerPrompt.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view1, int position, long id) {
                if (!isInitializing[0]) {
                    PromptConfig selected = lookupPrompts.get(position);
                    settings.setAiCurrentLookupPromptId(selected.getId());
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // ===== 增强提示词下拉 =====
        Spinner spinnerEnhancePrompt = view.findViewById(R.id.spinner_ai_enhance_prompt);
        final List<PromptConfig> enhancePrompts = settings.getAiEnhancePrompts();
        final String[] enhancePromptNames = new String[enhancePrompts.size()];
        for (int i = 0; i < enhancePrompts.size(); i++) {
            enhancePromptNames[i] = enhancePrompts.get(i).getDisplayName();
        }
        ArrayAdapter<String> enhancePromptAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, enhancePromptNames);
        enhancePromptAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerEnhancePrompt.setAdapter(enhancePromptAdapter);

        // 定位当前增强提示词
        String currentEnhancePromptId = settings.getAiCurrentEnhancePromptId();
        int currentEnhancePromptIndex = 0;
        for (int i = 0; i < enhancePrompts.size(); i++) {
            if (enhancePrompts.get(i).getId().equals(currentEnhancePromptId)) {
                currentEnhancePromptIndex = i;
                break;
            }
        }

        // 增强提示词切换时保存
        spinnerEnhancePrompt.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view1, int position, long id) {
                if (!isInitializing[0]) {
                    PromptConfig selected = enhancePrompts.get(position);
                    settings.setAiCurrentEnhancePromptId(selected.getId());
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // 设置初始位置（会触发 onItemSelected）
        spinnerServer.setSelection(currentServerIndex);
        spinnerPrompt.setSelection(currentPromptIndex);
        spinnerEnhancePrompt.setSelection(currentEnhancePromptIndex);
        isInitializing[0] = false;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setView(view);
        builder.setTitle(R.string.tv_ai_server_config);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void showMultiMdxDictSelector() {
        final MdictManager mm = new MdictManager(MyApplication.getContext(), "");
        final List<MdictInformation> allMdicts = mm.getDictInfoList();
        final MultiMdx multiMdx = (MultiMdx) currentDictionary;
        final List<Integer> savedMemberIds = multiMdx.getMemberDictIds();

        // 从 MultiMdxConfig 构建初始勾选状态
        final HashMap<String, Boolean> checkerMap = new HashMap<>();
        for (MdictInformation info : allMdicts) {
            checkerMap.put(String.valueOf(info.getId()),
                    savedMemberIds.contains(info.getId()));
        }

        int filterLang = multiMdx.getLanguageType();

        String[] langNames = DictLanguageType.getLanguageNameList();
        final String[] filterNames = new String[langNames.length + 1];
        final int[] filterValues = new int[langNames.length + 1];
        filterNames[0] = "全部语言";
        filterValues[0] = 0;
        for (int i = 0; i < langNames.length; i++) {
            filterNames[i + 1] = langNames[i];
            filterValues[i + 1] = 1 << i;
        }

        int initialFilterPos = 0;
        for (int i = 0; i < filterValues.length; i++) {
            if (filterValues[i] == filterLang) {
                initialFilterPos = i;
                break;
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(PopupActivity.this);
        builder.setTitle("选择MDX词典");

        LinearLayout layout = new LinearLayout(PopupActivity.this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);

        final Spinner langSpinner = new Spinner(PopupActivity.this);
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(PopupActivity.this,
                android.R.layout.simple_spinner_item, filterNames);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        langSpinner.setAdapter(spinnerAdapter);
        langSpinner.setSelection(initialFilterPos);

        TextView langLabel = new TextView(PopupActivity.this);
        langLabel.setText("语言筛选:");
        langLabel.setTextSize(16);
        langLabel.setPadding(0, 0, 0, 10);

        layout.addView(langLabel);
        layout.addView(langSpinner);

        final ScrollView scrollView = new ScrollView(PopupActivity.this);
        final LinearLayout checkboxLayout = new LinearLayout(PopupActivity.this);
        checkboxLayout.setOrientation(LinearLayout.VERTICAL);

        final AdapterView.OnItemSelectedListener spinnerListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                checkboxLayout.removeAllViews();
                int selectedLangValue = filterValues[position];
                for (MdictInformation info : allMdicts) {
                    if (selectedLangValue != 0 && (info.getDictLang() & selectedLangValue) == 0) {
                        continue;
                    }
                    final int dictId = info.getId();
                    CheckBox cb = new CheckBox(PopupActivity.this);
                    String dictName = info.getDictName().substring(
                            info.getDictName().lastIndexOf(File.separatorChar) + 1);
                    String langFlag = "";
                    int langIdx = info.getDictLangNameIndex();
                    if (langIdx >= 0 && langIdx < langNames.length) {
                        langFlag = "[" + langNames[langIdx] + "] ";
                    }
                    cb.setText(langFlag + dictName);
                    String dictIdStr = String.valueOf(dictId);
                    cb.setChecked(checkerMap.containsKey(dictIdStr) && checkerMap.get(dictIdStr));
                    cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                        @Override
                        public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                            checkerMap.put(String.valueOf(dictId), isChecked);
                        }
                    });
                    checkboxLayout.addView(cb);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        };

        spinnerListener.onItemSelected(null, null, langSpinner.getSelectedItemPosition(), 0);
        langSpinner.setOnItemSelectedListener(spinnerListener);

        scrollView.addView(checkboxLayout);
        layout.addView(scrollView);

        builder.setView(layout);
        builder.setPositiveButton("确定", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                List<Integer> checkedIds = new ArrayList<>();
                for (MdictInformation info : allMdicts) {
                    if (checkerMap.containsKey(String.valueOf(info.getId()))
                            && checkerMap.get(String.valueOf(info.getId()))) {
                        checkedIds.add(info.getId());
                    }
                }
                clearMultiMdxMemberCache();
                multiMdx.setMemberDictIds(checkedIds);
                multiMdx.setSpinnerLang(filterValues[langSpinner.getSelectedItemPosition()]);

                // 保存到 MultiMdxConfig
                MultiMdxConfig config = multiMdx.getMConfig();
                if (config != null) {
                    config.setMemberDictIds(new ArrayList<>(checkedIds));
                    config.save();
                }
                populateLanguageSpinner();
            }
        });
        builder.setNegativeButton("取消", null);
        ColorThemeUtils.applyThemeToDialog(builder.show());
    }

    private void clearMultiMdxMemberCache() {
        mMultiMdxMemberCache = null;
    }

    private com.cy.mdict.Mdict getCachedMdictInstance(int dictId) {
        if (!(currentDictionary instanceof MultiMdx)) return null;

        // 优先使用 MultiMdx 查询时缓存的实例（与 Mdict 同一实例模式）
        com.cy.mdict.Mdict fromMultiMdx = ((MultiMdx) currentDictionary).getMemberMdictInstance(dictId);
        if (fromMultiMdx != null) return fromMultiMdx;

        if (mMultiMdxMemberCache == null) {
            mMultiMdxMemberCache = new HashMap<>();
        }
        com.cy.mdict.Mdict instance = mMultiMdxMemberCache.get(dictId);
        if (instance != null) return instance;

        MdictInformation info = ExternalDatabase.getInstance().getMdictInfoById(dictId);
        if (info == null) return null;
        String dictPath = info.getDictName();
        File file = new File(dictPath);
        if (!file.exists()) return null;
        try {
            instance = new com.cy.mdict.Mdict(dictPath, info.getDictCss(), info.getDictJs());
            mMultiMdxMemberCache.put(dictId, instance);
            return instance;
        } catch (IOException e) {
            return null;
        }
    }

    private InputStream lookupMultiMdxResourceByKey(String resourceKey) {
        if (!(currentDictionary instanceof MultiMdx)) return null;
        MultiMdx multiMdx = (MultiMdx) currentDictionary;
        String[] keyVariants = {
            resourceKey,
            "\\" + resourceKey,
            "/" + resourceKey,
            resourceKey.replace("/", "\\"),
            "\\" + resourceKey.replace("/", "\\")
        };
        for (int id : multiMdx.getMemberDictIds()) {
            com.cy.mdict.Mdict mdictInstance = getCachedMdictInstance(id);
            if (mdictInstance == null) continue;
            for (String key : keyVariants) {
                InputStream is = getCachedMddResource(mdictInstance, key);
                if (is != null) return is;
            }
        }
        return null;
    }

    //
    private void initAnkiApi() {
        if (mAnkiDroid == null) {
            mAnkiDroid = new AnkiDroidHelper(this);
        }
        if (!AnkiDroidHelper.isApiAvailable(MyApplication.getContext())) {
            ToastUtil.show(R.string.api_not_available_message);
        }

        if (mAnkiDroid.shouldRequestPermission()) {
            mAnkiDroid.requestPermission(this, 0);
        }
    }
    //
    private void loadDecksAndModels() {
//        if (deckListSelected().isEmpty()) {
//            DialogUtil.showSelectingDecksDialog(PopupActivity.this, mAnkiDroid);
//        }
        deckList = deckListSelected();
        if(deckList.isEmpty())
            ToastUtil.show(R.string.toast_failed_to_get_deck_list);
    }

    private LinkedHashMap deckListSelected() {
        HashMap<Long, Boolean> dataCheckerMap = settings.getDeckSelectedLinkedHashMap();
        LinkedHashMap<Long, String> deckList = Utils.hashMap2LinkedHashMap(mAnkiDroid.getApi().getDeckList());
        LinkedHashMap<Long, String> deckSelectedList = new LinkedHashMap<>();

        if(deckList == null)
            return new LinkedHashMap<>();

        List<Long> idList = deckList.keySet().stream().collect(Collectors.toList());
        for (Long id : idList) {
            if (dataCheckerMap.containsKey(id)) {
                if (dataCheckerMap.get(id))
                    deckSelectedList.put(id, deckList.get(id));
            } else
                dataCheckerMap.remove(id);
        }

        if(deckSelectedList.isEmpty()) {
            Long id = deckList.keySet().toArray(new Long[0])[0];
            dataCheckerMap.put(id, true);
            deckSelectedList.put(id, deckList.get(id));
        }

        settings.setDeckSelectedLinkedHashMap(dataCheckerMap);
        return deckSelectedList;
    }

    //
    private void populateDecks() {
        try {
            ArrayAdapter<String> deckSpinnerAdapter = new ArrayAdapter<>(
                    this, R.layout.support_simple_spinner_dropdown_item, Utils.getMapValueArray(deckList));
            deckSpinner.setAdapter(deckSpinnerAdapter);
            if (currentOutputPlan != null) {
                long savedDeckId;
                if (deckSpinner.isEnabled() && settings.getPopupIgnoreDeckScheme() && settings.getLastDeckId() != -1)
                    savedDeckId = settings.getLastDeckId();
                else
                    savedDeckId = currentOutputPlan.getOutputDeckId();
                //int i = 0;
                long[] deckIdList = Utils.getMapKeyArray(deckList);
                //int deckPos = Arrays.asList(deckIdList).indexOf(savedDeckId);
                int deckPos = Utils.getArrayIndex(deckIdList, savedDeckId);
                if (deckPos == -1) {
                    deckPos = 0;
                }

                currentDeckId = deckIdList[deckPos];
                deckSpinner.setSelection(deckPos);
            } else {
                currentDeckId = Utils.getMapKeyArray(deckList)[0];
            }

            deckSpinner.setOnItemSelectedListener(
                    new AdapterView.OnItemSelectedListener() {
                        @Override
                        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                            currentDeckId = Utils.getMapKeyArray(deckList)[position];
                            settings.setLastDeckId(currentDeckId);
                            currentOutputPlan.setOutputDeckId(currentDeckId);
                        }

                        @Override
                        public void onNothingSelected(AdapterView<?> parent) {

                        }
                    }
            );

            deckSpinner.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    Dialog dialog = DialogUtil.showSelectingDecksDialog(PopupActivity.this, mAnkiDroid);
                    if (dialog != null) {
                        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                            @Override
                            public void onDismiss(DialogInterface dialog) {
                                loadDecksAndModels();
                                populateDecks();
                            }
                        });
                    }
                    return true;
                }
            });
        } catch (Exception e) {
            Trace.e("deckSpinner initialization", e.getMessage());
            ToastUtil.show("Failed to get deck list");
        }
    }

    private void loadPlans() {
        outputPlanList = planListSelected();
        if(outputPlanList.isEmpty())
            ToastUtil.show(R.string.toast_failed_to_get_plan_list);
    }

    private List<OutputPlanPOJO> planListSelected() {
        HashMap<String, Boolean> dataCheckerMap = settings.getPlanSelectedLinkedHashMap();
        List<OutputPlanPOJO> planList = ExternalDatabase.getInstance().getAllPlan();
        List<OutputPlanPOJO> planSelectedList = new ArrayList<>();

        if(planList.isEmpty())
            return planList;

        for (OutputPlanPOJO plan : planList) {
            if (dataCheckerMap.containsKey(plan.getPlanName())) {
                if (dataCheckerMap.get(plan.getPlanName()))
                    planSelectedList.add(plan);
            } else
                dataCheckerMap.remove(plan.getPlanName());
        }

        if(planSelectedList.isEmpty()) {
            OutputPlanPOJO plan = planList.get(0);
            dataCheckerMap.put(plan.getPlanName(), true);
            planSelectedList.add(plan);
        }

        settings.setPlanSelectedLinkedHashMap(dataCheckerMap);
        return planSelectedList;
    }

    private void initBigBangLayout() {
        bigBangLayout.setShowSymbol(true);
        bigBangLayout.setShowSpace(true);
        bigBangLayout.setShowSection(true);
        bigBangLayout.setItemSpace(4);
        bigBangLayout.setLineSpace(10);
        bigBangLayout.setSymbolTextPadding(10);
        bigBangLayout.setSpaceSymbolTextPadding(0);
        bigBangLayout.setTextPadding(5);
        bigBangLayout.setTextPaddingPort(5);
        bigBangLayoutWrapper.setStickHeader(true);
        bigBangLayoutWrapper.setActionListener(this);

    }

    private void setEventListener() {

        //auto finish
//        Button btnCancelBlank = (Button) findViewById(R.id.btn_cancel_blank);
//        Button btnCancelBlankAboveCard = (Button) findViewById(R.id.btn_cancel_blank_above_card);
//        btnCancelBlank.setOnClickListener(
//                new View.OnClickListener() {
//                    @Override
//                    public void onClick(View v) {
////                        if(AssistFloatWindow.Companion.getInstance().isShowing())
////                            AssistFloatWindow.Companion.getInstance().dismiss();
//                        finish();
//                    }
//                }
//        );
//        btnCancelBlankAboveCard.setOnClickListener(
//                new View.OnClickListener() {
//                    @Override
//                    public void onClick(View v) {
////                        if(AssistFloatWindow.Companion.getInstance().isShowing())
////                            AssistFloatWindow.Companion.getInstance().dismiss();
//                        finish();
//                    }
//                }
//        );

        // 上方空白区域点击事件，退出程序
        (findViewById(R.id.view_bg_empty)).setOnClickListener(view -> {
            finish();
        });
//        scrollView.setOnTouchListener(new View.OnTouchListener() {
//            @Override
//            public boolean onTouch(View v, MotionEvent event) {
//                switch (event.getAction()) {
//                    case (MotionEvent.ACTION_DOWN):
//                        scrollView.requestDisallowInterceptTouchEvent(true);
//                }
//                return false;
//            }
//        });

        planSpinner.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                        //销毁surfaceView
                        mSurfaceView.setVisibility(View.GONE);
                        LinearLayout preLy = (LinearLayout) mSurfaceView.getParent();
                        if (preLy != null)
                            preLy.removeView(mSurfaceView);

                        currentOutputPlan = outputPlanList.get(position);
                        currentDictionary = getDictionaryFromOutputPlan(currentOutputPlan);
                        if (currentDictionary == null) {
                            String message = String.format(getResources().getString(R.string.str_no_dictionary_in_solution),
                                    currentOutputPlan.getPlanName(),
                                    currentOutputPlan.getDictionaryKey());
                            Utils.showMessage(PopupActivity.this, message);
                            return;
                        } else {
                            setActAdapter(currentDictionary);
                        }
                        //memorise last selected plan
                        if (TextUtils.isEmpty(tempPlan))
                            settings.setLastSelectedPlan(currentOutputPlan.getPlanName());
                        populateLanguageSpinner();
                        loadDecksAndModels();
                        populateDecks();

                        String actContent = acTextView.getText().toString();
                        if (isDuringPlanSpinnerInit) {
                            isDuringPlanSpinnerInit = false;
                        } else {
                            if (!actContent.trim().isEmpty()) {
                                if(bigBangLayoutWrapper.getVisibility() == View.VISIBLE)
                                    asyncSearch(actContent);
                            }
                        }
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {

                    }
                }
        );

        planSpinner.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                Dialog dialog = DialogUtil.showSelectingPlansDialog(PopupActivity.this, ExternalDatabase.getInstance().getAllPlan());
                if (dialog != null) {
                    dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                        @Override
                        public void onDismiss(DialogInterface dialog) {
                           loadPlans();
                            populatePlanSpinner();
                        }
                    });
                }
                return true;
            }
        });

        pronounceLanguageSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> adapterView, View view, int position, long l) {
                int type = getTypeCurrentDictionary();
                settings.setLastPronounceLanguage(position);
//                settings.setRestorePronounceSpinnerIndex(position, type, currentDictionary.isExistAudioUrl(), toLoadTTS);
                settings.setRestorePronounceSpinnerIndex(Settings.ACTION_CLICK, position, type, currentDictionary.isExistAudioUrl(), toLoadTTS);
                //例句跟随一起变化
//                pickedSentencePronouceLanguageIndex = position;

            }

            @Override
            public void onNothingSelected(AdapterView<?> adapterView) {

            }
        });

        pronounceLanguageSpinner.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                // 打开对话框前根据句子语种自动定位句子发音
                autoDetectSentencePronounceIndex();
                int checkedIndex = pickedSentencePronouceLanguageIndex;
                String[] languages = PronounceManager.getAvailablePronounceLanguage(currentDictionary, toLoadTTS);
                boolean[] isCheckedArr = new boolean[languages.length];

                for(int i = 0; i < isCheckedArr.length; i++) {
                    if(i == checkedIndex)
                        isCheckedArr[i] = true;
                    else
                        isCheckedArr[i] = false;
                }

                // 创建自定义布局
                LinearLayout customLayout = new LinearLayout(PopupActivity.this);
                customLayout.setOrientation(LinearLayout.VERTICAL);
                customLayout.setPadding(40, 20, 40, 60);

                // 添加语言选择列表
                ListView listView = new ListView(PopupActivity.this);
                final ArrayAdapter<String> adapter = new ArrayAdapter<>(
                        PopupActivity.this,
                        android.R.layout.simple_list_item_single_choice,
                        languages
                );
                listView.setAdapter(adapter);
                listView.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
                // 确保列表项整行可点击，子控件不抢占焦点，避免点击只勾选不触发 item 点击
                listView.setItemsCanFocus(false);
                listView.setItemChecked(checkedIndex, true);
                // 限制列表高度，确保速度控件始终可见
                int itemHeight = (int) (getResources().getDisplayMetrics().density * 48);
                int maxListHeight = itemHeight * 5;
                int totalHeight = itemHeight * languages.length;
                listView.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        Math.min(totalHeight, maxListHeight)));

                // 添加调速文本标签
                TextView speedLabel = new TextView(PopupActivity.this);
                speedLabel.setPadding(0, 20, 0, 10);
                speedLabel.setTextSize(16);

                // 创建 SeekBar (范围对应 0.3f 到 2.0f)
                SeekBar speedSeekBar = new SeekBar(PopupActivity.this);
                speedSeekBar.setMax(170);
                float currentSpeed = settings.get(Settings.PRONOUNCE_SPEED, 1.0f); // 需要你自己实现这个方法
                speedLabel.setText(String.format("播放速度: %.1fx", currentSpeed));
                int currentProgress = Math.round((currentSpeed - 0.3f) * 100);
                speedSeekBar.setProgress(currentProgress);

                // SeekBar 监听器
                speedSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                        float speed = 0.3f + (progress / 100.0f);
                        // 保存速度值
                        settings.put(Settings.PRONOUNCE_SPEED, speed); // 需要你自己实现这个方法
                        speedLabel.setText(String.format("播放速度: %.1fx", speed));
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {
                    }
                });

                customLayout.addView(listView);
                customLayout.addView(speedLabel);
                customLayout.addView(speedSeekBar);

                androidx.appcompat.app.AlertDialog.Builder multiChoiceDialog =
                        new androidx.appcompat.app.AlertDialog.Builder(PopupActivity.this);
                multiChoiceDialog
                        .setTitle(R.string.tv_choose_language_pronounce_picked_sentence)
                        .setView(customLayout);

                // 设置列表项点击事件：只切换勾选并保存索引，不自动关闭对话框，方便用户对比多个语音
                listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                    @Override
                    public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                        int type = getTypeCurrentDictionary();
                        settings.setRestorePronounceSpinnerIndex(
                                Settings.ACTION_LONGCLICK, position, type,
                                currentDictionary.isExistAudioUrl(), toLoadTTS
                        );
                        pickedSentencePronouceLanguageIndex = position;
                    }
                });

                ColorThemeUtils.applyThemeToDialog(multiChoiceDialog.show());
                return false;
            }
        });

        btnSearch.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
//                        scrollView.scrollTo(bigBangLayout.getScrollX(), bigBangLayout.getScrollY()+bigBangLayout.getHeight());
                        final String word = acTextView.getText().toString();
                        if (!word.isEmpty()) {
                            if(mTextToProcess.isEmpty() || isRefreshedBigBang) {
                                bigBangLayoutWrapper.setVisibility(View.VISIBLE);
                                mTextToProcess = word;
                                populateWordSelectBox();
                                HistoryUtil.savePopupOpen(mTextToProcess);

                                bigBangLayout.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        setTargetWord(false);
                                    }
                                });
                            }
                            asyncSearch(word);
                            Utils.hideSoftKeyboard(PopupActivity.this);
//                            scrollView.fullScroll(View.FOCUS_UP);
                        }
                    }
                }
        );

        btnSearch.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                String selectedText = FieldUtil.getSelectedText(bigBangLayout.getLines());
                if (!selectedText.isEmpty()) {
                    mTextToProcess = selectedText;
                    populateWordSelectBox();
                } else {
                    setupEditSentenceDialog();
                }
                return true;
            }
        });

        btnSetMMdxDict.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if(currentDictionary instanceof MultiMdx) {
                    showMultiMdxDictSelector();
                }
            }
        });

        btnSetAIDict.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if(currentDictionary instanceof AIDict) {
                    showAIDictSettingsDialog();
                }
            }
        });

        btnPronounce.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {

                String word = acTextView.getText().toString();
                int lastPronounceLanguageIndex = Settings.getInstance(MyApplication.getContext()).getLastPronounceLanguage();
                PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);

                StopPlayingAll();

                mMediaProgress.setVisibility(View.VISIBLE);
                if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_TTS)
                    playTts(word, lastPronounceLanguageIndex);
                else {
                    String finalAudioUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, word, currentDictionary.getAudioUrl());
                    String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
                    PlayAudioManager.playPronounceSound(PopupActivity.this, cacheAudioUrl);
                    Trace.i("finalAudioUrl", finalAudioUrl);
                }

                mMediaProgress.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        mMediaProgress.setVisibility(View.GONE);
                    }
                }, 500);
            }
        });

        btnPronounce.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {

                // 朗读前根据句子语种自动切换发音
                autoDetectSentencePronounceIndex();
                String text = StringUtil.stripHtml(mTextToProcess);
                int lastPronounceLanguageIndex = pickedSentencePronouceLanguageIndex;
                PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);

                StopPlayingAll();

                mMediaProgress.setVisibility(View.VISIBLE);
                if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_TTS)
                    playTts(text, lastPronounceLanguageIndex);
                else {
                    String finalAudioUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, text, currentDictionary.getAudioUrl(), pickedSentencePronouceLanguageIndex);
                    String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
                    PlayAudioManager.playPronounceSound(PopupActivity.this, cacheAudioUrl);

                }

                mMediaProgress.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        mMediaProgress.setVisibility(View.GONE);
                    }
                }, 500);
                return true;
            }
        });

        mBtnEditNote.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setupEditNoteDialog();
                    }
                }
        );

        mBtnEditNote.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        DialogUtil.noteModeSettingDialog(PopupActivity.this);
                        return true;
                    }
                }
        );

        mBtnEditTag.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setupEditTagDialog();
                    }
                }
        );

        acTextView.setOnItemClickListener(
                new AdapterView.OnItemClickListener() {
                    @Override
                    public void onItemClick(AdapterView<?> adapterView, View view, int i, long l) {
//                        Trace.d("autocomplete", i + "");
                        acTextView.post(
                                new Runnable() {
                                    @Override
                                    public void run() {
                                        btnSearch.callOnClick();
                                        acTextView.clearFocus();
                                    }
                                }
                        );
                    }
                }
        );

        acTextView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {

            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
//                changePronounceToSpinner(acTextView.getText().toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        acTextView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
//                if (btnSearch.getVisibility() != View.VISIBLE)
//                    btnSearch.setVisibility(View.VISIBLE);
                return false;
            }
        });

        mBtnTranslation.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        mEditTextTranslation.setVisibility(View.VISIBLE);
                        int index = settings.getTranslatorCheckedIndex();
                        if (mEditTextTranslation.getText().toString().isEmpty() ||
                                preTranslationEngineIndex != index) {
                            preTranslationEngineIndex = index;
                            asyncTranslate(mTextToProcess);
                        }
                    }
                }
        );

        mBtnTranslation.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        DialogUtil.selectTranslatorSettingDialog(PopupActivity.this);
                        return true;
                    }
                }
        );
        mBtnFooterRotateRight.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        int mPlanSize = outputPlanList.size();
                        int currentPos = planSpinner.getSelectedItemPosition();
                        if (mPlanSize > 1) {
                            if (currentPos < mPlanSize - 1) {
                                planSpinner.setSelection(currentPos + 1);
                            } else if (currentPos == mPlanSize - 1) {
                                planSpinner.setSelection(0);
                            }
                            //vibarate(Constant.VIBRATE_DURATION);
                            //scrollView.fullScroll(View.FOCUS_UP);
                        } else {
                            ToastUtil.show( R.string.str_only_one_plan_cant_switch);
                        }
                    }
                }
        );

        mBtnFooterRotateLeft.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        int mPlanSize = outputPlanList.size();
                        int currentPos = planSpinner.getSelectedItemPosition();
                        if (mPlanSize > 1) {
                            if (currentPos > 0) {
                                planSpinner.setSelection(currentPos - 1);
                            } else if (currentPos == 0) {
                                planSpinner.setSelection(mPlanSize - 1);
                            }
                            //    vibarate(Constant.VIBRATE_DURATION);
                            //scrollView.fullScroll(View.FOCUS_UP);
                        } else {
                            ToastUtil.show( R.string.str_only_one_plan_cant_switch);
                        }
                    }
                }
        );

        mBtnFooterSearch.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final String word = acTextView.getText().toString();
                        if (!word.isEmpty()) {
                            asyncSearch(word);
                            Utils.hideSoftKeyboard(PopupActivity.this);
//                            scrollView.fullScroll(View.FOCUS_DOWN);
                        }
                    }
                }
        );

        mBtnFooterSearch.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        if(acTextView.getText().toString().equals("")) {
                            selectAllBigbangSelection();
                        } else {
                            clearBigbangSelection();
                            acTextView.setText("");
                        }
                        return true;
                    }
                }
        );

        mBtnFooterCopy.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            String word = acTextView.getText().toString();
                            if (word.equals("")) return;

                            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            ClipData clip = ClipData.newPlainText("plans string", word);
                            clipboard.setPrimaryClip(clip);
                            ToastUtil.show("复制成功");
                        } catch (Exception e) {
                            e.printStackTrace();
                            ToastUtil.show("复制失败");
                        }
                    }
                }
        );

        mBtnFooterCopy.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        try {
                            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            ClipData clip = ClipData.newPlainText("plans string", mTextToProcess);
                            clipboard.setPrimaryClip(clip);
                            ToastUtil.show("句子复制成功");
                        } catch (Exception e) {
                            e.printStackTrace();
                            ToastUtil.show("复制失败");
                        }
                        return true;
                    }
                }
        );

        mBtnFooterScrollTop.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        if (scrollView.getScrollY() > 10) {
                            scrollView.fullScroll(View.FOCUS_UP);
                        }
                    }
                }
        );

        mBtnFooterScrollBottom.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        scrollView.fullScroll(View.FOCUS_DOWN);
                    }
                }
        );

        mBtnFooterAIAnnotate.setOnClickListener(view -> toggleAiAnnotation());

        mBtnFooterShare.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
//                        scrollView.fullScroll(View.FOCUS_DOWN);
                        String text = acTextView.getText().toString().trim();
                        Trace.i("acTextView", text);
                        if(text != null && !text.isEmpty()) {
                            LinearLayout mLayoutRoot;
                            mLayoutRoot = new LinearLayout(view.getContext());

                            //实例化分享窗口
                            SharePopupWindow spw = new SharePopupWindow(PopupActivity.this, text); ;
                            // 显示窗口
                            spw.showAtLocation(mLayoutRoot, Gravity.BOTTOM, 0, 0);
                        }
                    }
                }
        );

        mBtnFooterShare.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View view) {
//                        scrollView.fullScroll(View.FOCUS_DOWN);
                        String text = mTextToProcess;
                        Trace.i("acTextView", text);
                        if(text != null && !text.isEmpty()) {
                            LinearLayout mLayoutRoot;
                            mLayoutRoot = new LinearLayout(view.getContext());

                            //实例化分享窗口
                            SharePopupWindow spw = new SharePopupWindow(PopupActivity.this, text); ;
                            // 显示窗口
                            spw.showAtLocation(mLayoutRoot, Gravity.BOTTOM, 0, 0);
                        }
                        return true;
                    }
                }
        );
    }

    private IDictionary getDictionaryFromOutputPlan(OutputPlanPOJO outputPlan) {
        String dictionaryName = outputPlan.getDictionaryKey();
        for (IDictionary dict : dictionaryList) {
            if (dict.getDictionaryName().equals(dictionaryName)) {
                return dict;
            }
        }
        return null;
    }

    private void processDefinitionList(List<Definition> definitionList) {
        if (definitionList.isEmpty()) {
            viewDefinitionList.removeAllViewsInLayout();
            viewDefinitionList.setMinimumHeight(viewDefinitionList.getMinimumHeight());
            //dw
//            ToastUtil.show(R.string.definition_not_found);
            showSearchButton();
        } else {
//            DefinitionAdapter defAdapter = new DefinitionAdapter(PopupActivity.this, definitionList, mTextSplitter, currentOutputPlan);
//            LinearLayoutManager llm = new LinearLayoutManager(this);
//            //llm.setAutoMeasureEnabled(true);
//            recyclerViewDefinitionList.setLayoutManager(llm);
//            //recyclerViewDefinitionList.getRecycledViewPool().setMaxRecycledViews(0,0);
//            //recyclerViewDefinitionList.setHasFixedSize(true);
//            //recyclerViewDefinitionList.setNestedScrollingEnabled(false);
//            recyclerViewDefinitionList.setAdapter(defAdapter);
            viewDefinitionList.removeAllViewsInLayout();
//            initVideoMediaoPlayer();
            for (int index = 0; index < definitionList.size(); index++) {
                viewDefinitionList.addView(getCardFromDefinition(definitionList.get(index), index));
            }
//            viewDefinitionList.post(
//                    new Runnable() {
//                        @Override
//                        public void run() {
//                            View childView = scrollView.getChildAt(0);
//                            if(scrollView.getScrollY() > 10) {
//                                scrollView.fullScroll(View.FOCUS_UP);
//                            }
//                        }
//                    }
//            );
        }
        scrollView.scrollTo(bigBangLayout.getScrollX(), bigBangLayout.getHeight()-ScreenUtils.getAvailableScreenHeight(PopupActivity.this)/2);

    }

    private void loadVisibleWebViews() {
        if (mWebViewLoaded == null || viewDefinitionList.getChildCount() == 0) return;

        // Find first and last card actually visible on screen
        int firstVisible = viewDefinitionList.getChildCount();
        int lastVisible = -1;
        Rect r = new Rect();
        for (int i = 0; i < viewDefinitionList.getChildCount(); i++) {
            if (viewDefinitionList.getChildAt(i).getGlobalVisibleRect(r)) {
                firstVisible = Math.min(firstVisible, i);
                lastVisible = i;
            }
        }

        if (lastVisible < 0) {
            // Nothing visible, load first few cards anyway
            int count = Math.min(viewDefinitionList.getChildCount(), WEBVIEW_BUFFER_CARDS);
            for (int i = 0; i < count; i++) {
                if (!mWebViewLoaded.get(i)) {
                    loadWebViewForCard(viewDefinitionList.getChildAt(i), i);
                    mWebViewLoaded.put(i, true);
                }
            }
            return;
        }

        // Load visible cards + buffer zone cards (by index)
        int loadStart = Math.max(0, firstVisible - WEBVIEW_BUFFER_CARDS);
        int loadEnd = Math.min(viewDefinitionList.getChildCount() - 1, lastVisible + WEBVIEW_BUFFER_CARDS);
        for (int i = loadStart; i <= loadEnd; i++) {
            if (!mWebViewLoaded.get(i)) {
                loadWebViewForCard(viewDefinitionList.getChildAt(i), i);
                mWebViewLoaded.put(i, true);
            }
        }
    }

    private void loadWebViewForCard(View card, int position) {
        if (position < 0 || position >= mDefinitionList.size()) return;
        MdxCustomActionWebView wv = card.findViewById(R.id.webview_definition);
        if (wv == null) return;
        Definition def = mDefinitionList.get(position);
        String html;
        if (currentDictionary instanceof AIDict) {
            // Always render markdown with marked.js
            html = AIServiceManager.getInstance().wrapMarkdownForWebView(def.getDisplayHtml(),
                    DarkModeUtils.isDarkMode(MyApplication.getContext()),
                    ColorThemeUtils.getActivePrimaryColor(this));
        } else {
            String content = def.getDisplayHtml();
            if (TextUtils.isEmpty(content)) {
                content = def.getExportElement(Constant.DICT_FIELD_DEFINITION);
                if (!TextUtils.isEmpty(content)) {
                    content = Html.escapeHtml(content).replace("\n", "<br/>");
                }
            }
            if (TextUtils.isEmpty(content)) {
                content = def.getExportElement(Constant.DICT_FIELD_KEYWORD);
                if (!TextUtils.isEmpty(content)) {
                    content = Html.escapeHtml(content);
                }
            }
            html = Utils.wrapDefinitionHtml(content,
                    DarkModeUtils.isDarkMode(MyApplication.getContext()));
        }
        // 字号跟随「弹窗设置」：setInitialScale 受 viewport meta / 首次加载等限制，
        // 实测对 MDX/AI 词典内容都不生效，改用 textZoom（只缩放文字，不受 viewport 影响）
        wv.getSettings().setTextZoom(getDefinitionTextZoomPercent());
        wv.loadDataWithBaseURL("file://" + mCacheDir + "/", html, "text/html", "UTF-8", null);
    }

    /** 弹窗字号（sp，默认 14）映射为 WebView 文字缩放百分比，默认字号即 100%。 */
    private int getDefinitionTextZoomPercent() {
        int fontSize = settings.getPopupFontSize();
        return Math.max(50, Math.min(400, fontSize * 100 / 14));
    }

    // ==================== AI 标注 ====================

    /** AI 词典已经提供语境释义；MDX 词典按需求不再使用 AI 标注。 */
    private boolean isAiAnnotationUnsupportedDictionary() {
        return currentDictionary instanceof AIDict
                || currentDictionary instanceof Mdict
                || currentDictionary instanceof MultiMdx;
    }

    /** 根据当前词典和开关状态刷新底部 AI 标注按钮的高亮样式。 */
    private void updateAiAnnotationButtonState() {
        if (mBtnFooterAIAnnotate == null) {
            return;
        }
        boolean unsupported = isAiAnnotationUnsupportedDictionary();
        if (unsupported) {
            mBtnFooterAIAnnotate.clearColorFilter();
            mBtnFooterAIAnnotate.setAlpha(0.35f);
        } else if (mAiAnnotationEnabled) {
            mBtnFooterAIAnnotate.setColorFilter(ColorThemeUtils.getActivePrimaryColor(this));
            mBtnFooterAIAnnotate.setAlpha(1f);
        } else {
            mBtnFooterAIAnnotate.clearColorFilter();
            mBtnFooterAIAnnotate.setAlpha(0.55f);
        }
    }

    /** 点击底部「AI 标注」按钮：在开/关之间切换。 */
    private void toggleAiAnnotation() {
        if (currentDictionary instanceof AIDict) {
            ToastUtil.show(R.string.ai_annotation_ai_dict);
            return;
        }
        if (currentDictionary instanceof Mdict || currentDictionary instanceof MultiMdx) {
            ToastUtil.show(R.string.ai_annotation_mdx_unsupported);
            return;
        }
        if (!mAiAnnotationEnabled) {
            if (!AIServiceManager.getInstance().isReady()) {
                ToastUtil.show(R.string.ai_annotation_not_ready);
                return;
            }
            mAiAnnotationEnabled = true;
            settings.setPopupAiAnnotationEnable(true);
            updateAiAnnotationButtonState();
            ToastUtil.show(R.string.ai_annotation_on);
            requestAiAnnotationForAllCards();
        } else {
            mAiAnnotationEnabled = false;
            settings.setPopupAiAnnotationEnable(false);
            updateAiAnnotationButtonState();
            clearAiAnnotations();
            ToastUtil.show(R.string.ai_annotation_off);
        }
    }

    /** 清空一次标注请求的所有临时状态，并让仍在执行的旧请求失效。 */
    private void resetAiAnnotationState() {
        mAiAnnotationGeneration++;
        mAiAnnotationDone = false;
        mAiAnnotationError = null;
        mAiAnnotationMatches.clear();
        mAiAnnotationIncludedCards.clear();
        mAiAnnotationAppliedCards.clear();
        Thread thread = mAiAnnotationThread;
        if (thread != null && thread.isAlive()) {
            thread.interrupt();
        }
        mAiAnnotationThread = null;
    }

    /**
     * 对当前所有非 AI 词典释义卡片执行一次批量 AI 标注：
     * 抽取候选释义块 → 一次模型调用 → 按卡片分发匹配结果。
     */
    private void requestAiAnnotationForAllCards() {
        if (!mAiAnnotationEnabled
                || isAiAnnotationUnsupportedDictionary()
                || !settings.getPopupToolbarAIAnnotateEnable()) {
            return;
        }
        if (mDefinitionList == null || mDefinitionList.isEmpty() || viewDefinitionList == null) {
            return;
        }

        resetAiAnnotationState();
        final int generation = mAiAnnotationGeneration;

        if (!AIServiceManager.getInstance().isReady()) {
            mAiAnnotationDone = true;
            mAiAnnotationError = getString(R.string.ai_annotation_not_ready);
            for (int i = 0; i < viewDefinitionList.getChildCount(); i++) {
                setAiAnnotationStatus(i, mAiAnnotationError);
            }
            return;
        }

        // 搜索/标注过程中不显示任何 AI 标注提示，只在真正高亮成功后显示。
        for (int i = 0; i < viewDefinitionList.getChildCount(); i++) {
            setAiAnnotationStatus(i, "");
        }

        final List<Definition> definitions = new ArrayList<>(mDefinitionList);
        final String dictionaryName = currentDictionary != null
                ? currentDictionary.getDictionaryName() : "";
        final String word = mLastSearchedWord;
        final String context = mTextToProcess;

        Thread thread = new Thread(() -> {
            List<AiDefinitionAnnotator.CardCandidates> cards =
                    AiDefinitionAnnotator.collect(definitions, dictionaryName);
            if (cards.isEmpty()) {
                runOnUiThread(() -> finishAiAnnotationWithoutCandidates(generation));
                return;
            }
            String itemsText = AiDefinitionAnnotator.buildItemsText(cards);
            if (TextUtils.isEmpty(itemsText)) {
                runOnUiThread(() -> finishAiAnnotationWithoutCandidates(generation));
                return;
            }
            String response = AIServiceManager.getInstance()
                    .annotateDictionaryItems(word, context, itemsText);
            if (response == null || response.trim().isEmpty()) {
                runOnUiThread(() -> finishAiAnnotationWithFailure(generation));
                return;
            }
            Map<Integer, List<AiDefinitionAnnotator.Match>> matches =
                    AiDefinitionAnnotator.parseResponse(response, cards);
            runOnUiThread(() -> finishAiAnnotation(generation, cards, matches));
        }, "ai-definition-annotate");
        mAiAnnotationThread = thread;
        thread.start();
    }

    private void finishAiAnnotationWithoutCandidates(int generation) {
        if (!isCurrentAiAnnotationRequest(generation)) {
            return;
        }
        mAiAnnotationDone = true;
        mAiAnnotationError = null;
        mAiAnnotationMatches.clear();
        mAiAnnotationIncludedCards.clear();
        mAiAnnotationAppliedCards.clear();
        // 没有可标注的释义项时保持界面干净，不显示任何 AI 标注提示。
        for (int i = 0; i < viewDefinitionList.getChildCount(); i++) {
            setAiAnnotationStatus(i, "");
        }
    }

    private void finishAiAnnotationWithFailure(int generation) {
        if (!isCurrentAiAnnotationRequest(generation)) {
            return;
        }
        mAiAnnotationDone = true;
        mAiAnnotationError = getString(R.string.ai_annotation_failed);
        mAiAnnotationMatches.clear();
        mAiAnnotationIncludedCards.clear();
        mAiAnnotationAppliedCards.clear();
        for (int i = 0; i < viewDefinitionList.getChildCount(); i++) {
            setAiAnnotationStatus(i, mAiAnnotationError);
        }
    }

    private void finishAiAnnotation(int generation,
                                    List<AiDefinitionAnnotator.CardCandidates> cards,
                                    Map<Integer, List<AiDefinitionAnnotator.Match>> matches) {
        if (!isCurrentAiAnnotationRequest(generation)) {
            return;
        }
        mAiAnnotationDone = true;
        mAiAnnotationError = null;
        mAiAnnotationMatches.clear();
        mAiAnnotationMatches.putAll(matches);
        mAiAnnotationIncludedCards.clear();
        for (AiDefinitionAnnotator.CardCandidates card : cards) {
            mAiAnnotationIncludedCards.add(card.cardIndex);
        }
        mAiAnnotationAppliedCards.clear();

        for (int i = 0; i < viewDefinitionList.getChildCount(); i++) {
            List<AiDefinitionAnnotator.Match> cardMatches = mAiAnnotationMatches.get(i);
            if (!mAiAnnotationIncludedCards.contains(i)
                    || cardMatches == null || cardMatches.isEmpty()) {
                // 没有匹配释义的卡片不显示“AI 标注”提示。
                setAiAnnotationStatus(i, "");
                continue;
            }
            View card = viewDefinitionList.getChildAt(i);
            MdxCustomActionWebView wv = card.findViewById(R.id.webview_definition);
            if (wv != null && wv.getVisibility() == View.VISIBLE) {
                applyAiAnnotationForCard(i, wv);
            }
        }
    }

    private boolean isCurrentAiAnnotationRequest(int generation) {
        return !isFinishing() && !isDestroyed()
                && mAiAnnotationEnabled
                && generation == mAiAnnotationGeneration;
    }

    /**
     * 把某张卡片的标注结果写入 WebView。页面可能晚于模型结果加载完成，
     * 因此 onPageFinished 和批量结果分发都会调用这里。
     */
    private void applyAiAnnotationForCard(int position, MdxCustomActionWebView webView) {
        if (!isCurrentAiAnnotationCard(position, webView)) {
            return;
        }
        if (!mAiAnnotationDone) {
            // 标注请求尚未完成：保持界面干净，不显示“AI 标注中”等过程提示。
            return;
        }
        if (mAiAnnotationError != null) {
            setAiAnnotationStatus(position, mAiAnnotationError);
            return;
        }
        if (!mAiAnnotationIncludedCards.contains(position)) {
            // 没有可标注的释义项时不显示提示。
            setAiAnnotationStatus(position, "");
            return;
        }
        if (mAiAnnotationAppliedCards.contains(position)) {
            return;
        }
        List<AiDefinitionAnnotator.Match> matches = mAiAnnotationMatches.get(position);
        if (matches == null || matches.isEmpty()) {
            // 没有匹配释义时不显示提示。
            setAiAnnotationStatus(position, "");
            return;
        }
        mAiAnnotationAppliedCards.add(position);
        applyAiAnnotationWithRetry(position, webView, matches, 0, mAiAnnotationGeneration);
    }

    private boolean isCurrentAiAnnotationCard(int position, MdxCustomActionWebView webView) {
        if (!mAiAnnotationEnabled || isAiAnnotationUnsupportedDictionary()) {
            return false;
        }
        if (position < 0 || viewDefinitionList == null
                || position >= viewDefinitionList.getChildCount()) {
            return false;
        }
        if (webView == null || webView.getParent() == null) {
            return false;
        }
        // 旧卡片的 WebView 可能在异步回调到达前已被新搜索销毁，避免写到新卡片上。
        View expectedCard = viewDefinitionList.getChildAt(position);
        return expectedCard != null
                && webView == expectedCard.findViewById(R.id.webview_definition);
    }

    /**
     * 执行高亮 JS；MDX 词典可能用页面脚本延迟渲染内容，首次定位不到时延迟重试。
     * 只有页面中确实找到并高亮了元素，才显示“已标注”提示。
     */
    private void applyAiAnnotationWithRetry(int position, MdxCustomActionWebView webView,
                                            List<AiDefinitionAnnotator.Match> matches,
                                            int attempt, int generation) {
        if (!isCurrentAiAnnotationRequest(generation)
                || !isCurrentAiAnnotationCard(position, webView)) {
            return;
        }
        int accentColor = ColorThemeUtils.getActivePrimaryColor(this);
        String script = AiDefinitionAnnotator.buildApplyScript(matches, accentColor);
        webView.evaluateJavascript(script, value -> {
            if (!isCurrentAiAnnotationRequest(generation)
                    || !isCurrentAiAnnotationCard(position, webView)) {
                return;
            }
            int highlighted = parseJsInt(value);
            if (highlighted > 0) {
                String status = getString(R.string.ai_annotation_matched, highlighted);
                String reasons = joinAiAnnotationReasons(matches);
                if (!TextUtils.isEmpty(reasons)) {
                    status = status + " · " + reasons;
                }
                setAiAnnotationStatus(position, status);
                return;
            }
            if (attempt < AI_ANNOTATION_MAX_RETRY) {
                long delay = 250L * (1L << Math.min(attempt, 4));
                webView.postDelayed(() -> applyAiAnnotationWithRetry(
                        position, webView, matches, attempt + 1, generation), delay);
            } else {
                // 模型有匹配、但页面中找不到可见释义块时不显示提示，避免误报。
                setAiAnnotationStatus(position, "");
            }
        });
    }

    private int parseJsInt(String value) {
        if (TextUtils.isEmpty(value)) {
            return 0;
        }
        String text = value.trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1);
        }
        try {
            return (int) Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String joinAiAnnotationReasons(List<AiDefinitionAnnotator.Match> matches) {
        StringBuilder builder = new StringBuilder();
        int count = 0;
        for (AiDefinitionAnnotator.Match match : matches) {
            if (match == null || TextUtils.isEmpty(match.reason)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append("；");
            }
            String reason = match.reason.trim();
            if (reason.length() > 40) {
                reason = reason.substring(0, 40) + "…";
            }
            builder.append(reason);
            if (++count >= 3) {
                break;
            }
        }
        return builder.toString();
    }

    private void setAiAnnotationStatus(int position, CharSequence text) {
        if (viewDefinitionList == null
                || position < 0 || position >= viewDefinitionList.getChildCount()) {
            return;
        }
        TextView status = viewDefinitionList.getChildAt(position)
                .findViewById(R.id.textview_ai_annotation);
        if (status == null) {
            return;
        }
        if (TextUtils.isEmpty(text)) {
            status.setText("");
            status.setVisibility(View.GONE);
        } else {
            status.setBackground(createAiAnnotationStatusBackground());
            status.setText(text);
            status.setVisibility(View.VISIBLE);
        }
    }

    /** 标注提示的背景也跟随主题色，避免与主题高亮颜色不一致。 */
    private GradientDrawable createAiAnnotationStatusBackground() {
        int accent = ColorThemeUtils.getActivePrimaryColor(this);
        if (accent == 0) {
            accent = 0xFF227D51;
        }
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable background = new GradientDrawable();
        background.setColor((accent & 0x00FFFFFF) | 0x26000000);
        background.setStroke(Math.max(1, (int) density),
                (accent & 0x00FFFFFF) | 0x66000000);
        background.setCornerRadius(6 * density);
        return background;
    }

    /** 关闭 AI 标注时清除所有卡片上的高亮和状态文字。 */
    private void clearAiAnnotations() {
        resetAiAnnotationState();
        if (viewDefinitionList == null) {
            return;
        }
        for (int i = 0; i < viewDefinitionList.getChildCount(); i++) {
            View card = viewDefinitionList.getChildAt(i);
            setAiAnnotationStatus(i, "");
            MdxCustomActionWebView wv = card.findViewById(R.id.webview_definition);
            if (wv != null) {
                wv.evaluateJavascript(AiDefinitionAnnotator.buildClearScript(), null);
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        //只在首次初始化时处理，防止关屏再开屏后重新读取剪贴板覆盖内容
        if(!hasInit) {
            if(isFromFxService || isFromClipboardByWatcherService || isFromClipboardByFloating || isFromClipboard)
                processTextFromFxService();
        }
        //窗口获得焦点后剪贴板才可读（Android 12+），此时直接读取并显示BigBang
        if(hasFocus && !mClipboardRead && TextUtils.isEmpty(mTextToProcess)) {
            mClipboardRead = true;
            String clip = ClipboardUtils.getText(getApplicationContext());
            if(!clip.isEmpty()) {
                mTextToProcess = clip;
                bigBangLayoutWrapper.setVisibility(View.VISIBLE);
                mEditTextTranslation.setVisibility(View.VISIBLE);
                populateWordSelectBox();
                bigBangLayout.post(() -> {
                    setTargetWord();
                    if(Utils.containsTranslationField(currentOutputPlan, mUpdateAction) && settings.getPopupToolbarAutomaticTranslationEnable()) {
                        asyncTranslate(mTextToProcess);
                    }
                });
                if(settings.getClearSearchedEnable()) {
                    ClipboardUtils.clearFirstClipboard(getApplicationContext());
                }
            } else {
                bigBangLayoutWrapper.setVisibility(View.GONE);
                mEditTextTranslation.setVisibility(View.GONE);
            }
        }
    }

    boolean isFromClipboardByWatcherService = false;
    boolean isFromClipboardByFloating = false;
    boolean isFromFxService = false;
    boolean isFromClipboard = false;
    boolean mClipboardRead = false;

    private void handleIntent() {
        Intent intent = getIntent();
        String action = intent.getAction();
        String type = intent.getType() == null ? "": intent.getType();
        Trace.i("type", type);
        Trace.i("action", action);

        if (intent == null) {
            return;
        }

        // 通过「查询历史」打开时不再重复记录历史
        mFromHistory = intent.getBooleanExtra(Constant.INTENT_ANKIHELPER_FROM_HISTORY, false);
        mHistoryViewWord = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);
        if (mHistoryViewWord == null) {
            mHistoryViewWord = "";
        }

        //getStringExtra() may return null
        if (Intent.ACTION_SEND.equals(action) && type.equals("text/plain")) {
            String base64 = intent.getStringExtra(Constant.INTENT_ANKIHELPER_BASE64);
            mTextToProcess = intent.getStringExtra(Intent.EXTRA_TEXT);

             if (mTextToProcess != null && mTextToProcess.equals(Constant.USE_FX_SERVICE_CB_FLAG)) {
                mTextToProcess = intent.getStringExtra(Constant.FLOATING_GET_CONTENT);
                isFromFxService = true;
            } else if (mTextToProcess != null && mTextToProcess.equals(Constant.USE_CLIPBOARD_CONTENT_FLAG)) {
                mTextToProcess = "";
                isFromClipboardByWatcherService = true;
            } else if (mTextToProcess != null && mTextToProcess.equals(Constant.FLOATING_USE_CLIPBOARD_CONTENT_FLAG)) {
                mTextToProcess = "";
                isFromClipboardByFloating = true;
            } else if (base64 != null && !base64.equals("0")) {
                mTextToProcess = new String(Base64.decode(mTextToProcess, Base64.DEFAULT));
            }

            //mFbReaderBookmarkId = intent.getStringExtra(Constant.INTENT_ANKIHELPER_FBREADER_BOOKMARK_ID);
            String noteEditedByUser = intent.getStringExtra(Constant.INTENT_ANKIHELPER_NOTE);
            if (noteEditedByUser != null) {
                mNoteEditedByUser = noteEditedByUser;
                originInentStr = noteEditedByUser;
                originKey = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);
                mCurrentKeyWord = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);
            }
            String updateId = intent.getStringExtra(Constant.INTENT_ANKIHELPER_NOTE_ID);
            mUpdateAction = intent.getStringExtra(Constant.INTENT_ANKIHELPER_UPDATE_ACTION);

            if (updateId != null && !updateId.isEmpty()) {
                try {
                    mUpdateNoteId = Long.parseLong(updateId);
                    mPreNoteId = mUpdateNoteId;
                    if (mUpdateNoteId > 0) {
                        mTagEditedByUser =
                                MyApplication.getAnkiDroid()
                                        .getApi().getNote(mUpdateNoteId)
                                        .getTags();
                        //action is appending.
                        if(mUpdateAction == null)
                            mUpdateAction = MODE_APPEND;
                    }
                } catch (Exception e) {

                }
            }
            mTargetWord = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);
        } else if (Intent.ACTION_TRANSLATE.equals(action)) {
//            mTextToProcess = settings.get(Settings.ACTION_TRANSLATE_CONTEXT_SENTENCE, intent.getStringExtra(Intent.EXTRA_TEXT));
            mTextToProcess = intent.getStringExtra(Intent.EXTRA_TEXT);
        } else if (Intent.ACTION_PROCESS_TEXT.equals(action) && type.equals("text/plain")) {
            mTextToProcess = intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT);
            mTargetWord = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);
        } else if (Intent.ACTION_PROCESS_TEXT.equals(action) && type.equals("text/*")) {
            mTextToProcess = intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT);
            mTargetWord = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);
        } else if(Constant.COLORDICT_INTENT_ACTION_SEARCH.equals(action) ||
                Constant.MDICT_INTENT_ACTION_SEARCH.equals(action)) {
            mTextToProcess = intent.getStringExtra("EXTRA_QUERY");
//            mTargetWord = intent.getStringExtra("EXTRA_QUERY");
        } else if(Intent.ACTION_VIEW.equals(action)) {
            mTextToProcess = intent.getData().getQueryParameter("content");
            mTargetWord = intent.getData().getQueryParameter("key");
            String updateId = intent.getData().getQueryParameter("id");
            mUpdateAction = intent.getData().getQueryParameter("action");

            if (updateId != null && !updateId.isEmpty()) {
                try {
                    mUpdateNoteId = Long.parseLong(updateId);
                    mPreNoteId = mUpdateNoteId;
                    if (mUpdateNoteId > 0L) {
                        mTagEditedByUser =
                                MyApplication.getAnkiDroid()
                                        .getApi().getNote(mUpdateNoteId)
                                        .getTags();
                        //action is appending.
                        if(mUpdateAction == null)
                            mUpdateAction = MODE_APPEND;
                    }
                } catch (Exception e) {

                }
            }
        } else {
            isFromClipboard = true;
        }

        if (mUpdateAction == null || mUpdateAction.equals(""))
            mUpdateAction = MODE_CREATE;
        switch (mUpdateAction) {
            case MODE_REPLACE:
                settings.put(Settings.NOTE_MODE, Constant.NoteMode.REPLACE_MODE.ordinal());
                break;
            case MODE_APPEND:
                settings.put(Settings.NOTE_MODE, Constant.NoteMode.APPEND_MODE.ordinal());
                break;
            case MODE_CREATE:
            default:
                settings.put(Settings.NOTE_MODE, Constant.NoteMode.NEW_MODE.ordinal());
                break;
        }

//        if (mUpdateAction.equals(MODE_CREATE))
//            settings.put(Settings.NOTE_MODE, Constant.NoteMode.NEW_MODE.ordinal());
//        else if (mUpdateAction.equals(MODE_REPLACE))
//            settings.put(Settings.NOTE_MODE, Constant.NoteMode.REPLACE_MODE.ordinal());
//        else if (mUpdateAction.equals(MODE_APPEND))
//            settings.put(Settings.NOTE_MODE, Constant.NoteMode.APPEND_MODE.ordinal());

        if (mTextToProcess == null) {
            mTextToProcess = "";
        }

        mTextToProcess = PunctuationUtil.chinesePunctuationToEnglish(mTextToProcess.trim());
//        mTextToProcess = StringUtil.htmlTagFilter(mTextToProcess);

        //判断分享内容是否带有分享Url协议
        if(RegexUtil.isScrollingToTextFragment(mTextToProcess))
        {
            String text = mTextToProcess;
//            mTextToProcess = text.substring(1, text.lastIndexOf("\n")-1);
//            mTargetWord = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);//无用语句，保留以后可能用得上
//            mUrl = text.substring(text.lastIndexOf("\n")+1, text.length()).trim();

            mTextToProcess =  RegexUtil.getTextOfFragment(text);
            mUrl = RegexUtil.getLinkOfFragment(text);
        } else {
//            mTargetWord = intent.getStringExtra(Constant.INTENT_ANKIHELPER_TARGET_WORD);//无用语句，保留以后可能用得上
            String url = intent.getStringExtra(Constant. INTENT_ANKIHELPER_TARGET_URL);
            if(url != null)
                mUrl = url;
        }

        populateWordSelectBox();

        // 是否复制文本
//        if(settings.get(Settings.COPY_MARKED_TEXT, false) && !mTextToProcess.isEmpty()) {
//            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
//            ClipData clip = ClipData.newPlainText("plans string", mTextToProcess);
//            clipboard.setPrimaryClip(clip);
//        }

        if (!mFromHistory) {
            HistoryUtil.savePopupOpen(mTextToProcess);
        }

        bigBangLayout.post(new Runnable() {
            @Override
            public void run() {
//                if(!mTextToProcess.isEmpty() && isTransparent())
//                    setTransparent(1.0f);
                setTargetWord();
                if (Utils.containsTranslationField(currentOutputPlan, mUpdateAction) && settings.getPopupToolbarAutomaticTranslationEnable()) {
                    asyncTranslate(mTextToProcess);
                }
            }
        });

        //删除
        if(ankiDroidIsOk) {
            getIntent().removeExtra(Intent.EXTRA_TEXT);
        }
    }

    private void processTextFromFxService() {
        if(TextUtils.isEmpty(mTextToProcess) && hasWindowFocus() && (isFromFxService || isFromClipboardByWatcherService || isFromClipboardByFloating || isFromClipboard)) {
            String text = "";
            mTextToProcess = "";
            isFromFxService = false;
            isFromClipboardByWatcherService = false;
            isFromClipboardByFloating = false;
            isFromClipboard = false;
            text = ClipboardUtils.getText(getApplicationContext());
            if (!text.isEmpty()) {
                mTextToProcess = text;
            }
            //窗口未销毁，从失焦到得焦时，会调用onWindowFocusChanged，所以必须通过mTextToProcess识别
//                if (mTextToProcess.isEmpty())
////                finish();
//                    moveTaskToBack(true);

//            if (mTextToProcess.isEmpty()) {
//                isRefreshedBigBang = true;
//                mEditTextTranslation.setText("");
//                mEditTextTranslation.setVisibility(View.GONE);
//                bigBangLayoutWrapper.setVisibility(View.GONE);
//                return;
//            }
            if (mTextToProcess.isEmpty()) {
                mEditTextTranslation.setVisibility(View.GONE);
                bigBangLayoutWrapper.setVisibility(View.GONE);
                return;
            } else {
                mEditTextTranslation.setVisibility(View.VISIBLE);
                bigBangLayoutWrapper.setVisibility(View.VISIBLE);
                //判断分享内容是否带有分享Url协议
                if(RegexUtil.isScrollingToTextFragment(text))
                {
//                        mTextToProcess = text.substring(1, mTextToProcess.lastIndexOf("\n")-1);
//                        mUrl = text.substring(mTextToProcess.lastIndexOf("\n")+1, mTextToProcess.length()).trim();
                    mTextToProcess =  RegexUtil.getTextOfFragment(text);
                    mUrl = RegexUtil.getLinkOfFragment(text);
                }
            }

            if (settings.getClearSearchedEnable()) {
                ClipboardUtils.clearFirstClipboard(getApplicationContext());
            }

            populateWordSelectBox();
            bigBangLayout.post(new Runnable() {
                @Override
                public void run() {
//                        if (!mTextToProcess.isEmpty() && isTransparent())
//                            setTransparent(1.0f);
                    setTargetWord();
                    if (Utils.containsTranslationField(currentOutputPlan, mUpdateAction) && settings.getPopupToolbarAutomaticTranslationEnable()) {
                        asyncTranslate(mTextToProcess);
                    }
                }
            });
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    //ed
    private void populateWordSelectBox() {
        List<String> localSegments = TextSplitter.getLocalSegments(mTextToProcess);
        bigBangLayout.removeAllViews();
        for (String localSegment : localSegments) {
            bigBangLayout.addTextItem(localSegment);
        }
        bigBangLayout.post(
                new Runnable() {
                    @Override
                    public void run() {
                        String currentWord = FieldUtil.getSelectedText(bigBangLayout.getLines());
                        if (!currentWord.isEmpty() && !currentWord.equals(acTextView.getText().toString())) {
                            mCurrentKeyWord = currentWord;
                            acTextView.setText(currentWord);
                            asyncSearch(currentWord);
                        } else {
                            acTextView.setText("");
                        }
                    }
                }
        );
    }


    private void asyncSearch(final String word) {
        if (word.length() == 0) {
//            showPronounce(false);
            return;
        }
        mLastSearchedWord = word;
        if (currentDictionary == null || currentOutputPlan == null) {
            return;
        }

        // 立即根据搜索词语种定位发音 spinner，不等搜索结果回来再切换
        changePronounceToSpinner(word);

        // Set the sentence context for AI dictionary lookup (AIDict reads this via getCurrentContext)
        AIServiceManager.getInstance().setCurrentContext(mTextToProcess);

        showProgressBar();
        progressBar.invalidate();
        showPronounce(true);
        if (mPreThread != null && mPreThread.getState() == Thread.State.RUNNABLE)
            mPreThread.interrupt();

        // Interrupt any stale AI stream and cancel its HTTP call.
        // ⚠️ 只调用 interrupt() 唤不醒阻塞在 socket 读上的线程，必须 cancel 底层连接，
        //    否则旧请求会一直占着连接，新请求也可能因为同样的原因卡住。
        abandonAiStreamSession();
        LLMBackend.cancelStream(mCurrentAiStreamThread[0]);
        mCurrentAiStreamThread[0] = null;

        mDefinitionList = new ArrayList<>();
        mWebViewLoaded = new SparseBooleanArray();

        // Destroy all tracked WebViews before clearing the layout.
        // Previously, these WebViews were orphaned when removeAllViewsInLayout was called,
        // leaving native Chromium renderer connections alive. New WebViews on reopen
        // would try to share the corrupted renderer, causing blank screen hangs.
        for (MdxCustomActionWebView wv : mActiveWebViews) {
            ViewGroup p = (ViewGroup) wv.getParent();
            if (p != null) p.removeView(wv);
            wv.removeAllViews();
            wv.destroy();
        }
        mActiveWebViews.clear();
        viewDefinitionList.removeAllViewsInLayout();

        // Bump generation to invalidate any stale stream callbacks from previous searches
        mSearchGeneration++;
        resetAiAnnotationState();

        // Flow: streaming in onPageFinished, then background thread for the HTTP stream.
        // wv.post + evaluateJavascript on UI thread is required (Android API constraint).
        mStreamUserScrolled = false;
        if (currentDictionary instanceof AIDict) {
            performAiDictStreamingLookup(word);
        } else {
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        currentDictionary.wordLookupStream(word,
                            def -> {
                                Message msg = mHandler.obtainMessage();
                                msg.obj = def;
                                msg.what = PROCESS_SINGLE_DEFINITION;
                                mHandler.sendMessage(msg);
                            },
                            () -> mHandler.sendEmptyMessage(PROCESS_STREAM_COMPLETE)
                        );
                    } catch (Exception e) {
                        String error = e.getMessage();
                        Message message = mHandler.obtainMessage();
                        message.obj = error;
                        message.what = ASYNC_SEARCH_FAILED;
                        mHandler.sendMessage(message);
                    }
                }
            });
            thread.start();
            mPreThread = thread;
        }
        // 从「查询历史」打开并只查看该词时，不重复写入历史；用户另行查其他词则正常记录
        if (!(mFromHistory && word.equals(mHistoryViewWord))) {
            HistoryUtil.saveWordlookup(mTextToProcess, word, mNoteEditedByUser, mUrl);
        }
    }

    /**
     * 查词流结束后，把第一条释义的纯文本与词典名回填到历史表，
     * 供「查询历史 · 复习测试」中的列表摘要与单词测试使用。
     */
    private void backfillHistoryDefinition() {
        if (TextUtils.isEmpty(mLastSearchedWord)) {
            return;
        }
        // 从历史打开且只查看该词时，不重复回填（避免影响已有记录）
        if (mFromHistory && mLastSearchedWord.equals(mHistoryViewWord)) {
            return;
        }
        try {
            Definition def = mDefinitionList.isEmpty() ? null : mDefinitionList.get(0);
            String definition = extractDefinitionText(def);
            String dictionary = currentDictionary != null ? currentDictionary.getDictionaryName() : "";
            if (!TextUtils.isEmpty(definition)) {
                HistoryUtil.updateWordLookupDefinition(mLastSearchedWord, definition, dictionary);
            }
        } catch (Exception e) {
            Trace.e("HistoryBackfill", "failed to backfill history definition", e);
        }
    }

    /**
     * 从某张释义卡片中提取纯文本释义：优先「释义」字段，否则去掉 HTML 标签。
     */
    private String extractDefinitionText(Definition def) {
        if (def == null) {
            return "";
        }
        String definition = def.getExportElement(Constant.DICT_FIELD_DEFINITION);
        if (TextUtils.isEmpty(definition) && def.getDisplayHtml() != null) {
            definition = htmlToTextPreservingLines(def.getDisplayHtml());
        }
        if (!TextUtils.isEmpty(definition)) {
            // 保留换行（Markdown 结构依赖换行），只统一换行符并去掉首尾空白
            definition = definition.replace("\r\n", "\n").replace('\r', '\n').trim();
            if (definition.length() > 2000) {
                definition = definition.substring(0, 2000) + "…";
            }
        }
        return definition;
    }

    /** 从 HTML 提取纯文本时尽量保留换行（块级标签转成换行）。 */
    private String htmlToTextPreservingLines(String html) {
        if (html == null) {
            return "";
        }
        return html
                .replaceAll("(?is)<style\\b[^>]*>.*?</style>", "")
                .replaceAll("(?is)<script\\b[^>]*>.*?</script>", "")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</p>", "\n")
                .replaceAll("(?i)</div>", "\n")
                .replaceAll("(?i)</li>", "\n")
                .replaceAll("(?i)</h[1-6]>", "\n")
                .replaceAll("(?i)</tr>", "\n")
                .replaceAll("(?i)<[^>]+>", " ")
                .replaceAll("[ \\t]+", " ")
                .trim();
    }

    /**
     * Poll the WebView until appendMd is defined in the JS context,
     * then fire the callback. Max ~5s timeout before falling through.
     *
     * Note: no longer used in the AI dict streaming path (the JS pre-queue
     * in wrapMarkdownForWebView makes appendMd available from the very first
     * &lt;script&gt; tag). Kept for other callers.
     */
    private void waitForWebViewReady(MdxCustomActionWebView wv, Runnable callback) {
        callback.run();
    }

    // ==================== AI Dict Streaming Lookup ====================

    /** AI 词典流式查询空闲超时：超过这么久没有任何进展就判定卡死并解锁界面。 */
    private static final long AI_STREAM_IDLE_TIMEOUT_MS = 75_000L;
    /** 卡死看门狗检查间隔。 */
    private static final long AI_STREAM_WATCHDOG_INTERVAL_MS = 5_000L;
    /** AI 词典页面加载后，等待内联脚本确认就绪的时间。 */
    private static final long AI_PAGE_READY_PROBE_TIMEOUT_MS = 3_000L;

    /**
     * 一次 AI 词典查询（lookup，可能再接 enhance）的会话状态。
     * 用于丢弃上一轮查询的迟到回调，并记录最后一次有进展的时间供看门狗判定卡死。
     */
    private static final class AiStreamSession {
        final int generation;
        final String word;
        final AtomicBoolean terminal = new AtomicBoolean(false);
        volatile long lastProgressAt = SystemClock.elapsedRealtime();
        /** WebView 内联脚本是否已就绪；false 表示页面 JS 没跑起来，无法渲染 Markdown。 */
        volatile boolean rendererReady = true;

        AiStreamSession(int generation, String word) {
            this.generation = generation;
            this.word = word;
        }

        void touch() {
            lastProgressAt = SystemClock.elapsedRealtime();
        }
    }

    /** 作废旧会话并停掉看门狗（发起新查询时调用）。 */
    private void abandonAiStreamSession() {
        AiStreamSession old = mAiStreamSession;
        if (old != null) {
            old.terminal.set(true);
            mAiStreamSession = null;
        }
        stopAiStreamWatchdog();
    }

    private void stopAiStreamWatchdog() {
        if (mAiStreamWatchdog != null) {
            mHandler.removeCallbacks(mAiStreamWatchdog);
            mAiStreamWatchdog = null;
        }
    }

    /**
     * 会话是否仍然有效：未被新查询取代、未结束。
     * 可在网络线程安全调用（只读取 volatile / 原子字段）。
     */
    private boolean isAiStreamSessionActive(AiStreamSession session) {
        return session != null
                && !session.terminal.get()
                && session.generation == mSearchGeneration;
    }

    /** 记录一次进展；会话已失效时返回 false，调用方应直接丢弃这次回调。 */
    private boolean touchAiStreamSession(AiStreamSession session) {
        if (!isAiStreamSessionActive(session)) {
            return false;
        }
        session.touch();
        return true;
    }

    /**
     * 启动卡死看门狗：流式请求一旦长时间没有任何进展（服务端不再发数据、网络半死、
     * 或回调因 WebView 异常而丢失），强制取消请求、恢复界面并解锁搜索按钮，
     * 避免弹窗永久停在"查询中…"（此前只能杀进程重启）。
     */
    private void startAiStreamWatchdog(AiStreamSession session, MdxCustomActionWebView wv) {
        stopAiStreamWatchdog();
        final Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            if (session != mAiStreamSession || session.generation != mSearchGeneration
                    || session.terminal.get()) {
                return;
            }
            long idleMs = SystemClock.elapsedRealtime() - session.lastProgressAt;
            if (idleMs < AI_STREAM_IDLE_TIMEOUT_MS) {
                mHandler.postDelayed(holder[0], AI_STREAM_WATCHDOG_INTERVAL_MS);
                return;
            }
            Trace.e("AIDictStream", "Watchdog fired: idle " + idleMs + "ms, word=" + session.word);
            if (session.terminal.compareAndSet(false, true)) {
                LLMBackend.cancelStream(mCurrentAiStreamThread[0]);
                mCurrentAiStreamThread[0] = null;
                mAiStreamWatchdog = null;
                if (!isFinishing() && !isDestroyed()) {
                    ToastUtil.show("AI 查询超时，请重试");
                    restoreStreamingWebView(wv);
                    mHandler.sendMessage(mHandler.obtainMessage(
                            PROCESS_STREAM_COMPLETE, mStreamUserScrolled ? 1 : 0, 0));
                }
            }
        };
        mAiStreamWatchdog = holder[0];
        mHandler.postDelayed(holder[0], AI_STREAM_WATCHDOG_INTERVAL_MS);
    }

    /**
     * 结束本次 AI 查询会话：恢复 WebView 高度、解锁搜索按钮。
     * 重复调用安全；已被新查询取代的旧会话不会影响当前界面。
     */
    private void completeAiStreamSession(AiStreamSession session, MdxCustomActionWebView wv) {
        if (session == null || !session.terminal.compareAndSet(false, true)) {
            return;
        }
        if (session.generation != mSearchGeneration || isFinishing() || isDestroyed()) {
            return;
        }
        if (session == mAiStreamSession) {
            mAiStreamSession = null;
            stopAiStreamWatchdog();
        }
        restoreStreamingWebView(wv);
        Trace.i("StreamScroll", "AI stream complete, word=" + session.word
                + ", scrolled=" + mStreamUserScrolled);
        mHandler.sendMessage(mHandler.obtainMessage(
                PROCESS_STREAM_COMPLETE, mStreamUserScrolled ? 1 : 0, 0));
    }

    /**
     * 检查 AI 词典页面内联脚本是否真正执行。
     * marked.js 加载失败或渲染进程异常时页面会永远空白，此时标记 rendererReady=false，
     * 流式结束后把内容以纯文本兜底显示，至少让用户看到查询结果。
     */
    private void probeAiDictPageReady(WebView view, AiStreamSession session) {
        final boolean[] answered = {false};
        final Runnable timeout = () -> {
            if (!answered[0]) {
                session.rendererReady = false;
                Trace.e("AIDictStream", "Page JS probe timeout");
            }
        };
        mHandler.postDelayed(timeout, AI_PAGE_READY_PROBE_TIMEOUT_MS);
        try {
            view.evaluateJavascript("(window.__mdReady===true)?'1':'0'", value -> {
                answered[0] = true;
                mHandler.removeCallbacks(timeout);
                session.rendererReady = value != null && value.contains("1");
                if (!session.rendererReady) {
                    Trace.e("AIDictStream", "Page JS not ready: " + value);
                }
            });
        } catch (Exception e) {
            answered[0] = true;
            mHandler.removeCallbacks(timeout);
            session.rendererReady = false;
            Trace.e("AIDictStream", "Page JS probe failed: " + e.getMessage());
        }
    }

    private TextView aiDictFallbackTextView(MdxCustomActionWebView wv) {
        if (wv == null) {
            return null;
        }
        View cardView = (View) wv.getParent();
        if (cardView == null) {
            return null;
        }
        return cardView.findViewById(R.id.textview_definition);
    }

    /** 页面 JS 不可用时，用 TextView 显示 Markdown 原文兜底。 */
    private void showAiDictTextFallback(MdxCustomActionWebView wv, String markdown) {
        TextView tv = aiDictFallbackTextView(wv);
        if (tv == null || markdown == null || markdown.trim().isEmpty()) {
            return;
        }
        tv.setText(markdown.trim());
        tv.setVisibility(View.VISIBLE);
        wv.setVisibility(View.GONE);
    }

    /**
     * Perform streaming AI dictionary lookup: create a placeholder card,
     * then stream the LLM response into the WebView in real-time.
     *
     * The network request is gated on WebView page load completion via
     * onPageFinished, so appendMd is guaranteed to exist in the JS context
     * regardless of WebView engine (standard Chromium, Huawei hwbr, etc.).
     * This avoids "appendMd is not defined" on engines that may execute
     * evaluateJavascript before inline scripts have been parsed.
     */
    private void performAiDictStreamingLookup(String word) {
        // Create placeholder Definition with keyword only (AI content fields empty)
        String[] fieldNames = currentDictionary.getExportElementsList();
        LinkedHashMap<String, String> exportElements = new LinkedHashMap<>();
        for (String fn : fieldNames) {
            if (Constant.DICT_FIELD_KEYWORD.equals(fn)) {
                exportElements.put(fn, word);
            } else {
                exportElements.put(fn, "");
            }
        }
        Definition placeholderDef = new Definition(exportElements, "");
        String audioFileName = Utils.getSpecificFileName(word);
        placeholderDef.setAudioName(audioFileName);

        // Add card to list
        mDefinitionList.add(placeholderDef);
        final int pos = mDefinitionList.size() - 1;
        final View cardView = getCardFromDefinition(placeholderDef, pos);
        viewDefinitionList.addView(cardView);
        mImmediateLoadLimit = 4;

        // Get WebView reference BEFORE loading content so we can register
        // a WebViewClient to gate streaming on page readiness.
        final MdxCustomActionWebView wv = cardView.findViewById(R.id.webview_definition);
        mActiveWebViews.add(wv);
        final boolean[] streamStarted = {false};

        // 每次查询一个独立会话：旧查询的迟到回调会被丢弃，看门狗保证界面最终一定解锁
        final AiStreamSession session = new AiStreamSession(mSearchGeneration, word);
        mAiStreamSession = session;
        startAiStreamWatchdog(session, wv);

        // Timeout fallback: if onPageFinished doesn't fire within 5 seconds,
        // start the stream anyway. This prevents the UI from hanging forever
        // when the WebView rendering engine is in a bad state.
        // Use mHandler so the timeout is auto-cancelled in onDestroy().
        final Runnable streamStartRunnable = () -> {
            if (streamStarted[0] || !isAiStreamSessionActive(session)) {
                return;
            }
            streamStarted[0] = true;
            session.rendererReady = false; // 页面都没加载完，JS 渲染不可用
            Trace.i("AIDictStream", "Stream started via timeout fallback");
            LLMBackend.StreamCallback callback = createLookupStreamCallback(session, pos, wv);
            AIServiceManager.getInstance().lookupStream(word, mTextToProcess, callback, mCurrentAiStreamThread);
        };
        mHandler.postDelayed(streamStartRunnable, 5000);

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (!isAiStreamSessionActive(session)) {
                    return;
                }
                // 检查页面内联脚本是否真正跑起来（marked.js 缺失/渲染进程异常时会失败）
                probeAiDictPageReady(view, session);
                if (streamStarted[0]) {
                    // 超时兜底已经提前发起请求，这里只补做渲染就绪检查
                    return;
                }
                streamStarted[0] = true;
                mHandler.removeCallbacks(streamStartRunnable);
                LLMBackend.StreamCallback callback = createLookupStreamCallback(session, pos, wv);
                AIServiceManager.getInstance().lookupStream(word, mTextToProcess, callback, mCurrentAiStreamThread);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request.isForMainFrame()) {
                    session.rendererReady = false;
                    Trace.e("AIDictStream", "Page load error: " + error.getDescription());
                }
            }
        });

        // Load WebView with empty content (wrapMarkdownForWebView includes appendMd)
        loadWebViewForCard(cardView, pos);
        mWebViewLoaded.put(pos, true);

        // Show WebView, hide text keyword placeholder
        final TextView tv = cardView.findViewById(R.id.textview_definition);
        tv.setVisibility(View.GONE);
        wv.setVisibility(View.VISIBLE);
        // Fix WebView height during streaming so auto-scroll can work
        // (need a fixed viewport for window.scrollTo). Also prevent NestedScrollView
        // from intercepting touches so the WebView can scroll internally.
        ViewGroup.LayoutParams lp = wv.getLayoutParams();
        lp.height = ScreenUtils.getAvailableScreenHeight(this);
        wv.setLayoutParams(lp);
        wv.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                mStreamUserScrolled = true;
            }
            return false;
        });

        // Network request starts in onPageFinished above, ensuring the WebView
        // page and its inline scripts (including appendMd) are fully parsed
        // before any evaluateJavascript calls arrive.
    }

    /**
     * Factory method: create the StreamCallback that renders chunks into the
     * WebView via appendMd / finalizeMd JavaScript calls.
     *
     * The callback buffers incoming deltas via StringBuilder and flushes them
     * to the WebView on the UI thread via wv.post(), naturally batching
     * tokens that arrive between UI thread dispatches.
     */
    private LLMBackend.StreamCallback createLookupStreamCallback(AiStreamSession session, int pos,
                                                                  MdxCustomActionWebView wv) {
        final StringBuilder chunkBuf = new StringBuilder();
        return new LLMBackend.StreamCallback() {
            @Override
            public void onChunk(String delta) {
                if (delta == null || !touchAiStreamSession(session)) return;
                synchronized (chunkBuf) {
                    chunkBuf.append(delta);
                }
                wv.post(() -> {
                    if (!isAiStreamSessionActive(session) || pos >= mDefinitionList.size()) return;
                    String batch;
                    synchronized (chunkBuf) {
                        if (chunkBuf.length() == 0) return;
                        batch = chunkBuf.toString();
                        chunkBuf.setLength(0);
                    }
                    final String escaped = AIServiceManager.jsEscape(batch);
                    wv.evaluateJavascript("appendMd(`" + escaped + "`)", null);
                });
            }

            @Override
            public void onComplete(String fullContent) {
                if (!touchAiStreamSession(session)) return;
                wv.post(() -> {
                    if (!isAiStreamSessionActive(session)) return;
                    if (pos >= mDefinitionList.size()) {
                        // 卡片已被新查询替换：仍然走收尾逻辑，避免搜索按钮一直隐藏
                        completeAiStreamSession(session, wv);
                        return;
                    }
                    Definition def = mDefinitionList.get(pos);
                    String clean = fullContent != null ? fullContent.trim() : "";

                    // Flush any remaining buffered chunks before finalize
                    String remainder;
                    synchronized (chunkBuf) {
                        remainder = chunkBuf.toString();
                        chunkBuf.setLength(0);
                    }
                    if (!remainder.isEmpty()) {
                        final String escaped = AIServiceManager.jsEscape(remainder);
                        wv.evaluateJavascript("appendMd(`" + escaped + "`)", null);
                    }

                    wv.evaluateJavascript("finalizeMd()", null);

                    if (clean.isEmpty()) {
                        // 模型只输出思考过程 / 空响应：明确提示，避免用户对着空白卡片等待
                        ToastUtil.show("AI 未返回内容，请重试或更换模型");
                        completeAiStreamSession(session, wv);
                        return;
                    }

                    // Find and update the AI content field (first non-keyword field)
                    for (String fn : def.getFieldNames()) {
                        if (!Constant.DICT_FIELD_KEYWORD.equals(fn)) {
                            def.putExportElement(fn, clean);
                            break;
                        }
                    }
                    def.setDisplayHtml(clean);

                    // 页面 JS 没跑起来时用纯文本兜底，至少让用户看到查询结果
                    if (!session.rendererReady) {
                        showAiDictTextFallback(wv, clean);
                    }

                    // If auto-enhance is enabled, chain enhance stream
                    if (settings.getAiAutoEnhance()) {
                        session.touch();
                        startAiDictEnhanceStream(session, pos, wv, clean);
                        return;
                    }
                    completeAiStreamSession(session, wv);
                });
            }

            @Override
            public void onError(IOException error) {
                if (!touchAiStreamSession(session)) return;
                wv.post(() -> {
                    if (!isAiStreamSessionActive(session)) return;
                    ToastUtil.show("AI 查询失败: " + (error != null ? error.getMessage() : ""));
                    completeAiStreamSession(session, wv);
                });
            }

            @Override
            public void onThinking(boolean active) {
                if (!isAiStreamSessionActive(session)) return;
                session.touch();
                wv.post(() -> {
                    if (!isAiStreamSessionActive(session)) return;
                    wv.evaluateJavascript("setThinking(" + active + ")", null);
                });
            }
        };
    }

    /**
     * Chain the enhance stream after lookup stream completes (auto-enhance mode).
     * Reuses the same appendMd pattern so the user sees continuous output.
     * 与 lookup 共用同一个 {@link AiStreamSession}：增强阶段卡死时同样由看门狗收尾解锁。
     */
    private void startAiDictEnhanceStream(AiStreamSession session, int pos,
                                          MdxCustomActionWebView wv, String lookupContent) {
        final String word = session.word;
        final String separator = "\n\n---\n\n";
        final String enhancePrefix = "📖 **AI 增强内容**\n\n";
        final String combinedMd = lookupContent + separator + enhancePrefix;

        // Reinitialize data-buf to include enhance prefix
        final String escapedBuffer = AIServiceManager.jsEscape(combinedMd);
        wv.evaluateJavascript(
            "(function(){" +
            "window._autoScroll=true;" +
            "var e=document.getElementById('content');" +
            "if(!e)return;" +
            "e.setAttribute('data-buf',`" + escapedBuffer + "`);" +
            "e.setAttribute('data-html','');" +
            "if(typeof window.__mdParse!=='function'){return;}" +
            "window.appendMd=function(delta){" +
            "var el=document.getElementById('content');" +
            "var buf=el.getAttribute('data-buf')||'';buf+=delta;el.setAttribute('data-buf',buf);" +
            "var p=el.getAttribute('data-html')||'';" +
            "var h=window.__mdParse(buf);" +
            "if(h.substring(0,p.length)===p&&p){el.insertAdjacentHTML('beforeend',h.substring(p.length));}else{el.innerHTML=h;}" +
            "el.setAttribute('data-html',h);try{wt();markLabels();}catch(err){}" +
            "if(window._autoScroll){window.scrollTo(0,document.body.scrollHeight);}" +
            "};" +
            "})()", null);

        // Re-set fixed height + touch interception during enhance stream so
        // appendMd auto-scroll (window.scrollTo) works correctly. Also track
        // user-initiated scrolling via mStreamUserScrolled.
        ViewGroup.LayoutParams enhanceLp = wv.getLayoutParams();
        enhanceLp.height = ScreenUtils.getAvailableScreenHeight(this);
        wv.setLayoutParams(enhanceLp);
        wv.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                mStreamUserScrolled = true;
            }
            return false;
        });

        AIServiceManager.getInstance().enhanceStream(word, mTextToProcess, lookupContent,
            new LLMBackend.StreamCallback() {
                final StringBuilder chunkBuf = new StringBuilder();

                @Override
                public void onChunk(String delta) {
                    if (delta == null || !touchAiStreamSession(session)) return;
                    synchronized (chunkBuf) {
                        chunkBuf.append(delta);
                    }
                    wv.post(() -> {
                        if (!isAiStreamSessionActive(session) || pos >= mDefinitionList.size()) return;
                        String batch;
                        synchronized (chunkBuf) {
                            if (chunkBuf.length() == 0) return;
                            batch = chunkBuf.toString();
                            chunkBuf.setLength(0);
                        }
                        final String escaped = AIServiceManager.jsEscape(batch);
                        wv.evaluateJavascript("appendMd(`" + escaped + "`)", null);
                    });
                }

                @Override
                public void onComplete(String fullContent) {
                    if (!touchAiStreamSession(session)) return;
                    wv.post(() -> {
                        if (!isAiStreamSessionActive(session)) return;
                        if (pos >= mDefinitionList.size()) {
                            completeAiStreamSession(session, wv);
                            return;
                        }
                        String clean = fullContent != null ? fullContent.trim() : "";

                        // Flush remaining buffered chunks
                        String remainder;
                        synchronized (chunkBuf) {
                            remainder = chunkBuf.toString();
                            chunkBuf.setLength(0);
                        }
                        if (!remainder.isEmpty()) {
                            final String escaped = AIServiceManager.jsEscape(remainder);
                            wv.evaluateJavascript("appendMd(`" + escaped + "`)", null);
                        }

                        wv.evaluateJavascript("finalizeMd()", null);
                        if (clean.isEmpty()) {
                            ToastUtil.show("AI 增强未返回内容");
                            completeAiStreamSession(session, wv);
                            return;
                        }

                        Definition def = mDefinitionList.get(pos);
                        def.setAiEnhanced(true);
                        def.setDisplayHtml(combinedMd + clean);

                        // Store in the note field (e.g. "AI 笔记")
                        for (String fn : def.getFieldNames()) {
                            if (fn.contains("笔记") || fn.contains("note") || fn.contains("Note")) {
                                String existing = def.getExportElement(fn);
                                def.putExportElement(fn,
                                    (existing != null ? existing + separator : "") + enhancePrefix + clean);
                                break;
                            }
                        }

                        if (!session.rendererReady) {
                            // 用「释义 + 增强」的完整内容兜底，避免只显示增强部分
                            showAiDictTextFallback(wv, combinedMd + clean);
                        }
                        completeAiStreamSession(session, wv);
                    });
                }

                @Override
                public void onError(IOException error) {
                    if (!touchAiStreamSession(session)) return;
                    wv.post(() -> {
                        if (!isAiStreamSessionActive(session)) return;
                        ToastUtil.show("AI 增强失败: " + (error != null ? error.getMessage() : ""));
                        completeAiStreamSession(session, wv);
                    });
                }
            }, mCurrentAiStreamThread);
    }

    /**
     * Restore WebView to WRAP_CONTENT so the full content is visible in the
     * NestedScrollView. If the user manually scrolled during streaming,
     * calculate their reading position (card offset in page + WebView scroll)
     * and restore it via OnPreDrawListener so they continue reading seamlessly.
     * Otherwise, let PROCESS_STREAM_COMPLETE scroll to the card top.
     */
    private void restoreStreamingWebView(MdxCustomActionWebView wv) {
        if (wv == null) return;

        // Calculate user's reading position in the page content:
        //   fixPosition = card's top in NestedScrollView + WebView internal scroll
        int webViewScrollY = wv.getScrollY();
        View card = (View) wv.getParent();
        int cardTopInScrollView = 0;
        View v = card;
        while (v != null && v != scrollView) {
            cardTopInScrollView += v.getTop();
            v = (View) v.getParent();
        }
        final int fixPosition = cardTopInScrollView + webViewScrollY
            - (spinnerBar.getHeight() > 0 ? spinnerBar.getHeight() : 0);

        // Change to WRAP_CONTENT
        ViewGroup.LayoutParams lp = wv.getLayoutParams();
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        wv.setLayoutParams(lp);
        wv.setOnTouchListener(null);

        // If user scrolled manually, restore their exact reading position
        if (mStreamUserScrolled && fixPosition > 0) {
            scrollView.getViewTreeObserver().addOnPreDrawListener(
                new ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        scrollView.setScrollY(fixPosition);
                        scrollView.getViewTreeObserver().removeOnPreDrawListener(this);
                        return true;
                    }
                }
            );
        }
    }

    private void asyncTranslate(final String text) {
        if (text == null) return;
        if (text.trim().isEmpty()) return;
        // 优先使用例句共享缓存：同一例句翻译过一次，历史卡片/弹窗直接复用，避免重复请求
        String cached = ExternalDatabase.getInstance().getSentenceTranslation(text);
        if (!TextUtils.isEmpty(cached)) {
            Message cachedMessage = mHandler.obtainMessage();
            cachedMessage.obj = cached;
            cachedMessage.what = TRANSLATION_DONE;
            mHandler.sendMessage(cachedMessage);
            return;
        }
        showTranslateLoading();
        Thread thread = new Thread(
                new Runnable() {
                    @Override
                    public void run() {
                        try {
                            String result;
                            result = new TranslateBuilder(settings.getTranslatorCheckedIndex()).translate(text, currentDictionary.getLanguageType());
                            Message message = mHandler.obtainMessage();
                            message.obj = result;
                            message.what = TRANSLATION_DONE;
                            mHandler.sendMessage(message);
                        } catch (Exception e) {
                            String error = e.getMessage();
                            Message message = mHandler.obtainMessage();
                            message.obj = error;
                            message.what = TRANSLATIOn_FAILED;
                            mHandler.sendMessage(message);
                        }
                    }
                }
        );
        thread.start();
    }

    private void setActAdapter(IDictionary dict) {
        Object adapter = dict.getAutoCompleteAdapter(PopupActivity.this,
                android.R.layout.simple_spinner_dropdown_item);
        //自动补全提示，若当前词典没有补全适配器方法，按语言类型指定带有原型数据的离线词典
        if (adapter == null) {
            switch (dict.getLanguageType()) {
                case DictLanguageType.ENG:
                case DictLanguageType.ALL:
                default:
                    adapter = new Ode2(MyApplication.getContext()).getAutoCompleteAdapter(
                            PopupActivity.this,
                            android.R.layout.simple_spinner_dropdown_item);
            }
        }
        //
        if (adapter != null) {
            if (adapter instanceof SimpleCursorAdapter) {
                acTextView.setAdapter((SimpleCursorAdapter) adapter);
            } else if (adapter instanceof UrbanAutoCompleteAdapter) {
                acTextView.setAdapter((UrbanAutoCompleteAdapter) adapter);
            }
        }
        acTextView.setOnFocusChangeListener(
                new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        if (hasFocus) {
                            if (acTextView.getText().toString().trim().isEmpty()) {
                                return;
                            }
                            acTextView.showDropDown();
                        }
                    }
                }
        );
        updateAiAnnotationButtonState();
        if (isAiAnnotationUnsupportedDictionary()) {
            // 切换到 MDX/AI 词典时，清掉上一本词典残留的标注。
            clearAiAnnotations();
        }
    }

    //plan B
    private View getCardFromDefinition(final Definition def, int index) {
//        int index = viewDefinitionList.getChildCount();
//        Trace.e("index", String.valueOf(index));

        View view;
        if (settings.getLeftHandModeQ()) {
            view = LayoutInflater.from(PopupActivity.this)
                    .inflate(R.layout.definition_item_left, null);
        } else {
            view = LayoutInflater.from(PopupActivity.this)
                    .inflate(R.layout.definition_item, null);
        }
        //toggle fab with clicks
//        view.setOnClickListener(
//                new View.OnClickListener() {
//                    @Override
//                    public void onClick(View view) {
//                        if(mFab.getVisibility() == View.VISIBLE){
//                            mFab.hide();
//                        }else{
//                            mFab.show();
//                        }
//                    }
//                }
//        );
//        final OkHttpClient client = new OkHttpClient();
        final TextView textViewDefinition = (TextView) view.findViewById(R.id.textview_definition);
        final MdxCustomActionWebView webViewDefinition = (MdxCustomActionWebView) view.findViewById(R.id.webview_definition);
        textViewDefinition.setTextSize(settings.getPopupFontSize());

        webViewDefinition.setmCustomMenuList(Arrays.stream(currentDictionary.getExportElementsList()).collect(Collectors.toList()));
        HashMap<String, String> mdxEleSelectedMap = new HashMap<>();
        final ImageButton btnAddDefinition = (ImageButton) view.findViewById(R.id.btn_add_definition);
        final LinearLayout btnDefinitionLargeSide = (LinearLayout) view.findViewById(R.id.btn_pronounce_large);
        final LinearLayout btnAddDefinitionLarge = (LinearLayout) view.findViewById(R.id.btn_add_definition_large);
//        final ImageView btnPronounce = (ImageView) view.findViewById(R.id.btn_pronounce);
        final ImageView defImage = view.findViewById(R.id.def_img);
        final TextView btnAiEnhance = view.findViewById(R.id.btn_ai_enhance);
        final LinearLayout btnAiEnhanceLarge = view.findViewById(R.id.btn_ai_enhance_large);

        btnAddDefinitionLarge.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        btnAddDefinition.callOnClick();
                    }
                }
        );

        btnDefinitionLargeSide.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
//                        btnAddDefinition.callOnClick();
//                        btnPronounce.callOnClick();
                        textViewDefinition.callOnClick();
                    }
                }
        );

        btnDefinitionLargeSide.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
//                        btnAddDefinition.callOnClick();
                        FBReaderJumpIntentUtil.JumpInfo jumpInfo = FBReaderJumpIntentUtil.parseIntentString(originInentStr);
                        FBReaderJumpIntentUtil.JumpInfo newJumpInfo = null;

                        Trace.i("FBReaderUtil", "originInentStr: [" + originInentStr + "]");
                        Trace.i("FBReaderUtil", "mTextToProcess: [" + mTextToProcess + "]");
                        Trace.i("FBReaderUtil", "originKey: [" + originKey + "]");
                        Trace.i("FBReaderUtil", "mTargetWord: [" + mTargetWord + "]");
                        Trace.i("FBReaderUtil", "mCurrentKeyWord: [" + mCurrentKeyWord + "]");

// 检查是否是子串
                        Trace.i("FBReaderUtil", "contains originKey? " + mTextToProcess.contains(originKey));
                            Trace.i("FBReaderUtil", "contains mCurrentKeyWord? " + mTextToProcess.contains(mCurrentKeyWord));

// 检查 posB 信息
                        if (jumpInfo != null) {
                            FBReaderJumpIntentUtil.BookPosition pos = jumpInfo.getPosition();
                            Trace.i("FBReaderUtil", "posB: " + pos);
                            Trace.i("FBReaderUtil", "startElement=" + pos.getStartElement() +
                                    ", endElement=" + pos.getEndElement());
                        } else {
                            Trace.i("FBReaderUtil", "jumpInfo is null!");
                        }


                            newJumpInfo = FBReaderJumpIntentUtil.createJumpInfoFromRelative(
                                    mTextToProcess,
                                    originKey,
                                    jumpInfo,
                                    mCurrentKeyWord,
                                    Utils.formatNoteForFbreader(def.getDisplayHtml())
                            );
                        if (newJumpInfo != null) {
                            FBReaderJumpIntentUtil.sendJumpIntent(PopupActivity.this, newJumpInfo);
//                            Trace.i(String.format("jump_content\n%s", newJumpInfo.toIntentString()));
                            ToastUtil.show(String.format("添加书签：%s", mCurrentKeyWord));
                        } else {
//                            ToastUtil.show(String.format("书签添加失败：%s", mCurrentKeyWord));
                            return true;
                        }
                        return true;
                    }
                }
        );
//        btnPronounce.setVisibility(View.GONE);
//        btnPronounce.setOnClickListener(
//                new View.OnClickListener() {
//                    @Override
//                    public void onClick(View v) {
//                        String word = def.getExportElement(Constant.DICT_FIELD_KEYWORD);
//                        int lastPronounceLanguageIndex = Settings.getInstance(PopupActivity.this).getLastPronounceLanguage();
//                        PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);
//
//                        StopPlayingAll();
//                        mMediaProgress.setVisibility(View.VISIBLE);
//                        if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_TTS)
//                            playTts(word);
//                        else {
//                            String finalAudioUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, word, currentDictionary.getAudioUrl());
//                            String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
//                            PlayAudioManager.playPronounceSound(PopupActivity.this, cacheAudioUrl);
//                            Trace.i("speaks p", word);
//                        }
//                        isClicked = false;
//                        mMediaProgress.postDelayed(new Runnable() {
//                            @Override
//                            public void run() {
//                                mMediaProgress.setVisibility(View.GONE);
//                            }
//                        }, 500);
//                    }
//                }
//        );

        // AI 增强按钮
        final boolean[] aiEnhanceInProgress = {false};
        View.OnClickListener aiEnhanceClick = v -> {
            if (!settings.getAiEnable()) {
                ToastUtil.show("请先在 AI 词典设置中启用 AI");
                return;
            }
            if (!AIServiceManager.getInstance().isReady()) {
                ToastUtil.show("AI 服务未就绪，请检查配置");
                return;
            }
            if (aiEnhanceInProgress[0]) return;
            if (def.isAiEnhanced()) {
                ToastUtil.show("已增强过");
                return;
            }
            aiEnhanceInProgress[0] = true;

            String aiWord = def.getExportElement(Constant.DICT_FIELD_KEYWORD);
            if (aiWord == null || aiWord.isEmpty()) {
                aiEnhanceInProgress[0] = false;
                return;
            }

            btnAiEnhance.setText("···");
            btnAiEnhance.setEnabled(false);

            final String context = mTextToProcess != null ? mTextToProcess : "";
            final String wordForEnhance = aiWord;
            final String originalMd = def.getDisplayHtml() != null ? def.getDisplayHtml() : "";
            final String separator = "\n\n---\n\n";
            final String enhancePrefix = "📖 **AI 增强内容**\n\n";

            // Inject appendMd into WebView, initialize data-buf for streaming
            final String escapedBuffer = AIServiceManager.jsEscape(originalMd + separator + enhancePrefix);
            webViewDefinition.evaluateJavascript(
                "(function(){" +
                "var e=document.getElementById('content');" +
                "e.setAttribute('data-buf',`" + escapedBuffer + "`);" +
                "e.setAttribute('data-html','');" +
                "if(typeof window.appendMd==='undefined'){" +
                "window.appendMd=function(delta){" +
                "var el=document.getElementById('content');" +
                "var buf=el.getAttribute('data-buf')||'';" +
                "buf+=delta;el.setAttribute('data-buf',buf);" +
                "var p=el.getAttribute('data-html')||'';" +
                "var h=marked.parse(buf,{breaks:true,gfm:true,headerIds:false,mangle:false});" +
                "if(h.substring(0,p.length)===p&&p){el.insertAdjacentHTML('beforeend',h.substring(p.length));}else{el.innerHTML=h;}" +
                "el.setAttribute('data-html',h);" +
                "};" +
                "}" +
                "})()", null);

            textViewDefinition.setVisibility(View.GONE);
            webViewDefinition.setVisibility(View.VISIBLE);
            // Fix WebView height during streaming to prevent flickering
            ViewGroup.LayoutParams lp = webViewDefinition.getLayoutParams();
            lp.height = ScreenUtils.getAvailableScreenHeight(PopupActivity.this);
            webViewDefinition.setLayoutParams(lp);
            webViewDefinition.setOnTouchListener((vTouch, e) -> {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    vTouch.getParent().requestDisallowInterceptTouchEvent(true);
                }
                return false;
            });

            final String[] fullEnhance = {""};
            final StringBuilder chunkBuf = new StringBuilder();
            final Thread[] enhanceThread2 = new Thread[1];
            AIServiceManager.getInstance().enhanceStream(wordForEnhance, context, originalMd,
                new LLMBackend.StreamCallback() {
                    @Override
                    public void onChunk(String delta) {
                        if (delta == null) return;
                        fullEnhance[0] += delta;
                        synchronized (chunkBuf) {
                            chunkBuf.append(delta);
                        }
                        webViewDefinition.post(() -> {
                            String batch;
                            synchronized (chunkBuf) {
                                if (chunkBuf.length() == 0) return;
                                batch = chunkBuf.toString();
                                chunkBuf.setLength(0);
                            }
                            final String escaped = AIServiceManager.jsEscape(batch);
                            webViewDefinition.evaluateJavascript("appendMd(`" + escaped + "`)", null);
                        });
                    }

                    @Override
                    public void onComplete(String fullContent) {
                        webViewDefinition.post(() -> {
                            aiEnhanceInProgress[0] = false;
                            btnAiEnhance.setText("AI");
                            btnAiEnhance.setEnabled(true);

                            // Restore WebView height after streaming
                            ViewGroup.LayoutParams lp = webViewDefinition.getLayoutParams();
                            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                            webViewDefinition.setLayoutParams(lp);
                            webViewDefinition.setOnTouchListener(null);

                            if (fullContent.isEmpty()) {
                                ToastUtil.show("AI 增强失败");
                                return;
                            }

                            String cleanContent = fullContent.trim();
                            if (cleanContent.isEmpty()) {
                                ToastUtil.show("AI 增强内容为空");
                                return;
                            }

                            def.setAiEnhanced(true);
                            String combinedMd = originalMd + separator + enhancePrefix + cleanContent;
                            def.setDisplayHtml(combinedMd);

                            // Store in note field
                            String noteFieldKey = null;
                            for (String fn : def.getFieldNames()) {
                                if (fn.contains("笔记") || fn.contains("note") || fn.contains("Note")) {
                                    noteFieldKey = fn;
                                    break;
                                }
                            }
                            if (noteFieldKey != null) {
                                String existing = def.getExportElement(noteFieldKey);
                                def.putExportElement(noteFieldKey,
                                        (existing != null ? existing + separator : "") + enhancePrefix + cleanContent);
                            }
                            ToastUtil.show("AI 增强完成");
                        });
                    }

                    @Override
                    public void onError(IOException error) {
                        webViewDefinition.post(() -> {
                            aiEnhanceInProgress[0] = false;
                            btnAiEnhance.setText("AI");
                            btnAiEnhance.setEnabled(true);
                            // Restore WebView height after streaming error
                            ViewGroup.LayoutParams lp = webViewDefinition.getLayoutParams();
                            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                            webViewDefinition.setLayoutParams(lp);
                            webViewDefinition.setOnTouchListener(null);
                            ToastUtil.show("AI 增强失败: " + error.getMessage());
                        });
                    }
                }, enhanceThread2);
        };
        if (!(currentDictionary instanceof AIDict)) {
            btnAiEnhance.setVisibility(View.GONE);
            btnAiEnhanceLarge.setVisibility(View.GONE);
        } else {
            btnAiEnhance.setOnClickListener(aiEnhanceClick);
            btnAiEnhanceLarge.setOnClickListener(v -> btnAiEnhance.callOnClick());
        }

        // 全部 HTML 解析交给 WebView（C++），不在 UI 线程用 Html.fromHtml
        // 这里只显示关键词作为加载中的占位，onPageFinished 后 WebView 会替换掉
        String keyword = def.getExportElement(Constant.DICT_FIELD_KEYWORD);
        textViewDefinition.setText(!TextUtils.isEmpty(keyword) ? keyword : "Loading...");
        textViewDefinition.setVisibility(View.VISIBLE);

        // AIDict
//        if (currentDictionary instanceof AIDict) {
//            textViewDefinition.setVisibility(View.GONE);
//
//            webViewDefinition.setVisibility(View.VISIBLE);
//            webViewDefinition.setVerticalScrollBarEnabled(false);
//            WebSettings ws = webViewDefinition.getSettings();
//            ws.setJavaScriptEnabled(true); // 启用JavaScript
//            ws.setDomStorageEnabled(true); // 启用DOM存储
//            ws.setLoadsImagesAutomatically(true); // 自动加载图片
//            ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW); // 允许混合内容
//            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
//                    DarkModeUtils.isDarkMode(MyApplication.getContext())) {
//                //设置成暗黑模式
//                ws.setForceDark(WebSettings.FORCE_DARK_ON);
//                //黑色改成主题背景色
//                TypedValue typedValue = new TypedValue();
//                getTheme().resolveAttribute(android.R.attr.windowBackground, typedValue, true);
//                webViewDefinition.setBackgroundColor(typedValue.data);
//            }
//            webViewDefinition.setWebViewClient(new WebViewClient());
//
//            String url = "https://api.deepseek.com/v1/completions";
//            String API_KEY = "";
//            MediaType mediaType = MediaType.parse("application/json");
//            JSONObject json = new JSONObject();
//            try {
//                json.put("model", "deepseek-ai/DeepSeek-R1-Distill-Llama-8B"); // Specify the model
//                json.put("prompt", "解释后面单词或短语的中英文意思，并给出例句，用<br/>换行，用<b>加粗: " + mCurrentKeyWord);
//                json.put("max_tokens", 1024);
//                json.put("temperature", 0.6);
//                json.put("top_p", 1.0);
//                json.put("n", 1);
//                json.put("stop", JSONObject.NULL);
//            } catch (Exception e) {
//                Trace.e("API call failed", Log.getStackTraceString(e));
//            }
//
//            RequestBody requestBody = RequestBody.create(mediaType, json.toString());
//
//            okhttp3.Request request = new okhttp3.Request.Builder()
//                    .url(url)
//                    .addHeader("Authorization", "Bearer " + API_KEY)
//                    .post(requestBody)
//                    .build();
//
//            client.newCall(request).enqueue(new Callback() {
//                @Override
//                public void onResponse(Call call, Response response) throws IOException {
//                    if (response.isSuccessful()) {
//                        ResponseBody responseBody = response.body();
//                        if (responseBody != null) {
//                            // Handle streaming response here
//                            String responseData = responseBody.string();
//                            try {
//                                JSONObject responseJson = new JSONObject(responseData);
//                                JSONArray choices = responseJson.getJSONArray("choices");
//                                String data = choices.getJSONObject(0).getString("text").trim();
//                                runOnUiThread(() -> webViewDefinition.loadData(data, "text/html", "UTF-8"));
//                            } catch (Exception e) {
//                                runOnUiThread(() -> webViewDefinition.loadData("", "text/html", "UTF-8"));
//                            }
//                        }
//                    } else {
//                        // Log the response code and message
//                        Log.e("API Error", "Response Code: " + response.code() + ", Message: " + response.message());
//                    }
//                }
//
//                @Override
//                public void onFailure(Call call, IOException e) {
//                    Trace.e("API Failure", "Request failed: " + e.getMessage());
//                    e.printStackTrace();
//                }
//            });
//
////            webViewDefinition.setActionSelectListener(
////                    new ActionSelectListener() {
////                        @Override
////                        public void onClick(String title, String parentText, String selectText) {
////
////                        }
////
////                        @Override
////                        public void onClick(String title, String selectText) {
////                            if(!TextUtils.isEmpty(selectText)) {
////                                if(def.hasElement(title)) {
////                                    String refinedText = selectText;
////                                    switch(title) {
////                                        case Constant.DICT_FIELD_SENSE:
////                                            refinedText = RegexUtil.colorizeSense(refinedText);
////                                    }
////                                    mdxEleSelectedMap.put(title, refinedText);
////                                    if (title.contains(Constant.MDX_ADD_TAG)) {
////                                        hasPlusItemBeenClicked = true;
////                                        btnAddDefinition.callOnClick();
////                                    } else
////                                        ToastUtil.show(String.format("%s: %s", title, selectText.length()<=20?selectText:selectText.substring(0,20)+"..."));
////                                } else if(title.equals(getResources().getString(R.string.str_share))) {
////                                    LinearLayout mLayoutRoot;
////                                    mLayoutRoot = new LinearLayout(view.getContext());
////                                    //实例化分享窗口
////                                    SharePopupWindow spw = new SharePopupWindow(PopupActivity.this, selectText);
////                                    ;
////                                    // 显示窗口
////                                    spw.showAtLocation(mLayoutRoot, Gravity.BOTTOM, 0, 0);
////                                }
////                            }
////                        }
////                    }
////            );
//
//        } else
        // 所有词典统一走 WebView 渲染，共享同一套排版增强样式
        {
            // textView shows plain text until WebView finishes loading
            webViewDefinition.setVisibility(View.GONE);
            webViewDefinition.setVerticalScrollBarEnabled(false);
            WebSettings ws = webViewDefinition.getSettings();
            boolean fullDocument = Utils.isFullHtmlDocument(def.getDisplayHtml());
            // 只有 MDX 和 AIDict（marked.js 来自 assets）需要本地文件访问
            boolean needFileAccess = fullDocument || currentDictionary instanceof AIDict;
            ws.setAllowFileAccess(needFileAccess);
            ws.setAllowContentAccess(needFileAccess);
////            ws.setAllowFileAccessFromFileURLs(true);
////            ws.setAllowUniversalAccessFromFileURLs(true);
            ws.setJavaScriptEnabled(true); // 启用JavaScript
            ws.setDomStorageEnabled(true); // 启用DOM存储
            ws.setLoadsImagesAutomatically(true); // 自动加载图片
            ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW); // 允许混合内容
            // 仅完整 HTML（MDX 等）依赖强制暗色；AI Markdown 与在线词典片段使用自带暗色 CSS
            boolean useForceDark = fullDocument;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (DarkModeUtils.isDarkMode(MyApplication.getContext())) {
                    ws.setForceDark(useForceDark
                            ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
                    TypedValue typedValue = new TypedValue();
                    getTheme().resolveAttribute(android.R.attr.windowBackground, typedValue, true);
                    webViewDefinition.setBackgroundColor(typedValue.data);
                } else {
                    ws.setForceDark(WebSettings.FORCE_DARK_OFF);
                }
            }
            // MDX/AI 保留链接跳转；在线词典只做展示，移除链接避免误触后整个卡片被导航走
            final boolean preserveLinkClicks =
                    currentDictionary instanceof Mdict ||
                    currentDictionary instanceof MultiMdx ||
                    currentDictionary instanceof AIDict;
            final String linkJs = preserveLinkClicks
                    ? "document.querySelectorAll('a[href]').forEach(function(a){"
                        + "var h=a.getAttribute('href');"
                        + "if(h.startsWith('javascript:'))return;"
                        + "a.setAttribute('data-href',h);"
                        + "a.removeAttribute('href');"
                        + "a.style.cursor='pointer';"
                        + "a.addEventListener('click',function(e){"
                        + "var dh=this.getAttribute('data-href');"
                        + "if(dh)window.location.href=dh;"
                        + "e.preventDefault();"
                        + "});"
                        + "});"
                    : "document.querySelectorAll('a[href]').forEach(function(a){"
                        + "a.removeAttribute('href');a.style.cursor='default';"
                        + "});";

            webViewDefinition.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageStarted(WebView view, String url, Bitmap favicon) {
//                    webViewDefinition.setVisibility(View.VISIBLE);
                    super.onPageStarted(view, url, favicon);
//                        view.loadUrl("javascript:"+finalJsStr);
//                        view.evaluateJavascript(finalJsStr, new ValueCallback<String>() {
//                            @Override public void onReceiveValue(String value) {//js与native交互的回调函数
//                                Trace.i("popup","value=" + value);
//                            }
//                        });
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    // 统一排版增强 + 覆盖词典CSS中的 user-select:none
                    String typographyCss = AIServiceManager.jsEscape(Utils.DEFINITION_TYPOGRAPHY_CSS);
                    view.evaluateJavascript(
                        "(function(){" +
                        "var head=document.head||document.getElementsByTagName('head')[0]||document.documentElement;" +
                        "var old=document.getElementById('ankiforce_style');if(old)old.remove();" +
                        "var s=document.createElement('style');" +
                        "s.id='ankiforce_style';" +
                        "s.textContent='*,*::before,*::after{user-select:text!important;-webkit-user-select:text!important;}'+`" + typographyCss + "`;" +
                        "head.appendChild(s);" +
                        "document.querySelectorAll('table').forEach(function(t){" +
                        "if(t.parentNode&&t.parentNode.closest&&t.parentNode.closest('table'))return;" +
                        "if(t.parentNode&&t.parentNode.classList&&t.parentNode.classList.contains('table-wrap'))return;" +
                        "var w=document.createElement('div');w.className='table-wrap';" +
                        "t.parentNode.insertBefore(w,t);w.appendChild(t);" +
                        "});" +
                        linkJs +
                        "})();", null);
                    view.setVisibility(View.VISIBLE);
                    ViewGroup card = (ViewGroup) view.getParent();
                    if (card != null) {
                        TextView tv = card.findViewById(R.id.textview_definition);
                        if (tv != null) tv.setVisibility(View.GONE);
                    }
                    // 页面加载完成后，如果已有标注结果就立即高亮；否则先显示「标注中」。
                    applyAiAnnotationForCard(index, webViewDefinition);
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    super.onReceivedError(view, request, error);
                    if (request.isForMainFrame()) {
                        ViewGroup card = (ViewGroup) view.getParent();
                        if (card != null) {
                            TextView tv = card.findViewById(R.id.textview_definition);
                            if (tv != null) {
                                String fallback = extractDefinitionText(def);
                                tv.setText(TextUtils.isEmpty(fallback) ? "" : fallback);
                                tv.setVisibility(View.VISIBLE);
                            }
                            card.removeView(view);
                        }
                        view.destroy();
                    }
                }

                private boolean handleSoundUrl(String url) {
                    Trace.i("webview_mdx_sound", url);
                    if (!url.startsWith("sound://")) return false;
                    try {
                        String audioKey = url.substring("sound://".length());
                        if (audioKey.startsWith("/")) audioKey = audioKey.substring(1);

                        InputStream audioIs = null;

                        if (currentDictionary instanceof com.mmjang.ankihelper.data.dict.Mdict) {
                            com.cy.mdict.Mdict mdictInstance =
                                    ((com.mmjang.ankihelper.data.dict.Mdict) currentDictionary).getMDictInstance();
                            if (mdictInstance == null) return true;

                            String[] audioVariants = {
                                audioKey,
                                "\\" + audioKey,
                                "/" + audioKey,
                                audioKey.replace("/", "\\"),
                                "\\" + audioKey.replace("/", "\\")
                            };
                            String foundKey = null;
                            for (String k : audioVariants) {
                                Trace.i("mdd_sound_tryKey", k);
                                audioIs = getCachedMddResource(mdictInstance, k);
                                if (audioIs != null) {
                                    foundKey = k;
                                    break;
                                }
                            }
                            if (audioIs != null) {
                                Trace.i("mdd_sound_found", foundKey);
                            } else {
                                Trace.i("mdd_sound_notFound", audioKey);
                            }
                        } else if (currentDictionary instanceof MultiMdx) {
                            audioIs = lookupMultiMdxResourceByKey(audioKey);
                            if (audioIs != null) {
                                Trace.i("mdd_sound_found", audioKey);
                            } else {
                                Trace.i("mdd_sound_notFound", audioKey);
                            }
                        }

                        if (audioIs != null) {
                            File tempAudio = File.createTempFile("ankisound_", ".mp3", getCacheDir());
                            try (FileOutputStream fos = new FileOutputStream(tempAudio)) {
                                byte[] buf = new byte[4096];
                                int len;
                                while ((len = audioIs.read(buf)) != -1) {
                                    fos.write(buf, 0, len);
                                }
                            } finally {
                                try { audioIs.close(); } catch (Exception ignored) {}
                            }
                            PlayAudioManager.playWavFileExo(PopupActivity.this,
                                    tempAudio.getAbsolutePath(),
                                    Settings.getInstance(MyApplication.getContext()).get(Settings.PRONOUNCE_SPEED, 1.0f));
                        }
                    } catch (Exception e) {
                        Trace.i("mdd_sound_error", e.getMessage() != null ? e.getMessage() : "unknown");
                    }
                    return true;
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    Trace.i("webview_mdx_soul_url", url);
                    if (handleSoundUrl(url)) return true;
                    if(!url.contains(":///")) {
                        return true;
                    } else {
                        return super.shouldOverrideUrlLoading(view, url);
                    }
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    String urlStr = request.getUrl().toString();
                    Trace.i("webview_mdx_soul_request", urlStr);
                    if (handleSoundUrl(urlStr)) return true;
                    if(!urlStr.contains(":///")) {
                        return true;
                    } else {
                        return super.shouldOverrideUrlLoading(view, request);
                    }
                }

                @Override
                public void onLoadResource(WebView view, String url) {
                    Trace.i("webview_mdx_olr_url", url);
                    if(!url.contains(":///")) {
//                        view.stopLoading();
                    } else {
                        super.onLoadResource(view, url);
                    }
                }

                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    String urlStr = request.getUrl().toString();
                    Trace.i("mdd_sir_url", urlStr);

                    if (currentDictionary instanceof com.mmjang.ankihelper.data.dict.Mdict) {
                        // handle sound:// resource loads (e.g. <audio src="sound://...">)
                        if (urlStr.startsWith("sound://")) {
                            try {
                                com.cy.mdict.Mdict mdictInstance =
                                        ((com.mmjang.ankihelper.data.dict.Mdict) currentDictionary).getMDictInstance();
                                if (mdictInstance == null) return null;

                                String audioKey = urlStr.substring("sound://".length());
                                if (audioKey.startsWith("/")) audioKey = audioKey.substring(1);
                                String[] audioVariants = {
                                    audioKey,
                                    "\\" + audioKey,
                                    "/" + audioKey,
                                    audioKey.replace("/", "\\"),
                                    "\\" + audioKey.replace("/", "\\")
                                };
                                InputStream audioIs = null;
                                String foundKey = null;
                                for (String k : audioVariants) {
                                    Trace.i("mdd_sir_sound_tryKey", k);
                                    audioIs = getCachedMddResource(mdictInstance, k);
                                    if (audioIs != null) {
                                        foundKey = k;
                                        break;
                                    }
                                }
                                if (audioIs != null) {
                                    String mimeType = getMimeType(foundKey);
                                    Trace.i("mdd_sir_sound_found", foundKey + " mime=" + mimeType);
                                    return new WebResourceResponse(mimeType, null, audioIs);
                                }
                                Trace.i("mdd_sir_sound_notFound", audioKey);
                            } catch (Exception e) {
                                Trace.i("mdd_sir_sound_error", e.getMessage() != null ? e.getMessage() : "unknown");
                            }
                            return null;
                        }

                        if (urlStr.startsWith("file://")) {
                        try {
                            String path = request.getUrl().getPath();
                            String scheme = request.getUrl().getScheme();
                            Trace.i("mdd_sir_scheme", "" + scheme);
                            Trace.i("mdd_sir_path", "" + path);
                            if (path == null) return null;

                            com.mmjang.ankihelper.data.dict.Mdict mdictDict = (com.mmjang.ankihelper.data.dict.Mdict) currentDictionary;
                            com.cy.mdict.Mdict mdictInstance = mdictDict.getMDictInstance();
                            Trace.i("mdd_sir_mdict", "" + (mdictInstance != null));
                            Trace.i("mdd_sir_hasMdd", "" + (mdictInstance != null && mdictInstance.hasMdd()));
                            if (mdictInstance == null) return null;

                            String cacheDir = mCacheDir;
                            Trace.i("mdd_sir_cacheDir", cacheDir);

                            String resourceKey = null;
                            if (path.startsWith(cacheDir)) {
                                resourceKey = path.substring(cacheDir.length());
                                if (resourceKey.startsWith("/")) {
                                    resourceKey = resourceKey.substring(1);
                                }
                                Trace.i("mdd_sir_relPath", resourceKey);
                            }
                            if (TextUtils.isEmpty(resourceKey)) {
                                String p = request.getUrl().getPath();
                                if (p != null) {
                                    resourceKey = p.startsWith("/") ? p.substring(1) : p;
                                }
                                if (TextUtils.isEmpty(resourceKey)) {
                                    resourceKey = request.getUrl().getLastPathSegment();
                                }
                                Trace.i("mdd_sir_pathKey", resourceKey);
                            }
                            if (TextUtils.isEmpty(resourceKey)) return null;

                            resourceKey = Uri.decode(resourceKey);
                            Trace.i("mdd_sir_decodedKey", resourceKey);

                            // Try multiple key formats common in MDD files
                            InputStream is = null;
                            String[] keyVariants = {
                                resourceKey,
                                "\\" + resourceKey,
                                "/" + resourceKey,
                                resourceKey.replace("/", "\\"),
                                "\\" + resourceKey.replace("/", "\\")
                            };
                            String foundKey = null;
                            for (String key : keyVariants) {
                                Trace.i("mdd_sir_tryKey", key);
                                is = getCachedMddResource(mdictInstance, key);
                                if (is != null) {
                                    Trace.i("mdd_sir_found", key);
                                    foundKey = key;
                                    break;
                                }
                            }

                            if (is != null) {
                                String mimeType = getMimeType(resourceKey);
                                Trace.i("mdd_sir_mime", mimeType);
                                return new WebResourceResponse(mimeType, null, is);
                            }

                            // fallback: try dictionary's parent directory
                            try {
                                File dictFile = mdictInstance.f();
                                if (dictFile != null) {
                                    File resourceFile = new File(dictFile.getParentFile(), resourceKey);
                                    Trace.i("mdd_sir_fsTry", resourceFile.getAbsolutePath());
                                    if (resourceFile.exists()) {
                                        byte[] fileBytes = readAllBytes(new FileInputStream(resourceFile));
                                        String mimeType = getMimeType(resourceKey);
                                        Trace.i("mdd_sir_fsFound", resourceFile.getAbsolutePath());
                                        return new WebResourceResponse(mimeType, null, new ByteArrayInputStream(fileBytes));
                                    }
                                }
                            } catch (Exception ignored) {}

                            // fallback: try user-configured CSS/JS path
                            try {
                                String cssPath = mdictDict.getmCssUrl();
                                if (!TextUtils.isEmpty(cssPath)) {
                                    File cssFile = new File(cssPath);
                                    if (cssFile.exists() && cssFile.getName().equals(resourceKey)) {
                                        byte[] fileBytes = readAllBytes(new FileInputStream(cssFile));
                                        return new WebResourceResponse("text/css", null, new ByteArrayInputStream(fileBytes));
                                    }
                                }
                                String jsPath = mdictDict.getmJsUrl();
                                if (!TextUtils.isEmpty(jsPath)) {
                                    File jsFile = new File(jsPath);
                                    if (jsFile.exists() && jsFile.getName().equals(resourceKey)) {
                                        byte[] fileBytes = readAllBytes(new FileInputStream(jsFile));
                                        return new WebResourceResponse("application/javascript", null, new ByteArrayInputStream(fileBytes));
                                    }
                                }
                            } catch (Exception ignored) {}

                            Trace.i("mdd_sir_notFound", resourceKey);
                        } catch (Exception e) {
                            Trace.i("mdd_sir_error", e.getMessage() != null ? e.getMessage() : "unknown");
                        }
                    } // end file:// if
                    } // end Mdict if

                    if (currentDictionary instanceof MultiMdx) {
                        if (urlStr.startsWith("sound://")) {
                            try {
                                String audioKey = urlStr.substring("sound://".length());
                                if (audioKey.startsWith("/")) audioKey = audioKey.substring(1);
                                InputStream audioIs = lookupMultiMdxResourceByKey(audioKey);
                                if (audioIs != null) {
                                    String mimeType = getMimeType(audioKey);
                                    Trace.i("mdd_sir_sound_found", audioKey + " mime=" + mimeType);
                                    return new WebResourceResponse(mimeType, null, audioIs);
                                }
                                Trace.i("mdd_sir_sound_notFound", audioKey);
                            } catch (Exception e) {
                                Trace.i("mdd_sir_sound_error", e.getMessage() != null ? e.getMessage() : "unknown");
                            }
                            return null;
                        }

                        if (urlStr.startsWith("file://")) {
                            try {
                                String path = request.getUrl().getPath();
                                if (path == null) return null;
                                String cacheDir = mCacheDir;
                                String resourceKey = null;
                                if (path.startsWith(cacheDir)) {
                                    resourceKey = path.substring(cacheDir.length());
                                    if (resourceKey.startsWith("/")) resourceKey = resourceKey.substring(1);
                                }
                                if (TextUtils.isEmpty(resourceKey)) {
                                    String p = request.getUrl().getPath();
                                    if (p != null) {
                                        resourceKey = p.startsWith("/") ? p.substring(1) : p;
                                    }
                                    if (TextUtils.isEmpty(resourceKey)) {
                                        resourceKey = request.getUrl().getLastPathSegment();
                                    }
                                }
                                if (TextUtils.isEmpty(resourceKey)) return null;
                                resourceKey = Uri.decode(resourceKey);

                                InputStream is = lookupMultiMdxResourceByKey(resourceKey);
                                if (is != null) {
                                    String mimeType = getMimeType(resourceKey);
                                    Trace.i("mdd_sir_found", resourceKey);
                                    return new WebResourceResponse(mimeType, null, is);
                                }

                                // fallback: 尝试各成员词典的父目录和自定义 CSS/JS
                                MultiMdx multiMdx = (MultiMdx) currentDictionary;
                                for (int id : multiMdx.getMemberDictIds()) {
                                    MdictInformation info = ExternalDatabase.getInstance().getMdictInfoById(id);
                                    if (info == null) continue;
                                    String dictPath = info.getDictName();
                                    File dictFile = new File(dictPath);
                                    if (!dictFile.exists()) continue;
                                    // 尝试词典父目录
                                    File resourceFile = new File(dictFile.getParentFile(), resourceKey);
                                    if (resourceFile.exists()) {
                                        try {
                                            byte[] fileBytes = readAllBytes(new FileInputStream(resourceFile));
                                            String mimeType = getMimeType(resourceKey);
                                            Trace.i("mdd_sir_fsFound", resourceFile.getAbsolutePath());
                                            return new WebResourceResponse(mimeType, null, new ByteArrayInputStream(fileBytes));
                                        } catch (Exception ignored) {}
                                    }
                                    // 尝试自定义 CSS
                                    String cssPath = info.getDictCss();
                                    if (!TextUtils.isEmpty(cssPath)) {
                                        File cssFile = new File(cssPath);
                                        if (cssFile.exists() && cssFile.getName().equals(resourceKey)) {
                                            try {
                                                byte[] fileBytes = readAllBytes(new FileInputStream(cssFile));
                                                Trace.i("mdd_sir_fsFound", cssFile.getAbsolutePath());
                                                return new WebResourceResponse("text/css", null, new ByteArrayInputStream(fileBytes));
                                            } catch (Exception ignored) {}
                                        }
                                    }
                                    // 尝试自定义 JS
                                    String jsPath = info.getDictJs();
                                    if (!TextUtils.isEmpty(jsPath)) {
                                        File jsFile = new File(jsPath);
                                        if (jsFile.exists() && jsFile.getName().equals(resourceKey)) {
                                            try {
                                                byte[] fileBytes = readAllBytes(new FileInputStream(jsFile));
                                                Trace.i("mdd_sir_fsFound", jsFile.getAbsolutePath());
                                                return new WebResourceResponse("application/javascript", null, new ByteArrayInputStream(fileBytes));
                                            } catch (Exception ignored) {}
                                        }
                                    }
                                }
                                Trace.i("mdd_sir_notFound", resourceKey);
                            } catch (Exception e) {
                                Trace.i("mdd_sir_error", e.getMessage() != null ? e.getMessage() : "unknown");
                            }
                        }
                    }
                    return null;
                }
            });

            webViewDefinition.setActionSelectListener(
                    new ActionSelectListener() {
                        @Override
                        public void onClick(String title, String parentText, String selectText) {

                        }

                        @Override
                        public void onClick(String title, String selectText) {
                            if (title.equals(getResources().getString(R.string.str_read_aloud))) {
                                if (!TextUtils.isEmpty(selectText)) {
                                    final String readText = StringUtil.stripHtml(selectText);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            autoDetectSentencePronounceIndex();
                                            int pronounceIndex = pickedSentencePronouceLanguageIndex;
                                            PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(pronounceIndex);
                                            StopPlayingAll();
                                            if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_TTS) {
                                                playTts(readText, pronounceIndex);
                                            } else {
                                                String finalAudioUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readText, currentDictionary.getAudioUrl(), pickedSentencePronouceLanguageIndex);
                                                String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
                                                PlayAudioManager.playPronounceSound(PopupActivity.this, cacheAudioUrl);
                                            }
                                        }
                                    });
                                }
                                return;
                            }
                            if(!TextUtils.isEmpty(selectText)) {
                                if(def.hasElement(title)) {
                                    String refinedText = selectText;
                                    switch(title) {
                                        case Constant.DICT_FIELD_SENSE:
                                            refinedText = RegexUtil.colorizeSense(refinedText);
                                    }
                                    mdxEleSelectedMap.put(title, refinedText);
                                    if (title.contains(Constant.MDX_ADD_TAG)) {
                                        hasPlusItemBeenClicked = true;
                                        btnAddDefinition.callOnClick();
                                    } else
                                        ToastUtil.show(String.format("%s: %s", title, selectText.length()<=20?selectText:selectText.substring(0,20)+"..."));
                                } else if(title.equals(getResources().getString(R.string.str_share))) {
                                    LinearLayout mLayoutRoot;
                                    mLayoutRoot = new LinearLayout(view.getContext());
                                    //实例化分享窗口
                                    SharePopupWindow spw = new SharePopupWindow(PopupActivity.this, selectText);
                                    ;
                                    // 显示窗口
                                    spw.showAtLocation(mLayoutRoot, Gravity.BOTTOM, 0, 0);
                                }
                            }
                        }
                    }
            );
//            webViewDefinition.setOnTouchListener(new View.OnTouchListener() {
//                @Override
//                public boolean onTouch(View v, MotionEvent event) {
//                    switch (event.getAction()) {
//                        case MotionEvent.ACTION_DOWN:
//                            isClicked = true;
//                            break;
////                            case MotionEvent.ACTION_MOVE:
////                                isClicked = false;
////                                break;
//                        case MotionEvent.ACTION_UP:
//                            if (!isClicked) break;
//                            String word = acTextView.getText().toString();
//                            int lastPronounceLanguageIndex = Settings.getInstance(PopupActivity.this).getLastPronounceLanguage();
//                            PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);
//
//                            StopPlayingAll();
//                            mMediaProgress.setVisibility(View.VISIBLE);
//                            if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_TTS)
//                                playTts(word);
//                            else {
//                                String finalAudioUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, word, currentDictionary.getAudioUrl());
//                                String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
//                                PlayAudioManager.playPronounceSound(PopupActivity.this, cacheAudioUrl);
//                                Trace.i("speaks p", word);
//                            }
//                            isClicked = false;
//                            mMediaProgress.postDelayed(new Runnable() {
//                                @Override
//                                public void run() {
//                                    mMediaProgress.setVisibility(View.GONE);
//                                }
//                            }, 500);
//                    }
//                    return true;
//                }
//            });

//            String finalJsStr = "javascript:";
            WebChromeClient webChromeClient = new WebChromeClient();
/*            {
                @Override
                public void onProgressChanged(WebView view, int newProgress) {
                    super.onProgressChanged(view, newProgress);
                    if(newProgress == 100) {
                        view.evaluateJavascript(finalJsStr, new ValueCallback<String>() {
                            @Override public void onReceiveValue(String value) {//js与native交互的回调函数
                                Trace.i("popup","value=" + value);
                            }
                        });
                    }
                }
            };*/
            webViewDefinition.setWebChromeClient(webChromeClient);

        }

        if (def.getImageUrl() != null && !def.getImageUrl().isEmpty()) {
            Glide.with(this).
                    load(def.getImageUrl()).
                    diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                    override(800).
                    into(defImage);
            defImage.setVisibility(View.VISIBLE);
            defImage.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
//                    defImage.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
//                    if (defImage.getMeasuredHeight() > defImage.getMeasuredWidth()) {
                        int inHeight = ScreenUtils.dp2px(getApplicationContext(), 150);
                        int height;
                        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) defImage.getLayoutParams();
                        if (params.height == LinearLayout.LayoutParams.MATCH_PARENT) {
                            height = inHeight;
                        } else {
                            height = LinearLayout.LayoutParams.MATCH_PARENT;
                        }
                        defImage.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height));
                    }
//                }
            });

//            defImage.setOnClickListener(new View.OnClickListener() {
//                @Override
//                public void onClick(View v) {
//                    Drawable drawable = defImage.getDrawable();
//                    Intent intent = new Intent(Intent.ACTION_VIEW);
//                    intent.setDataAndType(FileUtils.getImageUri(getApplicationContext(), drawable), "image/*");
//                    startActivity(intent);
//                }
//            });
        }

        //play audio or video
        if(currentDictionary instanceof Mdict ||
            currentDictionary instanceof MultiMdx)
            textViewDefinition.setTextIsSelectable(true);
        else
            textViewDefinition.setTextIsSelectable(false);

        textViewDefinition.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {

                        StopPlayingAll();
                        if (!(currentDictionary instanceof Mdict ||
                                currentDictionary instanceof MultiMdx)) {
                            try {
                                String readContent =cleanKey(def, mdxEleSelectedMap,true); // = def.getExportElement("摘取例句").replaceAll("</?[\\w\\W].*?>", "");
                                String finalAudioUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, def.getAudioUrl());

                                int lastPronounceLanguageIndex = Settings.getInstance(MyApplication.getContext()).getLastPronounceLanguage();
                                PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);

                                // SOUND_SOURCE_ONLINE
                                if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_ONLINE) {
                                    if (finalAudioUrl.isEmpty())
                                        ToastUtil.show( R.string.play_no_audio);
                                        // mp4，缓存
                                    else if (def.getAudioSuffix().equals(Constant.MP4_SUFFIX)) {
                                        //在线媒体缓存
                                        String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
//                                        Trace.e("cacheAudioUrl", cacheAudioUrl);

                                        //移动mSufaceView
                                        LinearLayout ly = (LinearLayout) textViewDefinition.getParent();
                                        LinearLayout preLy = (LinearLayout) mSurfaceView.getParent();
                                        if (mVideoMediaPlayer == null) {
                                            ly.addView(mSurfaceView);
                                            initVideoMediaPlayer();
                                        } else {
                                            if (mSurfaceView != null) {
                                                if (mSurfaceView.getVisibility() == View.VISIBLE) {
                                                    if (!ly.equals(preLy)) {
                                                        preLy.removeView(mSurfaceView);
                                                        ly.addView(mSurfaceView);
                                                        initVideoMediaPlayer();
                                                    }
                                                } else if (mSurfaceView.getVisibility() == View.GONE) {
                                                    if (preLy != null) {
                                                        preLy.removeView(mSurfaceView);
                                                    }
                                                    ly.addView(mSurfaceView);
                                                    initVideoMediaPlayer();
                                                }
                                            }
                                        }

                                        mMediaProgress.setVisibility(View.VISIBLE);
                                        mVideoMediaPlayer.setDataSource(PopupActivity.this, Uri.parse(cacheAudioUrl));
                                        mVideoMediaPlayer.prepareAsync();
                                    }
                                    //mp3，不缓存
                                    else if (def.getAudioSuffix().equals(Constant.MP3_SUFFIX)) {
                                        // 隐藏mSurfaceView
                                        if (mSurfaceView != null && mSurfaceView.getVisibility() == View.VISIBLE)
                                            mSurfaceView.setVisibility(View.GONE);

                                        mMediaProgress.setVisibility(View.VISIBLE);
                                        PlayAudioManager.playPronounceSound(PopupActivity.this, finalAudioUrl);
                                        mMediaProgress.postDelayed(new Runnable() {
                                            @Override
                                            public void run() {
                                                mMediaProgress.setVisibility(View.GONE);
                                            }
                                        }, 500);
                                    }
                                }
                                // SOUND_SOURCE_TTS
                                else if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_TTS) {
                                    // 隐藏mSurfaceView
                                    if (mSurfaceView != null && mSurfaceView.getVisibility() == View.VISIBLE)
                                        mSurfaceView.setVisibility(View.GONE);

                                    mMediaProgress.setVisibility(View.VISIBLE);
                                    playTts(readContent, lastPronounceLanguageIndex);
                                    mMediaProgress.postDelayed(new Runnable() {
                                        @Override
                                        public void run() {
                                            mMediaProgress.setVisibility(View.GONE);
                                        }
                                    }, 500);
                                }
                                // SOUND_SOURCE_YOUDAO
                                // SOUND_SOURCE_EUDICT
                                // SOUND_SOURCE_BD
                                else if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_YOUDAO ||
                                        infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_EUDICT) {
//                                        infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_BD) {
                                    // 隐藏mSurfaceView
                                    if (mSurfaceView != null && mSurfaceView.getVisibility() == View.VISIBLE)
                                        mSurfaceView.setVisibility(View.GONE);

                                    mMediaProgress.setVisibility(View.VISIBLE);
                                    PlayAudioManager.playPronounceSound(PopupActivity.this, finalAudioUrl);
                                    mMediaProgress.postDelayed(new Runnable() {
                                        @Override
                                        public void run() {
                                            mMediaProgress.setVisibility(View.GONE);
                                        }
                                    }, 500);
                                }
                                currentDictionary.setAudioUrl(def.getAudioUrl());

                            } catch (IOException e) {
                                e.printStackTrace();
                                ToastUtil.show( e.getMessage());
                            } catch (IllegalStateException ise) {

                            } catch (Exception e) {

                            }
                        }
                        return true;
                    }
                }
        );
        textViewDefinition.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {

                        StopPlayingAll();
                        try {
                            // 点击释义区域：朗读单词的同时，把该卡片的释义保存到历史记录
                            String cardDef = extractDefinitionText(def);
                            if (!TextUtils.isEmpty(cardDef) && !TextUtils.isEmpty(mLastSearchedWord)) {
                                String dictName = currentDictionary != null ? currentDictionary.getDictionaryName() : "";
                                HistoryUtil.updateWordLookupDefinitionForce(mLastSearchedWord, cardDef, dictName);
                            }
                            String readContent = cleanKey(def, mdxEleSelectedMap);
                            Trace.i("speaks", readContent);
                            String finalAudioUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, def.getAudioUrl());

                            int lastPronounceLanguageIndex = Settings.getInstance(MyApplication.getContext()).getLastPronounceLanguage();
                            PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);

                            // SOUND_SOURCE_ONLINE
                            if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_ONLINE) {
                                if (finalAudioUrl.isEmpty())
                                    ToastUtil.show( R.string.play_no_audio);
                                    // mp4，缓存
                                else if (def.getAudioSuffix().equals(Constant.MP4_SUFFIX)) {
                                    //在线媒体缓存
                                    String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
//                                    Trace.e("cacheAudioUrl", cacheAudioUrl);

                                    //移动mSufaceView
                                    LinearLayout ly = (LinearLayout) textViewDefinition.getParent();
                                    LinearLayout preLy = (LinearLayout) mSurfaceView.getParent();
                                    if (mVideoMediaPlayer == null) {
                                        ly.addView(mSurfaceView);
                                        initVideoMediaPlayer();
                                    } else {
                                        if (mSurfaceView != null) {
                                            if (mSurfaceView.getVisibility() == View.VISIBLE) {
                                                if (!ly.equals(preLy)) {
                                                    preLy.removeView(mSurfaceView);
                                                    ly.addView(mSurfaceView);
                                                    initVideoMediaPlayer();
                                                }
                                            } else if (mSurfaceView.getVisibility() == View.GONE) {
                                                if (preLy != null) {
                                                    preLy.removeView(mSurfaceView);
                                                }
                                                ly.addView(mSurfaceView);
                                                initVideoMediaPlayer();

                                            }
                                        }
                                    }

                                    mMediaProgress.setVisibility(View.VISIBLE);
                                    mVideoMediaPlayer.setDataSource(PopupActivity.this, Uri.parse(cacheAudioUrl));
                                    mVideoMediaPlayer.prepareAsync();
                                }
                                //mp3，不缓存
                                else if (def.getAudioSuffix().equals(Constant.MP3_SUFFIX)) {
                                    // 隐藏mSurfaceView
                                    if (mSurfaceView != null && mSurfaceView.getVisibility() == View.VISIBLE)
                                        mSurfaceView.setVisibility(View.GONE);

                                    mMediaProgress.setVisibility(View.VISIBLE);
                                    PlayAudioManager.playPronounceSound(PopupActivity.this, finalAudioUrl);
                                    mMediaProgress.postDelayed(new Runnable() {
                                        @Override
                                        public void run() {
                                            mMediaProgress.setVisibility(View.GONE);
                                        }
                                    }, 500);
                                }
                            }
                            // SOUND_SOURCE_TTS
                            else if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_TTS) {
                                // 隐藏mSurfaceView
                                if (mSurfaceView != null && mSurfaceView.getVisibility() == View.VISIBLE)
                                    mSurfaceView.setVisibility(View.GONE);

                                mMediaProgress.setVisibility(View.VISIBLE);
                                playTts(readContent, lastPronounceLanguageIndex);
                                mMediaProgress.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        mMediaProgress.setVisibility(View.GONE);
                                    }
                                }, 500);
                            }
                            // SOUND_SOURCE_YOUDAO
                            // SOUND_SOURCE_EUDICT
                            // SOUND_SOURCE_BD
                            else if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_YOUDAO ||
                                    infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_EUDICT) {
//                                    infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_BD) {
                                // 隐藏mSurfaceView
                                if (mSurfaceView != null && mSurfaceView.getVisibility() == View.VISIBLE)
                                    mSurfaceView.setVisibility(View.GONE);

                                mMediaProgress.setVisibility(View.VISIBLE);
                                PlayAudioManager.playPronounceSound(PopupActivity.this, finalAudioUrl);
                                mMediaProgress.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        mMediaProgress.setVisibility(View.GONE);
                                    }
                                }, 500);
                            }
                            currentDictionary.setAudioUrl(def.getAudioUrl());

                        } catch (IOException e) {
                            e.printStackTrace();
                            ToastUtil.show( e.getMessage());
                        } catch (IllegalStateException ise) {

                        } catch(Exception e) {

                        }

                    }
                }
        );

        // mSurfaceView点击事件-播放视频
        mSurfaceView.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            StopPlayingAll();
                            String finalAudioUrl = currentDictionary.getAudioUrl();
                            String cacheAudioUrl = getCacheAudioUrl(finalAudioUrl);
                            mMediaProgress.setVisibility(View.VISIBLE);
                            mSurfaceView.setVisibility(View.VISIBLE);
                            mVideoMediaPlayer.setDataSource(PopupActivity.this, Uri.parse(cacheAudioUrl));
                            mVideoMediaPlayer.prepareAsync();
                        } catch (IOException e) {
                            e.printStackTrace();
                            ToastUtil.show( e.getMessage());
                        } catch (IllegalStateException e) {

                        }
                    }
                }
        );


        //set custom action for the textView
        makeTextViewSelectAndSearch(textViewDefinition);
        //holder.itemView.setAnimation(AnimationUtils.loadAnimation(mActivity, android.R.anim.fade_in));
        //holder.textViewDefinition.setTextColor(Color.BLACK);
        btnAddDefinition.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        //vibarate(Constant.VIBRATE_DURATION);
                        //before add, check if this note is already added by check the attached tag
                        try {
                            int currentNoteModeIndex = settings.get(Settings.NOTE_MODE, 0);
                            switch (Constant.NoteMode.values()[currentNoteModeIndex]) {
                                case NEW_MODE:
                                    mUpdateAction = MODE_CREATE;
                                    mUpdateNoteId = 0L;
                                    break;
                                case REPLACE_MODE:
                                    mUpdateAction = MODE_REPLACE;
                                    mUpdateNoteId = mPreNoteId;
                                    break;
                                case APPEND_MODE:
                                    mUpdateAction = MODE_APPEND;
                                    mUpdateNoteId = mPreNoteId;
                                    break;
                            }

                            AnkiDroidHelper mAnkiDroid = MyApplication.getAnkiDroid();
                            Long noteIdAdded = hasPlusItemBeenClicked ? null : (Long) btnAddDefinition.getTag(R.id.TAG_NOTE_ID);
                            hasPlusItemBeenClicked = false;

                            if (noteIdAdded != null) {
                                if (mUpdateNoteId == 0) {
                                    if (Utils.deleteNote(PopupActivity.this, noteIdAdded.longValue())) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                                            btnAddDefinition.setBackground(ContextCompat.getDrawable(
                                                    PopupActivity.this,
                                                    Utils.getResIdFromAttribute(PopupActivity.this, R.attr.icon_add)));
                                        }
                                        btnAddDefinition.setTag(R.id.TAG_NOTE_ID, null);
                                        mPreNoteId = mUpdateNoteId;
                                        ToastUtil.show( R.string.str_cancel_note_add);

                                    } else {
                                        ToastUtil.show( R.string.error_note_cancel);
                                    }
                                } else {
                                    ToastUtil.show( R.string.str_not_cancelable_append_mode);
                                }
                                return;
                            }
                            ///////////////////////////////////


                            //save css
                            if (def.getCssUrl() != null && !def.getCssUrl().isEmpty()) {
                                String saveFile = settings.getAnkiDroidDir() + def.getCssName();
                                if((currentDictionary instanceof Mdict || currentDictionary instanceof MultiMdx) && !FileUtils.isFileExists(saveFile)) {
                                    try (InputStream is = new FileInputStream(def.getCssUrl());
                                         FileOutputStream fos = new FileOutputStream(saveFile)) {
                                        byte[] buffer = new byte[1024];
                                        int byteCount=0;
                                        while((byteCount=is.read(buffer))!=-1) {
                                            fos.write(buffer, 0, byteCount);
                                        }
                                        fos.flush();
                                    } catch (Exception e) {
                                        e.printStackTrace();
                                    }
                                }
                            }

                            //save js
                            if (def.getJsUrl() != null && !def.getJsUrl().isEmpty()) {
                                String saveFile = settings.getAnkiDroidDir() + def.getJsName();
                                if((currentDictionary instanceof Mdict || currentDictionary instanceof MultiMdx) && !FileUtils.isFileExists(saveFile)) {
                                    try (InputStream is = new FileInputStream(def.getJsUrl());
                                         FileOutputStream fos = new FileOutputStream(saveFile)) {
                                        byte[] buffer = new byte[1024];
                                        int byteCount=0;
                                        while((byteCount=is.read(buffer))!=-1) {
                                            fos.write(buffer, 0, byteCount);
                                        }
                                        fos.flush();
                                    } catch (Exception e) {
                                        e.printStackTrace();
                                    }
                                }
                            }

                            //save image
                            if (def.getImageUrl() != null && !def.getImageUrl().isEmpty()) {
                                if (defImage.getDrawable() != null) {
                                    BitmapDrawable drawable = (BitmapDrawable) defImage.getDrawable();
                                    Bitmap bm = drawable.getBitmap();
                                    try {
                                        File root = new File(settings.getAnkiDroidDir());
                                        if (!root.exists()) {
                                            root.mkdirs();
                                        }
                                        File sdImageMainDirectory = new File(root, def.getImageName());
                                        try (OutputStream fOut = new FileOutputStream(sdImageMainDirectory)) {
                                            bm.compress(Bitmap.CompressFormat.PNG, 100, fOut);
                                            fOut.flush();
                                        }
                                    } catch (Exception e) {
                                        e.printStackTrace();
                                    }
                                }
                            }


                            // mp3 下载 start

                            //end

//                            String[] sharedExportElements = Constant.getSharedExportElements();
                            String[] exportFields = new String[currentOutputPlan.getFieldsMap().size()];
                            int i = 0;
//                            Map<String, String> map = currentOutputPlan.getFieldsMap();
                            for (String exportedFieldKeys : currentOutputPlan.getFieldsMap().values()) {
                                ComplexElement ce = new ComplexElement(exportedFieldKeys);
                                if(mUpdateNoteId > 0 && mUpdateAction.equals(MODE_APPEND))
                                    exportedFieldKeys = ce.getElementAppending();
                                else
                                    exportedFieldKeys = ce.getElementNormal();
                                Trace.i("exported", String.valueOf(exportedFieldKeys));

                                String[] exportedFieldKeyArr = exportedFieldKeys.split(MultiSpinner.DELIMITER);
                                int keyArrLength = exportedFieldKeyArr.length;
                                exportFields[i] = "";
                                for(String exportedFieldKey : exportedFieldKeyArr) {
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_EMPTY)) {
//                                        exportFields[i] += "";

                                        continue;
                                    }

                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED)) {
                                        String text = getNormalSentence(bigBangLayout.getLines());
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }

                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_BOLD)) {
                                        String text = getBoldSentence(bigBangLayout.getLines());
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_CLOZE_DELETION)) {
                                        String text = getBlankSentence(bigBangLayout.getLines(), true);
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_CLOZE_DELETION_C1)) {
                                        String text = getBlankSentence(bigBangLayout.getLines(), false);
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_NOTE)) {
                                        String text = mNoteEditedByUser;
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_URL)) {
                                        String text = mUrl;
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_FULL_DEFINITIONS)) {
                                        String text = Utils.getAllHtmlFromDefinitionList(mDefinitionList);
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_TRANSLATION)) {
                                        String text = mEditTextTranslation.getText().toString().replace("\n", "<br/>");
                                        exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_ONLINE_LINK)) {
                                        currentDictionary.setAudioUrl(def.getAudioUrl());
                                        String readContent = cleanKey(def, mdxEleSelectedMap);
                                        String tempUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, currentDictionary.getAudioUrl());

                                        if(!TextUtils.isEmpty(tempUrl)) {
                                            exportFields[i] += keyArrLength > 1 ? renderText(tempUrl, exportedFieldKey, currentDictionary) : tempUrl;
                                        } else if (!readContent.isEmpty()) {
                                            exportFields[i] += getTtsTag(readContent);
                                        }

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_ONLINE_VIDEOTAG)
//                                            || exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_ONLINE_AUDIOTAG)
//                                            || exportedFieldKey.equals(Constant.DICT_FIELD_COMPLEX_ONLINE)
                                    ) {
                                        currentDictionary.setAudioUrl(def.getAudioUrl());
                                        String readContent = cleanKey(def, mdxEleSelectedMap);
//                                        final int lastPronounceLanguageIndex = settings.getLastPronounceLanguage();
//                                        PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);
//                                        String TPL_HTML_MEDIA_TAG;
//                                        if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_ONLINE && def.getAudioSuffix().equals(Constant.MP4_SUFFIX)) {
//                                            TPL_HTML_MEDIA_TAG = Constant.TPL_HTML_VIDEO_TAG;
//                                        } else {
//                                            TPL_HTML_MEDIA_TAG = Constant.TPL_HTML_AUDIO_TAG;
//                                        }
//                                        final String finalMediaUrlOnline = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, currentDictionary.getAudioUrl());
//
////                                        if (exportFields.equals(Constant.DICT_FIELD_KEY_DAV_ONLINE_VIDEOTAG))
//                                        if (!finalMediaUrlOnline.isEmpty()) {
//                                            exportFields[i] += String.format(TPL_HTML_MEDIA_TAG, finalMediaUrlOnline);
//                                        }
                                        final String finalMediaUrlOnline = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, currentDictionary.getAudioUrl());
                                        if (!TextUtils.isEmpty(finalMediaUrlOnline)) {
                                            exportFields[i] += renderText(finalMediaUrlOnline, exportedFieldKey, currentDictionary);
                                        }


//                                            //Constant.DICT_FIELD_COMPLEX_ONLINE
//                                        else if (exportedFieldKey.equals(Constant.DICT_FIELD_COMPLEX_ONLINE)) {
//                                            exportFields[i] += def.getExportElement(Constant.DICT_FIELD_COMPLEX_ONLINE).
//                                                    replace(Constant._TPL_HTML_NOTE_TAG_LOCATION_,
//                                                            String.format(Constant.TPL_HTML_NOTE_TAG, mNoteEditedByUser)).
//                                                    replace(Constant._TPL_HTML_MEDIA_TAG_LOCATION_,
//                                                            String.format(TPL_HTML_MEDIA_TAG, finalMediaUrlOnline));
//                                        }

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_ONLINE_SOUNDTAG)) {
                                        currentDictionary.setAudioUrl(def.getAudioUrl());
                                        String readContent = cleanKey(def, mdxEleSelectedMap);
                                        final String finalMediaUrlOnline = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, currentDictionary.getAudioUrl());
                                        if (!finalMediaUrlOnline.isEmpty()) {
                                            exportFields[i] += PlayAudioManager.getSoundTag(PopupActivity.this, finalMediaUrlOnline);
                                        } else if (!readContent.isEmpty()) {
                                            exportFields[i] += getTtsTag(readContent);
                                        }
                                        continue;
                                    }

                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_TTS_SOUNDTAG)) {
                                        String readContent = cleanKey(def, mdxEleSelectedMap);
                                        if (!readContent.isEmpty()) {
                                            exportFields[i] += getTtsTag(readContent);
                                        }

                                        continue;
                                    }

                                    // Download mp3, mp4 files at all and save offline-audio in mobile.
                                    //下载字段11"🔊|🎞💾▶️" 和 "苹果专用下载字段12 🔊|🎞💾▶️ (Needs Field: Remarks)"
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_LINK) ||
//                                            exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_AUDIOTAG) ||
                                            exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_VIDEOTAG) ||
                                            exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_SOUNDTAG)
//                                            || exportedFieldKey.equals(Constant.DICT_FIELD_COMPLEX_OFFLINE)
                                    ) {

                                        currentDictionary.setAudioUrl(def.getAudioUrl());

                                        String readContent = cleanKey(def, mdxEleSelectedMap);

                                        final int lastPronounceLanguageIndex = settings.getLastPronounceLanguage();
                                        PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(lastPronounceLanguageIndex);

                                        String SavedAudioOrVideoFileName;
//                                        String TPL_HTML_MEDIA_TAG;
                                        if (infor.getSoundSourceType() == PronounceManager.SOUND_SOURCE_ONLINE && def.getAudioSuffix().equals(Constant.MP4_SUFFIX)) {
                                            SavedAudioOrVideoFileName = def.getAudioName() + Constant.MP4_SUFFIX;
//                                            TPL_HTML_MEDIA_TAG = Constant.TPL_HTML_VIDEO_TAG;
                                        } else {
                                            SavedAudioOrVideoFileName = def.getAudioName() + Constant.MP3_SUFFIX;
//                                            TPL_HTML_MEDIA_TAG = Constant.TPL_HTML_AUDIO_TAG;
                                        }

                                        final String finalMediaUrlOnline = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, currentDictionary.getAudioUrl());
                                        final Request request = new Request(finalMediaUrlOnline, settings.getAnkiDroidDir() + SavedAudioOrVideoFileName);

                                        //判断媒体是否有缓存，有则改名
                                        if (mProxy.isCached(finalMediaUrlOnline)) {
                                            File file = new File(URI.create(mProxy.getProxyUrl(finalMediaUrlOnline)));
                                            String.valueOf(file.renameTo(new File(settings.getAnkiDroidDir() + SavedAudioOrVideoFileName)));
                                            ToastUtil.show( R.string.downlaod_completed);
                                        }
                                        //在线语音下载
                                        else if (!finalMediaUrlOnline.isEmpty() && !infor.isSoundSourceType(PronounceManager.SOUND_SOURCE_TTS)) {
                                            Trace.i("url", "download");
                                            download(request, settings.getAnkiDroidDir() + SavedAudioOrVideoFileName);
                                        }

                                        //tts语音下载
                                        if (infor.isSoundSourceType(PronounceManager.SOUND_SOURCE_TTS)) {
                                            File f = new File(settings.getAnkiDroidDir() + SavedAudioOrVideoFileName);
                                            if (!f.exists()) {
                                                restoreTtsVoice(readContent, f.getPath());
                                                ToastUtil.show( R.string.downlaod_completed);
                                            }
                                        }

                                        //音频字段
                                        //url，无tag
                                        if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_LINK)) {
                                            exportFields[i] += keyArrLength > 1 ? renderText(SavedAudioOrVideoFileName, exportedFieldKey, currentDictionary) : SavedAudioOrVideoFileName;
//                                            exportFields[i] += SavedAudioOrVideoFileName;
                                        }
//                                        //"全audio tag
//                                        else if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_AUDIOTAG)) {
//                                            exportFields[i] += renderText(SavedAudioOrVideoFileName, exportedFieldKey);
//                                        }
                                        //"全video tag
                                        else if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_VIDEOTAG)) {
//                                            exportFields[i] += String.format(TPL_HTML_MEDIA_TAG, SavedAudioOrVideoFileName);
                                            exportFields[i] += renderText(SavedAudioOrVideoFileName, exportedFieldKey, currentDictionary);
                                        }
                                        //"全sound tag，苹果专用下载字段 Remarks字段"
                                        else if (exportedFieldKey.equals(Constant.DICT_FIELD_KEY_DAV_OFFLINE_SOUNDTAG)) {
                                            exportFields[i] += PlayAudioManager.getSoundTag(PopupActivity.this, SavedAudioOrVideoFileName);
                                        }
//                                        //Constant.DICT_FIELD_COMPLEX_OFFLINE
//                                        else if (exportedFieldKey.equals(Constant.DICT_FIELD_COMPLEX_OFFLINE)) {
//                                            exportFields[i] += def.getExportElement(Constant.DICT_FIELD_COMPLEX_OFFLINE).
//                                                    replace(Constant._TPL_HTML_NOTE_TAG_LOCATION_,
//                                                            String.format(Constant.TPL_HTML_NOTE_TAG, mNoteEditedByUser)).
//                                                    replace(Constant._TPL_HTML_MEDIA_TAG_LOCATION_,
//                                                            String.format(TPL_HTML_MEDIA_TAG, SavedAudioOrVideoFileName));
//                                        }

                                        continue;
                                    }

                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_ONLINE_LINK)) {
                                        String readContent = StringUtil.htmlTagFilter(mTextToProcess);
                                        String tempUrl = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, PlayAudioManager.YOUDAO_AUDIO, pickedSentencePronouceLanguageIndex);
                                        if (!TextUtils.isEmpty(tempUrl)) {
                                            exportFields[i] += keyArrLength > 1 ? renderText(tempUrl, exportedFieldKey, currentDictionary) : tempUrl;
                                        } else if (!readContent.isEmpty()) {
                                            exportFields[i] += getTtsTag(readContent);
                                        }
//                                        exportFields[i] += !tempUrl.isEmpty() ? tempUrl : "";

                                        continue;
                                    }
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_ONLINE_SOUNDTAG)
//                                    || exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_ONLINE_AUDIOTAG)
                                    ) {
                                        String readContent = StringUtil.htmlTagFilter(mTextToProcess);
                                        final String finalMediaUrlOnline = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, readContent, PlayAudioManager.YOUDAO_AUDIO, pickedSentencePronouceLanguageIndex);
                                        if (!finalMediaUrlOnline.isEmpty()) {
//                                            if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_ONLINE_AUDIOTAG)) {
//                                                exportFields[i] += renderText(finalMediaUrlOnline, exportedFieldKey);
//                                            }
//                                            else if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_ONLINE_SOUNDTAG)) {
                                                exportFields[i] += PlayAudioManager.getSoundTag(PopupActivity.this, finalMediaUrlOnline);
//                                            }
                                        } else if (!readContent.isEmpty()) {
                                            exportFields[i] += getTtsTag(readContent);
                                        }

                                        continue;
                                    }

                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_LINK) ||
//                                            exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_AUDIOTAG) ||
                                            exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_SOUNDTAG)) {
                                        String text = StringUtil.htmlTagFilter(mTextToProcess);
                                        PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(pickedSentencePronouceLanguageIndex);
                                        String SavedAudioFileName = def.getAudioName() + "_" + Utils.getMd5HexString(text) + Constant.MP3_SUFFIX;
                                        final String finalMediaUrlOnline = PlayAudioManager.getSoundUrlOnline(PopupActivity.this, text, PlayAudioManager.YOUDAO_AUDIO, pickedSentencePronouceLanguageIndex);
                                        final Request request = new Request(finalMediaUrlOnline, settings.getAnkiDroidDir() + SavedAudioFileName);

                                        if (!finalMediaUrlOnline.isEmpty() && !infor.isSoundSourceType(PronounceManager.SOUND_SOURCE_TTS)) {
                                            Trace.i("url", "download");
                                            download(request, settings.getAnkiDroidDir() + SavedAudioFileName);
                                        }

                                        //tts语音下载
                                        if (infor.isSoundSourceType(PronounceManager.SOUND_SOURCE_TTS)) {
                                            File f = new File(settings.getAnkiDroidDir() + SavedAudioFileName);
                                            if (!f.exists()) {
                                                restoreTtsVoice(Settings.ACTION_LONGCLICK, text, f.getPath());
                                                ToastUtil.show( R.string.downlaod_completed);
                                            }
                                        }

                                        //音频字段
                                        //uri，无tag
                                        if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_LINK)) {
                                            exportFields[i] += keyArrLength > 1 ? renderText(SavedAudioFileName, exportedFieldKey, currentDictionary) : SavedAudioFileName;
//                                            exportFields[i] += SavedAudioFileName;
                                        }
//                                        else if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_AUDIOTAG)) {
//                                            exportFields[i] += renderText(SavedAudioFileName, exportedFieldKey);
//                                        }
                                        //"全sound tag，苹果专用下载字段 Remarks字段"
                                        else if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_DAV_OFFLINE_SOUNDTAG)) {
                                            exportFields[i] += PlayAudioManager.getSoundTag(PopupActivity.this, SavedAudioFileName);
                                        }


                                        continue;
                                    }

                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_SENTENCE_PICKED_TTS_SOUNDTAG)) {
                                        String readContent = StringUtil.htmlTagFilter(mTextToProcess);
                                        if (!readContent.isEmpty()) {
                                            exportFields[i] += getTtsTag(readContent);
                                        }

                                        continue;
                                    }

                                    // MDD🔊 字段：将本次导出中找到的 MDD 音频以 [sound:xxx] 格式写入该字段，
                                    // 让 Anki 能正确追踪媒体文件，不会标记为 unused
                                    if (exportedFieldKey.equals(Constant.DICT_FIELD_MDD_AUDIO)) {
                                        if (!mMddAudioCollector.isEmpty()) {
                                            StringBuilder sb = new StringBuilder();
                                            for (String name : mMddAudioCollector) {
                                                sb.append("[sound:").append(name).append("]");
                                            }
                                            String audioTags = sb.toString();
                                            exportFields[i] += keyArrLength > 1 ? renderText(audioTags, exportedFieldKey, currentDictionary) : audioTags;
                                        }
                                        continue;
                                    }

                                    //其他字段
                                    if (def.hasElement(exportedFieldKey)) {
                                        //Constant.DICT_FIELD_DEFINITION 释义
//                                        if (exportedFieldKey.equals(Constant.DICT_FIELD_DEFINITION)) {
//                                            //                                                int min = 0;
//                                            //                                                int max = textViewDefinition.getText().length();
//                                            //                                                if (textViewDefinition.isFocused()) {
//                                            //                                                    final int selStart = textViewDefinition.getSelectionStart();
//                                            //                                                    final int selEnd = textViewDefinition.getSelectionEnd();
//                                            //
//                                            //                                                    min = Math.max(0, Math.min(selStart, selEnd));
//                                            //                                                    max = Math.max(0, Math.max(selStart, selEnd));
//                                            //
//                                            //                                                    exportFields[i] += textViewDefinition.getText().subSequence(min, max).toString();
//                                            //                                                } else {
//                                            //                                                    exportFields[i] += def.getExportElement(exportedFieldKey);
//                                            //                                                }
//                                            //                                            }
//                                            if(currentDictionary instanceof Mdict && !TextUtils.isEmpty(selectedTextMdx)) {
//                                                exportFields[i] += keyArrLength > 1 ? renderText(selectedTextMdx, exportedFieldKey, currentDictionary) : selectedTextMdx;
//                                                selectedTextMdx = "";
//                                            }
//                                            // Perform your definition lookup with the selected text
//                                            else {
//                                                String text = def.getExportElement(exportedFieldKey);
//                                                exportFields[i] += keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;
//                                            }
//                                        }
                                        String text = mdxEleSelectedMap.get(exportedFieldKey);
                                        if(!TextUtils.isEmpty(text)) {
                                            if(exportedFieldKey.contains(Constant.MDX_ADD_TAG)) {
                                                // 补全资源引用：从完整释义中提取<link>标签补到选中文本前，
                                                // 确保 processMddContentForAnki 能发现并处理 MDD 资源
                                                if (currentDictionary instanceof Mdict || currentDictionary instanceof MultiMdx) {
                                                    String fullDef = def.getExportElement(exportedFieldKey);
                                                    if (fullDef != null && fullDef.contains("<link")) {
                                                        StringBuilder pre = new StringBuilder();
                                                        int idx = 0;
                                                        while (true) {
                                                            int start = fullDef.indexOf("<link", idx);
                                                            if (start < 0) break;
                                                            int end = fullDef.indexOf(">", start);
                                                            if (end < 0) break;
                                                            String linkTag = fullDef.substring(start, end + 1);
                                                            if (!text.contains(linkTag)) {
                                                                pre.append(linkTag);
                                                            }
                                                            idx = end + 1;
                                                        }
                                                        if (pre.length() > 0) {
                                                            text = pre.toString() + "\n" + text;
                                                        }
                                                    }
                                                }
                                                if (currentDictionary instanceof Mdict) {
                                                    com.cy.mdict.Mdict mdictInstance =
                                                            ((com.mmjang.ankihelper.data.dict.Mdict) currentDictionary).getMDictInstance();
                                                    if (mdictInstance != null) {
                                                        text = processMddContentForAnki(text, mdictInstance);
                                                    }
                                                } else if (currentDictionary instanceof MultiMdx) {
                                                    for (int __id : ((MultiMdx) currentDictionary).getMemberDictIds()) {
                                                        com.cy.mdict.Mdict __mi = getCachedMdictInstance(__id);
                                                        if (__mi != null) {
                                                            text = processMddContentForAnki(text, __mi);
                                                        }
                                                    }
                                                }
                                            }
                                            String chunk = keyArrLength > 1 ? renderText(text, exportedFieldKey, currentDictionary) : text;
                                            if(exportedFieldKey.contains(Constant.MDX_ADD_TAG) && (currentDictionary instanceof Mdict || currentDictionary instanceof MultiMdx)) {
                                                chunk = wrapMdxContentInShadowDom(chunk, def.getDisplayHtml());
                                            }
                                            exportFields[i] += chunk;
                                        }
                                        else if(keyArrLength> 1) {
                                            text = def.getExportElement(exportedFieldKey);
                                            text = convertAiContentToHtmlIfNeeded(text, exportedFieldKey);
                                            if(exportedFieldKey.contains(Constant.MDX_ADD_TAG)) {
                                                if (currentDictionary instanceof Mdict) {
                                                    com.cy.mdict.Mdict mdictInstance =
                                                            ((com.mmjang.ankihelper.data.dict.Mdict) currentDictionary).getMDictInstance();
                                                    if (mdictInstance != null) {
                                                        text = processMddContentForAnki(text, mdictInstance);
                                                    }
                                                } else if (currentDictionary instanceof MultiMdx) {
                                                    for (int __id : ((MultiMdx) currentDictionary).getMemberDictIds()) {
                                                        com.cy.mdict.Mdict __mi = getCachedMdictInstance(__id);
                                                        if (__mi != null) {
                                                            text = processMddContentForAnki(text, __mi);
                                                        }
                                                    }
                                                }
                                            }
                                            String chunk;
                                            if (currentDictionary instanceof AIDict) {
                                                chunk = text; // AI 内容始终为 markdown，不需要包裹 div
                                            } else {
                                                chunk = renderText(text, exportedFieldKey, currentDictionary);
                                            }
                                            if(exportedFieldKey.contains(Constant.MDX_ADD_TAG) && (currentDictionary instanceof Mdict || currentDictionary instanceof MultiMdx)) {
                                                chunk = wrapMdxContentInShadowDom(chunk, def.getDisplayHtml());
                                            }
                                            exportFields[i] += chunk;
                                        } else {
                                            text = def.getExportElement(exportedFieldKey);
                                            text = convertAiContentToHtmlIfNeeded(text, exportedFieldKey);
                                            if(exportedFieldKey.contains(Constant.MDX_ADD_TAG)) {
                                                if (currentDictionary instanceof Mdict) {
                                                    com.cy.mdict.Mdict mdictInstance =
                                                            ((com.mmjang.ankihelper.data.dict.Mdict) currentDictionary).getMDictInstance();
                                                    if (mdictInstance != null) {
                                                        text = processMddContentForAnki(text, mdictInstance);
                                                    }
                                                } else if (currentDictionary instanceof MultiMdx) {
                                                    for (int __id : ((MultiMdx) currentDictionary).getMemberDictIds()) {
                                                        com.cy.mdict.Mdict __mi = getCachedMdictInstance(__id);
                                                        if (__mi != null) {
                                                            text = processMddContentForAnki(text, __mi);
                                                        }
                                                    }
                                                }
                                            }
                                            if(exportedFieldKey.contains(Constant.MDX_ADD_TAG) && (currentDictionary instanceof Mdict || currentDictionary instanceof MultiMdx)) {
                                                text = wrapMdxContentInShadowDom(text, def.getDisplayHtml());
                                            }
                                            exportFields[i] += text.replaceAll("\\s{2,}", " ");
                                        }

                                        continue;
                                    }
//                                    exportFields[i] += "";
                                }
                                if(keyArrLength > 1 &&
                                        !StringUtils.isEmpty(exportFields[i]) &&
                                        !(currentDictionary instanceof AIDict)) {
                                    exportFields[i] = "<div class=\"anki-export-block complex\">" + exportFields[i] + "</div>";
                                }
                                i++;
                            }

                            mdxEleSelectedMap.clear();
                            mMddAudioCollector.clear();

                            if (mUpdateNoteId == 0) {
                                /////////////////
                                long deckId = currentOutputPlan.getOutputDeckId();
                                long modelId = currentOutputPlan.getOutputModelId();
                                Trace.i("popup_mTagEditedByUser", mTagEditedByUser.toString());
                                Long result = mAnkiDroid.getApi().addNote(modelId, deckId, exportFields, mTagEditedByUser);

                                if (result != null) {
                                    ToastUtil.show( R.string.str_added);
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                                        btnAddDefinition.setBackground(ContextCompat.getDrawable(
                                                PopupActivity.this, Utils.getResIdFromAttribute(PopupActivity.this, R.attr.icon_add_done)));
                                    }
//                                    clearBigbangSelection();
                                    mNoteEditedByUser = "";
                                    //attach the noteid to the button
                                    btnAddDefinition.setTag(R.id.TAG_NOTE_ID, result);
                                    mPreNoteId = result;
                                    //if there is a note id field in the model, update the note
                                    int count = 0;
                                    for (String field : currentOutputPlan.getFieldsMap().keySet()) {
                                        if (field.replace(" ", "").toLowerCase().equals(MODE_NOTEID)) {
                                            exportFields[count] = result.toString();
                                            boolean success = mAnkiDroid.getApi().updateNoteFields(
                                                    result.longValue(),
                                                    exportFields
                                            );
                                            if (!success) {
                                                ToastUtil.show( R.string.str_error_noteid);
                                            }
                                            break;
                                        }
                                        count++;
                                    }
                                    //save note add
                                    HistoryUtil.saveNoteAdd("", getBoldSentence(bigBangLayout.getLines()),
                                            currentDictionary.getDictionaryName(),
                                            extractDefinitionText(def),
                                            mTranslatedResult,
                                            mNoteEditedByUser,
                                            mTagEditedByUser.toString()
                                    );
                                } else {
                                    ToastUtil.show( R.string.str_failed_add);
                                }
                            } else {//there's note id, so we need to retrieve note first
                                NoteInfo note = mAnkiDroid.getApi().getNote(mUpdateNoteId);
                                String[] original = note.getFields();
                                Set<String> tags = note.getTags();
//                                if (original == null || original.length != exportFields.length) {
                                if (original == null) {
                                    ToastUtil.show( R.string.str_error_notetype_noncompatible);
                                    return;
                                }

                                String[] exportFieldsCurrentPlan = mAnkiDroid.getApi().getFieldList(currentOutputPlan.getOutputModelId());
                                String[] exportFieldsUpdateNote = mAnkiDroid.getApi().getFieldList(note.getMid());
                                String[] temp = new String[exportFieldsUpdateNote.length];
                                String[] finalExportFields = exportFields;
                                IntStream.range(0, exportFieldsUpdateNote.length)
                                        .forEach(ii -> {
                                            boolean assigned = false;
                                            for (int jj = 0; jj < exportFieldsCurrentPlan.length; jj++) {
                                                if (exportFieldsUpdateNote[ii].equals(exportFieldsCurrentPlan[jj])) {
                                                    temp[ii] = finalExportFields[jj];
                                                    assigned = true;
                                                    break;
                                                }
                                            }
                                            if (!assigned) {
                                                temp[ii] = "";
                                            }
                                        });
                                exportFields = temp;

                                if (mUpdateAction != null && mUpdateAction.equals(MODE_REPLACE)) {
                                    //replace
                                    for (int j = 0; j < original.length; j++) {
                                        if (exportFields[j].isEmpty()) {
                                            assert exportFieldsCurrentPlan != null;
                                            if (!exportFieldsCurrentPlan[j].equals("Remarks")) {
                                                exportFields[j] = original[j];
                                            }
                                        }
                                    }

                                } else {
                                    //append
                                    for (int j = 0; j < original.length; j++) {
//                                        if (original[j].trim().isEmpty() || exportFields[j].trim().isEmpty()) {
//                                            exportFields[j] = original[j] + exportFields[j];
//                                        } else {
//                                            exportFields[j] = original[j] + "<br/>" + exportFields[j];
//                                        }
                                        exportFields[j] = original[j] + exportFields[j];
                                    }
                                }
                                //we need to check the tag used by user is already in the tags, if not, add it
                                tags.addAll(mTagEditedByUser);
                                boolean success = mAnkiDroid.getApi().updateNoteFields(mUpdateNoteId, exportFields);
                                boolean successTag = mAnkiDroid.getApi().updateNoteTags(mUpdateNoteId, tags);
                                if (success && successTag) {
                                    ToastUtil.show( R.string.str_note_updated);
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                                        btnAddDefinition.setBackground(ContextCompat.getDrawable(
                                                PopupActivity.this, Utils.getResIdFromAttribute(PopupActivity.this, R.attr.icon_add_done)));
                                    }
                                    //btnAddDefinition.setEnabled(false);
                                } else {
                                    ToastUtil.show( R.string.str_error_note_update);
                                }
                            }
                            if (settings.getAutoCancelPopupQ()) {
                                if (fetch == null) {
                                    finish();
                                } else {
                                    if (!isFetchDownloading) {
                                        finish();
                                    }
                                }
                            }
                        } catch (Exception e) {
                            ToastUtil.show( e.getLocalizedMessage());
                        }
                    }
                });
        return view;
    }

    private  void setupHtmlTagButton(final EditText edt, final Button btn, String front, String behind) {
        btn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Editable edit = edt.getText();
                        int start = edt.getSelectionStart();
                        int end = edt.getSelectionEnd();
                        Trace.i("start : end", String.format("%d : %d", start, end));
                        if(start < end) {
                            edt.setText(StringUtil.appendTagAll(edit.toString(), edit.toString().substring(start, end), front, behind));
                            Spannable spanText = (Spannable) edt.getText();
                            Selection.setSelection(spanText, end + front.length() + behind.length());
                        } else {
                            edt.setText(edit.toString().substring(0, start) + front + behind + edit.toString().substring(start));
                            Spannable spanText = (Spannable) edt.getText();
                            Selection.setSelection(spanText, start + front.length());
                        }
                        edt.setFocusable(true);
                        edt.setFocusableInTouchMode(true);
                        edt.requestFocus();
                        InputMethodManager inputMethodManager = (InputMethodManager) edt.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                        inputMethodManager.showSoftInput(edt, 0);
                    }
                }
        );
    }
    private void setupEditNoteDialog() {
        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(PopupActivity.this);
        LayoutInflater inflater = PopupActivity.this.getLayoutInflater();
        final View dialogView = inflater.inflate(R.layout.dialog_edit_note, null);
        dialogBuilder.setView(dialogView);

        MathxView mathPreview;
        NoteEditText result;
        RelativeLayout resultRL;
//        TextView tilHint;
        LinearLayout tagArrAWLL, performEditArrLL, containerLl, viewerOnContainerLl;//, editorOnContainerLl;

        result = (NoteEditText) dialogView.findViewById(R.id.result_net);
        result.setBackgroundResource(R.drawable.backgroup_cursor);
        result.setHorizontallyScrolling(false);
        result.setText(mNoteEditedByUser);
        result.setSelection(mNoteEditedByUser.length());
        resultRL = (RelativeLayout) dialogView.findViewById(R.id.result_rl);
        containerLl = (LinearLayout) dialogView.findViewById(R.id.layout_container);
        viewerOnContainerLl = (LinearLayout) dialogView.findViewById(R.id.layout_container_view);
//        editorOnContainerLl = (LinearLayout) dialogView.findViewById(R.id.layout_container_edit);
//        tilHint = (TextView) dialogView.findViewById(R.id.ocr_result_key);
        //MathView
        mathPreview = (MathxView) dialogView.findViewById(R.id.mathPreview);
        mathPreview.setInitialScale(160);
        mathPreview.setClickable(true);
        mathPreview.setVerticalScrollBarEnabled(true);
        mathPreview.setHorizontalScrollBarEnabled(false);
        mathPreview.getSettings().setDisplayZoomControls(true);
        mathPreview.getSettings().setBuiltInZoomControls(false);
        mathPreview.getSettings().setSupportZoom(true);

        if(!result.getText().toString().equals(""))
            mathPreview.setText(result.getText().toString());
        //获取屏幕的宽高
        heightDpChanged = ScreenUtils.getAvailableScreenHeight(PopupActivity.this);
        widthDpChanged = ScreenUtils.getScreenWidth(PopupActivity.this);

        // viewerOnContainerLl containerLl布局
        //根据屏幕旋转状态设置布局参数
        //横屏状态
        if (getResources().getConfiguration().orientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
            heightDpChanged = heightDpChanged * 25 / 100 * heightDpChanged / NORMAL_HEIGHT;
            result.setMaxHeight(heightDpChanged * 2);
//            ocrResult.setMaxHeight(heightDpChanged * 97 / 200);

            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) viewerOnContainerLl.getLayoutParams();
//            params.width = widthDpChanged / 4;
            params.width = LinearLayout.LayoutParams.MATCH_PARENT;
            params.height = LinearLayout.LayoutParams.MATCH_PARENT;
            params.gravity = Gravity.CENTER_HORIZONTAL;
            viewerOnContainerLl.setLayoutParams(params);

            containerLl.setOrientation(LinearLayout.HORIZONTAL);
            //竖屏状态
        } else {
            heightDpChanged = heightDpChanged * 10 / 100 * heightDpChanged / NORMAL_HEIGHT;
            result.setMaxHeight(heightDpChanged * 2);

            containerLl.setOrientation(LinearLayout.VERTICAL);
        }

        DisplayMetrics localDisplayMetrics = new DisplayMetrics();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getMetrics(localDisplayMetrics);


        // mathPreview resultRL布局
        if (true) {
//            heightDpChanged = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, heightDpChanged, getResources().getDisplayMetrics());

            viewerOnContainerLl.setOrientation(LinearLayout.HORIZONTAL);

            LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) resultRL.getLayoutParams();
            layoutParams.width = LinearLayout.LayoutParams.WRAP_CONTENT;
            layoutParams.height = LinearLayout.LayoutParams.WRAP_CONTENT;
            layoutParams.gravity = Gravity.CENTER_VERTICAL;
            resultRL.setLayoutParams(layoutParams);

            mathPreview.setMaxHeight(heightDpChanged * 2 + ScreenUtils.dp2px(getApplicationContext(), 20));
        } else {
            RelativeLayout.LayoutParams layoutParams = (RelativeLayout.LayoutParams) mathPreview.getLayoutParams();
            layoutParams.width = RelativeLayout.LayoutParams.MATCH_PARENT;
            layoutParams.height = RelativeLayout.LayoutParams.WRAP_CONTENT;
            mathPreview.setMaxHeight(heightDpChanged * 2 + ScreenUtils.dp2px(getApplicationContext(), 20));
            mathPreview.setLayoutParams(layoutParams);
        }

        //start--标签按钮和和撤回按钮
        tagArrAWLL = dialogView.findViewById(R.id.layout_tag_buttons);
        MLLabel[] mixTagArr = ArrayUtils.concat(Constant.latexTagArr, Constant.htmlTagArr);
        for (MLLabel tag : mixTagArr) {
            final MLLabelButton btn = new MLLabelButton(PopupActivity.this);
            btn.setupHtmlTag(result, tag);
            Paint p = btn.getPaint();
            p.setTypeface(btn.getTypeface());
            p.setTextSize(btn.getTextSize());
            float needWidth = btn.getPaddingLeft() + btn.getPaddingRight() + p.measureText(btn.getText().toString());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
            );
            params.gravity = Gravity.CENTER_HORIZONTAL;
            params.leftMargin = ScreenUtils.dp2px(getApplicationContext(), 2);
            params.rightMargin = ScreenUtils.dp2px(getApplicationContext(), 2);
            params.height = ScreenUtils.dp2px(getApplicationContext(), 28);
            params.width = ScreenUtils.dp2px(getApplicationContext(), 28);
            if (params.width < needWidth)
                params.width = (int) (needWidth + 10);
            tagArrAWLL.addView(btn, params);
        }

        performEditArrLL = dialogView.findViewById(R.id.layout_perform_edit_buttons);
        PerformEdit performEdit = new PerformEdit(result);
        for (PerformEditButton.ActionEnum action : PerformEditButton.ActionEnum.values()) {
            if(action == PerformEditButton.ActionEnum.format) continue;

            final PerformEditButton btn = new PerformEditButton(PopupActivity.this);
            btn.setupPerformEditAction(action, performEdit);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
            );
            params.gravity = Gravity.CENTER_HORIZONTAL;
            params.leftMargin = ScreenUtils.dp2px(getApplicationContext(), 2);
            params.rightMargin = ScreenUtils.dp2px(getApplicationContext(), 2);
            params.height = ScreenUtils.dp2px(getApplicationContext(), 24);
            params.width = ScreenUtils.dp2px(getApplicationContext(), 24);
            performEditArrLL.addView(btn, params);
        }
        //end

        result.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
//                UrlCountUtil.onEvent(UrlCountUtil.CLICK_CAPTURERESULT_OCRRESULT);
//                if (!TextUtils.isEmpty(ocrResult.getText())) {
//                    Intent intent = new Intent(CaptureResultActivity.this, BigBangActivity.class);
//                    intent.addFlags(intent.FLAG_ACTIVITY_NEW_TASK);
//                    intent.putExtra(BigBangActivity.TO_SPLIT_STR, ocrResult.getText().toString());
//                    startActivity(intent);
//                    finish();
//                }
                return true;
            }

        });

        result.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {

            }

            @Override
            public void afterTextChanged(Editable s) {
                String latex = s.toString().trim();
//                if(!latex.equals("")) {
//                    mathPreview.setVisibility(View.VISIBLE);
                String change = convertInline(latex);
                if (!mathPreview.getText().equals(change)) {
                    latex = change;
//                        ToastUtil.show(mathPreview.getmScrollY() +"");
                    mathPreview.setText(latex);
                }
//					latex = String.format("$$%s$$", latex);

//                }
//                else
//                    mathPreview.setVisibility(View.GONE);
            }
        });

        result.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (v.hasFocus()) {
//                    mathPreview.setMaxHeight(heightDpChanged * 2);
//                    if(mathPreview.getContentHeight()>=mathPreview.getScrollY()+heightDpChanged)
//                        mathPreview.setmScrollY(mathPreview.getScrollY()+heightDpChanged);
                } else {
//                    mathPreview.setMaxHeight(heightDpChanged * 2);
                    if (mathPreview.getScrollY() - heightDpChanged >= 0)
                        mathPreview.setmScrollY(mathPreview.getScrollY() - heightDpChanged);
                }
            }
        });
        mathPreview.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_UP:
                        ((MathxView) v).setmScrollY(v.getScrollY());

                        float percent = (((float) v.getScrollY()) / (mathPreview.getContentHeight() * mathPreview.getScale() - v.getHeight()));
                        percent = percent >= 1 ? 1 : percent;
//                        ToastUtil.show(String.format(
//                                "v.getScrollY() %d\nmathPreview.getContentHeight() %f\npercent %f",
//                                v.getScrollY(),
//                                mathPreview.getContentHeight() * mathPreview.getScale() - v.getHeight(),
//                                percent));
                        result.scrollTo(0, (int) (percent * result.getLineCount() * result.getLineHeight()));
                }
                return false;
            }
        });

        dialogBuilder.setTitle(null);
        //dialogBuilder.setMessage("输入笔记");
        dialogBuilder.setPositiveButton(R.string.dialog_ok, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int whichButton) {
                mNoteEditedByUser = result.getText().toString().replaceAll("\\n|\\r|\\t", "");
            }
        });
//                        dialogBuilder.setNegativeButton("取消", new DialogInterface.OnClickListener() {
//                            public void onClick(DialogInterface dialog, int whichButton) {
//                                //pass
//                            }
//                        });
        AlertDialog b = dialogBuilder.create();
        b.show();
        ColorThemeUtils.applyThemeToDialog(b);
    }


    private void setupEditSentenceDialog() {
        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(PopupActivity.this);
        LayoutInflater inflater = PopupActivity.this.getLayoutInflater();
        final View dialogView = inflater.inflate(R.layout.dialog_edit_sentence, null);
        dialogBuilder.setView(dialogView);

        NoteEditText result;
//        TextView tilHint;
        LinearLayout performEditArrLL; //tagArrAWLL, containerLl, viewerOnContainerLl;//, editorOnContainerLl;

        result = (NoteEditText) dialogView.findViewById(R.id.result_net);
        result.setBackgroundResource(R.drawable.backgroup_cursor);
        result.setHorizontallyScrolling(false);
        result.setTextSize(settings.getPopupFontSize());
        result.setLines(320/settings.getPopupFontSize());
        result.setText(mTextToProcess);
        result.setSelection(mTextToProcess.length());
        result.requestFocus();
        result.post(new Runnable() {
            @Override
            public void run() {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.showSoftInput(result, InputMethodManager.SHOW_FORCED);
            }
        });
//        containerLl = (LinearLayout) dialogView.findViewById(R.id.layout_container);
//        editorOnContainerLl = (LinearLayout) dialogView.findViewById(R.id.layout_container_edit);
//        tilHint = (TextView) dialogView.findViewById(R.id.ocr_result_key);

        //获取屏幕的宽高
        heightDpChanged = ScreenUtils.getAvailableScreenHeight(PopupActivity.this);
        widthDpChanged = ScreenUtils.getScreenWidth(PopupActivity.this);

        // viewerOnContainerLl containerLl布局
        //根据屏幕旋转状态设置布局参数
        //横屏状态
//        if (getResources().getConfiguration().orientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
//            heightDpChanged = heightDpChanged * 25 / 100 * heightDpChanged / NORMAL_HEIGHT;
//            result.setMaxHeight(heightDpChanged * 2);
//
//            containerLl.setOrientation(LinearLayout.HORIZONTAL);
//            //竖屏状态
//        } else {
//            heightDpChanged = heightDpChanged * 10 / 100 * heightDpChanged / NORMAL_HEIGHT;
//            result.setMaxHeight(heightDpChanged * 2);
//
//            containerLl.setOrientation(LinearLayout.VERTICAL);
//        }

        DisplayMetrics localDisplayMetrics = new DisplayMetrics();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getMetrics(localDisplayMetrics);

        //start--标签按钮和和撤回按钮
//        MLLabel[] mixTagArr = ArrayUtils.concat(Constant.latexTagArr, Constant.htmlTagArr);
//        for (MLLabel tag : mixTagArr) {
//            final MLLabelButton btn = new MLLabelButton(PopupActivity.this);
//            btn.setupHtmlTag(result, tag);
//            Paint p = btn.getPaint();
//            p.setTypeface(btn.getTypeface());
//            p.setTextSize(btn.getTextSize());
//            float needWidth = btn.getPaddingLeft() + btn.getPaddingRight() + p.measureText(btn.getText().toString());
//        }

        performEditArrLL = dialogView.findViewById(R.id.layout_perform_edit_buttons);
        PerformEdit performEdit = new PerformEdit(result);
        for (PerformEditButton.ActionEnum action : PerformEditButton.ActionEnum.values()) {
            if(action == PerformEditButton.ActionEnum.format) continue;

            final PerformEditButton btn = new PerformEditButton(PopupActivity.this);
            btn.setupPerformEditAction(action, performEdit);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
            );
            params.gravity = Gravity.CENTER_HORIZONTAL;
            params.leftMargin = ScreenUtils.dp2px(getApplicationContext(), 2);
            params.rightMargin = ScreenUtils.dp2px(getApplicationContext(), 2);
            params.height = ScreenUtils.dp2px(getApplicationContext(), 24);
            params.width = ScreenUtils.dp2px(getApplicationContext(), 24);
            performEditArrLL.addView(btn, params);
        }
        //end

        result.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
//                UrlCountUtil.onEvent(UrlCountUtil.CLICK_CAPTURERESULT_OCRRESULT);
//                if (!TextUtils.isEmpty(ocrResult.getText())) {
//                    Intent intent = new Intent(CaptureResultActivity.this, BigBangActivity.class);
//                    intent.addFlags(intent.FLAG_ACTIVITY_NEW_TASK);
//                    intent.putExtra(BigBangActivity.TO_SPLIT_STR, ocrResult.getText().toString());
//                    startActivity(intent);
//                    finish();
//                }
                return true;
            }

        });

        dialogBuilder.setTitle(null);
        //dialogBuilder.setMessage("输入笔记");
        dialogBuilder.setPositiveButton(R.string.dialog_ok, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int whichButton) {
                String text = result.getText().toString().trim();//replaceAll("\\n|\\r|\\t", "");
                if(!TextUtils.isEmpty(text)) {
                    mTextToProcess = text;
                    populateWordSelectBox();
                }
            }
        });
//                        dialogBuilder.setNegativeButton("取消", new DialogInterface.OnClickListener() {
//                            public void onClick(DialogInterface dialog, int whichButton) {
//                                //pass
//                            }
//                        });
        AlertDialog b = dialogBuilder.create();
        b.show();
        ColorThemeUtils.applyThemeToDialog(b);
    }

    private void setupEditTagDialog() {
        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(PopupActivity.this);
        LayoutInflater inflater = PopupActivity.this.getLayoutInflater();
        final View dialogView = inflater.inflate(R.layout.dialog_edit_tag, null);
        dialogBuilder.setView(dialogView);
        final AutoCompleteTextView editTag = (AutoCompleteTextView) dialogView.findViewById(R.id.edit_tag);
        final CheckBox checkBoxSetAsDefaultTag = (CheckBox) dialogView.findViewById(R.id.checkbox_as_default_tag);
        final ChipGroup tagChipGroup = (ChipGroup) dialogView.findViewById(R.id.tag_chip_list);
        editTag.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (mTagEditedByUser.size() > 0) {
            String text = Utils.fromTagSetToString(mTagEditedByUser);
            editTag.setText(text);
            editTag.setSelection(text.length());
        }
        tagChipGroup.setSingleSelection(false);
        final List<UserTag> userTags = DataSupport.findAll(UserTag.class);
        for (UserTag userTag : userTags) {
            final Chip chip = (Chip) inflater.inflate(R.layout.tag_chip_item, null);
            chip.setText(userTag.getTag());
            chip.setOnCheckedChangeListener(
                    new CompoundButton.OnCheckedChangeListener() {
                        @Override
                        public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                            if (isChecked) {
                                mTagEditedByUser.add(chip.getText().toString());
                            } else {
                                mTagEditedByUser.remove(chip.getText().toString());
                            }
                            //tag1,tag2,tag3
                            String text = Utils.fromTagSetToString(mTagEditedByUser);
                            editTag.setText(text);
                            editTag.setSelection(text.length());
                        }
                    }
            );
            if (mTagEditedByUser.contains(chip.getText().toString())) {
                chip.setChecked(true);
            }
            tagChipGroup.addView(chip);
        }
//        String[] arr = new String[userTags.size()];
//        for (int i = 0; i < userTags.size(); i++) {
//            arr[i] = userTags.get(i).getTag();
//        }
//        ArrayAdapter<String> arrayAdapter = new ArrayAdapter<String>(PopupActivity.this,
//                R.layout.support_simple_spinner_dropdown_item, arr);
//        editTag.setAdapter(arrayAdapter);
//        editTag.setOnTouchListener(new View.OnTouchListener() {
//            @Override
//            public boolean onTouch(View v, MotionEvent event) {
//                if (editTag.getText().toString().isEmpty()) {
//                    editTag.showDropDown();
//                }
//                return false;
//            }
//        });
        boolean setDefaultQ = settings.getSetAsDefaultTag();
        checkBoxSetAsDefaultTag.setChecked(setDefaultQ);
        dialogBuilder.setTitle(R.string.dialog_tag);
        //dialogBuilder.setMessage("输入笔记");
        dialogBuilder.setPositiveButton(R.string.dialog_ok, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int whichButton) {
                String tag = editTag.getText().toString().trim();
                if (tag.isEmpty()) {
                    if (checkBoxSetAsDefaultTag.isChecked()) {
                        mTagEditedByUser.clear();
                        ToastUtil.show( R.string.tag_cant_be_blank);
                    } else {
                        settings.setSetAsDefaultTag(false);
                        mTagEditedByUser.clear();
                    }
                    return;
                } else {
                    mTagEditedByUser = Utils.fromStringToTagSet(editTag.getText().toString());
                    settings.setSetAsDefaultTag(checkBoxSetAsDefaultTag.isChecked());
                    settings.setDefaultTag(editTag.getText().toString());
                    for (String t : mTagEditedByUser) {
                        if (!userTags.contains(t)) { //add new tag
                            UserTag userTag = new UserTag(t);
                            userTag.save();
                        }
                    }
                }

            }
        });
        AlertDialog b = dialogBuilder.create();
        b.show();
        ColorThemeUtils.applyThemeToDialog(b);
    }

    private void initFetch() {
        FetchConfiguration fetchConfiguration = new FetchConfiguration.Builder(this)
                .setDownloadConcurrentLimit(3)
                .build();
        fetch = Fetch.Impl.getInstance(fetchConfiguration);

        fetchListener = new FetchListener() {
            @Override
            public void onAdded(@NotNull Download download) {

            }

            @Override
            public void onQueued(@NotNull Download download, boolean b) {
            }

            @Override
            public void onWaitingNetwork(@NotNull Download download) {
            }

            @Override
            public void onCompleted(@NotNull Download download) {
                if (BuildConfig.isDebug)
                    ToastUtil.show( download.getFile() + "下载成功");
                else
                    ToastUtil.show( R.string.downlaod_completed);
                mMediaProgress.setVisibility(View.GONE);

                isFetchDownloading = false;
                if (settings.getAutoCancelPopupQ()) {
                    finish();
                }
            }

            @Override
            public void onError(@NotNull Download download, @NotNull Error error, @Nullable Throwable throwable) {
                ToastUtil.show( "Download Failed!");
                mMediaProgress.setVisibility(View.GONE);
                isFetchDownloading = false;

                if (settings.getAutoCancelPopupQ()) {
                    finish();
                }
            }

            @Override
            public void onDownloadBlockUpdated(@NotNull Download download, @NotNull DownloadBlock downloadBlock, int i) {
            }

            @Override
            public void onStarted(@NotNull Download download, @NotNull List<? extends DownloadBlock> list, int i) {
            }

            @Override
            public void onProgress(@NotNull Download download, long l, long l1) {
            }

            @Override
            public void onPaused(@NotNull Download download) {

            }

            @Override
            public void onResumed(@NotNull Download download) {

            }

            @Override
            public void onCancelled(@NotNull Download download) {

            }

            @Override
            public void onRemoved(@NotNull Download download) {

            }

            @Override
            public void onDeleted(@NotNull Download download) {

            }
        };
        fetch.addListener(fetchListener);
    }

    //cancel auto completetextview focus
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_SCROLL) {
            mStreamUserScrolled = true;
        }

        View v = getCurrentFocus();
        boolean ret = super.dispatchTouchEvent(event);

        if (v instanceof AutoCompleteTextView) {
            View currentFocus = getCurrentFocus();
            int screenCoords[] = new int[2];
            currentFocus.getLocationOnScreen(screenCoords);
            float x = event.getRawX() + currentFocus.getLeft() - screenCoords[0];
            float y = event.getRawY() + currentFocus.getTop() - screenCoords[1];

            if (event.getAction() == MotionEvent.ACTION_UP
                    && (x < currentFocus.getLeft() ||
                    x >= currentFocus.getRight() ||
                    y < currentFocus.getTop() ||
                    y > currentFocus.getBottom())) {
                InputMethodManager imm =
                        (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.hideSoftInputFromWindow(getWindow().getCurrentFocus().getWindowToken(), 0);
                v.clearFocus();
            }
        }
        return ret;
    }

    private void initVideoMediaPlayer() {

//        if (mVideoMediaPlayer == null) {
        mVideoMediaPlayer = new MediaPlayer();
//        Trace.e("new MediaPlayer", String.valueOf(mSurfaceView.getVisibility()));


        //安卓6.0以后
        if (Build.VERSION.SDK_INT >= 23) {
            //配置播放器
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED)
                    .setLegacyStreamType(AudioManager.STREAM_MUSIC)
                    .build();
            mVideoMediaPlayer.setAudioAttributes(aa);
        }
        else {
            mVideoMediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
        }

        mVideoMediaPlayer.setOnVideoSizeChangedListener(
                new MediaPlayer.OnVideoSizeChangedListener() {
                    @Override
                    public void onVideoSizeChanged(MediaPlayer mp, int width, int height) {
                        changeVideoSize();
                    }
                }
        );

        mVideoMediaPlayer.setOnPreparedListener(
                new MediaPlayer.OnPreparedListener() {
                    @Override
                    public void onPrepared(MediaPlayer mp) {
                        surfaceHolder = mSurfaceView.getHolder();
                        surfaceHolder.addCallback(
                                new SurfaceHolder.Callback() {
                                    int currentPosition = 0;

                                    @Override
                                    public void surfaceCreated(SurfaceHolder holder) {
                                        mVideoMediaPlayer.setDisplay(holder);
                                    }

                                    @Override
                                    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
//                                            mVideoMediaPlayer.setDisplay(holder);
                                    }

                                    @Override
                                    public void surfaceDestroyed(SurfaceHolder holder) {
//                    mVideoMediaPlayer.release();
                                        if (mVideoMediaPlayer != null && mVideoMediaPlayer.isPlaying()) {
                                            currentPosition = mVideoMediaPlayer.getCurrentPosition();
                                            mVideoMediaPlayer.stop();
                                        }
                                    }

                                });
                        mSurfaceView.setVisibility(View.VISIBLE);
//                            mVideoMediaPlayer.setDisplay(surfaceHolder);
                        mMediaProgress.setVisibility(View.GONE);
                        mVideoMediaPlayer.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() {
                            @Override
                            public void onSeekComplete(MediaPlayer mp) {
                            }
                        });
                        // 启用硬件解码
//                        mVideoMediaPlayer.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT);
                        mVideoMediaPlayer.start();
//                        Trace.e("start", String.valueOf(mVideoMediaPlayer.isPlaying()));
                    }
                }
        );

        mVideoMediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                mVideoMediaPlayer.start();
                mVideoMediaPlayer.pause();
                mp.reset();
                mSurfaceView.setVisibility(View.VISIBLE);
                mMediaProgress.setVisibility(View.GONE);
            }
        });

        mVideoMediaPlayer.setOnErrorListener(
                new MediaPlayer.OnErrorListener() {
                    @Override
                    public boolean onError(MediaPlayer mp, int what, int extra) {
                        mp.reset();
                        ToastUtil.show( "Failed to play audio, check your connection.");
                        mSurfaceView.setVisibility(View.GONE);
                        mMediaProgress.setVisibility(View.GONE);
                        return false;
                    }
                }
        );
//        }

        try {
            mMediaProgress.setVisibility(View.GONE);
            mVideoMediaPlayer.reset();
        } catch (IllegalStateException e) {
        }
    }

    private void killVideoMediaPlayer() {
        if (mVideoMediaPlayer != null) {
            try {
                mVideoMediaPlayer.reset();
                mVideoMediaPlayer.release();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    //change surfaceView size by lisenting mplayer
    private void changeVideoSize() {
        // 首先取得video的宽和高
        int videoWidth = mVideoMediaPlayer.getVideoWidth();
        int videoHeight = mVideoMediaPlayer.getVideoHeight();

        float max;
        Display dis = getWindowManager().getDefaultDisplay();

        Point point = new Point();
        dis.getSize(point);
        if (getResources().getConfiguration().orientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
            max = (float) 0.8 * point.x / (float) videoWidth / 2;
        } else {
            max = (float) 0.8 * point.x / (float) videoWidth;
//            scrollView.fullScroll(View.FOCUS_DOWN);
        }
        int nVideoWidth = (int) Math.ceil((float) videoWidth * max);
        int nVideoHeight = (int) Math.ceil((float) videoHeight * max);

        //无法直接设置视频尺寸，将计算出的视频尺寸设置到surfaceView 让视频自动填充。
        mSurfaceView.setLayoutParams(new LinearLayout.LayoutParams(nVideoWidth, nVideoHeight));

        //surfaceView始终在屏幕内完整显示
        int[] svPos = new int[2];
        int[] cvToolobarPos = new int[2];
        mSurfaceView.getLocationOnScreen(svPos);
        int svY = svPos[1];
        mCvPopupToolbar.getLocationOnScreen(cvToolobarPos);
        int cvY = cvToolobarPos[1];

        int deviation =svY + nVideoHeight - cvY;

        if (deviation > 0) {
            scrollView.scrollTo(mSurfaceView.getScrollX(), scrollView.getScrollY() + deviation);
        }
    }

    private void StopPlayingAll() {
        PlayAudioManager.stop();
        if (mVideoMediaPlayer != null)
            mVideoMediaPlayer.reset();
//        if (mTts != null & mTts.isSpeaking())
//            mTts.stop();
        if (mTts != null)
            mTts.speak("",
                    TextToSpeech.QUEUE_FLUSH,
                    null, "null");
    }


    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        isRedrawing = true;
        outState.putString("savedText", mTextToProcess);
    }

    @Override
    public void onDestroy() {
        PlayAudioManager.killAll();
        killVideoMediaPlayer();
//        killTts();
//        if(mTts != null) {
//            mTts.stop();
//            mTts.shutdown();
//        }
        if(mTts != null) {
        mTts.speak("",
                TextToSpeech.QUEUE_FLUSH,
                null, "null");
        }
        fetch.removeListener(fetchListener);

        // Destroy all tracked WebViews to cleanly release native Chromium resources.
        for (MdxCustomActionWebView wv : mActiveWebViews) {
            ViewGroup p = (ViewGroup) wv.getParent();
            if (p != null) p.removeView(wv);
            wv.removeAllViews();
            wv.destroy();
        }
        mActiveWebViews.clear();

        // 作废 AI 词典查询会话并取消底层 HTTP 请求（只 interrupt 唤不醒 socket 读）
        abandonAiStreamSession();
        LLMBackend.cancelStream(mCurrentAiStreamThread[0]);
        mCurrentAiStreamThread[0] = null;

        // Invalidate any pending AI annotation request and release its thread.
        resetAiAnnotationState();

        // Remove all pending Handler messages to prevent stale callbacks
        // from keeping the destroyed Activity alive.
        mHandler.removeCallbacksAndMessages(null);
        try {
            File preImg = new File(StorageUtils.getIndividualCacheDirectory(PopupActivity.this), settings.get(Settings.SCREENSHOT_NAME, ""));
            if (preImg.exists() && preImg.isFile() && !isRedrawing)
                Utils.deleteFile(preImg);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        super.onDestroy();
        Runtime.getRuntime().gc();
    }

    @Override
    protected void onPause() {
        settings.put(Settings.POPUP_DISPLAY_STATE, false);
        MyApplication.popupInForeground = false;
        super.onPause();

    }

    private void startCBService() {
        Intent intent = new Intent(this, CBWatcherService.class);
        startService(intent);
    }

    private void stopCBService() {
        Intent intent = new Intent(this, CBWatcherService.class);
        stopService(intent);
    }

    private void showProgressBar() {
        progressBar.setVisibility(View.VISIBLE);
        btnSearch.setVisibility(View.GONE);
    }

    private void showSearchButton() {
        progressBar.setVisibility(View.GONE);
        btnSearch.setVisibility(View.VISIBLE);
    }

    private void showSurfaceView(boolean show) {

        mSurfaceView.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void showPronounce(boolean shouldShow) {
        btnPronounce.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
    }

    private void showTranslateNormal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            ColorThemeUtils.setTranslateButtonIcon(mBtnTranslation, R.attr.icon_translate_normal);
        }
    }

    private void showTranslateLoading() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            ColorThemeUtils.setTranslateButtonIcon(mBtnTranslation, R.attr.icon_translate_wait);
        }
    }

    private void showTranslateDone() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            ColorThemeUtils.setTranslateButtonIcon(mBtnTranslation, R.attr.icon_translate_done);
        }
    }

    private void showTranslationCardView(boolean show) {
        mCardViewTranslation.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onSelected(String text) {
        String currentWord = FieldUtil.getSelectedText(bigBangLayout.getLines());
        if (!currentWord.equals(acTextView.getText().toString())) {
            mCurrentKeyWord = currentWord;
            acTextView.setText(currentWord);
            if (settings.get(Settings.POPUP_SWITCH_AUTO_SEARCH, true)) {
                asyncSearch(currentWord);
            }
        }
    }

    @Override
    public void onSearch(String text) {

    }

    @Override
    public void onShare(String text) {

    }

    @Override
    public void onCopy(String text) {

    }

    @Override
    public void onTrans(String text) {

    }

    @Override
    public void onDrag() {

    }

    @Override
    public void onSwitchType(boolean isLocal) {

    }

    @Override
    public void onSwitchSymbol(boolean isShow) {

    }

    @Override
    public void onSwitchSection(boolean isShow) {

    }

    @Override
    public void onDragSelection() {

    }

    @Override
    public void onCancel() {
        acTextView.setText("");
        asyncSearch("");
    }

    void vibarate(int ms) {
        ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(ms);
    }

    void clearBigbangSelection() {
        for (BigBangLayout.Item item : bigBangLayout.getItemAll()) {
//            if (item.getText().equals(mTargetWord)) {
                item.setSelected(false);
//            }
        }
    }

    void selectAllBigbangSelection() {
        for (BigBangLayout.Item item : bigBangLayout.getItemAll()) {
//            if (item.getText().equals(mTargetWord)) {
//            if(!item.getText().equals("\n"))
                item.setSelected(true);
//            }
        }
        acTextView.setText(mTextToProcess);
        if(settings.get(Settings.POPUP_SWITCH_AUTO_SEARCH, true))
            asyncSearch(mTextToProcess);
    }

    private void makeTextViewSelectAndSearch(final TextView textView) {
        textView.setCustomSelectionActionModeCallback(new ActionMode.Callback() {

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                // Remove the "copy all" option
                menu.removeItem(android.R.id.cut);
                //menu.removeItem(android.R.id.copy);
                return true;
            }

            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                // Called when action mode is first created. The menu supplied
                // will be used to generate action buttons for the action mode

                // Here is an example MenuItem
                menu.add(0, 1, 0, "Definition").setIcon(R.drawable.ic_ali_search);
                return true;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
                // Called when an action mode is about to be exited and
                // destroyed
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                switch (item.getItemId()) {
                    case 1:
                        int min = 0;
                        int max = textView.getText().length();
                        if (textView.isFocused()) {
                            final int selStart = textView.getSelectionStart();
                            final int selEnd = textView.getSelectionEnd();

                            min = Math.max(0, Math.min(selStart, selEnd));
                            max = Math.max(0, Math.max(selStart, selEnd));
                        }
                        // Perform your definition lookup with the selected text
                        final String selectedText = textView.getText().subSequence(min, max).toString();
                        // Finish and close the ActionMode
                        mode.finish();
                        acTextView.setText(selectedText);
                        asyncSearch(selectedText);
                        //重新定位焦点，避免补全提示遮挡
                        acTextView.clearFocus();
                        return true;
                    default:
                        break;
                }
                return false;
            }

        });
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {

//            List<String> ls = mTts.getVoices().stream().map(voice -> {return voice.getName();}).sorted().collect(Collectors.toList());
//            Set<Voice> ls = mTts.getVoices();
//            for (Voice v : ls) {
//                Trace.i("Voice", v.toString());
//            }
            // 全部
//            PronounceManager.initTtsVoiceNames(mTts.getVoices());
            // 默认
            PronounceManager.initDefaultVoicePerLanguageWithPriority(mTts.getVoices());
            // 全部（发音列表完整列出所有语音）
            PronounceManager.initAllTtsVoices(mTts.getVoices());

//            populateLanguageSpinner();
//            changePronounceToSpinner(acTextView.getText().toString());
            mTtsStatus = status;
            mTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {
                }

                @Override
                public void onBeginSynthesis(String utteranceId, int sampleRateInHz, int audioFormat, int channelCount) {
                    super.onBeginSynthesis(utteranceId, sampleRateInHz, audioFormat, channelCount);

                }

                @Override
                public void onDone(String utteranceId) {
                    if (utteranceId != null && utteranceId.startsWith("tts_play_")) {
                        String filePath = ttsPlaybackMap.remove(utteranceId);
                        if (filePath != null) {
                            File file = new File(filePath);
                            if (file.exists()) {
                                float speed = settings.get(Settings.PRONOUNCE_SPEED, 1.0f);
                                runOnUiThread(() ->
                                        PlayAudioManager.playWavFileExo(PopupActivity.this, file.getAbsolutePath(), speed));
                            }
                        }
                    }
                }

                @Override
                public void onError(String utteranceId) {
                    ToastUtil.show( R.string.play_pronounciation_failed);

                }

                @Override
                public void onStop(String utteranceId, boolean interrupted) {
                    super.onStop(utteranceId, interrupted);
                    String text = recordsMap.get(utteranceId);
                    if(!TextUtils.isEmpty(text)) {
                        Trace.i("onStop", text);
                        mTts.synthesizeToFile(text, null, new File(utteranceId), utteranceId);
                    }
//                    mTts.stop();
//                    mTts.shutdown();
                }
            });

            populateLanguageSpinner();
        } else {
            Trace.e("tts status OnInit", "TextToSpeech is failed!");
        }
    }

    private void playTts(String text, int pronounceIndex) {
        //TextToSpeech的speak方法有两个重载。
        // 执行朗读的方法
        //speak(CharSequence text,int queueMode,Bundle params,String utteranceId);
        // 将朗读的的声音记录成音频文件
        //synthesizeToFile(CharSequence text,Bundle params,File file,String utteranceId);
        //第二个参数queueMode用于指定发音队列模式，两种模式选择
        //（1）TextToSpeech.QUEUE_FLUSH：该模式下在有新任务时候会清除当前语音任务，执行新的语音任务
        //（2）TextToSpeech.QUEUE_ADD：该模式下会把新的语音任务放到语音任务之后，
        //等前面的语音任务执行完了才会执行新的语音任务
        try {
            PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(pronounceIndex);
            Voice voice = infor.getVoice();
            int result;
            if (voice != null) {
                result = mTts.setVoice(voice);
            } else {
                String[] temp = infor.getLangAndCountry();
                Locale locale;
                if (temp.length >= 2 && temp[1] != null && temp[1].matches("[a-zA-Z]{2}")) {
                    locale = new Locale(temp[0], temp[1]);
                } else {
                    locale = new Locale(temp[0]);
                }
                result = mTts.setLanguage(locale);
            }
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                    result == TextToSpeech.LANG_NOT_SUPPORTED) {
//                Trace.e("error", "This Language is not supported");
//                Trace.e("current Locale", infor.getLocale().toString());
                ToastUtil.show( "暂不支持该语言" + infor.getLocale().toString());
            } else {
                float speed = settings.get(Settings.PRONOUNCE_SPEED, 1.0f);
                if (speed == 1.0f) {
                    // 1x 无需变速，直接用 mTts 实时朗读
                    mTts.speak(text, TextToSpeech.QUEUE_FLUSH, null,"ankihelper");
                } else {
                    // 非 1x 时合成到文件，再由 MediaPlayer 控制语速播放
                    mTts.stop();

                    // 清理旧临时文件
                    File cacheDir = getCacheDir();
                    File[] oldFiles = cacheDir.listFiles((dir, name) -> name.startsWith("tts_play_") && name.endsWith(".wav"));
                    if (oldFiles != null) {
                        for (File f : oldFiles) f.delete();
                    }

                    String utteranceId = "tts_play_" + System.nanoTime();
                    File tempFile = new File(cacheDir, utteranceId + ".wav");
                    ttsPlaybackMap.put(utteranceId, tempFile.getAbsolutePath());

                    mTts.synthesizeToFile(text, null, tempFile, utteranceId);
                }
            }
        } catch (Exception e) {
            Trace.e("tts speak()", e.getMessage());
        }
    }

//    private void playTts(String text) {
//        int lastPronounceLanguageIndex = Settings.getInstance(MyApplication.getContext()).getLastPronounceLanguage();
//        playTts(text, lastPronounceLanguageIndex);
//    }

    private void killTts() {
        if (mTts != null) {
            mTts.stop();
            mTts.shutdown();
        }
    }

    private String getCacheAudioUrl(String url) {
        try {
//            Trace.e("download url", url);
            //判断是否存在download临时缓存文件，有则删除
            File file = getCacheFile(url);
//            Trace.e("Existing cached File", file.getAbsolutePath() + file.getNameId());
            if (file.exists()) {
                file.delete();
                Trace.e("mProxy", "is deleted.");
            }

            return mProxy.getProxyUrl(url, true);
        } catch (Exception e) {
            return url;
        }
    }

    private File getCacheFile(String url) {
        File cacheDir = StorageUtils.getIndividualCacheDirectory(PopupActivity.this);
        String fileName = new Md5FileNameGenerator().generate(url) + ".download";
        return new File(cacheDir, fileName);
    }

    private void restoreTtsVoice(String text, String pathOfFile) {
        int lastPronounceLanguageIndex = Settings.getInstance(MyApplication.getContext()).getLastPronounceLanguage();
        restoreTtsVoice(text, pathOfFile, lastPronounceLanguageIndex);
    }

    private void restoreTtsVoice(String action, String text, String pathOfFile) {
        int type = getTypeCurrentDictionary();
        int pickedSentenceLastPronouceLanguageIndex = settings.getRestorePronounceSpinnerIndex(action, type, currentDictionary.isExistAudioUrl(), toLoadTTS);
        restoreTtsVoice(text, pathOfFile, pickedSentenceLastPronouceLanguageIndex);
    }

    private void restoreTtsVoice(String text, String pathOfFile, int pronounceIndex) {
        if(text.isEmpty() || pathOfFile.isEmpty()) return;

        try {
            PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(pronounceIndex);
            Voice voice = infor.getVoice();
            int result;
            if (voice != null) {
                result = mTts.setVoice(voice);
            } else {
                String[] temp = infor.getLangAndCountry();
                Locale locale;
                if (temp.length >= 2 && temp[1] != null && temp[1].matches("[a-zA-Z]{2}")) {
                    locale = new Locale(temp[0], temp[1]);
                } else {
                    locale = new Locale(temp[0]);
                }
                result = mTts.setLanguage(locale);
            }
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                    result == TextToSpeech.LANG_NOT_SUPPORTED) {
//                Trace.e("error", "This Language is not supported");
//                Trace.e("current Locale", infor.getLocale().toString());
                ToastUtil.show( "暂不支持该语言" + infor.getLocale().toString());
            } else {
                HashMap<String, String> map = new HashMap<>();
                recordsMap.put(pathOfFile, text);
                map.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "record");
                mTts.synthesizeToFile(text, null, new File(pathOfFile), pathOfFile);
//            Trace.w("tts", "restored mp3 file.");
            }
        } catch (Exception e) {
            Trace.e("tts speak()", e.getMessage());
        }
    }

    private void download(Request request, String saveFilePath) {
        Trace.e("url", request.getUrl());
        Trace.e("downloading", saveFilePath);
        if(!isConnect()) {
            ToastUtil.show("无网络，下载失败");
            return;
        }
        if (!(new File(saveFilePath).exists())) {
            request.setPriority(Priority.HIGH);
            request.setNetworkType(NetworkType.ALL);

            isFetchDownloading = true;
            fetch.enqueue(request,
                    new Func<Request>() {
                        @Override
                        public void call(@NotNull Request result) {
                            mMediaProgress.setVisibility(View.VISIBLE);
                            isFetchDownloading = true;
                        }
                    },
                    new Func<Error>() {
                        @Override
                        public void call(@NotNull Error result) {
                            isFetchDownloading = false;
                        }
                    }
            );
        }
    }

    private void scrollTo(View v) {
        int[] svPos = new int[2];
        v.getLocationInWindow(svPos);
        int tvTop = svPos[1];
        int tvBottom = tvTop + v.getHeight();
        int scrollY = scrollView.getScrollY();
        int[] bangPos = new int[2];
        bigBangLayout.getLocationInWindow(bangPos);
        int bangTop = bangPos[1];
        int bangBottom =bangTop + bigBangLayout.getHeight();
        int statusBarY = ScreenUtils.getStatusBarHeight(PopupActivity.this);
        int tvRelativeTop = tvTop - scrollY;
        int tvRelativeBottom = tvBottom - 600;

//        Trace.i("scroll_to", "tvtop: "+tvTop);
//        Trace.i("scroll_to", "scrollY: "+scrollY);
//        Trace.i("scroll_to", "bangBottom: "+bangBottom);
//        Trace.i("scroll_to", "tvRelativeTop: "+tvRelativeTop);
        Trace.i("scroll_to", "viewDefinitionList length:" + viewDefinitionList.getHeight());
        Trace.i("scroll_to", "viewDefinitionList y:" + viewDefinitionList.getScrollY());
        Trace.i("scroll_to", "start scrollView.getScrollY()) "+scrollView.getScrollY());
        Trace.i("scroll_to","bigBangLayout.getScrollY() " + bigBangLayout.getScrollY());
        Trace.i("scroll_to","bigBangLayout.getHeight() " + bigBangLayout.getHeight());
        Trace.i("scroll_to","bigBangLayout.getScrollY()+bigBangLayout.getHeight() " + bigBangLayout.getScrollY()+bigBangLayout.getHeight());
        Trace.i("scroll_to", "end scrollView.getScrollY()) "+scrollView.getScrollY());


//        if (bangBottom > 600 || bangBottom < 0)
//            scrollView.scrollBy(v.getScrollX(), tvRelativeBottom);
        if (bangBottom < 0)
            scrollView.scrollBy(v.getScrollX(), tvRelativeBottom);
    }

    private String getTtsTag(final String text) {
        int pronounceIndex = Settings.getInstance(MyApplication.getContext()).getLastPronounceLanguage();
        PronounceManager.SoundInformation infor = PronounceManager.getDictInformationByIndex(pronounceIndex);

        if(infor.getSoundSourceType() != PronounceManager.SOUND_SOURCE_TTS) return "";

        String[] temp = infor.getLangAndCountry();
        Locale locale;
        if (temp.length >= 2 && temp[1] != null && temp[1].matches("[a-zA-Z]{2}")) {
            locale = new Locale(temp[0], temp[1]);
        } else {
            locale = new Locale(temp[0]);
        }
        String lang = locale.toString();
        return TextUtils.isEmpty(lang) ? "" :String.format("[anki:tts lang=%s]%s[/anki:tts]", lang, text);

    }

    private String cleanKey(final Definition def, HashMap<String, String> mdxEleSelectedMap) {
        return cleanKey(def, mdxEleSelectedMap, false);
    }

    private String cleanKey(final Definition def, HashMap<String, String> mdxEleSelectedMap, boolean isTranslationIncluded) {
        String keyword = mdxEleSelectedMap.get(Constant.DICT_FIELD_KEYWORD);
        if (currentDictionary instanceof Mdict) {
            return !TextUtils.isEmpty(keyword) ? keyword : def.getExportElement(Constant.DICT_FIELD_KEYWORD);
        }
        String content = def.getSpell();
        if(content.isEmpty()) {
            if (currentDictionary instanceof EudicSentence ||
                    currentDictionary instanceof Getyarn ||
                    currentDictionary instanceof RenRenCiDianSentence ||
                    currentDictionary instanceof Dub91Sentence ||
                    currentDictionary instanceof EnglishSentenceSet ||
                    currentDictionary instanceof BatchClip) {
                content = def.getExportElement(Constant.DICT_FIELD_SENTENCE);
            } else if (currentDictionary instanceof Handian) {
                content = !TextUtils.isEmpty(keyword) ? keyword : def.getExportElement(Constant.DICT_FIELD_KEYWORD);
            } else if (currentDictionary instanceof Cloze) {
                content = def.getExportElement(Constant.DICT_FIELD_CLOZE_CONTENT);
            } else {
                content = !TextUtils.isEmpty(keyword) ? keyword : def.getExportElement(Constant.DICT_FIELD_KEYWORD);
//            return def.getExportElement("单词").replaceAll("</?[\\w\\W].*?>", "") + ". " + translation;
            }
        }

        if(isTranslationIncluded) {
            content += ". \n";
            if (currentDictionary instanceof EudicSentence ||
                    currentDictionary instanceof RenRenCiDianSentence ||
                    currentDictionary instanceof Dub91Sentence ||
                    currentDictionary instanceof EnglishSentenceSet) {
                content += def.getExportElement(Constant.DICT_FIELD_CHINESE_SENTENCE);
            } else if(currentDictionary instanceof VocabCom ||
                    currentDictionary instanceof Mnemonic ||
                    currentDictionary instanceof CollinsEnEn ||
                    currentDictionary instanceof DictionaryDotCom ||
                    currentDictionary instanceof BingOxford ||
                    currentDictionary instanceof Collins ||
                    currentDictionary instanceof IdiomDict ||
                    currentDictionary instanceof Ode2 ||
                    currentDictionary instanceof WebsterLearners ||
                    currentDictionary instanceof CustomDictionary)
                content += def.getExportElement(Constant.DICT_FIELD_DEFINITION);
        }
        return StringUtil.htmlTagFilter(content);
    }

    /**
     * 根据搜索词的语言自动定位发音 spinner（仅对 ALL 型词典生效）。
     * 不同语种各自记住上一次用户选择的位置，互不干扰。
     */
    private void changePronounceToSpinner(String word) {
        if(word == null || word.isEmpty() || currentDictionary == null)
            return;
        // 仅对多语种（ALL）词典自动切换，单语种词典保持用户手动选择
        if(currentDictionary.getLanguageType() != DictLanguageType.ALL)
            return;

        int type = getTypeCurrentDictionary(); // ALL|ENG, ALL|ZHO ...
        int index = settings.getRestorePronounceSpinnerIndex(
                Settings.ACTION_CLICK, type,
                currentDictionary.isExistAudioUrl(), toLoadTTS);
        if(index == -1 || index >= pronounceLanguageSpinner.getCount()) {
            index = PronounceManager.getSoundInforIndexByList(type);
        }
        if(index >= 0 && index < pronounceLanguageSpinner.getCount()) {
            pronounceLanguageSpinner.setSelection(index);
        }
    }

    /**
     * 根据句子文本(mTextToProcess)自动检测语种，更新句子发音索引。
     * 仅对 ALL 型词典生效，不同语种各自记忆上一次选择，互不干扰。
     */
    private void autoDetectSentencePronounceIndex() {
        if(currentDictionary == null || currentDictionary.getLanguageType() != DictLanguageType.ALL)
            return;

        String sentence = StringUtil.stripHtml(mTextToProcess);
        if(sentence == null || sentence.isEmpty())
            return;

        int sentenceType = DictLanguageType.getLTIdByWord(sentence);
        if(sentenceType == DictLanguageType.ALL)
            return;

        int type = currentDictionary.getLanguageType() | sentenceType; // ALL|ENG, ALL|ZHO ...
        int index = settings.getRestorePronounceSpinnerIndex(
                Settings.ACTION_LONGCLICK, type,
                currentDictionary.isExistAudioUrl(), toLoadTTS);
        if(index >= 0 && index < PronounceManager.getDictInformationSize()) {
            pickedSentencePronouceLanguageIndex = index;
            return;
        }

        // 没有保存过则按语种自动定位
        index = PronounceManager.getSoundInforIndexByList(type);
        if(index >= 0) {
            pickedSentencePronouceLanguageIndex = index;
            settings.setRestorePronounceSpinnerIndex(
                    Settings.ACTION_LONGCLICK, index, type,
                    currentDictionary.isExistAudioUrl(), toLoadTTS);
        }
    }

    private int getTypeCurrentDictionary() {
        if (currentDictionary == null) return DictLanguageType.NAN;

        int type = currentDictionary.getLanguageType();

        if(acTextView.getText().toString().isEmpty()) {
            return type;
        }
        if(currentDictionary instanceof MultiMdx) {
            int multiMdxType = currentDictionary.getLanguageType();
            if(multiMdxType == DictLanguageType.ALL) {
                type = DictLanguageType.getLTIdByWord(acTextView.getText().toString());
            } else {
                type = multiMdxType;
            }
        } else if(currentDictionary.getLanguageType() == DictLanguageType.ALL)
            type = DictLanguageType.getLTIdByWord(acTextView.getText().toString());

        return currentDictionary.getLanguageType() | type;
    }

    // Sound link pattern: <a href="sound://...">...</a>
    private static final Pattern SOUND_LINK_PATTERN = Pattern.compile(
            "<a\\s+[^>]*href\\s*=\\s*['\"]?sound://([^\"'\\s>]+)(['\"]?[^>]*>(.*?)</a>)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    // Resource patterns: <tag src="...">, <link href="...">, url(...)
    private static final Pattern RESOURCE_PATTERN = Pattern.compile(
            "(<(?:img|audio|source|video|script)\\s+[^>]*src\\s*=\\s*['\"]?)([^\"'\\s>]+)(['\"]?)|" +
            "(<link\\s+[^>]*href\\s*=\\s*['\"]?)([^\"'\\s>]+)(['\"]?)|" +
            "url\\(\\s*['\"]?([^'\")\\s]+)['\"]?\\s*\\)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /**
     * Process MDX HTML content for Anki export: extract resources from MDD,
     * save to Anki media directory, and rewrite paths to hashed filenames.
     *
     * Two passes: first sound links, then remaining resources (images, CSS, etc.).
     * This ensures resources nested inside <a> sound-link tags are also processed.
     */
    private String processMddContentForAnki(String html, com.cy.mdict.Mdict mdictInstance) {
        if (TextUtils.isEmpty(html) || mdictInstance == null) return html;

        // Pass 1: handle sound links
        String afterSound = replaceSoundLinks(html, mdictInstance);
        // Pass 2: handle remaining resources (on the result of pass 1)
        return replaceResources(afterSound, mdictInstance);
    }

    private String replaceSoundLinks(String html, com.cy.mdict.Mdict mdictInstance) {
        Matcher m = SOUND_LINK_PATTERN.matcher(html);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String soundPath = m.group(1);
            String innerContent = m.group(3);
            String newFileName = saveMddResourceToAnki(soundPath, mdictInstance);
            if (newFileName != null) {
                m.appendReplacement(sb, Matcher.quoteReplacement(
                        "<a href=\"javascript:new Audio('" + newFileName + "').play()\">"
                        + innerContent + "</a>"));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String replaceResources(String html, com.cy.mdict.Mdict mdictInstance) {
        Matcher m = RESOURCE_PATTERN.matcher(html);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            if (m.group(2) != null) {
                // Alt 1: <tag src="...">  g1=prefix, g2=srcValue, g3=closingQuote
                String originalSrc = m.group(2);
                String lookupSrc = originalSrc.startsWith("sound://") ?
                        originalSrc.substring("sound://".length()) : originalSrc;
                String newFileName = saveMddResourceToAnki(lookupSrc, mdictInstance);
                if (newFileName != null) {
                    m.appendReplacement(sb, Matcher.quoteReplacement(
                            m.group(1) + newFileName + m.group(3)));
                }
            } else if (m.group(5) != null) {
                // Alt 2: <link href="...">  g4=prefix, g5=hrefValue, g6=closingQuote
                String originalHref = m.group(5);
                if (originalHref.startsWith("http://") || originalHref.startsWith("https://") || originalHref.startsWith("//")) {
                    continue;
                }
                String newFileName = saveMddResourceToAnki(originalHref, mdictInstance);
                if (newFileName != null) {
                    m.appendReplacement(sb, Matcher.quoteReplacement(
                            m.group(4) + newFileName + m.group(6)));
                }
            } else if (m.group(7) != null) {
                // Alt 3: url(...)  g7=resourcePath
                String resourcePath = m.group(7);
                if (resourcePath.startsWith("http://") || resourcePath.startsWith("https://") ||
                        resourcePath.startsWith("//") || resourcePath.startsWith("data:")) {
                    continue;
                }
                String newFileName = saveMddResourceToAnki(resourcePath, mdictInstance);
                if (newFileName != null) {
                    m.appendReplacement(sb, Matcher.quoteReplacement("url(" + newFileName + ")"));
                }
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * Look up a resource in MDD, save to Anki media dir with hashed filename.
     * Returns the new filename, or null if not found.
     */
    private String saveMddResourceToAnki(String srcPath, com.cy.mdict.Mdict mdictInstance) {
        if (TextUtils.isEmpty(srcPath) || mdictInstance == null) return null;

        // Extract just the filename part
        String fileName = srcPath;
        int lastSep = Math.max(srcPath.lastIndexOf('/'), srcPath.lastIndexOf('\\'));
        if (lastSep >= 0) {
            fileName = srcPath.substring(lastSep + 1);
        }

        // Try key variants to find in MDD
        String backslashPath = srcPath.replace("/", "\\");
        String[] variants = {
            srcPath,
            "\\" + srcPath,
            "/" + srcPath,
            backslashPath,
            "\\" + backslashPath,
            "." + srcPath,
            ".\\" + backslashPath
        };

        InputStream is = null;
        String foundKey = null;
        for (String key : variants) {
            if (key == null) continue;
            is = getCachedMddResource(mdictInstance, key);
            if (is != null) {
                foundKey = key;
                break;
            }
        }

        // Fallback: try filesystem alongside MDX file
        if (is == null) {
            try {
                File dictFile = mdictInstance.f();
                if (dictFile != null) {
                    File resourceFile = new File(dictFile.getParentFile(), srcPath.replace("\\", File.separator).replace("/", File.separator));
                    if (resourceFile.exists()) {
                        is = new FileInputStream(resourceFile);
                        foundKey = resourceFile.getAbsolutePath();
                    }
                }
            } catch (Exception ignored) {}
        }

        if (is == null) return null;

        try {
            // Short MD5 hash (8 hex chars)
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(foundKey.getBytes("UTF-8"));
            StringBuilder hashSb = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                hashSb.append(String.format("%02x", digest[i] & 0xff));
            }

            // Split filename and extension
            String baseName = fileName;
            String ext = "";
            int dotIdx = fileName.lastIndexOf('.');
            if (dotIdx >= 0) {
                baseName = fileName.substring(0, dotIdx);
                ext = fileName.substring(dotIdx);
            }

            String newFileName = baseName + "_" + hashSb.toString() + ext;

            // AnkiDroid may delete unrecognized files (CSS, JS, fonts, etc.)
            // from collection.media during cleanup. Prefix with _ to protect them.
            if (!ext.isEmpty()) {
                String extLower = ext.toLowerCase();
                boolean isMedia = extLower.equals(".jpg") || extLower.equals(".jpeg") ||
                        extLower.equals(".png") || extLower.equals(".gif") ||
                        extLower.equals(".webp") || extLower.equals(".bmp") ||
                        extLower.equals(".svg") || extLower.equals(".tiff") ||
                        extLower.equals(".tif") || extLower.equals(".ico") ||
                        extLower.equals(".mp3") || extLower.equals(".wav") ||
                        extLower.equals(".ogg") || extLower.equals(".m4a") ||
                        extLower.equals(".aac") || extLower.equals(".flac") ||
                        extLower.equals(".wma") || extLower.equals(".opus") ||
                        extLower.equals(".3gp") ||
                        extLower.equals(".mp4") || extLower.equals(".mov") ||
                        extLower.equals(".avi") || extLower.equals(".mkv") ||
                        extLower.equals(".flv") || extLower.equals(".wmv");
                if (!isMedia) {
                    newFileName = "_" + newFileName;
                }
            }

            File ankiDir = new File(settings.getAnkiDroidDir());
            if (!ankiDir.exists()) {
                ankiDir.mkdirs();
            }
            File destFile = new File(ankiDir, newFileName);

            // Only write if not exists (idempotent)
            if (!destFile.exists()) {
                try (FileOutputStream fos = new FileOutputStream(destFile)) {
                    byte[] buf = new byte[4096];
                    int len;
                    while ((len = is.read(buf)) != -1) {
                        fos.write(buf, 0, len);
                    }
                }
            }

            // 收集音频文件名用于 MDD🔊 导出字段
            if (!ext.isEmpty()) {
                String extLower = ext.toLowerCase();
                if (extLower.equals(".mp3") || extLower.equals(".wav") || extLower.equals(".ogg") ||
                    extLower.equals(".m4a") || extLower.equals(".aac") || extLower.equals(".flac") ||
                    extLower.equals(".wma") || extLower.equals(".opus") || extLower.equals(".3gp")) {
                    mMddAudioCollector.add(newFileName);
                }
            }

            return newFileName;
        } catch (Exception e) {
            Trace.i("mdd_anki_media_error", e.getMessage() != null ? e.getMessage() : "unknown");
        } finally {
            try { is.close(); } catch (Exception ignored) {}
        }
        return null;
    }

    private String renderText(String string, final String exportedFieldKey, IDictionary dictionary) {
        if(settings.get(Settings.WEBVIEW_CONTEXT_MENU_RICH_TO_PLAIN, false)
        && BuildConfig.isDebug) {
            return Utils.addSimpleHtmlTag(string, exportedFieldKey, dictionary);
        } else {
            return Utils.addHtmlTag(string, exportedFieldKey, dictionary);
        }
    }

    /**
     * When the "转为纯文本" toggle is OFF and the field is AI content (非关键字),
     * convert the markdown content to HTML before saving to Anki.
     */
    private String convertAiContentToHtmlIfNeeded(String text, String exportedFieldKey) {
        // AI content is always stored as markdown, never convert to HTML
        return text;
    }

    private String wrapMdxContentInShadowDom(String content, String displayHtml) {
        int hs = displayHtml.indexOf("<head>");
        int he = displayHtml.indexOf("</head>");
        StringBuilder wrapped = new StringBuilder();
        wrapped.append("<div class=\"anki-mdict-scope\">");
        if (hs >= 0 && he > hs) {
            String headInner = displayHtml.substring(hs + 6, he)
                    .replaceAll("(?is)<script[^>]*>.*?</script>", "");
            int si = 0;
            while (true) {
                int ss = headInner.indexOf("<style", si);
                if (ss < 0) break;
                int se = headInner.indexOf("</style>", ss);
                if (se < 0) break;
                wrapped.append(scopeCssForContainer(
                        headInner.substring(ss, se + 8), ".anki-mdict-scope"));
                si = se + 8;
            }
        }
        wrapped.append(content);
        wrapped.append("</div>");
        return wrapped.toString();
    }

    /** Scope all CSS selectors to only apply within the given container selector. */
    private String scopeCssForContainer(String styleTag, String scope) {
        int cs = styleTag.indexOf('>') + 1;
        int ce = styleTag.lastIndexOf('<');
        if (cs >= ce) return styleTag;
        String css = styleTag.substring(cs, ce);
        String scoped = scopeCssSelectors(css, scope);
        return styleTag.substring(0, cs) + scoped + styleTag.substring(ce);
    }

    private String scopeCssSelectors(String css, String scope) {
        StringBuilder sb = new StringBuilder(css.length() + 128);
        int i = 0, len = css.length();
        while (i < len) {
            // skip whitespace
            while (i < len && css.charAt(i) <= ' ') { sb.append(css.charAt(i)); i++; }
            if (i >= len) break;

            // @-rules: recursively scope inner content
            if (css.charAt(i) == '@') {
                int start = i;
                while (i < len && css.charAt(i) != '{') i++;
                if (i >= len) { sb.append(css.substring(start)); break; }
                sb.append(css, start, i + 1); // includes '{'
                i++;
                int depth = 1, innerStart = i;
                while (i < len && depth > 0) {
                    if (css.charAt(i) == '{') depth++;
                    else if (css.charAt(i) == '}') depth--;
                    i++;
                }
                sb.append(scopeCssSelectors(css.substring(innerStart, i - 1), scope)).append('}');
                continue;
            }

            // regular rule: scope each selector
            int brace = css.indexOf('{', i);
            if (brace < 0) { sb.append(css.substring(i)); break; }

            String[] parts = css.substring(i, brace).split(",");
            for (int j = 0; j < parts.length; j++) {
                if (j > 0) sb.append(',');
                String sel = parts[j].trim();
                if (!"from".equals(sel) && !"to".equals(sel) && !sel.matches("\\d+%")) {
                    sb.append(scope).append(' ');
                }
                sb.append(sel);
            }

            int depth = 1;
            int declStart = brace;
            i = brace + 1;
            while (i < len && depth > 0) {
                if (css.charAt(i) == '{') depth++;
                else if (css.charAt(i) == '}') depth--;
                i++;
            }
            sb.append(css, declStart, i);
        }
        return sb.toString();
    }

    private boolean isConnect() {
        // 获取手机所有连接管理对象（包括对wi-fi,net等连接的管理）
        try {
            ConnectivityManager connectivity = (ConnectivityManager) this.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivity != null) {
                // 获取网络连接管理的对象
                NetworkInfo info = connectivity.getActiveNetworkInfo();
                if (info != null&& info.isConnected()) {
                    // 判断当前网络是否已经连接
                    if (info.getState() == NetworkInfo.State.CONNECTED) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
        // TODO: handle exception
            Trace.e("isConnect",e.toString());
        }
        return false;
    }

    private String convertInline(String text) {
        String regex = "(\\${1,2})(.+?)(\\${1,2})";
        String latex = text.replaceAll(regex, "\\\\($2\\\\)");
        return latex;
    }

    private void selectMatchedItems(int startLine, int startItem, int endLine, int endItem) {
        for (int lineIdx = startLine; lineIdx <= endLine; lineIdx++) {
            List<BigBangLayout.Item> items = bigBangLayout.getLines().get(lineIdx).getItems();
            int start = (lineIdx == startLine) ? startItem : 0;
            int end = (lineIdx == endLine) ? endItem : items.size() - 1;

            for (int i = start; i <= end; i++) {
                items.get(i).setSelected(true);
            }
        }
    }

    private void handleLineSeparator(List<int[]> activeMatches, String target) {
        Iterator<int[]> iter = activeMatches.iterator();
        while (iter.hasNext()) {
            int[] state = iter.next();
            int matchedLen = state[0];

            // 假设行间有隐式空格
            if (matchedLen < target.length() && target.charAt(matchedLen) == ' ') {
                state[0] += 1; // 跳过空格
            } else {
                iter.remove(); // 不匹配则移除
            }
        }
    }

    private String getMimeType(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0) return "application/octet-stream";
        String ext = fileName.substring(dotIndex + 1).toLowerCase();
        switch (ext) {
            case "png":  return "image/png";
            case "jpg":
            case "jpeg": return "image/jpeg";
            case "gif":  return "image/gif";
            case "bmp":  return "image/bmp";
            case "webp": return "image/webp";
            case "svg":  return "image/svg+xml";
            case "ico":  return "image/x-icon";
            case "mp3":  return "audio/mpeg";
            case "wav":  return "audio/wav";
            case "ogg":
            case "oga":  return "audio/ogg";
            case "mp4":  return "video/mp4";
            case "webm": return "video/webm";
            case "css":  return "text/css";
            case "js":   return "application/javascript";
            case "json": return "application/json";
            case "ttf":  return "font/ttf";
            case "woff": return "font/woff";
            case "woff2":return "font/woff2";
            case "eot":  return "application/vnd.ms-fontobject";
            case "html":
            case "htm":  return "text/html";
            case "xml":  return "text/xml";
            default:     return "application/octet-stream";
        }
    }

}
